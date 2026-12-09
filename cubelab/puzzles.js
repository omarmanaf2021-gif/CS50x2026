// Generic twisty-puzzle engine.
// A puzzle is described by its stickers (3D polygons) and its moves (an axis,
// an angle and a cut plane). Everything else -- sticker permutations, whole-
// puzzle rotations, 2D unfolded nets -- is derived from that geometry.

/* ---------------- small vector helpers ---------------- */
const add = (a, b) => [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const mul = (a, s) => [a[0] * s, a[1] * s, a[2] * s];
const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
const norm = (a) => mul(a, 1 / Math.hypot(...a));
const centroid = (pts) => mul(pts.reduce(add, [0, 0, 0]), 1 / pts.length);
export function rotate(v, axis, ang) { // Rodrigues
  const c = Math.cos(ang), s = Math.sin(ang);
  return add(add(mul(v, c), mul(cross(axis, v), s)), mul(axis, dot(axis, v) * (1 - c)));
}
export const vec = { add, sub, mul, dot, cross, norm, centroid };

/* ---------------- shared builder ---------------- */
function finalize(p) {
  p.stickers.forEach((s) => { s.c = centroid(s.poly); });
  const n = p.stickers.length;
  const find = (pt) => {
    let best = -1, bd = 1e9;
    for (let j = 0; j < n; j++) {
      const d = Math.hypot(...sub(p.stickers[j].c, pt));
      if (d < bd) { bd = d; best = j; }
    }
    if (bd > 1e-4) throw new Error('geometry mismatch in ' + p.id);
    return best;
  };
  const permFor = (axis, ang, test) => {
    const perm = new Array(n);
    for (let i = 0; i < n; i++) {
      const s = p.stickers[i];
      perm[i] = test(s.c) ? find(rotate(s.c, axis, ang)) : i;
    }
    return perm;
  };

  // moves: name -> { perm, axis, angle, test, base }
  p.moves = {};
  for (const m of p.moveDefs) {
    const step = m.angle;
    for (let k = 1; k < m.order; k++) {
      const suffix = m.order === 4 ? ['', '', '2', "'"][k] : ['', '', "'"][k];
      const ang = k === m.order - 1 ? -step : step * k; // shortest animation
      p.moves[m.name + suffix] = {
        name: m.name + suffix, base: m.name, axisId: m.axisId ?? m.name,
        axis: m.axis, angle: ang, test: m.test,
        perm: permFor(m.axis, step * k, m.test),
      };
    }
  }

  // whole-puzzle rotations: closure of the generating rotations
  const gens = p.rotationGens.map((r) => permFor(r.axis, r.angle, () => true));
  const id = [...Array(n).keys()];
  const seen = new Map([[id.join(','), id]]);
  const queue = [id];
  while (queue.length) {
    const q = queue.shift();
    for (const g of gens) {
      const r = q.map((x) => g[x]);
      const k = r.join(',');
      if (!seen.has(k)) { seen.set(k, r); queue.push(r); }
    }
  }
  p.rotations = [...seen.values()];

  p.solved = p.stickers.map((s) => s.face);
  p.faceSize = {};
  p.solved.forEach((f) => (p.faceSize[f] = (p.faceSize[f] || 0) + 1));
  p.radius = Math.max(...p.stickers.flatMap((s) => s.poly.map((v) => Math.hypot(...v))));
  buildNet(p);
  return p;
}

// state'[perm[i]] = state[i]
export function applyPerm(state, perm) {
  const out = new Array(state.length);
  for (let i = 0; i < state.length; i++) out[perm[i]] = state[i];
  return out;
}
export function applyMoves(p, state, moves) {
  for (const m of moves) state = applyPerm(state, p.moves[m].perm);
  return state;
}
export function inverseMove(p, name) {
  const m = p.moves[name];
  const base = m.base;
  const cands = Object.values(p.moves).filter((x) => x.base === base);
  return cands.find((x) => x.perm.every((v, i) => m.perm[v] === i)).name;
}

/* ---------------- 2D net by unfolding faces ---------------- */
function buildNet(p) {
  const faceInfo = {};
  for (const f of p.faces) {
    const st = p.stickers.filter((s) => s.face === f.key);
    faceInfo[f.key] = { c: centroid(st.map((s) => s.c)), n: f.normal, verts: f.verts };
  }
  const maps = {};
  const root = p.net.root;
  const rf = faceInfo[root.face];
  maps[root.face] = (pt) => { const d = sub(pt, rf.c); return [dot(d, root.u), dot(d, root.v)]; };
  for (const [child, parent] of p.net.tree) {
    const pf = faceInfo[parent], cf = faceInfo[child];
    // shared edge: two face vertices in common
    const shared = cf.verts.filter((a) => pf.verts.some((b) => Math.hypot(...sub(a, b)) < 1e-6));
    const [P, Q] = shared;
    const pm = maps[parent];
    const P2 = pm(P), Q2 = pm(Q);
    const e3 = sub(Q, P), L2 = dot(e3, e3);
    const foot = add(P, mul(e3, dot(sub(cf.c, P), e3) / L2));
    const w = norm(sub(cf.c, foot));
    const e2 = [Q2[0] - P2[0], Q2[1] - P2[1]];
    const len2 = Math.hypot(...e2);
    let out = [-e2[1] / len2, e2[0] / len2];
    const pc = pm(pf.c), mid = [(P2[0] + Q2[0]) / 2, (P2[1] + Q2[1]) / 2];
    if ((mid[0] - pc[0]) * out[0] + (mid[1] - pc[1]) * out[1] < 0) out = [-out[0], -out[1]];
    maps[child] = (pt) => {
      const t = dot(sub(pt, P), e3) / L2, d = dot(sub(pt, P), w);
      return [P2[0] + e2[0] * t + out[0] * d, P2[1] + e2[1] * t + out[1] * d];
    };
  }
  const gap = p.net.gap ?? 0;
  p.stickers.forEach((s) => {
    const m = maps[s.face];
    let pts = s.poly.map(m);
    // push whole faces apart slightly so they read as separate faces
    const fc = m(faceInfo[s.face].c), rc = maps[root.face](rf.c);
    const dx = fc[0] - rc[0], dy = fc[1] - rc[1], dl = Math.hypot(dx, dy) || 1;
    pts = pts.map(([x, y]) => [x + (dx / dl) * gap * (dl > 1e-6 ? 1 : 0), y + (dy / dl) * gap * (dl > 1e-6 ? 1 : 0)]);
    s.net = pts;
  });
}

/* ---------------- NxN cube ---------------- */
const CUBE_FACES = {
  U: { n: [0, 1, 0], rt: [1, 0, 0], dn: [0, 0, 1] },
  R: { n: [1, 0, 0], rt: [0, 0, -1], dn: [0, -1, 0] },
  F: { n: [0, 0, 1], rt: [1, 0, 0], dn: [0, -1, 0] },
  D: { n: [0, -1, 0], rt: [1, 0, 0], dn: [0, 0, -1] },
  L: { n: [-1, 0, 0], rt: [0, 0, 1], dn: [0, -1, 0] },
  B: { n: [0, 0, -1], rt: [-1, 0, 0], dn: [0, -1, 0] },
};
export const CUBE_COLORS = { U: '#ffffff', R: '#e5332a', F: '#1fae52', D: '#ffd500', L: '#ff8a00', B: '#1f5fe0' };
const cubeFaceVerts = (n, rt, dn, h) =>
  [[-1, -1], [1, -1], [1, 1], [-1, 1]].map(([a, b]) => add(add(mul(n, h), mul(rt, a * h)), mul(dn, b * h)));
const cubeRotationGens = [
  { axis: [1, 0, 0], angle: -Math.PI / 2 }, { axis: [0, 1, 0], angle: -Math.PI / 2 },
];
const cubeNet = (gap) => ({
  root: { face: 'F', u: [1, 0, 0], v: [0, -1, 0] },
  tree: [['U', 'F'], ['D', 'F'], ['L', 'F'], ['R', 'F'], ['B', 'R']], gap,
});

function makeCube(N) {
  const h = N / 2, stickers = [];
  for (const [f, { n, rt, dn }] of Object.entries(CUBE_FACES)) {
    for (let r = 0; r < N; r++) for (let c = 0; c < N; c++) {
      const ctr = add(add(mul(n, h), mul(rt, c - (N - 1) / 2)), mul(dn, r - (N - 1) / 2));
      const poly = [[-.5, -.5], [.5, -.5], [.5, .5], [-.5, .5]].map(([a, b]) => add(add(ctr, mul(rt, a)), mul(dn, b)));
      stickers.push({ face: f, poly, normal: n });
    }
  }
  const moveDefs = Object.entries(CUBE_FACES).map(([f, { n }]) => ({
    name: f, axis: n, angle: -Math.PI / 2, order: 4, axisId: 'xyz'[n.findIndex((x) => x)],
    test: (c) => dot(c, n) > h - 1 + 1e-6,
  }));
  return finalize({
    id: 'cube' + N, kind: 'cube', N, stickers, moveDefs,
    faces: Object.entries(CUBE_FACES).map(([k, { n, rt, dn }]) => ({ key: k, color: CUBE_COLORS[k], normal: n, verts: cubeFaceVerts(n, rt, dn, h) })),
    rotationGens: cubeRotationGens, net: cubeNet(0.18),
    core: { type: 'box', size: 2 * h },
  });
}

/* ---------------- Skewb ---------------- */
function makeSkewb() {
  const stickers = [];
  for (const [f, { n, rt, dn }] of Object.entries(CUBE_FACES)) {
    const e = [add(n, rt), add(n, dn), sub(n, rt), sub(n, dn)]; // edge midpoints
    stickers.push({ face: f, poly: [e[3], e[0], e[1], e[2]], normal: n });     // center diamond
    const corners = [add(add(n, rt), mul(dn, -1)), add(add(n, rt), dn), add(sub(n, rt), dn), sub(sub(n, rt), dn)];
    // corners in reading order: top-left, top-right, bottom-right, bottom-left
    const tl = corners[3], tr = corners[0], br = corners[1], bl = corners[2];
    stickers.push({ face: f, poly: [tl, e[3], e[2]], normal: n });
    stickers.push({ face: f, poly: [tr, e[0], e[3]], normal: n });
    stickers.push({ face: f, poly: [br, e[1], e[0]], normal: n });
    stickers.push({ face: f, poly: [bl, e[2], e[1]], normal: n });
  }
  // WCA notation: R=DRB, U=ULB, L=DLF, B=DLB; corner UFR never moves.
  const corners = { R: [1, -1, -1], U: [-1, 1, -1], L: [-1, -1, 1], B: [-1, -1, -1] };
  const moveDefs = Object.entries(corners).map(([k, v]) => {
    const ax = norm(v);
    return { name: k, axis: ax, angle: (-2 * Math.PI) / 3, order: 3, test: (c) => dot(c, ax) > 1e-6 };
  });
  return finalize({
    id: 'skewb', kind: 'skewb', stickers, moveDefs,
    faces: Object.entries(CUBE_FACES).map(([k, { n, rt, dn }]) => ({ key: k, color: CUBE_COLORS[k], normal: n, verts: cubeFaceVerts(n, rt, dn, 1) })),
    rotationGens: cubeRotationGens, net: cubeNet(0.12),
    core: { type: 'box', size: 2 },
  });
}

/* ---------------- Pyraminx ---------------- */
export const PYRA_COLORS = { F: '#1fae52', L: '#e5332a', R: '#1f5fe0', D: '#ffd500' };
function makePyraminx() {
  const s2 = Math.SQRT2, s6 = Math.sqrt(6);
  const V = {
    U: [0, 1, 0], L: [-s6 / 3, -1 / 3, s2 / 3], R: [s6 / 3, -1 / 3, s2 / 3], B: [0, -1 / 3, (-2 * s2) / 3],
  };
  const faceVerts = { F: [V.U, V.L, V.R], L: [V.U, V.B, V.L], R: [V.U, V.R, V.B], D: [V.L, V.B, V.R] };
  const stickers = [];
  for (const [f, [A, B, C]] of Object.entries(faceVerts)) {
    const P = (i, j) => add(A, add(mul(sub(B, A), i / 3), mul(sub(C, A), j / 3)));
    const normal = norm(centroid([A, B, C]));
    for (let i = 0; i < 3; i++) for (let j = 0; i + j < 3; j++) {
      stickers.push({ face: f, poly: [P(i, j), P(i + 1, j), P(i, j + 1)], normal });
      if (i + j < 2) stickers.push({ face: f, poly: [P(i + 1, j), P(i + 1, j + 1), P(i, j + 1)], normal });
    }
  }
  const moveDefs = [];
  for (const [k, v] of Object.entries(V)) {
    moveDefs.push({ name: k, axis: v, angle: (-2 * Math.PI) / 3, order: 3, test: (c) => dot(c, v) > 1 / 9 + 1e-6 });
    moveDefs.push({ name: k.toLowerCase(), axis: v, angle: (-2 * Math.PI) / 3, order: 3, axisId: k + 't', test: (c) => dot(c, v) > 5 / 9 + 1e-6, tip: true });
  }
  const p = finalize({
    id: 'pyraminx', kind: 'pyraminx', stickers, moveDefs,
    faces: Object.entries(faceVerts).map(([k, vs]) => ({ key: k, color: PYRA_COLORS[k], normal: norm(centroid(vs)), verts: vs })),
    rotationGens: [{ axis: V.U, angle: (2 * Math.PI) / 3 }, { axis: V.L, angle: (2 * Math.PI) / 3 }],
    net: {
      root: { face: 'F', u: norm(sub(V.R, V.L)), v: norm(cross(norm(sub(V.R, V.L)), norm(centroid([V.U, V.L, V.R])))) },
      tree: [['L', 'F'], ['R', 'F'], ['D', 'F']], gap: 0.1,
    },
    core: { type: 'tetra', verts: [V.U, V.L, V.R, V.B] },
  });
  p.tipStickers = p.stickers.map((s, i) => Object.values(V).some((v) => dot(s.c, v) > 5 / 9) ? i : -1).filter((i) => i >= 0);
  return p;
}

/* ---------------- registry ---------------- */
const builders = {
  cube3: () => makeCube(3),
  cube2: () => makeCube(2),
  pyraminx: makePyraminx,
  skewb: makeSkewb,
};
const cache = {};
export function getPuzzle(id) { return cache[id] || (cache[id] = builders[id]()); }

export const PUZZLE_LIST = [
  { id: 'cube3', name: '3×3', solverGens: null, scrambleLen: 20 },
  { id: 'cube2', name: '2×2', solverGens: ['U', 'R', 'F'], scrambleLen: 11 },
  { id: 'pyraminx', name: 'Pyraminx', solverGens: ['U', 'L', 'R', 'B'], scrambleLen: 11 },
  { id: 'skewb', name: 'Skewb', solverGens: ['R', 'U', 'L', 'B'], scrambleLen: 11 },
];

/* ---------------- random scrambles (move sequences) ---------------- */
export function randomMoves(p, gens, len) {
  const names = Object.values(p.moves).filter((m) => gens.includes(m.base));
  const out = [];
  let lastAxis = null, prevAxis = null;
  while (out.length < len) {
    const m = names[Math.floor(Math.random() * names.length)];
    if (m.axisId === lastAxis) continue;
    // avoid A B A when A and B commute (opposite cube faces)
    if (p.kind === 'cube' && prevAxis === m.axisId && out.length && p.moves[out[out.length - 1]].axisId === m.axisId) continue;
    out.push(m.name);
    prevAxis = lastAxis; lastAxis = m.axisId;
  }
  return out;
}
