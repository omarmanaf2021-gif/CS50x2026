package com.home.routerguard

/** طلب فصل جهاز أو إرجاعه، يُنفَّذ في صفحة الراوتر. */
data class CutJob(val mac: String, val name: String, val restore: Boolean)

/** ما تراه المساعدة في صفحة الراوتر المفتوحة الآن. */
data class CutView(
    val login: Boolean = false, val blockPage: Boolean = false, val mode: String = "",
    val listed: Boolean = false, val field: Boolean = false, val guardedPicked: Boolean = false,
)

/**
 * يساعد داخل صفحة الراوتر ولا يحفظ شيئاً: ينتقل بين القوائم ويعبّئ الماك ويظلّل السطر،
 * أما زر الحظر أو الحفظ فيضغطه المستخدم. صفحات TP-Link تختلف بين الموديلات، وحفظٌ خاطئ قد يفصل البيت كله.
 * الجافاسكربت هنا ES5 عمداً: متصفح أندرويد 5 لا يعرف ما بعده.
 */
object CutJs {
    private const val LIB = """
        function each(l, f) { Array.prototype.forEach.call(l, f); }
        function docs(d, out) {
            out.push(d);
            each(d.querySelectorAll('iframe,frame'), function (f) { try { if (f.contentDocument) docs(f.contentDocument, out); } catch (e) {} });
            return out;
        }
        var all = docs(document, []);
        function find(sel) { var r = []; all.forEach(function (d) { each(d.querySelectorAll(sel), function (e) { r.push(e); }); }); return r; }
        function shown(e) { var b = e.getBoundingClientRect(); return b.width > 0 && b.height > 0 && e.ownerDocument.defaultView.getComputedStyle(e).visibility !== 'hidden'; }
        function str(e) { return (e.innerText || e.value || e.title || '').replace(/\s+/g, ' ').trim(); }
        function hex(s) { return (s || '').toUpperCase().replace(/[^0-9A-F]/g, ''); }
        function has(e, mac) {
            var m = (e.textContent || '').match(/([0-9a-f]{2}[:-]){5}[0-9a-f]{2}/ig) || [];
            each(e.querySelectorAll('input'), function (i) { if (i.type === 'text') m.push(i.value); });
            return m.some(function (x) { return hex(x) === mac; });
        }
        function row(mac) {
            var best = null;
            find('tr,li,[class*=row],[class*=item]').forEach(function (e) { if (shown(e) && has(e, mac) && (!best || best.contains(e))) best = e; });
            return best;
        }
        function near(i) {
            var l = i.id && i.ownerDocument.querySelector('label[for="' + i.id + '"]'), p = i.parentNode, t = '';
            if (l) return str(l);
            for (var q = p; q && q.tagName; q = q.parentNode) if (q.tagName === 'LABEL') return str(q);
            for (var n = i.nextSibling; n && n.tagName !== 'INPUT' && !(n.querySelector && n.querySelector('input')); n = n.nextSibling) t += n.textContent || '';
            return t.trim() || (p.querySelectorAll('input').length === 1 ? str(p) : '');
        }
        var WHITE = /white|allow|بيضاء|سماح/i, BLACK = /black|deny|سوداء|منع|حظر/i;
        function mode() {
            var r = '';
            find('input[type=radio]').forEach(function (i) {
                if (!i.checked || !shown(i.parentNode)) return;
                var t = near(i) + ' ' + i.value;
                if (WHITE.test(t)) r = 'white'; else if (BLACK.test(t)) r = r || 'black';
            });
            find('select').forEach(function (s) {
                var o = s.options[s.selectedIndex], t = o ? o.text : '';
                if (!shown(s) || !/list|قائمة/i.test(t)) return;
                if (WHITE.test(t)) r = 'white'; else if (BLACK.test(t)) r = r || 'black';
            });
            return r;
        }
        function fields() {
            return find('input').filter(function (i) {
                if (!shown(i) || i.disabled || i.readOnly || !/^(text|)$/.test(i.getAttribute('type') || '')) return false;
                var tr = i; while (tr && tr.tagName !== 'TR' && tr.tagName !== 'LI') tr = tr.parentNode;
                return /mac/i.test(i.name + ' ' + i.id + ' ' + i.placeholder + ' ' + near(i) + ' ' + (tr && tr.querySelectorAll('input').length < 8 ? str(tr) : ''));
            });
        }
        function blockPage() {
            return all.some(function (d) { return d.body && /black ?list|white ?list|deny list|allow list|(deny|allow) the stations|القائمة السوداء|القائمة البيضاء|قائمة سوداء/i.test(d.body.innerText); }) || (mode() !== '' && fields().length > 0);
        }
        function picked(r) {
            if (r.querySelector('input:checked')) return true;
            var hit = /(^|[\s_-])(checked|selected)(${'$'}|[\s_-])/, y = hit.test(r.className);
            each(r.querySelectorAll('*'), function (e) { if (typeof e.className === 'string' && hit.test(e.className)) y = true; });
            return y;
        }
        function glow(e) { e.style.outline = '4px solid #F2A900'; e.style.outlineOffset = '-2px'; e.scrollIntoView(); }
    """

    private fun hex(mac: String) = mac.replace(":", "")

    fun probe(mac: String, guarded: Collection<String>) = """(function () { $LIB
        var login = find('input[type=password]').some(shown), page = !login && blockPage();
        return JSON.stringify({
            login: login, page: page, mode: page ? mode() : '', listed: page && !!row('${hex(mac)}'), field: page && fields().length > 0,
            guarded: page && [${guarded.joinToString(",") { "'${hex(it)}'" }}].some(function (m) { var r = row(m); return r && picked(r); })
        });
    })()"""

    /** يضغط بند القائمة التالي المؤدي إلى صفحة الحظر، ويعيد اسمه. tried: ما ضغطناه قبلاً. */
    fun next(tried: Collection<String>) = """(function () { $LIB
        var tried = [${tried.joinToString(",") { "'$it'" }}];
        var links = find('a,li,span,div,button,td').filter(function (e) { return shown(e) && str(e).length < 40; });
        function pick(re) { var r = links.filter(function (e) { return re.test(str(e)); }); return r.length ? r[r.length - 1] : null; }
        var menu = {
            mac: /^[\s\-•]*(wireless )?mac (address )?filter(ing)?${'$'}|^(تصفية|فلترة) .*mac/i, access: /^[\s\-•]*(access control|التحكم (بالوصول|في الوصول))${'$'}/i,
            advanced: /^(advanced|متقدم|الإعدادات المتقدمة)${'$'}/i, security: /^[\s\-•]*(security|الأمان|الحماية)${'$'}/i, wireless: /^[\s\-•]*(wireless|لاسلكي|اللاسلكي)${'$'}/i
        };
        // الواجهة القديمة بلا تبويب "Advanced": تصفية الماك تحت Wireless أبسط من قواعد Access Control
        var order = pick(menu.advanced) ? ['mac', 'access', 'advanced', 'security', 'wireless'] : ['mac', 'wireless', 'access', 'security'];
        for (var i = 0; i < order.length; i++) if (tried.indexOf(order[i]) < 0) {
            var e = pick(menu[order[i]]);
            if (e) { e.click(); return order[i]; }
        }
        return '';
    })()"""

    /** يظلّل سطر الجهاز، أو يعبّئ خانة الماك، أو يدلّ على زر الإضافة. */
    fun help(mac: String, restore: Boolean) = """(function () { $LIB
        function put(i, v) {
            var set = Object.getOwnPropertyDescriptor(i.ownerDocument.defaultView.HTMLInputElement.prototype, 'value');
            if (set && set.set) set.set.call(i, v); else i.value = v;
            ['input', 'keyup', 'change', 'blur'].forEach(function (n) { var e = i.ownerDocument.createEvent('Event'); e.initEvent(n, true, false); i.dispatchEvent(e); });
        }
        var mac = '${mac.replace(':', '-')}', r = row('${hex(mac)}');
        if (r) { glow(r); return 'row'; }
        if ($restore) return 'missing';
        var f = fields(), parts = f.filter(function (i) { return i.maxLength === 2; });
        if (parts.length >= 6) { mac.split('-').forEach(function (p, n) { put(parts[n], p); }); glow(parts[0]); return 'filled'; }
        if (f.length) { put(f[0], mac); glow(f[0]); return 'filled'; }
        var add = find('a,button,input[type=button],input[type=submit],span').filter(function (e) { return shown(e) && /^\+?\s*(add|add new|إضافة)[ .]*${'$'}/i.test(str(e)); })[0];
        if (add) { glow(add); return 'add'; }
        return 'none';
    })()"""
}
