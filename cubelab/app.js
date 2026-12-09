import * as THREE from 'three';
import { getPuzzle, PUZZLE_LIST, applyPerm, applyMoves, inverseMove, randomMoves, vec } from './puzzles.js';

const $ = (id) => document.getElementById(id);
const SVGNS = 'http://www.w3.org/2000/svg';

const HOLD_HINT = {
  cube3: 'امسك المكعب والوجه الأبيض للأعلى والأخضر باتجاهك.',
  cube2: 'امسك المكعب كما لوّنته: الوجه الأمامي في المخطط هو الوجه المقابل لك.',
  pyraminx: 'امسك الهرم والوجه الأوسط في المخطط باتجاهك والرأس للأعلى. الأحرف الصغيرة (u l r b) تعني الرؤوس الصغيرة فقط.',
  skewb: 'امسك المكعب والوجه الأمامي في المخطط باتجاهك. كل حركة تدير نصف المكعب حول زاوية (R U L B).',
};
const FACE_AR = {
  cube: { U: 'الأعلى', R: 'اليمين', F: 'الأمام', D: 'الأسفل', L: 'اليسار', B: 'الخلف' },
  skewb: { R: 'الزاوية السفلية اليمنى الخلفية', U: 'الزاوية العلوية اليسرى الخلفية', L: 'الزاوية السفلية اليسرى الأمامية', B: 'الزاوية السفلية اليسرى الخلفية' },
  pyraminx: { U: 'الرأس العلوي', L: 'الرأس الأيسر', R: 'الرأس الأيمن', B: 'الرأس الخلفي' },
};

let puzzleId = localStorage.getItem('cubelab-puzzle') || 'cube3';
if (!PUZZLE_LIST.some((x) => x.id === puzzleId)) puzzleId = 'cube3';
let P, meta, state, locked, selected;

/* ---------------- tabs ---------------- */
document.querySelectorAll('.tab').forEach((t) =>
  t.addEventListener('click', () => {
    document.querySelectorAll('.tab').forEach((x) => x.classList.toggle('active', x === t));
    document.querySelectorAll('.view').forEach((v) => v.classList.toggle('active', v.id === 'view-' + t.dataset.view));
    if (t.dataset.view === 'solver') resizeRenderer();
  }));

/* ---------------- puzzle bar ---------------- */
PUZZLE_LIST.forEach((x) => {
  const b = document.createElement('button');
  b.className = 'pz'; b.textContent = x.name; b.dataset.id = x.id;
  b.onclick = () => selectPuzzle(x.id);
  $('puzzlebar').appendChild(b);
});

function selectPuzzle(id) {
  puzzleId = id; localStorage.setItem('cubelab-puzzle', id);
  P = getPuzzle(id); meta = PUZZLE_LIST.find((x) => x.id === id);
  document.querySelectorAll('.pz').forEach((b) => b.classList.toggle('active', b.dataset.id === id));
  // stickers that no move can ever move (3x3 centres) are fixed reference colours
  const all = Object.values(P.moves);
  locked = P.stickers.map((_, i) => all.every((m) => m.perm[i] === i));
  selected = P.faces[0].key;
  state = P.solved.slice();
  $('hold-hint').textContent = HOLD_HINT[id] + ' اسحب المجسّم لتدويره.';
  document.body.classList.remove('step-play');
  buildPalette(); buildNet(); build3D(); onEdit();
  newScramble(); renderTimes();
}

/* ---------------- palette & net editor ---------------- */
const colorOf = (k) => (k ? P.faces.find((f) => f.key === k).color : '');

function buildPalette() {
  $('palette').innerHTML = '';
  P.faces.forEach((f) => {
    const s = document.createElement('button');
    s.className = 'swatch' + (f.key === selected ? ' sel' : '');
    s.style.background = f.color;
    s.onclick = () => { selected = f.key; document.querySelectorAll('.swatch').forEach((x) => x.classList.toggle('sel', x === s)); };
    $('palette').appendChild(s);
  });
}

let netEls = [];
function buildNet() {
  const svg = $('net');
  svg.innerHTML = '';
  let minX = 1e9, minY = 1e9, maxX = -1e9, maxY = -1e9;
  netEls = P.stickers.map((s, i) => {
    const c = s.net.reduce((a, [x, y]) => [a[0] + x / s.net.length, a[1] + y / s.net.length], [0, 0]);
    const pts = s.net.map(([x, y]) => [c[0] + (x - c[0]) * 0.9, c[1] + (y - c[1]) * 0.9]);
    pts.forEach(([x, y]) => { minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y); });
    const poly = document.createElementNS(SVGNS, 'polygon');
    poly.setAttribute('points', pts.map((p) => p.join(',')).join(' '));
    if (locked[i]) poly.classList.add('locked');
    else poly.addEventListener('click', () => paint(i));
    svg.appendChild(poly);
    return poly;
  });
  const pad = 0.15;
  svg.setAttribute('viewBox', `${minX - pad} ${minY - pad} ${maxX - minX + 2 * pad} ${maxY - minY + 2 * pad}`);
}

function paint(i) {
  if (locked[i] || animating) return;
  state[i] = selected;
  onEdit();
}

function renderEditor() {
  state.forEach((k, i) => {
    netEls[i].style.fill = colorOf(k);
    netEls[i].classList.toggle('empty', !k);
  });
  const counts = {};
  state.forEach((k) => k && (counts[k] = (counts[k] || 0) + 1));
  $('counts').innerHTML = P.faces.map((f) => {
    const n = counts[f.key] || 0, need = P.faceSize[f.key];
    return `<span class="${n > need ? 'bad' : ''}" style="border-bottom:3px solid ${f.color}">${n}/${need}</span>`;
  }).join('');
}

function setMsg(text, kind = '') { $('msg').textContent = text; $('msg').className = 'msg ' + kind; }

function onEdit() {
  renderEditor();
  setMsg('');
  clearSolution();
  view = state.slice();
  paint3D();
}

$('btn-reset').onclick = () => { state = P.solved.slice(); onEdit(); };
$('btn-clear').onclick = () => { state = state.map((k, i) => (locked[i] ? k : '')); onEdit(); };
$('btn-random').onclick = () => {
  if (puzzleId === 'cube3') state = Cube.random().asString().split('');
  else state = applyMoves(P, P.solved, randomMoves(P, Object.values(P.moves).map((m) => m.base), 40));
  onEdit();
};

/* ---------------- validation ---------------- */
function validateCounts() {
  if (state.some((k) => !k)) return 'يوجد قطع غير ملوّنة.';
  for (const f of P.faces) {
    const n = state.filter((k) => k === f.key).length;
    if (n !== P.faceSize[f.key]) return `أحد الألوان مستخدم ${n} مرات بدل ${P.faceSize[f.key]}.`;
  }
  return null;
}
function validate3x3(str) {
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

/* ---------------- solvers ---------------- */
let kociemba;
try { kociemba = new Worker('solver-worker.js'); kociemba.postMessage({ cmd: 'init' }); }
catch { kociemba = { postMessage() {}, onmessage: null, onerror: null, broken: true }; }
let kReady = false, kPending = null;
let generic = null;
try { generic = new Worker('puzzle-worker.js', { type: 'module' }); } catch { generic = null; }
let reqId = 0, reqPuzzle = null, reqState = null;

kociemba.onmessage = (e) => {
  const d = e.data;
  if (d.cmd === 'ready') { kReady = true; if (kPending) kociemba.postMessage(kPending); kPending = null; }
  else if (d.cmd === 'solved' && d.id === reqId) gotSolution(d.solution.trim() ? d.solution.trim().split(/\s+/) : []);
  else if (d.cmd === 'error' && d.id === reqId) { $('btn-solve').disabled = false; setMsg('تعذّر الحل: ' + d.message, 'err'); }
};
function onGeneric(d) {
  if (d.reqId !== reqId) return;
  if (d.error) { $('btn-solve').disabled = false; setMsg('خطأ: ' + d.error, 'err'); return; }
  if (!d.solution) { $('btn-solve').disabled = false; setMsg('هذه الحالة مستحيلة — تأكد من الألوان.', 'err'); return; }
  gotSolution(d.solution);
}
// Fallback: if workers are unavailable (some WebViews), solve on the main thread.
async function solveOnMainThread(msg) {
  const { solve } = await import('./solver-core.js');
  setTimeout(() => {
    try { onGeneric({ reqId: msg.reqId, solution: solve(msg.id, msg.state) }); }
    catch (err) { onGeneric({ reqId: msg.reqId, error: String(err) }); }
  }, 30);
}
if (generic) {
  generic.onmessage = (e) => onGeneric(e.data);
  generic.onerror = (e) => { e.preventDefault?.(); generic = null; if (lastGenericMsg) solveOnMainThread(lastGenericMsg); };
}
let lastGenericMsg = null;
let kFallback = false;
kociemba.onerror = async (e) => {
  e.preventDefault?.();
  if (kFallback) return;
  kFallback = true;
  await new Promise((res, rej) => { const s = document.createElement('script'); s.src = 'vendor/solve.js'; s.onload = res; s.onerror = rej; document.head.appendChild(s); });
  setTimeout(() => {
    Cube.initSolver(); kReady = true;
    if (kPending) runKociembaLocally(kPending);
  }, 30);
};
if (kociemba.broken) kociemba.onerror({});
function runKociembaLocally(msg) {
  setTimeout(() => {
    try { kociemba.onmessage({ data: { cmd: 'solved', id: msg.id, solution: Cube.fromString(msg.facelets).solve() } }); }
    catch (err) { kociemba.onmessage({ data: { cmd: 'error', id: msg.id, message: String(err) } }); }
  }, 30);
}

function gotSolution(moves) {
  $('btn-solve').disabled = false;
  if (reqPuzzle !== puzzleId) return;
  if (!moves.length) { setMsg('محلول بالفعل!', 'ok'); return; }
  setMsg(`تم! الحل في ${moves.length} حركة.`, 'ok');
  view = reqState.slice(); paint3D();
  solution = moves; step = 0; playing = false; renderMoves();
  document.body.classList.add('step-play');
  resizeRenderer();
}
$('btn-edit').onclick = () => { playing = false; document.body.classList.remove('step-play'); };

$('btn-solve').onclick = () => {
  const err = validateCounts() || (puzzleId === 'cube3' ? validate3x3(state.join('')) : null);
  if (err) { setMsg(err, 'err'); return; }
  $('btn-solve').disabled = true;
  reqId++; reqPuzzle = puzzleId; reqState = state.slice();
  if (puzzleId === 'cube3') {
    setMsg(kReady ? 'جاري الحساب…' : 'جاري تجهيز الخوارزمية (أول مرة فقط)…');
    const msg = { cmd: 'solve', facelets: state.join(''), id: reqId };
    if (kFallback && kReady) runKociembaLocally(msg);
    else if (kReady) kociemba.postMessage(msg);
    else kPending = msg;
  } else {
    setMsg('جاري الحساب…');
    lastGenericMsg = { id: puzzleId, state: state.slice(), reqId };
    if (generic) generic.postMessage(lastGenericMsg); else solveOnMainThread(lastGenericMsg);
  }
};

/* ======================================================================
   3D renderer (generic: one mesh per sticker, recoloured after each move)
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
let content = null, stickerGroups = [], stickerMeshes = [], view = [];

function resizeRenderer() {
  const w = stage.clientWidth, h = stage.clientHeight;
  if (!w || !h) return;
  renderer.setSize(w, h, false);
  camera.aspect = w / h; camera.updateProjectionMatrix();
}
new ResizeObserver(resizeRenderer).observe(stage);

function polyGeometry(pts) {
  const pos = [];
  for (let i = 1; i < pts.length - 1; i++) pos.push(...pts[0], ...pts[i], ...pts[i + 1]);
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
  g.computeVertexNormals();
  return g;
}
const backMat = new THREE.MeshStandardMaterial({ color: 0x0d0e12, roughness: 0.6, side: THREE.DoubleSide });
const emptyMat = new THREE.MeshStandardMaterial({ color: 0x3a3f52, roughness: 0.6, side: THREE.DoubleSide });
let faceMats = {};

function build3D() {
  if (content) root.remove(content);
  content = new THREE.Group();
  const s = 2.15 / P.radius;
  content.scale.set(s, s, s);
  root.add(content);
  faceMats = Object.fromEntries(P.faces.map((f) => [f.key, new THREE.MeshStandardMaterial({ color: f.color, roughness: 0.35, side: THREE.DoubleSide })]));
  const eps = 0.004 * P.radius;
  stickerGroups = []; stickerMeshes = [];
  P.stickers.forEach((st, i) => {
    const g = new THREE.Group();
    g.add(new THREE.Mesh(polyGeometry(st.poly), backMat));
    const inset = st.poly.map((v) => vec.add(vec.add(st.c, vec.mul(vec.sub(v, st.c), 0.86)), vec.mul(st.normal, eps)));
    const m = new THREE.Mesh(polyGeometry(inset), emptyMat);
    m.userData.index = i;
    g.add(m);
    content.add(g);
    stickerGroups.push(g); stickerMeshes.push(m);
  });
  // inner core so gaps look solid while a layer turns
  let core;
  if (P.core.type === 'box') core = new THREE.Mesh(new THREE.BoxGeometry(P.core.size * 0.985, P.core.size * 0.985, P.core.size * 0.985), backMat);
  else {
    const v = P.core.verts.map((x) => vec.mul(x, 0.985));
    const tris = [[0, 1, 2], [0, 2, 3], [0, 3, 1], [1, 3, 2]].flatMap((t) => t.map((k) => v[k]));
    const g = new THREE.BufferGeometry();
    g.setAttribute('position', new THREE.Float32BufferAttribute(tris.flat(), 3));
    core = new THREE.Mesh(g, backMat);
  }
  content.add(core);
  view = state.slice();
  paint3D();
}
function paint3D() { stickerMeshes.forEach((m, i) => (m.material = faceMats[view[i]] || emptyMat)); }

// move animation
let anim = null, animating = false;
const speed = () => parseFloat($('speed').value);
function animateMove(name, instant = false) {
  return new Promise((resolve) => {
    const mv = P.moves[name];
    const finish = () => { view = applyPerm(view, mv.perm); paint3D(); resolve(); };
    if (instant) { finish(); return; }
    const pivot = new THREE.Group();
    content.add(pivot);
    const members = P.stickers.map((s, i) => (mv.test(s.c) ? i : -1)).filter((i) => i >= 0);
    members.forEach((i) => pivot.add(stickerGroups[i]));
    const quarter = Math.abs(mv.angle) > Math.PI * 0.6 && P.kind === 'cube' ? 1.45 : 1;
    anim = {
      pivot, members, axis: new THREE.Vector3(...mv.axis), angle: mv.angle,
      start: performance.now(), dur: (340 * quarter) / speed(),
      done: () => { members.forEach((i) => content.add(stickerGroups[i])); content.remove(pivot); finish(); },
    };
  });
}
const ease = (t) => (t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2);
function loop(now) {
  if (anim) {
    const t = Math.min(1, (now - anim.start) / anim.dur);
    anim.pivot.quaternion.setFromAxisAngle(anim.axis, anim.angle * ease(t));
    if (t >= 1) { const a = anim; anim = null; a.done(); }
  }
  renderer.render(scene, camera);
  requestAnimationFrame(loop);
}
requestAnimationFrame(loop);

// drag to rotate, tap to paint
let drag = null;
const raycaster = new THREE.Raycaster();
stage.addEventListener('pointerdown', (e) => { drag = { x: e.clientX, y: e.clientY, x0: e.clientX, y0: e.clientY }; stage.setPointerCapture(e.pointerId); });
stage.addEventListener('pointermove', (e) => {
  if (!drag) return;
  root.rotation.y += (e.clientX - drag.x) * 0.01;
  root.rotation.x = Math.max(-1.5, Math.min(1.5, root.rotation.x + (e.clientY - drag.y) * 0.01));
  drag.x = e.clientX; drag.y = e.clientY;
});
stage.addEventListener('pointerup', (e) => {
  if (drag && Math.hypot(e.clientX - drag.x0, e.clientY - drag.y0) < 6 && !solution.length) {
    const r = stage.getBoundingClientRect();
    raycaster.setFromCamera(new THREE.Vector2(((e.clientX - r.left) / r.width) * 2 - 1, -((e.clientY - r.top) / r.height) * 2 + 1), camera);
    const hit = raycaster.intersectObjects(stickerMeshes)[0];
    if (hit) paint(hit.object.userData.index);
  }
  drag = null;
});

/* ======================================================================
   Solution player
   ====================================================================== */
let solution = [], step = 0, playing = false, busy = false;

function describe(m) {
  const names = FACE_AR[P.kind];
  const tip = P.kind === 'pyraminx' && m[0] === m[0].toLowerCase();
  const base = names[m[0].toUpperCase()];
  const what = P.kind === 'cube' ? `وجه ${base}` : tip ? `طرف ${base} فقط` : base;
  if (m[1] === '2') return `أدر ${what} نصف دورة (180°)`;
  if (m[1] === "'") return `أدر ${what} عكس عقارب الساعة`;
  return `أدر ${what} مع عقارب الساعة`;
}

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
  $('move-big').textContent = solution.length ? cur || '✓' : '—';
  $('move-desc').textContent = solution.length ? (cur ? `${step + 1}/${solution.length} — ${describe(cur)}` : 'تم الحل!') : '';
  $('moves').querySelector('.cur')?.scrollIntoView({ inline: 'center', block: 'nearest', behavior: 'smooth' });
  ['btn-first', 'btn-prev'].forEach((b) => ($(b).disabled = !solution.length || step === 0));
  ['btn-next', 'btn-last', 'btn-play'].forEach((b) => ($(b).disabled = !solution.length || step >= solution.length));
  $('btn-play').textContent = playing ? '⏸' : '▶';
}
function clearSolution() { solution = []; step = 0; playing = false; renderMoves(); }

async function next(instant = false) {
  if (busy || step >= solution.length) return;
  busy = animating = true; await animateMove(solution[step], instant); step++; busy = animating = false; renderMoves();
}
async function prev(instant = false) {
  if (busy || step <= 0) return;
  busy = animating = true; step--; await animateMove(inverseMove(P, solution[step]), instant); busy = animating = false; renderMoves();
}
async function goTo(i) {
  playing = false;
  while (busy) await new Promise((r) => setTimeout(r, 30));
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

/* ======================================================================
   Speedcubing timer
   ====================================================================== */
function genScramble() {
  if (puzzleId === 'cube3') return randomMoves(P, ['U', 'D', 'R', 'L', 'F', 'B'], 20).join(' ');
  if (puzzleId === 'pyraminx') {
    const main = randomMoves(P, ['U', 'L', 'R', 'B'], 11);
    const tips = ['u', 'l', 'r', 'b'].map((t) => [null, t, t + "'"][Math.floor(Math.random() * 3)]).filter(Boolean);
    return [...main, ...tips].join(' ');
  }
  return randomMoves(P, meta.solverGens, meta.scrambleLen).join(' ');
}

let times = JSON.parse(localStorage.getItem('cubelab-times') || '[]').map((t) => ({ puzzle: 'cube3', ...t }));
let tState = 'idle', tStart = 0, holdTimer = null, inspectStart = 0;
const clock = $('clock');
const fmt = (ms) => (ms == null ? '—' : (ms / 1000).toFixed(2));
const mine = () => times.filter((t) => t.puzzle === puzzleId);

function newScramble() { $('scramble').textContent = genScramble(); }
function avg(list, n) {
  if (list.length < n) return null;
  const mid = list.slice(-n).map((t) => t.ms).sort((a, b) => a - b).slice(1, -1);
  return mid.reduce((a, b) => a + b, 0) / mid.length;
}
function renderTimes() {
  localStorage.setItem('cubelab-times', JSON.stringify(times));
  const list = mine();
  const best = list.length ? Math.min(...list.map((t) => t.ms)) : null;
  $('stats').innerHTML = [['best', best], ['ao5', avg(list, 5)], ['ao12', avg(list, 12)], ['solves', list.length]]
    .map(([k, v]) => `<div><small>${k}</small><b>${k === 'solves' ? v : fmt(v)}</b></div>`).join('');
  $('history').innerHTML = '';
  list.slice().reverse().forEach((t) => {
    const li = document.createElement('li');
    li.innerHTML = `<span>${fmt(t.ms)}</span><span style="color:var(--muted);font-size:12px">${t.scramble.slice(0, 26)}…</span>`;
    const del = document.createElement('button'); del.textContent = '✕';
    del.onclick = () => { times.splice(times.indexOf(t), 1); renderTimes(); };
    li.appendChild(del);
    $('history').appendChild(li);
  });
}
function tick() {
  if (tState === 'running') clock.textContent = fmt(performance.now() - tStart);
  else if (inspectStart && tState !== 'idle') clock.textContent = Math.max(0, 15 - Math.floor((performance.now() - inspectStart) / 1000));
  requestAnimationFrame(tick);
}
function press() {
  if (tState === 'running') {
    const ms = performance.now() - tStart;
    tState = 'idle'; inspectStart = 0;
    document.body.classList.remove('timing');
    clock.className = 'clock'; clock.textContent = fmt(ms);
    times.push({ puzzle: puzzleId, ms, scramble: $('scramble').textContent, at: Date.now() });
    renderTimes(); newScramble();
    return 'consumed';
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
  else if (tState === 'running') down();
});
document.addEventListener('keyup', (e) => { if (timerActive() && e.code === 'Space') release(); });
const tp = document.querySelector('.timer-panel');
const isControl = (e) => e.target.closest('button,input,label,.history');
tp.addEventListener('pointerdown', (e) => { if (isControl(e)) return; e.preventDefault(); down(); });
tp.addEventListener('pointerup', (e) => { if (isControl(e)) return; release(); });
$('btn-new-scramble').onclick = newScramble;
$('btn-clear-times').onclick = () => { if (confirm('مسح كل أوقات هذا اللغز؟')) { times = times.filter((t) => t.puzzle !== puzzleId); renderTimes(); } };

selectPuzzle(puzzleId);
tick();

// test hook
window.__cubelab = { get P() { return P; }, get view() { return view; }, get solution() { return solution; }, goTo, selectPuzzle };
