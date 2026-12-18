/* ===== المختبر التفاعلي غزة – سكربت عام ===== */
(function () {
  var reduce = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches;

  /* ---------- خلفية متحركة خفيفة: جزيئات مترابطة ---------- */
  // دقة 1x، عدد قليل من الجزيئات، 30 إطارًا/ثانية، وتتوقف عند إخفاء الصفحة أو تمريرها بعيدًا عن الأعلى
  var cv = document.getElementById('bgfx');
  var lowEnd = (navigator.hardwareConcurrency || 8) <= 4 || (navigator.deviceMemory || 8) <= 3;
  if (cv && !reduce) {
    var ctx = cv.getContext('2d', { alpha: true }), W, H, P = [], last = 0, raf = 0, running = true;
    var COLS = ['#3ee0b0', '#4fb3ff', '#ff6b8a', '#ffcf4a'];
    function size() {
      if (W === innerWidth && Math.abs(H - innerHeight) < 120 && P.length) return; // تجاهل تغيّر شريط العنوان في الجوال
      W = cv.width = innerWidth; H = cv.height = innerHeight;
      var n = Math.round(Math.min(lowEnd ? 16 : 34, innerWidth / 30));
      P = Array.from({ length: n }, function () {
        return { x: Math.random() * W, y: Math.random() * H, vx: (Math.random() - .5) * .5, vy: (Math.random() - .5) * .5,
          r: 1.3 + Math.random() * 2, c: COLS[Math.floor(Math.random() * COLS.length)] };
      });
    }
    var L = 110, L2 = L * L;
    function tick(t) {
      raf = 0;
      if (!running) return;
      raf = requestAnimationFrame(tick);
      if (t - last < 33) return; // ~30fps
      last = t;
      ctx.clearRect(0, 0, W, H);
      ctx.lineWidth = 1;
      for (var i = 0; i < P.length; i++) {
        var a = P[i]; a.x += a.vx; a.y += a.vy;
        if (a.x < 0 || a.x > W) a.vx *= -1; if (a.y < 0 || a.y > H) a.vy *= -1;
        for (var j = i + 1; j < P.length; j++) {
          var b = P[j], dx = a.x - b.x, dy = a.y - b.y, d2 = dx * dx + dy * dy;
          if (d2 < L2) { ctx.strokeStyle = 'rgba(120,180,255,' + (0.16 * (1 - d2 / L2)).toFixed(3) + ')'; ctx.beginPath(); ctx.moveTo(a.x, a.y); ctx.lineTo(b.x, b.y); ctx.stroke(); }
        }
      }
      ctx.globalAlpha = .7;
      for (var k = 0; k < P.length; k++) { var q = P[k]; ctx.fillStyle = q.c; ctx.beginPath(); ctx.arc(q.x, q.y, q.r, 0, 6.283); ctx.fill(); }
      ctx.globalAlpha = 1;
    }
    function setRun(on) { running = on; if (on && !raf) raf = requestAnimationFrame(tick); }
    size();
    var rt; addEventListener('resize', function () { clearTimeout(rt); rt = setTimeout(size, 200); });
    document.addEventListener('visibilitychange', function () { setRun(!document.hidden); });
    setRun(true);
  }

  /* ---------- ظهور العناصر عند التمرير ---------- */
  function reveal() {
    var els = document.querySelectorAll('.rv:not(.in)');
    if (!('IntersectionObserver' in window) || reduce) { els.forEach(function (e) { e.classList.add('in'); }); return; }
    var io = new IntersectionObserver(function (es) {
      es.forEach(function (e) { if (e.isIntersecting) { e.target.classList.add('in'); io.unobserve(e.target); } });
    }, { threshold: .12 });
    els.forEach(function (e, i) { e.style.transitionDelay = (i % 6) * 70 + 'ms'; io.observe(e); });
  }
  window.GSL_reveal = reveal;
  reveal();

  /* ---------- شاشة الترحيب (أول زيارة) ---------- */
  var W_EL = document.getElementById('welcome');
  if (W_EL) {
    var KEY = 'gsl_welcome_seen_v1';
    var title = W_EL.querySelector('.w-title');
    if (title) {
      var words = title.textContent.trim().split(' '), k = 0;
      title.innerHTML = words.map(function (w) {
        return '<span class="grad" style="animation-delay:' + (0.5 + (k++) * 0.22) + 's">' + w + '</span>';
      }).join(' ');
    }
    var stars = W_EL.querySelector('.w-stars');
    if (stars) for (var s = 0; s < 28; s++) {
      var i = document.createElement('i');
      i.style.left = Math.random() * 100 + '%'; i.style.top = Math.random() * 100 + '%';
      i.style.animationDelay = (Math.random() * 3) + 's'; stars.appendChild(i);
    }
    function showW() { W_EL.classList.remove('out'); W_EL.classList.add('show'); document.body.style.overflow = 'hidden'; }
    function hideW() {
      try { localStorage.setItem(KEY, '1'); } catch (e) {}
      W_EL.classList.add('out');
      setTimeout(function () { W_EL.classList.remove('show', 'out'); document.body.style.overflow = ''; }, 780);
    }
    var seen = false; try { seen = localStorage.getItem(KEY) === '1'; } catch (e) {}
    if (!seen) showW();
    W_EL.querySelectorAll('[data-enter]').forEach(function (b) { b.addEventListener('click', function () {
      hideW(); var t = b.getAttribute('data-enter'); if (t && t !== '1') setTimeout(function () { location.hash = t; }, 300);
    }); });
    document.querySelectorAll('[data-replay]').forEach(function (b) { b.addEventListener('click', function () {
      // أعد تشغيل الحركات
      var c = W_EL.cloneNode(true); W_EL.parentNode.replaceChild(c, W_EL); W_EL = c;
      W_EL.querySelectorAll('[data-enter]').forEach(function (bb) { bb.addEventListener('click', function () {
        hideW(); var t = bb.getAttribute('data-enter'); if (t && t !== '1') setTimeout(function () { location.hash = t; }, 300); }); });
      showW();
    }); });
  }

  /* ---------- الصفوف ← (المادة للعاشر والحادي عشر) ← الفصل ---------- */
  var GRID = document.getElementById('grades');
  if (GRID) {
    var NAMES = ['الأول', 'الثاني', 'الثالث', 'الرابع', 'الخامس', 'السادس', 'السابع', 'الثامن', 'التاسع', 'العاشر', 'الحادي عشر', 'الثاني عشر'];
    var ICONS = ['🔤', '🌈', '🐞', '🌍', '🔭', '🧪', '🧬', '⚗️', '🧲', '⚛️', '🔬', '🎓'];
    var HUES = ['#ff6b8a', '#ffcf4a', '#3ee0b0', '#4fb3ff', '#a78bfa', '#3ee0b0', '#f97316', '#22d3ee', '#ef4444', '#8b5cf6', '#14b8a6', '#eab308'];
    var SUB = {
      sci:  { n: 'العلوم والحياة', i: '🔬', c: '#3ee0b0' },
      bio:  { n: 'الأحياء', i: '🧬', c: '#22c55e' },
      phy:  { n: 'الفيزياء', i: '⚛️', c: '#60a5fa' },
      chem: { n: 'الكيمياء', i: '⚗️', c: '#f472b6' }
    };
    function subjectsFor(g) { return g >= 10 ? ['bio', 'phy', 'chem'] : ['sci']; }
    // المتوفر: صف--مادة-فصل => رابط
    var AVAIL = {
      '5--sci-1': 'grade-5-s1.html', '5--sci-2': 'grade-5-s2.html',
      '6--sci-2': 'grade-6-s2.html',
      '7--sci-1': 'grade-7-s1.html', '7--sci-2': 'grade-7-s2.html',
      '9--sci-1': 'grade-9-s1.html', '9--sci-2': 'grade-9-s2.html'
    };
    // صفوف تجاربها مراجَعة علميًا
    var REVIEWED = { 5: 1, 9: 1 };
    function key(g, sub, sem) { return g + '--' + sub + '-' + sem; }
    function availGrade(g) { return Object.keys(AVAIL).some(function (k) { return k.split('-')[0] === String(g); }); }

    var STAGES = [
      { t: '🌱 المرحلة الأساسية الدنيا', g: [4] },
      { t: '🔬 المرحلة الأساسية العليا', g: [5, 6, 7, 8, 9] },
      { t: '🎓 المرحلة الثانوية', g: [10, 11] }
    ];
    GRID.innerHTML = STAGES.map(function (st) {
      return '<div class="stage rv"><h3>' + st.t + '</h3><div class="grades">' + st.g.map(function (g) {
        var av = availGrade(g), rv = !!REVIEWED[g];
        var hint = g >= 10 ? 'أحياء • فيزياء • كيمياء' : 'قريبًا';
        return '<button class="grade' + (av ? ' avail' : '') + (rv ? ' reviewed' : '') + '" data-g="' + g + '" style="--g:' + HUES[g - 1] + '">' +
          '<span class="ico">' + ICONS[g - 1] + '</span><div class="num" style="color:' + HUES[g - 1] + '">' + g + '</div>' +
          '<div class="nm">الصف ' + NAMES[g - 1] + '</div><span class="st">' + (av ? 'العلوم متوفرة' : hint) + '</span>' +
          (rv ? '<br><span class="rev" title="راجع مختصّون المحتوى العلمي لتجارب هذا الصف">✔ مراجَع علميًا</span>' : '') + '</button>';
      }).join('') + '</div></div>';
    }).join('');
    reveal();

    var modal = document.getElementById('semModal');
    var H = modal.querySelector('h3'), Pp = modal.querySelector('p'), BODY = modal.querySelector('.sems'),
        BACK = modal.querySelector('.back'), CRUMB = modal.querySelector('.crumb');
    var state = null, stack = [];

    function shakeOff() {
      BODY.querySelectorAll('.off').forEach(function (b) { b.onclick = function () { b.classList.remove('shake'); void b.offsetWidth; b.classList.add('shake'); }; });
    }
    function render(dir) {
      var g = state.g, nm = 'الصف ' + NAMES[g - 1], parts = [nm];
      if (state.sub) parts.push(SUB[state.sub].n);
      CRUMB.textContent = parts.length > 1 ? parts.join(' › ') : '';
      BACK.style.visibility = stack.length ? 'visible' : 'hidden';
      var html = '';
      if (state.step === 'subject') {
        H.textContent = nm; Pp.textContent = 'اختر المادة';
        html = '<div class="choice">' + subjectsFor(g).map(function (k) {
          var Sx = SUB[k];
          return '<button class="opt-card on" data-sub="' + k + '" style="--c:' + Sx.c + '">' +
            '<span class="oi">' + Sx.i + '</span><b>' + Sx.n + '</b><small>🔒 قريبًا</small></button>';
        }).join('') + '</div>';
      } else {
        H.textContent = SUB[state.sub].n; Pp.textContent = 'اختر الفصل الدراسي';
        html = '<div class="sems-list">' + [1, 2].map(function (s) {
          var url = AVAIL[key(g, state.sub, s)], snm = s === 1 ? 'الفصل الدراسي الأول' : 'الفصل الدراسي الثاني';
          return url
            ? '<a class="sem on" href="' + url + '"><span class="si">' + (s === 1 ? '📘' : '📗') + '</span><span><b>' + snm + '</b><small>ابدأ التجارب التفاعلية</small></span><span class="tag">متوفر ✓</span></a>'
            : '<button class="sem off" type="button"><span class="si">🔒</span><span><b>' + snm + '</b><small>غير متوفر حاليًا – قيد الإعداد</small></span><span class="tag">قريبًا</span></button>';
        }).join('') + '</div>';
      }
      BODY.innerHTML = html;
      BODY.classList.remove('in-l', 'in-r'); void BODY.offsetWidth;
      BODY.classList.add(dir === 'back' ? 'in-r' : 'in-l');
      shakeOff();
    }
    function go(next) { stack.push(JSON.parse(JSON.stringify(state))); state = next; render('fwd'); }
    function open(g) {
      stack = [];
      state = g >= 10 ? { g: g, sub: null, step: 'subject' } : { g: g, sub: 'sci', step: 'sem' };
      render('fwd');
      modal.classList.add('open');
      document.documentElement.style.overflow = 'hidden';
    }
    function close() { modal.classList.remove('open'); document.documentElement.style.overflow = ''; }
    BODY.addEventListener('click', function (e) {
      var b = e.target.closest('.opt-card.on'); if (!b) return;
      if (b.dataset.sub) go({ g: state.g, sub: b.dataset.sub, step: 'sem' });
    });
    BACK.addEventListener('click', function () { if (stack.length) { state = stack.pop(); render('back'); } });
    GRID.addEventListener('click', function (e) { var b = e.target.closest('.grade'); if (b) open(+b.dataset.g); });
    modal.addEventListener('click', function (e) { if (e.target === modal || e.target.closest('.close')) close(); });
    addEventListener('keydown', function (e) {
      if (!modal.classList.contains('open')) return;
      if (e.key === 'Escape') close();
      if (e.key === 'Backspace' && stack.length) { e.preventDefault(); BACK.click(); }
    });
  }

  /* ---------- إيقاف الحركات المستمرة خارج الشاشة ---------- */
  if ('IntersectionObserver' in window) {
    var po = new IntersectionObserver(function (es) {
      es.forEach(function (e) { e.target.classList.toggle('offscreen', !e.isIntersecting); });
    }, { rootMargin: '100px' });
    document.querySelectorAll('.hero, .stage, .unit, .lab, .legend').forEach(function (el) { po.observe(el); });
  }

  /* ---------- مرشّح الوحدات ---------- */
  var F = document.querySelector('.filters');
  if (F) {
    function apply(f) {
      F.querySelectorAll('button').forEach(function (b) { b.classList.toggle('on', b.dataset.f === f); });
      document.querySelectorAll('.unit').forEach(function (u) { u.style.display = (f === 'all' || u.classList.contains(f)) ? '' : 'none'; });
    }
    F.addEventListener('click', function (e) { var b = e.target.closest('button'); if (b) { apply(b.dataset.f); history.replaceState(null, '', b.dataset.f === 'all' ? '#' : '#' + b.dataset.f); } });
    var h = location.hash.slice(1);
    if (h && F.querySelector('[data-f="' + h + '"]')) { apply(h); }
  }
})();
