// منطق الحساب — مستقل عن الواجهة حتى يمكن اختباره
var r2 = function (x) { return Math.round((x + Number.EPSILON) * 100) / 100; };

/**
 * input: { price, mainKwh, rounding (0 | 0.5 | 1 ...), people: [{id, name, kwh, fund, arrears}] }
 * - الفاقد = استهلاك الساعة الرئيسية - مجموع الساعات الفرعية
 * - يوزع الفاقد حسب نسبة سحب كل مشترك، ويُخصم أولاً من رصيد المشترك في صندوق الفائض
 * - إن كان مجموع الفرعية أكبر من الرئيسية فالفرق فائض يُضاف لصندوق كل مشترك حسب نسبة سحبه
 * - فرق التقريب يضاف لصندوق المشترك نفسه
 */
function calcBill(input) {
  var price = +input.price || 0, main = +input.mainKwh || 0, rnd = +input.rounding || 0;
  var people = input.people || [], n = people.length;
  var S = people.reduce(function (a, p) { return a + (+p.kwh || 0); }, 0);
  var L = main - S;
  var rows = people.map(function (p) {
    var kwh = +p.kwh || 0, fund = +p.fund || 0, arrears = +p.arrears || 0;
    var w = S > 0 ? kwh / S : (n ? 1 / n : 0);
    var base = r2(kwh * price);
    var lossKwh = L > 0 ? L * w : 0;
    var lossCost = r2(lossKwh * price);
    var fromFund = r2(Math.min(Math.max(fund, 0), lossCost));
    var surplusAdd = L < 0 ? r2(-L * price * w) : 0;
    var pre = r2(base + lossCost - fromFund + arrears);
    var due = rnd > 0 ? r2(Math.ceil(r2(pre / rnd) - 1e-9) * rnd) : pre;
    if (due < 0) due = 0;
    var roundAdd = r2(due - pre);
    return {
      id: p.id, name: p.name, kwh: kwh, weight: w, base: base,
      lossKwh: lossKwh, lossCost: lossCost, fromFund: fromFund,
      remainingLoss: r2(lossCost - fromFund), surplusAdd: surplusAdd,
      arrears: arrears, roundAdd: roundAdd, due: due,
      fundBefore: fund, fundAfter: r2(fund - fromFund + surplusAdd + roundAdd)
    };
  });
  var sum = function (k) { return r2(rows.reduce(function (a, r) { return a + r[k]; }, 0)); };
  return {
    price: price, mainKwh: main, subKwh: S, lossKwh: L, rounding: rnd,
    lossPct: main > 0 ? (L / main) * 100 : 0,
    mainBill: r2(main * price), rows: rows,
    totals: {
      base: sum('base'), lossCost: sum('lossCost'), fromFund: sum('fromFund'),
      surplusAdd: sum('surplusAdd'), roundAdd: sum('roundAdd'),
      arrears: sum('arrears'), due: sum('due'),
      fundBefore: sum('fundBefore'), fundAfter: sum('fundAfter')
    }
  };
}
if (typeof module !== 'undefined') module.exports = { calcBill: calcBill, r2: r2 };
