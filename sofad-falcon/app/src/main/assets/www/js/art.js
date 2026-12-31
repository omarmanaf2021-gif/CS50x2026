'use strict';
// كل الرسومات تُرسم بالكود مرة واحدة ثم تُستخدم كصور جاهزة (سريع على الهاتف)
const Art = { S: 2, sp: {} };

const COL = {
  so: { a: '#f1e6c8', b: '#cdbb8e', line: '#4b4530', mark: '#0f7a6c', hot: '#f2b632' },
  dk: { a: '#5a5054', b: '#3b3337', line: '#17120f', mark: '#d8361f', hot: '#ff7a3c' }
};

function mkCanvas(w, h) { const c = document.createElement('canvas'); c.width = Math.ceil(w); c.height = Math.ceil(h); return c; }

function sprite(w, h, draw, opt = {}) {
  const S = Art.S, c = mkCanvas(w * S, h * S), g = c.getContext('2d');
  g.scale(S, S); g.translate(w / 2, h / 2); g.lineJoin = 'round'; g.lineCap = 'round';
  draw(g);
  const s = { c, w, h };
  if (!opt.plain) {
    const tint = (col, div) => {
      const t = mkCanvas(w * S / div, h * S / div), k = t.getContext('2d');
      k.drawImage(c, 0, 0, t.width, t.height); k.globalCompositeOperation = 'source-in'; k.fillStyle = col; k.fillRect(0, 0, t.width, t.height);
      return t;
    };
    s.flash = tint('#fff', 2); s.shadow = tint('#000', 2);
  }
  return s;
}

// شكل متناظر: نصف يسار فاتح ونصف يمين غامق
function sym(g, pts, a, b, line, lw = 1) {
  for (const s of [-1, 1]) {
    g.beginPath(); g.moveTo(pts[0][0] * s, pts[0][1]);
    for (let i = 1; i < pts.length; i++) g.lineTo(pts[i][0] * s, pts[i][1]);
    g.closePath(); g.fillStyle = s < 0 ? a : b; g.fill();
    if (line) { g.strokeStyle = line; g.lineWidth = lw; g.stroke(); }
  }
}
function box(g, x, y, w, h, r, fill, line, lw = 1) {
  g.beginPath(); g.roundRect(x, y, w, h, r); if (fill) { g.fillStyle = fill; g.fill(); }
  if (line) { g.strokeStyle = line; g.lineWidth = lw; g.stroke(); }
}
function disc(g, x, y, r, fill, line, lw = 1) {
  g.beginPath(); g.arc(x, y, r, 0, TAU); if (fill) { g.fillStyle = fill; g.fill(); }
  if (line) { g.strokeStyle = line; g.lineWidth = lw; g.stroke(); }
}
function markSofad(g, x, y, r) { disc(g, x, y, r, '#f8f1dc'); g.fillStyle = COL.so.mark; g.beginPath(); g.moveTo(x, y - r * .75); g.lineTo(x + r * .75, y); g.lineTo(x, y + r * .75); g.lineTo(x - r * .75, y); g.fill(); }
function markDorka(g, x, y, r) { g.fillStyle = COL.dk.mark; g.fillRect(x - r, y - r, r * 2, r * 2); g.fillStyle = '#17120f'; g.beginPath(); for (let i = 0; i < 3; i++) { const k = x - r + i * r * 2 / 3; g.moveTo(k, y - r); g.lineTo(k + r * 2 / 3, y - r); g.lineTo(k + r / 3, y + r * .55); } g.fill(); }
function glowDot(r, core, mid) {
  return sprite(r * 2, r * 2, g => { const q = g.createRadialGradient(0, 0, 0, 0, 0, r); q.addColorStop(0, core); q.addColorStop(.35, mid); q.addColorStop(1, 'rgba(0,0,0,0)'); g.fillStyle = q; g.fillRect(-r, -r, r * 2, r * 2); }, { plain: 1 });
}

const JET_LOOK = [
  { a: '#f1e6c8', b: '#cbb88a', m: '#0f7a6c', wing: [[5, -4], [22, 12], [22, 17], [6, 14]], tail: [[4, 13], [11, 21], [11, 25], [4, 22]] },
  { a: '#dfe7e4', b: '#a7b8b5', m: '#c96a1b', wing: [[4, -12], [12, 2], [23, 10], [20, 16], [5, 15]], tail: [[4, 15], [9, 25], [6, 26], [3, 22]] },
  { a: '#f0c456', b: '#bd8a24', m: '#5b3410', wing: [[5, -8], [25, 2], [26, 9], [6, 14]], tail: [[4, 14], [13, 20], [13, 24], [4, 23]] },
  { a: '#7fa9b8', b: '#4c7484', m: '#f4efe0', wing: [[5, 2], [24, -6], [25, -1], [7, 15]], tail: [[4, 12], [12, 22], [10, 25], [4, 21]] },
  { a: '#fbf7ea', b: '#d3dcc9', m: '#0f7a6c', wing: [[4, -14], [10, -4], [26, 14], [18, 15], [12, 20], [5, 17]], tail: [[3, 16], [8, 26], [5, 26], [2, 22]] }
];
function drawJet(g, i) {
  const L = JET_LOOK[i], ln = '#3c3826';
  sym(g, L.wing, L.a, L.b, ln, .8);
  sym(g, L.tail, L.a, L.b, ln, .8);
  for (const s of [-1, 1]) { // شريط الجناح والصواريخ
    const w = L.wing, q = w[Math.floor(w.length / 2)];
    g.save(); g.beginPath(); g.moveTo(w[0][0] * s, w[0][1]); w.forEach(p => g.lineTo(p[0] * s, p[1])); g.closePath(); g.clip();
    g.strokeStyle = L.m; g.lineWidth = 3; g.beginPath(); g.moveTo((q[0] - 5) * s, -30); g.lineTo((q[0] - 5) * s, 30); g.stroke(); g.restore();
    box(g, 12.2 * s - 1.1, 1, 2.2, 11, 1, '#efe9da', ln, .6); g.fillStyle = '#d8361f'; g.fillRect(12.2 * s - 1.1, 1.6, 2.2, 2);
  }
  sym(g, [[0, -27], [2, -21], [3.6, -12], [5.6, -5], [6.4, 4], [6, 16], [4.4, 22], [0, 22]], L.a, L.b, ln, .9);
  box(g, -4.4, 19, 3.8, 5, 1, '#4a4a48', ln, .6); box(g, .6, 19, 3.8, 5, 1, '#333', ln, .6);
  g.fillStyle = L.m; g.beginPath(); g.moveTo(0, -27); g.lineTo(1.9, -21.5); g.lineTo(-1.9, -21.5); g.fill();
  const q = g.createLinearGradient(-3, -14, 3, -2); q.addColorStop(0, '#bfeaf2'); q.addColorStop(.5, '#2b6f84'); q.addColorStop(1, '#123844');
  g.beginPath(); g.ellipse(0, -9, 2.7, 6.6, 0, 0, TAU); g.fillStyle = q; g.fill(); g.strokeStyle = ln; g.lineWidth = .7; g.stroke();
  markSofad(g, 0, 8, 3.4);
}

function treads(g, w, h, off = 0) {
  for (const s of [-1, 1]) {
    box(g, s * w / 2 - 3.5, -h / 2, 7, h, 2, '#1d1917', '#0c0a09', .8);
    g.strokeStyle = '#4a423c'; g.lineWidth = 1.1; g.beginPath(); for (let y = -h / 2 + 2 + off; y < h / 2 - 1; y += 3.4) { g.moveTo(s * w / 2 - 3, y); g.lineTo(s * w / 2 + 3, y); } g.stroke();
  }
}

Art.build = function (S) {
  Art.S = S; const A = Art.sp = {}, D = COL.dk;
  A.jets = JET_LOOK.map((_, i) => sprite(58, 60, g => drawJet(g, i)));
  A.wingman = sprite(24, 26, g => { sym(g, [[2, -3], [10, 5], [10, 8], [2, 7]], '#f1e6c8', '#cbb88a', '#3c3826', .7); sym(g, [[0, -11], [2.6, -3], [2.6, 8], [0, 10]], '#0f7a6c', '#0b594f', '#3c3826', .7); disc(g, 0, -2, 1.5, '#bfeaf2'); });
  A.allyJet = A.jets[0];

  // --- طائرات دوركا (المقدمة لأعلى) ---
  A.drone = sprite(30, 28, g => {
    g.strokeStyle = D.line; g.lineWidth = 3; g.beginPath(); g.moveTo(-9, -7); g.lineTo(9, 7); g.moveTo(9, -7); g.lineTo(-9, 7); g.stroke();
    for (const [x, y] of [[-9, -7], [9, -7], [-9, 7], [9, 7]]) { disc(g, x, y, 5, 'rgba(25,18,16,.55)', '#8d7f7a', .8); disc(g, x, y, 1.4, D.mark); }
    sym(g, [[0, -9], [4.5, -4], [4.5, 5], [0, 8]], D.a, D.b, D.line); disc(g, 0, -3, 2.2, '#ffb09a', D.mark, 1.2);
  });
  A.fighter = sprite(46, 46, g => {
    sym(g, [[4, -2], [19, 8], [20, 14], [5, 12]], D.a, D.b, D.line);
    sym(g, [[3, 12], [10, 18], [9, 21], [3, 18]], D.a, D.b, D.line);
    for (const s of [-1, 1]) { g.fillStyle = D.mark; g.beginPath(); g.moveTo(14 * s, 4.6); g.lineTo(18.6 * s, 8); g.lineTo(19.4 * s, 13.4); g.lineTo(14.8 * s, 12.8); g.fill(); }
    sym(g, [[0, -21], [2.6, -13], [5, -4], [5.4, 12], [3.4, 19], [0, 19]], '#6d6166', '#443a3f', D.line);
    g.beginPath(); g.ellipse(0, -7, 2.3, 5, 0, 0, TAU); g.fillStyle = '#ff9a55'; g.fill(); g.strokeStyle = D.line; g.lineWidth = .8; g.stroke();
    markDorka(g, 0, 6, 2.8);
  });
  A.kamikaze = sprite(34, 40, g => {
    sym(g, [[2, 0], [13, 13], [12, 17], [2, 12]], '#8c2a1b', '#611a10', D.line);
    sym(g, [[0, -18], [4, -10], [4.6, 10], [2.6, 16], [0, 16]], '#d8a23a', '#a4701c', D.line);
    g.fillStyle = D.line; for (let y = -6; y < 10; y += 6) { g.beginPath(); g.moveTo(-4, y + 3); g.lineTo(4, y); g.lineTo(4, y + 2.6); g.lineTo(-4, y + 5.6); g.fill(); }
    disc(g, 0, -12, 2.6, D.mark, D.line, .8);
  });
  A.heli = sprite(40, 62, g => {
    sym(g, [[0, 8], [2.4, 8], [1.8, 27], [0, 27]], D.a, D.b, D.line); box(g, -7, 24, 14, 3, 1, D.b, D.line); g.fillStyle = D.mark; g.fillRect(-2, 21, 4, 7);
    for (const s of [-1, 1]) { box(g, s * 13 - 3, -7, 6, 13, 2, '#2c2528', D.line); disc(g, s * 13, -6, 1.6, D.hot); g.strokeStyle = D.line; g.lineWidth = 3; g.beginPath(); g.moveTo(s * 5, 0); g.lineTo(s * 11, 0); g.stroke(); }
    sym(g, [[0, -21], [5, -16], [7.6, -6], [7, 6], [3.6, 12], [0, 12]], '#6b6056', '#463d36', D.line);
    g.beginPath(); g.ellipse(0, -13, 4.2, 5, 0, 0, TAU); g.fillStyle = '#ff9a55'; g.fill(); g.stroke(); markDorka(g, 0, 5, 3); disc(g, 0, -2, 2.4, '#17120f');
  });
  A.rotor = sprite(56, 56, g => { g.fillStyle = 'rgba(20,14,12,.16)'; disc(g, 0, 0, 27, 'rgba(20,14,12,.13)'); g.strokeStyle = 'rgba(20,14,12,.75)'; g.lineWidth = 2.6; g.beginPath(); g.moveTo(-27, 0); g.lineTo(27, 0); g.moveTo(0, -27); g.lineTo(0, 27); g.stroke(); disc(g, 0, 0, 3, '#8d7f7a'); }, { plain: 1 });
  A.bomber = sprite(92, 70, g => {
    sym(g, [[6, -12], [42, 6], [44, 14], [40, 14], [7, 12]], D.a, D.b, D.line, 1.2);
    for (const x of [17, 29]) for (const s of [-1, 1]) { box(g, s * x - 3.6, -7 + (x - 17) * .5, 7.2, 14, 3, '#2a2326', D.line); disc(g, s * x, -6 + (x - 17) * .5, 2.4, '#8d7f7a'); }
    sym(g, [[3, 20], [17, 27], [17, 31], [3, 30]], D.a, D.b, D.line);
    sym(g, [[0, -33], [5, -28], [7.6, -16], [7.6, 16], [4, 32], [0, 32]], '#6d6166', '#443a3f', D.line, 1.2);
    for (const s of [-1, 1]) markDorka(g, s * 36, 10, 3); g.beginPath(); g.ellipse(0, -25, 4, 5, 0, 0, TAU); g.fillStyle = '#ff9a55'; g.fill(); g.strokeStyle = D.line; g.stroke();
    disc(g, 0, -4, 4.6, '#2a2326', '#8d7f7a'); g.fillStyle = D.mark; g.fillRect(-7.4, 8, 14.8, 3);
  });
  A.stealth = sprite(54, 40, g => {
    sym(g, [[0, -17], [26, 13], [18, 10], [12, 16], [6, 10], [0, 15]], '#3d3a4d', '#26242f', '#0d0c12', 1.1);
    g.strokeStyle = '#ff4a5e'; g.lineWidth = 1.3; g.beginPath(); g.moveTo(-23, 11); g.lineTo(0, -14); g.lineTo(23, 11); g.stroke(); sym(g, [[0, -9], [3, -3], [0, 2]], '#ff6b7c', '#c22a3e');
  });
  A.ace = sprite(74, 76, g => {
    sym(g, [[6, -8], [34, -18], [35, -11], [12, 18]], '#7d1c12', '#54110a', D.line, 1.2);
    sym(g, [[5, 16], [18, 30], [15, 34], [5, 28]], '#7d1c12', '#54110a', D.line, 1.2);
    sym(g, [[0, -36], [4, -24], [8, -8], [8.6, 20], [5, 32], [0, 32]], '#4a4145', '#2b2427', D.line, 1.3);
    for (const s of [-1, 1]) { g.fillStyle = '#e9c25a'; g.beginPath(); g.moveTo(24 * s, -14.4); g.lineTo(28 * s, -15.8); g.lineTo(24 * s, -1); g.lineTo(20 * s, 6); g.fill(); box(g, s * 13 - 1.8, -20, 3.6, 18, 1.5, '#2a2326', D.line); }
    g.beginPath(); g.ellipse(0, -14, 3.4, 8, 0, 0, TAU); g.fillStyle = '#ffd36b'; g.fill(); g.stroke(); markDorka(g, 0, 10, 5);
  });

  // --- الأرض ---
  A.tank = sprite(36, 42, g => { treads(g, 24, 36); sym(g, [[0, -17], [9, -15], [10, 14], [7, 17], [0, 17]], '#6f6553', '#4f4739', D.line); g.strokeStyle = '#3a3429'; g.lineWidth = 1; for (let i = -3; i < 4; i += 2) { g.beginPath(); g.moveTo(i * 2, 10); g.lineTo(i * 2, 15); g.stroke(); } box(g, -8, -15, 16, 3, 1, D.mark); });
  A.tankT = sprite(20, 48, g => { box(g, -1.8, -23, 3.6, 20, 1, '#2f2a22', D.line, .8); box(g, -2.8, -24, 5.6, 5, 1, '#2f2a22', D.line, .8); sym(g, [[0, -9], [6, -7], [8, 2], [5, 9], [0, 9]], '#857a63', '#5d5443', D.line); disc(g, -2.4, 2, 2.6, '#3a3429', D.line, .8); });
  A.heavy = sprite(48, 56, g => { treads(g, 34, 50); sym(g, [[0, -24], [13, -21], [14.4, 20], [10, 24], [0, 24]], '#5a5054', '#3b3337', D.line, 1.2); for (const s of [-1, 1]) { box(g, s * 11 - 2, -14, 4, 30, 1, D.mark); } });
  A.heavyT = sprite(30, 62, g => { for (const s of [-1, 1]) { box(g, s * 4 - 2, -30, 4, 26, 1, '#241e20', D.line, .8); box(g, s * 4 - 3, -31, 6, 6, 1, '#241e20', D.line, .8); } sym(g, [[0, -11], [10, -8], [12, 4], [8, 12], [0, 12]], '#776a6f', '#4b4145', D.line, 1.2); markDorka(g, 0, 3, 3.6); });
  A.aa = sprite(38, 46, g => { treads(g, 26, 40); sym(g, [[0, -20], [10, -20], [11, 18], [0, 20]], '#7a5a3c', '#573e28', D.line); box(g, -8, -18, 16, 8, 2, '#ff9a55', D.line); });
  A.aaT = sprite(28, 34, g => { box(g, -11, -12, 22, 24, 2, '#3b3337', D.line); for (const x of [-7, 0, 7]) { box(g, x - 2.4, -14, 4.8, 22, 2, '#d9cfc0', D.line, .7); g.fillStyle = D.mark; g.beginPath(); g.moveTo(x - 2.4, -12); g.lineTo(x, -16); g.lineTo(x + 2.4, -12); g.fill(); } });
  A.bunker = sprite(50, 50, g => { g.beginPath(); for (let i = 0; i < 8; i++) { const a = i / 8 * TAU + TAU / 16; g.lineTo(Math.cos(a) * 22, Math.sin(a) * 22); } g.closePath(); const q = g.createLinearGradient(-20, -20, 20, 20); q.addColorStop(0, '#a39c90'); q.addColorStop(1, '#5e574d'); g.fillStyle = q; g.fill(); g.strokeStyle = D.line; g.lineWidth = 1.4; g.stroke(); disc(g, 0, 0, 13, '#4b453d', D.line, 1.2); for (let i = 0; i < 4; i++) { const a = i / 4 * TAU; disc(g, Math.cos(a) * 17.6, Math.sin(a) * 17.6, 1.8, D.mark); } });
  A.bunkerT = sprite(26, 56, g => { box(g, -3, -26, 6, 24, 1, '#2b2623', D.line); box(g, -4, -27, 8, 5, 1, '#2b2623', D.line); disc(g, 0, 0, 9, '#7d7468', D.line, 1.2); disc(g, 0, 0, 3.5, D.mark, D.line, .8); });
  A.depot = sprite(66, 58, g => { box(g, -31, -27, 62, 54, 3, '#6b6357', '#2c2720', 1.4); g.fillStyle = '#e0b13c'; for (let i = -28; i < 28; i += 8) g.fillRect(i, -26, 4, 2.6), g.fillRect(i, 23.4, 4, 2.6); for (const [x, y] of [[-15, -9], [15, -9], [-15, 12], [15, 12]]) { const q = g.createRadialGradient(x - 4, y - 4, 1, x, y, 11); q.addColorStop(0, '#f0745a'); q.addColorStop(1, '#8a2414'); disc(g, x, y, 10.4, q, D.line, 1.2); disc(g, x, y, 3, '#4d130a'); } g.strokeStyle = '#2c2720'; g.lineWidth = 2; g.beginPath(); g.moveTo(-15, 1); g.lineTo(-15, 2); g.moveTo(-5, -9); g.lineTo(5, -9); g.moveTo(-5, 12); g.lineTo(5, 12); g.stroke(); });
  A.truck = sprite(28, 50, g => { for (const y of [-13, 6, 15]) for (const s of [-1, 1]) box(g, s * 10 - 2, y - 4, 4, 8, 1, '#1d1917'); box(g, -9, -8, 18, 30, 2, '#e9dfc3', '#4b4530'); g.strokeStyle = '#b7a87c'; g.lineWidth = 1.2; for (let y = -3; y < 20; y += 5) { g.beginPath(); g.moveTo(-8.5, y); g.quadraticCurveTo(0, y - 2, 8.5, y); g.stroke(); } sym(g, [[0, -22], [7, -20], [8, -9], [0, -9]], '#17917f', '#0f6b5e', '#0a3f37'); box(g, -6, -17, 12, 4, 1, '#bfeaf2'); markSofad(g, 0, 7, 5); });
  A.scorch = [0, 1].map(k => sprite(70, 70, g => { const r = RNG(k + 5); for (let i = 0; i < 26; i++) { const a = r() * TAU, d = r() * 22; const R = r.range(4, 13), q = g.createRadialGradient(Math.cos(a) * d, Math.sin(a) * d, 0, Math.cos(a) * d, Math.sin(a) * d, R); q.addColorStop(0, 'rgba(18,12,9,.42)'); q.addColorStop(1, 'rgba(18,12,9,0)'); g.fillStyle = q; g.fillRect(-35, -35, 70, 70); } }, { plain: 1 }));

  // --- ذخائر ومؤثرات ---
  A.shot = sprite(10, 26, g => { const q = g.createLinearGradient(0, -12, 0, 12); q.addColorStop(0, '#fffbe0'); q.addColorStop(.5, '#ffd84a'); q.addColorStop(1, 'rgba(255,150,20,0)'); g.fillStyle = q; g.beginPath(); g.ellipse(0, 0, 3.4, 12, 0, 0, TAU); g.fill(); box(g, -1.2, -11, 2.4, 10, 1.2, '#fff'); }, { plain: 1 });
  A.shot2 = sprite(14, 32, g => { const q = g.createLinearGradient(0, -15, 0, 15); q.addColorStop(0, '#fff'); q.addColorStop(.45, '#7ff0d2'); q.addColorStop(1, 'rgba(15,122,108,0)'); g.fillStyle = q; g.beginPath(); g.ellipse(0, 0, 5, 15, 0, 0, TAU); g.fill(); box(g, -1.8, -14, 3.6, 12, 1.8, '#fff'); }, { plain: 1 });
  A.miniShot = sprite(6, 16, g => { box(g, -1.4, -7, 2.8, 13, 1.4, '#8ff0dc'); box(g, -.7, -7, 1.4, 7, .7, '#fff'); }, { plain: 1 });
  A.eb = sprite(16, 16, g => { disc(g, 0, 0, 7.4, 'rgba(255,40,60,.35)'); disc(g, 0, 0, 5.4, '#ff2f4a', '#5b0412', 1); disc(g, 0, 0, 2.7, '#fff'); }, { plain: 1 });
  A.eb2 = sprite(22, 22, g => { disc(g, 0, 0, 10.4, 'rgba(255,90,20,.35)'); disc(g, 0, 0, 8, '#ff7a1e', '#571a02', 1.2); disc(g, 0, 0, 4.2, '#fff3c9'); }, { plain: 1 });
  A.eshell = sprite(12, 22, g => { g.beginPath(); g.moveTo(0, -10); g.quadraticCurveTo(5, -5, 4, 8); g.lineTo(-4, 8); g.quadraticCurveTo(-5, -5, 0, -10); g.fillStyle = '#ff2f4a'; g.fill(); g.strokeStyle = '#5b0412'; g.lineWidth = 1; g.stroke(); box(g, -1.4, -6, 2.8, 10, 1.4, '#fff'); }, { plain: 1 });
  A.emissile = sprite(16, 30, g => { sym(g, [[2, 4], [7, 11], [2, 10]], '#d8361f', '#8f1d0e', D.line, .8); sym(g, [[0, -13], [3, -8], [3, 10], [0, 11]], '#efe9da', '#b9ae9a', D.line, .9); g.fillStyle = D.mark; g.beginPath(); g.moveTo(0, -13); g.lineTo(3, -7.6); g.lineTo(-3, -7.6); g.fill(); });
  A.missile = sprite(12, 26, g => { sym(g, [[1.6, 4], [5.4, 10], [1.6, 9]], '#17917f', '#0f6b5e', '#0a3f37', .7); sym(g, [[0, -12], [2.4, -7], [2.4, 9], [0, 10]], '#fffaf0', '#d6cba9', '#3c3826', .7); }, { plain: 1 });
  A.flame = glowDot(14, 'rgba(255,255,240,1)', 'rgba(255,176,50,.75)');
  A.fire = glowDot(30, 'rgba(255,250,215,1)', 'rgba(255,128,30,.8)');
  A.spark = glowDot(9, 'rgba(255,255,255,1)', 'rgba(255,214,90,.8)');
  A.redGlow = glowDot(40, 'rgba(255,190,170,.95)', 'rgba(255,40,30,.5)');
  A.smoke = sprite(48, 48, g => { const r = RNG(9); for (let i = 0; i < 12; i++) { const a = r() * TAU, d = r() * 10, x = Math.cos(a) * d, y = Math.sin(a) * d, R = r.range(8, 13), q = g.createRadialGradient(x, y, 0, x, y, R); q.addColorStop(0, 'rgba(58,50,46,.34)'); q.addColorStop(1, 'rgba(58,50,46,0)'); g.fillStyle = q; g.fillRect(-24, -24, 48, 48); } }, { plain: 1 });
  A.cloud = [0, 1].map(k => sprite(240, 130, g => { const r = RNG(k + 31); for (let i = 0; i < 26; i++) { const x = r.range(-75, 75), y = r.range(-22, 22) * (1 - Math.abs(x) / 110), R = r.range(18, 40), q = g.createRadialGradient(x, y, 0, x, y, R); q.addColorStop(0, 'rgba(255,255,255,.16)'); q.addColorStop(1, 'rgba(255,255,255,0)'); g.fillStyle = q; g.fillRect(-120, -65, 240, 130); } }, { plain: 1 }));

  // --- غنائم ---
  const crate = (col, ic) => sprite(32, 32, g => { box(g, -13, -13, 26, 26, 6, col, '#2a2418', 1.6); box(g, -13, -13, 26, 9, 6, 'rgba(255,255,255,.25)'); g.strokeStyle = g.fillStyle = '#fffaf0'; g.lineWidth = 3.4; ic(g); });
  A.pPower = crate('#d98a12', g => { g.beginPath(); g.moveTo(-6, 1); g.lineTo(0, -6); g.lineTo(6, 1); g.moveTo(-6, 8); g.lineTo(0, 1); g.lineTo(6, 8); g.stroke(); });
  A.pHeal = crate('#c43c2c', g => { g.beginPath(); g.moveTo(0, -6); g.lineTo(0, 7); g.moveTo(-6.5, .5); g.lineTo(6.5, .5); g.stroke(); });
  A.pShield = crate('#17768c', g => { g.beginPath(); g.moveTo(0, -7); g.lineTo(6.5, -4); g.quadraticCurveTo(6.5, 5, 0, 8.4); g.quadraticCurveTo(-6.5, 5, -6.5, -4); g.closePath(); g.fill(); });
  A.pBomb = crate('#4b5a2a', g => { disc(g, 0, 2, 5.6, '#fffaf0'); g.lineWidth = 2; g.beginPath(); g.moveTo(3, -3); g.lineTo(6, -7); g.stroke(); });
  A.coin = sprite(16, 16, g => { disc(g, 0, 0, 6.6, '#f2b632', '#7a4f08', 1.3); disc(g, 0, 0, 3.8, null, '#fff0b8', 1.3); });
  buildBossArt(A);
};

// رسم صورة: مركز (x,y)، زاوية، حجم
// c === s.flash: نرسم الأصل ثم وميضًا شفافًا فوقه
function put(g, s, x, y, rot = 0, sc = 1, c = s.c) {
  if (c && c === s.flash) { put(g, s, x, y, rot, sc); const o = g.globalAlpha; g.globalAlpha = o * (s.w > 100 ? .2 : .5); put(g, { w: s.w, h: s.h, c: s.flash }, x, y, rot, sc); g.globalAlpha = o; return; }
  if (rot === 0) { g.drawImage(c, x - s.w * sc / 2, y - s.h * sc / 2, s.w * sc, s.h * sc); return; }
  g.save(); g.translate(x, y); g.rotate(rot); g.drawImage(c, -s.w * sc / 2, -s.h * sc / 2, s.w * sc, s.h * sc); g.restore();
}
