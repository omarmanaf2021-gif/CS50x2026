// لاعب آلي يلعب الحملة كاملة للتأكد من إمكانية الفوز بكل مرحلة وضبط الصعوبة
// node tests/bot.js [from] [to] [seconds] [skill]  | from>1: يبدأ بترقيات تقديرية
const { chromium } = require('playwright');
const [from, to, secs, skill] = [1, 150, 100, 1].map((d, i) => +(process.argv[2 + i] ?? d));
(async () => {
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 360, height: 760 } });
  p.on('pageerror', e => console.log('ERR', e.stack)); await p.goto('http://localhost:8123/classic/'); await p.waitForFunction(() => window.G);
  await p.evaluate(([skill]) => {
    UI.manual = 1; Terrain.prepare = () => {}; brief = () => {}; result = () => {}; ending = () => {}; say = () => {}; G.boomO = G.boom;
    const danger = (x, y) => { let s = 0; for (const e of G.eb) { const vx = e.home ? Math.cos(e.a) * e.v : e.vx, vy = e.home ? Math.sin(e.a) * e.v : e.vy; for (const t of [.12, .3, .5]) { const q = (e.x + vx * t - x) ** 2 + (e.y + vy * t - y) ** 2; if (q < 700) s += (700 - q) / 60 * (1.2 - t); } }
      for (const f of G.foes) if (!f.D.g) { const q = (f.x - x) ** 2 + (f.y + 18 - y) ** 2; if (q < 3600) s += (3600 - q) / 120; }
      for (const m of G.marks) { const q = Math.hypot(m.x - x, m.y - y); if (q < m.r + 16) s += 40; }
      for (const m of G.beams) { const dx = x - m.x, dy = y - m.y, a = m.a + (m.rot || 0) * .25, of = Math.abs(-dx * Math.sin(a) + dy * Math.cos(a)); if (of < m.w + 12) s += 40; } return s; };
    window.botThink = () => { const p = G.p; let tx = 180, best = 1e9; const T = [...G.targets()].filter(f => f.y > 0 && f.open !== false && f.y < p.y - 30); for (const f of T) { const q = Math.abs(f.x - p.x) - f.y * .12; if (q < best) { best = q; tx = f.x; } }
      let ty = G.H * .8; for (const c of G.items) if (c.k !== 'coin' && c.y > G.H * .3) { tx = c.x; ty = clamp(c.y, G.H * .5, G.H - 40); }
      let bx = p.x, by = p.y, bs = 1e9; for (const [dx, dy] of [[0, 0], [-22, 0], [22, 0], [-50, 0], [50, 0], [0, -26], [0, 26], [-30, 24], [30, 24], [-30, -24], [30, -24], [-85, 0], [85, 0]]) { const x = clamp(p.x + dx, 16, 344), y = clamp(p.y + dy, G.H * .45, G.H - 36), s = danger(x, y) * (skill >= 1 ? 1 : Math.random() < skill ? skill : 0) + Math.abs(x - tx) * .05 + Math.abs(y - ty) * .035; if (s < bs) { bs = s; bx = x; by = y; } }
      p.tx = bx; p.ty = by; if (p.bombs && (p.hp < p.max * .35 && G.eb.length > 6 || G.eb.length > 90)) G.bomb(); };
    window.runLevel = n => { G.boss = null; UI.hs = {}; G.start(n); let end = null; G.on = { end: r => end = r }; let i = 0; for (; i < 60 * 300 && !end; i++) { if (i % Math.round(7 / skill) === 0) botThink(); G.step(1 / 60); } return Object.assign(end || { win: false, stars: 0, coins: 0, hr: 0, stuck: 1 }, { sec: i / 60 }); };
    window.shop = () => { const d = Save.d; for (;;) { let c = JETS.map((j, i) => i).filter(i => !d.jets.includes(i) && JETS[i].cost <= d.coins && i > d.jet).pop(); if (c) { d.coins -= JETS[c].cost; d.jets.push(c); d.jet = c; continue; } const L = Object.keys(UPS).filter(k => d.up[k] < UPS[k].max && upCost(k, d.up[k]) <= d.coins).sort((a, b) => upCost(a, d.up[a]) - upCost(b, d.up[b])); if (!L.length) return; buyUp(L[0]); } };
  }, [skill]);
  if (from > 1) await p.evaluate(f => { const q = f / 150; Save.d.up = { gun: 15 * q ** .6 | 0, missile: 12 * q ** .7 | 0, armor: 15 * q ** .6 | 0, drone: 10 * q | 0, bomb: 8 * q | 0, magnet: 6 * q | 0 }; Save.d.jet = f > 125 ? 4 : f > 85 ? 3 : f > 50 ? 2 : f > 22 ? 1 : 0; Save.d.jets = [0, 1, 2, 3, 4].slice(0, Save.d.jet + 1); }, from);
  if (process.env.RATE) { // RATE=40 node tests/bot.js 150 150 60 .45 : نسبة الفوز بمرحلة واحدة بترقيات كاملة
    const o = await p.evaluate(([n, c]) => { for (const k in UPS) Save.d.up[k] = UPS[k].max; Save.d.jet = 3; let w = 0, left = 0, st = [0, 0, 0]; for (let i = 0; i < c; i++) { const r = runLevel(n); if (r.win) w++; else if (G.boss) { left += G.boss.hp / G.boss.max; st[G.boss.stage || 0]++; } } return `win ${w}/${c}, boss hp left on loss ${(left / Math.max(1, c - w) * 100).toFixed(0)}%, lost in stage ${st}`; }, [from, +process.env.RATE]);
    console.log(`skill ${skill}: ${o}`); await b.close(); return;
  }
  const t0 = Date.now(); let n = from, tries = 0, total = 0, T = 0, rows = [], worst = [];
  while (n <= to && (Date.now() - t0) / 1000 < secs) {
    const r = await p.evaluate(n => { const r = runLevel(n), d = Save.d; if (r.win) { d.coins += Math.round((d.stars[n] ? 14 : 45) * coinMul(n) * (1 + r.stars * .25)); d.stars[n] = r.stars; } d.coins += r.coins; const c = Math.round(d.coins); shop(); return { ...r, c, up: Object.values(d.up).join('/') + ' j' + d.jet }; }, n);
    tries++; total++; T += r.sec; if (r.stuck) console.log('STUCK', n);
    if (r.win || tries >= 12) { rows.push(`${n}:${r.win ? '' : 'FAIL'}${tries > 1 ? 'x' + tries : ''} ${Math.round(r.sec)}s ${Math.round(r.hr * 100)}%`); if (tries > 3) worst.push(`${n}x${tries}`); if (n % 15 === 0 || n === to) console.log(`— ${n} up ${r.up} coins ${r.c}`); n++; tries = 0; }
  }
  console.log(rows.join(' | ')); console.log(`reached ${n - 1}, attempts ${total}, playtime ${Math.round(T / 60)} min, wall ${Math.round((Date.now() - t0) / 1000)}s, hard: ${worst.join(' ')}`); await b.close();
})();
