import { Save } from './save.js';
import { Q, initWorld } from './world.js';
import { Game } from './play.js';
import { UI } from './ui.js';
import { Sfx } from './audio.js';
import { Tex } from './geo.js';
const $ = s => document.querySelector(s), P = new URLSearchParams(location.search);
const mob = /Android|iPhone|iPad|Mobile/i.test(navigator.userAgent), mem = navigator.deviceMemory || 4, cores = navigator.hardwareConcurrency || 4;
Q.lvl = P.has('q') ? +P.get('q') : Save.d.q >= 0 ? Save.d.q : mob ? (mem >= 6 && cores >= 8 ? 1 : mem <= 3 ? 0 : 1) : 2; Tex.aniso = [1, 4, 8][Q.lvl];
await new Promise(r => setTimeout(r, 30));
let G; try { G = new Game($('#gl')); initWorld(); G.ready(); } catch (e) { console.error(e); bootFail(); throw e; }
const ui = new UI(G); G.ui = ui;
if (window.Droid && Droid.orient) Droid.orient(false);
const code = (P.get('join') || '').toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 12);
if (code) { ui.war.code = code; history.replaceState(null, '', location.pathname); }
const web = !window.Droid && location.protocol.startsWith('http') && /netlify\.app$/.test(location.hostname);
let last = 0, slow = 0, fast = 0; const adapt = dt => { if (P.has('q') || !G.on || G.hold) return; if (dt > .036) { slow++; fast = 0; } else { slow = Math.max(0, slow - .5); fast++; } if (slow > 50 && G.pr > .55) { G.pr = Math.max(.55, G.pr - .12); slow = 0; G.size(); } else if (fast > 1500 && G.pr < 1) { G.pr = Math.min(1, G.pr + .08); fast = 0; G.size(); } };
const frame = dt => { if (G.on && !G.hold) { ui.hud.pre(dt); G.tick(dt); if (G.on) ui.hud.draw(); } else if (G.demo && G.cine) { G.cine.tick(Math.min(dt, .05)); ui.hud.c.clearRect(0, 0, 9e3, 9e3); } if ((G.on || G.demo) && !G.hold && G.w.o) G.render(Math.min(dt, .05)); };
G.step = frame; G.r.compileAsync = null;
const loop = t => { requestAnimationFrame(loop); const dt = Math.min(.1, (t - last) / 1000 || .016); last = t; if (window.manual) return; adapt(dt); frame(dt); $('#apk').hidden = !(web && /Android/i.test(navigator.userAgent) && ui.pg === 'home'); };
addEventListener('focusin', e => { if (e.target.tagName === 'INPUT') setTimeout(() => e.target.scrollIntoView({ block: 'center' }), 350); });
addEventListener('resize', () => { G.size(); ui.hud.size(); }); addEventListener('pointerdown', () => Sfx.init()); addEventListener('contextmenu', e => e.preventDefault());
$('#gl').addEventListener('webglcontextlost', e => { e.preventDefault(); location.reload(); });
if (code) ui.war.open(); else ui.home();
window.G = G; window.booted = 1; clearTimeout(window.bootT); requestAnimationFrame(t => { last = t; loop(t); setTimeout(() => { $('#boot').remove(); $('#fade').classList.remove('on'); }, 60); });
