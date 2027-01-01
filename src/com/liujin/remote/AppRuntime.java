package com.liujin.remote;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/**
 * Owns the user-controlled software runtime flag. Feature preferences stay
 * intact while the flag is off; background components consult this flag so
 * turning it off stops both foreground services and scheduled restarts.
 */
final class AppRuntime {
    private static final String PREFS = "liujin_runtime";
    private static final String KEY_RUNNING = "running";
    private static final String KEY_RESUME_REMOTE = "resume_remote";

    private AppRuntime() {
    }

    static boolean isRunning(Context context) {
        return prefs(context).getBoolean(KEY_RUNNING, false);
    }

    static boolean consumeResumeRemote(Context context) {
        SharedPreferences prefs = prefs(context);
        boolean resume = prefs.getBoolean(KEY_RESUME_REMOTE, false);
        if (resume) {
            prefs.edit().putBoolean(KEY_RESUME_REMOTE, false).apply();
        }
        return resume;
    }

    static void activate(Context context) {
        activate(context, true);
    }

    static void activate(Context context, boolean startLan) {
        prefs(context).edit()
                .putBoolean(KEY_RUNNING, true)
                .putBoolean(KEY_RESUME_REMOTE, false)
                .apply();
        PrivilegeGuardService.sync(context);
        if (startLan) {
            LanRemoteService.sync(context);
        }
    }

    static void suspend(Context context, boolean resumeRemote) {
        prefs(context).edit()
                .putBoolean(KEY_RUNNING, false)
                .putBoolean(KEY_RESUME_REMOTE, resumeRemote)
                .apply();
        context.stopService(new Intent(context, ShizukuPairingService.class));
        PrivilegeGuardService.sync(context);
        LanRemoteService.sync(context);
    }

    /** Stops services left over from an earlier process when the switch is off. */
    static void enforceStopped(Context context) {
        if (isRunning(context)) {
            return;
        }
        context.stopService(new Intent(context, LanRemoteService.class));
        context.stopService(new Intent(context, PrivilegeGuardService.class));
        context.stopService(new Intent(context, ShizukuPairingService.class));
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
