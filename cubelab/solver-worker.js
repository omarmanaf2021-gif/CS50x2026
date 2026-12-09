// Runs the Kociemba two-phase solver off the main thread.
importScripts('vendor/cube.js', 'vendor/solve.js');

let ready = false;

self.onmessage = (e) => {
  const { cmd, facelets, id } = e.data;
  if (cmd === 'init') {
    if (!ready) { Cube.initSolver(); ready = true; }
    self.postMessage({ cmd: 'ready' });
  } else if (cmd === 'solve') {
    if (!ready) { Cube.initSolver(); ready = true; }
    try {
      const cube = Cube.fromString(facelets);
      const solution = cube.solve();
      self.postMessage({ cmd: 'solved', id, solution });
    } catch (err) {
      self.postMessage({ cmd: 'error', id, message: String(err) });
    }
  }
};
