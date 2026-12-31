'use strict';
// تضاريس المناطق العشر. الشريط يتكرر بلا فواصل كل 1920 وحدة
const Terrain = {
  L: 1920, W: 360, kind: '', chunks: [], CH: 480,
  roadX(y) { const t = TAU * y / this.L; return 180 + 58 * Math.sin(t) + 26 * Math.sin(2 * t + 1); },
  P: {
    beach: ['#d9bf87', '#cdb074', '#e6d3a3', '#b89a63'], farm: ['#9aa24a', '#87933d', '#b9b45c', '#a88f58'],
    forest: ['#5d7a3c', '#4e6a33', '#6d8a48', '#8f7c4e'], desert: ['#d3a565', '#c39353', '#e0b97c', '#b58a55'],
    city: ['#a79c88', '#988c78', '#b5aa95', '#6b665e'], snow: ['#dfe6e8', '#c9d4d9', '#eef3f4', '#a3a9a9'],
    canyon: ['#b5683d', '#a05632', '#c97d4c', '#8d5232'], waste: ['#6a6158', '#5b534b', '#776d62', '#48423c'],
    factory: ['#6d6a66', '#5f5c59', '#7a7772', '#3f3d3b'], lava: ['#3d3230', '#332927', '#4a3d39', '#5a4c46']
  },
  feats: {},
  // قائمة العناصر ثابتة لكل منطقة
  build(kind) {
    if (this.feats[kind]) return this.feats[kind];
    const r = RNG(kind.length * 77 + kind.charCodeAt(0)), F = [], L = this.L, P = this.P[kind];
    const add = (y, h, z, draw) => F.push({ y, h, z, draw });
    const clear = (x, y, m) => Math.abs(x - this.roadX(y)) > m;
    for (let i = 0; i < 120; i++) { const x = r() * 360, y = r() * L, R = r.range(25, 95), c = r.pick([P[1], P[2]]); add(y, R, 0, g => { const q = g.createRadialGradient(x, 0, 0, x, 0, R); q.addColorStop(0, c + 'aa'); q.addColorStop(1, c + '00'); g.fillStyle = q; g.fillRect(x - R, -R, R * 2, R * 2); }); }
    for (let i = 0; i < 260; i++) { const x = r() * 360, y = r() * L, s = r.range(.6, 1.8), c = r() < .5 ? 'rgba(0,0,0,.12)' : 'rgba(255,255,255,.14)'; add(y, 3, 0, g => { g.fillStyle = c; g.fillRect(x, 0, s * 2, s); }); }
    const tree = (x, y, R, c1, c2) => add(y, R + 8, 5, g => { disc(g, x + R * .4, R * .45, R, 'rgba(0,0,0,.24)'); disc(g, x, 0, R, c1); disc(g, x - R * .25, -R * .28, R * .62, c2); });
    const pine = (x, y, R) => add(y, R + 8, 5, g => { disc(g, x + R * .5, R * .5, R * .8, 'rgba(20,30,50,.22)'); for (let k = 0; k < 3; k++) { g.beginPath(); for (let i = 0; i < 14; i++) { const a = i / 14 * TAU + k, q = (i % 2 ? .62 : 1) * R * (1 - k * .3); g.lineTo(x + Math.cos(a) * q, Math.sin(a) * q); } g.closePath(); g.fillStyle = ['#2f5244', '#3f6a57', '#f4f8f8'][k]; g.fill(); } });
    const palm = (x, y, R) => add(y, R + 8, 5, g => { for (const [o, c] of [[4, 'rgba(0,0,0,.2)'], [0, '#5d7f35']]) { g.strokeStyle = c; g.lineWidth = 3.4; g.lineCap = 'round'; for (let i = 0; i < 7; i++) { const a = i / 7 * TAU + x; g.beginPath(); g.moveTo(x + o, o); g.quadraticCurveTo(x + o + Math.cos(a) * R * .7, o + Math.sin(a) * R * .7, x + o + Math.cos(a + .35) * R, o + Math.sin(a + .35) * R); g.stroke(); } } disc(g, x, 0, 2, '#8a6a35'); });
    const rock = (x, y, R, c1, c2) => { const n = r.int(5, 8), p = [...Array(n)].map((_, i) => [Math.cos(i / n * TAU) * R * r.range(.7, 1.1), Math.sin(i / n * TAU) * R * r.range(.6, 1)]); add(y, R * 1.6, 4, g => { const path = (o) => { g.beginPath(); p.forEach(q => g.lineTo(x + q[0] + o, q[1] + o)); g.closePath(); }; path(R * .25); g.fillStyle = 'rgba(0,0,0,.25)'; g.fill(); path(0); g.fillStyle = c1; g.fill(); g.save(); g.clip(); g.fillStyle = c2; g.beginPath(); g.ellipse(x - R * .4, -R * .4, R * .8, R * .6, -.5, 0, TAU); g.fill(); g.restore(); }); };
    const house = (x, y, w, h, roof, dark, dome) => add(y, h + 14, 4, g => { g.fillStyle = 'rgba(0,0,0,.28)'; g.fillRect(x - w / 2 + 6, -h / 2 + 7, w, h); g.fillStyle = roof; g.fillRect(x - w / 2, -h / 2, w, h); g.fillStyle = dark; g.fillRect(x, -h / 2, w / 2, h); g.strokeStyle = 'rgba(0,0,0,.35)'; g.lineWidth = 1; g.strokeRect(x - w / 2, -h / 2, w, h); if (dome === 1) { disc(g, x, 0, w * .28, '#0f7a6c', 'rgba(0,0,0,.4)'); disc(g, x - w * .08, -w * .08, w * .12, '#5fb8a7'); } else if (dome === 2) { g.fillStyle = 'rgba(20,14,10,.55)'; g.beginPath(); g.ellipse(x + w * .1, h * .05, w * .3, h * .24, .4, 0, TAU); g.fill(); } else { g.fillStyle = 'rgba(255,255,255,.3)'; g.fillRect(x - w / 2 + 4, -h / 2 + 4, 6, 5); } });
    const crater = (x, y, R) => add(y, R + 4, 2, g => { disc(g, x, 0, R, 'rgba(0,0,0,.18)'); disc(g, x + 1.5, 1.5, R * .72, 'rgba(0,0,0,.3)'); g.strokeStyle = 'rgba(255,255,255,.16)'; g.lineWidth = 1.4; g.beginPath(); g.arc(x, 0, R, .6, 2.4); g.stroke(); });
    const scat = (n, m, fn) => { for (let i = 0; i < n; i++) { const x = r() * 360, y = r() * L; if (clear(x, y, m)) fn(x, y); } };
    if (kind === 'farm') {
      for (let y = 0; y < L; y += 96) for (let k = 0; k < 4; k++) { if (r() < .22) continue; const x = k * 94 - 8, w = r.range(76, 90), h = r.range(70, 90), c = r.pick(['#c9a53f', '#b99a35', '#7f8f38', '#d8b955', '#6d8436']), dir = r() < .5; add(y + 48, 60, 1, g => { g.fillStyle = c; g.fillRect(x, -h / 2, w, h); g.strokeStyle = 'rgba(0,0,0,.1)'; g.lineWidth = 2; g.beginPath(); for (let i = 5; i < (dir ? w : h); i += 7) { if (dir) { g.moveTo(x + i, -h / 2); g.lineTo(x + i, h / 2); } else { g.moveTo(x, -h / 2 + i); g.lineTo(x + w, -h / 2 + i); } } g.stroke(); g.strokeStyle = '#5f7030'; g.lineWidth = 3; g.strokeRect(x, -h / 2, w, h); }); }
      scat(26, 52, (x, y) => house(x, y, r.range(24, 36), r.range(20, 30), '#a8543a', '#8b412b', r() < .3 ? 2 : 0)); scat(60, 34, (x, y) => tree(x, y, r.range(6, 11), '#5a7430', '#7c9845'));
    } else if (kind === 'forest') { scat(330, 36, (x, y) => tree(x, y, r.range(9, 19), r.pick(['#3d5a28', '#466630', '#34502a']), r.pick(['#587c38', '#678d42', '#4f7138']))); }
    else if (kind === 'beach') { scat(48, 34, (x, y) => x > 120 && palm(x, y, r.range(13, 20))); scat(22, 40, (x, y) => x > 130 && house(x, y, r.range(24, 38), r.range(22, 32), '#efe6d2', '#d8ccb1', r() < .25 ? 1 : 0)); scat(20, 30, (x, y) => rock(x, y, r.range(5, 11), '#8f7a55', '#ab9670')); }
    else if (kind === 'desert') { for (let i = 0; i < 46; i++) { const x = r() * 360, y = r() * L, w = r.range(50, 130); add(y, 40, 1, g => { g.beginPath(); g.moveTo(x - w / 2, 8); g.quadraticCurveTo(x, -26, x + w / 2, 8); g.quadraticCurveTo(x, -8, x - w / 2, 8); g.fillStyle = 'rgba(110,65,20,.26)'; g.fill(); g.strokeStyle = 'rgba(255,238,200,.5)'; g.lineWidth = 1.5; g.beginPath(); g.moveTo(x - w / 2, 8); g.quadraticCurveTo(x, -26, x + w / 2, 8); g.stroke(); }); } scat(30, 32, (x, y) => rock(x, y, r.range(6, 15), '#9a7040', '#b98c57')); scat(12, 32, (x, y) => palm(x, y, 15)); }
    else if (kind === 'city') { for (let y = 0; y < L; y += 58) for (let x = 26; x < 360; x += 56) { const yy = y + 29, xx = x + r.range(-3, 3); if (!clear(xx, yy, 48)) continue; const w = r.range(36, 48), h = r.range(36, 48), c = r.pick([['#d6c7a6', '#bfae8a'], ['#c9b591', '#b19c76'], ['#e0d6bf', '#c8bca1'], ['#b98f6c', '#a07756']]); house(xx, yy, w, h, c[0], c[1], r() < .16 ? 1 : r() < .28 ? 2 : 0); } scat(40, 30, (x, y) => tree(x, y, 6, '#5a7430', '#7c9845')); }
    else if (kind === 'snow') { for (let i = 0; i < 24; i++) { const x = r.pick([r.range(-10, 90), r.range(270, 370)]), y = r() * L, w = r.range(60, 110); add(y, w, 2, g => { g.beginPath(); g.moveTo(x - w / 2, w * .4); g.lineTo(x - w * .1, -w * .5); g.lineTo(x + w * .08, w * .4); g.fillStyle = '#f8fbfb'; g.fill(); g.beginPath(); g.moveTo(x - w * .1, -w * .5); g.lineTo(x + w / 2, w * .4); g.lineTo(x + w * .08, w * .4); g.fillStyle = '#92a6b3'; g.fill(); }); } scat(130, 34, (x, y) => pine(x, y, r.range(8, 14))); }
    else if (kind === 'canyon') { for (const s of [0, 1]) for (let k = 0; k < 4; k++) add(L / 2, L / 2 + 10, 1, g => { g.beginPath(); const X = s ? 360 : 0, d = s ? -1 : 1; g.moveTo(X, -L / 2 - 10); for (let y = -L / 2 - 10; y <= L / 2 + 10; y += 12) { const t = TAU * y / L; g.lineTo(X + d * (78 - k * 19 + 16 * Math.sin(5 * t + k + s * 2) + 7 * Math.sin(17 * t + k)), y); } g.lineTo(X, L / 2 + 10); g.closePath(); g.fillStyle = ['rgba(0,0,0,.2)', '#a55c36', '#8d4a2a', '#6e371e'][k]; g.fill(); if (k) { g.strokeStyle = 'rgba(255,205,160,.35)'; g.lineWidth = 1.5; g.beginPath(); for (let y = -L / 2; y <= L / 2; y += 12) { const t = TAU * y / L; g.lineTo(X + d * (78 - k * 19 + 16 * Math.sin(5 * t + k + s * 2) + 7 * Math.sin(17 * t + k)), y); } g.stroke(); } }); scat(60, 32, (x, y) => rock(x, y, r.range(5, 13), '#8a4a2b', '#b56a42')); }
    else if (kind === 'waste') { scat(60, 26, (x, y) => crater(x, y, r.range(8, 20))); for (let y = 240; y < L; y += 480) add(y, 40, 3, g => { const gate = Terrain.roadX(y); for (let x = -10; x < 370; x += 30) { if (Math.abs(x + 15 - gate) < 46) continue; g.fillStyle = 'rgba(0,0,0,.35)'; g.fillRect(x + 7, -8, 30, 26); g.fillStyle = '#26211f'; g.fillRect(x, -13, 29, 24); g.fillStyle = '#3f3733'; g.fillRect(x, -13, 29, 6); g.fillStyle = '#d8361f'; g.fillRect(x + 11, -4, 7, 9); } }); scat(40, 30, (x, y) => rock(x, y, r.range(5, 12), '#433c36', '#5d544c')); scat(18, 36, (x, y) => house(x, y, 30, 26, '#756a5e', '#5f564c', 2)); }
    else if (kind === 'factory') { for (let y = 0; y < L; y += 60) add(y, 2, 1, g => { g.strokeStyle = 'rgba(0,0,0,.18)'; g.lineWidth = 1.5; g.beginPath(); g.moveTo(0, 0); g.lineTo(360, 0); g.stroke(); }); for (let y = 0; y < L; y += 92) for (const x of [38, 122, 238, 322]) { if (!clear(x, y, 62) || r() < .2) continue; if (r() < .4) { add(y, 46, 4, g => { for (const [a, b] of [[-14, -12], [16, 10]]) { disc(g, x + a + 6, b + 7, 16, 'rgba(0,0,0,.35)'); disc(g, x + a, b, 16, '#8b8680', '#2b2927', 1.4); disc(g, x + a - 4, b - 4, 9, '#a5a099'); disc(g, x + a, b, 4, '#3f3d3b'); } }); } else house(x, y, 62, 50, '#575350', '#474340', r() < .3 ? 2 : 0); } for (let i = 0; i < 9; i++) { const y = r() * L; add(y, 10, 3, g => { for (const o of [-4, 3]) { g.fillStyle = 'rgba(0,0,0,.3)'; g.fillRect(0, o + 4, 360, 4); g.fillStyle = o < 0 ? '#a8662f' : '#8e8a84'; g.fillRect(0, o, 360, 5); g.fillStyle = 'rgba(255,255,255,.25)'; g.fillRect(0, o, 360, 1.5); } }); } }
    else if (kind === 'lava') { for (let i = 0; i < 44; i++) { let x = r() * 360, y = r() * L; const p = [[x, 0]]; let a = r() * TAU, yy = 0; for (let k = 0; k < 6; k++) { a += r.range(-.8, .8); x += Math.cos(a) * 17; yy += Math.sin(a) * 17; p.push([x, yy]); } add(y, 105, 1, g => { for (const [w, c] of [[9, 'rgba(255,70,10,.2)'], [4, '#d9431a'], [1.6, '#ffc25a']]) { g.strokeStyle = c; g.lineWidth = w; g.lineCap = 'round'; g.beginPath(); p.forEach(q => g.lineTo(q[0], q[1])); g.stroke(); } }); } scat(70, 34, (x, y) => rock(x, y, r.range(7, 20), '#221a19', '#4e413d')); scat(16, 44, (x, y) => house(x, y, 34, 34, '#2b2220', '#1f1716', 0)); }
    if (kind !== 'waste' && kind !== 'lava') scat(16, 20, (x, y) => crater(x, y, r.range(5, 10)));
    return this.feats[kind] = F.sort((a, b) => a.z - b.z);
  },
  // يرسم مقطعًا من y0 بارتفاع h (الإحداثي y يتناقص للأعلى في العالم)
  paint(g, kind, y0, h) {
    const F = this.build(kind), P = this.P[kind], L = this.L;
    g.fillStyle = P[0]; g.fillRect(0, 0, 360, h);
    const layer = (lo, hi) => { for (const f of F) { if (f.z < lo || f.z > hi) continue; for (const o of [-L, 0, L]) { const y = f.y + o - y0; if (y + f.h < 0 || y - f.h > h) continue; g.save(); g.translate(0, y); f.draw(g); g.restore(); } } };
    const strip = (fx, w, col) => { g.strokeStyle = col; g.lineWidth = w; g.lineCap = 'butt'; g.beginPath(); for (let y = -20; y <= h + 20; y += 8) g.lineTo(fx(y + y0), y); g.stroke(); };
    layer(0, 1);
    if (kind === 'beach') { const sx = y => 62 + 22 * Math.sin(TAU * y / L * 2) + 8 * Math.sin(TAU * y / L * 7); for (const [o, c] of [[16, '#c2a56c'], [6, '#f6f1e2'], [0, '#4fb3b0'], [-16, '#2f98a0'], [-36, '#1d7f8d']]) { g.fillStyle = c; g.beginPath(); g.moveTo(-5, 0); for (let y = -8; y <= h + 8; y += 8) g.lineTo(sx(y + y0) + o + 3 * Math.sin(TAU * (y + y0) / L * 24), y); g.lineTo(-5, h); g.fill(); } }
    if (kind === 'canyon') { const rx = y => this.roadX(y + 700) * .35 + 116; strip(rx, 30, '#7e4427'); strip(rx, 24, '#3f8f93'); strip(rx, 9, '#66b3b0'); }
    layer(2, 2);
    const rx = y => this.roadX(y), dirt = !['city', 'factory', 'waste'].includes(kind);
    strip(rx, 50, 'rgba(0,0,0,.14)'); strip(rx, 44, P[3]); strip(y => rx(y) - 10, 5, 'rgba(0,0,0,.13)'); strip(y => rx(y) + 10, 5, 'rgba(0,0,0,.13)');
    if (!dirt) { g.setLineDash([16, 16]); g.lineDashOffset = y0 % 32; strip(rx, 2, 'rgba(255,240,190,.6)'); g.setLineDash([]); }
    layer(3, 9);
  },
  prepare(kind, S) {
    if (this.kind === kind && this.S === S) return;
    this.kind = kind; this.S = S; this.chunks = [];
    for (let i = 0; i < this.L / this.CH; i++) { const c = mkCanvas(360 * S, this.CH * S), g = c.getContext('2d', { alpha: false }); g.scale(S, S); this.paint(g, kind, i * this.CH, this.CH); this.chunks.push(c); }
  },
  // top: إحداثي العالم لأعلى الشاشة
  draw(g, top, H) {
    const { L, CH } = this; let t = ((top % L) + L) % L, i = Math.floor(t / CH), y = -(t - i * CH);
    while (y < H) { g.drawImage(this.chunks[i % this.chunks.length], 0, y, 360, CH + .6); y += CH; i++; }
  }
};
