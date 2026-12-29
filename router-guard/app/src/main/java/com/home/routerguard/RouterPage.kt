package com.home.routerguard

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.MutableContextWrapper
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.ViewGroup
import android.webkit.*
import android.widget.EditText
import android.widget.LinearLayout
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * متصفح واحد يبقى حياً مع التطبيق: تسجّل الدخول وتفتح صفحة الأجهزة مرة واحدة،
 * ثم يواصل التطبيق القراءة من الصفحة نفسها في الخلفية. كلمة المرور لا تُحفظ ولا يراها التطبيق.
 */
@SuppressLint("StaticFieldLeak") // السياق هو التطبيق نفسه، ونُعيده إليه عند إخفاء الشاشة
object RouterPage {
    private var web: WebView? = null
    private var activity: Activity? = null

    /** انهار محرك الويب؛ الشاشة تعرض زراً لإعادة الفتح بدل فراغ أبيض. */
    val crashed = MutableStateFlow(false)

    /** صفحة الراوتر لم تُفتح (لا واي فاي، أو الراوتر يعيد التشغيل). تُصفَّر عند إعادة الفتح أو ظهور صفحة نعرفها. */
    val failed = MutableStateFlow(false)

    private var host = ""

    /** يربطنا بالواي فاي ويعيد عنوان صفحة الراوتر. */
    private fun home(ctx: Context): String {
        val chosen = Repo.now.settings.routerIp
        host = (LanScanner.bindToLan(ctx)?.routerIp(chosen) ?: chosen).ifEmpty { "192.168.1.1" }
        return "http://$host/"
    }

    fun attach(act: Activity): WebView {
        val home = home(act)
        val w = web ?: create(act.applicationContext).also { web = it }
        activity = act
        crashed.value = false
        (w.context as MutableContextWrapper).baseContext = act
        (w.parent as? ViewGroup)?.removeView(w)
        // تغيّر الراوتر منذ آخر مرة: الصفحة المفتوحة لراوتر قديم
        if (w.url == null || failed.value || android.net.Uri.parse(w.url).host != host) { failed.value = false; w.loadUrl(home) }
        return w
    }

    fun detach(act: Activity) {
        val w = web ?: return
        if (activity !== act) return
        (w.parent as? ViewGroup)?.removeView(w)
        (w.context as MutableContextWrapper).baseContext = act.applicationContext
        activity = null
    }

    fun openHome(ctx: Context) {
        val home = home(ctx)
        failed.value = false
        web?.loadUrl(home)
    }

    /** يعود خطوة داخل صفحات الراوتر. false: لا صفحة سابقة. */
    fun back(): Boolean = web?.takeIf { it.canGoBack() }?.goBack() != null

    /** يقرأ الماكات من الصفحة المفتوحة. refresh يحدّث الصفحة أولاً إن لم تكن معروضة أمام المستخدم. */
    suspend fun read(refresh: Boolean): List<String> = withContext(Dispatchers.Main) {
        if (web == null) return@withContext emptyList()
        if (refresh && activity == null) {
            eval(REFRESH_JS)
            delay(6_000)
        }
        val text = eval(TEXT_JS) ?: return@withContext emptyList()
        Mac.findAll(text)
    }

    /** فصلٌ جارٍ: الصفحة المفتوحة صفحة حظر وليست قائمة المتصلين، فلا تُقرأ للمراقبة. */
    @Volatile var cutting = false

    suspend fun look(job: CutJob, guarded: Collection<String>): CutView? = withContext(Dispatchers.Main) {
        val j = eval(CutJs.probe(job.mac, guarded))?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@withContext null
        CutView(j.optBoolean("ready"), j.optBoolean("menu"), j.optBoolean("login"), j.optBoolean("page"), j.optString("mode"), j.optBoolean("listed"), j.optBoolean("field"), j.optBoolean("guarded"))
    }

    /** يفتح القوائم واحدة تلو الأخرى حتى تظهر صفحة الحظر. */
    suspend fun goToBlockPage(job: CutJob): Boolean = withContext(Dispatchers.Main) {
        val tried = ArrayList<String>()
        repeat(8) {
            val v = look(job, emptyList())
            if (v?.blockPage == true) return@withContext true
            if (v?.login == true) return@withContext false
            val step = eval(CutJs.next(tried)).orEmpty()
            if (step.isEmpty()) return@withContext false
            tried += step
            delay(2_000)
        }
        look(job, emptyList())?.blockPage == true
    }

    suspend fun help(job: CutJob): String = withContext(Dispatchers.Main) { eval(CutJs.help(job.mac, job.restore)).orEmpty() }

    private suspend fun eval(js: String): String? = withTimeoutOrNull(8_000) {
        suspendCancellableCoroutine { c ->
            val w = web
            if (w == null) c.resume(null)
            else w.evaluateJavascript(js) { r ->
                if (c.isActive) c.resume(runCatching { JSONTokener(r).nextValue() as? String }.getOrNull())
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun create(app: Context) = WebView(MutableContextWrapper(app)).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            // نسخة الحاسوب: كثير من الراوترات تخفي قائمة الأجهزة في نسخة الجوال
            userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
        }
        webViewClient = object : WebViewClient() {
            @Deprecated("أندرويد 5 فقط؛ يُستدعى للصفحة الرئيسية وحدها")
            override fun onReceivedError(view: WebView, code: Int, description: String?, url: String?) { failed.value = true }
            @RequiresApi(23)
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame) failed.value = true }
            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame && response.statusCode != 401) failed.value = true
            }

            /** راوترات DSL تطلب الدخول بنافذة متصفح. ما يُكتب فيها يذهب للراوتر مباشرة ولا يُحفظ. */
            override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, h: String, realm: String?) {
                val act = activity
                if (act == null || act.isFinishing) return handler.cancel()
                val user = EditText(act).apply { hint = "اسم المستخدم"; setText("admin"); setSingleLine() }
                val pass = EditText(act).apply { hint = "كلمة المرور"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
                val pad = (20 * act.resources.displayMetrics.density).toInt()
                AlertDialog.Builder(act).setTitle("الدخول إلى الراوتر $h")
                    .setView(LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0); addView(user); addView(pass); pass.requestFocus() })
                    .setPositiveButton("دخول") { _, _ -> handler.proceed(user.text.toString(), pass.text.toString()) }
                    .setNegativeButton("إلغاء") { _, _ -> handler.cancel() }
                    .setOnCancelListener { handler.cancel() }
                    .show()
            }

            @SuppressLint("WebViewClientOnReceivedSslError")
            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                // شهادات الراوتر المنزلي موقّعة ذاتياً دائماً؛ نقبلها لعنوان الراوتر وحده.
                val from = runCatching { android.net.Uri.parse(error.url).host }.getOrNull()
                if (from == host) handler.proceed() else handler.cancel()
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
                web = null
                crashed.value = true
                return true
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onJsAlert(v: WebView, url: String?, message: String?, result: JsResult) = dialog(message, result, false)
            override fun onJsConfirm(v: WebView, url: String?, message: String?, result: JsResult) = dialog(message, result, true)
        }
    }

    private fun dialog(message: String?, result: JsResult, cancellable: Boolean): Boolean {
        val act = activity
        if (act == null || act.isFinishing) {
            Handler(Looper.getMainLooper()).post { if (cancellable) result.cancel() else result.confirm() }
            return true
        }
        AlertDialog.Builder(act).setMessage(message)
            .setPositiveButton("موافق") { _, _ -> result.confirm() }
            .apply { if (cancellable) setNegativeButton("إلغاء") { _, _ -> result.cancel() } }
            .setOnCancelListener { result.cancel() }
            .show()
        return true
    }

    private const val DOCS_JS = """
        function docs(d, out) {
            out.push(d);
            [].forEach.call(d.querySelectorAll('iframe,frame'), function (f) {
                try { if (f.contentDocument) docs(f.contentDocument, out); } catch (e) {}
            });
            return out;
        }
        function text(d) {
            var t = d.body ? d.body.innerText || '' : '';
            [].forEach.call(d.querySelectorAll('input,textarea'), function (i) {
                if (i.type !== 'password' && i.type !== 'hidden' && i.offsetParent !== null) t += '\n' + i.value;
            });
            return t;
        }
        var re = /([0-9a-f]{2}[:-]){5}[0-9a-f]{2}/i;
    """
    private const val TEXT_JS = "(function(){ $DOCS_JS return docs(document, []).map(text).join('\\n'); })()"

    /** زر "تحديث" في الصفحة أولاً، وإلا أعد تحميل الإطار الذي يحوي القائمة. */
    private const val REFRESH_JS = """(function(){ $DOCS_JS
        var d = docs(document, []).filter(function (x) { return re.test(text(x)); })[0];
        if (!d) return 'none';
        var b = [].filter.call(d.querySelectorAll('button,input[type=button],input[type=submit],a'), function (e) {
            return /^\s*(refresh|reload|تحديث)\s*$/i.test(e.innerText || e.value || e.title || '');
        })[0];
        if (b) { b.click(); return 'button'; }
        if (d !== document || !location.hash) { d.defaultView.location.reload(); return 'reload'; }
        return 'live';
    })()"""
}
