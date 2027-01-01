package com.liujin.remote;

import android.app.ActivityManager;
import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;

import java.util.List;

/**
 * Internal state container for the auxiliary page. Its names and keys are
 * intentionally opaque and it is never exported through an intent filter.
 */
final class Z8 {
    private static final String S = "lj_internal";
    private static final String K = "f7";
    // Developer options generally start off. Only the options the user
    // explicitly asked to start on (the LAN icon, the Statement icon and the
    // disclaimer master switch) default to true; future options must default
    // to false unless the user explicitly requests otherwise.
    private static final String H = "hb2";
    private static final String U = "ul";
    private static final String HT = "ht";
    private static final String HP = "hp";
    // The settings-page LAN icon is hidden by default.
    private static final String HL = "hl";
    private static final String HST = "hide_statement";
    private static final String SW = "sw";
    private static final String HN = "hn";
    // Motion-effect opt-outs. The keys store "motion disabled" so every one
    // defaults to false (effects on) on a fresh install.
    private static final String DH = "dh";
    private static final String DT = "dt";
    private static final String DP = "dp";
    private static final String DS = "ds";
    private static final String DN = "dn";
    private static final String DD = "dd";
    private static final String DO = "do";
    // Orientation opt-outs. "disabled" means the app is locked to the other
    // orientation. Both default to false, so both orientations are allowed.
    private static final String DL = "disable_landscape";
    private static final String DPORT = "disable_portrait";
    private static final String DEFAULTS_REV = "defaults_rev";
    private static final int DEFAULTS_REV_PORTRAIT = 2;
    private static final String DA_ACK = "disclaimer_ack";
    private static final String DA_SUPPRESS = "disclaimer_popups_off";

    private Z8() {
    }

    static int aGoal() {
        return 15;
    }

    static int bGoal() {
        return 25;
    }

    static String stamp() {
        return new java.text.SimpleDateFormat("yyyy:MM:dd",
                java.util.Locale.US).format(new java.util.Date());
    }

    static boolean insideB(int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) {
            return false;
        }
        // Second unlock step: the white ring in the bottom-right corner of the
        // settings page. On the 1260x2800 reference layout this is centred at
        // about (1124, 2642) with a radius of about 135 px.
        float dx = x - width * 0.89206f;
        float dy = y - height * 0.94375f;
        float radius = width * 0.1075f;
        return dx * dx + dy * dy <= radius * radius;
    }

    static boolean has(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(K, false);
    }

    static void clearEntry(Context context) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().remove(K).apply();
    }

    static void save(Context context) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(K, true).apply();
    }

    static String label() {
        if (L10n.isEnglish()) {
            return "Developer mode";
        }
        return new String(new char[]{0x5F00, 0x53D1, 0x8005, 0x6A21, 0x5F0F});
    }

    static boolean hideBackground(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(H, false);
    }

    static void setHideBackground(Context context, boolean enabled) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(H, enabled).apply();
    }

    static boolean unrestrictedPermissions(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(U, false);
    }

    static void setUnrestrictedPermissions(Context context, boolean enabled) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(U, enabled).apply();
    }

    static boolean hideTerminalIcon(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(HT, false);
    }

    static void setHideTerminalIcon(Context context, boolean hidden) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(HT, hidden).apply();
    }

    static boolean hidePermissionsIcon(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(HP, false);
    }

    static void setHidePermissionsIcon(Context context, boolean hidden) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(HP, hidden).apply();
    }

    static boolean hideLanIcon(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(HL, true);
    }

    static void setHideLanIcon(Context context, boolean hidden) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(HL, hidden).apply();
    }

    /** Hide the Statement tab inside the megaphone dialog by default. */
    static boolean hideStatementOption(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(HST, true);
    }

    static void setHideStatementOption(Context context, boolean hidden) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(HST, hidden).apply();
    }

    static boolean swipePages(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(SW, false);
    }

    static void setSwipePages(Context context, boolean enabled) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(SW, enabled).apply();
    }

    static boolean hideNavigationBar(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(HN, false);
    }

    /**
     * Hiding the navigation bar always turns on swipe page switching. Turning
     * the bar back on keeps swipe on until the user turns it off explicitly.
     */
    static void setHideNavigationBar(Context context, boolean hidden) {
        android.content.SharedPreferences.Editor editor = context
                .getSharedPreferences(S, Context.MODE_PRIVATE).edit()
                .putBoolean(HN, hidden);
        if (hidden) {
            editor.putBoolean(SW, true);
        }
        editor.apply();
    }

    static boolean pageMotionDisabled(Context context, int page) {
        switch (page) {
            case 0:
                return homeMotionDisabled(context);
            case 1:
                return terminalMotionDisabled(context);
            case 2:
                return permissionsMotionDisabled(context);
            case 3:
                return settingsMotionDisabled(context);
            default:
                return false;
        }
    }

    static void setPageMotionDisabled(Context context, int page, boolean disabled) {
        String key;
        switch (page) {
            case 0:
                key = DH;
                break;
            case 1:
                key = DT;
                break;
            case 2:
                key = DP;
                break;
            case 3:
                key = DS;
                break;
            default:
                return;
        }
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(key, disabled).apply();
    }

    /**
     * True when an entering/leaving page transition should be skipped. The
     * transition belongs to both pages, so either page's opt-out makes that
     * switch instant. Page 1 is the future execution/Terminal page; its
     * preference is already persisted so future content can honor it too.
     */
    static boolean pageTransitionMotionEnabled(Context context,
                                               int fromPage, int toPage) {
        return !pageMotionDisabled(context, fromPage)
                && !pageMotionDisabled(context, toPage);
    }

    static boolean homeMotionDisabled(Context context) {
        return getDisable(context, DH);
    }

    static boolean terminalMotionDisabled(Context context) {
        return getDisable(context, DT);
    }

    static boolean permissionsMotionDisabled(Context context) {
        return getDisable(context, DP);
    }

    static boolean settingsMotionDisabled(Context context) {
        return getDisable(context, DS);
    }

    static boolean navMotionDisabled(Context context) {
        return getDisable(context, DN);
    }

    static void setNavMotionDisabled(Context context, boolean disabled) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(DN, disabled).apply();
    }

    static boolean dialogMotionDisabled(Context context) {
        return getDisable(context, DD);
    }

    static void setDialogMotionDisabled(Context context, boolean disabled) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(DD, disabled).apply();
    }

    /**
     * Defuses the "disable other motion" option. This is deliberately a
     * separate preference: it is not a master switch and never changes the
     * six page/navigation/dialog category switches.
     */
    static boolean otherMotionDisabled(Context context) {
        return getDisable(context, DO);
    }

    static void setOtherMotionDisabled(Context context, boolean disabled) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(DO, disabled).apply();
    }

    static boolean landscapeDisabled(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(DL, true);
    }

    static boolean portraitDisabled(Context context) {
        return getDisable(context, DPORT);
    }

    /**
     * Disabling landscape enables portrait. If portrait had been disabled, it
     * is switched back on so the two opt-outs can never both be active.
     */
    static void setLandscapeDisabled(Context context, boolean disabled) {
        android.content.SharedPreferences.Editor editor = context
                .getSharedPreferences(S, Context.MODE_PRIVATE).edit()
                .putBoolean(DL, disabled);
        if (disabled) {
            editor.putBoolean(DPORT, false);
        }
        editor.apply();
    }

    /** Disabling portrait enables landscape and clears a landscape opt-out. */
    static void setPortraitDisabled(Context context, boolean disabled) {
        android.content.SharedPreferences.Editor editor = context
                .getSharedPreferences(S, Context.MODE_PRIVATE).edit()
                .putBoolean(DPORT, disabled);
        if (disabled) {
            editor.putBoolean(DL, false);
        }
        editor.apply();
    }

    /** Repairs an impossible both-disabled state from older/corrupt data. */
    static void normalizeOrientation(Context context) {
        android.content.SharedPreferences prefs = context
                .getSharedPreferences(S, Context.MODE_PRIVATE);
        // This update turns the "disable landscape" option on by default.
        // Apply it once so existing installations receive the new default;
        // later manual changes by the user are preserved.
        if (prefs.getInt(DEFAULTS_REV, 0) < DEFAULTS_REV_PORTRAIT) {
            prefs.edit()
                    .putBoolean(DL, true)
                    .putBoolean(DPORT, false)
                    .putInt(DEFAULTS_REV, DEFAULTS_REV_PORTRAIT)
                    .apply();
        }
        if (prefs.getBoolean(DL, false) && prefs.getBoolean(DPORT, false)) {
            prefs.edit().putBoolean(DPORT, false).apply();
        }
    }

    /**
     * Applies the developer orientation policy to an Activity. Both options
     * off returns control to the system (portrait and landscape allowed).
     */
    static void applyOrientation(Activity activity) {
        normalizeOrientation(activity);
        int desired;
        if (landscapeDisabled(activity)) {
            desired = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        } else if (portraitDisabled(activity)) {
            desired = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        } else {
            desired = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        }
        if (activity.getRequestedOrientation() != desired) {
            try {
                activity.setRequestedOrientation(desired);
            } catch (RuntimeException ignored) {
                // Some multi-window or system-controlled states reject an
                // orientation request; keep the preference and try next resume.
            }
        }
    }

    static boolean disclaimerAcknowledged(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(DA_ACK, false);
    }

    static void setDisclaimerAcknowledged(Context context, boolean acknowledged) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(DA_ACK, acknowledged).apply();
    }

    /**
     * Master switch for automatic disclaimer popups. On by default, so no
     * launch (including the first one) shows the modal notice while the
     * Statement stays reachable from its own entry. Turning it off restores
     * the normal first-launch and subsequent-launch reminders.
     */
    static boolean disclaimerSuppressed(Context context) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(DA_SUPPRESS, true);
    }

    static void setDisclaimerSuppressed(Context context, boolean suppressed) {
        context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .edit().putBoolean(DA_SUPPRESS, suppressed).apply();
    }

    private static boolean getDisable(Context context, String key) {
        return context.getSharedPreferences(S, Context.MODE_PRIVATE)
                .getBoolean(key, false);
    }

    static void applyRecents(Context context) {
        boolean hide = hideBackground(context);
        try {
            ActivityManager manager =
                    (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager == null) {
                return;
            }
            List<ActivityManager.AppTask> tasks = manager.getAppTasks();
            for (int i = 0; i < tasks.size(); i++) {
                tasks.get(i).setExcludeFromRecents(hide);
            }
        } catch (RuntimeException ignored) {
            // Devices that restrict task controls keep the preference only.
        }
    }
}
