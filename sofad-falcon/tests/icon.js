// يولّد أيقونة التطبيق من رسم الطائرة نفسه: node tests/icon.js
const { chromium } = require('playwright'), fs = require('fs'), path = require('path');
(async () => {
  const b = await chromium.launch(), p = await b.newPage(); await p.goto('http://localhost:8123/classic/'); await p.waitForFunction(() => window.G);
  const mk = (n, full) => p.evaluate(([n, full]) => { const c = mkCanvas(n, n), g = c.getContext('2d'), k = n / 108; g.scale(k, k); if (full) { g.beginPath(); g.roundRect(4, 4, 100, 100, 22); g.clip(); g.fillStyle = '#0c4a43'; g.fillRect(0, 0, 108, 108); }
    g.save(); g.translate(54, 54); g.fillStyle = '#d8361f'; g.beginPath(); g.arc(0, 0, full ? 40 : 33, 0, TAU); g.fill(); g.restore(); g.save(); g.translate(54, 55); g.rotate(.42); g.scale(full ? 1.5 : 1.2, full ? 1.5 : 1.2); g.save(); g.globalCompositeOperation = 'source-atop'; g.globalAlpha = .28; g.translate(5, 6); g.drawImage(Art.sp.jets[0].shadow, -29, -30, 58, 60); g.restore(); drawJet(g, 0); g.restore(); return c.toDataURL('image/png').split(',')[1]; }, [n, full]);
  for (const [d, k] of [['mdpi', 1], ['hdpi', 1.5], ['xhdpi', 2], ['xxhdpi', 3], ['xxxhdpi', 4]]) { const dir = path.join(__dirname, '../app/src/main/res/mipmap-' + d); fs.mkdirSync(dir, { recursive: true }); fs.writeFileSync(dir + '/ic_launcher.png', Buffer.from(await mk(48 * k, 1), 'base64')); fs.writeFileSync(dir + '/ic_fg.png', Buffer.from(await mk(108 * k, 0), 'base64')); }
  await b.close();
})();
