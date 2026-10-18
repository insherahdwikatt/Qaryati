package com.qaryati.user;

import java.nio.charset.StandardCharsets;

/** BCrypt's actual input bound is bytes, not Java characters. */
public final class PasswordInput {
    private PasswordInput() {}
    public static boolean isSupported(String password) {
        return password != null && !password.isEmpty()
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
