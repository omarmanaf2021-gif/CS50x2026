'use strict';
// ===== رسومات الزعماء =====
function buildBossArt(A) {
  const D = COL.dk, RED = D.mark;
  A.gun = sprite(34, 46, g => { box(g, -6, -22, 4, 22, 1, '#1f1a1b', D.line, .8); box(g, 2, -22, 4, 22, 1, '#1f1a1b', D.line, .8); disc(g, 0, 2, 12, '#7b6e72', D.line, 1.3); disc(g, 0, 2, 8, '#4b4145', D.line, 1); disc(g, 0, 2, 3.6, RED); });
  A.wreck = sprite(30, 30, g => { disc(g, 0, 0, 12, '#17110f'); disc(g, 2, 1, 7, '#3a1a10'); disc(g, 1, 0, 3, '#ff6a2a'); }, { plain: 1 });

  // القلعة الطائرة: المقدمة لأسفل (اتجاه اللاعب)
  A.bossBomber = sprite(320, 210, g => {
    g.scale(1, -1);
    sym(g, [[14, -40], [150, 18], [156, 44], [136, 40], [18, 46]], D.a, D.b, D.line, 1.8);
    for (const s of [-1, 1]) { g.strokeStyle = 'rgba(0,0,0,.35)'; g.lineWidth = 1.2; for (let i = 30; i < 150; i += 20) { g.beginPath(); g.moveTo(s * i, -34 + i * .43); g.lineTo(s * i, 43); g.stroke(); } g.fillStyle = RED; g.beginPath(); g.moveTo(s * 116, 4); g.lineTo(s * 130, 10); g.lineTo(s * 130, 40); g.lineTo(s * 116, 41); g.fill(); }
    for (const x of [46, 74, 104, 134]) for (const s of [-1, 1]) { const y = -30 + x * .43; box(g, s * x - 8, y - 14, 16, 34, 7, '#2a2326', D.line, 1.3); disc(g, s * x, y - 12, 6.4, '#8d7f7a', D.line, 1); disc(g, s * x, y - 12, 2.6, '#17120f'); }
    sym(g, [[8, 62], [52, 84], [54, 96], [8, 92]], D.a, D.b, D.line, 1.5);
    sym(g, [[0, -100], [12, -92], [19, -66], [22, -20], [20, 60], [10, 96], [0, 98]], '#74676c', '#463c40', D.line, 1.8);
    for (let y = -62; y < 80; y += 18) { g.strokeStyle = 'rgba(0,0,0,.3)'; g.beginPath(); g.moveTo(-21, y); g.lineTo(21, y); g.stroke(); }
    g.beginPath(); g.ellipse(0, -84, 9, 11, 0, 0, TAU); g.fillStyle = '#ff9a55'; g.fill(); g.strokeStyle = D.line; g.lineWidth = 1.6; g.stroke(); g.beginPath(); g.moveTo(0, -95); g.lineTo(0, -73); g.moveTo(-9, -84); g.lineTo(9, -84); g.stroke(); markDorka(g, 0, 34, 12);
  });
  A.bossTank = sprite(190, 220, g => {
    for (const s of [-1, 1]) { box(g, s * 72 - 20, -102, 40, 204, 8, '#1d1917', '#0c0a09', 2); g.strokeStyle = '#4a423c'; g.lineWidth = 3; g.beginPath(); for (let y = -96; y < 100; y += 9) { g.moveTo(s * 72 - 17, y); g.lineTo(s * 72 + 17, y); } g.stroke(); }
    sym(g, [[0, -96], [48, -90], [62, -60], [62, 70], [50, 92], [0, 94]], '#7c705a', '#544a39', D.line, 2);
    for (const s of [-1, 1]) { box(g, s * 72 - 23, -78, 46, 40, 4, s < 0 ? '#6b604c' : '#4c4334', D.line, 1.5); box(g, s * 72 - 23, 26, 46, 48, 4, s < 0 ? '#6b604c' : '#4c4334', D.line, 1.5); g.fillStyle = RED; g.fillRect(s * 72 - 23, -46, 46, 6); }
    for (let i = 0; i < 6; i++) { g.fillStyle = '#231d18'; g.fillRect(-40, 60 + i * 5, 80, 2.6); } g.fillStyle = '#e0b13c'; for (let x = -44; x < 44; x += 14) { g.beginPath(); g.moveTo(x, -90); g.lineTo(x + 7, -90); g.lineTo(x + 3, -82); g.lineTo(x - 4, -82); g.fill(); }
  });
  A.bossTankT = sprite(110, 210, g => { for (const s of [-1, 1]) { box(g, s * 13 - 7, -100, 14, 80, 2, '#2a241e', D.line, 1.6); box(g, s * 13 - 10, -103, 20, 18, 3, '#2a241e', D.line, 1.6); } sym(g, [[0, -38], [34, -30], [46, 2], [36, 38], [0, 42]], '#94876d', '#61573f', D.line, 2); disc(g, 0, 2, 17, '#3a3429', D.line, 1.6); markDorka(g, 0, 2, 9); disc(g, -26, 20, 6, '#3a3429', D.line, 1.2); });
  A.bossHeli = sprite(150, 230, g => {
    g.scale(1, -1);
    sym(g, [[0, 30], [9, 30], [6, 104], [0, 106]], D.a, D.b, D.line, 1.6); box(g, -26, 92, 52, 10, 3, D.b, D.line, 1.4); g.fillStyle = RED; g.fillRect(-4, 84, 8, 26);
    for (const s of [-1, 1]) { g.fillStyle = D.b; g.strokeStyle = D.line; g.lineWidth = 1.6; g.beginPath(); g.moveTo(s * 20, -16); g.lineTo(s * 62, -4); g.lineTo(s * 62, 10); g.lineTo(s * 20, 16); g.closePath(); g.fill(); g.stroke(); }
    sym(g, [[0, -98], [16, -88], [27, -58], [29, 6], [17, 42], [0, 46]], '#7a6c5e', '#4b4038', D.line, 2);
    for (const s of [-1, 1]) { g.beginPath(); g.ellipse(s * 9, -72, 7, 15, s * -.2, 0, TAU); g.fillStyle = '#ff9a55'; g.fill(); g.stroke(); } markDorka(g, 0, 18, 9); disc(g, 0, -18, 9, '#17120f', '#8d7f7a', 1.4); g.fillStyle = '#f0e6d2'; for (const s of [-1, 1]) for (let i = 0; i < 3; i++) { g.beginPath(); g.moveTo(s * (4 + i * 5), -94 + i * 5); g.lineTo(s * (8 + i * 5), -91 + i * 5); g.lineTo(s * (5 + i * 5), -84 + i * 5); g.fill(); }
  });
  A.bossShip = sprite(170, 280, g => {
    g.scale(1, -1);
    for (const s of [-1, 1]) { g.fillStyle = s < 0 ? D.a : D.b; g.strokeStyle = D.line; g.lineWidth = 1.6; g.beginPath(); g.moveTo(s * 30, 84); g.lineTo(s * 74, 116); g.lineTo(s * 74, 134); g.lineTo(s * 14, 126); g.fill(); g.stroke(); }
    const q = g.createLinearGradient(-62, 0, 62, 0); q.addColorStop(0, '#4a4043'); q.addColorStop(.35, '#9a8b8f'); q.addColorStop(.65, '#62565a'); q.addColorStop(1, '#2c2528');
    g.beginPath(); g.ellipse(0, 0, 62, 132, 0, 0, TAU); g.fillStyle = q; g.fill(); g.lineWidth = 2.2; g.stroke();
    g.save(); g.clip(); g.strokeStyle = 'rgba(0,0,0,.32)'; g.lineWidth = 1.5; for (const k of [.35, .7]) { g.beginPath(); g.ellipse(0, 0, 62 * k, 132, 0, 0, TAU); g.stroke(); } for (let y = -110; y < 120; y += 26) { g.beginPath(); g.moveTo(-62, y); g.quadraticCurveTo(0, y - 9, 62, y); g.stroke(); } g.fillStyle = RED; g.fillRect(-62, 52, 124, 15); g.fillRect(-62, -68, 124, 9); g.restore();
    markDorka(g, 0, 26, 15); box(g, -15, -52, 30, 56, 9, '#2c2528', D.line, 1.8); disc(g, 0, -38, 8, '#ff9a55', D.line, 1.4);
  });

  // ===== الوحش الأعظم: زاحف عملاق من لحم وحديد، رأسه نحو اللاعب =====
  const M = ['#6a5a5c', '#3a2e31'], FL = '#8c1f16', BL = '#150d0c';
  A.bBody = sprite(330, 230, g => {
    sym(g, [[0, -115], [60, -112], [128, -84], [152, -30], [128, 30], [84, 66], [34, 86], [0, 92]], '#5c1712', '#3d0d0a', BL, 2.4); // لحم
    g.strokeStyle = '#c23a22'; g.lineWidth = 2; for (const s of [-1, 1]) for (let i = 0; i < 7; i++) { g.beginPath(); g.moveTo(s * 10, -80 + i * 22); g.bezierCurveTo(s * 50, -90 + i * 24, s * 80, -50 + i * 16, s * 138, -60 + i * 14); g.stroke(); }
    for (let k = 0; k < 4; k++) { const y = -96 + k * 44, w = [118, 138, 122, 82][k]; for (const s of [-1, 1]) { // صفائح مدرعة متراكبة
      g.beginPath(); g.moveTo(s * 9, y - 14); g.quadraticCurveTo(s * w * .6, y - 24, s * w, y + 4); g.lineTo(s * (w + 12), y + 26); g.quadraticCurveTo(s * w * .55, y + 12, s * 9, y + 30); g.closePath();
      const q = g.createLinearGradient(0, y - 20, 0, y + 30); q.addColorStop(0, s < 0 ? '#8d7c7c' : '#5a4b4d'); q.addColorStop(1, s < 0 ? '#4d4043' : '#2a2022'); g.fillStyle = q; g.fill(); g.strokeStyle = BL; g.lineWidth = 2; g.stroke();
      g.strokeStyle = 'rgba(255,220,200,.22)'; g.lineWidth = 1.4; g.beginPath(); g.moveTo(s * 14, y - 11); g.quadraticCurveTo(s * w * .6, y - 20, s * (w - 4), y + 5); g.stroke();
      for (let i = 0; i < 4; i++) disc(g, s * (24 + i * w * .23), y + 8 - i * 1.4, 1.9, '#17100f');
      g.beginPath(); g.moveTo(s * (w - 8), y); g.quadraticCurveTo(s * (w + 22), y - 6, s * (w + 34), y - 28); g.quadraticCurveTo(s * (w + 32), y + 14, s * (w + 6), y + 22); g.closePath(); g.fillStyle = s < 0 ? '#e8dcc2' : '#b3a588'; g.fill(); g.strokeStyle = BL; g.lineWidth = 1.6; g.stroke(); // شوكة عظمية
    } }
    for (let i = 0; i < 9; i++) { const y = -104 + i * 21, w = 12 - Math.abs(i - 4) * .8; g.beginPath(); g.moveTo(-w, y); g.lineTo(0, y + 19); g.lineTo(w, y); g.lineTo(0, y - 6); g.closePath(); g.fillStyle = i % 2 ? '#d9ccb0' : '#c4b595'; g.fill(); g.strokeStyle = BL; g.lineWidth = 1.5; g.stroke(); }
    for (const s of [-1, 1]) { disc(g, s * 66, -8, 31, '#241a1b', BL, 2.6); disc(g, s * 66, -8, 25, '#3d0d0a', '#8d7c7c', 2); for (let i = 0; i < 8; i++) { const a = i / 8 * TAU; disc(g, s * 66 + Math.cos(a) * 28, -8 + Math.sin(a) * 28, 1.9, '#a8978f'); } }
  });
  A.bShut = sprite(56, 56, g => { for (const s of [-1, 1]) { g.beginPath(); g.arc(0, 0, 24, s < 0 ? Math.PI / 2 : -Math.PI / 2, s < 0 ? Math.PI * 1.5 : Math.PI / 2); g.closePath(); g.fillStyle = s < 0 ? '#7d6d6e' : '#4d4043'; g.fill(); g.strokeStyle = BL; g.lineWidth = 2; g.stroke(); } g.fillStyle = RED; g.beginPath(); g.moveTo(0, -15); g.lineTo(9, 0); g.lineTo(0, 15); g.lineTo(-9, 0); g.fill(); });
  A.bHead = sprite(190, 150, g => {
    for (const s of [-1, 1]) { // قرون ملتفة
      const q = g.createLinearGradient(s * 30, -40, s * 90, 30); q.addColorStop(0, '#6e5b45'); q.addColorStop(1, '#f3e8cf');
      g.beginPath(); g.moveTo(s * 26, -44); g.bezierCurveTo(s * 76, -72, s * 104, -22, s * 74, 44); g.bezierCurveTo(s * 80, 2, s * 66, -20, s * 32, -10); g.closePath(); g.fillStyle = q; g.fill(); g.strokeStyle = BL; g.lineWidth = 2.2; g.stroke();
      g.strokeStyle = 'rgba(40,20,12,.45)'; g.lineWidth = 1.6; for (let i = 0; i < 5; i++) { const t = i / 5; g.beginPath(); g.moveTo(s * (44 + t * 36), -54 + t * 26); g.lineTo(s * (46 + t * 26), -22 + t * 20); g.stroke(); }
    }
    sym(g, [[0, -62], [22, -58], [42, -36], [45, -8], [34, 16], [25, 40], [15, 52], [0, 55]], '#7f6e6f', '#463a3d', BL, 2.4);
    sym(g, [[0, -60], [9, -52], [7, 20], [0, 34]], '#d9ccb0', '#a99a7c', BL, 1.6); // عظم الجمجمة
    for (const s of [-1, 1]) { g.beginPath(); g.moveTo(s * 10, -18); g.lineTo(s * 43, -34); g.lineTo(s * 46, -20); g.lineTo(s * 14, -3); g.closePath(); g.fillStyle = s < 0 ? '#a19091' : '#64555a'; g.fill(); g.strokeStyle = BL; g.lineWidth = 2; g.stroke(); // حاجب
      g.beginPath(); g.moveTo(s * 11, -1); g.lineTo(s * 40, -17); g.lineTo(s * 35, 4); g.lineTo(s * 16, 9); g.closePath(); g.fillStyle = '#120807'; g.fill(); disc(g, s * 8, 38, 3, '#120807'); disc(g, s * 30, 18, 4.4, '#120807'); 
      g.strokeStyle = 'rgba(0,0,0,.45)'; g.lineWidth = 1.4; g.beginPath(); g.moveTo(s * 36, 12); g.lineTo(s * 22, 26); g.moveTo(s * 30, 26); g.lineTo(s * 18, 38); g.stroke(); }
  });
  A.bJaw = sprite(100, 80, g => {
    sym(g, [[0, 6], [24, -24], [36, -26], [33, 4], [20, 28], [0, 34]], '#5b4c4e', '#33282b', BL, 2.2);
    sym(g, [[0, -4], [22, -22], [20, 2], [10, 18], [0, 21]], '#3b0a07', '#2a0605');
    g.fillStyle = '#f3e8cf'; g.strokeStyle = BL; g.lineWidth = 1; for (const s of [-1, 1]) for (let i = 0; i < 5; i++) { const x = s * (5 + i * 5.4), y = 25 - i * i * 1.5; g.beginPath(); g.moveTo(x - 3, y); g.lineTo(x, y - 13 - (i === 3 ? 7 : 0)); g.lineTo(x + 3, y); g.closePath(); g.fill(); g.stroke(); }
  });
  const limb = (w, h, seg) => sprite(w + 14, h + 20, g => { // المفصل العلوي أعلى الصورة
    sym(g, [[0, -h / 2], [w * .3, -h / 2 + 4], [w * .34, h / 2 - 8], [0, h / 2]], '#5c1712', '#3d0d0a', BL, 2);
    for (let i = 0; i < seg; i++) { const y = -h / 2 + 2 + i * (h - 8) / seg, k = (h - 8) / seg + 7, q = w * (.5 - i * .035); sym(g, [[0, y], [q, y + 5], [q * .9, y + k], [0, y + k - 5]], '#8d7c7c', '#4d4043', BL, 1.8); g.fillStyle = '#d9ccb0'; g.beginPath(); g.moveTo(q, y + 5); g.lineTo(q + 6, y + 1); g.lineTo(q * .95, y + 15); g.fill(); g.stroke(); }
  });
  A.bArm1 = limb(44, 92, 3); A.bArm2 = limb(38, 96, 3);
  A.bClaw = sprite(96, 96, g => { // أصابع لأسفل
    for (const [a, l] of [[-.85, 34], [-.3, 44], [.28, 44], [.85, 34]]) { g.save(); g.translate(0, -8); g.rotate(a); g.beginPath(); g.moveTo(-8, 4); g.quadraticCurveTo(-12, l * .6, 2, l + 8); g.quadraticCurveTo(9, l * .5, 8, 4); g.closePath(); const q = g.createLinearGradient(0, 8, 0, l + 8); q.addColorStop(0, '#5d4c40'); q.addColorStop(1, '#f7ecd4'); g.fillStyle = q; g.fill(); g.strokeStyle = BL; g.lineWidth = 1.8; g.stroke(); g.restore(); }
    g.beginPath(); g.ellipse(0, -10, 25, 20, 0, 0, TAU); g.fillStyle = '#6b5b5d'; g.fill(); g.strokeStyle = BL; g.lineWidth = 2.2; g.stroke(); disc(g, 0, -10, 11, '#241a1b', BL, 1.6);
  });
  A.bSeg = sprite(26, 26, g => { const q = g.createRadialGradient(-4, -4, 1, 0, 0, 12); q.addColorStop(0, '#8d7c7c'); q.addColorStop(1, '#2a2022'); disc(g, 0, 0, 11, q, BL, 1.6); disc(g, 0, 0, 3.6, FL); });
}

// ===== منطق الزعماء =====
const every = (iv, fn, first = 0) => { let t = first; return dt => { t -= dt; while (t <= 0) { t += iv; fn(); } }; };
const PAT = { // كل نمط: (b,k) => {d: المدة، f(dt,t)}
  fan(b, k) { const c = Math.round(6 + 5 * k); let q = 0; return { d: 4.2, f: every(.95 / k, () => { q ^= 1; for (let i = 0; i < c; i++) G.shoot(b.x, b.cy, Math.PI / 2 + (i - (c - 1) / 2 + q * .5) * .17, 135, 11, 'eb2'); Sfx.play('eshot'); }, .3) }; },
  burst(b, k) { return { d: 4, f: every(.85 / k, () => { for (let i = 0; i < 4; i++) G.fx.push({ k: 'call', t: i * .09, fn: () => b.live && G.shoot(b.x, b.cy, angTo({ x: b.x, y: b.cy }, G.p), 215) }); Sfx.play('eshot'); }, .3) }; },
  ring(b, k) { const c = Math.round(14 + 9 * k); let o = 0; return { d: 4.4, f: every(1.15 / k, () => { o += .5; for (let i = 0; i < c; i++) G.shoot(b.x, b.cy, (i + o) / c * TAU, 112, 10); Sfx.play('eshot'); }, .3) }; },
  spiral(b, k) { const arms = k > 1.1 ? 4 : 3, s = Math.random() < .5 ? -1 : 1; let a = rnd(0, TAU); return { d: 5, f: every(.105 / k, () => { a += s * .19; for (let i = 0; i < arms; i++) G.shoot(b.x, b.cy, a + i * TAU / arms, 122, 9); }, .2) }; },
  turrets(b, k) { return { d: 4, f: every(1.05 / k, () => { for (const q of b.parts) if (q.gun && q.alive) for (let i = 0; i < 3; i++) G.fx.push({ k: 'call', t: i * .1, fn: () => q.alive && b.live && G.shoot(q.x + Math.cos(q.a) * 20, q.y + Math.sin(q.a) * 20, q.a, 185) }); Sfx.play('eshot'); if (!b.parts.some(q => q.gun && q.alive)) for (const o of [-.2, 0, .2]) G.shoot(b.x, b.cy, angTo({ x: b.x, y: b.cy }, G.p) + o, 170, 11, 'eb2'); }, .3) }; },
  missiles(b, k) { return { d: 3.4, f: every(1.5 / k, () => { for (const s of [-1, 1]) G.missileAt(b.x + s * 42, b.cy - 10, Math.PI / 2 + s * .7); Sfx.play('missile'); }, .2) }; },
  marks(b, k) { return { d: 3.8, f: every(.62 / k, () => { const c = Math.random() < .5; G.marks.push({ x: clamp(c ? G.p.x + rnd(-14, 14) : rnd(30, 330), 20, 340), y: clamp(c ? G.p.y + rnd(-14, 14) : rnd(G.H * .4, G.H - 40), 0, G.H), r: 36, t: 0, d: 1.15 }); }, .1) }; },
  laser(b, k) { let done; return { d: 3.6, f: () => { if (done) return; done = 1; const s = G.p.x > b.x ? 1 : -1; G.beams.push({ x: b.x, y: b.cy, a: Math.PI / 2 + s * .55, w: 30, t: 0, tele: 1.05, life: 1.9, rot: -s * .52, src: () => b.live && { x: b.x, y: b.cy } }); } }; },
  minions(b) { const n = G.n; return { d: 3.2, f: every(.6, () => { if (G.foes.length < 9) G.spawn({ kind: n > 60 && Math.random() < .3 ? 'kamikaze' : 'drone', m: n > 60 && Math.random() < .3 ? 'dive' : undefined, x: b.x + rnd(-60, 60), x0: b.x + rnd(-90, 90), y: b.cy - 20, v: 105, amp: 40, f: 2 }); }, .1) }; },
  wall(b, k) { return { d: 4.2, f: every(1.35 / k, () => { const gap = rnd(50, 310); for (let x = 8; x < 360; x += 19) if (Math.abs(x - gap) > 38) G.shoot(x, b.cy - 20, Math.PI / 2, 128, 11, 'eb2'); Sfx.play('eshot'); }, .3) }; },
  dash(b) { b.dash = 3; return { d: 2.6, f: every(.16, () => { for (const o of [-.5, .5]) G.shoot(b.x, b.cy, Math.PI / 2 + o, 120); }, .1) }; },
  // أنماط الوحش
  claws(b, k) { let c = 0; return { d: 5, f: every(1.45 / k, () => { const L = b.parts.filter(q => q.id === 'hand' && q.alive && !q.lunge); if (!L.length) return; const q = L[c++ % L.length]; const x = clamp(G.p.x, 34, 326), y = clamp(G.p.y, 240, G.H - 40); q.lunge = { x, y, t: 0 }; G.marks.push({ x, y, r: 44, t: 0, d: .95 }); }, .1) }; },
  sweep(b, k) { let done; return { d: 4.2, f: () => { if (done) return; done = 1; b.jaw = 3.2; for (const s of k > 1.25 ? [-1, 1] : [Math.random() < .5 ? -1 : 1]) { G.beams.push({ x: b.x, y: b.cy, a: Math.PI / 2 + s * .95, w: 34, t: 0, tele: 1.15, life: 2.1, rot: -s * (k > 1.25 ? .3 : .85), src: () => b.live && { x: b.hx, y: b.cy } }); } } }; },
  roar(b, k) { b.jaw = 4; let o = 0; const c = Math.round(18 + 6 * k); return { d: 4.4, f: every(.8 / k, () => { o += .37; for (let i = 0; i < c; i++) if ((i + Math.round(o * 3)) % 7 > 1) G.shoot(b.hx, b.cy, (i + o) / c * TAU, 128, 11, i % 2 ? 'eb' : 'eb2'); G.shake = Math.max(G.shake, 4); Sfx.play('eshot'); }, .5) }; }
};
const SPEC = {
  bomber: { art: 'bossBomber', hp: 8600, y: 125, amp: 46, cy: 70, core: [0, 55, 30], guns: [[-88, 2], [88, 2], [-46, 12], [46, 12]], pats: ['fan', 'turrets', 'ring', 'missiles', 'marks', 'wall'] },
  tank: { art: 'bossTank', ground: 1, hp: 9600, y: 150, amp: 60, cy: 60, core: [0, 0, 44], guns: [[-72, 72], [72, 72], [-72, -58], [72, -58]], pats: ['cannon', 'turrets', 'marks', 'fan', 'missiles', 'laser'] },
  heli: { art: 'bossHeli', hp: 8000, y: 135, amp: 90, cy: 80, core: [0, 30, 32], guns: [[-60, 0], [60, 0]], pats: ['burst', 'spiral', 'missiles', 'dash', 'ring', 'fan'] },
  airship: { art: 'bossShip', hp: 10400, y: 140, amp: 40, cy: 90, core: [0, 40, 42], guns: [[-46, 62], [46, 62], [-52, -30], [52, -30]], pats: ['spiral', 'minions', 'turrets', 'wall', 'laser', 'marks'] },
  ace: { art: 'ace', hp: 4300, y: 130, amp: 0, cy: 32, core: [0, 0, 26], guns: [], pats: ['burst', 'fan', 'missiles', 'dash', 'ring', 'spiral'] }
};
PAT.cannon = (b, k) => ({ d: 4.2, f: every(1.25 / k, () => { const a = b.ta; for (const s of [-1, 1]) for (const o of [-.16, 0, .16]) G.shoot(b.x + Math.cos(a) * 92 - Math.sin(a) * s * 13, b.y + Math.sin(a) * 92 + Math.cos(a) * s * 13, a + o, 190, 14, 'eshell'); G.shake = Math.max(G.shake, 5); G.boom(b.x + Math.cos(a) * 96, b.y + Math.sin(a) * 96, .5); }, .3) });

function makeBoss(I) {
  const [type, name] = I.type === 'ace' ? ['ace', ['الذئب الأحمر', 'الناب', 'الظل', 'العاصفة السوداء', 'السفّاح', 'الجليد القاتل', 'الأفعى', 'الحارس', 'المطرقة', 'قبضة دوركا'][I.region]] : I.R.boss;
  return type === 'beast' ? new Beast(name, I) : new Boss(type, name, I);
}

class Boss {
  constructor(type, name, I) {
    const s = this.s = SPEC[type]; Object.assign(this, { type, name, n: I.n, x: 180, y: -150, t: 0, phase: 0, live: false, dying: 0, ta: Math.PI / 2, ground: s.ground, pi: 0, px: 180, py: s.y });
    const hp = s.hp * hpMul(I.n) * (I.n < 20 ? .72 : 1), gh = hp * .085; this.max = hp;
    this.parts = [...s.guns.map(q => ({ part: 1, gun: 1, ox: q[0], oy: q[1], r: 15, hp: gh, max: gh, alive: true, a: Math.PI / 2, hit: 0 })), { part: 1, core: 1, ox: s.core[0], oy: s.core[1], r: s.core[2], hp, max: hp, alive: true, hit: 0 }];
    this.place();
  }
  get cy() { return this.y + this.s.cy; }
  get hp() { return this.parts[this.parts.length - 1].hp; }
  get k() { return lerp(.72, 1.22, this.n / LAST) * (1 + this.phase * .14); }
  place() { for (const q of this.parts) { q.x = this.x + q.ox; q.y = this.y + q.oy; } }
  *targets() { if (this.live) for (const q of this.parts) if (q.alive) yield q; }
  damage(q, d) {
    if (!q.alive || !this.live) return; q.hp -= d; q.hit = .06; if (q.hp > 0) { this.check(); return; }
    q.alive = false; q.hp = 0; G.shake = 10; G.boom(q.x, q.y, 1.8); G.dropCoins(q.x, q.y, 8); G.score += 800;
    if (q.core) this.die(); else { const c = this.parts[this.parts.length - 1]; c.hp = Math.max(1, c.hp - c.max * .035); if (this.parts.filter(z => z.gun && !z.alive).length % 2 === 0) G.item(q.x, q.y, G.p.power < 6 ? 'pPower' : 'pShield'); }
  }
  check() { const f = this.hp / this.max, ph = f < .33 ? 2 : f < .66 ? 1 : 0; if (ph > this.phase) { this.phase = ph; G.clearBullets(); this.cur = null; this.gap = 1.1; G.shake = 9; G.item(this.x, this.cy, 'pHeal'); Sfx.play('roar'); } }
  die() { this.live = false; this.dying = 2.6; G.clearBullets(); G.beams = []; G.p.inv = 9; for (const f of [...G.foes]) G.hitFoe(f, 1e12); G.slow = 1.2; }
  step(dt) {
    this.t += dt; const p = G.p;
    for (const q of this.parts) q.hit = Math.max(0, q.hit - dt);
    if (this.dying > 0) { this.dying -= dt; G.p.inv = 9; if (Math.random() < dt * 14) { G.boom(this.x + rnd(-90, 90), this.y + rnd(-70, 80), rnd(.8, 2)); G.shake = 8; } this.y += (this.ground ? 0 : 14) * dt; this.place(); if (this.dying <= 0) this.end(); return; }
    if (!this.live) { if (this.gone) return; this.y = lerp(this.y, this.s.y, 1.7 * dt); this.place(); if (this.t > 2.6) { this.live = true; this.gap = .6; this.bt = 0; } return; }
    this.bt += dt; this.move(dt); this.place();
    this.ta = turnTo(this.ta, angTo(this, p), 1.1 * dt); for (const q of this.parts) if (q.gun) q.a = turnTo(q.a, angTo(q, p), 2 * dt);
    if (p.alive && p.inv <= 0) for (const q of this.targets()) if (!this.ground && d2(q, p) < (q.r + 7) ** 2) { G.hurtPlayer(26 * dmgMul(this.n)); break; }
    this.think(dt);
  }
  end() { G.boom(this.x, this.y, 5); G.boom(this.x - 50, this.y + 20, 3); G.boom(this.x + 50, this.y - 10, 3); G.shake = 22; G.flash = 1; vibe(400); G.dropCoins(this.x, this.y, this.type === 'ace' ? 25 : 45); G.killed++; G.score += 5000 + this.n * 100; this.gone = true; G.win(); }
  move(dt) {
    if (this.type === 'ace') {
      if ((this.mt = (this.mt || 0) - dt) <= 0) { this.mt = rnd(.9, 1.7); this.px = rnd(50, 310); this.py = rnd(80, G.H * .34); }
      const ox = this.x; this.x = lerp(this.x, this.px, 2.4 * dt); this.y = lerp(this.y, this.py, 2.4 * dt); this.tilt = clamp((this.x - ox) / dt / 260, -1, 1); this.dash = 0; return;
    }
    if (this.dash > 0) { this.dash -= dt; const k = Math.sin(clamp(3 - this.dash, 0, 3) / 3 * Math.PI); this.y = this.s.y + k * 170; this.x = clamp(this.x + clamp(G.p.x - this.x, -90, 90) * dt, 70, 290); this.bt = Math.asin(clamp((this.x - 180) / this.s.amp, -1, 1)) / .55; return; }
    this.x = 180 + Math.sin(this.bt * .55) * this.s.amp; this.y = lerp(this.y, this.s.y + Math.sin(this.bt * .8) * 9, 2 * dt);
  }
  pats() { const L = this.s.pats, m = this.n < 20 ? 3 : this.n < 50 ? 4 : this.n < 95 ? 5 : 6; return L.slice(0, Math.min(L.length, m)); }
  think(dt) {
    if (this.gap > 0) { this.gap -= dt; return; }
    if (!this.cur) { const L = this.pats(); this.cur = PAT[L[this.pi++ % L.length]](this, this.k); this.ct = 0; }
    this.ct += dt; this.cur.f(dt, this.ct); if (this.ct > this.cur.d) { this.cur = null; this.gap = lerp(1.1, .45, this.n / LAST) - this.phase * .1; }
  }
  draw(g) {
    if (this.gone) return; const A = Art.sp, s = A[this.s.art], c = this.parts[this.parts.length - 1], hit = c.hit > 0;
    if (this.type === 'ace') { G.shade(g, s, this.x + 18, this.y + 28, Math.PI, .85, .25); G.jetFlame(g, this.x - 5, this.y - 36, 1.2); G.jetFlame(g, this.x + 5, this.y - 36, 1.2); g.save(); g.translate(this.x, this.y); g.scale(1 - Math.abs(this.tilt || 0) * .25, 1); g.rotate(Math.PI); put(g, s, 0, 0, 0, 1, hit ? s.flash : s.c); g.restore(); return; }
    const o = this.ground ? [8, 10, .4] : [26, 40, .25];
    G.shade(g, s, this.x + o[0], this.y + o[1], 0, this.ground ? 1 : .92, o[2]);
    if (this.type === 'bomber') for (const x of [46, 74, 104, 134]) for (const q of [-1, 1]) G.jetFlame(g, this.x + q * x, this.y - 32 + (134 - x) * .4 - 12, .8);
    put(g, s, this.x, this.y, 0, 1, hit ? s.flash : s.c);
    if (this.type === 'tank') { const T = A.bossTankT; G.shade(g, T, this.x + 6, this.y + 8, this.ta + Math.PI / 2, 1, .35); put(g, T, this.x, this.y, this.ta + Math.PI / 2, 1, hit ? T.flash : T.c); }
    for (const q of this.parts) if (q.gun) { if (q.alive) put(g, A.gun, q.x, q.y, q.a + Math.PI / 2, 1, q.hit > 0 ? A.gun.flash : A.gun.c); else { put(g, A.wreck, q.x, q.y); if (Math.random() < .12) G.fx.push({ k: 'smoke', x: q.x, y: q.y, vx: rnd(-8, 8), vy: -25, t: 0, l: 1, s: .8 }); } }
    if (this.type === 'heli') { put(g, A.rotor, this.x, this.y + 12, this.t * 24, 3); if (this.name === 'التوأم القاتل') put(g, A.rotor, this.x, this.y - 88, -this.t * 28, 1.5); }
    if (this.phase && this.live && Math.random() < .1 * this.phase) G.fx.push({ k: 'smoke', x: this.x + rnd(-40, 40), y: this.y + rnd(-30, 40), vx: 0, vy: -30, t: 0, l: 1.2, s: 1.2 });
  }
}

// ===== الوحش الأعظم (المرحلة 150) =====
class Beast extends Boss {
  constructor(name, I) {
    super('airship', name, I); this.type = 'beast'; this.s = { y: 120, cy: 0, amp: 24 }; this.y = -260; this.ground = 1; this.jaw = 0; this.hx = 180; this.stage = 0;
    const U = 23500 * hpMul(I.n), P = (id, ox, oy, r, f, open) => ({ part: 1, id, ox, oy, r, hp: U * f, max: U * f, alive: true, open, hit: 0 });
    this.parts = [P('hand', -118, 150, 32, .14, true), P('hand', 118, 150, 32, .14, true), P('heart', -66, -8, 27, .15, false), P('heart', 66, -8, 27, .15, false), P('head', 0, 112, 44, .42, false)];
    this.max = U; this.parts.forEach((q, i) => { q.side = i % 2 ? 1 : -1; q.x = 180 + q.ox; q.y = this.y + q.oy; });
  }
  get cy() { return this.y + 150; }
  get hp() { return this.parts.reduce((s, q) => s + Math.max(0, q.hp), 0); }
  place() {
    if (!this.parts[0].id) return; const [h1, h2] = this.parts; this.hx = this.x + Math.sin(this.t * .9) * 12 + clamp((G.p.x - this.x) * .12, -16, 16);
    for (const h of [h1, h2]) {
      let tx = this.x + h.ox + Math.sin(this.t * 1.1 + h.side) * 10, ty = this.y + h.oy + Math.cos(this.t * 1.4 + h.side * 2) * 12, v = .08;
      if (h.lunge) { const L = h.lunge; L.t += 1 / 60; if (L.t < .6) { ty -= 50; } else if (L.t < 1.15) { tx = L.x; ty = L.y - 14; v = .22; } else if (L.t > 1.4) h.lunge = null; else { tx = L.x; ty = L.y - 14; } }
      h.x = lerp(h.x, tx, v); h.y = lerp(h.y, ty, v); if (!this.live && !this.dying) { h.x = tx; h.y = ty; }
    }
    for (const q of this.parts) { if (q.id === 'heart') { q.x = this.x + q.ox; q.y = this.y + q.oy; } if (q.id === 'head') { q.x = this.hx; q.y = this.y + q.oy; } }
  }
  move() { this.x = 180 + Math.sin(this.bt * .4) * (this.stage === 2 ? 44 : 24); this.y = lerp(this.y, this.s.y + Math.sin(this.bt * .9) * 8, .04); }
  damage(q, d) {
    if (!q.alive || !this.live) return;
    if (!q.open) { q.hit = 0; if (Math.random() < .2) Sfx.play('clank'); return; }
    q.hp -= d; q.hit = .06; if (q.hp > 0) { if (q.id === 'head' && q.hp < q.max * .3 && !this.rage) { this.rage = 1; this.phase = 3; this.shift('الوحش ينزف. أجهز عليه!'); this.callAllies(); } return; }
    q.hp = 0; q.alive = false; G.boom(q.x, q.y, 3); G.shake = 16; G.dropCoins(q.x, q.y, 15); G.item(q.x, q.y, G.p.power < 6 ? 'pPower' : 'pShield'); vibe(120);
    const left = id => this.parts.some(z => z.id === id && z.alive);
    if (q.id === 'head') { this.die(); this.dying = 5; G.slow = 2; return; }
    if (this.stage === 0 && !left('hand')) { this.stage = 1; this.phase = 1; this.parts.forEach(z => { if (z.id === 'heart') z.open = true; }); this.shift('انكشف قلباه! اضرب الأفران على ظهره'); }
    else if (this.stage === 1 && !left('heart')) { this.stage = 2; this.phase = 2; this.parts[4].open = true; this.shift('تحطم درع الرأس! كل النيران على رأسه'); this.callAllies(); }
  }
  shift(msg) { G.clearBullets(); G.beams = []; this.cur = null; this.gap = 1.8; this.jaw = 1.6; G.shake = 16; Sfx.play('roar'); G.item(this.x, this.cy + 20, 'pHeal'); G.on.say?.(msg); }
  get k() { return .92 + this.stage * .1; }
  callAllies() { for (let i = 0; i < 7; i++) G.allies.push({ x: 40 + i * 47, y: G.H + 60 + Math.abs(i - 3) * 40, t: -1.4, j: i % 5 }); G.on.ally?.('كل صقور سوفاد معك!'); }
  pats() { return [['claws', 'fan', 'roar', 'claws', 'marks'], ['sweep', 'spiral', 'minions', 'wall', 'roar'], ['roar', 'sweep', 'missiles', 'spiral', 'marks', 'wall']][this.stage]; }
  step(dt) { super.step(dt); if (this.jaw > 0) this.jaw -= dt; if (this.live && this.stage > 0) { this.at = (this.at || 13) - dt; if (this.at <= 0) { this.at = 17; this.callAllies(); } } }
  end() { for (let i = 0; i < 8; i++) G.boom(this.x + rnd(-130, 130), this.y + rnd(-60, 150), rnd(2, 4)); super.end(); }
  limb(g, s, ax, ay, bx, by, hit) { const L = Math.hypot(bx - ax, by - ay), a = Math.atan2(by - ay, bx - ax) - Math.PI / 2; g.save(); g.translate(ax, ay); g.rotate(a); const k = (L + 14) / (s.h - 20); g.drawImage(s.c, -s.w / 2, -7 - 10 * k, s.w, s.h * k); if (hit) { g.globalAlpha = .3; g.drawImage(s.flash, -s.w / 2, -7 - 10 * k, s.w, s.h * k); } g.restore(); }
  draw(g) {
    if (this.gone) return; const A = Art.sp, { x, y, t } = this, F = q => q.hit > 0, [h1, h2, c1, c2, H] = this.parts;
    G.shade(g, A.bBody, x + 10, y + 20, 0, 1.03, .45);
    for (let k = 0; k < 6; k++) { const s = k % 2 ? 1 : -1, r = k >> 1; let px = x + s * (70 + r * 34), py = y - 50 + r * 26, a = s > 0 ? -.5 + r * .4 : Math.PI + .5 - r * .4; for (let i = 0; i < 11; i++) { put(g, A.bSeg, px, py, 0, 1.15 - i * .07); a += Math.sin(t * 1.7 + i * .5 + k * 1.3) * .17 + s * .05; px += Math.cos(a) * 11; py += Math.sin(a) * 11; } }
    const br = 1 + Math.sin(t * 1.9) * .012; put(g, A.bBody, x, y, 0, br, F(c1) || F(c2) ? A.bBody.flash : A.bBody.c);
    for (const c of [c1, c2]) { // القلبان
      const b = 1 + Math.sin(t * 9 + c.side) * .12;
      if (c.alive && c.open) { disc(g, c.x, c.y, 23, '#ff5a1e'); disc(g, c.x, c.y, 17 * b, '#ffb03a'); disc(g, c.x, c.y, 9 * b, '#fff7d6'); g.globalCompositeOperation = 'lighter'; put(g, A.redGlow, c.x, c.y, 0, 1.25 * b); g.globalCompositeOperation = 'source-over'; this.aimRing(g, c, 34); }
      else if (c.alive) put(g, A.bShut, c.x, c.y, 0, 1); else { disc(g, c.x, c.y, 24, '#120807'); if (Math.random() < .2) G.fx.push({ k: 'smoke', x: c.x, y: c.y, vx: 0, vy: -30, t: 0, l: 1.2, s: 1.3 }); }
    }
    for (const h of [h1, h2]) { // الذراعان
      const sx = x + h.side * 112, sy = y - 6;
      if (!h.alive) { disc(g, sx + h.side * 8, sy + 10, 17, '#5c1712', '#150d0c', 2); disc(g, sx + h.side * 9, sy + 12, 8, '#c23a22'); if (Math.random() < .15) G.fx.push({ k: 'spark', x: sx + h.side * 10, y: sy + 14, vx: rnd(-60, 60), vy: rnd(0, 90), t: 0, l: .4, s: 1 }); continue; }
      const dx = h.x - sx, dy = h.y - 18 - sy, d = Math.hypot(dx, dy) || 1, bend = Math.max(12, 58 - Math.max(0, d - 120) * .3), ex = sx + dx * .48 + h.side * bend * (dy / d), ey = sy + dy * .48 - h.side * bend * (dx / d) * .5;
      this.limb(g, A.bArm1, sx, sy, ex, ey, F(h)); this.limb(g, A.bArm2, ex, ey, h.x, h.y - 18, F(h)); put(g, A.bClaw, h.x, h.y, (h.x - ex) * -.006, 1, F(h) ? A.bClaw.flash : A.bClaw.c); disc(g, h.x, h.y - 10, 7 + Math.sin(t * 6) * 1.4, '#ff5a1e'); disc(g, h.x, h.y - 10, 3.4, '#fff3c9'); this.aimRing(g, h, 42);
    }
    const jo = this.jaw > 0 ? Math.min(1, this.jaw) * 17 : 3 + Math.sin(t * 2.2) * 2, hx = H.x, hy = H.y - 14, f = F(H), eye = this.stage === 2 ? '#fff0a0' : '#ffb02e';
    G.shade(g, A.bHead, hx + 6, hy + 14, 0, 1, .45);
    put(g, A.bJaw, hx, hy + 38 + jo, 0, 1, f ? A.bJaw.flash : A.bJaw.c);
    g.globalCompositeOperation = 'lighter'; put(g, A.redGlow, hx, hy + 40 + jo * .6, 0, .35 + jo * .05); g.globalCompositeOperation = 'source-over';
    put(g, A.bHead, hx, hy, Math.sin(t * .9) * .035, 1, f ? A.bHead.flash : A.bHead.c);
    for (const s of [-1, 1]) { g.fillStyle = eye; g.beginPath(); g.moveTo(hx + s * 14, hy + 4); g.lineTo(hx + s * 37, hy - 12); g.lineTo(hx + s * 33, hy + 1); g.lineTo(hx + s * 18, hy + 6); g.fill(); g.fillStyle = '#5b0412'; g.beginPath(); g.ellipse(hx + s * 26 + clamp((G.p.x - hx) * .02, -3, 3), hy - 1, 1.8, 6, s * .3, 0, TAU); g.fill(); disc(g, hx + s * 30, hy + 18, 2.4, eye); g.globalCompositeOperation = 'lighter'; put(g, A.redGlow, hx + s * 26, hy - 2, 0, .5 + (this.rage ? .35 : 0) + Math.sin(t * 7) * .05); g.globalCompositeOperation = 'source-over'; }
    if (H.open) this.aimRing(g, { x: hx, y: hy + 8 }, 58);
  }
  aimRing(g, c, r) { if (!this.live) return; g.save(); g.translate(c.x, c.y); g.rotate(this.t * 1.2); g.strokeStyle = 'rgba(255,228,120,.85)'; g.lineWidth = 2; g.setLineDash([r * .5, r * .55]); g.beginPath(); g.arc(0, 0, r, 0, TAU); g.stroke(); g.restore(); }
}
