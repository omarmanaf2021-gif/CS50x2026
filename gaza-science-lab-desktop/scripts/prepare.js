const fs = require('fs'), path = require('path'), crypto = require('crypto');
const ROOT = path.join(__dirname, '..');
const SRC = path.join(ROOT, '..', 'gaza-science-lab-android', 'app', 'websrc');
const OUT = path.join(ROOT, 'secure');
const key = crypto.randomBytes(32), mask = crypto.randomBytes(16);
const obf = Buffer.from(key.map((b, i) => b ^ mask[i % 16]));
fs.rmSync(OUT, { recursive: true, force: true });
let n = 0;
(function walk(d) {
  for (const f of fs.readdirSync(d, { withFileTypes: true })) {
    const p = path.join(d, f.name);
    if (f.isDirectory()) { walk(p); continue; }
    if (f.name.endsWith('.md')) continue;
    const rel = path.relative(SRC, p), o = path.join(OUT, rel);
    fs.mkdirSync(path.dirname(o), { recursive: true });
    const iv = crypto.randomBytes(16), c = crypto.createCipheriv('aes-256-cbc', key, iv);
    fs.writeFileSync(o, Buffer.concat([iv, c.update(require('zlib').gzipSync(fs.readFileSync(p), { level: 9 })), c.final()]));
    n++;
  }
})(SRC);
let js = fs.readFileSync(path.join(ROOT, 'src', 'main.js'), 'utf8')
  .replace('__OBF__', obf.toString('hex')).replace('__MASK__', mask.toString('hex'));
const Obf = require('javascript-obfuscator');
js = Obf.obfuscate(js, {
  target: 'node', compact: true, controlFlowFlattening: true, controlFlowFlatteningThreshold: 0.5,
  stringArray: true, stringArrayEncoding: ['base64'], stringArrayThreshold: 1, splitStrings: true,
  splitStringsChunkLength: 6, identifierNamesGenerator: 'hexadecimal', renameGlobals: false, selfDefending: false
}).getObfuscatedCode();
fs.mkdirSync(path.join(ROOT, 'dist'), { recursive: true });
fs.writeFileSync(path.join(ROOT, 'dist', 'main.js'), js);
console.log('encrypted', n, 'files; main obfuscated');
