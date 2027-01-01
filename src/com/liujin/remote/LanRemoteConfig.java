package com.liujin.remote;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.SecureRandom;

/** Local preferences for the opt-in LAN remote service. */
final class LanRemoteConfig {
    static final String PREFS = "liujin_lan";
    static final int DEFAULT_PORT = 18765;
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_ALLOW_CONTROL = "allow_control";
    private static final String KEY_TOKEN = "token";
    private static final Object TOKEN_LOCK = new Object();

    private LanRemoteConfig() {
    }

    static boolean isEnabled(Context context) {
        return AppRuntime.isRunning(context)
                && prefs(context).getBoolean(KEY_ENABLED, false);
    }

    static void setEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    static boolean allowControl(Context context) {
        return AppRuntime.isRunning(context)
                && prefs(context).getBoolean(KEY_ALLOW_CONTROL, false);
    }

    static void setAllowControl(Context context, boolean allowed) {
        prefs(context).edit().putBoolean(KEY_ALLOW_CONTROL, allowed).apply();
    }

    static String getOrCreateToken(Context context) {
        synchronized (TOKEN_LOCK) {
            SharedPreferences prefs = prefs(context);
            String token = prefs.getString(KEY_TOKEN, "");
            if (token != null && token.length() >= 32) {
                return token;
            }
            token = newToken();
            prefs.edit().putString(KEY_TOKEN, token).commit();
            return token;
        }
    }

    static String regenerateToken(Context context) {
        synchronized (TOKEN_LOCK) {
            String token = newToken();
            prefs(context).edit().putString(KEY_TOKEN, token).commit();
            return token;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        char[] hex = "0123456789ABCDEF".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 0xFF;
            out[i * 2] = hex[value >>> 4];
            out[i * 2 + 1] = hex[value & 0x0F];
        }
        return new String(out);
    }
}
