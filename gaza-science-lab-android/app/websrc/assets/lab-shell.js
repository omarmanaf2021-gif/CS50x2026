/* شريط موحّد أعلى كل تجربة – المختبر التفاعلي غزة */
(function () {
  var me = document.currentScript;
  var unit = (me && me.dataset.unit) || 'body';
  var lesson = (me && me.dataset.lesson) || '';
  var root = (me && me.dataset.root) || '../../';
  var crumb = (me && me.dataset.crumb) || 'الصف السادس • العلوم • الفصل الثاني';
  var back = (me && me.dataset.back) || 'grade-6-s2.html';
  var book = (me && me.dataset.book) || 'العلوم والحياة ٦ – وحدات متمازجة';
  var U = {
    body:     { name: 'وحدة أجهزة جسم الإنسان', c1: '#9d0208', c2: '#e5383b', ico: '❤️' },
    plants:   { name: 'وحدة النبات',            c1: '#1b5e20', c2: '#43a047', ico: '🌱' },
    circuits: { name: 'وحدة الكهرباء والدارات',  c1: '#1e3a8a', c2: '#3b82f6', ico: '⚡' },
    living: { name: 'خصائص الكائنات الحية', c1: '#1b5e20', c2: '#43a047', ico: '🌿' },
    motion: { name: 'الحركة والقوى', c1: '#c2410c', c2: '#f97316', ico: '🚀' },
    air: { name: 'الغلاف الجوي والضغط الجوي', c1: '#0369a1', c2: '#38bdf8', ico: '🌤️' },
    matter: { name: 'الذرة والعناصر والتفاعلات', c1: '#6d28d9', c2: '#a78bfa', ico: '⚛️' },
    density: { name: 'الكثافة والضغط', c1: '#0e7490', c2: '#22d3ee', ico: '🧊' },
    solutions: { name: 'المحاليل', c1: '#be185d', c2: '#f472b6', ico: '🧪' },
    nerves: { name: 'الجهاز العصبي والغدد الصماء', c1: '#9d0208', c2: '#e5383b', ico: '🧠' },
    heat: { name: 'الحرارة', c1: '#b45309', c2: '#f59e0b', ico: '🔥' },
    g5u1: { name: 'الوحدة الأولى', c1: '#5b21b6', c2: '#8b5cf6', ico: '🔬' },
    g5u2: { name: 'الوحدة الثانية', c1: '#b45309', c2: '#f59e0b', ico: '🔋' },
    g5u3: { name: 'الوحدة الثالثة', c1: '#9d0208', c2: '#e5383b', ico: '🦴' },
    g5u4: { name: 'الوحدة الرابعة', c1: '#0369a1', c2: '#38bdf8', ico: '⚡' },
    g9u1: { name: 'الوحدة المتمازجة الأولى', c1: '#9d0208', c2: '#e5383b', ico: '🫀' },
    g9u2: { name: 'الوحدة المتمازجة الثانية', c1: '#1e3a8a', c2: '#3b82f6', ico: '⚡' },
    g9u3: { name: 'الوحدة المتمازجة الثالثة', c1: '#6d28d9', c2: '#a78bfa', ico: '⚗️' },
    g9u4: { name: 'الوحدة المتمازجة الرابعة', c1: '#166534', c2: '#22c55e', ico: '🌻' }
  }[unit];

  var css = '' +
    '.gsl-bar{position:relative;z-index:60;display:flex;align-items:center;gap:10px;flex-wrap:wrap;padding:8px 12px;' +
    'background:linear-gradient(90deg,' + U.c1 + ',' + U.c2 + ');color:#fff;font-family:"Tajawal","Cairo",Tahoma,Arial,sans-serif;' +
    'box-shadow:0 2px 10px #0003;direction:rtl}' +
    '.gsl-bar a{color:#fff;text-decoration:none}' +
    '.gsl-brand{display:flex;align-items:center;gap:8px;font-weight:800;font-size:15px;white-space:nowrap}' +
    '.gsl-logo{width:30px;height:30px;border-radius:9px;box-shadow:0 0 0 2px #ffffff40;display:block}' +
    '@keyframes gslSpin{0%,100%{transform:rotate(0)}50%{transform:rotate(-12deg) scale(1.08)}}' +
    '.gsl-crumb{flex:1 1 auto;font-size:12.5px;opacity:.95;line-height:1.5;min-width:160px}' +
    '.gsl-crumb b{font-weight:800}' +
    '.gsl-back{background:#ffffff26;border:1px solid #ffffff55;border-radius:999px;padding:5px 14px;font-weight:700;font-size:13px;transition:.2s;white-space:nowrap}' +
    '.gsl-back:hover{background:#fff;color:' + U.c1 + '!important}' +
    'body{animation:gslIn .35s ease backwards}' +
    '@keyframes gslIn{from{opacity:0}to{opacity:1}}' +
    '.gsl-foot{text-align:center;font:600 12px "Tajawal",Tahoma,Arial,sans-serif;padding:14px;color:#fff;background:linear-gradient(90deg,' + U.c1 + ',' + U.c2 + ')}' +
    '.gsl-foot a{color:#fff}' +
    '@media(max-width:600px){.gsl-bar{gap:6px 8px;padding:7px 10px}.gsl-brand{font-size:14px}.gsl-logo{width:26px;height:26px;font-size:15px}' +
    '.gsl-back{padding:4px 11px;font-size:12.5px;margin-inline-start:auto}' +
    '.gsl-crumb{order:3;flex:1 1 100%;font-size:11.5px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;min-width:0}.gsl-crumb .gsl-long{display:none}}';
  var st = document.createElement('style'); st.textContent = css; document.head.appendChild(st);

  var bar = document.createElement('div');
  bar.className = 'gsl-bar';
  bar.innerHTML =
    '<a class="gsl-brand" href="' + root + 'index.html"><img class="gsl-logo" src="' + root + 'assets/logo.svg" alt="" width="30" height="30">المختبر التفاعلي غزة</a>' +
    '<div class="gsl-crumb"><span class="gsl-long">' + crumb + ' • </span><b>' + U.ico + ' ' + U.name + '</b>' + (lesson ? ' • ' + lesson : '') + '</div>' +
    '<a class="gsl-back" href="' + root + back + '#' + unit + '">↩ قائمة التجارب</a>';
  document.body.insertBefore(bar, document.body.firstChild);

  var ft = document.createElement('div');
  ft.className = 'gsl-foot';
  ft.innerHTML = '🧪 المختبر التفاعلي غزة — تجارب تفاعلية وفق الرزمة التعليمية «' + book + '» • <a href="' + root + 'index.html">الصفحة الرئيسة</a>';
  document.body.appendChild(ft);
})();
