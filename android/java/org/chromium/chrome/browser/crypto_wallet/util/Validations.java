/* Copyright (c) 2021 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. */

package org.chromium.chrome.browser.crypto_wallet.util;

import org.jni_zero.NativeMethods;

/** Wallet signing-message validation backed by Brave's Rust Android core. */
public class Validations {
    /**
     * True when a sign message contains characters that can make its preview disagree with the
     * bytes being signed: null bytes, line breaks, other non-printable ASCII, or non-ASCII.
     */
    public static boolean hasHiddenCharacters(String... values) {
        if (values == null) return false;
        for (String value : values) {
            if (value != null && !value.isEmpty()
                    && ValidationsJni.get().hasHiddenCharacters(value)) {
                return true;
            }
        }
        return false;
    }

    /** Display-only rendering compatible with desktop's unicodeEscape implementation. */
    public static String unicodeEscape(String str) {
        if (str == null) return "";
        return ValidationsJni.get().unicodeEscape(str);
    }

    @NativeMethods
    interface Natives {
        boolean hasHiddenCharacters(String value);
        String unicodeEscape(String value);
    }
}
