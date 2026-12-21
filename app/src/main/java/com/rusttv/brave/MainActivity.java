package com.rusttv.brave;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

/** Navegador Android (telefono): Chromium precompilado (System WebView) + Rust Core. */
public class MainActivity extends Activity {
    private static final String HOME = "https://search.brave.com/";
    private static final String DESKTOP_UA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";
    private final List<WebView> tabs = new ArrayList<>();
    private int current = 0;
    private int blocked = 0;
    private boolean desktop = false;
    private FrameLayout container;
    private EditText address;
    private TextView status;
    private Button tabsBtn;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;

    private WebView web() { return tabs.isEmpty() ? null : tabs.get(Math.min(current, tabs.size() - 1)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        try { init(); } catch (Throwable e) { showFatal(e); }
    }

    private void showFatal(Throwable e) {
        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setBackgroundColor(Color.rgb(17, 17, 17));
        t.setPadding(32, 32, 32, 32);
        t.setText("BraveRust no pudo iniciar:\n\n" + e + "\n\n"
            + android.util.Log.getStackTraceString(e));
        setContentView(t);
    }

    private void init() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(17, 17, 17));

        status = new TextView(this);
        status.setTextColor(Color.LTGRAY);
        status.setTextSize(12);
        root.addView(status);

        container = new FrameLayout(this);
        root.addView(container, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(4, 4, 4, 4);
        bar.addView(btn("\u2039", v -> { if (web().canGoBack()) web().goBack(); }));
        bar.addView(btn("\u203a", v -> { if (web().canGoForward()) web().goForward(); }));
        address = new EditText(this);
        address.setSingleLine(true);
        address.setTextColor(Color.WHITE);
        address.setHint("Buscar o escribir direccion");
        address.setSelectAllOnFocus(true);
        address.setOnEditorActionListener((v, id, e) -> { go(address.getText().toString()); return true; });
        bar.addView(address, new LinearLayout.LayoutParams(0, dp(48), 1f));
        tabsBtn = btn("1", v -> showTabs());
        bar.addView(tabsBtn);
        bar.addView(btn("\u22ee", v -> showMenu()));
        root.addView(bar);
        setContentView(root);

        String start = HOME;
        Intent intent = getIntent();
        if (intent != null && intent.getData() != null) start = intent.getData().toString();
        final String startUrl = start;
        root.post(() -> {
            try { newTab(startUrl); }
            catch (Throwable e) { status.setText("Error al iniciar WebView: " + e); }
            updateStatus();
        });
        updateStatus();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private Button btn(String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setMinWidth(dp(48));
        b.setMinHeight(dp(48));
        b.setTextSize(18);
        b.setOnClickListener(listener);
        return b;
    }

    private void showMenu() {
        String[] items = {"Recargar", "Inicio", "Nueva pestana", "Cerrar pestana",
            desktop ? "Modo movil" : "Modo desktop", "Compartir enlace"};
        new AlertDialog.Builder(this).setTitle("BraveRust").setItems(items, (d, i) -> {
            switch (i) {
                case 0: web().reload(); break;
                case 1: web().loadUrl(HOME); break;
                case 2: newTab(HOME); break;
                case 3: closeTab(); break;
                case 4: toggleDesktop(); break;
                default:
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_TEXT, web().getUrl());
                    startActivity(Intent.createChooser(share, "Compartir"));
                    break;
            }
        }).show();
    }

    private void showTabs() {
        String[] items = new String[tabs.size() + 1];
        for (int i = 0; i < tabs.size(); i++) {
            String t = tabs.get(i).getTitle();
            items[i] = (i == current ? "\u25cf " : "") + (t == null || t.isEmpty() ? tabs.get(i).getUrl() : t);
        }
        items[tabs.size()] = "+ Nueva pestana";
        new AlertDialog.Builder(this).setTitle("Pestanas").setItems(items, (d, i) -> {
            if (i == tabs.size()) newTab(HOME); else showTab(i);
        }).show();
    }

    private void closeTab() {
        if (tabs.size() <= 1) { web().loadUrl(HOME); return; }
        WebView old = tabs.remove(current);
        old.destroy();
        showTab(Math.max(0, current - 1));
    }

    private void newTab(String url) {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(false);
        if (desktop) s.setUserAgentString(DESKTOP_UA);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, false);
        w.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                String url = req.getUrl().toString();
                String page = view.getUrl() == null ? "" : view.getUrl();
                try {
                    if (RustCore.shouldBlock(url, page)) {
                        blocked++;
                        runOnUiThread(() -> updateStatus());
                        return new WebResourceResponse("text/plain", "utf-8",
                            new ByteArrayInputStream(new byte[0]));
                    }
                } catch (Throwable ignored) { }
                return super.shouldInterceptRequest(view, req);
            }
            @Override public void onPageFinished(WebView view, String url) {
                if (view == web()) address.setText(url);
                updateStatus();
            }
        });
        w.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                customView = view; customCallback = callback;
                container.addView(view, new FrameLayout.LayoutParams(-1, -1));
                web().setVisibility(View.GONE);
            }
            @Override public void onHideCustomView() {
                if (customView != null) container.removeView(customView);
                customView = null;
                web().setVisibility(View.VISIBLE);
                if (customCallback != null) customCallback.onCustomViewHidden();
            }
            @Override public void onProgressChanged(WebView view, int progress) {
                if (view == web() && progress < 100) status.setText("Cargando " + progress + "%  |  bloqueados: " + blocked);
                else updateStatus();
            }
        });
        tabs.add(w);
        showTab(tabs.size() - 1);
        w.loadUrl(url);
    }

    private void showTab(int index) {
        current = index;
        container.removeAllViews();
        container.addView(web(), new FrameLayout.LayoutParams(-1, -1));
        if (web().getUrl() != null) address.setText(web().getUrl());
        web().requestFocus();
        updateStatus();
    }

    private void go(String input) {
        String q = input == null ? "" : input.trim();
        if (q.isEmpty()) return;
        if (!q.contains("://")) {
            if (q.contains(".") && !q.contains(" ")) q = "https://" + q;
            else q = "https://search.brave.com/search?q=" + Uri.encode(q);
        }
        web().loadUrl(q);
        web().requestFocus();
    }

    private void toggleDesktop() {
        desktop = !desktop;
        for (WebView w : tabs) {
            w.getSettings().setUserAgentString(desktop ? DESKTOP_UA : null);
            w.reload();
        }
        Toast.makeText(this, desktop ? "Modo desktop" : "Modo movil", Toast.LENGTH_SHORT).show();
        updateStatus();
    }

    private void updateStatus() {
        int domains = 0;
        try { domains = RustCore.blockedDomainCount(); } catch (Throwable ignored) { }
        if (tabsBtn != null) tabsBtn.setText(String.valueOf(tabs.size()));
        status.setText("Pestana " + (current + 1) + "/" + tabs.size()
            + "  |  anuncios/trackers bloqueados: " + blocked
            + "  |  Rust Core" + (RustCore.isAvailable() ? "" : " (fallback)") + ": " + domains + " dominios"
            + (desktop ? "  |  desktop" : ""));
    }

    @Override public void onBackPressed() {
        if (customView != null && web() != null) { web().getWebChromeClient().onHideCustomView(); return; }
        if (web() != null && web().canGoBack()) { web().goBack(); return; }
        if (tabs.size() > 1) { closeTab(); return; }
        super.onBackPressed();
    }

    @Override protected void onPause() { super.onPause(); for (WebView w : tabs) w.onPause(); }
    @Override protected void onResume() { super.onResume(); for (WebView w : tabs) w.onResume(); }
}
