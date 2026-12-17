package com.sharp.icdlcert;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Hosts the certificate page offline. Assets are served from a private https origin
 * (so localStorage and web fonts behave as on the web) and nothing is fetched from the network.
 */
public class MainActivity extends Activity {

    private static final String HOST = "appassets.androidplatform.net";
    private static final String START_URL = "https://" + HOST + "/index.html";
    private static final String FOLDER = "ICDL Certificates";
    private static final int REQ_FILE = 1;
    private static final int REQ_PERM = 2;

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            web = new WebView(this);
        } catch (Throwable t) {
            new AlertDialog.Builder(this)
                    .setTitle("مطلوب تحديث")
                    .setMessage("هذا التطبيق يحتاج \"Android System WebView\" أو Google Chrome. حدّثه من متجر Play ثم أعد فتح التطبيق.")
                    .setPositiveButton("فتح المتجر", (d, w) -> {
                        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.webview"))); } catch (Exception ignored) { }
                        finish();
                    })
                    .setNegativeButton("إغلاق", (d, w) -> finish())
                    .setCancelable(false).show();
            return;
        }
        web.setBackgroundColor(Color.parseColor("#07090F"));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setTextZoom(100);

        web.addJavascriptInterface(new Bridge(), "AndroidBridge");
        web.setWebViewClient(new LocalClient());
        web.setWebChromeClient(new Chrome());

        web.loadUrl(START_URL);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }

    /* ---------- serve bundled assets, block everything else ---------- */
    private class LocalClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
            Uri u = req.getUrl();
            if (!HOST.equals(u.getHost())) {
                return new WebResourceResponse("text/plain", "utf-8", 404, "Offline", null, null);
            }
            String path = u.getPath();
            if (path == null || path.equals("/") || path.isEmpty()) path = "/index.html";
            try {
                InputStream in = getAssets().open(path.substring(1));
                Map<String, String> h = new HashMap<>();
                h.put("Access-Control-Allow-Origin", "*");
                h.put("Cache-Control", "no-cache");
                String mime = mimeOf(path);
                String enc = mime.startsWith("text/") || mime.endsWith("javascript") ? "utf-8" : null;
                return new WebResourceResponse(mime, enc, 200, "OK", h, in);
            } catch (IOException e) {
                return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null);
            }
        }

        @Override
        public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
            // Never let a WebView renderer crash take the whole app down: rebuild the screen instead.
            runOnUiThread(MainActivity.this::recreate);
            return true;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
            return !HOST.equals(req.getUrl().getHost());
        }
    }

    private static String mimeOf(String path) {
        String p = path.toLowerCase();
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".js")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".woff2")) return "font/woff2";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".ico")) return "image/x-icon";
        if (p.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }

    /* ---------- file picker for Excel / CSV ---------- */
    private class Chrome extends WebChromeClient {
        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
            if (fileCallback != null) fileCallback.onReceiveValue(null);
            fileCallback = cb;
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-excel",
                    "text/csv", "text/comma-separated-values", "text/plain",
                    "application/csv", "application/octet-stream"});
            try {
                startActivityForResult(Intent.createChooser(i, "اختر ملف Excel أو CSV"), REQ_FILE);
            } catch (ActivityNotFoundException e) {
                fileCallback = null;
                cb.onReceiveValue(null);
                Toast.makeText(MainActivity.this, "لا يوجد تطبيق لاختيار الملفات", Toast.LENGTH_LONG).show();
            }
            return true;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE && fileCallback != null) {
            Uri[] res = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) res = new Uri[]{data.getData()};
            fileCallback.onReceiveValue(res);
            fileCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    /* ---------- saving files to Downloads ---------- */
    private static class Pending {
        final String name, mime;
        final File tmp;
        final OutputStream out;
        Pending(String name, String mime, File tmp) throws IOException {
            this.name = name; this.mime = mime; this.tmp = tmp; this.out = new FileOutputStream(tmp);
        }
    }

    private final Map<Integer, Pending> pending = new HashMap<>();
    private final AtomicInteger ids = new AtomicInteger(1);

    private class Bridge {
        @JavascriptInterface
        public int begin(String name, String mime) {
            try {
                int id = ids.getAndIncrement();
                File dir = new File(getCacheDir(), "out");
                dir.mkdirs();
                synchronized (pending) {
                    pending.put(id, new Pending(cleanName(name), mimeFor(name, mime), new File(dir, "f" + id)));
                }
                return id;
            } catch (IOException e) {
                return -1;
            }
        }

        @JavascriptInterface
        public boolean chunk(int id, String b64) {
            Pending p;
            synchronized (pending) { p = pending.get(id); }
            if (p == null) return false;
            try {
                p.out.write(Base64.decode(b64, Base64.DEFAULT));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void abort(int id) {
            Pending p;
            synchronized (pending) { p = pending.remove(id); }
            if (p == null) return;
            try { p.out.close(); } catch (IOException ignored) { }
            p.tmp.delete();
        }

        @JavascriptInterface
        public String finish(int id) {
            Pending p;
            synchronized (pending) { p = pending.remove(id); }
            if (p == null) return "missing";
            try {
                p.out.close();
                Uri uri = publish(p);
                runOnUiThread(() -> showSaved(p.name, p.mime, uri));
                return "ok";
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this,
                        "تعذّر حفظ الملف: " + e.getMessage(), Toast.LENGTH_LONG).show());
                return "error";
            } finally {
                p.tmp.delete();
            }
        }
    }

    private static String cleanName(String n) {
        n = n == null ? "" : n.replaceAll("[\\\\/:*?\"<>|\\r\\n]+", " ").trim();
        return n.isEmpty() ? "file" : n;
    }

    private static String mimeFor(String name, String given) {
        String ext = MimeTypeMap.getFileExtensionFromUrl("x." + name.replaceAll(".*\\.", ""));
        String m = ext == null ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.toLowerCase());
        if (m != null) return m;
        return given == null || given.isEmpty() ? "application/octet-stream" : given;
    }

    private Uri publish(Pending p) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver cr = getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, p.name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, p.mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER);
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("MediaStore");
            try (OutputStream o = cr.openOutputStream(uri); InputStream in = new FileInputStream(p.tmp)) {
                copy(in, o);
            }
            v.clear();
            v.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(uri, v, null, null);
            return uri;
        }
        if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM));
            throw new IOException("اسمح بإذن التخزين ثم أعد المحاولة");
        }
        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER);
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("mkdir");
        File f = new File(dir, p.name);
        String base = p.name.contains(".") ? p.name.substring(0, p.name.lastIndexOf('.')) : p.name;
        String ext = p.name.contains(".") ? p.name.substring(p.name.lastIndexOf('.')) : "";
        for (int i = 1; f.exists(); i++) f = new File(dir, base + " (" + i + ")" + ext);
        try (InputStream in = new FileInputStream(p.tmp); OutputStream o = new FileOutputStream(f)) {
            copy(in, o);
        }
        final Uri[] out = {null};
        final Object lock = new Object();
        MediaScannerConnection.scanFile(this, new String[]{f.getAbsolutePath()}, new String[]{p.mime}, (path, uri) -> {
            synchronized (lock) { out[0] = uri; lock.notifyAll(); }
        });
        synchronized (lock) {
            if (out[0] == null) try { lock.wait(4000); } catch (InterruptedException ignored) { }
        }
        return out[0];
    }

    private static void copy(InputStream in, OutputStream o) throws IOException {
        byte[] buf = new byte[64 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
    }

    private void showSaved(String name, String mime, Uri uri) {
        if (isFinishing()) return;
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("تم حفظ الملف")
                .setMessage(name + "\n\nفي: التنزيلات / " + FOLDER)
                .setNegativeButton("إغلاق", null);
        if (uri != null) {
            b.setPositiveButton("فتح", (d, w) -> {
                Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try { startActivity(i); } catch (ActivityNotFoundException e) {
                    Toast.makeText(this, "لا يوجد تطبيق لفتح هذا الملف", Toast.LENGTH_LONG).show();
                }
            });
            b.setNeutralButton("مشاركة", (d, w) -> {
                Intent i = new Intent(Intent.ACTION_SEND).setType(mime)
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try { startActivity(Intent.createChooser(i, "مشاركة")); } catch (ActivityNotFoundException ignored) { }
            });
        }
        b.show();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
}
