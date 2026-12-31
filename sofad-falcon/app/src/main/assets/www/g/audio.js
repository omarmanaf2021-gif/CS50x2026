import { RNG } from './geo.js';
import { Save } from './save.js';
// كل الأصوات والموسيقى مولّدة بالكود (لا ملفات صوتية). اللحن على مقام الحجاز وإيقاع المقسوم
export const Sfx = {
  ac: null, last: {},
  init() {
    if (this.ac) { if (this.ac.state === 'suspended') this.ac.resume(); return; }
    const C = window.AudioContext || window.webkitAudioContext; if (!C) return;
    try { const ac = this.ac = new C(); this.out = ac.createDynamicsCompressor(); this.out.connect(ac.destination); this.g = ac.createGain(); this.g.gain.value = .5; this.g.connect(this.out); this.mg = ac.createGain(); this.mg.gain.value = .2; this.mg.connect(this.out);
      const b = this.nb = ac.createBuffer(1, ac.sampleRate, ac.sampleRate), d = b.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1; Music.start(); } catch (e) { this.ac = null; }
  },
  tone(f0, f1, d, v, type = 'square', t0 = 0, out = this.g) { const a = this.ac, t = a.currentTime + t0, o = a.createOscillator(), g = a.createGain(); o.type = type; o.frequency.setValueAtTime(f0, t); o.frequency.exponentialRampToValueAtTime(Math.max(20, f1), t + d); g.gain.setValueAtTime(v, t); g.gain.exponentialRampToValueAtTime(.0008, t + d); o.connect(g).connect(out); o.start(t); o.stop(t + d + .02); },
  noise(f0, f1, d, v, q = 1, type = 'lowpass', t0 = 0, out = this.g) { const a = this.ac, t = a.currentTime + t0, s = a.createBufferSource(), f = a.createBiquadFilter(), g = a.createGain(); s.buffer = this.nb; s.loop = true; f.type = type; f.Q.value = q; f.frequency.setValueAtTime(f0, t); f.frequency.exponentialRampToValueAtTime(Math.max(30, f1), t + d); g.gain.setValueAtTime(v, t); g.gain.exponentialRampToValueAtTime(.0008, t + d); s.connect(f).connect(g).connect(out); s.start(t, Math.random()); s.stop(t + d + .02); },
  // مؤثر بحسب البعد
  at(k, d, v = 1) { const n = this.far; this.far = Math.max(0, 1 - d / 900) ** 1.6 * v; if (this.far > .02) this.play(k); this.far = n; },
  loop(k, on, f = 1, v = 1) { // محركات وأجواء مستمرة
    if (!this.ac) return; const a = this.ac, L = this.L || (this.L = {}); let q = L[k]; if (!on || !Save.d.sound) { if (q) { q.g.gain.setTargetAtTime(0, a.currentTime, .12); q.v = 0; } return; }
    if (!q) { const s = a.createBufferSource(), fl = a.createBiquadFilter(), g = a.createGain(), D = { jet: ['lowpass', 620, .8], wind: ['bandpass', 420, .5], tank: ['lowpass', 130, 4], heli: ['lowpass', 240, 3], rain: ['highpass', 2600, .3], war: ['lowpass', 90, 1] }[k]; s.buffer = this.nb; s.loop = true; fl.type = D[0]; fl.frequency.value = D[1]; fl.Q.value = D[2]; g.gain.value = 0; s.connect(fl).connect(g).connect(this.g); s.start(); q = L[k] = { fl, g, D }; if (k === 'jet' || k === 'tank') { const o = a.createOscillator(), og = a.createGain(); o.type = 'sawtooth'; o.frequency.value = k === 'jet' ? 95 : 38; og.gain.value = k === 'jet' ? .05 : .22; o.connect(og).connect(fl); o.start(); q.o = o; } if (k === 'heli' || k === 'tank') { const m = a.createOscillator(), mg = a.createGain(); m.type = 'square'; m.frequency.value = k === 'heli' ? 13 : 17; mg.gain.value = .3; m.connect(mg).connect(g.gain); m.start(); q.m = mg; } }
    const t = a.currentTime; q.fl.frequency.setTargetAtTime(q.D[1] * f, t, .1); if (q.o) q.o.frequency.setTargetAtTime((k === 'jet' ? 95 : 38) * f, t, .1); if (q.m) q.m.gain.setTargetAtTime(.3 * v, t, .1); q.g.gain.setTargetAtTime(.32 * v, t, .1); },
  hush() { for (const k in this.L || {}) { this.loop(k, false); if (this.L[k].m) this.L[k].m.gain.setTargetAtTime(0, this.ac.currentTime, .1); } },
  GAP: { cannon: 60, rifle: 40, thunder: 500, lock: 200, warn: 260, step: 120,  shot: 90, boom: 55, coin: 45, eshot: 110, clank: 90, hurt: 80, shield: 80, missile: 120, boomBig: 90 },
  play(k) {
    if (!this.ac || !Save.d.sound || this.ac.state !== 'running') return; const n = performance.now(); if (n - (this.last[k] || 0) < (this.GAP[k] || 0)) return; this.last[k] = n;
    const V = this.far ?? 1, G = this.g; if (V < 1) { const g = this.ac.createGain(); g.gain.value = V; g.connect(G); this.g = g; setTimeout(() => g.disconnect(), 3500); } try { this.fx(k); } finally { this.g = G; }
  },
  fx(k) {
    switch (k) {
      case 'cannon': this.noise(2200, 60, .7, 1); this.tone(110, 26, .5, .9, 'sine'); break;
      case 'rifle': this.noise(5200, 700, .09, .22); this.tone(300, 90, .06, .1); break;
      case 'mg': this.noise(3000, 400, .07, .16); this.tone(190, 70, .06, .12); break;
      case 'thunder': this.noise(420, 40, 3, .9); this.noise(1800, 120, .5, .3, 1, 'lowpass', .05); break;
      case 'lock': this.tone(1450, 1450, .07, .08, 'square'); break;
      case 'warn': this.tone(980, 980, .09, .11, 'square'); this.tone(740, 740, .09, .11, 'square', .11); break;
      case 'step': this.noise(500, 160, .07, .06); break;
      case 'siren': this.tone(380, 760, 1.6, .12, 'sawtooth'); this.tone(760, 380, 1.6, .12, 'sawtooth', 1.6); break;
      case 'reload': this.tone(300, 220, .05, .1, 'square'); this.tone(500, 380, .05, .1, 'square', .16); break;
      case 'radio': this.noise(2400, 2400, .08, .1, 4, 'bandpass'); this.tone(900, 900, .05, .04, 'sine', .08); break;
      case 'shot': this.noise(3800, 900, .06, .07); this.tone(760, 210, .05, .035); break;
      case 'eshot': this.tone(420, 160, .1, .07, 'sawtooth'); break;
      case 'boom': this.noise(1500, 90, .34, .42); this.tone(130, 38, .26, .3, 'sine'); break;
      case 'boomBig': this.noise(1100, 45, .85, .7); this.tone(95, 24, .7, .6, 'sine'); break;
      case 'bomb': this.noise(2600, 40, 1.7, .9); this.tone(120, 20, 1.4, .8, 'sine'); break;
      case 'missile': this.noise(700, 3200, .3, .13, 2, 'bandpass'); break;
      case 'laser': this.tone(1500, 90, 1.4, .13, 'sawtooth'); this.noise(2400, 300, 1.4, .18, 3, 'bandpass'); break;
      case 'hurt': this.noise(900, 120, .22, .5); this.tone(210, 60, .22, .3); break;
      case 'shield': this.tone(900, 1500, .14, .13, 'sine'); break;
      case 'clank': this.tone(1900, 1300, .05, .06, 'triangle'); break;
      case 'coin': this.tone(1250, 1300, .05, .05, 'square'); this.tone(1870, 1880, .09, .05, 'square', .045); break;
      case 'power': [523, 659, 784, 1047].forEach((f, i) => this.tone(f, f, .13, .11, 'triangle', i * .06)); break;
      case 'tap': this.tone(480, 330, .06, .12, 'triangle'); break;
      case 'buy': [392, 587, 784].forEach((f, i) => this.tone(f, f, .16, .13, 'triangle', i * .07)); break;
      case 'no': this.tone(180, 120, .16, .14); break;
      case 'roar': this.tone(130, 42, 1.5, .55, 'sawtooth'); this.tone(97, 31, 1.7, .5, 'square'); this.noise(700, 90, 1.6, .55, 4, 'bandpass'); break;
      case 'win': [294, 370, 440, 587, 740, 880].forEach((f, i) => this.tone(f, f, .34, .16, 'triangle', i * .12)); break;
      case 'lose': [294, 277, 233, 147].forEach((f, i) => this.tone(f, f * .97, .45, .17, 'triangle', i * .22)); break;
      case 'alarm': for (let i = 0; i < 4; i++) this.tone(620, 440, .34, .15, 'square', i * .42); break;
    }
  }
};
export const Music = {
  mode: 'menu', i: 0, next: 0, SC: [0, 1, 4, 5, 7, 8, 10, 12, 13, 16],
  start() { this.next = Sfx.ac.currentTime + .1; setInterval(() => this.tick(), 60); },
  set(m) { if (m !== this.mode) { this.mode = m; this.i = 0; this.r = null; } },
  tick() {
    const a = Sfx.ac; if (!a || a.state !== 'running') return; if (!Save.d.music || document.hidden) { this.next = a.currentTime + .1; return; }
    if (this.next < a.currentTime) this.next = a.currentTime + .05;
    while (this.next < a.currentTime + .18) { this.beat(this.next - a.currentTime); this.next += 60 / { menu: 88, battle: 122, boss: 146 }[this.mode] / 2; this.i++; }
  },
  beat(t) {
    const m = this.mode, i = this.i, s = i % 8, bar = Math.floor(i / 8), root = m === 'boss' ? 65.4 : 73.4, hz = k => root * 2 ** (k / 12), o = Sfx.mg, S = Sfx;
    const dum = v => { S.tone(120, 48, .17, v, 'sine', t, o); }, tek = v => S.noise(5200, 2600, .05, v, 2, 'bandpass', t, o);
    if (m === 'menu') { if (s === 0) dum(.7); if (s === 3 || s === 6) tek(.25); } else { if (s === 0 || s === 4) dum(1.1); if ([1, 3, 6].includes(s)) tek(.6); if (m === 'boss' && s % 2) tek(.3); }
    const prog = [0, 0, 1, 0, 5, 4, 1, 0][bar % 8]; if (m !== 'menu' || s % 4 === 0) S.tone(hz(prog) * (s === 6 ? 1.5 : 1), hz(prog), .24, m === 'boss' ? .55 : .42, m === 'boss' ? 'sawtooth' : 'triangle', t, o);
    if (bar % 4 === 0 && s === 0 || !this.r) { this.r = RNG(Math.floor(bar / 4) % 4 + (m === 'boss' ? 40 : m === 'menu' ? 80 : 11)); this.mo = [...Array(16)].map(() => this.r() < (m === 'menu' ? .42 : .6) ? this.r.int(0, 9) : -1); }
    const k = this.mo[i % 16]; if (k >= 0) { const f = hz(this.SC[k] + 24), d = m === 'menu' ? .5 : .22; S.tone(f, f, d, .2, m === 'boss' ? 'square' : 'triangle', t, o); if (m === 'menu') S.tone(f * 1.003, f, d * 1.6, .1, 'sine', t + .03, o); }
  }
};
