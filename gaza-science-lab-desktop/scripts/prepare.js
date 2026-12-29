const fs = require('fs'), path = require('path'), crypto = require('crypto');
const ROOT = path.join(__dirname, '..');
const SRC = path.join(ROOT, '..', 'gaza-science-lab-android', 'app', 'websrc');
const OUT = path.join(ROOT, 'secure');
const ED = process.argv[2] || 'upper';
if (!['upper', 'lower', 'secondary'].includes(ED)) throw new Error('edition must be upper|lower|secondary');
const WITH_LABS = ED === 'upper';
const key = crypto.randomBytes(32), mask = crypto.randomBytes(16);
const obf = Buffer.from(key.map((b, i) => b ^ mask[i % 16]));
fs.rmSync(OUT, { recursive: true, force: true });
let n = 0;
(function walk(d) {
  for (const f of fs.readdirSync(d, { withFileTypes: true })) {
    const p = path.join(d, f.name);
    if (f.isDirectory()) { walk(p); continue; }
    if (f.name.endsWith('.md')) continue;
    const rel = path.relative(SRC, p).split(path.sep).join('/'), o = path.join(OUT, rel);
    if (!WITH_LABS && (rel.startsWith('labs/') || /^grade-.*\.html$/.test(rel))) continue;
    const data = rel === 'assets/edition.js' ? Buffer.from("window.GSL_ED = '" + ED + "';\n") : fs.readFileSync(p);
    fs.mkdirSync(path.dirname(o), { recursive: true });
    const iv = crypto.randomBytes(16), c = crypto.createCipheriv('aes-256-cbc', key, iv);
    fs.writeFileSync(o, Buffer.concat([iv, c.update(require('zlib').gzipSync(data, { level: 9 })), c.final()]));
    n++;
  }
})(SRC);
let js = fs.readFileSync(path.join(ROOT, 'src', 'main.js'), 'utf8')
  .replace('__OBF__', obf.toString('hex')).replace('__MASK__', mask.toString('hex')).replace('__ED__', ED);
const Obf = require('javascript-obfuscator');
js = Obf.obfuscate(js, {
  target: 'node', compact: true, controlFlowFlattening: true, controlFlowFlatteningThreshold: 0.5,
  stringArray: true, stringArrayEncoding: ['base64'], stringArrayThreshold: 1, splitStrings: true,
  splitStringsChunkLength: 6, identifierNamesGenerator: 'hexadecimal', renameGlobals: false, selfDefending: false
}).getObfuscatedCode();
fs.mkdirSync(path.join(ROOT, 'dist'), { recursive: true });
fs.writeFileSync(path.join(ROOT, 'dist', 'main.js'), js);
console.log('[' + ED + '] encrypted', n, 'files; main obfuscated');
