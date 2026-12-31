import { Save } from './save.js';
import { Q, initWorld } from './world.js';
import { Game } from './play.js';
import { UI } from './ui.js';
import { Sfx } from './audio.js';
import { Tex } from './geo.js';
const $ = s => document.querySelector(s), P = new URLSearchParams(location.search);
const mob = /Android|iPhone|iPad|Mobile/i.test(navigator.userAgent), mem = navigator.deviceMemory || 4, cores = navigator.hardwareConcurrency || 4;
const gpu = (() => { try { const g = document.createElement('canvas').getContext('webgl'), x = g.getExtension('WEBGL_debug_renderer_info'), n = String(x ? g.getParameter(x.UNMASKED_RENDERER_WEBGL) : ''); const l = g.getExtension('WEBGL_lose_context'); l && l.loseContext(); return n; } catch (e) { return ''; } })();
const strong = /Adreno.*\b(6[5-9]\d|7[3-9]\d|8[3-9]\d)\b|Mali-G(7[789]|71[05]|720|925)|Immortalis|Apple GPU|Xclipse/i.test(gpu) && mem >= 4;
// تلقائي: نبدأ خفيفًا على الجوال، ونتذكر ما ناسب هذا الجهاز
Q.lvl = P.has('q') ? +P.get('q') : Save.d.q >= 0 ? Save.d.q : Save.d.qa ?? (mob ? (strong ? 1 : 0) : cores < 4 ? 1 : 2); Tex.q = Q.lvl; Tex.aniso = [1, 2, 8][Q.lvl];
await new Promise(r => setTimeout(r, 30));
let G; try { G = new Game($('#gl')); initWorld(); G.ready(); } catch (e) { console.error(e); bootFail(); throw e; }
const ui = new UI(G); G.ui = ui;
if (window.Droid && Droid.orient) Droid.orient(false);
const code = (P.get('join') || '').toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 12);
if (code) { ui.war.code = code; history.replaceState(null, '', location.pathname); }
const web = !window.Droid && location.protocol.startsWith('http') && /netlify\.app$/.test(location.hostname);
G.pr = P.has('q') ? 1 : Save.d.pr || 1; G.size();
// نقيس الإطارات ونضبط الدقة، ونحفظ النتيجة للمرة القادمة
let last = 0, acc = 0, cnt = 0, good = 0, bad = 0, fn = 0; const adapt = dt => { if (P.has('q') || !G.on || G.hold || G.t < 1.5) { acc = cnt = 0; return; } acc += dt; if (++cnt < 45) return; const ms = acc / cnt * 1000; acc = cnt = 0; if (ms > 23 && G.pr > .6) { good = 0; G.pr = Math.max(.6, G.pr * (ms > 32 ? .78 : .88)); G.size(); Save.d.pr = G.pr; } else if (ms > 27) { good = 0; if (++bad > 5 && Q.lvl > 0 && Save.d.q < 0) { Save.d.qa = Q.lvl - 1; Save.d.pr = 1; } } else if (ms < 17.6) { bad = 0; if (++good > 24) { good = 0; if (G.pr < 1) { G.pr = Math.min(1, G.pr + .1); G.size(); Save.d.pr = G.pr; } } } };
const frame = dt => { fn++; if (G.on && !G.hold) { ui.hud.pre(dt); G.tick(dt); if (G.on && (Q.lvl > 1 || fn & 1)) ui.hud.draw(); } else if (G.demo && G.cine) { G.cine.tick(Math.min(dt, .05)); if (ui.hud.dirty !== 0) { ui.hud.c.setTransform(1, 0, 0, 1, 0, 0); ui.hud.c.clearRect(0, 0, 9e3, 9e3); ui.hud.dirty = 0; } } if (G.on) ui.hud.dirty = 1; if ((G.on || G.demo) && !G.hold && G.w.o) G.render(Math.min(dt, .05)); };
G.step = frame;
let apk = null; const loop = t => { requestAnimationFrame(loop); const menu = !G.on && ui.pg !== 'cine'; if (t - last < (menu && mob ? 30 : 10)) return; const dt = Math.min(.1, (t - last) / 1000 || .016); last = t; if (window.manual || ui.busy === 2) return; adapt(dt); frame(dt); const sh = web && /Android/i.test(navigator.userAgent) && ui.pg === 'home'; if (sh !== apk) $('#apk').hidden = !(apk = sh); };
addEventListener('focusin', e => { if (e.target.tagName === 'INPUT') setTimeout(() => e.target.scrollIntoView({ block: 'center' }), 350); });
addEventListener('resize', () => { G.size(); ui.hud.size(); }); addEventListener('pointerdown', () => Sfx.init()); addEventListener('contextmenu', e => e.preventDefault());
$('#gl').addEventListener('webglcontextlost', e => { e.preventDefault(); location.reload(); });
if (code) ui.war.open(); else ui.home();
// الموقع يعمل بلا إنترنت بعد أول زيارة (التطبيق ملفاته داخله أصلًا)
if (web && 'serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => { });
window.G = G; window.booted = 1; clearTimeout(window.bootT); requestAnimationFrame(t => { last = t; loop(t); setTimeout(() => { $('#boot').remove(); $('#fade').classList.remove('on'); }, 60); });
