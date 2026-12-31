package com.wassalni.tanta;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.firebase.auth.FirebaseAuth;

public class MainActivity extends Activity {
    static final String HOST = "wassalni-tanta.web.app", HOME = "https://" + HOST + "/";
    private WebView web;
    private LinearLayout splash;
    private TextView msg;
    private Button again;
    private boolean failed;
    private ValueCallback<Uri[]> files;
    private GeolocationPermissions.Callback geo;
    private String geoOrigin;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Fb.init(this); RingService.channels(this);
        FrameLayout root = new FrameLayout(this);
        web = new WebView(this); root.addView(web, -1, -1);
        splash = new LinearLayout(this); splash.setOrientation(LinearLayout.VERTICAL); splash.setGravity(Gravity.CENTER); splash.setBackgroundColor(0xff16181a);
        TextView t = new TextView(this); t.setText("وصّلني طنطا"); t.setTextSize(42); t.setTextColor(0xffffffff); t.setGravity(Gravity.CENTER); t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        msg = new TextView(this); msg.setTextSize(18); msg.setTextColor(0xffffffff); msg.setGravity(Gravity.CENTER); msg.setPadding(40, 30, 40, 30);
        again = new Button(this); again.setText("جرّب تاني"); again.setVisibility(View.GONE); again.setOnClickListener(v -> load());
        splash.addView(t); splash.addView(msg); splash.addView(again, -2, -2);
        root.addView(splash, -1, -1);
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setGeolocationEnabled(true); s.setAllowFileAccess(false); s.setTextZoom(100);
        if (Build.VERSION.SDK_INT >= 26) web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if ("https".equals(u.getScheme()) && HOST.equals(u.getHost()) && !"/app".equals(u.getPath())) return false;
                external(u); return true;
            }
            @Override public void onPageStarted(WebView v, String u, android.graphics.Bitmap i) { failed = false; }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (!r.isForMainFrame()) return;
                failed = true; splash.setVisibility(View.VISIBLE); msg.setText("مفيش نت. أول مرة بس التطبيق محتاج نت عشان يفتح"); again.setVisibility(View.VISIBLE);
            }
            @Override public void onPageCommitVisible(WebView v, String u) { if (!failed) splash.setVisibility(View.GONE); }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { recreate(); return true; }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onGeolocationPermissionsShowPrompt(String o, GeolocationPermissions.Callback c) {
                if (!HOME.startsWith(o)) { c.invoke(o, false, false); return; }
                if (has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION)) { c.invoke(o, true, false); return; }
                geo = c; geoOrigin = o;
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 7);
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (files != null) files.onReceiveValue(null);
                files = cb;
                try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 8); }
                catch (Exception e) { files = null; return false; }
                return true;
            }
        });
        load();
        if (BuildConfig.EMU) test(getIntent());
    }

    private void load() { msg.setText(""); again.setVisibility(View.GONE); String h = getIntent().getStringExtra("hash"); web.loadUrl(HOME + (h == null ? "" : "#" + h)); }
    private boolean has(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }
    private void external(Uri u) {
        String s = u.getScheme();
        if (!"https".equals(s) && !"tel".equals(s)) return;
        try { startActivity(new Intent("tel".equals(s) ? Intent.ACTION_DIAL : Intent.ACTION_VIEW, u)); } catch (Exception e) { Log.w("WB", "open", e); }
    }
    private void poke() { web.evaluateJavascript("window.onNative&&window.onNative()", null); }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i); setIntent(i);
        String h = i.getStringExtra("hash");
        if (h != null && h.matches("[A-Za-z0-9-]*")) web.evaluateJavascript("location.hash='" + h + "'", null);
        if ("driver".equals(h) && Fb.prefs(this).getBoolean("online", false)) RingService.send(this, RingService.STOP_RING);
        if (BuildConfig.EMU) test(i);
    }
    @Override protected void onResume() { super.onResume(); poke(); }
    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else moveTaskToBack(true); }
    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (c == 7 && geo != null) { boolean ok = has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION); geo.invoke(geoOrigin, ok, false); geo = null; }
        poke();
    }
    @Override protected void onActivityResult(int c, int r, Intent d) {
        if (c != 8 || files == null) return;
        Uri[] out = null;
        if (r == RESULT_OK && d != null) {
            if (d.getClipData() != null) { out = new Uri[d.getClipData().getItemCount()]; for (int i = 0; i < out.length; i++) out[i] = d.getClipData().getItemAt(i).getUri(); }
            else if (d.getData() != null) out = new Uri[]{d.getData()};
        }
        files.onReceiveValue(out); files = null;
    }

    private void askNotif() { if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 9); }
    private void login(String phone, String pass) {
        FirebaseAuth.getInstance().signInWithEmailAndPassword(phone + "@" + HOST, pass).addOnCompleteListener(t -> {
            Log.i("WB", "LOGIN " + t.isSuccessful());
            Push.save(this);
            if (Fb.prefs(this).getBoolean("online", false)) RingService.start(this);
            poke();
        });
    }
    private void setOnline(boolean on, String vehicle) {
        SharedPreferences p = Fb.prefs(this); boolean was = p.getBoolean("online", false);
        if (!on && !was) return;
        p.edit().putBoolean("online", on).putString("vehicle", vehicle).apply();
        if (on && !was) askNotif();
        RingService.start(this);
    }
    /** نسخة الاختبار الآلي بس. */
    private void test(Intent i) {
        if (i.getStringExtra("push") != null) {
            java.util.Map<String, String> d = new java.util.HashMap<>();
            d.put("id", i.getStringExtra("push")); d.put("uid", FirebaseAuth.getInstance().getUid()); d.put("vehicle", "taxi"); d.put("title", "طلب رحلة جديد"); d.put("text", "شارع البحر\n⬇\nطنطا"); d.put("kind", "open");
            Push.handle(this, d); return;
        }
        if (i.getStringExtra("phone") == null) return;
        setOnline(true, i.getStringExtra("vehicle")); login(i.getStringExtra("phone"), i.getStringExtra("pass"));
    }

    /** الدوال اللي صفحة التطبيق بتناديها. الصفحة الوحيدة اللي بتفتح هنا هي موقع التطبيق. */
    final class Bridge {
        @JavascriptInterface public int version() { return BuildConfig.VERSION_CODE; }
        @JavascriptInterface public void driver(String phone, String pass) { runOnUiThread(() -> login(phone, pass)); }
        @JavascriptInterface public void logout() { runOnUiThread(() -> { setOnline(false, "");
            com.google.firebase.auth.FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
            if (u == null) return;
            // الموبايل ده مايستقبلش طلبات الحساب بعد الخروج
            com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("tokens").document(u.getUid()).delete();
            FirebaseAuth.getInstance().signOut(); }); }
        @JavascriptInterface public void online(boolean on, String vehicle, String uid) { runOnUiThread(() -> setOnline(on, vehicle)); }
        @JavascriptInterface public void keep(boolean on) {
            runOnUiThread(() -> {
                SharedPreferences p = Fb.prefs(MainActivity.this);
                if (p.getBoolean("keep", false) == on) return;
                p.edit().putBoolean("keep", on).apply(); if (on) askNotif(); RingService.start(MainActivity.this);
            });
        }
        @JavascriptInterface public void notify(String text, String hash) { RingService.message(MainActivity.this, text, hash); }
        @JavascriptInterface public void share(String text) {
            runOnUiThread(() -> { try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "ابعت الدعوة")); } catch (Exception e) { Log.w("WB", "share", e); } });
        }
        @JavascriptInterface public void testRing() { RingService.send(MainActivity.this, RingService.TEST); }
        @JavascriptInterface public void open(String url) { runOnUiThread(() -> external(Uri.parse(url))); }
        @JavascriptInterface public String status() {
            NotificationManager m = getSystemService(NotificationManager.class);
            boolean notif = Build.VERSION.SDK_INT < 24 || m.areNotificationsEnabled();
            boolean batt = getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
            boolean fsi = Build.VERSION.SDK_INT < 34 || m.canUseFullScreenIntent();
            boolean in = FirebaseAuth.getInstance().getCurrentUser() != null;
            return "{\"notif\":" + notif + ",\"batt\":" + batt + ",\"fsi\":" + fsi + ",\"login\":" + in + "}";
        }
        @JavascriptInterface public void fix(String k) {
            runOnUiThread(() -> {
                Uri me = Uri.parse("package:" + getPackageName());
                try {
                    if ("batt".equals(k)) startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, me));
                    else if ("fsi".equals(k) && Build.VERSION.SDK_INT >= 34) startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, me));
                    else if ("notif".equals(k) && Build.VERSION.SDK_INT >= 33 && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) askNotif();
                    else if ("notif".equals(k) && Build.VERSION.SDK_INT >= 26) startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                    else startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me));
                } catch (Exception e) { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me)); }
            });
        }
    }
}
