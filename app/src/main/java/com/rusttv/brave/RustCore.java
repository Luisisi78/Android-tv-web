package com.rusttv.brave;
public final class RustCore {
    static { System.loadLibrary("brave_android_rust_core"); }
    private RustCore() {}
    public static native boolean shouldBlock(String url, String pageUrl);
    public static native int blockedDomainCount();
}
