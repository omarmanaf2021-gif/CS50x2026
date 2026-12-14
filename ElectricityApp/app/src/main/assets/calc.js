/* منطق الحساب – دالة نقية قابلة للاختبار */
(function (root) {
  var EPS = 1e-9;
  function r4(x) { return Math.round(x * 10000) / 10000; }

  /**
   * subs: مصفوفة مرتبة حسب السلسلة [{id,name,reading(Wh),fund(₪)}]
   * subNew: {id: قراءة جديدة بالواط ساعة}
   * price: سعر الكيلو واط بالشيكل
   * سحب كل مشترك = فرق ساعته − فرق ساعة المشترك الذي يليه (الأخير = فرق ساعته)
   */
  function computeBill(subs, subNew, price) {
    var errors = [];
    var n = subs.length;
    if (!n) errors.push('لا يوجد مشتركين');
    if (!(price > 0)) errors.push('أدخل سعر الكيلو واط');

    var rows = subs.map(function (s) {
      var nw = subNew[s.id];
      var d = nw - s.reading;
      if (!(nw >= 0) || isNaN(d)) errors.push('أدخل قراءة ' + s.name);
      else if (d < 0) errors.push('قراءة ' + s.name + ' الجديدة أقل من القديمة');
      return { id: s.id, name: s.name, old: s.reading, nw: nw, delta: d, fundBefore: s.fund || 0 };
    });
    for (var i = 0; i < n; i++) {
      var next = i + 1 < n ? rows[i + 1].delta : 0;
      rows[i].cons = rows[i].delta - next;
      if (rows[i].cons < 0 && !errors.length)
        errors.push('سحب ' + rows[i].name + ' سالب: فرق ساعته أقل من فرق ساعة ' + rows[i + 1].name);
    }
    if (errors.length) return { ok: false, errors: errors };

    var total = rows[0].delta;   // ساعة المشترك الأول تقيس السلسلة كلها
    var totalPay = 0, totalToFund = 0, totalExact = 0;
    rows.forEach(function (r) {
      r.ratio = total > 0 ? r.cons / total : 0;
      r.exact = r.cons / 1000 * price;
      r.pay = r.exact > EPS ? Math.ceil(r4(r.exact) - EPS) : 0;   // جبر الكسر لأعلى شيكل
      r.toFund = r.pay - r.exact;
      r.fundAfter = r4(r.fundBefore + r.toFund);
      totalPay += r.pay; totalToFund += r.toFund; totalExact += r.exact;
    });
    return { ok: true, rows: rows, price: price, total: total, exactTotal: totalExact, totalPay: totalPay, toFund: totalToFund };
  }

  var api = { computeBill: computeBill, r4: r4 };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.Calc = api;
})(this);
