package com.rusttv.browser;

public final class RustCore {
    private static final boolean LOADED;

    static {
        boolean ok;
        try {
            System.loadLibrary("tvbrowser_core");
            initEngine();
            ok = true;
        } catch (UnsatisfiedLinkError e) {
            ok = false;
        }
        LOADED = ok;
    }

    private RustCore() {}

    public static boolean isLoaded() {
        return LOADED;
    }

    private static native void initEngine();
    public static native int shouldBlockRequest(String url, String pageHost, boolean blockMedia);
    public static native String sanitizeUrl(String rawInput);
    public static native String extractHost(String url);
    public static native int addCustomRules(String rawRules);
    public static native long getBlockedCount();
    public static native int getRuleCount();
    public static native int getMemoryLevel();
    public static native String getMemoryStats();
    public static native String getLiteScript();
}

