package com.rusttv.brave;

/**
 * Puente al Rust Core. La carga nativa es tolerante a fallos: si la .so no
 * carga (ABI, alineacion, extraccion), la app sigue con un fallback Java
 * simple y nunca crashea por la libreria.
 */
public final class RustCore {
    private static final boolean AVAILABLE;
    static {
        boolean ok = false;
        try {
            System.loadLibrary("brave_android_rust_core");
            ok = true;
        } catch (Throwable ignored) {
            ok = false;
        }
        AVAILABLE = ok;
    }

    private RustCore() {}

    public static boolean isAvailable() { return AVAILABLE; }

    private static native boolean nativeShouldBlock(String url, String pageUrl);
    private static native int nativeBlockedDomainCount();

    private static final String[] FALLBACK_DOMAINS = {
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "google-analytics.com", "googletagmanager.com", "facebook.net",
        "connect.facebook.net", "adservice.google.com", "amazon-adsystem.com",
        "scorecardresearch.com", "outbrain.com", "taboola.com",
        "criteo.com", "pubmatic.com", "rubiconproject.com",
        "adsrvr.org", "adnxs.com", "moatads.com", "quantserve.com"
    };

    public static boolean shouldBlock(String url, String pageUrl) {
        if (AVAILABLE) {
            try { return nativeShouldBlock(url, pageUrl == null ? "" : pageUrl); }
            catch (Throwable ignored) { /* cae al fallback */ }
        }
        return fallbackShouldBlock(url, pageUrl);
    }

    public static int blockedDomainCount() {
        if (AVAILABLE) {
            try { return nativeBlockedDomainCount(); }
            catch (Throwable ignored) { /* cae al fallback */ }
        }
        return FALLBACK_DOMAINS.length;
    }

    private static String hostOf(String url) {
        if (url == null) return "";
        String u = url.toLowerCase();
        int i = u.indexOf("://");
        if (i >= 0) u = u.substring(i + 3);
        int end = u.length();
        for (char c : new char[] {'/', '?', '#', ':'}) {
            int j = u.indexOf(c);
            if (j >= 0 && j < end) end = j;
        }
        return u.substring(0, end);
    }

    private static boolean fallbackShouldBlock(String url, String pageUrl) {
        String host = hostOf(url);
        if (host.isEmpty()) return false;
        if (host.equals(hostOf(pageUrl))) return false; // first-party
        for (String d : FALLBACK_DOMAINS) {
            if (host.equals(d) || host.endsWith("." + d)) return true;
        }
        return false;
    }
}
