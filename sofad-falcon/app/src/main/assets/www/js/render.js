'use strict';
// رسم المشهد كاملًا
G.render = function (g, S) {
  const A = Art.sp, H = this.H, p = this.p, t = this.t;
  g.setTransform(S, 0, 0, S, 0, 0);
  const sh = this.shake, ox = sh ? rnd(-sh, sh) * .5 : 0, oy = sh ? rnd(-sh, sh) * .5 : 0;
  g.translate(ox, oy);
  Terrain.draw(g, this.top - 10, H + 20 + 0); // هامش بسيط للاهتزاز
  for (const d of this.decals) { const y = d.y + this.dist; if (y < H + 50) put(g, A.scorch[d.k], d.x, y, d.r, d.s); }
  // ---- الأرض ----
  for (const e of this.foes) if (e.D.g) this.drawGround(g, e);
  for (const k of this.trucks) if (k.hp > 0) { this.shade(g, A.truck, k.x + 4, k.y + 5, k.a, 1, .3); put(g, A.truck, k.x, k.y, k.a, 1, k.hit > 0 ? A.truck.flash : A.truck.c); this.bar(g, k.x, k.y - 30, 26, k.hp / k.max, '#17917f'); }
  if (this.boss && this.boss.ground) this.boss.draw(g);
  for (const m of this.marks) { const q = m.t / m.d; g.strokeStyle = '#ff2f4a'; g.lineWidth = 2; g.beginPath(); g.arc(m.x, m.y, m.r, 0, TAU); g.stroke(); g.fillStyle = 'rgba(255,40,60,.26)'; g.beginPath(); g.arc(m.x, m.y, m.r * q, 0, TAU); g.fill(); }
  for (const c of this.clouds) { g.globalAlpha = .75; put(g, A.cloud[c.k], c.x, c.y, 0, c.s); } g.globalAlpha = 1;
  // ---- ظلال الطائرات ثم الطائرات ----
  for (const e of this.foes) if (!e.D.g) this.shade(g, A[e.kind], e.x + 16, e.y + 24, e.a + Math.PI / 2, .85, .22);
  if (p.alive) this.shade(g, A.jets[Save.d.jet], p.x + 18, p.y + 28, 0, .85, .24);
  if (this.boss && !this.boss.ground) this.boss.draw(g);
  for (const e of this.foes) if (!e.D.g) {
    const s = A[e.kind], R = e.kind === 'drone' ? e.t * 3 : e.a + Math.PI / 2; if (e.alpha !== undefined) g.globalAlpha = e.alpha;
    if (!['drone', 'heli'].includes(e.kind)) this.jetFlame(g, e.x - Math.cos(e.a) * s.h * .42, e.y - Math.sin(e.a) * s.h * .42, .55);
    put(g, s, e.x, e.y, R, e.elite ? 1.18 : 1, e.hit > 0 ? s.flash : s.c); if (e.kind === 'heli') put(g, A.rotor, e.x + Math.cos(e.a) * 2, e.y + Math.sin(e.a) * 2, t * 26);
    g.globalAlpha = 1; if (e.hp < e.max && e.max > 100 && !(e.alpha < .5)) this.bar(g, e.x, e.y - s.h / 2 - 5, 28, e.hp / e.max, e.elite ? '#ffb52e' : '#ff4a3a');
  }
  // ---- غنائم ----
  for (const c of this.items) { if (c.k === 'coin') { const q = Math.abs(Math.cos(c.t * 5)); g.save(); g.translate(c.x, c.y); g.scale(.25 + q * .75, 1); g.drawImage(A.coin.c, -8, -8, 16, 16); g.restore(); } else { g.globalAlpha = .55; put(g, A.spark, c.x, c.y, 0, 3.4 + Math.sin(c.t * 6) * .4); g.globalAlpha = 1; put(g, A[c.k], c.x, c.y, Math.sin(c.t * 2.4) * .14, 1); } }
  for (const a of this.allies) if (a.t > 0) { this.jetFlame(g, a.x, a.y + 26, .9); put(g, A.jets[a.j], a.x, a.y, 0, .8); }
  // ---- اللاعب ----
  for (const b of this.pb) put(g, A[b.s], b.x, b.y, b.vx ? Math.atan2(b.vx, -b.vy) : 0);
  for (const m of this.hm) { this.jetFlame(g, m.x - Math.cos(m.a) * 12, m.y - Math.sin(m.a) * 12, .5); put(g, A.missile, m.x, m.y, m.a + Math.PI / 2); }
  if (p.alive) {
    const J = A.jets[Save.d.jet], k = 1 - Math.abs(p.tilt) * .28;
    if (p.wings) for (const w of this.wingPos()) { this.jetFlame(g, w.x, w.y + 12, .4); put(g, A.wingman, w.x, w.y); }
    this.jetFlame(g, p.x - 2.6 * k, p.y + 25, .8); this.jetFlame(g, p.x + 2.6 * k, p.y + 25, .8);
    g.save(); g.translate(p.x, p.y); g.rotate(p.tilt * .1); g.scale(k, 1); const bl = p.inv > 0 && p.intro <= 0 && Math.sin(t * 50) > .2 && this.state === 'play'; g.drawImage(bl ? J.flash : J.c, -29, -30, 58, 60); g.restore();
    if (this.state === 'play') { disc(g, p.x, p.y, 4, '#fff', '#0f7a6c', 1.8); }
    if (p.cd > p.rate * .5 && p.intro <= 0 && this.state === 'play') put(g, A.spark, p.x, p.y - 27, 0, 1.3);
    if (p.shield > 0) { g.strokeStyle = `rgba(120,230,240,${.55 + Math.sin(t * 7) * .2})`; g.lineWidth = 2.4; g.fillStyle = 'rgba(120,230,240,.13)'; g.beginPath(); g.arc(p.x, p.y, 34, 0, TAU); g.fill(); g.stroke(); }
  }
  this.drawBeams(g); this.drawFx(g);
  for (const b of this.eb) put(g, A[b.s], b.x, b.y, b.home ? b.a + Math.PI / 2 : b.rot ? Math.atan2(b.vx, -b.vy) : 0);
  g.setTransform(S, 0, 0, S, 0, 0);
  if (this.flash > 0) { g.fillStyle = `rgba(255,250,230,${clamp(this.flash, 0, 1)})`; g.fillRect(0, 0, W, H); }
  if (this.redT > 0) { const q = g.createRadialGradient(180, H / 2, H * .3, 180, H / 2, H * .66); q.addColorStop(0, 'rgba(210,20,20,0)'); q.addColorStop(1, `rgba(210,20,20,${this.redT * 1.5})`); g.fillStyle = q; g.fillRect(0, 0, W, H); }
};
G.shade = (g, s, x, y, r, sc, al) => { g.globalAlpha = al; put(g, s, x, y, r, sc, s.shadow); g.globalAlpha = 1; };
G.jetFlame = function (g, x, y, s) { const f = Art.sp.flame, k = s * (.8 + Math.random() * .4); g.globalCompositeOperation = 'lighter'; put(g, f, x, y, 0, k); g.globalCompositeOperation = 'source-over'; };
G.bar = (g, x, y, w, q, c) => { g.fillStyle = 'rgba(15,10,8,.7)'; g.fillRect(x - w / 2 - 1, y - 1, w + 2, 5); g.fillStyle = c; g.fillRect(x - w / 2, y, w * clamp(q, 0, 1), 3); };
G.drawGround = function (g, e) {
  const A = Art.sp, b = A[e.kind], T = A[e.kind + 'T'], sc = e.elite ? 1.18 : 1, still = e.kind === 'bunker' || e.kind === 'depot', a = still ? 0 : e.a + Math.PI / 2;
  this.shade(g, b, e.x + 5, e.y + 7, a, sc, .32); put(g, b, e.x, e.y, a, sc, e.hit > 0 ? b.flash : b.c);
  if (T) { this.shade(g, T, e.x + 3, e.y + 4, e.ta + Math.PI / 2, sc, .3); put(g, T, e.x, e.y, e.ta + Math.PI / 2, sc, e.hit > 0 ? T.flash : T.c); }
  if (e.hp < e.max) this.bar(g, e.x, e.y - b.h / 2 - 6, 28, e.hp / e.max, e.elite ? '#ffb52e' : '#ff4a3a');
};
G.drawBeams = function (g) {
  for (const b of this.beams) {
    g.save(); g.translate(b.x, b.y); g.rotate(b.a);
    if (b.t < b.tele) { const q = b.t / b.tele; g.fillStyle = `rgba(255,50,50,${.1 + q * .18})`; g.fillRect(0, -b.w * .5, 1100, b.w); g.strokeStyle = `rgba(255,70,70,${.5 + .5 * Math.sin(b.t * 30)})`; g.lineWidth = 1.5; g.beginPath(); g.moveTo(0, -b.w / 2); g.lineTo(1100, -b.w / 2); g.moveTo(0, b.w / 2); g.lineTo(1100, b.w / 2); g.stroke(); }
    else { const k = b.t > b.tele + b.life ? 1 - (b.t - b.tele - b.life) / .15 : Math.min(1, (b.t - b.tele) / .08); for (const [w, c] of [[1.5, 'rgba(255,40,20,.3)'], [1, '#ff4a22'], [.6, '#ffc36b'], [.28, '#fff']]) { const h = b.w * w * k * (1 + Math.sin(b.t * 60) * .07); g.fillStyle = c; g.beginPath(); g.roundRect(-h * .3, -h / 2, 1100, h, h / 2); g.fill(); } }
    g.restore();
  }
};
G.drawFx = function (g) {
  const A = Art.sp;
  for (const f of this.fx) if (f.k === 'smoke' && f.t >= 0) { const q = f.t / f.l; g.globalAlpha = (1 - q) * .95; put(g, A.smoke, f.x, f.y, f.r || 0, f.s * (.6 + q * .9)); }
  g.globalCompositeOperation = 'lighter';
  for (const f of this.fx) { if (f.t < 0) continue; const q = f.t / f.l; if (f.k === 'fire') { g.globalAlpha = 1 - q * q; put(g, A.fire, f.x, f.y, 0, f.s * (.35 + q * .75)); } else if (f.k === 'spark') { g.globalAlpha = 1 - q; put(g, A.spark, f.x, f.y, 0, f.s * (1.2 - q * .5)); } }
  g.globalCompositeOperation = 'source-over';
  for (const f of this.fx) {
    if (f.t < 0) continue; const q = f.t / f.l;
    if (f.k === 'ring') { g.globalAlpha = (1 - q) * .8; g.strokeStyle = '#fff1c9'; g.lineWidth = 3 * (1 - q) + .5; g.beginPath(); g.arc(f.x, f.y, f.s * (8 + q * 34), 0, TAU); g.stroke(); }
    else if (f.k === 'bit') { g.globalAlpha = 1 - q; g.save(); g.translate(f.x, f.y); g.rotate(f.r + f.t * 14); g.fillStyle = q < .4 ? '#ffb347' : '#2a2326'; g.fillRect(-f.s, -f.s / 2, f.s * 2, f.s); g.restore(); }
    else if (f.k === 'text') { g.globalAlpha = Math.min(1, 2 - q * 2); g.font = '700 14px Changa, sans-serif'; g.textAlign = 'center'; g.direction = 'rtl'; g.lineWidth = 4; g.strokeStyle = 'rgba(20,14,8,.85)'; g.strokeText(f.m, f.x, f.y); g.fillStyle = '#ffe49a'; g.fillText(f.m, f.x, f.y); }
  }
  g.globalAlpha = 1;
};
