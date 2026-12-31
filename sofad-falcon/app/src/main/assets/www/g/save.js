// حفظ التقدّم محليًا
const K = 'sofad3', D = { lvl: 1, gold: 300, jet: 0, jets: [0], up: { gun: 0, missile: 0, bomb: 0, armor: 0, tank: 0, kit: 0, army: 0 }, stars: {}, sound: true, music: true, vib: true, tilt: true, sens: 1, inv: false, q: -1, intro: false, war: null };
export const Save = { d: null, load() { let s = null; try { s = JSON.parse(localStorage.getItem(K)); } catch (e) { } if (!s) { s = {}; try { const o = JSON.parse(localStorage.getItem('sofad.save.v1') || 'null'); if (o && o.coins > 300) s.gold = Math.min(6000, Math.round(o.coins)); } catch (e) { } } this.d = { ...D, ...s, up: { ...D.up, ...(s.up || {}) } }; }, save() { try { localStorage.setItem(K, JSON.stringify(this.d)); } catch (e) { } } };
Save.load();
