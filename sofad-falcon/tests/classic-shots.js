// لقطات للشاشات: node tests/shots.js <outDir>
const { chromium } = require('playwright'); const out = process.argv[2] || '.';
(async () => {
  const b = await chromium.launch(), errs = [];
  const page = async () => { const p = await b.newPage({ viewport: { width: 390, height: 844 }, hasTouch: true, isMobile: true }); p.on('pageerror', e => errs.push(e.stack)); p.on('console', m => m.type() === 'error' && errs.push(m.text())); if (process.env.OLD) await p.addInitScript(() => { delete CanvasRenderingContext2D.prototype.roundRect; const o = CSS.supports.bind(CSS); CSS.supports = (a, b) => a === 'inset' ? false : o(a, b); }); await p.goto('http://localhost:8123/classic/'); await p.waitForFunction(() => window.G); return p; };
  const shot = (p, n) => p.screenshot({ path: `${out}/${n}.png` });
  const jobs = [
    async () => { const p = await page(); await p.waitForTimeout(900); await shot(p, 'title'); await p.tap('#bPlay'); await p.waitForTimeout(200); await shot(p, 'story'); await p.tap('#go'); await p.waitForTimeout(200); await shot(p, 'brief'); await p.tap('#go'); await p.waitForTimeout(2500); await shot(p, 'play1'); await p.tap('#bPause'); await p.waitForTimeout(200); await shot(p, 'pause'); },
    async () => { const p = await page(); await p.evaluate(() => { Save.d.level = 38; Save.d.coins = 5200; for (let i = 1; i < 38; i++) Save.d.stars[i] = 1 + i % 3; Save.d.up.gun = 5; Save.d.up.drone = 2; show('map'); }); await p.waitForTimeout(900); await shot(p, 'map'); await p.evaluate(() => show('hangar')); await p.waitForTimeout(500); await shot(p, 'hangar'); await p.evaluate(() => result({ win: true, n: 30, stars: 2, coins: 200, score: 12345, killed: 30, total: 33 }, 50)); await p.waitForTimeout(900); await shot(p, 'result'); },
    // المراحل: محاكاة سريعة إلى لحظة محددة
    ...[[5, 14], [22, 16], [37, 18], [52, 16], [67, 15], [82, 18], [97, 15], [112, 16], [127, 18], [142, 16], [8, 25], [15, 30], [30, 30], [45, 30], [60, 30], [105, 30], [150, 28, 0], [150, 50, 1], [150, 62, 2]].map(([n, t, st]) => async () => { const p = await page(); await p.evaluate(([n, t, st]) => { UI.manual = 1; for (const k in UPS) Save.d.up[k] = Math.round(UPS[k].max * n / 150); play(n); const q = G.p; let done = 0; for (let i = 0; i < t * 60 && G.state === 'play'; i++) { q.hp = q.max; q.power = Math.min(6, 1 + (n / 25 | 0)); if (st !== undefined && !G.boss) { G.foes = []; } q.tx = 180 + Math.sin(i / 50) * 120; if (st && G.boss && G.boss.live && !done) { done = 1; for (const z of G.boss.parts) if (z.id === 'hand' || (st > 1 && z.id === 'heart')) { z.open = true; G.boss.damage(z, 1e12); } } G.step(1 / 60); } G.render(ctx, UI.S); hud(); }, [n, t, st]); await shot(p, `lv${n}${st !== undefined ? '_' + st : ''}`); await p.close(); })
  ];
  let i = 0; await Promise.all([...Array(4)].map(async () => { while (i < jobs.length) await jobs[i++](); }));
  console.log(errs.length ? [...new Set(errs)].join('\n') : 'no errors'); await b.close();
})();
