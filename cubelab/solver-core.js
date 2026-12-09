// Optimal solver for small puzzles (2x2, Pyraminx, Skewb) using
// bidirectional breadth-first search on sticker states.
import { getPuzzle, PUZZLE_LIST, applyPerm, applyMoves, inverseMove } from './puzzles.js';

export function solve(id, state) {
  const p = getPuzzle(id);
  const gens = PUZZLE_LIST.find((x) => x.id === id).solverGens;
  const moves = Object.values(p.moves).filter((m) => gens.includes(m.base));
  const ignore = new Set(p.tipStickers || []);
  const keyIdx = state.map((_, i) => i).filter((i) => !ignore.has(i));
  const key = (s) => keyIdx.map((i) => s[i]).join('');

  // Goal states: every whole-puzzle rotation of "solved", filtered to those
  // that agree with stickers no generator can ever move.
  const fixed = keyIdx.filter((i) => moves.every((m) => m.perm[i] === i));
  const goals = p.rotations
    .map((r) => applyPerm(p.solved, r))
    .filter((g) => fixed.every((i) => g[i] === state[i]));

  // fwd: key -> {state, path}; bwd: key -> {state, path} (path from goal)
  if (!goals.length) return null;
  let fwd = new Map([[key(state), { s: state, path: [] }]]);
  let bwd = new Map(goals.map((g) => [key(g), { s: g, path: [] }]));
  let fFront = [...fwd.values()], bFront = [...bwd.values()];

  const meet = (k) => {
    const a = fwd.get(k), b = bwd.get(k);
    if (a && b) return [...a.path, ...b.path.slice().reverse().map((m) => inverseMove(p, m))];
    return null;
  };
  for (const k of fwd.keys()) { const r = meet(k); if (r) return finishTips(p, state, r); }

  const expand = (front, mine, other, isFwd) => {
    const next = [];
    for (const node of front) {
      const last = node.path.length ? p.moves[node.path[node.path.length - 1]].axisId : null;
      for (const m of moves) {
        if (m.axisId === last) continue;
        const s = applyPerm(node.s, m.perm);
        const k = key(s);
        if (mine.has(k)) continue;
        const entry = { s, path: [...node.path, m.name] };
        mine.set(k, entry);
        next.push(entry);
        if (other.has(k)) return { found: k };
      }
    }
    return { next };
  };

  // God's number is 11 for all three puzzles (tips excluded); stop past it
  // so impossible inputs fail quickly instead of exploring the whole space.
  for (let depth = 0; depth < 12; depth++) {
    if (!fFront.length && !bFront.length) break;
    const doFwd = bFront.length === 0 || (fFront.length && fFront.length <= bFront.length);
    const r = doFwd ? expand(fFront, fwd, bwd, true) : expand(bFront, bwd, fwd, false);
    if (r.found) return finishTips(p, state, meet(r.found));
    if (doFwd) fFront = r.next; else bFront = r.next;
  }
  return null;
}

// Pyraminx tips are trivial: after solving the core, try every tip setting.
function finishTips(p, start, sol) {
  if (!p.tipStickers) return sol;
  const after = applyMoves(p, start, sol);
  const tips = ['u', 'l', 'r', 'b'];
  for (let c = 0; c < 81; c++) {
    const extra = [];
    let x = c;
    for (const t of tips) { const k = x % 3; x = Math.floor(x / 3); if (k) extra.push(t + (k === 1 ? '' : "'")); }
    const s = applyMoves(p, after, extra);
    if (isSolved(p, s)) return [...sol, ...extra];
  }
  return sol;
}
export function isSolved(p, s) {
  const byFace = {};
  return p.stickers.every((st, i) => (byFace[st.face] ??= s[i]) === s[i]);
}

