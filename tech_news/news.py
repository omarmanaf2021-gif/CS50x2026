"""Collect technology headlines from RSS/Atom feeds and rank them."""
import calendar
import html
import math
import re
import threading
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime

from defusedxml import ElementTree

from model import ImportanceModel, load_rows, tokenize

SOURCES = {
    "TechCrunch": "https://techcrunch.com/feed/",
    "The Verge": "https://www.theverge.com/rss/index.xml",
    "Ars Technica": "https://feeds.arstechnica.com/arstechnica/index",
    "Wired": "https://www.wired.com/feed/rss",
    "Engadget": "https://www.engadget.com/rss.xml",
    "BBC": "https://feeds.bbci.co.uk/news/technology/rss.xml",
    "The Guardian": "https://www.theguardian.com/technology/rss",
    "Hacker News": "https://news.ycombinator.com/rss",
    "البوابة التقنية": "https://aitnews.com/feed/",
    "عالم التقنية": "https://www.tech-wd.com/wd/feed/",
}
TICK = 5                 # seconds between updates; one source is checked per tick
DAY = 24 * 3600
TOP = 20
MAX_PER_SOURCE = 4       # keep one busy site from filling the list
MAX_BYTES = 5_000_000
ATOM = "{http://www.w3.org/2005/Atom}"


def parse_date(text):
    if not text:
        return None
    try:
        date = parsedate_to_datetime(text.strip())
    except (TypeError, ValueError):
        try:
            date = datetime.fromisoformat(text.strip())
        except ValueError:
            return None
    if date.tzinfo is None:
        date = date.replace(tzinfo=timezone.utc)
    return calendar.timegm(date.utctimetuple())


def parse_feed(data, source):
    """Return the articles in an RSS or Atom document."""
    root = ElementTree.fromstring(data)
    articles = []
    for node in list(root.iter("item")) + list(root.iter(ATOM + "entry")):
        if node.tag == "item":
            title, link = node.findtext("title"), node.findtext("link")
            date = node.findtext("pubDate")
        else:
            title = "".join(node.find(ATOM + "title").itertext()) \
                if node.find(ATOM + "title") is not None else ""
            links = node.findall(ATOM + "link")
            link = next((a.get("href") for a in links
                         if a.get("rel", "alternate") == "alternate"), "")
            date = node.findtext(ATOM + "published") or node.findtext(ATOM + "updated")
        title = re.sub(r"<[^>]+>", "", html.unescape(title or ""))
        title = " ".join(title.split())
        link = (link or "").strip()
        if title and link.startswith(("https://", "http://")):
            articles.append({"title": title, "link": link, "source": source,
                             "time": parse_date(date)})
    return articles


def same_story(a, b):
    """True when two sets of title words mostly overlap."""
    shared = len(a & b)
    overlap = shared / max(1, min(len(a), len(b)))
    return (shared >= 3 and overlap >= 0.6) or (shared >= 4 and overlap >= 0.5)


def rank(articles, model, now):
    """Merge duplicate stories, then return today's most important ones."""
    stories = []
    for art in sorted(articles, key=lambda a: a["time"], reverse=True):
        if now - art["time"] > DAY:
            continue
        words = set(tokenize(art["title"]))
        for story in stories:
            if same_story(words, story["words"]):
                story["sources"].add(art["source"])
                break
        else:
            stories.append({**art, "words": words, "sources": {art["source"]}})

    for s in stories:
        coverage = min(len(s["sources"]) - 1, 3) / 3
        freshness = math.exp(-max(0, now - s["time"]) / (DAY / 2))
        s["score"] = 0.5 * model.predict(s["title"]) + 0.3 * coverage + 0.2 * freshness
    stories.sort(key=lambda s: s["score"], reverse=True)

    chosen, extra, used = [], [], {}
    for s in stories:
        used[s["source"]] = used.get(s["source"], 0) + 1
        (chosen if used[s["source"]] <= MAX_PER_SOURCE else extra).append(s)
    top = (chosen[:TOP] + extra)[:TOP]
    top.sort(key=lambda s: s["score"], reverse=True)
    return [{"title": s["title"], "link": s["link"], "source": s["source"],
             "time": s["time"], "score": round(s["score"] * 100),
             "coverage": len(s["sources"])} for s in top]


class Collector:
    def __init__(self, sources=SOURCES):
        self.sources = sources
        self.model = ImportanceModel(load_rows())
        self.lock = threading.Lock()
        self.articles = {}       # link -> article
        self.validators = {}     # source -> headers that let a site answer "unchanged"
        self.errors = {}
        self.checked = None

    def fetch(self, source):
        headers = {"User-Agent": "TechNewsReader/1.0", **self.validators.get(source, {})}
        request = urllib.request.Request(self.sources[source], headers=headers)
        found, error = [], None
        try:
            with urllib.request.urlopen(request, timeout=10) as response:
                data = response.read(MAX_BYTES + 1)
                if len(data) > MAX_BYTES:
                    raise ValueError("feed too large")
                found = parse_feed(data, source)
                self.validators[source] = {
                    ask: response.headers[got] for ask, got in
                    (("If-None-Match", "ETag"), ("If-Modified-Since", "Last-Modified"))
                    if response.headers[got]}
        except urllib.error.HTTPError as e:
            if e.code != 304:    # 304 means nothing new, which is not an error
                error = f"HTTP {e.code}"
        except Exception as e:   # one broken site must not stop the others
            error = type(e).__name__
        now = int(time.time())
        with self.lock:
            for art in found:
                old = self.articles.get(art["link"])
                art["time"] = min(art["time"] or (old["time"] if old else now), now)
                self.articles[art["link"]] = art
            self.articles = {k: a for k, a in self.articles.items() if now - a["time"] <= DAY}
            self.errors.pop(source, None)
            if error:
                self.errors[source] = error
            self.checked = now

    def run(self):
        with ThreadPoolExecutor(len(self.sources)) as pool:
            list(pool.map(self.fetch, self.sources))
        while True:
            for source in self.sources:
                time.sleep(TICK)
                self.fetch(source)

    def start(self):
        threading.Thread(target=self.run, daemon=True).start()

    def snapshot(self):
        with self.lock:
            articles = list(self.articles.values())
            checked, errors = self.checked, dict(self.errors)
        return {"news": rank(articles, self.model, time.time()), "checked": checked,
                "errors": errors, "sources": len(self.sources)}
