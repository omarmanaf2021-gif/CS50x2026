'use strict';
// أدوات عامة: رياضيات، عشوائية ببذرة ثابتة، حفظ التقدّم
const TAU = Math.PI * 2;
const clamp = (v, a, b) => v < a ? a : v > b ? b : v;
const lerp = (a, b, t) => a + (b - a) * t;
const angTo = (a, b) => Math.atan2(b.y - a.y, b.x - a.x);
const d2 = (a, b) => (a.x - b.x) ** 2 + (a.y - b.y) ** 2;
const angDiff = (a, b) => { let d = (b - a) % TAU; if (d > Math.PI) d -= TAU; if (d < -Math.PI) d += TAU; return d; };
const turnTo = (a, b, max) => a + clamp(angDiff(a, b), -max, max);

function RNG(seed) { // mulberry32
  let s = (seed * 2654435761) >>> 0;
  const f = () => { s = (s + 0x6D2B79F5) >>> 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
  f.range = (a, b) => a + f() * (b - a);
  f.int = (a, b) => Math.floor(a + f() * (b - a + 1));
  f.pick = arr => arr[Math.floor(f() * arr.length)];
  return f;
}
const rnd = (a, b) => a + Math.random() * (b - a);
const fmt = n => Math.round(n).toLocaleString('en-US');

const Save = {
  KEY: 'sofad.save.v1',
  d: null,
  fresh: () => ({ level: 1, stars: {}, coins: 0, up: { gun: 0, missile: 0, armor: 0, drone: 0, bomb: 0, magnet: 0 }, jets: [0], jet: 0, seen: {}, won: false, sound: true, music: true, vibe: true, best: 0 }),
  load() {
    this.d = this.fresh();
    try {
      const o = JSON.parse(localStorage.getItem(this.KEY) || 'null');
      if (o) this.d = Object.assign(this.d, o, { up: Object.assign(this.d.up, o.up) });
    } catch (e) { /* التخزين غير متاح: نلعب بدون حفظ */ }
  },
  save() { try { localStorage.setItem(this.KEY, JSON.stringify(this.d)); } catch (e) { /* تجاهل */ } }
};
const vibe = ms => { if (Save.d.vibe && navigator.vibrate) try { navigator.vibrate(ms); } catch (e) { /* تجاهل */ } };
