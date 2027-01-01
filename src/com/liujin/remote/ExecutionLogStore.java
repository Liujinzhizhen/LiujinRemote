package com.liujin.remote;

import android.content.Context;

/**
 * Shared log-card cache. LanRemoteService refreshes it every five seconds
 * while the execution master switch is on, so the cache continues to advance
 * even when MainActivity is paused in the background.
 */
final class ExecutionLogStore {
    private static final Object LOCK = new Object();
    private static volatile String text = "";
    private static volatile long updatedAt;

    private ExecutionLogStore() {
    }

    static void refresh(Context context) {
        String value = "";
        if (LanRemoteConfig.isEnabled(context) && LanRemoteConfig.allowControl(context)) {
            String recent = DiagLog.recentEventsText(5);
            value = recent == null ? "" : recent;
        }
        synchronized (LOCK) {
            text = value;
            updatedAt = System.currentTimeMillis();
        }
    }

    static String getText() {
        synchronized (LOCK) {
            return text;
        }
    }

    static long getUpdatedAt() {
        synchronized (LOCK) {
            return updatedAt;
        }
    }
}
