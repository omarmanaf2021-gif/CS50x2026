package com.home.routerguard

/** طلب فصل جهاز أو إرجاعه، يُنفَّذ في صفحة الراوتر. */
data class CutJob(val mac: String, val name: String, val restore: Boolean)

/** ما تراه المساعدة في صفحة الراوتر المفتوحة الآن. */
data class CutView(
    /** menu: في الصفحة قائمة نعرفها. ready: انتهى تحميلها وفيها محتوى. */
    val ready: Boolean = false, val menu: Boolean = false, val login: Boolean = false, val blockPage: Boolean = false, val mode: String = "",
    val listed: Boolean = false, val field: Boolean = false, val guardedPicked: Boolean = false,
)

/**
 * يساعد داخل صفحة الراوتر ولا يحفظ شيئاً: ينتقل بين القوائم ويعبّئ الماك ويظلّل السطر،
 * أما زر الحظر أو الحفظ فيضغطه المستخدم. صفحات D-Link وTP-Link تختلف بين الموديلات، وحفظٌ خاطئ قد يفصل البيت كله.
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
        function str(e) { return (e.innerText || e.value || e.title || e.alt || '').replace(/\s+/g, ' ').trim(); }
        function hex(s) { return (s || '').toUpperCase().replace(/[^0-9A-F]/g, ''); }
        // النص بلا القوائم المنسدلة: قائمة "DHCP clients" في D-Link تذكر كل الأجهزة داخل كل سطر
        function plain(e) {
            var t = '';
            each(e.childNodes, function (n) { if (n.nodeType === 3) t += n.nodeValue; else if (n.nodeType === 1 && !/^(SELECT|SCRIPT|STYLE)${'$'}/.test(n.tagName)) t += plain(n) + ' '; });
            return t;
        }
        function typed(e, mac) { var y = false; each(e.querySelectorAll('input'), function (i) { if (i.type === 'text' && hex(i.value) === mac) y = true; }); return y; }
        function has(e, mac) {
            if (typed(e, mac)) return true;
            if (hex(e.textContent).indexOf(mac) < 0) return false;
            return (plain(e).match(/([0-9a-f]{2}[:-]){5}[0-9a-f]{2}/ig) || []).some(function (x) { return hex(x) === mac; });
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
        var WHITE = /white|allow|بيضاء|سماح/i, BLACK = /black|deny|سوداء|منع|حظر/i, OFF = /\boff\b|disable|معطل|إيقاف/i;
        function kind(t) { return WHITE.test(t) ? 'white' : BLACK.test(t) ? 'black' : OFF.test(t) ? 'off' : ''; }
        function both(l) { return l.indexOf('white') >= 0 && l.indexOf('black') >= 0; }
        // عناصر اختيار الوضع: قائمة أو أزرار فيها "اسمح" و"امنع" معاً
        function modes() {
            var out = [], groups = {};
            find('select').forEach(function (s) {
                if (!shown(s)) return;
                var k = [].map.call(s.options, function (o) { return kind(o.text); });
                if (both(k)) out.push({ e: s, on: k[s.selectedIndex] || '' });
            });
            find('input[type=radio]').forEach(function (i) {
                if (!shown(i.parentNode)) return;
                var g = groups[i.name] = groups[i.name] || { e: i.parentNode, k: [], on: '' }, k = kind(near(i) + ' ' + i.value);
                g.k.push(k); if (i.checked) g.on = k;
            });
            for (var n in groups) if (both(groups[n].k)) out.push(groups[n]);
            return out.filter(function (m) { return /mac|access control/i.test(m.e.ownerDocument.body.innerText); });
        }
        function mode() {
            var l = modes().map(function (m) { return m.on; });
            return ['white', 'black', 'off'].filter(function (k) { return l.indexOf(k) >= 0; })[0] || '';
        }
        function fields() {
            return find('input').filter(function (i) {
                if (!shown(i) || i.disabled || i.readOnly || !/^(text|)${'$'}/.test(i.getAttribute('type') || '')) return false;
                var tr = i, tb; while (tr && tr.tagName !== 'TR' && tr.tagName !== 'LI') tr = tr.parentNode;
                if (/mac/i.test(i.name + ' ' + i.id + ' ' + i.placeholder + ' ' + near(i) + ' ' + (tr && tr.querySelectorAll('input').length < 8 ? plain(tr) : ''))) return true;
                tb = tr; while (tb && tb.tagName !== 'TABLE') tb = tb.parentNode;
                return i.maxLength === 17 && tb && /mac/i.test(plain(tb)); // العنوان "MAC Address" فوق العمود لا بجانب الخانة
            });
        }
        function free(i) { return /^0*${'$'}/.test(hex(i.value)); }
        function blockPage() {
            return modes().length > 0 || all.some(function (d) { return d.body && /black ?list|white ?list|deny list|allow list|(deny|allow) the stations|القائمة السوداء|القائمة البيضاء|قائمة سوداء/i.test(d.body.innerText); });
        }
        var menu = {
            mac: /^[\s\-•»]*(wireless |wi-?fi |wlan )?mac (address )?filter(ing|s)?${'$'}|^(تصفية|فلترة) .*mac/i,
            network: /^[\s\-•»]*network filters?${'$'}/i,
            access: /^[\s\-•»]*((wireless |wlan )?access control( list)?|التحكم (بالوصول|في الوصول))${'$'}/i,
            advanced: /^(advanced( setup| settings)?|متقدم|الإعدادات المتقدمة)${'$'}/i,
            advwifi: /^[\s\-•»]*advanced wireless${'$'}/i,
            security: /^[\s\-•»]*(security|الأمان|الحماية)${'$'}/i,
            wireless: /^[\s\-•»]*(wireless( setup| settings| lan)?|wi-?fi|wlan|لاسلكي|اللاسلكي)${'$'}/i
        };
        function links() { return find('a,li,span,div,button,td,input[type=button],img[alt]').filter(function (e) { return shown(e) && str(e).length < 40; }); }
        // خانة كلمة مرور بلا أي قائمة حولها. صفحة إعدادات الواي فاي فيها كلمة مرور أيضاً، لكنها ليست تسجيل دخول
        function hasMenu() { return links().some(function (e) { for (var k in menu) if (menu[k].test(str(e))) return true; return false; }); }
        function login() { return find('input[type=password]').some(shown) && !hasMenu(); }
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
        var out = login(), page = !out && blockPage();
        return JSON.stringify({
            ready: document.readyState === 'complete' && all.some(function (d) { return d.body && d.body.innerText.trim().length > 20; }),
            menu: !out && hasMenu(), login: out, page: page, mode: page ? mode() : '', listed: page && !!row('${hex(mac)}'), field: page && fields().some(free),
            guarded: page && [${guarded.joinToString(",") { "'${hex(it)}'" }}].some(function (m) { var r = row(m); return r && (picked(r) || typed(r, m)); })
        });
    })()"""

    /** يضغط بند القائمة التالي المؤدي إلى صفحة الحظر، ويعيد اسمه. tried: ما ضغطناه قبلاً. */
    fun next(tried: Collection<String>) = """(function () { $LIB
        var tried = [${tried.joinToString(",") { "'$it'" }}];
        var l = links();
        function pick(re) { var r = l.filter(function (e) { return re.test(str(e)); }); return r.length ? r[r.length - 1] : null; }
        // الواجهة القديمة بلا تبويب "Advanced": تصفية الماك تحت Wireless أبسط من قواعد Access Control
        var order = pick(menu.advanced) ? ['mac', 'network', 'access', 'advanced', 'advwifi', 'security', 'wireless'] : ['mac', 'network', 'advwifi', 'wireless', 'access', 'security'];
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
        // D-Link تكتب الماك بنقطتين وTP-Link بشرطة
        var dash = all.some(function (d) { return d.body && /tp-?link/i.test(d.title + ' ' + d.body.innerText); });
        var mac = '$mac'.replace(/:/g, dash ? '-' : ':'), r = row('${hex(mac)}');
        if (r) { glow(r); return 'row'; }
        if ($restore) return 'missing';
        var f = fields(), m = modes()[0], parts = f.filter(function (i) { return i.maxLength === 2; });
        if (parts.length >= 6 && parts.slice(0, 6).every(free)) { mac.split(/[:-]/).forEach(function (p, n) { put(parts[n], p); }); glow(parts[0]); return 'filled'; }
        if (parts.length < 6 && f.some(free)) { 
            var i = f.filter(free)[0], tr = i; put(i, mac); glow(i);
            // في D-Link مربع بجانب كل ماك، وبدونه لا يُطبَّق الحظر
            while (tr && tr.tagName !== 'TR') tr = tr.parentNode;
            var box = tr ? tr.querySelectorAll('input[type=checkbox]') : [];
            if (box.length === 1 && !box[0].checked && !box[0].disabled) box[0].click();
            return 'filled';
        } // لا نكتب فوق جهاز محفوظ
        if (m && m.on === 'off') { glow(m.e); return 'off'; }
        var add = find('a,button,input[type=button],input[type=submit],span').filter(function (e) { return shown(e) && /^\+?\s*(add|add new|إضافة)[ .]*${'$'}/i.test(str(e)); })[0];
        if (add) { glow(add); return 'add'; }
        return 'none';
    })()"""
}
