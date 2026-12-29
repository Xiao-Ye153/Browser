package com.zhang.browser;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.webkit.*;
import android.widget.*;
import java.io.ByteArrayInputStream;
import java.util.*;

public class MainActivity extends Activity {
  static final String HOME = "https://www.google.com/";
  static final String[] ADS = {"doubleclick.net","googlesyndication.com","adnxs.com","popads.net","propellerads.com","taboola.com"};
  final List<WebView> tabs = new ArrayList<>();
  WebView web; FrameLayout box, root; EditText bar; ProgressBar progress; SharedPreferences sp;
  View full; WebChromeClient.CustomViewCallback fullCb;

  @Override protected void onCreate(Bundle s) {
    super.onCreate(s);
    sp = getSharedPreferences("data", 0);
    root = new FrameLayout(this);
    LinearLayout col = new LinearLayout(this); col.setOrientation(1);
    col.setFitsSystemWindows(true);

    bar = new EditText(this);
    bar.setSingleLine(); bar.setHint("Cari di Google atau ketik alamat");
    bar.setSelectAllOnFocus(true); bar.setImeOptions(EditorInfo.IME_ACTION_GO);
    bar.setInputType(0x11);
    bar.setOnEditorActionListener((v, a, e) -> { go(bar.getText().toString()); return true; });
    col.addView(bar);
    col.addView(row(new String[]{"Semua","Gambar","Video"}, i -> search(new String[]{"","&udm=2","&tbm=vid"}[i])));
    progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    col.addView(progress, -1, 8);
    box = new FrameLayout(this);
    col.addView(box, new LinearLayout.LayoutParams(-1, 0, 1));
    col.addView(row(new String[]{"◀","▶","⌂","⟳","Tab","⋮"}, i -> {
      if (i == 0 && web.canGoBack()) web.goBack();
      if (i == 1 && web.canGoForward()) web.goForward();
      if (i == 2) web.loadUrl(HOME);
      if (i == 3) web.reload();
      if (i == 4) tabMenu();
      if (i == 5) mainMenu();
    }));
    root.addView(col); setContentView(root);
    Uri u = getIntent().getData();
    newTab(u == null ? HOME : u.toString());
  }

  interface Pick { void on(int i); }
  LinearLayout row(String[] names, Pick p) {
    LinearLayout r = new LinearLayout(this);
    for (int i = 0; i < names.length; i++) {
      final int n = i;
      Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
      b.setText(names[i]); b.setOnClickListener(v -> p.on(n));
      r.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
    }
    return r;
  }

  void go(String t) {
    t = t.trim();
    if (t.isEmpty()) return;
    if (!t.startsWith("http://") && !t.startsWith("https://"))
      t = (t.contains(".") && !t.contains(" ")) ? "https://" + t : HOME + "search?q=" + Uri.encode(t);
    web.loadUrl(t); bar.clearFocus(); web.requestFocus();
    ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(bar.getWindowToken(), 0);
  }

  void search(String type) {
    String q = null;
    Uri u = Uri.parse(String.valueOf(web.getUrl()));
    if (u.isHierarchical() && String.valueOf(u.getHost()).contains("google.")) q = u.getQueryParameter("q");
    if (q == null) q = bar.getText().toString().startsWith("http") ? "" : bar.getText().toString();
    if (q.isEmpty()) { bar.requestFocus(); return; }
    web.loadUrl(HOME + "search?q=" + Uri.encode(q) + type);
  }

  void newTab(String url) {
    WebView w = new WebView(this);
    WebSettings s = w.getSettings();
    s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
    s.setBuiltInZoomControls(true); s.setDisplayZoomControls(false);
    if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(true);
    w.setWebViewClient(new WebViewClient() {
      @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
        String h = String.valueOf(r.getUrl().getHost());
        for (String a : ADS) if (h.equals(a) || h.endsWith("." + a))
          return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
        return null;
      }
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        String sc = String.valueOf(r.getUrl().getScheme());
        if (sc.startsWith("http")) return false;
        if (sc.equals("mailto") || sc.equals("tel") || sc.equals("market"))
          try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) {}
        return true;
      }
      @Override public void onPageStarted(WebView v, String u, Bitmap f) { if (v == web) bar.setText(u); }
      @Override public void onPageFinished(WebView v, String u) { save("history", u); }
    });
    w.setWebChromeClient(new WebChromeClient() {
      @Override public void onProgressChanged(WebView v, int p) {
        if (v == web) { progress.setProgress(p); progress.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE); }
      }
      @Override public void onShowCustomView(View v, CustomViewCallback cb) {
        full = v; fullCb = cb; v.setBackgroundColor(0xff000000); root.addView(v);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
      }
      @Override public void onHideCustomView() { exitFull(); }
    });
    w.setDownloadListener((u, ua, cd, mime, len) -> {
      try {
        if (Build.VERSION.SDK_INT < 29) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); return; }
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(u));
        r.addRequestHeader("User-Agent", ua);
        String ck = CookieManager.getInstance().getCookie(u);
        if (ck != null) r.addRequestHeader("Cookie", ck);
        r.setNotificationVisibility(1);
        r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, URLUtil.guessFileName(u, cd, mime));
        ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
        Toast.makeText(this, "Mengunduh…", 0).show();
      } catch (Exception e) { Toast.makeText(this, "Gagal mengunduh", 0).show(); }
    });
    tabs.add(w); show(w); w.loadUrl(url);
  }

  void show(WebView w) {
    web = w; box.removeAllViews(); box.addView(w);
    bar.setText(w.getUrl()); progress.setVisibility(View.INVISIBLE);
  }

  void list(String title, String[] items, Pick p) {
    new AlertDialog.Builder(this).setTitle(title).setItems(items, (d, i) -> p.on(i)).show();
  }

  void tabMenu() {
    String[] n = new String[tabs.size() + 2];
    for (int i = 0; i < tabs.size(); i++) n[i] = (tabs.get(i) == web ? "● " : "") + (tabs.get(i).getTitle() == null ? "Tab" : tabs.get(i).getTitle());
    n[tabs.size()] = "+ Tab baru"; n[tabs.size() + 1] = "✕ Tutup tab ini";
    list("Tab", n, i -> {
      if (i < tabs.size()) show(tabs.get(i));
      else if (i == tabs.size()) newTab(HOME);
      else {
        WebView old = web; tabs.remove(old); box.removeAllViews(); old.destroy();
        if (tabs.isEmpty()) newTab(HOME); else show(tabs.get(tabs.size() - 1));
      }
    });
  }

  void mainMenu() {
    list("Menu", new String[]{"Simpan bookmark","Bookmark","Riwayat","Hapus riwayat"}, i -> {
      if (i == 0) { save("marks", web.getUrl()); Toast.makeText(this, "Tersimpan", 0).show(); }
      if (i == 1) urls("Bookmark", "marks");
      if (i == 2) urls("Riwayat", "history");
      if (i == 3) { sp.edit().remove("history").apply(); web.clearHistory(); }
    });
  }

  void urls(String title, String key) {
    String raw = sp.getString(key, "");
    if (raw.isEmpty()) { Toast.makeText(this, "Masih kosong", 0).show(); return; }
    String[] a = raw.split("\n");
    list(title, a, i -> web.loadUrl(a[i]));
  }

  void save(String key, String url) {
    if (url == null) return;
    List<String> a = new ArrayList<>(Arrays.asList(sp.getString(key, "").split("\n")));
    a.remove(url); a.remove(""); a.add(0, url);
    if (a.size() > 100) a = a.subList(0, 100);
    sp.edit().putString(key, String.join("\n", a)).apply();
  }

  void exitFull() {
    if (full == null) return;
    root.removeView(full); full = null; fullCb.onCustomViewHidden();
    getWindow().getDecorView().setSystemUiVisibility(0);
  }

  @Override public void onBackPressed() {
    if (full != null) exitFull(); else if (web.canGoBack()) web.goBack(); else super.onBackPressed();
  }
}
