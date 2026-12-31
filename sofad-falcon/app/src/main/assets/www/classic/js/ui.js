'use strict';
// الشاشات والتحكم والحلقة الرئيسية
const $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)];
const cv = $('#cv'), ctx = cv.getContext('2d', { alpha: false }), stage = $('#stage');
const UI = { screen: 'title', S: 2, paused: false, taps: 0 };
const ico = k => `<svg><use href="#i-${k}"/></svg>`;
Save.load();

// ---------- المقاسات ----------
function fit() {
  const w = innerWidth, h = innerHeight, H = clamp(h / w * 360, 580, 820), k = Math.min(w / 360, h / H), cw = Math.floor(360 * k), ch = h / w > 580 / 360 && k === w / 360 ? h : Math.floor(H * k);
  G.H = H; stage.style.width = cw + 'px'; stage.style.height = Math.min(ch, h) + 'px'; 
  const z = clamp(Math.min(k / 1.08, h / 740), .8, 2.4); for (const e of stage.children) if (e !== cv) e.style.zoom = z; // الواجهة تتحجّم مع الشاشة
 
  UI.k = k; const S = clamp(k * Math.min(devicePixelRatio || 1, 3) * (UI.q || 1), 1, 3); setScale(S);
  if (!UI.artS || Math.abs(UI.artS - S) > .6 && !UI.q) { UI.artS = clamp(S, 1.5, 2.6); Art.build(UI.artS); }
}
function setScale(S) { UI.S = S; cv.width = Math.round(360 * S); cv.height = Math.round(G.H * S); }
addEventListener('resize', fit);

// ---------- التنقل ----------
function show(id) {
  UI.screen = id; for (const s of ['title', 'map', 'hangar']) $('#' + s).hidden = s !== id; $('#hud').hidden = id !== 'play'; $('#modal').hidden = true; $('#warn').hidden = true; UI.modal = null; UI.paused = false; $('#say').className = '';
  if (id !== 'play') { Music.set('menu'); G.state = 'idle'; }
  if (id === 'title') { titleScene(); const d = Save.d; $('#bPlay span').textContent = d.level === 1 && !d.stars[1] ? 'ابدأ القتال' : d.won ? 'واجه الوحش من جديد' : 'أكمل القتال'; const I = levelInfo(d.level); $('#bPlay small').textContent = `المرحلة ${d.level}، ${I.R.name}`; $('#bHangar .dot').hidden = !canBuy(); $$('.tog button').forEach(b => b.classList.toggle('off', !d[b.dataset.k])); }
  if (id === 'map') drawMap(); if (id === 'hangar') drawHangar();
  $$('.purse span').forEach(e => e.textContent = fmt(Save.d.coins));
}
const canBuy = () => Object.keys(UPS).some(k => Save.d.up[k] < UPS[k].max && upCost(k, Save.d.up[k]) <= Save.d.coins) || JETS.some((j, i) => !Save.d.jets.includes(i) && j.cost <= Save.d.coins);
function modal(html, cls = '') { const c = $('#card'); c.className = cls; c.innerHTML = html; $('#modal').hidden = false; c.scrollTop = 0; }
const closeModal = () => { $('#modal').hidden = true; UI.modal = null; };
const on = (el, fn) => (typeof el === 'string' ? $(el) : el).addEventListener('click', e => { Sfx.init(); Sfx.play('tap'); fn(e); });

function titleScene() { Terrain.prepare('lava', Math.min(UI.artS, 2)); G.start(LAST); G.state = 'title'; const b = new Beast('', levelInfo(LAST)); b.y = 96; b.t = 0; b.parts.forEach(q => { if (q.id !== 'hand') q.open = true; }); G.boss = b; G.scroll = 26; }

// ---------- الخريطة ----------
function drawMap() {
  const d = Save.d, box = $('#mapScroll'); box.innerHTML = '';
  const io = new IntersectionObserver(es => es.forEach(e => { if (e.isIntersecting) { io.unobserve(e.target); const c = e.target.querySelector('canvas'), k = 1.5; c.width = 360 * k; c.height = 960 * k; const g = c.getContext('2d'); g.scale(k, k); Terrain.paint(g, REGIONS[e.target.dataset.r].terrain, 0, 960); } }), { root: box, rootMargin: '300px' });
  for (let r = REGIONS.length - 1; r >= 0; r--) {
    const R = REGIONS[r], a = r * PER + 1, z = a + PER - 1, locked = d.level < a, free = d.level > z || (z === LAST && d.won), el = document.createElement('div');
    el.className = 'reg ' + (locked ? 'lock occ' : free ? 'free' : 'occ'); el.dataset.r = r;
    const st = Array.from({ length: PER }, (_, i) => d.stars[a + i] || 0).reduce((x, y) => x + y, 0);
    let h = `<canvas></canvas><div class="hd"><div><h3>${R.name}</h3><p>${R.land === 'sofad' ? 'أرض سوفاد' : 'أرض دوركا'}، المراحل ${a} إلى ${z}</p></div><b>${free ? (R.land === 'sofad' ? 'محرّرة' : 'سقطت') + ' ' + st + '/45' : locked ? 'مغلقة' : 'تحت الهجوم'}</b></div>`;
    for (let i = 0; i < PER; i++) {
      const n = a + i, y = 915 - i * 55.5, x = Terrain.roadX(y), I = levelInfo(n), big = ['boss', 'final'].includes(I.type), done = d.stars[n], can = n <= d.level;
      h += `<button class="nd ${big ? 'big' : ''} ${done ? 'done' : ''} ${!can ? 'no' : ''} ${n === d.level && !done ? 'now' : ''}" data-n="${n}" ${can ? '' : 'disabled'} aria-label="المرحلة ${n}" style="left:${x / 3.6}%;top:${y / 9.6}%">${big ? ico('skull') + `<small>${n}</small>` : I.type === 'ace' ? ico('aim') : n}${done ? `<span class="st">${ico('star').repeat(done)}</span>` : ''}</button>`;
    }
    el.innerHTML = h; box.append(el); io.observe(el);
  }
  const cur = box.querySelector(`[data-n="${d.level}"]`); if (cur) box.scrollTop = cur.closest('.reg').offsetTop + cur.offsetTop - box.offsetTop - box.clientHeight * .5;
}
$('#mapScroll').addEventListener('click', e => { const b = e.target.closest('.nd'); if (b && !b.disabled) { Sfx.init(); Sfx.play('tap'); brief(+b.dataset.n); } });

// ---------- الحظيرة ----------
function drawHangar(keep) {
  const d = Save.d, J = $('#jets'), sc = J.scrollLeft; $$('.purse span').forEach(e => e.textContent = fmt(d.coins));
  J.innerHTML = JETS.map((j, i) => { const own = d.jets.includes(i), sel = d.jet === i; return `<div class="jet ${own ? '' : 'lk'}"><canvas width="352" height="352"></canvas><h3>${j.name}</h3><p>${j.note}${j.perk ? `<span class="perk">${j.perk}</span>` : ''}</p><button class="btn ${sel ? 'line' : 'gold'}" data-j="${i}" ${sel ? 'disabled' : ''}>${sel ? 'طائرتك الحالية' : own ? 'اختر الطائرة' : 'شراء ' + fmt(j.cost) + ' ذهبة'}</button></div>`; }).join('');
  $$('#jets canvas').forEach((c, i) => { const g = c.getContext('2d'); g.translate(176, 176); g.scale(5.4, 5.4); drawJet(g, i); });
  $('#ups').innerHTML = Object.entries(UPS).map(([k, u]) => { const l = d.up[k], mx = l >= u.max, c = upCost(k, l); return `<div class="up"><h3>${u.name}</h3><p>${u.desc(l)}</p><div class="pips">${Array.from({ length: u.max }, (_, i) => `<i class="${i < l ? 'on' : ''}"></i>`).join('')}</div><button class="btn ${!mx && c <= d.coins ? 'gold' : ''}" data-u="${k}" ${mx || c > d.coins ? 'disabled' : ''}>${mx ? 'الحد الأقصى' : `<em class="coin"></em>${fmt(c)}`}</button></div>`; }).join('');
  if (keep) J.scrollLeft = sc; else requestAnimationFrame(() => J.children[d.jet]?.scrollIntoView({ inline: 'center', block: 'nearest' }));
}
$('#hangar .body').addEventListener('click', e => {
  const b = e.target.closest('button'), d = Save.d; if (!b || b.disabled) return; Sfx.init();
  if (b.dataset.u) { if (!buyUp(b.dataset.u)) return; }
  else { const i = +b.dataset.j; if (!d.jets.includes(i)) { if (d.coins < JETS[i].cost) { Sfx.play('no'); b.textContent = `ينقصك ${fmt(JETS[i].cost - d.coins)}`; return; } d.coins -= JETS[i].cost; d.jets.push(i); } d.jet = i; }
  Sfx.play('buy'); Save.save(); drawHangar(1);
});
function buyUp(k) { const d = Save.d, c = upCost(k, d.up[k]); if (d.up[k] >= UPS[k].max || c > d.coins) return false; d.coins -= c; d.up[k]++; return true; }

// ---------- قبل المرحلة ----------
function brief(n) {
  const I = levelInfo(n), d = Save.d;
  if (I.idx === 0 && !d.seen[I.region]) { UI.modal = 'story'; modal(`<div class="cap"><h2>${I.R.name}</h2><p>${I.R.land === 'sofad' ? 'أرض سوفاد المحتلة' : 'داخل دوركا'}</p></div><div class="in"><p>${I.R.story}</p><button class="btn gold" id="go">إلى الطائرة</button></div>`); on('#go', () => { d.seen[I.region] = 1; Save.save(); brief(n); }); return; }
  const kinds = [...new Set(buildWaves(I, RNG(n * 31 + 7)).flat().map(f => f.kind))].slice(0, 8); UI.modal = 'brief';
  modal(`<div class="cap"><h2>المرحلة ${n}</h2><p>${I.type === 'boss' ? I.R.boss[1] : I.T.name}، ${I.R.name}</p></div><div class="in"><p class="goal">${I.T.goal}</p><div class="foes">${kinds.map(k => `<div><canvas width="108" height="108" data-k="${k}"></canvas>${FOES[k].name}</div>`).join('')}</div><button class="btn gold" id="go">انطلق</button><button class="btn" id="no">${canBuy() ? 'طوّر طائرتك أولًا' : 'رجوع'}</button></div>`);
  $$('#card canvas').forEach(c => { const g = c.getContext('2d'), s = Art.sp[c.dataset.k], T = Art.sp[c.dataset.k + 'T'], k = 92 / Math.max(s.w, s.h); g.translate(54, 54); g.scale(k, k); put(g, s, 0, 0, FOES[c.dataset.k].g ? 0 : Math.PI); if (T) put(g, T, 0, 0, 0); });
  on('#go', () => play(n)); on('#no', () => canBuy() ? show('hangar') : UI.screen === 'map' ? closeModal() : show('title'));
}
function play(n) {
  Terrain.prepare(REGIONS[Math.floor((n - 1) / PER)].terrain, Math.min(UI.artS, 2)); show('play'); G.scroll = 42; G.start(n); Music.set('battle'); UI.hs = {}; $('#bossbar').hidden = true; $('#chip').hidden = !['raid', 'escort'].includes(G.info.type); $('#combo').style.opacity = 0;
  say(n === 1 ? 'اسحب إصبعك لتحريك الطائرة. الرصاص يُطلق وحده' : `المرحلة ${n}: ${G.info.T.goal}`, 3.2);
  if (n === 2) setTimeout(() => G.n === 2 && G.state === 'play' && say('الزر الأحمر: ضربة جوية تمسح الشاشة'), 5000);
}
let sayT; function say(m, s = 2.6) { const e = $('#say'); e.textContent = m; e.className = 'on'; clearTimeout(sayT); sayT = setTimeout(() => e.className = '', s * 1000); }
G.on.say = m => say(m, 3); G.on.ally = m => setTimeout(() => say(m, 2.2), 3000);
G.on.boss = b => { Music.set('boss'); Sfx.play('alarm'); $('#warn h2').textContent = b.name; $('#warn').hidden = false; setTimeout(() => { $('#warn').hidden = true; }, 2300); $('#bossbar span').textContent = b.name; $('#bossbar').hidden = false; if (b.type === 'beast') setTimeout(() => { Sfx.play('roar'); vibe(500); say('حطّم مخلبيه أولًا!', 3); }, 2400); };
G.on.cleared = () => say(G.n === LAST ? 'سقط الوحش الأعظم!' : 'أحسنت! المنطقة آمنة', 2);
G.on.end = r => {
  const d = Save.d; let bonus = 0;
  if (r.win) { const first = !d.stars[r.n]; bonus = Math.round((first ? 45 : 14) * coinMul(r.n) * (1 + r.stars * .25)); d.stars[r.n] = Math.max(d.stars[r.n] || 0, r.stars); if (r.n === d.level && d.level < LAST) d.level++; if (r.n === LAST) d.won = true; }
  d.coins += r.coins + bonus; d.best = Math.max(d.best, r.score); Save.save(); UI.last = r; Music.set('menu'); Sfx.play(r.win ? 'win' : 'lose');
  if (r.win && r.n === LAST) return ending(0, r); result(r, bonus);
};
function result(r, bonus) {
  UI.modal = 'result'; const w = r.win, freed = w && r.n % PER === 0 && r.n < LAST, R = levelInfo(r.n).R;
  modal(`<div class="cap"><h2>${w ? (freed ? (R.land === 'sofad' ? 'منطقة محرّرة!' : 'سقط المعقل!') : 'انتصار!') : 'سقطت المهمة'}</h2><p>${w ? (freed ? R.name : `المرحلة ${r.n}`) : r.why}</p></div><div class="in">${w ? `<div class="big3">${[1, 2, 3].map(i => `<svg class="${i <= r.stars ? 'on' : ''}"><use href="#i-star"/></svg>`).join('')}</div>` : `<p>${TIPS[(r.n + r.killed) % TIPS.length]}</p>`}<dl class="stats"><div><dt>أهداف مدمّرة</dt><dd>${r.killed}</dd></div><div><dt>النقاط</dt><dd>${fmt(r.score)}</dd></div><div><dt>الذهب</dt><dd>${fmt(r.coins + bonus)} <em class="coin"></em></dd></div></dl>${w && r.n < LAST ? '<button class="btn gold" id="nx">المرحلة التالية</button>' : '<button class="btn gold" id="re">حاول من جديد</button>'}<div class="two"><button class="btn" id="hg">الحظيرة${canBuy() ? '<i class="dot"></i>' : ''}</button><button class="btn" id="mp">الخريطة</button></div></div>`, w ? '' : 'bad');
  if ($('#nx')) on('#nx', () => brief(r.n + 1)); if ($('#re')) on('#re', () => play(r.n)); on('#hg', () => show('hangar')); on('#mp', () => show('map'));
}
function ending(i, r) { UI.modal = 'end'; modal(`<div class="cap"><h2>${i ? 'فجر سوفاد' : 'انتهى الاحتلال'}</h2></div><div class="in"><p>${ENDING[i]}</p><button class="btn gold" id="go">${i < ENDING.length - 1 ? 'التالي' : 'إلى سوفاد الحرّة'}</button></div>`); on('#go', () => i < ENDING.length - 1 ? ending(i + 1, r) : result(r, 0)); }
function pause() {
  if (UI.screen !== 'play' || UI.modal || G.state === 'idle') return; UI.paused = true; UI.modal = 'pause';
  modal(`<div class="cap"><h2>استراحة محارب</h2><p>المرحلة ${G.n}، ${G.info.R.name}</p></div><div class="in"><p>${TIPS[G.n % TIPS.length]}</p><button class="btn gold" id="go">أكمل القتال</button><div class="two"><button class="btn" id="re">إعادة</button><button class="btn" id="mp">انسحاب</button></div></div>`);
  on('#go', () => { UI.paused = false; closeModal(); }); on('#re', () => play(G.n)); on('#mp', () => show('map'));
}

// ---------- أزرار ----------
on('#bPlay', () => brief(Save.d.level)); on('#bMap', () => show('map')); on('#bHangar', () => show('hangar')); on('#bPause', pause); $$('.back').forEach(b => on(b, () => show('title')));
$$('.tog button').forEach(b => on(b, () => { const k = b.dataset.k; Save.d[k] = !Save.d[k]; b.classList.toggle('off', !Save.d[k]); Save.save(); vibe(40); }));
on('#ver', () => { if (++UI.taps === 7) { Save.d.level = LAST; Save.d.coins += 400000; Save.save(); $('#ver').textContent = 'وضع المطوّر: كل المراحل مفتوحة'; show('title'); } }); // سبع نقرات تفتح كل المراحل وتعطي ذهبًا للتجربة
$('#bBomb').addEventListener('pointerdown', e => { e.stopPropagation(); if (!UI.paused && !G.bomb()) Sfx.play('no'); });

// ---------- السحب بالإصبع ولوحة المفاتيح ----------
let ptr = null;
cv.addEventListener('pointerdown', e => { Sfx.init(); if (UI.screen !== 'play' || ptr) return; ptr = { id: e.pointerId, x: e.clientX, y: e.clientY }; try { cv.setPointerCapture(e.pointerId); } catch (_) { /* تجاهل */ } });
cv.addEventListener('pointermove', e => { if (!ptr || e.pointerId !== ptr.id) return; const k = 1.2 / UI.k; if (!UI.paused && G.p) { G.p.tx = clamp(G.p.tx + (e.clientX - ptr.x) * k, 14, 346); G.p.ty = clamp(G.p.ty + (e.clientY - ptr.y) * k, 70, G.H - 34); } ptr.x = e.clientX; ptr.y = e.clientY; });
for (const k of ['pointerup', 'pointercancel']) cv.addEventListener(k, e => { if (ptr && e.pointerId === ptr.id) ptr = null; });
const keys = {}; addEventListener('keydown', e => { keys[e.code] = 1; if (UI.screen === 'play' && !UI.modal) { if (e.code === 'Space') { e.preventDefault(); if (!e.repeat) G.bomb(); } if (e.code === 'KeyP') pause(); } if (e.code === 'Escape') window.onAndroidBack(); }); addEventListener('keyup', e => { keys[e.code] = 0; });
addEventListener('contextmenu', e => e.preventDefault()); document.addEventListener('visibilitychange', () => { if (document.hidden) { pause(); Sfx.ac?.suspend(); } else Sfx.ac?.resume(); });
// زر الرجوع في أندرويد: true يعني أن اللعبة تعاملت معه
window.onAndroidBack = () => { if (UI.modal === 'pause') { UI.paused = false; closeModal(); return true; } if (UI.modal === 'end') return true; if (UI.modal) { UI.screen === 'play' ? show('map') : closeModal(); return true; } if (UI.screen === 'play') { pause(); return true; } if (UI.screen !== 'title') { show('title'); return true; } location.href = '../index.html'; return true; };
if (window.Droid && Droid.orient) Droid.orient(true);

// ---------- الحلقة ----------
function hud() {
  const p = G.p, h = UI.hs, set = (k, v, fn) => { if (h[k] !== v) { h[k] = v; fn(v); } };
  set('hp', Math.ceil(p.hp), v => { $('#hp i').style.transform = `scaleX(${v / p.max})`; $('#hp span').textContent = v; $('#hp').className = v < p.max * .3 ? 'low' : ''; });
  set('sh', Math.round(p.shield), v => $('#hp b').style.transform = `scaleX(${Math.min(1, v / (p.max * .5))})`); set('co', Math.round(G.coins), v => $('#coins span').textContent = fmt(v));
  set('bo', p.bombs, v => { $('#bBomb b').textContent = v; $('#bBomb').classList.toggle('none', !v); }); set('pr', G.waves.length ? G.wi / G.waves.length : 1, v => $('#prog i').style.transform = `scaleX(${v})`);
  if (G.boss) set('bs', Math.round(G.boss.hp / G.boss.max * 400), v => $('#bossbar i').style.transform = `scaleX(${v / 400})`);
  if (G.info.type === 'raid') set('ch', G.depotsHit, v => $('#chip').textContent = `المستودعات ${v} من ${G.depots}`); if (G.info.type === 'escort') set('ch', G.trucks.filter(k => k.hp > 0).length, v => $('#chip').textContent = `شاحنات القافلة ${v} من 3`);
  set('cb', G.combo >= 5 ? G.combo : 0, v => { const e = $('#combo'); if (v) e.textContent = `متتالية ${v}`; e.style.opacity = v ? 1 : 0; });
}
let lt = 0, acc = 0, slowN = 0; const DT = 1 / 60;
function frame(ts) {
  requestAnimationFrame(frame); if (UI.manual) return; const el = Math.min(.1, (ts - lt) / 1000 || 0); lt = ts;
  if (UI.screen === 'play') {
    if (!UI.paused) { const k = 300 * el, p = G.p; if (keys.ArrowLeft || keys.KeyA) p.tx -= k; if (keys.ArrowRight || keys.KeyD) p.tx += k; if (keys.ArrowUp || keys.KeyW) p.ty -= k; if (keys.ArrowDown || keys.KeyS) p.ty += k; acc += el; let c = 0; while (acc >= DT && c++ < 5) { if (G.state !== 'idle') G.step(DT); acc -= DT; } if (acc > DT) acc = 0; }
    G.render(ctx, UI.S); hud();
    // جودة تكيفية للأجهزة الضعيفة
    if (!UI.paused && el > .024) slowN++; else slowN = Math.max(0, slowN - .34); if (slowN > 90 && UI.S > 1.2) { slowN = 0; UI.q = (UI.q || 1) * .8; setScale(Math.max(1.1, UI.S * .8)); }
  } else if (UI.screen === 'title') { G.t += el; G.dist += 26 * el; const b = G.boss, p = G.p; b.t += el; b.place(); p.intro = 0; p.inv = 0; p.x = 180 + Math.sin(G.t * .8) * 34; p.y = G.H * .46 + Math.sin(G.t * 1.3) * 5; p.tilt = Math.cos(G.t * .8) * .4; for (const c of G.clouds) c.y = (c.y + 60 * el + 130) % (G.H + 260) - 130; G.render(ctx, UI.S); }
}
fit(); document.fonts?.load('20px Lalezar', 'صقر'); show('title'); requestAnimationFrame(frame);
window.G = G; window.UI = UI; window.Save = Save;
