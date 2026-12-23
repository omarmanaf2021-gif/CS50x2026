const list = document.getElementById("news");
const statusLine = document.getElementById("status");
const problems = document.getElementById("problems");
let shown = "";

function ago(seconds) {
  const minutes = Math.max(0, Math.floor((Date.now() / 1000 - seconds) / 60));
  const relative = new Intl.RelativeTimeFormat("ar-u-nu-latn", { numeric: "auto" });
  return minutes < 60 ? relative.format(-minutes, "minute")
                      : relative.format(-Math.floor(minutes / 60), "hour");
}

function element(tag, className, text) {
  const node = document.createElement(tag);
  node.className = className;
  node.textContent = text;
  return node;
}

function card(item, index) {
  const li = document.createElement("li");
  const body = document.createElement("div");
  const link = element("a", "", item.title);
  link.href = item.link;
  link.target = "_blank";
  link.rel = "noopener noreferrer";
  link.dir = "auto";
  const details = [item.source, ago(item.time), `الأهمية ${item.score}%`];
  if (item.coverage > 1) details.push(`عدد المصادر: ${item.coverage}`);
  body.append(link, element("div", "meta", details.join(" · ")));
  li.append(element("span", "rank", index + 1), body);
  return li;
}

async function update() {
  try {
    const response = await fetch("/api/news", { signal: AbortSignal.timeout(10000) });
    if (!response.ok) throw new Error(response.status);
    const data = await response.json();
    // Redraw only when something visible changed, so reading is not interrupted.
    const next = JSON.stringify(data.news.map(n => [n.link, n.title, n.score, n.coverage, ago(n.time)]));
    if (next !== shown) {
      list.replaceChildren(...data.news.map(card));
      shown = next;
    }
    const failed = Object.keys(data.errors);
    if (!data.checked) statusLine.textContent = "جارٍ جمع الأخبار…";
    else if (!data.news.length && failed.length) statusLine.textContent = "تعذّر الوصول إلى مصادر الأخبار. تأكد من اتصال الإنترنت.";
    else statusLine.textContent = `آخر تحديث ${new Date(data.checked * 1000).toLocaleTimeString("ar-u-nu-latn")} · يتحدث كل 5 ثوانٍ`;
    problems.textContent = failed.length ? `مصادر لا تستجيب الآن: ${failed.join("، ")}` : "";
  } catch {
    statusLine.textContent = "انقطع الاتصال بالخادم، ستُعاد المحاولة تلقائيًا.";
  }
  setTimeout(update, 5000);
}
update();
