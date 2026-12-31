'use strict';
// محرك اللعب: الحركة، الأسراب، الإصابات، الرسم. step() مستقلة عن الرسم
const W = 360;
const G = {
  H: 720, state: 'idle', n: 1, t: 0, dist: 0, scroll: 42, shake: 0, flash: 0, slow: 0,
  foes: [], pb: [], eb: [], hm: [], items: [], fx: [], decals: [], beams: [], marks: [], trucks: [], allies: [], clouds: [],
  boss: null, on: {}, // on: ردود الواجهة

  start(n) {
    const d = Save.d, J = JETS[d.jet], u = d.up;
    Object.assign(this, { n, info: levelInfo(n), state: 'play', t: 0, dist: 0, shake: 0, flash: 0, slow: 0, boss: null, endT: 0, coins: 0, score: 0, killed: 0, total: 0, depots: 0, depotsHit: 0, combo: 0, comboT: 0, wi: 0, wt: 1.6, hurt: 0 });
    for (const k of ['foes', 'pb', 'eb', 'hm', 'items', 'fx', 'decals', 'beams', 'marks', 'trucks', 'allies', 'clouds']) this[k] = [];
    this.r = RNG(n * 31 + 7);
    const hp = Math.round((100 + u.armor * 16) * J.hp);
    this.p = { x: 180, y: this.H + 60, tx: 180, ty: this.H * .78, hp, max: hp, shield: d.jet === 2 ? 40 : 0, inv: 1.5, power: 1, cd: 0, mcd: 1, dcd: 0, bombs: 2 + Math.floor(u.bomb / 3), tilt: 0, alive: true, intro: 1,
      dmg: 10 * J.dmg * (1 + u.gun * .14), rate: .118 / J.rate, mis: u.missile || d.jet === 3 ? (1 + Math.floor(u.missile / 4)) * (d.jet === 3 ? 2 : 1) : 0, misDmg: (40 + u.missile * 14) * J.dmg, wings: u.drone ? (u.drone >= 6 ? 4 : 2) : 0, wingDmg: (7 + u.drone * 3) * J.dmg, regen: d.jet === 4 ? hp * .006 : 0, mag: 45 + u.magnet * 28, gold: 1 + u.magnet * .08 };
    this.waves = buildWaves(this.info, this.r);
    this.total = this.waves.reduce((s, w) => s + w.length, 0); this.depots = this.waves.flat().filter(f => f.kind === 'depot').length;
    if (this.info.type === 'escort') for (let i = 0; i < 3; i++) { const h = 290 * dmgMul(n) + n * 4; this.trucks.push({ i, x: 180, y: this.H * .56 + i * 58, hp: h, max: h, r: 14, a: 0, hit: 0 }); }
    for (let i = 0; i < 4; i++) this.clouds.push({ x: rnd(0, 360), y: rnd(-200, this.H), k: i % 2, v: rnd(70, 100), s: rnd(.9, 1.7) });
  },

  // ---------- المحاكاة ----------
  step(dt) {
    if (this.slow > 0) { this.slow -= dt; dt *= .35; }
    this.t += dt; this.dist += this.scroll * dt; this.shake = Math.max(0, this.shake - dt * 26); this.flash = Math.max(0, this.flash - dt * 2.4);
    if (this.comboT > 0 && (this.comboT -= dt) <= 0) this.combo = 0;
    this.stepPlayer(dt); if (this.state === 'play') this.stepWaves(dt);
    this.stepFoes(dt); if (this.boss) this.boss.step(dt);
    this.stepShots(dt); this.stepHazards(dt); this.stepItems(dt); this.stepFx(dt); this.checkEnd(dt);
  },

  stepPlayer(dt) {
    const p = this.p; if (!p.alive) return;
    if (this.state === 'win') { p.vy = (p.vy || 0) - 620 * dt; p.y += p.vy * dt; return; }
    if (p.intro > 0) { p.intro -= dt; p.y = lerp(p.ty, this.H + 60, clamp(p.intro, 0, 1) ** 2); if (p.intro <= 0) p.y = p.ty; }
    else {
      p.tx = clamp(p.tx, 14, W - 14); p.ty = clamp(p.ty, 70, this.H - 34);
      const mv = 900 * dt, dx = clamp((p.tx - p.x) * .45, -mv, mv), dy = clamp((p.ty - p.y) * .45, -mv, mv);
      p.x += dx; p.y += dy; p.tilt = lerp(p.tilt, clamp(dx / dt / 420, -1, 1), .16);
    }
    p.inv = Math.max(0, p.inv - dt); if (p.regen) p.hp = Math.min(p.max, p.hp + p.regen * dt);
    if (p.intro > 0) return;
    if ((p.cd -= dt) <= 0) { p.cd += p.rate; if (p.cd < 0) p.cd = 0; this.fire(p); }
    if (p.mis && (p.mcd -= dt) <= 0) { p.mcd = 1.5; for (let i = 0; i < p.mis; i++) { const s = i % 2 ? 1 : -1; this.hm.push({ x: p.x + s * 13, y: p.y + 4, a: -Math.PI / 2 + s * (.5 + i * .12), v: 150, dmg: p.misDmg, t: 0 }); } Sfx.play('missile'); }
    if (p.wings && (p.dcd -= dt) <= 0) { p.dcd = .24; for (const w of this.wingPos()) this.pb.push({ x: w.x, y: w.y - 12, vx: 0, vy: -640, dmg: p.wingDmg, r: 3, s: 'miniShot' }); }
  },
  wingPos() { const p = this.p, o = []; for (let i = 0; i < p.wings; i++) { const s = i % 2 ? 1 : -1, k = 1 + (i >> 1); o.push({ x: p.x + s * (22 + k * 15), y: p.y + 10 + k * 10 + Math.sin(this.t * 3 + i) * 2 }); } return o; },
  fire(p) {
    const add = (ox, a, m, s = 'shot') => this.pb.push({ x: p.x + ox, y: p.y - 22 + Math.abs(ox) * .5, vx: Math.sin(a) * 700, vy: -Math.cos(a) * 700, dmg: p.dmg * m, r: s === 'shot2' ? 6 : 4, s });
    const P = p.power;
    if (P === 1) { add(-5, 0, 1); add(5, 0, 1); }
    else if (P === 2) { add(-8, 0, .9); add(0, 0, .9); add(8, 0, .9); }
    else if (P === 3) { add(-5, 0, 1.15); add(5, 0, 1.15); add(-11, -.1, .55); add(11, .1, .55); }
    else if (P === 4) { add(-8, 0, .95); add(0, 0, 1.2); add(8, 0, .95); add(-13, -.12, .5); add(13, .12, .5); }
    else if (P === 5) { add(-6, 0, 1.5, 'shot2'); add(6, 0, 1.5, 'shot2'); add(-13, -.09, .5); add(13, .09, .5); add(-15, -.2, .4); add(15, .2, .4); }
    else { add(-10, 0, 1.2, 'shot2'); add(0, 0, 1.6, 'shot2'); add(10, 0, 1.2, 'shot2'); add(-14, -.09, .5); add(14, .09, .5); add(-16, -.2, .4); add(16, .2, .4); }
    Sfx.play('shot');
  },
  bomb() {
    const p = this.p; if (this.state !== 'play' || !p.alive || p.intro > 0 || p.bombs < 1) return false;
    p.bombs--; p.inv = Math.max(p.inv, 1.6); this.clearBullets(); this.flash = .8; this.shake = 14; Sfx.play('bomb'); vibe(120);
    const dmg = (300 + Save.d.up.bomb * 200) * JETS[Save.d.jet].dmg;
    for (let i = 0; i < 16; i++) this.fx.push({ k: 'delay', t: i * .045, x: rnd(20, 340), y: rnd(40, this.H * .75), s: rnd(1, 1.8) });
    for (const f of [...this.targets()]) if (f.y > -20) this.hitFoe(f, f.part ? dmg * .55 : dmg);
    return true;
  },
  clearBullets() { for (const b of this.eb) this.fx.push({ k: 'spark', x: b.x, y: b.y, vx: 0, vy: -20, t: 0, l: .35, s: 1 }); this.eb = []; this.marks = []; },

  stepWaves(dt) {
    if (this.wi >= this.waves.length) return;
    this.wt -= dt; const live = this.foes.length;
    if (this.wt > .7 && live === 0 && this.wi > 0 && !this.boss) this.wt = .7;
    if (this.wt <= 0) {
      const w = this.waves[this.wi++];
      for (const f of w) this.fx.push({ k: 'spawn', t: f.d, f });
      const last = Math.max(0, ...w.map(f => f.d)); this.wt = last + lerp(6.4, 4.4, this.n / LAST);
      if (this.wi % 2 === 0) this.dropNext = this.p.power < 6 ? 'pPower' : 'coinbag';
      if (this.wi === this.waves.length && ['boss', 'final', 'ace'].includes(this.info.type)) this.bossSoon = 1;
    }
  },
  spawn(f) {
    const D = FOES[f.kind], hp = D.hp * hpMul(this.n) * (f.elite ? 2.2 : 1);
    const e = Object.assign({ x: 180, y: -40, a: Math.PI / 2, ta: Math.PI / 2, t: 0, hp, max: hp, r: D.r, cd: D.cd * rnd(.3, .8), hit: 0, D, seed: rnd(0, 9) }, f);
    if (f.kind === 'stealth') e.alpha = 1;
    this.foes.push(e); return e;
  },
  aim(e) { // هدف العدو: اللاعب أو شاحنة من القافلة
    const T = this.trucks.filter(k => k.hp > 0); if (T.length && (e.seed > 4.5 || !this.p.alive)) return T[Math.floor(e.seed * 7) % T.length]; return this.p;
  },
  shoot(x, y, a, v, dmg = 9, s = 'eb') { if (this.eb.length > 420) return; const m = spdMul(this.n); this.eb.push({ x, y, vx: Math.cos(a) * v * m, vy: Math.sin(a) * v * m, dmg: dmg * dmgMul(this.n), r: s === 'eb2' ? 6 : 4, s, rot: s === 'eshell' }); },
  missileAt(x, y, a) { this.eb.push({ x, y, a, v: 60, dmg: 18 * dmgMul(this.n), r: 8, s: 'emissile', home: 3.4, hp: 22 * hpMul(this.n), t: 0 }); },

  stepFoes(dt) {
    const H = this.H, p = this.p, live = this.state === 'play' && p.alive;
    for (let i = this.foes.length - 1; i >= 0; i--) {
      const e = this.foes[i], k = e.kind; e.t += dt; e.hit = Math.max(0, e.hit - dt); const tg = this.aim(e);
      if (e.D.g) {
        let vx = 0, vy = this.scroll + (e.sp || 0);
        if (e.road) { const wy = y => Terrain.roadX(y - this.dist); e.y += vy * dt; const nx = wy(e.y) + e.road * (e.off || 0) + (e.road === 2 ? 0 : 0); vx = (wy(e.y + 4) - wy(e.y)) / 4 * vy; e.x = nx; }
        else { vx = e.vx || 0; e.x += vx * dt; e.y += vy * dt; if (vx && (e.x < 24 && vx < 0 || e.x > 336 && vx > 0)) e.vx = -vx; }
        if (e.D.r && k !== 'bunker' && k !== 'depot') { const go = Math.atan2(vy - this.scroll + (e.sp ? 0 : 1), vx); e.a = e.t < dt * 1.5 ? go : turnTo(e.a, go, 2.5 * dt); if (Math.random() < dt * 3) this.fx.push({ k: 'smoke', x: e.x - Math.cos(e.a) * 16, y: e.y - Math.sin(e.a) * 16, vx: 0, vy: this.scroll, t: 0, l: .7, s: .45 }); }
        e.ta = turnTo(e.ta, angTo(e, tg), (k === 'heavy' ? 1.5 : 2.2) * dt);
        if (e.y > H + 50) { this.foes.splice(i, 1); continue; }
      } else if (e.m === 'hover') {
        if (e.t < e.T) { e.y += clamp((e.ty - e.y) * 1.6, -120, 120) * dt; e.x += Math.cos(e.t * .9 + e.seed) * (e.amp || 40) * dt; e.x = clamp(e.x, 30, 330); }
        else { e.y -= 90 * dt; if (e.y < -60) { this.foes.splice(i, 1); continue; } }
        e.a = turnTo(e.a, k === 'bomber' ? Math.PI / 2 : angTo(e, tg), 1.8 * dt);
      } else if (e.m === 'dive') {
        if (e.t < 1.1) { e.y += 95 * dt; e.a = turnTo(e.a, angTo(e, tg), 5 * dt); e.v = 90; } else { if (e.t < 1.7) e.a = turnTo(e.a, angTo(e, tg), 2.2 * dt); e.v = Math.min(430, e.v + 520 * dt); e.x += Math.cos(e.a) * e.v * dt; e.y += Math.sin(e.a) * e.v * dt; if (Math.random() < .5) this.fx.push({ k: 'fire', x: e.x - Math.cos(e.a) * 16, y: e.y - Math.sin(e.a) * 16, vx: 0, vy: 0, t: 0, l: .25, s: .35 }); }
      } else if (e.m === 'turn') {
        for (const [t0, t1, w] of e.turns) if (e.t >= t0 && e.t < t1) e.a += w * dt; e.x += Math.cos(e.a) * e.v * dt; e.y += Math.sin(e.a) * e.v * dt;
      } else { const v = e.v || 80; e.y += v * dt; const nx = e.x0 + Math.sin(e.t * (e.f || 1.6) + (e.ph || 0)) * (e.amp || 0); if (k !== 'drone') e.a = Math.atan2(v, (nx - e.x) / dt); e.x = nx; }
      if (!e.D.g && (e.y > H + 50 || e.y < -140 || e.x < -90 || e.x > 450)) { this.foes.splice(i, 1); continue; }
      if (k === 'stealth') e.alpha = lerp(e.alpha, e.hit > 0 || e.cd < .5 ? 1 : .22, 4 * dt);
      if (live && !e.D.g && p.inv <= 0 && (e.x - p.x) ** 2 + (e.y - p.y) ** 2 < (e.r + 9) ** 2) { this.hurtPlayer(26 * dmgMul(this.n)); this.hitFoe(e, k === 'kamikaze' ? 1e9 : 120 * hpMul(this.n)); if (e.hp <= 0) continue; }
      if (live && e.D.cd && e.y > 8 && e.y < H * (e.D.g ? .8 : .66) && (e.cd -= dt * rateMul(this.n)) <= 0) this.foeFire(e, tg);
    }
  },
  foeFire(e, tg) {
    const k = e.kind, n = this.n, a = angTo(e, tg); e.cd = e.D.cd * rnd(.85, 1.2);
    const mx = l => ({ x: e.x + Math.cos(e.ta) * l, y: e.y + Math.sin(e.ta) * l });
    if (k === 'drone') { if (n > 6) this.shoot(e.x, e.y, a, 125); else e.cd = 1; if (n <= 6 && e.seed > 6) this.shoot(e.x, e.y, a, 115); }
    else if (k === 'fighter') { this.shoot(e.x, e.y + 14, a, 165); if (n > 25) this.fx.push({ k: 'call', t: .14, fn: () => e.hp > 0 && this.shoot(e.x, e.y + 14, a, 165) }); if (n > 80) this.fx.push({ k: 'call', t: .28, fn: () => e.hp > 0 && this.shoot(e.x, e.y + 14, a, 165) }); }
    else if (k === 'heli') { const c = n > 60 ? 4 : 3; for (let i = 0; i < c; i++) this.fx.push({ k: 'call', t: i * .13, fn: () => { if (e.hp > 0) for (const s of [-1, 1]) if (s < 0 || n > 40) this.shoot(e.x + s * 12, e.y + 8, a, 170, 8); } }); }
    else if (k === 'bomber') { const c = n > 90 ? 9 : n > 45 ? 7 : 5; for (let i = 0; i < c; i++) this.shoot(e.x, e.y + 20, Math.PI / 2 + (i - (c - 1) / 2) * .24, 118, 11, 'eb2'); }
    else if (k === 'stealth') for (const o of [-.16, 0, .16]) this.shoot(e.x, e.y + 8, a + o, 185);
    else if (k === 'tank') { const m = mx(22); this.shoot(m.x, m.y, e.ta, 185, 13, 'eshell'); this.puff(m); }
    else if (k === 'heavy') { const m = mx(28); for (const o of [-.07, .07]) this.shoot(m.x, m.y, e.ta + o, 175, 14, 'eshell'); if (n > 70) for (const o of [-.35, .35]) this.shoot(m.x, m.y, e.ta + o, 150, 9); this.puff(m); }
    else if (k === 'aa') { this.missileAt(e.x, e.y, e.ta); if (n > 65) this.fx.push({ k: 'call', t: .4, fn: () => e.hp > 0 && this.missileAt(e.x, e.y, e.ta) }); Sfx.play('missile'); }
    else if (k === 'bunker') { const c = n > 55 ? 5 : 3, m = mx(24); for (let i = 0; i < c; i++) this.shoot(m.x, m.y, e.ta + (i - (c - 1) / 2) * .19, 145, 10); this.puff(m); }
  },
  puff(m) { this.fx.push({ k: 'fire', x: m.x, y: m.y, vx: 0, vy: 0, t: 0, l: .14, s: .4 }); },

  *targets() { for (const f of this.foes) if (f.hp > 0) yield f; if (this.boss) yield* this.boss.targets(); },
  hitFoe(f, dmg) {
    if (f.part) { this.boss.damage(f, dmg); return; }
    if (f.hp <= 0) return; f.hp -= dmg; f.hit = .07; if (f.hp > 0) return;
    const i = this.foes.indexOf(f); if (i >= 0) this.foes.splice(i, 1);
    this.killed++; if (f.kind === 'depot') this.depotsHit++;
    this.combo++; this.comboT = 2.2; const mult = 1 + Math.min(4, Math.floor(this.combo / 10)); this.score += f.D.score * mult;
    this.boom(f.x, f.y, f.r / 15, f.D.g); if (f.r > 22) { this.shake = Math.max(this.shake, 7); vibe(25); }
    this.dropCoins(f.x, f.y, f.D.coin * (f.elite ? 2 : 1));
    if (this.dropNext) { if (this.dropNext === 'coinbag') this.dropCoins(f.x, f.y, 6); else this.item(f.x, f.y, this.dropNext); this.dropNext = null; }
    else { const q = Math.random(), low = this.p.hp < this.p.max * .45; if (q < (low ? .07 : .018)) this.item(f.x, f.y, 'pHeal'); else if (q < (low ? .1 : .04)) this.item(f.x, f.y, 'pShield'); else if (q > .994) this.item(f.x, f.y, 'pBomb'); }
  },
  dropCoins(x, y, c) { const v = coinMul(this.n) * this.p.gold; for (let i = 0; i < c; i++) this.items.push({ x, y, vx: rnd(-60, 60), vy: rnd(-90, 20), k: 'coin', v, t: 0 }); },
  item(x, y, k) { this.items.push({ x: clamp(x, 24, 336), y, vx: rnd(-20, 20), vy: -40, k, t: 0 }); },
  boom(x, y, s, ground) {
    Sfx.play(s > 1.5 ? 'boomBig' : 'boom');
    this.fx.push({ k: 'ring', x, y, t: 0, l: .35, s }); this.fx.push({ k: 'fire', x, y, vx: 0, vy: 0, t: 0, l: .3, s: s * 1.5 });
    const c = Math.min(9, 4 + s * 2 | 0);
    for (let i = 0; i < c; i++) { const a = rnd(0, TAU), v = rnd(15, 75) * s; this.fx.push({ k: 'fire', x: x + Math.cos(a) * 6 * s, y: y + Math.sin(a) * 6 * s, vx: Math.cos(a) * v, vy: Math.sin(a) * v, t: -rnd(0, .12), l: rnd(.25, .5), s: s * rnd(.5, 1) }); this.fx.push({ k: 'smoke', x, y, vx: Math.cos(a) * v * .6, vy: Math.sin(a) * v * .6 + 15, t: -rnd(.05, .2), l: rnd(.7, 1.3), s: s * rnd(.8, 1.4), r: a }); }
    for (let i = 0; i < 7; i++) { const a = rnd(0, TAU), v = rnd(90, 240); this.fx.push({ k: 'bit', x, y, vx: Math.cos(a) * v, vy: Math.sin(a) * v, t: 0, l: rnd(.4, .8), s: rnd(1.5, 3.6), r: a }); }
    if (ground) { this.decals.push({ x, y: y - this.dist, k: Math.random() * 2 | 0, s: s * rnd(.9, 1.3), r: rnd(0, TAU) }); if (this.decals.length > 24) this.decals.shift(); }
  },

  hurtPlayer(d) {
    const p = this.p; if (!p.alive || p.inv > 0 || this.state !== 'play') return; p.inv = .4; this.hurt += d;
    if (p.shield > 0) { p.shield -= d; Sfx.play('shield'); if (p.shield < 0) p.shield = 0; return; }
    p.hp -= d; this.shake = Math.max(this.shake, 7); this.redT = .35; Sfx.play('hurt'); vibe(45);
    if (p.hp <= 0) { p.hp = 0; p.alive = false; this.boom(p.x, p.y, 2.6); this.shake = 18; this.slow = 1; vibe(300); this.lose('سقطت طائرتك'); }
  },
  lose(why) { if (this.state !== 'play') return; this.state = 'lose'; this.why = why; this.endT = 2; },
  win() { if (this.state !== 'play') return; this.state = 'win'; this.endT = 2; this.clearBullets(); this.beams = []; for (const c of this.items) c.pull = 1; for (const f of [...this.foes]) this.hitFoe(f, 1e12); this.on.cleared?.(); },

  stepShots(dt) {
    const H = this.H, T = [...this.targets()];
    const hits = (b, r) => { for (const f of T) { if (f.hp <= 0 || f.y < -30) continue; const q = f.r + r; if ((f.x - b.x) ** 2 + (f.y - b.y) ** 2 < q * q) return f; } };
    let L = this.pb;
    for (let i = L.length - 1; i >= 0; i--) {
      const b = L[i]; b.x += b.vx * dt; b.y += b.vy * dt; let gone = b.y < -20 || b.x < -20 || b.x > 380;
      if (!gone) { const f = hits(b, b.r); if (f) { this.hitFoe(f, b.dmg); gone = true; if (this.fx.length < 260) this.fx.push({ k: 'spark', x: b.x, y: b.y - 4, vx: rnd(-40, 40), vy: rnd(-20, 60), t: 0, l: .16, s: b.s === 'miniShot' ? .7 : 1.1 }); } else for (const m of this.eb) if (m.home && (m.x - b.x) ** 2 + (m.y - b.y) ** 2 < 150) { m.hp -= b.dmg; gone = true; break; } }
      if (gone) { L[i] = L[L.length - 1]; L.pop(); }
    }
    L = this.hm;
    for (let i = L.length - 1; i >= 0; i--) {
      const m = L[i]; m.t += dt; m.v = Math.min(520, m.v + 600 * dt);
      if (!m.tg || m.tg.hp <= 0 || (m.tg.part && !m.tg.alive)) { m.tg = null; let best = 1e9; for (const f of T) if (f.hp > 0 && f.y > 0 && f.open !== false) { const q = d2(f, m); if (q < best) { best = q; m.tg = f; } } }
      if (m.tg && m.t > .15) m.a = turnTo(m.a, angTo(m, m.tg), 7 * dt); m.x += Math.cos(m.a) * m.v * dt; m.y += Math.sin(m.a) * m.v * dt;
      if (Math.random() < .6) this.fx.push({ k: 'smoke', x: m.x, y: m.y, vx: 0, vy: 10, t: 0, l: .4, s: .3 });
      const f = hits(m, 6); if (f) { this.hitFoe(f, m.dmg); this.fx.push({ k: 'fire', x: m.x, y: m.y, vx: 0, vy: 0, t: 0, l: .25, s: .8 }); }
      if (f || m.t > 4 || m.y < -40 || m.y > H + 40 || m.x < -40 || m.x > 400) { L[i] = L[L.length - 1]; L.pop(); }
    }
    L = this.eb; const p = this.p;
    for (let i = L.length - 1; i >= 0; i--) {
      const b = L[i]; let gone = false;
      if (b.home) { b.t += dt; b.v = Math.min(205 * spdMul(this.n), b.v + 160 * dt); if (b.t < b.home) b.a = turnTo(b.a, angTo(b, p), 2.1 * dt); b.x += Math.cos(b.a) * b.v * dt; b.y += Math.sin(b.a) * b.v * dt; if (Math.random() < .5) this.fx.push({ k: 'smoke', x: b.x - Math.cos(b.a) * 12, y: b.y - Math.sin(b.a) * 12, vx: 0, vy: 10, t: 0, l: .5, s: .35 }); if (b.hp <= 0) { gone = true; this.score += 30; this.boom(b.x, b.y, .5); } }
      else { b.x += b.vx * dt; b.y += b.vy * dt; }
      if (b.x < -20 || b.x > 380 || b.y > H + 20 || b.y < -60) gone = true;
      if (!gone && p.alive && (b.x - p.x) ** 2 + (b.y - p.y) ** 2 < (b.r + 4.5) ** 2) { this.hurtPlayer(b.dmg); gone = true; }
      if (!gone) for (const k of this.trucks) if (k.hp > 0 && (b.x - k.x) ** 2 + (b.y - k.y) ** 2 < 220) { this.hurtTruck(k, b.dmg); gone = true; break; }
      if (gone) { L[i] = L[L.length - 1]; L.pop(); }
    }
    for (const k of this.trucks) { k.hit = Math.max(0, k.hit - dt); if (k.hp <= 0) { k.y += this.scroll * dt; continue; } k.x = Terrain.roadX(k.y - this.dist); k.a = -Math.atan((Terrain.roadX(k.y - this.dist - 6) - k.x) / -6); if (this.state === 'win') k.y -= 70 * dt; }
  },
  hurtTruck(k, d) { if (this.state !== 'play') return; k.hp -= d; k.hit = .1; if (k.hp <= 0) { this.boom(k.x, k.y, 1.6, 1); this.shake = 8; if (this.trucks.every(q => q.hp <= 0)) this.lose('دُمّرت القافلة'); } },

  stepHazards(dt) {
    const p = this.p;
    for (let i = this.beams.length - 1; i >= 0; i--) {
      const b = this.beams[i]; b.t += dt; if (b.t > b.tele) b.a += (b.rot || 0) * dt; if (b.src) { const s = b.src(); if (!s) { this.beams.splice(i, 1); continue; } b.x = s.x; b.y = s.y; }
      if (b.t > b.tele && !b.snd) { b.snd = 1; Sfx.play('laser'); this.shake = Math.max(this.shake, 5); }
      if (b.t > b.tele && b.t < b.tele + b.life && p.alive) { const dx = p.x - b.x, dy = p.y - b.y, al = dx * Math.cos(b.a) + dy * Math.sin(b.a), of = Math.abs(-dx * Math.sin(b.a) + dy * Math.cos(b.a)); if (al > 0 && of < b.w * .42 + 4) this.hurtPlayer(20 * dmgMul(this.n)); }
      if (b.t > b.tele + b.life + .15) this.beams.splice(i, 1);
    }
    for (let i = this.marks.length - 1; i >= 0; i--) { const m = this.marks[i]; m.t += dt; if (m.t < m.d) continue; this.marks.splice(i, 1); this.boom(m.x, m.y, m.r / 22, 1); this.shake = Math.max(this.shake, 6); if (p.alive && (m.x - p.x) ** 2 + (m.y - p.y) ** 2 < (m.r + 3) ** 2) this.hurtPlayer(24 * dmgMul(this.n)); }
    for (let i = this.allies.length - 1; i >= 0; i--) { const a = this.allies[i]; a.t += dt; if (a.t < 0) continue; a.y -= 330 * dt; if (!a.f && a.y < this.H * .55) { a.f = 1; if (this.boss) for (const s of [-1, 1]) this.hm.push({ x: a.x + s * 10, y: a.y, a: -Math.PI / 2 + s * .3, v: 200, dmg: this.boss.max * .006, t: 0 }); Sfx.play('missile'); } if (a.y < -60) this.allies.splice(i, 1); }
  },
  stepItems(dt) {
    const p = this.p, L = this.items;
    for (let i = L.length - 1; i >= 0; i--) {
      const c = L[i]; c.t += dt; const R = c.k === 'coin' ? p.mag : 40, q = d2(c, p);
      if (p.alive && (c.pull || q < R * R)) { c.pull = 1; const a = angTo(c, p), v = 260 + c.t * 120; c.x += Math.cos(a) * v * dt; c.y += Math.sin(a) * v * dt; }
      else { c.vx *= 1 - 2 * dt; c.vy = lerp(c.vy, 62, 2.5 * dt); c.x = clamp(c.x + c.vx * dt, 10, 350); c.y += c.vy * dt; }
      if (p.alive && q < 420) { L.splice(i, 1); this.take(c); } else if (c.y > this.H + 30) L.splice(i, 1);
    }
  },
  take(c) {
    const p = this.p;
    if (c.k === 'coin') { this.coins += c.v; this.score += 10; Sfx.play('coin'); return; }
    let m; Sfx.play('power');
    if (c.k === 'pPower') { if (p.power < 6) { p.power++; m = 'قوة نارية +1'; } else { this.coins += 20; m = 'أقصى قوة'; } }
    if (c.k === 'pHeal') { p.hp = Math.min(p.max, p.hp + p.max * .3); m = 'إصلاح'; }
    if (c.k === 'pShield') { p.shield = Math.min(p.max * .5, p.shield + p.max * .3); m = 'درع'; }
    if (c.k === 'pBomb') { p.bombs++; m = 'ضربة جوية +1'; }
    this.fx.push({ k: 'text', x: p.x, y: p.y - 30, vx: 0, vy: -36, t: 0, l: 1, m });
  },
  stepFx(dt) {
    const L = this.fx;
    for (let i = L.length - 1; i >= 0; i--) {
      const f = L[i];
      if (f.k === 'spawn' || f.k === 'call' || f.k === 'delay') { f.t -= dt; if (f.t > 0) continue; L.splice(i, 1); if (f.k === 'spawn') { if (this.state === 'play') this.spawn(f.f); } else if (f.k === 'call') { if (this.state === 'play') f.fn(); } else this.boom(f.x, f.y, f.s, 1); continue; }
      f.t += dt; if (f.t < 0) continue; if (f.vx) f.x += f.vx * dt; if (f.vy) f.y += f.vy * dt; if (f.t >= f.l) { L[i] = L[L.length - 1]; L.pop(); }
    }
    for (const c of this.clouds) { c.y += c.v * dt; if (c.y > this.H + 130) { c.y = -130; c.x = rnd(0, 360); } } if (this.redT > 0) this.redT -= dt;
  },
  checkEnd(dt) {
    if (this.state === 'play') {
      if (this.bossSoon && !this.foes.length && !this.fx.some(f => f.k === 'spawn')) { this.bossSoon = 0; this.boss = makeBoss(this.info); this.on.boss?.(this.boss); }
      if (this.wi >= this.waves.length && !this.boss && !this.bossSoon && !this.foes.length && !this.fx.some(f => f.k === 'spawn')) {
        if (this.info.type === 'raid' && this.depotsHit * 2 < this.depots) this.lose('نجا أكثر المستودعات من الغارة'); else this.win();
      }
    } else if (this.endT > 0 && (this.endT -= dt) <= 0) {
      const w = this.state === 'win'; this.state = 'idle'; const hr = this.p.hp / this.p.max, bossy = ['boss', 'ace', 'final'].includes(this.info.type);
      for (const c of this.items) if (c.k === 'coin') this.coins += c.v; this.items = [];
      const stars = w ? 1 + (hr >= .5) + (bossy ? hr >= .75 : this.killed / Math.max(1, this.total) >= .85) : 0;
      this.on.end?.({ win: w, n: this.n, stars, coins: Math.round(this.coins), score: this.score, killed: this.killed, total: this.total, why: this.why, hr });
    }
  },
  get top() { return -this.dist; }
};

// ---------- بناء الأسراب ----------
function buildWaves(I, r) {
  const n = I.n, ok = k => FOES[k].from <= n, sz = (a, b) => Math.round(lerp(a, b, Math.min(1, n / 110))), out = [];
  const V = {
    vee() { const c = sz(3, 7), x = r.range(120, 240), k = ok('stealth') && r() < .25 ? 'stealth' : 'fighter'; return [...Array(c)].map((_, i) => { const s = i % 2 ? 1 : -1, q = Math.ceil(i / 2); return { d: q * .32, kind: k, x0: clamp(x + s * q * 38, 26, 334), x: x + s * q * 38, v: 92 + n * .15, amp: 18, f: 1.2, y: -35 }; }); },
    snake() { const c = sz(6, 12), x = r.range(90, 270); return [...Array(c)].map((_, i) => ({ d: i * .27, kind: 'drone', x, x0: x, v: 105, amp: 74, f: 2.1, y: -25 })); },
    pincer() { const c = sz(2, 4), o = []; for (const s of [-1, 1]) for (let i = 0; i < c; i++) o.push({ d: i * .42, kind: 'fighter', m: 'turn', x: 180 + s * 215, y: r.range(50, 80), a: s < 0 ? .5 : Math.PI - .5, v: 150, turns: [[.7, 2.2, s * -.95], [3, 5, s * .8]] }); return o; },
    loop() { const c = sz(4, 8), s = r() < .5 ? -1 : 1; return [...Array(c)].map((_, i) => ({ d: i * .3, kind: 'fighter', m: 'turn', x: 180 + s * 110, y: -35, a: Math.PI / 2, v: 185, turns: [[1.3, 1.3 + TAU / 2.4, s * 2.4]] })); },
    swarm() { const c = sz(7, 16); return [...Array(c)].map((_, i) => { const x = r.range(40, 320); return { d: i * .17, kind: 'drone', x, x0: x, v: r.range(85, 150), amp: r.range(5, 30), f: 2, y: -25 }; }); },
    dive() { const c = sz(2, 7); return [...Array(c)].map((_, i) => ({ d: i * .6, kind: 'kamikaze', m: 'dive', x: r.range(40, 320), y: -30 })); },
    heli() { const c = sz(1, 3); return [...Array(c)].map((_, i) => ({ d: i * .8, kind: 'heli', m: 'hover', x: 180 + (i - (c - 1) / 2) * 105, y: -50, ty: r.range(85, 190), T: 9, amp: 46 })); },
    bomb() { const c = n > 70 ? 2 : 1, o = [...Array(c)].map((_, i) => ({ d: i * 1.2, kind: 'bomber', x: c > 1 ? 105 + i * 150 : 180, x0: c > 1 ? 105 + i * 150 : r.range(110, 250), v: 38, amp: 22, f: .7, y: -45 })); for (const s of [-1, 1]) for (let i = 0; i < sz(1, 3); i++) o.push({ d: .8 + i * .4, kind: 'fighter', x: 180 + s * 130, x0: 180 + s * 130, v: 84, amp: 16, y: -35 }); return o; },
    ghost() { return [...Array(sz(2, 4))].map((_, i) => ({ d: i * .5, kind: 'stealth', m: 'hover', x: r.range(60, 300), y: -40, ty: r.range(80, 230), T: 7, amp: 90 })); },
    column() { const c = sz(3, 6); return [...Array(c)].map((_, i) => ({ d: i * 1.05, kind: ok('heavy') && i % 3 === 2 ? 'heavy' : ok('aa') && i % 4 === 3 ? 'aa' : 'tank', road: 1, sp: 14, off: I.type === 'escort' ? (i % 2 ? 62 : -62) : 0, y: -40 })); },
    line() { const c = sz(2, 5); return [...Array(c)].map((_, i) => ({ d: r.range(0, .5), kind: 'tank', x: 48 + i * 264 / Math.max(1, c - 1), y: -35, vx: r.pick([-20, 20, 0]), sp: 8 })); },
    fort() { const o = []; for (let i = 0; i < sz(1, 3); i++) o.push({ d: i * .9, kind: 'bunker', x: i % 2 ? r.range(225, 315) : r.range(45, 135), y: -40 }); if (ok('aa')) o.push({ d: 1.5, kind: 'aa', x: r.range(60, 300), y: -40, vx: 14 }); for (let i = 0; i < sz(1, 2); i++) o.push({ d: i, kind: 'tank', x: r.range(60, 300), y: -35, vx: 16 }); return o; },
    siege() { const o = [{ d: 0, kind: 'heavy', x: 95, y: -45, sp: 6 }, { d: 0, kind: 'heavy', x: 265, y: -45, sp: 6 }]; if (n > 55) o.push({ d: 1.2, kind: 'heavy', x: 180, y: -45, sp: 4 }); for (let i = 0; i < sz(1, 3); i++) o.push({ d: 1.6 + i * .3, kind: 'aa', x: 70 + i * 100, y: -45 }); return o; },
    depot() { const s = r() < .5 ? 1 : -1, x = 180 + s * r.range(50, 100), o = [{ d: 0, kind: 'depot', x, y: -45 }, { d: .5, kind: ok('bunker') ? 'bunker' : 'tank', x: 180 - s * r.range(50, 105), y: -45 }]; if (n > 20) o.push({ d: 1.4, kind: 'depot', x: 180 - s * 70, y: -45 }); if (ok('aa')) o.push({ d: 2, kind: 'aa', x: r.range(60, 300), y: -45 }); return o; }
  };
  const air = ['vee', 'snake', 'pincer', 'loop', 'swarm'], gnd = ['column', 'line'];
  if (ok('kamikaze')) air.push('dive'); if (ok('heli')) air.push('heli'); if (ok('bomber')) air.push('bomb', 'bomb'); if (ok('stealth')) air.push('ghost');
  if (ok('bunker')) gnd.push('fort'); if (ok('heavy')) gnd.push('siege', 'column');
  const T = I.type, bossy = T === 'boss' || T === 'ace' || T === 'final';
  const cnt = bossy ? 2 : 6 + Math.min(4, Math.floor(n / 22)); let last = '';
  const pick = L => { let k; do k = r.pick(L); while (k === last); return last = k; };
  for (let i = 0; i < cnt; i++) {
    let w;
    if (n === 1) w = V[['snake', 'line', 'vee', 'column', 'pincer', 'swarm'][i]]();
    else if (T === 'air') w = V[pick(air)](); else if (T === 'armor') w = i % 4 === 3 ? V[pick(air)]() : V[pick(gnd)]();
    else if (T === 'raid') w = i % 2 ? V.depot() : V[pick(air.concat(gnd))](); else w = V[pick(i % 2 ? gnd : air)]();
    if (!bossy && n > 12 && i >= 2 && i % 3 === 2) { const x = V[pick(T === 'air' ? air : i % 2 ? air : gnd)](); w = w.concat(x.map(f => ({ ...f, d: f.d + 2.4 }))); }
    if (n > 30 && r() < .4) { const e = r.pick(w); if (e.kind !== 'depot') e.elite = 1; }
    out.push(w);
  }
  return out;
}
