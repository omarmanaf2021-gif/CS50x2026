/* ===== المختبر التفاعلي غزة – التكبير/التصغير وسلاسة التنقل (مشترك لكل الصفحات) ===== */
(function () {
  var KEY = 'gsl_zoom', MIN = 0.7, MAX = 1.8, STEP = 0.1;
  var IS_LAB = /\/labs\//.test(location.pathname);

  /* ---------- تتبّع مفاتيح التخزين التي تكتبها التجربة (لمسحها عند «إعادة التجربة كلها») ---------- */
  var TRACK = 'gsl_keys:' + location.pathname;
  if (IS_LAB) try {
    var _set = Storage.prototype.setItem;
    Storage.prototype.setItem = function (k, v) {
      try {
        if (this === window.localStorage && String(k).indexOf('gsl_') !== 0) {
          var l = JSON.parse(window.localStorage.getItem(TRACK) || '[]');
          if (l.indexOf(k) < 0) { l.push(k); _set.call(window.localStorage, TRACK, JSON.stringify(l)); }
        }
      } catch (e) {}
      return _set.apply(this, arguments);
    };
  } catch (e) {}
  var root = document.documentElement;
  var z = 1;
  try { z = parseFloat(localStorage.getItem(KEY)) || 1; } catch (e) {}
  var supportsZoom = 'zoom' in root.style;

  /* ---------- تطبيق مستوى التكبير ---------- */
  function apply(v, announce) {
    z = Math.round(Math.min(MAX, Math.max(MIN, v)) * 100) / 100;
    if (supportsZoom) root.style.zoom = z === 1 ? '' : z;
    try { localStorage.setItem(KEY, z); } catch (e) {}
    if (box) {
      box.style.zoom = supportsZoom && z !== 1 ? 1 / z : '';
      var mm = document.querySelector('.gsl-rmenu'); if (mm) mm.style.zoom = box.style.zoom;
      pct.textContent = Math.round(z * 100) + '%';
      bMinus.disabled = z <= MIN; bPlus.disabled = z >= MAX;
      if (announce) { box.classList.add('flash'); clearTimeout(apply.t); apply.t = setTimeout(function () { box.classList.remove('flash'); }, 500); }
    }
    // إعلام الصفحات التي تعتمد على أبعاد الشاشة (عند تغيير المستخدم فقط)
    if (announce) { try { window.dispatchEvent(new Event('resize')); } catch (e) {} }
  }

  /* ---------- الأنماط ---------- */
  var css = '' +
    '.gsl-zoom{position:fixed;z-index:9999;bottom:calc(14px + env(safe-area-inset-bottom));left:12px;display:flex;align-items:center;gap:2px;direction:ltr;' +
    'background:rgba(15,23,42,.94);border:1px solid rgba(255,255,255,.18);' +
    'border-radius:999px;padding:4px;box-shadow:0 8px 24px rgba(0,0,0,.35);font:700 13px "Tajawal",Tahoma,Arial,sans-serif;color:#fff;' +
    'transition:transform .25s,opacity .25s;touch-action:manipulation;user-select:none;-webkit-user-select:none}' +
    '.gsl-zoom button{all:unset;cursor:pointer;width:34px;height:34px;border-radius:50%;display:grid;place-items:center;font-size:18px;line-height:1;transition:background .15s,transform .15s}' +
    '.gsl-zoom button:hover{background:rgba(255,255,255,.14)}.gsl-zoom button:active{transform:scale(.9)}' +
    '.gsl-zoom button:disabled{opacity:.35;cursor:default}' +
    '.gsl-zoom button:focus-visible{outline:2px solid #4fb3ff;outline-offset:1px}' +
    '.gsl-zoom .pct{min-width:46px;text-align:center;cursor:pointer;border-radius:999px;padding:6px 2px}' +
    '.gsl-zoom .pct:hover{background:rgba(255,255,255,.14)}' +
    '.gsl-zoom.mini .hideable{display:none}' +
    '.gsl-zoom.flash{transform:scale(1.08)}' +
    '@media print{.gsl-zoom{display:none}}' +
    '.gsl-zoom .r{font-size:17px}' +
    '.gsl-rmenu{position:fixed;z-index:10000;left:12px;bottom:calc(64px + env(safe-area-inset-bottom));direction:rtl;width:min(290px,calc(100vw - 24px));' +
    'background:rgba(15,23,42,.97);border:1px solid rgba(255,255,255,.18);border-radius:16px;padding:6px;box-shadow:0 12px 30px rgba(0,0,0,.45);' +
    'font:600 13px "Tajawal",Tahoma,Arial,sans-serif;color:#fff;opacity:0;transform:translateY(8px) scale(.97);pointer-events:none;transition:opacity .18s,transform .18s}' +
    '.gsl-rmenu.open{opacity:1;transform:none;pointer-events:auto}' +
    '.gsl-rmenu button{all:unset;box-sizing:border-box;display:flex;gap:10px;align-items:center;width:100%;padding:10px 10px;border-radius:12px;cursor:pointer;text-align:right}' +
    '.gsl-rmenu button:hover,.gsl-rmenu button:focus-visible{background:rgba(255,255,255,.1)}' +
    '.gsl-rmenu .ic{font-size:22px;width:34px;height:34px;border-radius:10px;display:grid;place-items:center;flex:none}' +
    '.gsl-rmenu .p .ic{background:#0ea5e933}.gsl-rmenu .f .ic{background:#ef444433}' +
    '.gsl-rmenu b{display:block;font-size:14px}.gsl-rmenu small{display:block;color:#cbd5e1;font-weight:500;font-size:11.5px;margin-top:2px;line-height:1.4}' +
    '.gsl-toast{position:fixed;z-index:10001;left:50%;bottom:calc(70px + env(safe-area-inset-bottom));transform:translateX(-50%);background:#0f172a;color:#fff;' +
    'padding:9px 16px;border-radius:999px;font:700 13px "Tajawal",Tahoma,Arial,sans-serif;box-shadow:0 8px 20px rgba(0,0,0,.35);opacity:0;transition:opacity .25s;pointer-events:none;direction:rtl}' +
    '.gsl-toast.show{opacity:1}' +
    /* سلاسة عامة */
    'html{scroll-behavior:smooth;-webkit-text-size-adjust:100%;text-size-adjust:100%}' +
    'body{-webkit-font-smoothing:antialiased}' +
    'body.gsl-leaving{opacity:0;transition:opacity .18s ease}' +
    'button,a,[role=button]{touch-action:manipulation}' +
    '@media (prefers-reduced-motion:reduce){html{scroll-behavior:auto}}';
  var st = document.createElement('style'); st.textContent = css; document.head.appendChild(st);

  /* ---------- أداة التكبير ---------- */
  var box, pct, bMinus, bPlus, toggle;
  function build() {
    box = document.createElement('div');
    box.className = 'gsl-zoom';
    box.setAttribute('role', 'group');
    box.setAttribute('aria-label', 'التكبير والتصغير');
    box.innerHTML = (IS_LAB ? '<button type="button" class="r" title="إعادة التجربة" aria-label="إعادة التجربة">🔄</button>' : '') +
      '<button type="button" class="t" title="إظهار/إخفاء أداة التكبير" aria-label="أداة التكبير">🔍</button>' +
      '<button type="button" class="m hideable" title="تصغير" aria-label="تصغير">−</button>' +
      '<span class="pct hideable" title="إعادة إلى 100%" role="button" tabindex="0">100%</span>' +
      '<button type="button" class="p hideable" title="تكبير" aria-label="تكبير">+</button>';
    document.body.appendChild(box);
    toggle = box.querySelector('.t'); bMinus = box.querySelector('.m'); bPlus = box.querySelector('.p'); pct = box.querySelector('.pct');
    bMinus.onclick = function () { apply(z - STEP, true); };
    bPlus.onclick = function () { apply(z + STEP, true); };
    pct.onclick = function () { apply(1, true); };
    pct.onkeydown = function (e) { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); apply(1, true); } };
    var mini = innerWidth < 600; try { var mv = localStorage.getItem(KEY + '_mini'); if (mv !== null) mini = mv === '1'; } catch (e) {}
    box.classList.toggle('mini', mini);
    toggle.onclick = function () {
      mini = !box.classList.contains('mini'); box.classList.toggle('mini', mini);
      try { localStorage.setItem(KEY + '_mini', mini ? '1' : '0'); } catch (e) {}
    };
    apply(z, false);
    if (IS_LAB) buildRefresh();
  }

  /* اختصارات لوحة المفاتيح: Alt + / Alt − / Alt 0 (لا تتعارض مع تكبير المتصفح Ctrl) */
  addEventListener('keydown', function (e) {
    if (!e.altKey || e.ctrlKey || e.metaKey) return;
    if (e.key === '=' || e.key === '+') { e.preventDefault(); apply(z + STEP, true); }
    else if (e.key === '-' || e.key === '_') { e.preventDefault(); apply(z - STEP, true); }
    else if (e.key === '0') { e.preventDefault(); apply(1, true); }
  });

  /* ---------- انتقال سلس بين الصفحات ---------- */
  function sameSiteLink(a) {
    if (!a || a.target === '_blank' || a.hasAttribute('download')) return false;
    var href = a.getAttribute('href') || '';
    if (!href || href.charAt(0) === '#' || /^(mailto:|tel:|javascript:)/i.test(href)) return false;
    try {
      var u = new URL(a.href, location.href);
      if (u.origin !== location.origin) return false;
      if (u.pathname === location.pathname && u.hash) return false; // رابط داخل الصفحة نفسها
      return true;
    } catch (e) { return false; }
  }
  document.addEventListener('click', function (e) {
    if (e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
    var a = e.target.closest && e.target.closest('a');
    if (!sameSiteLink(a)) return;
    e.preventDefault();
    var to = a.href; prefetch(a);
    location.href = to; // انتقال فوري: الصفحة محمّلة مسبقًا
  });
  // عند الرجوع بزر «السابق» تعود الصفحة ظاهرة
  addEventListener('pageshow', function () { document.body && document.body.classList.remove('gsl-leaving'); });

  /* ---------- تحميل مسبق للصفحة عند الاقتراب من الرابط ---------- */
  var done = {};
  function prefetch(a) {
    if (!sameSiteLink(a)) return;
    var u = a.href.split('#')[0];
    if (done[u]) return; done[u] = 1;
    var l = document.createElement('link'); l.rel = 'prefetch'; l.href = u; document.head.appendChild(l);
  }
  ['pointerenter', 'touchstart', 'focusin'].forEach(function (ev) {
    document.addEventListener(ev, function (e) { var a = e.target.closest && e.target.closest('a'); if (a) prefetch(a); }, { passive: true, capture: true });
  });

  /* ---------- أشرطة التبويب الأفقية: إظهار أن هناك المزيد + إبقاء التبويب الحالي ظاهرًا ---------- */
  var css2 = '.gsl-sx{scroll-behavior:smooth;scrollbar-width:none;-webkit-overflow-scrolling:touch}.gsl-sx::-webkit-scrollbar{display:none}' +
    '.gsl-sx.fl{-webkit-mask-image:linear-gradient(to left,#000 85%,transparent);mask-image:linear-gradient(to left,#000 85%,transparent)}' +
    '.gsl-sx.fr{-webkit-mask-image:linear-gradient(to right,#000 85%,transparent);mask-image:linear-gradient(to right,#000 85%,transparent)}' +
    '.gsl-sx.fl.fr{-webkit-mask-image:linear-gradient(to right,transparent,#000 12%,#000 88%,transparent);mask-image:linear-gradient(to right,transparent,#000 12%,#000 88%,transparent)}' +
    '.gsl-tip{position:relative;z-index:50;margin:8px 10px;padding:8px 36px 8px 12px;border-radius:12px;background:#fff8e1;color:#5d4300;border:1px solid #ffd54f;font:600 13px "Tajawal",Tahoma,Arial,sans-serif;direction:rtl}' +
    '.gsl-tip button{all:unset;position:absolute;right:8px;top:6px;cursor:pointer;font-size:16px}' +
    '@media(orientation:landscape),(min-width:700px){.gsl-tip{display:none}}';
  var st2 = document.createElement('style'); st2.textContent = css2; document.head.appendChild(st2);
  function scrollers() {
    var els = document.querySelectorAll('nav, .tabs, #nav, #tabs, .steps, .expTabs');
    els.forEach(function (n) {
      var ox = getComputedStyle(n).overflowX;
      if (ox !== 'auto' && ox !== 'scroll') return;
      n.classList.add('gsl-sx');
      function edges() {
        var max = n.scrollWidth - n.clientWidth;
        var pos = Math.abs(n.scrollLeft);               // RTL: scrollLeft سالب أو صفر
        var rtl = getComputedStyle(n).direction === 'rtl';
        var atStart = pos < 4, atEnd = pos > max - 4;
        // في RTL البداية على اليمين
        n.classList.toggle('fr', max > 4 && (rtl ? !atStart : !atEnd));
        n.classList.toggle('fl', max > 4 && (rtl ? !atEnd : !atStart));
      }
      function showActive() {
        var a = n.querySelector('.on, .active');
        if (a && n.scrollWidth > n.clientWidth) {
          var r = a.getBoundingClientRect(), nr = n.getBoundingClientRect();
          if (r.left < nr.left || r.right > nr.right) n.scrollLeft += (r.left + r.width / 2) - (nr.left + nr.width / 2);
        }
        edges();
      }
      n.addEventListener('scroll', edges, { passive: true });
      n.addEventListener('click', function () { setTimeout(showActive, 30); });
      addEventListener('resize', edges);
      setTimeout(showActive, 60);
    });
  }
  function boardTip() {
    if (!document.querySelector('svg#board') || innerWidth >= 700) return;
    try { if (sessionStorage.getItem('gsl_tip')) return; } catch (e) {}
    var t = document.createElement('div'); t.className = 'gsl-tip';
    t.innerHTML = '📱 لتجربة أسهل: أدِر الجوال أفقيًا، أو كبّر لوحة العمل بإصبعين. <button aria-label="إغلاق">✕</button>';
    t.querySelector('button').onclick = function () { t.remove(); try { sessionStorage.setItem('gsl_tip', '1'); } catch (e) {} };
    var bar = document.querySelector('.gsl-bar');
    document.body.insertBefore(t, bar ? bar.nextSibling : document.body.firstChild);
  }

  /* ---------- زر الإعادة: جزئي (النشاط الحالي) أو كلي (التجربة كلها) ---------- */
  var TABQ = '[role=tab],[data-tab],[data-t],[data-s],[data-go],[data-step],[data-sec],.tab,.tabs button,.tabs a,nav button,nav a,#nav button,#tabs button,.steps button,.expTabs button';
  var ACT = /(^|\s)(active|on|sel|selected|current|is-active|act)(\s|$)/;
  function tabs() {
    return Array.prototype.filter.call(document.querySelectorAll(TABQ), function (e) { return !e.closest('.gsl-zoom,.gsl-rmenu,.gsl-bar,.gsl-foot'); });
  }
  function isOn(e) { return ACT.test(e.getAttribute('class') || '') || e.getAttribute('aria-selected') === 'true' || e.hasAttribute('aria-current'); }
  function toast(msg) {
    var t = document.createElement('div'); t.className = 'gsl-toast'; t.textContent = msg; document.body.appendChild(t);
    requestAnimationFrame(function () { t.classList.add('show'); });
    setTimeout(function () { t.classList.remove('show'); setTimeout(function () { t.remove(); }, 300); }, 1800);
  }
  function resetPart() {
    var list = tabs(), on = [];
    list.forEach(function (e, i) { if (isOn(e)) on.push(i); });
    try { sessionStorage.setItem('gsl_resume', JSON.stringify({ p: location.pathname, y: window.scrollY, t: on, n: list.length, h: location.hash })); } catch (e) {}
    location.reload();
  }
  function resetAll() {
    if (!confirm('سيُمسح كل ما فعلته في هذه التجربة وتبدأ من البداية. هل تريد المتابعة؟')) return;
    try {
      var l = JSON.parse(localStorage.getItem(TRACK) || '[]');
      l.forEach(function (k) { localStorage.removeItem(k); });
      localStorage.removeItem(TRACK);
      sessionStorage.removeItem('gsl_resume');
      sessionStorage.setItem('gsl_fresh', location.pathname);
    } catch (e) {}
    location.replace(location.href.split('#')[0]);
  }
  function resume() {
    var r = null;
    try {
      if (sessionStorage.getItem('gsl_fresh') === location.pathname) { sessionStorage.removeItem('gsl_fresh'); window.scrollTo(0, 0); toast('⟲ بدأت التجربة من جديد'); return; }
      r = JSON.parse(sessionStorage.getItem('gsl_resume') || 'null'); sessionStorage.removeItem('gsl_resume');
    } catch (e) {}
    if (!r || r.p !== location.pathname) return;
    setTimeout(function () {
      var list = tabs();
      if (list.length === r.n) r.t.forEach(function (i) { var e = list[i]; if (e && !isOn(e)) try { e.click(); } catch (x) {} });
      if (r.h && r.h.length > 1 && location.hash !== r.h) {
        var a = null;
        try { a = document.querySelector('a[href="' + r.h.replace(/"/g, '') + '"]'); } catch (x) {}
        if (a) try { a.click(); } catch (x) {}
        if (location.hash !== r.h) try { history.replaceState(null, '', r.h); } catch (x) {}
      }
      setTimeout(function () {
        var h = document.documentElement, old = h.style.scrollBehavior; h.style.scrollBehavior = 'auto';
        window.scrollTo(0, r.y); h.style.scrollBehavior = old;
        toast('↻ أُعيد النشاط الحالي من جديد');
      }, 120);
    }, 200);
  }
  function buildRefresh() {
    var btn = box.querySelector('.r');
    var m = document.createElement('div'); m.className = 'gsl-rmenu'; m.setAttribute('role', 'menu');
    m.innerHTML =
      '<button type="button" class="p" role="menuitem"><span class="ic">↻</span><span><b>إعادة هذا النشاط فقط</b><small>يبدأ الجزء الذي أمامك من جديد وتبقى في مكانك</small></span></button>' +
      '<button type="button" class="f" role="menuitem"><span class="ic">⟲</span><span><b>إعادة التجربة كلها</b><small>تُمسح كل خطواتك ونقاطك وتبدأ التجربة من أولها</small></span></button>';
    document.body.appendChild(m);
    function close() { m.classList.remove('open'); }
    btn.onclick = function (e) { e.stopPropagation(); m.classList.toggle('open'); };
    m.querySelector('.p').onclick = function () { close(); resetPart(); };
    m.querySelector('.f').onclick = function () { close(); resetAll(); };
    document.addEventListener('click', function (e) { if (!m.contains(e.target)) close(); });
    addEventListener('keydown', function (e) { if (e.key === 'Escape') close(); });
  }

  function init() { build(); scrollers(); boardTip(); if (IS_LAB) resume(); }
  if (document.readyState !== 'loading') setTimeout(init, 0); else document.addEventListener('DOMContentLoaded', init);
})();
