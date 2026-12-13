/* كهربتي – تطبيق تنظيم اشتراك الكهرباء */
(function () {
  'use strict';
  var KEY = 'kahraba_v1';
  var UNITS = [
    { v: 1, l: '1 واط' }, { v: 10, l: '10 واط' }, { v: 100, l: '100 واط' },
    { v: 1000, l: 'كيلو واط' }, { v: 10000, l: '10 كيلو واط' }
  ];
  var ORD = ['الأول', 'الثاني', 'الثالث', 'الرابع', 'الخامس', 'السادس', 'السابع', 'الثامن', 'التاسع', 'العاشر'];
  function ord(i) { return ORD[i] || ('رقم ' + (i + 1)); }

  /* ---------- التخزين ---------- */
  var S = load();
  function def() {
    return { onboarded: false, pin: null, unit: 100, price: '', main: { reading: 0 }, subs: [], bills: [], fundLog: [] };
  }
  function load() {
    try { var d = JSON.parse(localStorage.getItem(KEY)); if (d && d.subs) return Object.assign(def(), d); } catch (e) {}
    return def();
  }
  function save() { localStorage.setItem(KEY, JSON.stringify(S)); }

  /* ---------- أدوات ---------- */
  var $app = document.getElementById('app');
  var $modal = document.getElementById('modal-root');
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
  function uid() { return Date.now().toString(36) + Math.random().toString(36).slice(2, 7); }
  function unitLabel() { for (var i = 0; i < UNITS.length; i++) if (UNITS[i].v === S.unit) return UNITS[i].l; return S.unit + ' واط'; }
  function num(x, d) {
    if (x == null || isNaN(x)) return '0';
    d = d == null ? 2 : d;
    var v = Math.round(x * Math.pow(10, d)) / Math.pow(10, d);
    return v.toLocaleString('en-US', { maximumFractionDigits: d });
  }
  function toU(wh) { return wh / S.unit; }
  function fromU(x) { return Math.round(parseFloat(x) * S.unit); }
  function showU(wh) { return num(toU(wh), 3); }
  function kwh(wh) { return num(wh / 1000, 3) + ' ك.و'; }
  function money(x) { return num(x, 2) + ' ₪'; }
  function vib(ms) { try { window.Android && Android.vibrate(ms || 20); } catch (e) {} }
  function toast(msg) {
    var t = document.getElementById('toast'); t.textContent = msg; t.classList.add('on');
    clearTimeout(toast._t); toast._t = setTimeout(function () { t.classList.remove('on'); }, 2200);
  }
  function totalFund() { var s = 0; S.subs.forEach(function (x) { s += x.fund || 0; }); return s; }
  function initial(name) { return esc((name || '?').trim().charAt(0)); }

  var I = {
    home: '<path d="M3 11l9-8 9 8v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>',
    users: '<circle cx="9" cy="8" r="4"/><path d="M1 21c0-4 4-6 8-6s8 2 8 6"/><circle cx="18" cy="7" r="3"/><path d="M19 14c2.5.5 4 2 4 5"/>',
    bolt: '<path d="M13 2L4 14h7l-1 8 9-12h-7z"/>',
    coins: '<ellipse cx="12" cy="6" rx="8" ry="3"/><path d="M4 6v6c0 1.7 3.6 3 8 3s8-1.3 8-3V6M4 12v6c0 1.7 3.6 3 8 3s8-1.3 8-3v-6"/>',
    hist: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 3"/>',
    gear: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
    edit: '<path d="M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z"/>',
    trash: '<path d="M3 6h18M8 6V4h8v2M19 6l-1 14H6L5 6"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    share: '<circle cx="18" cy="5" r="3"/><circle cx="6" cy="12" r="3"/><circle cx="18" cy="19" r="3"/><path d="M8.6 13.5l6.8 4M15.4 6.5l-6.8 4"/>',
    back: '<path d="M9 18l6-6-6-6"/>',
    lock: '<rect x="4" y="11" width="16" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>'
  };
  function ic(n, extra) { return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" ' + (extra || '') + '>' + I[n] + '</svg>'; }
  var BOLT_SVG = '<svg viewBox="0 0 100 100"><defs><linearGradient id="bg1" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFE45C"/><stop offset="1" stop-color="#FF8A00"/></linearGradient></defs><path d="M58 6 L22 56 L46 56 L38 94 L78 40 L54 40 Z" fill="url(#bg1)" stroke="#FFF3B0" stroke-width="3" stroke-linejoin="round"/></svg>';

  /* ---------- التنقل ---------- */
  var cur = { name: null, arg: null };
  var locked = false;
  function go(name, arg) {
    cur = { name: name, arg: arg };
    closeModal(true);
    var html = R[name](arg);
    $app.innerHTML = html;
    if (A[name]) A[name](arg);
    countUp();
  }
  function shell(active, title, sub, body, headRight) {
    return '<div class="screen"><div class="hdr"><div><h1>' + title + '</h1>' + (sub ? '<small>' + sub + '</small>' : '') + '</div>' + (headRight || '') + '</div>' +
      '<div class="scroll stagger">' + body + '</div>' + nav(active) + '</div>';
  }
  function nav(active) {
    var items = [['home', 'الرئيسية', 'home'], ['subs', 'المشتركين', 'users'], ['bill', 'فاتورة', 'bolt'], ['fund', 'الصندوق', 'coins'], ['history', 'السجل', 'hist']];
    return '<div class="nav">' + items.map(function (it) {
      return '<button data-go="' + it[0] + '" class="' + (active === it[0] ? 'on' : '') + '">' + ic(it[2]) + it[1] + '</button>';
    }).join('') + '</div>';
  }
  document.addEventListener('click', function (e) {
    var b = e.target.closest('.btn,.pad button');
    if (b) {
      var r = b.getBoundingClientRect(), s = document.createElement('span'), d = Math.max(r.width, r.height);
      s.className = 'ripple'; s.style.width = s.style.height = d + 'px';
      s.style.left = (e.clientX - r.left - d / 2) + 'px'; s.style.top = (e.clientY - r.top - d / 2) + 'px';
      b.appendChild(s); setTimeout(function () { s.remove(); }, 600);
    }
    var g = e.target.closest('[data-go]');
    if (g) { vib(10); go(g.getAttribute('data-go')); }
  });
  function countUp() {
    var els = document.querySelectorAll('[data-count]');
    Array.prototype.forEach.call(els, function (el) {
      var to = parseFloat(el.getAttribute('data-count')), dec = +(el.getAttribute('data-dec') || 0), suf = el.getAttribute('data-suf') || '';
      var t0 = null, dur = 900;
      function step(t) {
        if (!t0) t0 = t; var p = Math.min(1, (t - t0) / dur), e = 1 - Math.pow(1 - p, 3);
        el.textContent = num(to * e, dec) + suf; if (p < 1) requestAnimationFrame(step);
      }
      requestAnimationFrame(step);
    });
  }

  /* ---------- مودال ---------- */
  var modalOpen = false;
  function openModal(html, after) {
    modalOpen = true;
    $modal.innerHTML = '<div class="mback"><div class="sheet"><div class="grab"></div>' + html + '</div></div>';
    $modal.querySelector('.mback').addEventListener('click', function (e) { if (e.target === this) closeModal(); });
    if (after) after($modal.querySelector('.sheet'));
  }
  function closeModal(now) {
    if (!modalOpen) return; modalOpen = false;
    var b = $modal.querySelector('.mback');
    if (now || !b) { $modal.innerHTML = ''; return; }
    b.classList.add('out'); setTimeout(function () { if (!modalOpen) $modal.innerHTML = ''; }, 200);
  }
  function confirmBox(title, msg, okText, cb, danger) {
    openModal('<h3>' + title + '</h3><p style="color:var(--t2);margin-bottom:20px;line-height:1.8">' + msg + '</p>' +
      '<div class="row"><button class="btn ' + (danger ? 'btn-r' : 'btn-y') + '" id="cOk">' + okText + '</button><button class="btn btn-g" id="cNo">إلغاء</button></div>',
      function (m) { m.querySelector('#cOk').onclick = function () { closeModal(); cb(); }; m.querySelector('#cNo').onclick = function () { closeModal(); }; });
  }

  window.handleBack = function () {
    if (modalOpen) { closeModal(); return true; }
    if (locked || !S.onboarded) return false;
    if (cur.name === 'result') { go('bill'); return true; }
    if (cur.name === 'billView') { go('history'); return true; }
    if (cur.name !== 'home') { go('home'); return true; }
    return false;
  };
  var pausedAt = 0;
  window.onAppPause = function () { pausedAt = Date.now(); };
  window.onAppResume = function () { if (S.pin && pausedAt && Date.now() - pausedAt > 60000 && !locked) lock(); };

  /* ---------- الشاشات ---------- */
  var R = {}, A = {};

  // الترحيب
  function splash() {
    var sparks = '';
    for (var i = 0; i < 18; i++) sparks += '<i class="spark" style="left:' + (Math.random() * 100) + '%;bottom:' + (Math.random() * 30) + '%;animation-delay:' + (Math.random() * 3) + 's;animation-duration:' + (2 + Math.random() * 3) + 's"></i>';
    $app.innerHTML = '<div class="splash" id="spl">' + sparks +
      '<div class="bolt"><div class="ring"></div><div class="ring"></div>' + BOLT_SVG + '</div>' +
      '<div class="brand">كهربتي</div><div class="sub">نظّم اشتراك الكهرباء بذكاء وعدل ⚡</div></div>';
    var done = false;
    function next() { if (done) return; done = true; start(); }
    document.getElementById('spl').onclick = next;
    setTimeout(next, 2600);
  }
  function start() {
    if (!S.onboarded) return onboard(1);
    if (S.pin) return lock();
    go('home');
  }

  // لوحة الأرقام
  function pinScreen(opts) {
    var code = '';
    $app.innerHTML = '<div class="screen"><div class="pin">' +
      '<div class="avatar" style="width:70px;height:70px;border-radius:24px">' + ic('lock', 'style="width:34px;height:34px;color:#1a1000"') + '</div>' +
      (opts.steps ? opts.steps : '') +
      '<h2 style="font-weight:900;font-size:24px">' + opts.title + '</h2>' +
      '<p style="color:var(--t2);margin-top:-10px">' + (opts.sub || '') + '</p>' +
      '<div class="dots" id="dots"><i></i><i></i><i></i><i></i></div>' +
      '<div class="pad">' + [1, 2, 3, 4, 5, 6, 7, 8, 9].map(function (n) { return '<button data-k="' + n + '">' + n + '</button>'; }).join('') +
      '<button class="x" data-k="c">' + (opts.cancel ? 'إلغاء' : '') + '</button><button data-k="0">0</button><button class="x" data-k="d">⌫</button></div>' +
      (opts.skip ? '<button class="link" id="skip">' + opts.skip + '</button>' : '') +
      '</div></div>';
    var dots = document.querySelectorAll('#dots i');
    function paint() { Array.prototype.forEach.call(dots, function (d, i) { d.classList.toggle('f', i < code.length); }); }
    Array.prototype.forEach.call(document.querySelectorAll('.pad button'), function (b) {
      b.onclick = function () {
        var k = b.getAttribute('data-k'); vib(15);
        if (k === 'd') code = code.slice(0, -1);
        else if (k === 'c') { if (opts.cancel) opts.cancel(); return; }
        else if (code.length < 4) code += k;
        paint();
        if (code.length === 4) setTimeout(function () {
          var c = code; code = '';
          if (opts.done(c) === false) {
            var el = document.getElementById('dots'); el.classList.add('shake'); vib(200);
            setTimeout(function () { el.classList.remove('shake'); paint(); }, 400);
          }
        }, 180);
      };
    });
    var sk = document.getElementById('skip'); if (sk) sk.onclick = opts.onSkip;
  }
  function lock() {
    locked = true; closeModal(true);
    pinScreen({
      title: 'أدخل كلمة السر', sub: 'كلمة السر المكونة من 4 أرقام',
      done: function (c) { if (c === S.pin) { locked = false; vib(30); go(cur.name && cur.name !== 'result' ? cur.name : 'home', cur.arg); return true; } return false; }
    });
  }
  function setPinFlow(onDone, onCancel, steps) {
    pinScreen({
      title: 'أنشئ كلمة سر', sub: '4 أرقام لحماية بياناتك', steps: steps,
      skip: onCancel ? null : 'تخطي – بدون كلمة سر', onSkip: function () { onDone(null); },
      cancel: onCancel,
      done: function (c1) {
        pinScreen({
          title: 'أكّد كلمة السر', sub: 'أعد إدخال الأرقام نفسها', steps: steps, cancel: onCancel,
          skip: onCancel ? null : 'تخطي – بدون كلمة سر', onSkip: function () { onDone(null); },
          done: function (c2) { if (c2 !== c1) { toast('غير متطابقة، حاول مجدداً'); return false; } onDone(c1); return true; }
        });
        return true;
      }
    });
  }
  function stepsBar(n) { var h = '<div class="steps">'; for (var i = 1; i <= 3; i++) h += '<i class="' + (i <= n ? 'on' : '') + '"></i>'; return h + '</div>'; }

  // الإعداد الأول
  function onboard(step) {
    if (step === 1) {
      $app.innerHTML = '<div class="screen"><div class="scroll stagger" style="padding-bottom:30px">' + stepsBar(1) +
        '<div style="text-align:center;margin:10px 0 20px"><div class="bolt" style="width:110px;height:110px;margin:auto">' + BOLT_SVG + '</div>' +
        '<h1 style="font-size:30px;font-weight:900;margin-top:10px">أهلاً بك في <span style="color:var(--y)">كهربتي</span></h1>' +
        '<p style="color:var(--t2)">كل ما تحتاجه لإدارة اشتراك الكهرباء</p></div>' +
        feat('🔌', 'ساعات متسلسلة', 'الرئيسية ← الأول ← الثاني ← … ويحسب سحب كل واحد تلقائياً') +
        feat('📉', 'توزيع الفاقد', 'فاقد الساعة الرئيسية يوزع حسب نسبة سحب كل مشترك') +
        feat('🪙', 'صندوق الفائض', 'جبر الكسور لأقرب شيكل والزيادة تُحفظ لكل مشترك وتغطي الفاقد لاحقاً') +
        feat('🔒', 'حماية', 'كلمة سر من 4 أرقام (اختيارية)') +
        '<button class="btn btn-y pulse" id="nx" style="margin-top:10px">لنبدأ ⚡</button></div></div>';
      document.getElementById('nx').onclick = function () { onboard(2); };
    } else if (step === 2) {
      setPinFlow(function (pin) { S.pin = pin; save(); onboard(3); }, null, stepsBar(2));
    } else {
      $app.innerHTML = '<div class="screen"><div class="scroll stagger" style="padding-bottom:30px">' + stepsBar(3) +
        '<h1 style="font-size:26px;font-weight:900;margin:10px 4px">الإعدادات الأساسية</h1><p style="color:var(--t2);margin:0 4px 18px">يمكنك تغييرها لاحقاً من الإعدادات</p>' +
        '<div class="card"><div class="field"><label>وحدة القراءة والسحب</label>' + unitSeg() + '</div></div>' +
        '<div class="card"><div class="field"><label>قراءة الساعة الرئيسية الحالية</label><div class="suffix"><input class="inp" type="number" inputmode="decimal" id="mr" placeholder="0"><em class="ul">' + unitLabel() + '</em></div></div>' +
        '<div class="field" style="margin:0"><label>سعر الكيلو واط (شيكل)</label><div class="suffix"><input class="inp" type="number" inputmode="decimal" id="pr" placeholder="مثال: 0.7"><em>₪ / ك.و</em></div></div></div>' +
        '<button class="btn btn-y" id="fin">ابدأ وأضف المشتركين</button></div></div>';
      bindUnitSeg(function () { Array.prototype.forEach.call(document.querySelectorAll('.ul'), function (e) { e.textContent = unitLabel(); }); });
      document.getElementById('fin').onclick = function () {
        var mr = document.getElementById('mr').value, pr = document.getElementById('pr').value;
        S.main.reading = mr ? fromU(mr) : 0; S.price = pr || ''; S.onboarded = true; save();
        go('subs'); setTimeout(function () { subForm(); }, 450);
      };
    }
  }
  function feat(e, t, d) { return '<div class="card sub-card"><div class="avatar" style="font-size:24px;background:rgba(255,214,10,.12)">' + e + '</div><div class="grow"><b>' + t + '</b><small>' + d + '</small></div></div>'; }
  function unitSeg() {
    return '<div class="seg" id="useg">' + UNITS.map(function (u) { return '<button data-u="' + u.v + '" class="' + (u.v === S.unit ? 'on' : '') + '">' + u.l + '</button>'; }).join('') + '</div>';
  }
  function bindUnitSeg(cb) {
    Array.prototype.forEach.call(document.querySelectorAll('#useg button'), function (b) {
      b.onclick = function () {
        S.unit = +b.getAttribute('data-u'); save(); vib(10);
        Array.prototype.forEach.call(document.querySelectorAll('#useg button'), function (x) { x.classList.toggle('on', x === b); });
        if (cb) cb();
      };
    });
  }

  // الرئيسية
  R.home = function () {
    var last = S.bills[S.bills.length - 1];
    var body = '<div class="hero"><div class="bg-bolt">' + BOLT_SVG + '</div><h2>صندوق الفائض</h2>' +
      '<div class="big" data-count="' + totalFund() + '" data-dec="2" data-suf=" ₪">0 ₪</div>' +
      '<div style="font-weight:700;opacity:.75">' + S.subs.length + ' مشترك • الوحدة ' + unitLabel() + '</div></div>' +
      '<div class="grid2">' +
      '<div class="stat" style="--ac:var(--c)"><span>الساعة الرئيسية</span><b>' + showU(S.main.reading) + '</b><span>' + unitLabel() + '</span></div>' +
      '<div class="stat" style="--ac:var(--g)"><span>عدد الفواتير</span><b data-count="' + S.bills.length + '">0</b><span>فاتورة محفوظة</span></div>' +
      '</div>' +
      '<button class="btn btn-y pulse" data-go="bill" style="margin-bottom:16px">' + ic('bolt', 'style="width:22px;height:22px"') + ' فاتورة جديدة</button>';
    if (last) {
      body += '<div class="title">آخر فاتورة</div><div class="card" id="lastb" style="cursor:pointer">' +
        '<div class="sumrow"><span>التاريخ</span><b>' + new Date(last.date).toLocaleDateString('ar-EG-u-nu-latn') + '</b></div>' +
        '<div class="sumrow"><span>مجموع الدفع</span><b style="color:var(--y)">' + money(last.totalPay) + '</b></div>' +
        '<div class="sumrow"><span>فاتورة الساعة الرئيسية</span><b>' + money(last.company) + '</b></div>' +
        '<div class="sumrow"><span>الفاقد</span><b>' + kwh(last.loss) + '</b></div></div>';
    }
    if (!S.subs.length) body += '<div class="empty"><div class="e">🔌</div>ابدأ بإضافة المشتركين<br><button class="btn btn-g btn-sm" data-go="subs" style="margin:14px auto 0">إضافة مشترك</button></div>';
    return shell('home', 'كهرب<span>تي</span> ⚡', 'أهلاً بك 👋', body, '<button class="icbtn" id="gear">' + ic('gear') + '</button>');
  };
  A.home = function () {
    document.getElementById('gear').onclick = function () { go('settings'); };
    var lb = document.getElementById('lastb'); if (lb) lb.onclick = function () { go('billView', S.bills.length - 1); };
  };

  // المشتركين
  R.subs = function () {
    var body = '<div class="chain">' +
      '<div class="node main card"><div class="sub-card"><div class="avatar main">' + ic('bolt', 'style="width:24px"') + '</div>' +
      '<div class="grow"><b>الساعة الرئيسية</b><small>القراءة: ' + showU(S.main.reading) + ' ' + unitLabel() + '</small></div>' +
      '<button class="icbtn" id="editMain">' + ic('edit') + '</button></div></div>' +
      S.subs.map(function (s, i) {
        return '<div class="node card"><div class="sub-card"><div class="avatar">' + initial(s.name) + '</div>' +
          '<div class="grow"><b>' + esc(s.name) + '</b><small>القراءة: ' + showU(s.reading) + ' ' + unitLabel() + '</small><br>' +
          '<span class="badge">' + ord(i) + '</span> <span class="badge g">صندوق ' + money(s.fund || 0) + '</span></div>' +
          '<button class="icbtn" data-edit="' + s.id + '">' + ic('edit') + '</button></div></div>';
      }).join('') + '</div>';
    if (!S.subs.length) body += '<div class="empty"><div class="e">👥</div>لا يوجد مشتركين بعد</div>';
    body += '<p style="color:var(--t2);font-size:13px;margin:6px 4px 14px;line-height:1.8">⚡ الكهرباء تمر من الساعة الرئيسية إلى المشترك الأول ثم الثاني ثم الثالث… سحب كل مشترك = فرق ساعته − فرق ساعة المشترك الذي يليه.</p>' +
      '<button class="btn btn-y" id="addSub">' + ic('plus', 'style="width:22px"') + ' إضافة مشترك</button>';
    return shell('subs', 'المشتركين', 'ترتيب السلسلة الكهربائية', body);
  };
  A.subs = function () {
    document.getElementById('addSub').onclick = function () { subForm(); };
    document.getElementById('editMain').onclick = function () {
      openModal('<h3>الساعة الرئيسية</h3><div class="field"><label>القراءة الحالية</label><div class="suffix"><input class="inp" type="number" inputmode="decimal" id="mv" value="' + toU(S.main.reading) + '"><em>' + unitLabel() + '</em></div></div>' +
        '<p style="color:var(--t2);font-size:13px;margin-bottom:14px">⚠️ عدّلها فقط لتصحيح خطأ، فالتطبيق يحدّثها تلقائياً بعد كل فاتورة.</p><button class="btn btn-y" id="mok">حفظ</button>',
        function (m) { m.querySelector('#mok').onclick = function () { var v = m.querySelector('#mv').value; if (v === '' || isNaN(v)) return toast('أدخل قراءة صحيحة'); S.main.reading = fromU(v); save(); toast('تم الحفظ ✓'); go('subs'); }; });
    };
    Array.prototype.forEach.call(document.querySelectorAll('[data-edit]'), function (b) { b.onclick = function () { subForm(b.getAttribute('data-edit')); }; });
  };
  function subForm(id) {
    var s = null, idx = S.subs.length;
    if (id) S.subs.forEach(function (x, i) { if (x.id === id) { s = x; idx = i; } });
    var count = s ? S.subs.length : S.subs.length + 1;
    var opts = ''; for (var i = 0; i < count; i++) opts += '<option value="' + i + '"' + (i === idx ? ' selected' : '') + '>المشترك ' + ord(i) + '</option>';
    openModal('<h3>' + (s ? 'تعديل مشترك' : 'مشترك جديد') + '</h3>' +
      '<div class="field"><label>الاسم</label><input class="inp" id="fn" value="' + esc(s ? s.name : '') + '" placeholder="اسم المشترك"></div>' +
      '<div class="field"><label>الترتيب في السلسلة</label><select class="inp" id="fo">' + opts + '</select></div>' +
      '<div class="field"><label>' + (s ? 'قراءة الساعة الحالية' : 'قراءة الساعة قبل السحب') + '</label><div class="suffix"><input class="inp" type="number" inputmode="decimal" id="fr" value="' + (s ? toU(s.reading) : '') + '" placeholder="0"><em>' + unitLabel() + '</em></div></div>' +
      '<button class="btn btn-y" id="fs">حفظ</button>' +
      (s ? '<button class="btn btn-r" id="fd" style="margin-top:10px">' + ic('trash', 'style="width:20px"') + ' حذف المشترك</button>' : ''),
      function (m) {
        if (!s) setTimeout(function () { m.querySelector('#fn').focus(); }, 350);
        m.querySelector('#fs').onclick = function () {
          var name = m.querySelector('#fn').value.trim(), r = m.querySelector('#fr').value, pos = +m.querySelector('#fo').value;
          if (!name) return toast('أدخل الاسم');
          if (r === '' || isNaN(r) || +r < 0) return toast('أدخل قراءة الساعة');
          if (s) { s.name = name; s.reading = fromU(r); S.subs.splice(idx, 1); }
          else s = { id: uid(), name: name, reading: fromU(r), fund: 0 };
          S.subs.splice(pos, 0, s); save(); vib(30); toast('تم الحفظ ✓'); go('subs');
        };
        var d = m.querySelector('#fd');
        if (d) d.onclick = function () {
          confirmBox('حذف ' + esc(s.name) + '؟', 'سيُحذف المشترك' + ((s.fund || 0) > 0 ? ' ورصيده في الصندوق (' + money(s.fund) + ')' : '') + '. الفواتير السابقة تبقى في السجل.', 'حذف', function () {
            S.subs.splice(idx, 1); save(); toast('تم الحذف'); go('subs');
          }, true);
        };
      });
  }

  // فاتورة جديدة
  var draft = null;
  R.bill = function () {
    if (!S.subs.length) return shell('bill', 'فاتورة جديدة', '', '<div class="empty"><div class="e">🔌</div>أضف المشتركين أولاً<br><button class="btn btn-y btn-sm" data-go="subs" style="margin:14px auto 0">المشتركين</button></div>');
    if (!draft) draft = { price: S.price || '', main: '', subs: {} };
    var body = '<div class="card"><div class="field"><label>سعر الكيلو واط</label><div class="suffix"><input class="inp" type="number" inputmode="decimal" id="bp" value="' + esc(draft.price) + '" placeholder="0.7"><em>₪ / ك.و</em></div></div>' +
      '<div class="field" style="margin:0"><label>القراءة الجديدة للساعة الرئيسية <span class="badge c">السابقة ' + showU(S.main.reading) + '</span></label><div class="suffix"><input class="inp" type="number" inputmode="decimal" id="bm" value="' + esc(draft.main) + '" placeholder="' + toU(S.main.reading) + '"><em>' + unitLabel() + '</em></div><div class="delta" id="dm"></div></div></div>' +
      '<div class="title">' + ic('users', 'style="width:18px"') + ' القراءات الجديدة للمشتركين</div>' +
      S.subs.map(function (s, i) {
        return '<div class="card"><div class="sub-card" style="margin-bottom:10px"><div class="avatar" style="width:38px;height:38px;font-size:16px">' + initial(s.name) + '</div><div class="grow"><b>' + esc(s.name) + '</b><small>' + ord(i) + ' • السابقة: ' + showU(s.reading) + '</small></div></div>' +
          '<div class="suffix"><input class="inp" type="number" inputmode="decimal" data-sid="' + s.id + '" value="' + esc(draft.subs[s.id] || '') + '" placeholder="' + toU(s.reading) + '"><em>' + unitLabel() + '</em></div><div class="delta" id="d_' + s.id + '"></div></div>';
      }).join('') +
      '<button class="btn btn-y pulse" id="calc">⚡ احسب الفاتورة</button>';
    return shell('bill', 'فاتورة جديدة', 'أدخل القراءات الجديدة', body);
  };
  A.bill = function () {
    if (!S.subs.length) return;
    function upd() {
      draft.price = document.getElementById('bp').value;
      draft.main = document.getElementById('bm').value;
      Array.prototype.forEach.call(document.querySelectorAll('[data-sid]'), function (i) { draft.subs[i.getAttribute('data-sid')] = i.value; });
      var dm = document.getElementById('dm');
      if (draft.main !== '') { var d = fromU(draft.main) - S.main.reading; dm.className = 'delta' + (d < 0 ? ' bad' : ''); dm.textContent = 'الفرق: ' + showU(d) + ' ' + unitLabel() + ' (' + kwh(d) + ')'; } else dm.textContent = '';
      var deltas = S.subs.map(function (s) { var v = draft.subs[s.id]; return v === '' || v == null ? null : fromU(v) - s.reading; });
      S.subs.forEach(function (s, i) {
        var el = document.getElementById('d_' + s.id), d = deltas[i];
        if (d == null) { el.textContent = ''; return; }
        var nx = i + 1 < S.subs.length ? deltas[i + 1] : 0;
        var txt = 'فرق الساعة: ' + showU(d);
        if (nx != null) { var c = d - nx; txt += ' • السحب الفعلي: ' + showU(c) + ' ' + unitLabel(); el.className = 'delta' + (c < 0 || d < 0 ? ' bad' : ''); }
        else el.className = 'delta' + (d < 0 ? ' bad' : '');
        el.textContent = txt;
      });
    }
    Array.prototype.forEach.call(document.querySelectorAll('.inp'), function (i) { i.addEventListener('input', upd); });
    upd();
    document.getElementById('calc').onclick = function () {
      upd();
      var price = parseFloat(draft.price);
      var mainNew = draft.main === '' ? NaN : fromU(draft.main);
      var subNew = {};
      S.subs.forEach(function (s) { var v = draft.subs[s.id]; subNew[s.id] = v === '' || v == null ? NaN : fromU(v); });
      var errs = [];
      if (isNaN(mainNew)) errs.push('أدخل قراءة الساعة الرئيسية');
      var res = errs.length ? { ok: false, errors: errs } : Calc.computeBill(S.subs, S.main.reading, mainNew, subNew, price);
      if (!res.ok) {
        vib(200);
        openModal('<h3>⚠️ تحقق من البيانات</h3>' + res.errors.map(function (e) { return '<div class="alert r">' + esc(e) + '</div>'; }).join('') + '<button class="btn btn-g" id="ok">حسناً</button>',
          function (m) { m.querySelector('#ok').onclick = function () { closeModal(); }; });
        return;
      }
      vib(40);
      res.date = Date.now(); res.unit = S.unit;
      go('result', res);
    };
  };

  // عرض النتيجة
  function billBody(b, saved) {
    var maxPay = 0; b.rows.forEach(function (r) { if (r.pay > maxPay) maxPay = r.pay; });
    var h = (b.warnings || []).map(function (w) { return '<div class="alert w">' + esc(w) + '</div>'; }).join('');
    h += '<div class="hero"><div class="bg-bolt">' + BOLT_SVG + '</div><h2>المجموع الكامل لجميع المشتركين</h2>' +
      '<div class="big" data-count="' + b.totalPay + '" data-suf=" ₪">0 ₪</div>' +
      '<div style="font-weight:700;opacity:.75">' + new Date(b.date).toLocaleString('ar-EG-u-nu-latn', { dateStyle: 'medium', timeStyle: 'short' }) + '</div></div>';
    h += '<div class="card">' +
      sr('سحب الساعة الرئيسية', kwh(b.mainDelta)) +
      sr('مجموع سحب المشتركين', kwh(b.subsTotal)) +
      sr('الفاقد', '<span style="color:var(--r)">' + kwh(b.loss) + ' = ' + money(b.lossCost) + '</span>') +
      sr('سعر الكيلو واط', money(b.price)) +
      sr('فاتورة الساعة الرئيسية', money(b.company)) +
      sr('غُطّي من صندوق الفائض', '<span style="color:var(--c)">' + money(b.fromFund) + '</span>') +
      sr('فاقد وُزّع على الدفعات', money(b.extraLoss)) +
      sr('أضيف للصندوق (جبر الكسور)', '<span style="color:var(--g)">+' + money(b.toFund) + '</span>') + '</div>';
    h += '<div class="title">' + ic('users', 'style="width:18px"') + ' المطلوب من كل مشترك</div>';
    h += b.rows.map(function (r, i) {
      return '<div class="res" style="animation-delay:' + (0.1 + i * 0.08) + 's"><div class="top"><div class="avatar">' + initial(r.name) + '</div>' +
        '<div class="grow"><b>' + esc(r.name) + '</b><small>' + num(r.ratio * 100, 1) + '% من السحب</small></div>' +
        '<div class="pay" data-count="' + r.pay + '" data-suf=" ₪">0 ₪</div></div>' +
        '<div class="kv">' +
        kv('القراءة', showU(r.old) + ' ← ' + showU(r.nw)) + kv('السحب', kwh(r.cons)) +
        kv('ثمن السحب', money(r.energyCost)) + kv('حصة الفاقد', money(r.lossShare)) +
        kv('من صندوقه', money(r.fromFund)) + kv('المبلغ الدقيق', money(r.exact)) +
        kv('للصندوق', '+' + money(r.toFund)) + kv('رصيد صندوقه', money(r.fundAfter)) +
        '</div><div class="bar"><i style="--w:' + (maxPay ? r.pay / maxPay * 100 : 0) + '%"></i></div></div>';
    }).join('');
    return h;
  }
  function sr(a, b) { return '<div class="sumrow"><span>' + a + '</span><b>' + b + '</b></div>'; }
  function kv(a, b) { return '<div><span>' + a + '</span><b>' + b + '</b></div>'; }
  function shareText(b) {
    var t = '⚡ فاتورة الكهرباء – ' + new Date(b.date).toLocaleDateString('ar-EG-u-nu-latn') + '\n';
    t += 'سعر الكيلو: ' + num(b.price, 3) + ' ₪\nالفاقد: ' + num(b.loss / 1000, 3) + ' ك.و\n\n';
    b.rows.forEach(function (r) { t += '• ' + r.name + ': ' + r.pay + ' ₪  (سحب ' + num(r.cons / 1000, 3) + ' ك.و)\n'; });
    t += '\nالمجموع: ' + b.totalPay + ' ₪\nفاتورة الساعة الرئيسية: ' + num(b.company, 2) + ' ₪';
    return t;
  }
  function doShare(b) {
    var t = shareText(b);
    if (window.Android && Android.share) Android.share(t);
    else if (navigator.share) navigator.share({ text: t });
    else { navigator.clipboard && navigator.clipboard.writeText(t); toast('تم النسخ'); }
  }

  R.result = function (b) {
    return shell('bill', 'نتيجة الفاتورة', 'راجع ثم احفظ', billBody(b) +
      '<div class="row" style="margin-top:6px"><button class="btn btn-y" id="sv">💾 حفظ الفاتورة</button><button class="btn btn-g" id="sh" style="flex:.4">' + ic('share', 'style="width:20px"') + '</button></div>' +
      '<button class="btn btn-g" id="bk" style="margin-top:10px">' + ic('back', 'style="width:20px"') + ' تعديل القراءات</button>');
  };
  A.result = function (b) {
    document.getElementById('sh').onclick = function () { doShare(b); };
    document.getElementById('bk').onclick = function () { go('bill'); };
    document.getElementById('sv').onclick = function () {
      // تطبيق الفاتورة: حفظ القراءات الجديدة وتحديث الصندوق
      b.rows.forEach(function (r) { S.subs.forEach(function (s) { if (s.id === r.id) { s.reading = r.nw; s.fund = r.fundAfter; } }); });
      S.main.reading = b.mainNew; S.price = String(b.price);
      b.id = uid(); S.bills.push(b); save(); draft = null; vib(60);
      celebrate(); toast('تم حفظ الفاتورة ✓');
      go('billView', S.bills.length - 1);
    };
  };
  function celebrate() {
    for (var i = 0; i < 26; i++) {
      var s = document.createElement('i'); s.className = 'spark';
      s.style.cssText = 'position:fixed;z-index:90;left:' + (Math.random() * 100) + '%;bottom:0;animation-duration:' + (1 + Math.random() * 1.5) + 's;animation-delay:' + (Math.random() * .4) + 's;width:6px;height:6px;background:' + ['#FFD60A', '#FF8A00', '#00E5FF', '#2BFF88'][i % 4];
      document.body.appendChild(s); (function (x) { setTimeout(function () { x.remove(); }, 3200); })(s);
    }
  }

  R.billView = function (i) {
    var b = S.bills[i];
    var isLast = i === S.bills.length - 1;
    return shell('history', 'فاتورة #' + (i + 1), '', billBody(b) +
      '<button class="btn btn-y" id="sh">' + ic('share', 'style="width:20px"') + ' مشاركة النتيجة</button>' +
      (isLast ? '<button class="btn btn-r" id="undo" style="margin-top:10px">↩️ التراجع عن هذه الفاتورة</button>' : ''));
  };
  A.billView = function (i) {
    var b = S.bills[i];
    document.getElementById('sh').onclick = function () { doShare(b); };
    var u = document.getElementById('undo');
    if (u) u.onclick = function () {
      confirmBox('التراجع عن الفاتورة؟', 'ستعود قراءات الساعات وأرصدة الصندوق كما كانت قبل هذه الفاتورة، وتُحذف من السجل.', 'تراجع', function () {
        b.rows.forEach(function (r) { S.subs.forEach(function (s) { if (s.id === r.id) { s.reading = r.old; s.fund = Calc.r4((s.fund || 0) - r.fundAfter + r.fundBefore); } }); });
        S.main.reading = b.mainOld; S.bills.pop(); save(); toast('تم التراجع'); go('history');
      }, true);
    };
  };

  // الصندوق
  R.fund = function () {
    var tf = totalFund(), mx = 0; S.subs.forEach(function (s) { if (Math.abs(s.fund || 0) > mx) mx = Math.abs(s.fund || 0); });
    var body = '<div class="card fundbig"><div class="coin">🪙</div><b data-count="' + tf + '" data-dec="2" data-suf=" ₪">0 ₪</b><span style="color:var(--t2)">إجمالي صندوق الفائض</span></div>' +
      '<p style="color:var(--t2);font-size:13px;margin:0 4px 14px;line-height:1.8">الصندوق مقسم على المشتركين: كسور جبر الدفع تُضاف لرصيد كل مشترك، وعند وجود فاقد تُخصم حصته من رصيده أولاً، وما لا يكفي يُضاف إلى دفعته.</p>' +
      '<div class="title">' + ic('coins', 'style="width:18px"') + ' أرصدة المشتركين</div>' +
      S.subs.map(function (s) {
        return '<div class="card"><div class="sub-card"><div class="avatar">' + initial(s.name) + '</div><div class="grow"><b>' + esc(s.name) + '</b>' +
          '<small>' + (tf > 0 ? num((s.fund || 0) / tf * 100, 1) + '% من الصندوق' : '') + '</small></div>' +
          '<b style="color:var(--g);font-size:18px">' + money(s.fund || 0) + '</b>' +
          '<button class="icbtn" data-adj="' + s.id + '">' + ic('edit') + '</button></div>' +
          '<div class="bar"><i style="--w:' + (mx ? Math.max(0, (s.fund || 0)) / mx * 100 : 0) + '%;background:linear-gradient(90deg,#00b36b,var(--g))"></i></div></div>';
      }).join('');
    if (!S.subs.length) body += '<div class="empty">لا يوجد مشتركين</div>';
    return shell('fund', 'صندوق الفائض', 'محفوظ لكل مشترك', body);
  };
  A.fund = function () {
    Array.prototype.forEach.call(document.querySelectorAll('[data-adj]'), function (b) {
      b.onclick = function () {
        var s = S.subs.filter(function (x) { return x.id === b.getAttribute('data-adj'); })[0];
        openModal('<h3>تعديل رصيد ' + esc(s.name) + '</h3><p style="color:var(--t2);margin-bottom:12px">الرصيد الحالي: ' + money(s.fund || 0) + '</p>' +
          '<div class="field"><label>المبلغ (موجب للإضافة، سالب للسحب)</label><div class="suffix"><input class="inp" type="number" inputmode="decimal" id="am" placeholder="مثال: -5"><em>₪</em></div></div>' +
          '<button class="btn btn-y" id="aok">تطبيق</button>',
          function (m) {
            m.querySelector('#aok').onclick = function () {
              var v = parseFloat(m.querySelector('#am').value); if (isNaN(v) || !v) return toast('أدخل مبلغاً');
              s.fund = Calc.r4((s.fund || 0) + v); S.fundLog.push({ date: Date.now(), id: s.id, name: s.name, amount: v }); save(); toast('تم ✓'); go('fund');
            };
          });
      };
    });
  };

  // السجل
  R.history = function () {
    var body = S.bills.length ? S.bills.map(function (b, i) { return i; }).reverse().map(function (i) {
      var b = S.bills[i];
      return '<div class="card sub-card" data-bill="' + i + '" style="cursor:pointer"><div class="avatar" style="font-size:16px">#' + (i + 1) + '</div>' +
        '<div class="grow"><b>' + new Date(b.date).toLocaleDateString('ar-EG-u-nu-latn', { dateStyle: 'medium' }) + '</b><small>' + b.rows.length + ' مشترك • فاقد ' + kwh(b.loss) + '</small></div>' +
        '<b style="color:var(--y);font-size:18px">' + money(b.totalPay) + '</b></div>';
    }).join('') : '<div class="empty"><div class="e">🧾</div>لا يوجد فواتير بعد</div>';
    return shell('history', 'سجل الفواتير', S.bills.length + ' فاتورة', body);
  };
  A.history = function () {
    Array.prototype.forEach.call(document.querySelectorAll('[data-bill]'), function (c) { c.onclick = function () { go('billView', +c.getAttribute('data-bill')); }; });
  };

  // الإعدادات
  R.settings = function () {
    var body = '<div class="card"><div class="field" style="margin:0"><label>وحدة القراءة والسحب</label>' + unitSeg() +
      '<p style="color:var(--t2);font-size:12px;margin-top:10px">القراءات المحفوظة لا تتأثر، فقط طريقة الإدخال والعرض.</p></div></div>' +
      '<div class="card"><div class="field" style="margin:0"><label>سعر الكيلو واط الافتراضي</label><div class="row"><div class="suffix"><input class="inp" type="number" inputmode="decimal" id="sp" value="' + esc(S.price) + '"><em>₪</em></div><button class="btn btn-y btn-sm" id="spok" style="flex:none">حفظ</button></div></div></div>' +
      '<div class="card"><div class="title" style="margin-top:0">' + ic('lock', 'style="width:18px"') + ' كلمة السر</div>' +
      (S.pin ? '<div class="row"><button class="btn btn-g btn-sm" id="pch">تغيير</button><button class="btn btn-r btn-sm" id="prm">إزالة</button></div>'
        : '<button class="btn btn-g" id="pch">تفعيل كلمة سر</button>') + '</div>' +
      '<div class="card"><div class="title" style="margin-top:0">💾 النسخ الاحتياطي</div>' +
      '<div class="row"><button class="btn btn-c btn-sm" id="exp">تصدير</button><button class="btn btn-g btn-sm" id="imp">استيراد</button></div></div>' +
      '<button class="btn btn-r" id="rst">حذف جميع البيانات</button>' +
      '<p style="text-align:center;color:var(--t2);font-size:12px;margin-top:18px">كهربتي v1.0 ⚡</p>';
    return shell('home', 'الإعدادات', '', body, '<button class="icbtn" data-go="home">' + ic('back') + '</button>');
  };
  A.settings = function () {
    bindUnitSeg(function () { toast('الوحدة: ' + unitLabel()); });
    document.getElementById('spok').onclick = function () { S.price = document.getElementById('sp').value; save(); toast('تم الحفظ ✓'); };
    document.getElementById('pch').onclick = function () {
      setPinFlow(function (p) { S.pin = p; save(); toast('تم حفظ كلمة السر ✓'); go('settings'); }, function () { go('settings'); });
    };
    var prm = document.getElementById('prm');
    if (prm) prm.onclick = function () {
      pinScreen({ title: 'أدخل كلمة السر الحالية', cancel: function () { go('settings'); }, done: function (c) { if (c !== S.pin) return false; S.pin = null; save(); toast('أزيلت كلمة السر'); go('settings'); return true; } });
    };
    document.getElementById('exp').onclick = function () {
      var data = JSON.stringify(S);
      openModal('<h3>تصدير البيانات</h3><p style="color:var(--t2);margin-bottom:10px">احفظ هذا النص في مكان آمن (أو شاركه لنفسك).</p><textarea class="inp" readonly id="ex">' + esc(data) + '</textarea>' +
        '<div class="row" style="margin-top:12px"><button class="btn btn-y" id="esh">مشاركة</button><button class="btn btn-g" id="ecp">نسخ</button></div>',
        function (m) {
          m.querySelector('#esh').onclick = function () { if (window.Android) Android.share(data); };
          m.querySelector('#ecp').onclick = function () { var t = m.querySelector('#ex'); t.select(); document.execCommand('copy'); toast('تم النسخ ✓'); };
        });
    };
    document.getElementById('imp').onclick = function () {
      openModal('<h3>استيراد البيانات</h3><p style="color:var(--t2);margin-bottom:10px">الصق نص النسخة الاحتياطية. ستُستبدل البيانات الحالية.</p><textarea class="inp" id="im"></textarea><button class="btn btn-y" id="iok" style="margin-top:12px">استيراد</button>',
        function (m) {
          m.querySelector('#iok').onclick = function () {
            try { var d = JSON.parse(m.querySelector('#im').value); if (!d || !Array.isArray(d.subs)) throw 0; S = Object.assign(def(), d); save(); toast('تم الاستيراد ✓'); go('home'); }
            catch (e) { toast('النص غير صالح'); }
          };
        });
    };
    document.getElementById('rst').onclick = function () {
      confirmBox('حذف كل البيانات؟', 'سيتم حذف المشتركين والفواتير والصندوق نهائياً.', 'حذف الكل', function () {
        localStorage.removeItem(KEY); S = def(); draft = null; onboard(1);
      }, true);
    };
  };

  splash();
})();
