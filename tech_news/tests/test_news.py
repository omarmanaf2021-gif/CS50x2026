import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent.parent))
from model import ImportanceModel, cross_validate, load_rows
from news import DAY, parse_feed, rank

NOW = 1_800_000_000
MODEL = ImportanceModel(load_rows())


def art(title, source="A", age=60):
    return {"title": title, "link": f"https://x.test/{source}/{title}", "source": source, "time": NOW - age}


class Tests(unittest.TestCase):
    def test_model_beats_guessing(self):
        self.assertGreater(cross_validate(load_rows()), 0.6)

    def test_rss_and_unsafe_links(self):
        rss = b"""<rss><channel>
          <item><title>A &amp;amp; B</title><link>https://x.test/1</link><pubDate>Wed, 23 Dec 2026 10:00:00 +0200</pubDate></item>
          <item><title>Bad</title><link>javascript:alert(1)</link></item></channel></rss>"""
        items = parse_feed(rss, "A")
        self.assertEqual([(i["title"], i["time"]) for i in items], [("A & B", 1798012800)])

    def test_atom(self):
        atom = b"""<feed xmlns="http://www.w3.org/2005/Atom"><entry><title type="html">Hi</title>
          <link rel="alternate" href="https://x.test/2"/><published>2026-12-23T08:00:00Z</published></entry></feed>"""
        self.assertEqual(parse_feed(atom, "A")[0]["time"], 1798012800)

    def test_old_news_dropped_and_duplicates_merged(self):
        result = rank([art("Google buys chip startup Foo", "A"), art("Google buys the chip startup Foo", "B"),
                       art("Old story about phones", age=DAY + 1)], MODEL, NOW)
        self.assertEqual([r["coverage"] for r in result], [2])

    def test_top_twenty_and_source_limit(self):
        items = [art(f"unique{i} word{i} thing{i}", f"S{i % 6}") for i in range(60)]
        result = rank(items, MODEL, NOW)
        self.assertEqual(len(result), 20)
        self.assertLessEqual(max(sum(r["source"] == f"S{s}" for r in result) for s in range(6)), 4)

    def test_major_news_ranks_above_deals(self):
        result = rank([art("Best deals on headphones today", age=1), art("Hackers steal millions of records", age=3600)], MODEL, NOW)
        self.assertIn("Hackers", result[0]["title"])


if __name__ == "__main__":
    unittest.main()
