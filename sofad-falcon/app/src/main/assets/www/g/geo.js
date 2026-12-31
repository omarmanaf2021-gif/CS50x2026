// أدوات بناء المجسمات والخامات بالكود
import * as T from '../lib/three.module.min.js';
export { T };
export const TAU = Math.PI * 2, clamp = (v, a, b) => v < a ? a : v > b ? b : v, lerp = (a, b, t) => a + (b - a) * t, rnd = (a, b) => a + Math.random() * (b - a);
export const smooth = (a, b, x) => { const t = clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); };
export const damp = (a, b, k, dt) => lerp(a, b, 1 - Math.exp(-k * dt));
export const angDiff = (a, b) => { let d = (b - a) % TAU; if (d > Math.PI) d -= TAU; if (d < -Math.PI) d += TAU; return d; };
export function RNG(seed) { // mulberry32 بأعداد 32-بت فقط
  const add = (a, b) => { const lo = (a & 65535) + (b & 65535); return ((a >>> 16) + (b >>> 16) + (lo >>> 16)) << 16 | lo & 65535; };
  let s = Math.imul(seed + 1, -1640531535);
  const f = () => { s = add(s, 0x6D2B79F5); let t = Math.imul(s ^ s >>> 15, 1 | s); t = add(t, Math.imul(t ^ t >>> 7, 61 | t)) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
  f.range = (a, b) => a + f() * (b - a); f.int = (a, b) => Math.floor(a + f() * (b - a + 1)); f.pick = a => a[Math.floor(f() * a.length)]; return f;
}
// ---------- ضجيج ----------
const H = new Uint8Array(512); { const r = RNG(99); const p = [...Array(256).keys()]; for (let i = 255; i > 0; i--) { const j = Math.floor(r() * (i + 1)); [p[i], p[j]] = [p[j], p[i]]; } for (let i = 0; i < 512; i++) H[i] = p[i & 255]; }
export function noise(x, y) { const xi = Math.floor(x), yi = Math.floor(y); let u = x - xi, v = y - yi; u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v); const a = H[(xi & 255) + H[yi & 255]], b = H[(xi + 1 & 255) + H[yi & 255]], c = H[(xi & 255) + H[yi + 1 & 255]], d = H[(xi + 1 & 255) + H[yi + 1 & 255]]; return lerp(lerp(a, b, u), lerp(c, d, u), v) / 255; }
export function fbm(x, y, o = 5) { let s = 0, a = .5, n = 0; for (let i = 0; i < o; i++) { s += noise(x, y) * a; n += a; a *= .5; x = x * 2.03 + 17.1; y = y * 2.03 + 5.7; } return s / n; }

// ---------- هندسة ----------
function build(pos, uv, idx, skin) { const g = new T.BufferGeometry(); g.setAttribute('position', new T.Float32BufferAttribute(pos, 3)); g.setAttribute('uv', new T.Float32BufferAttribute(uv, 2)); if (skin) { g.setAttribute('skinIndex', new T.Uint16BufferAttribute(skin.i, 4)); g.setAttribute('skinWeight', new T.Float32BufferAttribute(skin.w, 4)); } g.setIndex(idx); return g; }
// مقاطع متتالية على محور z. كل مقطع: {z, w, h, x, y, n: استدارة (2 دائرة، 4+ مربع), b: تسطيح السفلي}
export function loft(sec, seg = 16, crease = .6) {
  const pos = [], uv = [], idx = [], R = seg + 1;
  for (const s of sec) for (let j = 0; j <= seg; j++) { const a = j / seg * TAU, c = Math.cos(a), q = Math.sin(a), e = 2 / (s.n || 2), px = Math.sign(c) * Math.abs(c) ** e * s.w / 2, py = Math.sign(q) * Math.abs(q) ** e * s.h / 2; pos.push((s.x || 0) + px, (s.y || 0) + (py < 0 && s.b ? py * s.b : py), s.z); uv.push(j / seg, s.z); }
  const up = sec[sec.length - 1].z > sec[0].z;
  for (let i = 0; i < sec.length - 1; i++) for (let j = 0; j < seg; j++) { const a = i * R + j, b = a + 1, c = a + R, d = c + 1; up ? idx.push(a, b, d, a, d, c) : idx.push(a, d, b, a, c, d); }
  for (const [k, f] of [[0, up], [sec.length - 1, !up]]) { const s = sec[k], c = pos.length / 3; if (s.w < .02 && s.h < .02) continue; pos.push(s.x || 0, s.y || 0, s.z); uv.push(.5, s.z); for (let j = 0; j < seg; j++) f ? idx.push(c, k * R + j + 1, k * R + j) : idx.push(c, k * R + j, k * R + j + 1); }
  return crisp(build(pos, uv, idx), crease);
}
// تقسية الحواف الحادة
export function crisp(g, ang = .6) {
  const n = g.index ? g.toNonIndexed() : g, p = n.attributes.position, N = new Float32Array(p.count * 3), map = new Map(), fn = [], a = new T.Vector3, b = new T.Vector3, c = new T.Vector3, co = Math.cos(ang);
  for (let i = 0; i < p.count; i += 3) { a.fromBufferAttribute(p, i); b.fromBufferAttribute(p, i + 1).sub(a); c.fromBufferAttribute(p, i + 2).sub(a); const f = b.clone().cross(c), L = f.length(); f.multiplyScalar(L ? 1 / L : 0); f.A = L; fn.push(f); for (let k = 0; k < 3; k++) { const h = Math.round(p.getX(i + k) * 2e3) + ',' + Math.round(p.getY(i + k) * 2e3) + ',' + Math.round(p.getZ(i + k) * 2e3); (map.get(h) || map.set(h, []).get(h)).push(i / 3); } }
  for (let i = 0; i < p.count; i++) { const f = fn[i / 3 | 0], h = Math.round(p.getX(i) * 2e3) + ',' + Math.round(p.getY(i) * 2e3) + ',' + Math.round(p.getZ(i) * 2e3); a.set(0, 0, 0); for (const j of map.get(h)) if (fn[j].dot(f) > co) a.addScaledVector(fn[j], fn[j].A); a.normalize(); N[i * 3] = a.x; N[i * 3 + 1] = a.y; N[i * 3 + 2] = a.z; }
  n.setAttribute('normal', new T.BufferAttribute(N, 3)); return n;
}
// أنبوب عضوي على مسار نقاط مع عظام: pts [{p:[x,y,z], r, r2(عمق), b: عظمة}]
export function tube(pts, seg = 12, sub = 3, bend = .5) {
  const P = pts.map(q => new T.Vector3(...q.p)), cv = new T.CatmullRomCurve3(P, false, 'centripetal'), n = (pts.length - 1) * sub, pos = [], uv = [], idx = [], si = [], sw = [], ref = new T.Vector3, X = new T.Vector3, Y = new T.Vector3; let len = 0, prev;
  for (let i = 0; i <= n; i++) {
    const f = i / sub, k = Math.min(pts.length - 2, Math.floor(f)), t = f - k, c = cv.getPoint((k + t) / (pts.length - 1)), d = cv.getTangent(clamp((k + t) / (pts.length - 1), .001, .999)), s = t * t * (3 - 2 * t), r = lerp(pts[k].r, pts[k + 1].r, s), r2 = lerp(pts[k].r2 || pts[k].r, pts[k + 1].r2 || pts[k + 1].r, s);
    if (i === 0) ref.set(1, 0, 0); X.copy(ref).addScaledVector(d, -ref.dot(d)).normalize(); Y.crossVectors(d, X).normalize(); if (prev) len += prev.distanceTo(c); prev = c;
    const b0 = pts[k].b, b1 = pts[k + 1].b, w = b0 === b1 ? 1 : 1 - smooth(1 - bend * 1.6, 1, t) ;
    for (let j = 0; j <= seg; j++) { const a = j / seg * TAU, cs = Math.cos(a) * r, sn = Math.sin(a) * r2; pos.push(c.x + X.x * cs + Y.x * sn, c.y + X.y * cs + Y.y * sn, c.z + X.z * cs + Y.z * sn); uv.push(j / seg * Math.max(1, Math.round(r * 6)), len); si.push(b0, b1, 0, 0); sw.push(w, 1 - w, 0, 0); }
  }
  const R = seg + 1; for (let i = 0; i < n; i++) for (let j = 0; j < seg; j++) { const a = i * R + j, b = a + 1, c = a + R, d = c + 1; idx.push(a, b, d, a, d, c); }
  for (const [k, f] of [[0, 1], [n, 0]]) { const c = pos.length / 3, q = pts[k ? pts.length - 1 : 0]; pos.push(...q.p); uv.push(.5, 0); si.push(q.b, 0, 0, 0); sw.push(1, 0, 0, 0); for (let j = 0; j < seg; j++) f ? idx.push(c, k * R + j + 1, k * R + j) : idx.push(c, k * R + j, k * R + j + 1); }
  const g = build(pos, uv, idx, { i: si, w: sw }); g.computeVertexNormals(); const N = g.attributes.normal; // درز
  for (let i = 0; i <= n; i++) { const a = i * R, b = a + seg, x = N.getX(a) + N.getX(b), y = N.getY(a) + N.getY(b), z = N.getZ(a) + N.getZ(b), l = Math.hypot(x, y, z) || 1; N.setXYZ(a, x / l, y / l, z / l); N.setXYZ(b, x / l, y / l, z / l); }
  // اتجاه الوجوه للخارج
  const m = Math.floor(n / 2) * R, v = new T.Vector3().fromBufferAttribute(g.attributes.position, m), cc = cv.getPoint(Math.floor(n / 2) / n), nn = new T.Vector3().fromBufferAttribute(N, m); if (nn.dot(v.sub(cc)) < 0) { const I = g.index.array; for (let i = 0; i < I.length; i += 3) [I[i], I[i + 1]] = [I[i + 1], I[i]]; for (let i = 0; i < N.array.length; i++) N.array[i] *= -1; }
  return g.toNonIndexed();
}
export const at = (g, x = 0, y = 0, z = 0, rx = 0, ry = 0, rz = 0, s = 1) => g.applyMatrix4(new T.Matrix4().compose(new T.Vector3(x, y, z), new T.Quaternion().setFromEuler(new T.Euler(rx, ry, rz)), typeof s === 'number' ? new T.Vector3(s, s, s) : new T.Vector3(...s)));
export function cbox(w, h, d, c = .04) { c = Math.min(c, w * .3, h * .3, d * .3); const ring = (W, HH, z) => { const x = W / 2, y = HH / 2; return [[x, y - c], [x - c, y], [c - x, y], [-x, y - c], [-x, c - y], [c - x, -y], [x - c, -y], [x, c - y]].map(q => [...q, z]); }; const S = [ring(w - 2 * c, h - 2 * c, -d / 2), ring(w, h, c - d / 2), ring(w, h, d / 2 - c), ring(w - 2 * c, h - 2 * c, d / 2)], pos = S.flat(2), idx = []; for (let i = 0; i < 3; i++) for (let j = 0; j < 8; j++) { const a = i * 8 + j, b = i * 8 + (j + 1) % 8; idx.push(a, b, b + 8, a, b + 8, a + 8); } for (let j = 1; j < 7; j++) { idx.push(0, j + 1, j); idx.push(24, 24 + j, 25 + j); } return crisp(build(pos, Array(64).fill(0), idx), .3); }
export const cyl = (r1, r2, h, seg = 14, axis = 'y') => { const g = crisp(new T.CylinderGeometry(r1, r2, h, seg), .7); if (axis === 'z') g.rotateX(Math.PI / 2); if (axis === 'x') g.rotateZ(Math.PI / 2); return g; };
export const ball = (r, a = 14, b = 10) => new T.SphereGeometry(r, a, b).toNonIndexed();
// مضلع جانبي [z,y] مبثوق بعرض w مع شطف
export function slab(prof, w, bevel = .04) { const s = new T.Shape(prof.map(p => new T.Vector2(p[0], p[1]))), g = new T.ExtrudeGeometry(s, { depth: w - 2 * bevel, bevelEnabled: bevel > 0, bevelSize: bevel, bevelThickness: bevel, bevelSegments: 1, steps: 1 }); g.translate(0, 0, -w / 2 + bevel); g.rotateY(-Math.PI / 2); return crisp(g, .3); }
// جناح: جذر وطرف {x,y,z,c: طول الوتر,t: سماكة}
export function wing(a, b) { const S = [[0, 0], [.12, .5], [.45, .62], [1, .04], [1, -.04], [.45, -.38], [.12, -.35]], pos = [], idx = [], n = S.length; for (const q of [a, b]) for (const [k, h] of S) { const vert = Math.abs(b.y - a.y) > Math.abs(b.x - a.x); pos.push(q.x + (vert ? h * q.t : 0), q.y + (vert ? 0 : h * q.t), q.z + k * q.c); } for (let j = 0; j < n; j++) { const k = (j + 1) % n; idx.push(j, k, n + k, j, n + k, n + j); } for (let j = 1; j < n - 1; j++) { idx.push(0, j + 1, j); idx.push(n, n + j, n + j + 1); } const g = crisp(build(pos, Array(n * 4).fill(0), idx), .5); return flipCheck(g); }
function flipCheck(g) { g.computeBoundingBox(); const c = g.boundingBox.getCenter(new T.Vector3), p = g.attributes.position, n = g.attributes.normal, v = new T.Vector3; let s = 0; for (let i = 0; i < p.count; i++) s += v.fromBufferAttribute(p, i).sub(c).dot(new T.Vector3().fromBufferAttribute(n, i)); if (s < 0) { const P = p.array; for (let i = 0; i < P.length; i += 9) for (let k = 0; k < 3; k++) [P[i + k], P[i + 3 + k]] = [P[i + 3 + k], P[i + k]]; for (let i = 0; i < n.array.length; i++) n.array[i] *= -1; } return g; }
export const mirror = g => { const m = g.clone(); m.scale(-1, 1, 1); const P = m.attributes; for (const k in P) { const A = P[k].array, s = P[k].itemSize; for (let i = 0; i < A.length; i += s * 3) for (let j = 0; j < s; j++) [A[i + j], A[i + s + j]] = [A[i + s + j], A[i + j]]; } return m; };
export const both = g => [g, mirror(g)];
// a: كمية الدهان المموّه (0 معدن/قماش سادة، 1 مموّه) أو 2 زجاج أو 3 مضيء
export const tint = (g, c, a = 1) => { const q = new T.Color(c), n = g.attributes.position.count, A = new Float32Array(n * 4); for (let i = 0; i < n; i++) { A[i * 4] = q.r; A[i * 4 + 1] = q.g; A[i * 4 + 2] = q.b; A[i * 4 + 3] = a; } g.setAttribute('color', new T.BufferAttribute(A, 4)); return g; };
export const bone = (g, b) => { const n = g.attributes.position.count, i = new Uint16Array(n * 4), w = new Float32Array(n * 4); for (let k = 0; k < n; k++) { i[k * 4] = b; w[k * 4] = 1; } g.setAttribute('skinIndex', new T.BufferAttribute(i, 4)); g.setAttribute('skinWeight', new T.BufferAttribute(w, 4)); return g; };
export function merge(list) { list = list.flat(3).filter(Boolean).map(g => g.index ? g.toNonIndexed() : g); const g = new T.BufferGeometry(), keys = ['position', 'normal', 'uv', 'color', 'skinIndex', 'skinWeight'].filter(k => list.some(q => q.attributes[k])); for (const k of keys) { const s = list.find(q => q.attributes[k]).attributes[k], n = list.reduce((a, q) => a + q.attributes.position.count, 0), A = new s.array.constructor(n * s.itemSize); let o = 0; for (const q of list) { const c = q.attributes.position.count; if (q.attributes[k]) A.set(q.attributes[k].array, o); else if (k === 'color') A.fill(1, o, o + c * 4); o += c * s.itemSize; } g.setAttribute(k, new T.BufferAttribute(A, s.itemSize)); } return g; }
// إسقاط الخامة حسب اتجاه السطح (بالمتر)
export function boxUV(g, s = 1, keep) { const p = g.attributes.position, n = g.attributes.normal, u = new Float32Array(p.count * 2); for (let i = 0; i < p.count; i++) { const x = p.getX(i), y = p.getY(i), z = p.getZ(i), f = i - i % 3, ax = Math.abs(n.getX(f)), ay = Math.abs(n.getY(f)), az = Math.abs(n.getZ(f)); if (keep === 'top') { u[i * 2] = x * s + .5; u[i * 2 + 1] = z * s + .5; continue; } if (ay > ax && ay > az) { u[i * 2] = x * s; u[i * 2 + 1] = z * s; } else if (ax > az) { u[i * 2] = z * s; u[i * 2 + 1] = y * s; } else { u[i * 2] = x * s; u[i * 2 + 1] = y * s; } } g.setAttribute('uv', new T.BufferAttribute(u, 2)); return g; }

// ---------- خامات ----------
export const canvas = (w, h, f) => { const c = document.createElement('canvas'); c.width = w; c.height = h || w; f(c.getContext('2d', { willReadFrequently: true }), w, h || w); return c; };
export const Tex = { aniso: 4 };
export function tex(c, rep = 1, srgb = true) { const t = new T.CanvasTexture(c); t.wrapS = t.wrapT = T.RepeatWrapping; t.repeat.set(rep, rep); t.anisotropy = Tex.aniso; if (srgb) t.colorSpace = T.SRGBColorSpace; return t; }
export function normalMap(c, k = 2, rep = 1) { const w = c.width, h = c.height, s = c.getContext('2d').getImageData(0, 0, w, h).data, o = canvas(w, h, g => { const d = g.createImageData(w, h), L = (x, y) => s[((y + h) % h * w + (x + w) % w) * 4]; for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { const dx = (L(x - 1, y) - L(x + 1, y)) / 255 * k, dy = (L(x, y - 1) - L(x, y + 1)) / 255 * k, l = Math.hypot(dx, dy, 1), i = (y * w + x) * 4; d.data[i] = (dx / l * .5 + .5) * 255; d.data[i + 1] = (-dy / l * .5 + .5) * 255; d.data[i + 2] = (1 / l * .5 + .5) * 255; d.data[i + 3] = 255; } g.putImageData(d, 0, 0); }); return tex(o, rep, false); }
// خامة من دالة لكل بكسل، قابلة للتكرار
export const pixels = (n, f) => canvas(n, n, g => { const d = g.createImageData(n, n); for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) { const c = f(x / n, y / n), i = (y * n + x) * 4; d.data[i] = c[0]; d.data[i + 1] = c[1]; d.data[i + 2] = c[2]; d.data[i + 3] = c[3] === undefined ? 255 : c[3]; } g.putImageData(d, 0, 0); });
export const tileNoise = (u, v, f, o = 4) => { const w = (a, b) => fbm(a * f + 40, b * f + 40, o); const x = smooth(0, 1, u), y = smooth(0, 1, v); return lerp(lerp(w(u, v), w(u - 1, v), x), lerp(w(u, v - 1), w(u - 1, v - 1), x), y); };
export const hex = h => { const c = parseInt(h.slice(1), 16); return [c >> 16, c >> 8 & 255, c & 255]; };
export const mixc = (a, b, t) => [lerp(a[0], b[0], t), lerp(a[1], b[1], t), lerp(a[2], b[2], t)];
