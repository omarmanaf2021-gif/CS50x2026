package com.sofad.falcon;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.ByteArrayInputStream;
import java.io.IOException;

/** يعرض اللعبة من ملفات التطبيق مباشرة. الحملة تعمل بلا اتصال، والإنترنت للقسم الثاني (المعارك المصطنعة) فقط. */
public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String API = "arbbxmimhnphkydfayfh.supabase.co";
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.deep));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHapticFeedbackEnabled(false);
        web.setOnLongClickListener(v -> true);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true); // حفظ التقدّم
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setTextZoom(100);
        web.setWebViewClient(new Assets());
        web.addJavascriptInterface(new Bridge(), "Droid");
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(getColor(R.color.deep));
        box.addView(web);
        setContentView(box);
        if (Build.VERSION.SDK_INT >= 30) {
            // لوحة المفاتيح تدفع نموذج الاسم للأعلى بدل أن تغطيه
            box.setOnApplyWindowInsetsListener((v, in) -> {
                v.setPadding(0, 0, 0, in.getInsets(WindowInsets.Type.ime()).bottom);
                return in;
            });
        }
        open(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (code(i) != null) open(i);
    }

    private void open(Intent i) {
        String c = code(i);
        web.loadUrl("https://" + HOST + "/index.html" + (c == null ? "" : "?join=" + c));
    }

    /** رمز الدعوة من رابط sofad://join/CODE */
    private static String code(Intent i) {
        Uri u = i == null ? null : i.getData();
        if (u == null || !"sofad".equals(u.getScheme()) || !"join".equals(u.getHost())) return null;
        String c = u.getLastPathSegment();
        return c != null && c.matches("[A-Za-z0-9]{4,12}") ? c : null;
    }

    private class Bridge {
        /** يفتح واتساب أو ماسنجر بالنص جاهزًا، والمستخدم يختار لمن يرسله. */
        @JavascriptInterface
        public void share(String text, String app) {
            runOnUiThread(() -> {
                String[] apps = "com.whatsapp".equals(app) ? new String[]{"com.whatsapp", "com.whatsapp.w4b"} : new String[]{"com.facebook.orca", "com.facebook.mlite"};
                Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
                for (String p : apps) {
                    try {
                        startActivity(new Intent(i).setPackage(p));
                        return;
                    } catch (ActivityNotFoundException ignored) { /* نجرّب التالي */ }
                }
                startActivity(Intent.createChooser(i, null));
            });
        }

        @JavascriptInterface
        public void orient(boolean portrait) {
            runOnUiThread(() -> setRequestedOrientation(portrait ? ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT : ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE));
        }
    }

    private class Assets extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            if (API.equals(r.getUrl().getHost()) && "https".equals(r.getUrl().getScheme())) return null; // خادم القسم الثاني
            String path = r.getUrl().getPath();
            if (HOST.equals(r.getUrl().getHost()) && path != null) {
                try {
                    boolean text = !path.endsWith(".woff2");
                    return new WebResourceResponse(mime(path), text ? "utf-8" : null, getAssets().open("www" + path));
                } catch (IOException ignored) { /* 404 بالأسفل */ }
            }
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            return !HOST.equals(r.getUrl().getHost());
        }

        @Override
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            recreate(); // النظام أغلق محرك العرض لتوفير الذاكرة: نعيد التشغيل بدل الانهيار
            return true;
        }
    }

    private static String mime(String p) {
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".js")) return "text/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".woff2")) return "font/woff2";
        return "text/plain";
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) hideBars();
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.systemBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("window.onAndroidBack ? onAndroidBack() : false", handled -> {
            if (!"true".equals(handled)) moveTaskToBack(true);
        });
    }

    @Override
    protected void onPause() {
        web.onPause(); // يوقف الصوت واللعب مؤقتًا
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
