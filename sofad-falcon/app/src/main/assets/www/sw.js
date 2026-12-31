// يحفظ ملفات اللعبة على الجهاز لتعمل الحملة بلا إنترنت. VER و FILES يملؤهما tools/site.sh عند كل نشر.
const VER = 'dev', FILES = [];
self.addEventListener('install', e => e.waitUntil(caches.open(VER).then(c => c.addAll(FILES.map(f => new Request(f, { cache: 'reload' })))).then(() => self.skipWaiting())));
self.addEventListener('activate', e => e.waitUntil(caches.keys().then(k => Promise.all(k.filter(x => x !== VER).map(x => caches.delete(x)))).then(() => self.clients.claim())));
self.addEventListener('fetch', e => { const u = new URL(e.request.url); if (e.request.method !== 'GET' || u.origin !== location.origin || u.pathname.endsWith('.apk')) return; e.respondWith(caches.open(VER).then(c => c.match(e.request, { ignoreSearch: true })).then(r => r || fetch(e.request))); });
