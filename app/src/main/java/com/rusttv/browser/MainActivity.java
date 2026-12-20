package com.rusttv.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.SslErrorHandler;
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
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class MainActivity extends Activity {
    private static final String HOME_URL = "https://lite.duckduckgo.com/lite/";
    private static final String PREFS = "tvbrowser_prefs";
    private static final String KEY_BOOKMARKS = "bookmarks";
    private static final String RULES_FILE = "custom_rules.txt";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36";

    private static final int MODE_NORMAL = 0;
    private static final int MODE_ECO = 1;
    private static final int MODE_TEXT = 2;
    private static final int MAX_TABS = 10;
    private static final byte[] EMPTY_BYTES = new byte[0];

    private static final class TabSnapshot {
        String url;
        String title;
        int scrollY;

        TabSnapshot(String url, String title) {
            this.url = url;
            this.title = title;
            this.scrollY = 0;
        }
    }

    private final List<TabSnapshot> tabs = new ArrayList<>();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private LinearLayout mainContainer;
    private LinearLayout toolbar;
    private FrameLayout fullscreenContainer;
    private EditText urlInput;
    private Button btnMode;
    private TextView statusBadge;
    private ProgressBar progressBar;
    private WebView webView;
    private CursorOverlayView cursorOverlay;

    private View customVideoView;
    private WebChromeClient.CustomViewCallback customVideoCallback;
    private int activeTab = 0;
    private int renderMode = MODE_NORMAL;
    private boolean desktopUa = false;
    private String defaultMobileUa = "";
    private volatile String currentHost = "";
    private int pendingScrollY = 0;
    private long lastBackPressMs = 0L;
    private long lastAutoTrimMs = 0L;
    private boolean cursorTipShown = false;

    private final Runnable memoryWatchTask = new Runnable() {
        @Override
        public void run() {
            if (RustCore.isLoaded() && webView != null) {
                int level = RustCore.getMemoryLevel();
                if (toolbar.getVisibility() == View.VISIBLE) {
                    statusBadge.setText(RustCore.getMemoryStats());
                }
                long now = System.currentTimeMillis();
                if (level >= 2 && (now - lastAutoTrimMs) > 15_000L) {
                    lastAutoTrimMs = now;
                    webView.clearCache(false);
                    webView.freeMemory();
                    Toast.makeText(MainActivity.this, "RAM crítica: caché liberada", Toast.LENGTH_SHORT).show();
                }
            }
            uiHandler.postDelayed(this, 4000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        tabs.add(new TabSnapshot(HOME_URL, "Inicio"));
        buildUi();
        configureWebView();
        loadCustomRulesAsync();

        String initial = HOME_URL;
        if (getIntent() != null && getIntent().getData() != null) {
            initial = sanitize(getIntent().getData().toString());
        }
        loadUrlInternal(initial);
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0F17);

        mainContainer = new LinearLayout(this);
        mainContainer.setOrientation(LinearLayout.VERTICAL);
        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setBackgroundColor(0xFF111827);
        int pad = dp(6);
        toolbar.setPadding(pad, dp(4), pad, dp(4));

        Button btnBack = makeButton("\u25C0", false);
        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (webView.canGoBack()) {
                    webView.goBack();
                }
            }
        });

        Button btnReload = makeButton("\u21BB", false);
        btnReload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                webView.reload();
            }
        });

        urlInput = new EditText(this);
        urlInput.setSingleLine(true);
        urlInput.setTextColor(Color.WHITE);
        urlInput.setHintTextColor(0xFF9CA3AF);
        urlInput.setHint("URL o búsqueda...");
        urlInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        urlInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        urlInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        urlInput.setPadding(dp(10), dp(6), dp(10), dp(6));
        urlInput.setBackground(makeInputBg());
        urlInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_GO
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    navigateFromBar();
                    return true;
                }
                return false;
            }
        });
        LinearLayout.LayoutParams urlLp = new LinearLayout.LayoutParams(
                0, dp(36), 1f);
        urlLp.setMargins(dp(4), 0, dp(4), 0);
        Button btnGo = makeButton("Ir", true);
        btnGo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                navigateFromBar();
            }
        });

        btnMode = makeButton("N", false);
        btnMode.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cycleRenderMode();
            }
        });

        Button btnMenu = makeButton("\u2630", false);
        btnMenu.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openMenuDialog();
            }
        });

        statusBadge = new TextView(this);
        statusBadge.setTextColor(0xFF9CA3AF);
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        statusBadge.setTypeface(Typeface.MONOSPACE);
        statusBadge.setSingleLine(true);
        statusBadge.setPadding(dp(6), 0, dp(2), 0);
        statusBadge.setText(RustCore.isLoaded() ? "Rust OK" : "Sin Rust");

        toolbar.addView(btnBack, btnLp());
        toolbar.addView(btnReload, btnLp());
        toolbar.addView(urlInput, urlLp);
        toolbar.addView(btnGo, btnLp());
        toolbar.addView(btnMode, btnLp());
        toolbar.addView(btnMenu, btnLp());
        toolbar.addView(statusBadge, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout webContainer = new FrameLayout(this);

        webView = new WebView(this);
        webView.setBackgroundColor(0xFF0B0F17);
        webView.setFocusable(false);
        webView.setFocusableInTouchMode(false);
        webContainer.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        cursorOverlay = new CursorOverlayView(this);
        cursorOverlay.attach(webView, new Runnable() {
            @Override
            public void run() {
                showToolbar(false);
            }
        });
        webContainer.addView(cursorOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgressTintList(ColorStateList.valueOf(0xFFEA580C));
        progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF1F2937));
        progressBar.setVisibility(View.GONE);
        webContainer.addView(progressBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.TOP));

        mainContainer.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mainContainer.addView(webContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        fullscreenContainer = new FrameLayout(this);
        fullscreenContainer.setBackgroundColor(Color.BLACK);
        fullscreenContainer.setVisibility(View.GONE);

        root.addView(mainContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(fullscreenContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        btnGo.requestFocus();
    }

    private void configureWebView() {
        WebSettings s = webView.getSettings();
        defaultMobileUa = s.getUserAgentString();

        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(false);
        s.setGeolocationEnabled(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSaveFormData(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setTextZoom(110);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);

        if (Build.VERSION.SDK_INT >= 23) {
            s.setOffscreenPreRaster(false);
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (RustCore.isLoaded() && !request.isForMainFrame()) {
                    String url = request.getUrl().toString();
                    boolean eco = (renderMode != MODE_NORMAL);
                    int action = RustCore.shouldBlockRequest(url, currentHost, eco);
                    if (action == 1) {
                        return emptyResponse("text/plain");
                    } else if (action == 2) {
                        return emptyResponse("text/css");
                    }
                }
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleNavigation(request.getUrl().toString());
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleNavigation(url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                currentHost = RustCore.isLoaded() ? RustCore.extractHost(url) : "";
                if (urlInput != null && !urlInput.hasFocus()) {
                    urlInput.setText(url);
                }
                TabSnapshot tab = tabs.get(activeTab);
                tab.url = url;
                String title = view.getTitle();
                if (!TextUtils.isEmpty(title)) {
                    tab.title = title;
                }
                if (renderMode != MODE_TEXT && RustCore.isLoaded()) {
                    String js = RustCore.getLiteScript();
                    if (!TextUtils.isEmpty(js)) {
                        view.evaluateJavascript(js, null);
                    }
                }
                if (pendingScrollY > 0) {
                    final int y = pendingScrollY;
                    pendingScrollY = 0;
                    view.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (webView != null) {
                                webView.scrollTo(0, y);
                            }
                        }
                    }, 180);
                }
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress >= 100) {
                    progressBar.setVisibility(View.GONE);
                } else {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                }
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customVideoView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customVideoView = view;
                customVideoCallback = callback;
                cursorOverlay.hideCursor();
                mainContainer.setVisibility(View.GONE);
                fullscreenContainer.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                fullscreenContainer.setVisibility(View.VISIBLE);
            }

            @Override
            public void onHideCustomView() {
                exitFullscreenVideo();
            }
        });
    }

    private boolean handleNavigation(String url) {
        if (TextUtils.isEmpty(url)) {
            return true;
        }
        String lower = url.toLowerCase();
        if (lower.startsWith("intent://") || lower.startsWith("market://") || lower.startsWith("tel:") || lower.startsWith("mailto:")) {
            return true;
        }
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            if (RustCore.isLoaded()) {
                String clean = RustCore.sanitizeUrl(url);
                if (!clean.equals(url)) {
                    currentHost = RustCore.extractHost(clean);
                    webView.loadUrl(clean);
                    return true;
                }
                currentHost = RustCore.extractHost(url);
            }
            return false;
        }
        return true;
    }

    private WebResourceResponse emptyResponse(String mime) {
        return new WebResourceResponse(
                mime,
                "utf-8",
                200,
                "OK",
                Collections.<String, String>emptyMap(),
                new ByteArrayInputStream(EMPTY_BYTES));
    }

    private void navigateFromBar() {
        String raw = urlInput.getText().toString();
        String target = sanitize(raw);
        hideKeyboard();
        loadUrlInternal(target);
        enterCursorMode();
    }

    private String sanitize(String raw) {
        if (RustCore.isLoaded()) {
            return RustCore.sanitizeUrl(raw);
        }
        String t = raw == null ? "" : raw.trim();
        if (t.isEmpty()) return HOME_URL;
        if (t.startsWith("http://") || t.startsWith("https://")) return t;
        return "https://" + t;
    }

    private void loadUrlInternal(String url) {
        currentHost = RustCore.isLoaded() ? RustCore.extractHost(url) : "";
        tabs.get(activeTab).url = url;
        urlInput.setText(url);
        webView.loadUrl(url);
    }

    private void cycleRenderMode() {
        renderMode = (renderMode + 1) % 3;
        WebSettings s = webView.getSettings();
        if (renderMode == MODE_NORMAL) {
            btnMode.setText("N");
            s.setJavaScriptEnabled(true);
            s.setLoadsImagesAutomatically(true);
            s.setBlockNetworkImage(false);
            Toast.makeText(this, "Modo Normal (AdBlock activo)", Toast.LENGTH_SHORT).show();
        } else if (renderMode == MODE_ECO) {
            btnMode.setText("E");
            s.setJavaScriptEnabled(true);
            s.setLoadsImagesAutomatically(false);
            s.setBlockNetworkImage(true);
            Toast.makeText(this, "Modo Eco (sin imágenes ni fuentes)", Toast.LENGTH_SHORT).show();
        } else {
            btnMode.setText("T");
            s.setJavaScriptEnabled(false);
            s.setLoadsImagesAutomatically(false);
            s.setBlockNetworkImage(true);
            Toast.makeText(this, "Modo Texto (sin JS, RAM mínima)", Toast.LENGTH_SHORT).show();
        }
        webView.reload();
    }

    private void showToolbar(boolean focusUrl) {
        cursorOverlay.stopAll();
        toolbar.setVisibility(View.VISIBLE);
        if (RustCore.isLoaded()) {
            statusBadge.setText(RustCore.getMemoryStats());
        }
        if (focusUrl) {
            urlInput.requestFocus();
        } else {
            btnMode.requestFocus();
        }
    }

    private void enterCursorMode() {
        hideKeyboard();
        View focused = getCurrentFocus();
        if (focused != null) {
            focused.clearFocus();
        }
        toolbar.setVisibility(View.GONE);
        cursorOverlay.showCursor();
        if (!cursorTipShown) {
            cursorTipShown = true;
            Toast.makeText(this, "Cursor activo. Sube al borde superior para abrir la barra", Toast.LENGTH_LONG).show();
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && urlInput != null) {
            imm.hideSoftInputFromWindow(urlInput.getWindowToken(), 0);
        }
    }

    private void exitFullscreenVideo() {
        if (customVideoView == null) return;
        fullscreenContainer.removeView(customVideoView);
        fullscreenContainer.setVisibility(View.GONE);
        mainContainer.setVisibility(View.VISIBLE);
        customVideoView = null;
        if (customVideoCallback != null) {
            customVideoCallback.onCustomViewHidden();
            customVideoCallback = null;
        }
    }

    private void openMenuDialog() {
        String uaLabel = desktopUa ? "Cambiar a User-Agent Móvil ligero" : "Cambiar a User-Agent Escritorio";
        int ruleCount = RustCore.isLoaded() ? RustCore.getRuleCount() : 0;
        String[] options = new String[]{
                "Nueva pestaña (" + tabs.size() + "/" + MAX_TABS + ")",
                "Cambiar o cerrar pestañas",
                "Marcadores",
                "Guardar página actual en marcadores",
                uaLabel,
                "Importar lista AdBlock por URL (" + ruleCount + " reglas)",
                "Pegar reglas AdBlock manuales",
                "Limpiar caché y RAM ahora",
                "Inicio (DuckDuckGo Lite)",
                "Ocultar barra (Modo Cursor)"
        };

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("RustTV Browser")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            createNewTab();
                            break;
                        case 1:
                            openTabsDialog();
                            break;
                        case 2:
                            openBookmarksDialog();
                            break;
                        case 3:
                            saveCurrentBookmark();
                            break;
                        case 4:
                            toggleUserAgent();
                            break;
                        case 5:
                            openImportRulesUrlDialog();
                            break;
                        case 6:
                            openPasteRulesDialog();
                            break;
                        case 7:
                            webView.clearCache(true);
                            webView.freeMemory();
                            Toast.makeText(this, "Caché y memoria liberadas", Toast.LENGTH_SHORT).show();
                            break;
                        case 8:
                            loadUrlInternal(HOME_URL);
                            enterCursorMode();
                            break;
                        case 9:
                            enterCursorMode();
                            break;
                    }
                })
                .show();
    }

    private void saveActiveTabSnapshot() {
        TabSnapshot cur = tabs.get(activeTab);
        String url = webView.getUrl();
        if (!TextUtils.isEmpty(url)) {
            cur.url = url;
        }
        String title = webView.getTitle();
        if (!TextUtils.isEmpty(title)) {
            cur.title = title;
        }
        cur.scrollY = webView.getScrollY();
    }

    private void createNewTab() {
        saveActiveTabSnapshot();
        if (tabs.size() >= MAX_TABS) {
            Toast.makeText(this, "Máximo " + MAX_TABS + " pestañas ligeras", Toast.LENGTH_LONG).show();
            return;
        }
        tabs.add(new TabSnapshot(HOME_URL, "Nueva pestaña"));
        activeTab = tabs.size() - 1;
        pendingScrollY = 0;
        webView.clearHistory();
        loadUrlInternal(HOME_URL);
        showToolbar(true);
    }
    private void openTabsDialog() {
        saveActiveTabSnapshot();
        String[] labels = new String[tabs.size()];
        for (int i = 0; i < tabs.size(); i++) {
            TabSnapshot t = tabs.get(i);
            String mark = (i == activeTab) ? "\u25B6 " : "";
            String name = TextUtils.isEmpty(t.title) ? t.url : t.title;
            if (name.length() > 38) name = name.substring(0, 38) + "...";
            labels[i] = mark + (i + 1) + ". " + name;
        }

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Pestañas congeladas (1 WebView)")
                .setItems(labels, (dialog, which) -> switchToTab(which))
                .setNeutralButton("Cerrar actual", (d, w) -> closeActiveTab())
                .show();
    }

    private void switchToTab(int index) {
        if (index < 0 || index >= tabs.size() || index == activeTab) return;
        activeTab = index;
        TabSnapshot t = tabs.get(activeTab);
        pendingScrollY = t.scrollY;
        webView.clearHistory();
        loadUrlInternal(t.url);
        enterCursorMode();
    }

    private void closeActiveTab() {
        if (tabs.size() <= 1) {
            tabs.get(0).url = HOME_URL;
            tabs.get(0).title = "Inicio";
            tabs.get(0).scrollY = 0;
            loadUrlInternal(HOME_URL);
            return;
        }
        tabs.remove(activeTab);
        if (activeTab >= tabs.size()) {
            activeTab = tabs.size() - 1;
        }
        TabSnapshot t = tabs.get(activeTab);
        pendingScrollY = t.scrollY;
        webView.clearHistory();
        loadUrlInternal(t.url);
    }

    private void toggleUserAgent() {
        desktopUa = !desktopUa;
        webView.getSettings().setUserAgentString(desktopUa ? DESKTOP_UA : defaultMobileUa);
        Toast.makeText(this, desktopUa ? "User-Agent: Escritorio" : "User-Agent: Móvil", Toast.LENGTH_SHORT).show();
        webView.reload();
    }
    private List<String[]> loadBookmarks() {
        List<String[]> list = new ArrayList<>();
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        String raw = sp.getString(KEY_BOOKMARKS, "");
        if (TextUtils.isEmpty(raw)) {
            list.add(new String[]{"DuckDuckGo Lite", "https://lite.duckduckgo.com/lite/"});
            list.add(new String[]{"Wikipedia ES", "https://es.m.wikipedia.org/"});
            list.add(new String[]{"GitHub", "https://github.com/"});
            return list;
        }
        for (String line : raw.split("\n")) {
            int sep = line.indexOf('\t');
            if (sep > 0 && sep + 1 < line.length()) {
                list.add(new String[]{line.substring(0, sep), line.substring(sep + 1)});
            }
        }
        return list;
    }

    private void saveBookmarks(List<String[]> list) {
        StringBuilder sb = new StringBuilder();
        for (String[] entry : list) {
            sb.append(entry[0].replace('\n', ' ').replace('\t', ' '))
                    .append('\t')
                    .append(entry[1].replace('\n', ' ').replace('\t', ' '))
                    .append('\n');
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_BOOKMARKS, sb.toString()).apply();
    }

    private void saveCurrentBookmark() {
        String url = webView.getUrl();
        if (TextUtils.isEmpty(url)) return;
        String title = webView.getTitle();
        if (TextUtils.isEmpty(title)) title = url;
        List<String[]> list = loadBookmarks();
        list.add(new String[]{title, url});
        saveBookmarks(list);
        Toast.makeText(this, "Guardado en marcadores", Toast.LENGTH_SHORT).show();
    }

    private void openBookmarksDialog() {
        final List<String[]> list = loadBookmarks();
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            labels[i] = list.get(i)[0];
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Marcadores")
                .setItems(labels, (d, which) -> {
                    loadUrlInternal(list.get(which)[1]);
                    enterCursorMode();
                })
                .show();
    }

    private void openPasteRulesDialog() {
        final EditText input = new EditText(this);
        input.setHint("ej: ads.ejemplo.com o ||tracker.net^");
        input.setMinLines(4);
        input.setTextColor(Color.WHITE);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Pegar reglas AdBlock")
                .setView(input)
                .setPositiveButton("Añadir", (d, w) -> {
                    String txt = input.getText().toString();
                    int added = RustCore.isLoaded() ? RustCore.addCustomRules(txt) : 0;
                    appendRulesToDisk(txt);
                    Toast.makeText(this, "Reglas añadidas: " + added, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void openImportRulesUrlDialog() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("https://.../hosts.txt");
        input.setTextColor(Color.WHITE);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Importar lista hosts / AdBlock")
                .setView(input)
                .setPositiveButton("Descargar", (d, w) -> downloadRulesAsync(input.getText().toString().trim()))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void downloadRulesAsync(final String urlStr) {
        if (!urlStr.startsWith("http://") && !urlStr.startsWith("https://")) {
            Toast.makeText(this, "URL inválida", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "Descargando lista...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            HttpURLConnection conn = null;
            StringBuilder sb = new StringBuilder();
            try {
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(10_000);
                conn.setReadTimeout(15_000);
                InputStream is = conn.getInputStream();
                BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                String line;
                int lines = 0;
                while ((line = br.readLine()) != null && lines < 50_000 && sb.length() < 4_000_000) {
                    sb.append(line).append('\n');
                    lines++;
                }
                br.close();
                final String raw = sb.toString();
                final int added = RustCore.isLoaded() ? RustCore.addCustomRules(raw) : 0;
                appendRulesToDisk(raw);
                runOnUiThread(() -> Toast.makeText(
                        MainActivity.this,
                        "Lista aplicada (+" + added + " dominios)",
                        Toast.LENGTH_LONG).show());
            } catch (final Exception e) {
                runOnUiThread(() -> Toast.makeText(
                        MainActivity.this,
                        "Error al descargar lista",
                        Toast.LENGTH_SHORT).show());
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private void appendRulesToDisk(String raw) {
        if (TextUtils.isEmpty(raw)) return;
        File f = new File(getFilesDir(), RULES_FILE);
        try (FileOutputStream fos = new FileOutputStream(f, true)) {
            fos.write(raw.getBytes(StandardCharsets.UTF_8));
            fos.write('\n');
        } catch (Exception ignored) {
        }
    }

    private void loadCustomRulesAsync() {
        final File f = new File(getFilesDir(), RULES_FILE);
        if (!f.exists() || !RustCore.isLoaded()) return;
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                String line;
                int lines = 0;
                while ((line = br.readLine()) != null && lines < 50_000 && sb.length() < 4_000_000) {
                    sb.append(line).append('\n');
                    lines++;
                }
                RustCore.addCustomRules(sb.toString());
            } catch (Exception ignored) {
            }
        }).start();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        int action = event.getAction();

        if (customVideoView != null) {
            if (code == KeyEvent.KEYCODE_BACK && action == KeyEvent.ACTION_UP) {
                exitFullscreenVideo();
                return true;
            }
            return super.dispatchKeyEvent(event);
        }

        if (code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_BOOKMARK) {
            if (action == KeyEvent.ACTION_UP) {
                if (toolbar.getVisibility() == View.VISIBLE) {
                    enterCursorMode();
                } else {
                    showToolbar(false);
                }
            }
            return true;
        }

        if (toolbar.getVisibility() == View.VISIBLE) {
            if (code == KeyEvent.KEYCODE_DPAD_DOWN && action == KeyEvent.ACTION_DOWN) {
                enterCursorMode();
                return true;
            }
            return super.dispatchKeyEvent(event);
        }

        if (code == KeyEvent.KEYCODE_DPAD_UP
                || code == KeyEvent.KEYCODE_DPAD_DOWN
                || code == KeyEvent.KEYCODE_DPAD_LEFT
                || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            return cursorOverlay.handleDpadKey(event);
        }

        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
            if (action == KeyEvent.ACTION_UP) {
                cursorOverlay.clickAtCursor();
            }
            return true;
        }

        return super.dispatchKeyEvent(event);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (customVideoView != null) {
            exitFullscreenVideo();
            return;
        }
        if (toolbar.getVisibility() == View.VISIBLE) {
            enterCursorMode();
            return;
        }
        if (webView.canGoBack()) {
            webView.goBack();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastBackPressMs < 2000L) {
            super.onBackPressed();
        } else {
            lastBackPressMs = now;
            Toast.makeText(this, "Pulsa Atrás otra vez para salir", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (webView == null) return;
        if (level >= TRIM_MEMORY_RUNNING_MODERATE) {
            webView.clearCache(false);
        }
        if (level >= TRIM_MEMORY_RUNNING_CRITICAL || level >= TRIM_MEMORY_COMPLETE) {
            webView.freeMemory();
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (webView != null) {
            webView.clearCache(false);
            webView.freeMemory();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus && cursorOverlay != null) {
            cursorOverlay.stopAll();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        uiHandler.removeCallbacks(memoryWatchTask);
        if (cursorOverlay != null) {
            cursorOverlay.stopAll();
        }
        if (webView != null) {
            webView.onPause();
            webView.pauseTimers();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) {
            webView.onResume();
            webView.resumeTimers();
        }
        uiHandler.post(memoryWatchTask);
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacks(memoryWatchTask);
        if (webView != null) {
            ViewGroup parent = (ViewGroup) webView.getParent();
            if (parent != null) parent.removeView(webView);
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.clearHistory();
            webView.removeAllViews();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private Button makeButton(String label, boolean accent) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setMinimumWidth(dp(38));
        b.setMinWidth(dp(38));
        b.setMinimumHeight(dp(36));
        b.setMinHeight(dp(36));
        b.setPadding(dp(8), dp(2), dp(8), dp(2));
        b.setFocusable(true);
        b.setBackground(makeButtonBg(accent));
        return b;
    }

    private LinearLayout.LayoutParams btnLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        lp.setMargins(dp(2), 0, dp(2), 0);
        return lp;
    }

    private StateListDrawable makeButtonBg(boolean accent) {
        int baseColor = accent ? 0xFFEA580C : 0xFF1F2937;
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(accent ? 0xFFF97316 : 0xFF374151);
        focused.setCornerRadius(dp(6));
        focused.setStroke(dp(2), 0xFFFDBA74);

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(baseColor);
        normal.setCornerRadius(dp(6));

        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_focused}, focused);
        sld.addState(new int[]{android.R.attr.state_pressed}, focused);
        sld.addState(new int[]{}, normal);
        return sld;
    }

    private StateListDrawable makeInputBg() {
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(0xFF1F2937);
        focused.setCornerRadius(dp(6));
        focused.setStroke(dp(2), 0xFFEA580C);

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(0xFF1F2937);
        normal.setCornerRadius(dp(6));
        normal.setStroke(dp(1), 0xFF374151);

        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_focused}, focused);
        sld.addState(new int[]{}, normal);
        return sld;
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}

