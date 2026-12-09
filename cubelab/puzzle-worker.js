// Runs the small-puzzle solver off the main thread.
import { solve } from './solver-core.js';

self.onmessage = (e) => {
  const { id, state, reqId } = e.data;
  try {
    const t = performance.now();
    const solution = solve(id, state);
    self.postMessage({ reqId, solution, ms: performance.now() - t });
  } catch (err) {
    self.postMessage({ reqId, error: String((err && err.stack) || err) });
  }
};
