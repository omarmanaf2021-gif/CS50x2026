import * as THREE from 'three';

/* ======================================================================
   Facelet model (Kociemba order: U R F D L B, 9 stickers each)
   ====================================================================== */
const FACES = ['U', 'R', 'F', 'D', 'L', 'B'];
const COLORS = { U: '#ffffff', R: '#e5332a', F: '#1fae52', D: '#ffd500', L: '#ff8a00', B: '#1f5fe0' };
const FACE_NAMES_AR = { U: 'الأعلى', R: 'اليمين', F: 'الأمام', D: 'الأسفل', L: 'اليسار', B: 'الخلف' };
const SOLVED = FACES.map((f) => f.repeat(9)).join('');

let facelets = SOLVED.split('');   // letters, or '' for empty
let selected = 'U';

const $ = (id) => document.getElementById(id);

/* ---------- tabs ---------- */
document.querySelectorAll('.tab').forEach((t) =>
  t.addEventListener('click', () => {
    document.querySelectorAll('.tab').forEach((x) => x.classList.toggle('active', x === t));
    document.querySelectorAll('.view').forEach((v) =>
      v.classList.toggle('active', v.id === 'view-' + t.dataset.view));
    if (t.dataset.view === 'solver') resizeRenderer();
  }));

/* ---------- palette ---------- */
FACES.forEach((f) => {
  const s = document.createElement('button');
  s.className = 'swatch' + (f === selected ? ' sel' : '');
  s.style.background = COLORS[f];
  s.title = FACE_NAMES_AR[f];
  s.onclick = () => {
    selected = f;
    document.querySelectorAll('.swatch').forEach((x) => x.classList.toggle('sel', x === s));
  };
  $('palette').appendChild(s);
});

/* ---------- unfolded net:      U
                              L  F  R  B
                                 D        ---------- */
const NET_POS = { U: [1, 2], L: [2, 1], F: [2, 2], R: [2, 3], B: [2, 4], D: [3, 2] };
const stickerEls = [];
FACES.forEach((f, fi) => {
  const face = document.createElement('div');
  face.className = 'face';
  face.style.gridRow = NET_POS[f][0];
  face.style.gridColumn = NET_POS[f][1];
  for (let i = 0; i < 9; i++) {
    const idx = fi * 9 + i;
    const st = document.createElement('button');
    st.className = 'st' + (i === 4 ? ' center' : '');
    if (i === 4) st.dataset.f = f;
    else st.onclick = () => { facelets[idx] = selected; onEdit(); };
    stickerEls[idx] = st;
    face.appendChild(st);
  }
  $('net').appendChild(face);
});

function renderNet() {
  facelets.forEach((c, i) => {
    const el = stickerEls[i];
    el.classList.toggle('empty', !c);
    el.style.background = c ? COLORS[c] : '';
  });
  const counts = Object.fromEntries(FACES.map((f) => [f, 0]));
  facelets.forEach((c) => c && counts[c]++);
  $('counts').innerHTML = FACES.map((f) =>
    `<span class="${counts[f] > 9 ? 'bad' : ''}" style="border-bottom:3px solid ${COLORS[f]}">${counts[f]}/9</span>`).join('');
}

function setMsg(text, kind = '') { $('msg').textContent = text; $('msg').className = 'msg ' + kind; }

function onEdit() {
  renderNet();
  setMsg('');
  clearSolution();
  build3D(facelets.join(''));
}

$('btn-reset').onclick = () => { facelets = SOLVED.split(''); onEdit(); };
$('btn-clear').onclick = () => { facelets = facelets.map((c, i) => (i % 9 === 4 ? c : '')); onEdit(); };
$('btn-random').onclick = () => { facelets = Cube.random().asString().split(''); onEdit(); };

/* ---------- validation ---------- */
function validate(str) {
  if (str.length !== 54 || str.includes('_')) return 'يوجد مربعات غير ملوّنة.';
  for (const f of FACES) {
    const n = [...str].filter((c) => c === f).length;
    if (n !== 9) return `لون ${FACE_NAMES_AR[f]} مستخدم ${n} مرات بدل 9.`;
  }
  let cube;
  try { cube = Cube.fromString(str); } catch { return 'حالة المكعب غير صحيحة.'; }
  if (cube.asString() !== str) return 'بعض القطع غير موجودة في مكعب حقيقي — تأكد من الألوان.';
  if (new Set(cube.cp).size !== 8 || new Set(cube.ep).size !== 12) return 'هناك قطعة مكررة — تأكد من الألوان.';
  if (cube.co.reduce((a, b) => a + b, 0) % 3) return 'إحدى الزوايا ملتوية — هذه الحالة مستحيلة.';
  if (cube.eo.reduce((a, b) => a + b, 0) % 2) return 'إحدى الحواف مقلوبة — هذه الحالة مستحيلة.';
  const parity = (p) => { let s = 0; for (let i = 0; i < p.length; i++) for (let j = i + 1; j < p.length; j++) if (p[i] > p[j]) s++; return s % 2; };
  if (parity(cube.cp) !== parity(cube.ep)) return 'قطعتان مبدّلتان — هذه الحالة مستحيلة.';
  return null;
}

/* ---------- solver worker ---------- */
const worker = new Worker('solver-worker.js');
let solverReady = false, pendingSolve = null, solveId = 0;
worker.postMessage({ cmd: 'init' });
worker.onmessage = (e) => {
  const d = e.data;
  if (d.cmd === 'ready') {
    solverReady = true;
    if (pendingSolve) { worker.postMessage(pendingSolve); }
  } else if (d.cmd === 'solved' && d.id === solveId) {
    $('btn-solve').disabled = false;
    const moves = d.solution.trim() ? d.solution.trim().split(/\s+/) : [];
    if (!moves.length) { setMsg('المكعب محلول بالفعل!', 'ok'); return; }
    setMsg(`تم! الحل في ${moves.length} حركة.`, 'ok');
    loadSolution(moves);
  } else if (d.cmd === 'error' && d.id === solveId) {
    $('btn-solve').disabled = false;
    setMsg('تعذّر الحل: ' + d.message, 'err');
  }
};

$('btn-solve').onclick = () => {
  const str = facelets.map((c) => c || '_').join('');
  const err = validate(str);
  if (err) { setMsg(err, 'err'); return; }
  $('btn-solve').disabled = true;
  setMsg(solverReady ? 'جاري الحساب…' : 'جاري تجهيز الخوارزمية (أول مرة فقط)…');
  const msg = { cmd: 'solve', facelets: str, id: ++solveId };
  if (solverReady) worker.postMessage(msg); else pendingSolve = msg;
};

/* ======================================================================
   3D cube
   ====================================================================== */
const stage = $('stage');
const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
renderer.setPixelRatio(Math.min(devicePixelRatio, 2));
stage.appendChild(renderer.domElement);
const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(35, 1, 0.1, 100);
camera.position.set(0, 0, 11);
scene.add(new THREE.AmbientLight(0xffffff, 2.2));
const dl = new THREE.DirectionalLight(0xffffff, 1.5); dl.position.set(4, 6, 8); scene.add(dl);

const root = new THREE.Group();
root.rotation.set(0.5, -0.65, 0);
scene.add(root);

function resizeRenderer() {
  const w = stage.clientWidth, h = stage.clientHeight;
  if (!w || !h) return;
  renderer.setSize(w, h, false);
  camera.aspect = w / h;
  camera.updateProjectionMatrix();
}
new ResizeObserver(resizeRenderer).observe(stage);

// Facelet index -> cubie position + outward normal
function faceletPos(face, i) {
  const r = Math.floor(i / 3), c = i % 3;
  switch (face) {
    case 'U': return { p: [c - 1, 1, r - 1], n: [0, 1, 0] };
    case 'R': return { p: [1, 1 - r, 1 - c], n: [1, 0, 0] };
    case 'F': return { p: [c - 1, 1 - r, 1], n: [0, 0, 1] };
    case 'D': return { p: [c - 1, -1, 1 - r], n: [0, -1, 0] };
    case 'L': return { p: [-1, 1 - r, c - 1], n: [-1, 0, 0] };
    case 'B': return { p: [1 - c, 1 - r, -1], n: [0, 0, -1] };
  }
}

const bodyGeo = new THREE.BoxGeometry(0.96, 0.96, 0.96);
const bodyMat = new THREE.MeshStandardMaterial({ color: 0x0d0e12, roughness: 0.6 });
const stickerGeo = new THREE.PlaneGeometry(0.82, 0.82);
const stickerMats = Object.fromEntries(Object.entries(COLORS).map(([k, v]) =>
  [k, new THREE.MeshStandardMaterial({ color: v, roughness: 0.35 })]));
stickerMats[''] = new THREE.MeshStandardMaterial({ color: 0x3a3f52, roughness: 0.6 });
let cubies = [];

function build3D(str) {
  cubies.forEach((c) => root.remove(c));
  cubies = [];
  const map = new Map();
  for (let x = -1; x <= 1; x++) for (let y = -1; y <= 1; y++) for (let z = -1; z <= 1; z++) {
    const g = new THREE.Group();
    g.position.set(x, y, z);
    g.add(new THREE.Mesh(bodyGeo, bodyMat));
    root.add(g); cubies.push(g); map.set(`${x},${y},${z}`, g);
  }
  FACES.forEach((f, fi) => {
    for (let i = 0; i < 9; i++) {
      const { p, n } = faceletPos(f, i);
      const ch = str[fi * 9 + i];
      const m = new THREE.Mesh(stickerGeo, stickerMats[ch === '_' ? '' : ch] || stickerMats['']);
      m.position.set(n[0] * 0.485, n[1] * 0.485, n[2] * 0.485);
      m.lookAt(n[0] * 2, n[1] * 2, n[2] * 2);
      map.get(p.join(',')).add(m);
    }
  });
}

// Move definitions: axis, layer, quarter-turn angle (clockwise looking at face)
const MOVE_DEF = {
  U: ['y', 1, -1], D: ['y', -1, 1],
  R: ['x', 1, -1], L: ['x', -1, 1],
  F: ['z', 1, -1], B: ['z', -1, 1],
};
const AXES = { x: new THREE.Vector3(1, 0, 0), y: new THREE.Vector3(0, 1, 0), z: new THREE.Vector3(0, 0, 1) };

function parseMove(m) {
  const [axis, layer, dir] = MOVE_DEF[m[0]];
  const turns = m[1] === '2' ? 2 : m[1] === "'" ? -1 : 1;
  return { axis, layer, angle: dir * turns * Math.PI / 2 };
}

let anim = null; // {pivot, axis, angle, t, dur, members, resolve}
function animateMove(m, instant = false) {
  return new Promise((resolve) => {
    const { axis, layer, angle } = parseMove(m);
    const members = cubies.filter((c) => Math.round(c.position[axis]) === layer);
    const pivot = new THREE.Group();
    root.add(pivot);
    members.forEach((c) => pivot.attach(c));
    const dur = instant ? 0 : (Math.abs(angle) > 2 ? 520 : 340) / speed();
    anim = { pivot, axis, angle, start: performance.now(), dur, members, resolve };
    if (instant) finishAnim();
  });
}
function finishAnim() {
  const a = anim; anim = null;
  a.pivot.rotation[a.axis] = a.angle;
  a.pivot.updateMatrixWorld();
  a.members.forEach((c) => {
    root.attach(c);
    c.position.set(Math.round(c.position.x), Math.round(c.position.y), Math.round(c.position.z));
    const e = new THREE.Euler().setFromQuaternion(c.quaternion);
    const snap = (v) => Math.round(v / (Math.PI / 2)) * (Math.PI / 2);
    c.rotation.set(snap(e.x), snap(e.y), snap(e.z));
  });
  root.remove(a.pivot);
  a.resolve();
}
const ease = (t) => (t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2);

function loop(now) {
  if (anim) {
    const t = Math.min(1, (now - anim.start) / anim.dur);
    anim.pivot.rotation[anim.axis] = anim.angle * ease(t);
    if (t >= 1) finishAnim();
  }
  renderer.render(scene, camera);
  requestAnimationFrame(loop);
}
requestAnimationFrame(loop);

// drag to rotate view
let drag = null;
stage.addEventListener('pointerdown', (e) => { drag = { x: e.clientX, y: e.clientY }; stage.setPointerCapture(e.pointerId); });
stage.addEventListener('pointermove', (e) => {
  if (!drag) return;
  root.rotation.y += (e.clientX - drag.x) * 0.01;
  root.rotation.x = Math.max(-1.4, Math.min(1.4, root.rotation.x + (e.clientY - drag.y) * 0.01));
  drag = { x: e.clientX, y: e.clientY };
});
stage.addEventListener('pointerup', () => (drag = null));

/* ======================================================================
   Solution player
   ====================================================================== */
let solution = [], step = 0, playing = false, busy = false;
const speed = () => parseFloat($('speed').value);

function describe(m) {
  const face = FACE_NAMES_AR[m[0]];
  if (m[1] === '2') return `أدر وجه ${face} نصف دورة (180°)`;
  if (m[1] === "'") return `أدر وجه ${face} ربع دورة عكس عقارب الساعة`;
  return `أدر وجه ${face} ربع دورة مع عقارب الساعة`;
}
const invert = (m) => (m[1] === '2' ? m : m[1] === "'" ? m[0] : m[0] + "'");

function renderMoves() {
  $('moves').innerHTML = '';
  solution.forEach((m, i) => {
    const s = document.createElement('span');
    s.className = 'mv' + (i < step ? ' done' : '') + (i === step ? ' cur' : '');
    s.textContent = m;
    s.onclick = () => goTo(i);
    $('moves').appendChild(s);
  });
  const cur = solution[step];
  $('move-big').textContent = solution.length ? (cur || '✓') : '—';
  $('move-desc').textContent = solution.length ? (cur ? `${step + 1}/${solution.length} — ${describe(cur)}` : 'تم حل المكعب!') : '';
  ['btn-first', 'btn-prev'].forEach((b) => ($(b).disabled = !solution.length || step === 0));
  ['btn-next', 'btn-last', 'btn-play'].forEach((b) => ($(b).disabled = !solution.length || step >= solution.length));
  $('btn-play').textContent = playing ? '⏸' : '▶';
}

function clearSolution() { solution = []; step = 0; playing = false; renderMoves(); }
function loadSolution(moves) { build3D(facelets.join('')); solution = moves; step = 0; playing = false; renderMoves(); }

async function next(instant = false) {
  if (busy || step >= solution.length) return;
  busy = true; await animateMove(solution[step], instant); step++; busy = false; renderMoves();
}
async function prev(instant = false) {
  if (busy || step <= 0) return;
  busy = true; step--; await animateMove(invert(solution[step]), instant); busy = false; renderMoves();
}
async function goTo(i) {
  playing = false;
  while (step < i) await next(true);
  while (step > i) await prev(true);
  renderMoves();
}
async function play() {
  playing = !playing; renderMoves();
  while (playing && step < solution.length) {
    await next();
    await new Promise((r) => setTimeout(r, 120 / speed()));
  }
  playing = false; renderMoves();
}
$('btn-next').onclick = () => { playing = false; next(); };
$('btn-prev').onclick = () => { playing = false; prev(); };
$('btn-first').onclick = () => goTo(0);
$('btn-last').onclick = () => goTo(solution.length);
$('btn-play').onclick = play;

renderNet();
build3D(SOLVED);
renderMoves();

/* ======================================================================
   Speedcubing timer
   ====================================================================== */
const MOVE_FACES = ['U', 'D', 'R', 'L', 'F', 'B'];
const AXIS_OF = { U: 0, D: 0, R: 1, L: 1, F: 2, B: 2 };
function genScramble(n = 20) {
  const out = [];
  while (out.length < n) {
    const f = MOVE_FACES[Math.floor(Math.random() * 6)];
    const last = out[out.length - 1], prev2 = out[out.length - 2];
    if (last && last[0] === f) continue;
    if (last && prev2 && AXIS_OF[last[0]] === AXIS_OF[f] && prev2[0] === f) continue;
    out.push(f + ['', "'", '2'][Math.floor(Math.random() * 3)]);
  }
  return out.join(' ');
}

let times = JSON.parse(localStorage.getItem('cubelab-times') || '[]');
let tState = 'idle'; // idle | hold | ready | inspect | running
let tStart = 0, holdTimer = null, raf = null, inspectStart = 0;
const clock = $('clock');
const fmt = (ms) => (ms == null ? '—' : ms === Infinity ? 'DNF' : (ms / 1000).toFixed(2));

function newScramble() { $('scramble').textContent = genScramble(); }

function avg(n) {
  if (times.length < n) return null;
  const last = times.slice(-n).map((t) => t.ms).sort((a, b) => a - b);
  const mid = last.slice(1, -1);
  return mid.reduce((a, b) => a + b, 0) / mid.length;
}
function renderTimes() {
  localStorage.setItem('cubelab-times', JSON.stringify(times));
  const best = times.length ? Math.min(...times.map((t) => t.ms)) : null;
  $('stats').innerHTML = [['best', best], ['ao5', avg(5)], ['ao12', avg(12)], ['solves', times.length]]
    .map(([k, v]) => `<div><small>${k}</small><b>${k === 'solves' ? v : fmt(v)}</b></div>`).join('');
  $('history').innerHTML = '';
  times.slice().reverse().forEach((t, ri) => {
    const i = times.length - 1 - ri;
    const li = document.createElement('li');
    li.innerHTML = `<span>${fmt(t.ms)}</span><span style="color:var(--muted);font-size:12px">${t.scramble.slice(0, 26)}…</span>`;
    const del = document.createElement('button'); del.textContent = '✕';
    del.onclick = () => { times.splice(i, 1); renderTimes(); };
    li.appendChild(del);
    $('history').appendChild(li);
  });
}

function tick() {
  if (tState === 'running') clock.textContent = fmt(performance.now() - tStart);
  else if (tState === 'inspect' || tState === 'hold' || tState === 'ready') {
    if (inspectStart) clock.textContent = Math.max(0, 15 - Math.floor((performance.now() - inspectStart) / 1000));
  }
  raf = requestAnimationFrame(tick);
}

function press() {
  if (tState === 'running') {
    const ms = performance.now() - tStart;
    tState = 'idle'; inspectStart = 0;
    document.body.classList.remove('timing');
    clock.className = 'clock'; clock.textContent = fmt(ms);
    times.push({ ms, scramble: $('scramble').textContent, at: Date.now() });
    renderTimes(); newScramble();
    return;
  }
  if (tState === 'idle' && $('inspection').checked) {
    tState = 'inspect'; inspectStart = performance.now(); clock.className = 'clock inspect';
    document.body.classList.add('timing');
    return 'consumed';
  }
  if (tState === 'idle' || tState === 'inspect') {
    tState = 'hold'; clock.className = 'clock hold';
    if (!inspectStart) clock.textContent = '0.00';
    holdTimer = setTimeout(() => { if (tState === 'hold') { tState = 'ready'; clock.className = 'clock ready'; } }, 450);
  }
}
let skipRelease = false;
function release() {
  if (skipRelease) { skipRelease = false; return; }
  clearTimeout(holdTimer);
  if (tState === 'ready') {
    tState = 'running'; tStart = performance.now(); inspectStart = 0;
    clock.className = 'clock'; document.body.classList.add('timing');
  } else if (tState === 'hold') {
    tState = inspectStart ? 'inspect' : 'idle';
    clock.className = inspectStart ? 'clock inspect' : 'clock';
  }
}
const timerActive = () => $('view-timer').classList.contains('active');
function down() { if (press() === 'consumed') skipRelease = true; }
document.addEventListener('keydown', (e) => {
  if (!timerActive() || e.repeat) return;
  if (e.code === 'Space') { e.preventDefault(); down(); }
  else if (tState === 'running') press();
});
document.addEventListener('keyup', (e) => { if (timerActive() && e.code === 'Space') release(); });
const tp = document.querySelector('.timer-panel');
tp.addEventListener('pointerdown', (e) => { if (e.target.closest('button,input,label,.history')) return; e.preventDefault(); down(); });
tp.addEventListener('pointerup', (e) => { if (e.target.closest('button,input,label,.history')) return; release(); });

$('btn-new-scramble').onclick = newScramble;
$('btn-clear-times').onclick = () => { if (confirm('مسح كل الأوقات؟')) { times = []; renderTimes(); } };
newScramble(); renderTimes(); tick();

// test hook
window.__cubelab = { getCubies: () => cubies, root, goTo, getSolution: () => solution };
