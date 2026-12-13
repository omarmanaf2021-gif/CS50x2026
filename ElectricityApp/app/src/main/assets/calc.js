/* منطق الحساب – دالة نقية قابلة للاختبار */
(function (root) {
  var EPS = 1e-9;
  function r4(x) { return Math.round(x * 10000) / 10000; }

  /**
   * subs: مصفوفة مرتبة حسب السلسلة [{id,name,reading(Wh),fund(₪)}]
   * mainOld/mainNew: قراءة الساعة الرئيسية بالواط ساعة
   * subNew: {id: قراءة جديدة بالواط ساعة}
   * price: سعر الكيلو واط بالشيكل
   */
  function computeBill(subs, mainOld, mainNew, subNew, price) {
    var errors = [], warnings = [];
    var n = subs.length;
    if (!n) errors.push('لا يوجد مشتركين');
    if (!(price > 0)) errors.push('أدخل سعر الكيلو واط');
    var mainDelta = mainNew - mainOld;
    if (mainDelta < 0) errors.push('قراءة الساعة الرئيسية الجديدة أقل من القديمة');

    var rows = subs.map(function (s) {
      var nw = subNew[s.id];
      var d = nw - s.reading;
      if (!(nw >= 0) || isNaN(d)) errors.push('أدخل قراءة ' + s.name);
      else if (d < 0) errors.push('قراءة ' + s.name + ' الجديدة أقل من القديمة');
      return { id: s.id, name: s.name, old: s.reading, nw: nw, delta: d, fundBefore: s.fund || 0 };
    });
    // السحب الفعلي = فرق ساعته − فرق الساعة التي تليه
    for (var i = 0; i < n; i++) {
      var next = i + 1 < n ? rows[i + 1].delta : 0;
      rows[i].cons = rows[i].delta - next;
      if (rows[i].cons < 0 && !errors.length)
        errors.push('سحب ' + rows[i].name + ' سالب: فرق ساعته أقل من فرق ساعة ' + rows[i + 1].name);
    }
    if (errors.length) return { ok: false, errors: errors };

    var subsTotal = rows[0].delta;               // ساعة المشترك الأول تقيس الجميع
    var loss = mainDelta - subsTotal;            // الفاقد بالواط ساعة
    if (loss < 0) { warnings.push('مجموع الساعات الفرعية أكبر من الرئيسية – اعتُبر الفاقد صفراً'); loss = 0; }
    var lossCost = loss / 1000 * price;
    var sumCons = 0; rows.forEach(function (r) { sumCons += r.cons; });

    var totalPay = 0, totalFromFund = 0, totalToFund = 0, totalExtra = 0;
    rows.forEach(function (r) {
      r.ratio = sumCons > 0 ? r.cons / sumCons : 1 / n;
      r.energyCost = r.cons / 1000 * price;
      r.lossShare = lossCost * r.ratio;
      r.fromFund = Math.min(Math.max(r.fundBefore, 0), r.lossShare);
      r.extraLoss = r.lossShare - r.fromFund;
      r.exact = r.energyCost + r.extraLoss;
      r.pay = r.exact > EPS ? Math.ceil(r4(r.exact) - EPS) : 0;   // جبر الكسر لأعلى شيكل
      r.toFund = r.pay - r.exact;
      r.fundAfter = r4(r.fundBefore - r.fromFund + r.toFund);
      totalPay += r.pay; totalFromFund += r.fromFund; totalToFund += r.toFund; totalExtra += r.extraLoss;
    });
    var company = mainDelta / 1000 * price;
    return {
      ok: true, warnings: warnings, rows: rows, price: price,
      mainOld: mainOld, mainNew: mainNew, mainDelta: mainDelta,
      subsTotal: subsTotal, loss: loss, lossCost: lossCost,
      company: company, totalPay: totalPay,
      fromFund: totalFromFund, toFund: totalToFund, extraLoss: totalExtra,
      surplus: totalPay - company
    };
  }

  var api = { computeBill: computeBill, r4: r4 };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.Calc = api;
})(this);
