package com.rusttv.brave;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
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

/** Navegador Android TV: Chromium precompilado (System WebView) + Rust Core. */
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
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;

    private WebView web() { return tabs.get(current); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(17, 17, 17));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.addView(btn("<", v -> { if (web().canGoBack()) web().goBack(); }));
        bar.addView(btn(">", v -> { if (web().canGoForward()) web().goForward(); }));
        bar.addView(btn("R", v -> web().reload()));
        bar.addView(btn("Inicio", v -> web().loadUrl(HOME)));
        address = new EditText(this);
        address.setSingleLine(true);
        address.setTextColor(Color.WHITE);
        address.setHint("Buscar o escribir dirección");
        address.setOnEditorActionListener((v, id, e) -> { go(address.getText().toString()); return true; });
        bar.addView(address, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(btn("Ir", v -> go(address.getText().toString())));
        bar.addView(btn("+Pestana", v -> newTab(HOME)));
        bar.addView(btn("Desktop", v -> toggleDesktop()));
        root.addView(bar);

        status = new TextView(this);
        status.setTextColor(Color.LTGRAY);
        root.addView(status);

        container = new FrameLayout(this);
        root.addView(container, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        String start = HOME;
        Intent intent = getIntent();
        if (intent != null && intent.getData() != null) start = intent.getData().toString();
        newTab(start);
        updateStatus();
    }

    private Button btn(String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setFocusable(true);
        b.setOnClickListener(listener);
        return b;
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
        Toast.makeText(this, desktop ? "Modo desktop" : "Modo TV/movil", Toast.LENGTH_SHORT).show();
        updateStatus();
    }

    private void updateStatus() {
        int domains = 0;
        try { domains = RustCore.blockedDomainCount(); } catch (Throwable ignored) { }
        status.setText("Pestana " + (current + 1) + "/" + tabs.size()
            + "  |  anuncios/trackers bloqueados: " + blocked
            + "  |  Rust Core: " + domains + " dominios"
            + (desktop ? "  |  desktop" : ""));
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_DOWN: web().scrollBy(0, 300); return true;
                case KeyEvent.KEYCODE_DPAD_UP: web().scrollBy(0, -300); return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (getCurrentFocus() == web()) { web().scrollBy(-200, 0); return true; } break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (getCurrentFocus() == web()) { web().scrollBy(200, 0); return true; } break;
                case KeyEvent.KEYCODE_TAB:
                    if (tabs.size() > 1) showTab((current + 1) % tabs.size());
                    return true;
                default: break;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override public void onBackPressed() {
        if (customView != null) { web().getWebChromeClient().onHideCustomView(); return; }
        if (web().canGoBack()) { web().goBack(); return; }
        if (tabs.size() > 1) {
            WebView old = tabs.remove(current);
            old.destroy();
            showTab(Math.max(0, current - 1));
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onPause() { super.onPause(); for (WebView w : tabs) w.onPause(); }
    @Override protected void onResume() { super.onResume(); for (WebView w : tabs) w.onResume(); }
}
