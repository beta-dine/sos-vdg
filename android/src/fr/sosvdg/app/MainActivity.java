package fr.sosvdg.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/** SOS VDG : la même carte que la version web, avec les capteurs et la lecture d'image d'Android. */
public class MainActivity extends Activity {
  // Adresse interne : rien n'est demandé au réseau, tout est servi depuis l'appli.
  private static final String HOST = "app.sosvdg.invalid", HOME = "https://" + HOST + "/index.html";
  private static final int PICK = 1, WEBVIEW_MIN = 80;

  private FrameLayout root;
  private WebView web;
  private Motion motion;
  private MapImport maps;
  private ValueCallback<Uri[]> fileCb;
  private boolean wantSensors, resumed;
  private long lastGone = 0;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    root = new FrameLayout(this);
    root.setBackgroundColor(Color.BLACK);
    root.setOnApplyWindowInsetsListener((v, in) -> {
      if (Build.VERSION.SDK_INT >= 30) {
        Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
        v.setPadding(i.left, i.top, i.right, i.bottom);
        return WindowInsets.CONSUMED;
      }
      v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
      return in.consumeSystemWindowInsets();
    });
    setContentView(root);
    maps = new MapImport(this);
    motion = new Motion(this, code -> { if (web != null) web.evaluateJavascript(code, null); });
    if (webViewTooOld()) {
      new AlertDialog.Builder(this).setTitle("Mise à jour nécessaire")
        .setMessage("SOS VDG a besoin d'une version plus récente du composant « Android System WebView ». Mets-le à jour dans le Play Store, puis rouvre l'appli.")
        .setCancelable(false)
        .setPositiveButton("Ouvrir le Play Store", (d, w) -> {
          try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.webview"))); } catch (ActivityNotFoundException e) { /* pas de Play Store */ }
          finish();
        }).setNegativeButton("Fermer", (d, w) -> finish()).show();
      return;
    }
    createWeb();
  }

  private static boolean webViewTooOld() {
    try {
      PackageInfo p = WebView.getCurrentWebViewPackage();
      return p != null && Integer.parseInt(p.versionName.split("\\.")[0]) < WEBVIEW_MIN;
    } catch (RuntimeException e) { return false; }
  }

  private void createWeb() {
    web = new WebView(this);
    web.setBackgroundColor(Color.BLACK);
    web.setOverScrollMode(View.OVER_SCROLL_NEVER);
    web.setDefaultFocusHighlightEnabled(false);   // sinon un voile gris couvre la carte
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setAllowFileAccess(false);
    s.setAllowContentAccess(true);      // pour lire la carte choisie
    s.setTextZoom(100);
    s.setSupportZoom(false);
    // Android 10 à 12 : ne pas laisser le système assombrir lui-même la page, les couleurs de la carte changeraient
    if (Build.VERSION.SDK_INT >= 29) { web.setForceDarkAllowed(false); if (Build.VERSION.SDK_INT < 33) s.setForceDark(WebSettings.FORCE_DARK_OFF); }
    web.addJavascriptInterface(new Bridge(), "SOSAndroid");
    web.setWebViewClient(new Client());
    web.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (fileCb != null) fileCb.onReceiveValue(null);
        fileCb = cb;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try { startActivityForResult(i, PICK); }
        catch (ActivityNotFoundException e) { fileCb = null; return false; }
        return true;
      }
    });
    root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    web.loadUrl(HOME);
  }

  @Override protected void onActivityResult(int req, int res, Intent d) {
    if (req != PICK) return;
    Uri u = res == RESULT_OK && d != null ? d.getData() : null;
    maps.picked(u);
    if (fileCb != null) { fileCb.onReceiveValue(u == null ? null : new Uri[]{u}); fileCb = null; }
  }

  private void sensors() { if (wantSensors && resumed) motion.start(); else motion.stop(); }
  @Override protected void onResume() { super.onResume(); resumed = true; if (web != null) web.onResume(); sensors(); }
  @Override protected void onPause() { resumed = false; sensors(); if (web != null) web.onPause(); super.onPause(); }
  @Override protected void onDestroy() { motion.stop(); if (web != null) { root.removeAllViews(); web.destroy(); web = null; } super.onDestroy(); }

  @Override public void onBackPressed() {
    if (web == null) { finish(); return; }
    web.evaluateJavascript("window.SOSN?SOSN.back():false", v -> { if (!"true".equals(v)) moveTaskToBack(true); });
  }

  /** Appelé par la page. */
  private final class Bridge {
    @JavascriptInterface public String info() { return motion.info(); }
    @JavascriptInterface public void sensors(boolean on) { runOnUiThread(() -> { wantSensors = on; MainActivity.this.sensors(); }); }
    @JavascriptInterface public void keepOn(boolean on) {
      runOnUiThread(() -> { if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); });
    }
  }

  private final class Client extends WebViewClient {
    @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return !HOST.equals(r.getUrl().getHost()); }

    @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
      Uri u = r.getUrl();
      String scheme = u.getScheme();
      if (!"https".equals(scheme) && !"http".equals(scheme)) return null;   // blob:, data:, content:
      if (!HOST.equals(u.getHost())) return reply(404, "text/plain", empty());
      String p = u.getPath() == null ? "" : u.getPath();
      try {
        if (p.equals("/native/open")) return reply(200, "application/json", new ByteArrayInputStream(maps.open().getBytes(StandardCharsets.UTF_8)));
        if (p.equals("/native/close")) { maps.close(); return reply(200, "text/plain", empty()); }
        if (p.equals("/native/region")) return reply(200, "image/png", maps.region(q(u, "x"), q(u, "y"), q(u, "w"), q(u, "h"), q(u, "s")));
        if (p.contains("..")) return reply(404, "text/plain", empty());
        return reply(200, mime(p), getAssets().open("web" + (p.equals("/") ? "/index.html" : p)));
      } catch (IOException | RuntimeException | OutOfMemoryError e) { return reply(404, "text/plain", empty()); }
    }

    /** La page a manqué de mémoire : on la relance au lieu de fermer l'appli. */
    @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
      wantSensors = false; motion.stop();
      getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
      root.removeView(v); v.destroy(); web = null;
      long now = SystemClock.elapsedRealtime();
      boolean loop = lastGone != 0 && now - lastGone < 60000;
      lastGone = now;
      if (!loop) createWeb();
      else new AlertDialog.Builder(MainActivity.this).setTitle("L'affichage s'est arrêté")
        .setMessage("Ce téléphone manque peut-être de mémoire. Ferme les autres applis, puis réessaie. Tes cartes déjà importées sont conservées.")
        .setCancelable(false).setPositiveButton("Réessayer", (x, w) -> createWeb()).setNegativeButton("Fermer", (x, w) -> finish()).show();
      return true;
    }
  }

  private static int q(Uri u, String k) { return Integer.parseInt(u.getQueryParameter(k)); }
  private static InputStream empty() { return new ByteArrayInputStream(new byte[0]); }
  private static WebResourceResponse reply(int code, String mime, InputStream in) {
    String enc = mime.startsWith("image/") || mime.startsWith("font/") ? null : "utf-8";
    return new WebResourceResponse(mime, enc, code, code == 200 ? "OK" : "Not Found", Collections.singletonMap("Cache-Control", "no-store"), in);
  }
  private static String mime(String p) {
    if (p.endsWith(".html") || p.equals("/")) return "text/html";
    if (p.endsWith(".js")) return "text/javascript";
    if (p.endsWith(".css")) return "text/css";
    if (p.endsWith(".png")) return "image/png";
    if (p.endsWith(".woff2")) return "font/woff2";
    return "text/plain";
  }
}
