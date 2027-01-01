package com.liujin.remote;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/** Page backdrop selection and the white/silver/gray/black theme preference. */
final class BackgroundStyle {
    static final String MODE_SIMPLE = "simple";
    static final String MODE_DEVELOPER = "developer";
    static final String THEME_WHITE = "white";
    static final String THEME_SILVER = "silver";
    static final String THEME_GRAY = "gray";
    static final String THEME_BLACK = "black";
    static final String THEME_SYSTEM = "system";
    static final int COLOR_WHITE = 0;
    static final int COLOR_SILVER = 1;
    static final int COLOR_GRAY = 2;
    static final int COLOR_BLACK = 3;
    private static final String PREFS = "liujin_background";
    private static final String KEY_MODE = "mode";
    private static final String KEY_THEME = "theme";
    private static final String KEY_SCHEMA = "theme_schema";
    private static final int SCHEMA = 2;

    private BackgroundStyle() {
    }

    static String mode(Context context) {
        String value = prefs(context).getString(KEY_MODE, MODE_SIMPLE);
        return MODE_DEVELOPER.equals(value) ? MODE_DEVELOPER : MODE_SIMPLE;
    }

    static boolean isDeveloper(Context context) {
        return MODE_DEVELOPER.equals(mode(context));
    }

    static void setMode(Context context, String mode) {
        prefs(context).edit()
                .putString(KEY_MODE, MODE_DEVELOPER.equals(mode)
                        ? MODE_DEVELOPER : MODE_SIMPLE)
                .apply();
    }

    /**
     * Migrates the old three-theme palette once: old gray becomes silver and
     * old black becomes gray. The new black value is only written afterwards,
     * so it is never confused with the old black preference.
     */
    static String themeChoice(Context context) {
        SharedPreferences preferences = prefs(context);
        int schema = preferences.getInt(KEY_SCHEMA, 1);
        String value = preferences.getString(KEY_THEME, THEME_SYSTEM);
        if (schema < SCHEMA) {
            String migrated = value;
            if (THEME_GRAY.equals(value)) {
                migrated = THEME_SILVER;
            } else if (THEME_BLACK.equals(value)) {
                migrated = THEME_GRAY;
            }
            preferences.edit()
                    .putString(KEY_THEME, migrated)
                    .putInt(KEY_SCHEMA, SCHEMA)
                    .apply();
            value = migrated;
        }
        if (THEME_WHITE.equals(value) || THEME_SILVER.equals(value)
                || THEME_GRAY.equals(value) || THEME_BLACK.equals(value)
                || THEME_SYSTEM.equals(value)) {
            return value;
        }
        return THEME_SYSTEM;
    }

    static void setThemeChoice(Context context, String theme) {
        prefs(context).edit()
                .putString(KEY_THEME, theme)
                .putInt(KEY_SCHEMA, SCHEMA)
                .apply();
    }

    /** The resolved simple-background theme: white, silver, gray or black. */
    static int resolvedColor(Context context) {
        String choice = themeChoice(context);
        if (THEME_WHITE.equals(choice)) {
            return COLOR_WHITE;
        }
        if (THEME_SILVER.equals(choice)) {
            return COLOR_SILVER;
        }
        if (THEME_GRAY.equals(choice)) {
            return COLOR_GRAY;
        }
        if (THEME_BLACK.equals(choice)) {
            return COLOR_BLACK;
        }
        int night = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES ? COLOR_BLACK : COLOR_WHITE;
    }

    static int themeIndex(String choice) {
        if (THEME_WHITE.equals(choice)) {
            return 0;
        }
        if (THEME_SILVER.equals(choice)) {
            return 1;
        }
        if (THEME_GRAY.equals(choice)) {
            return 2;
        }
        if (THEME_BLACK.equals(choice)) {
            return 3;
        }
        return 4;
    }

    static String themeValue(int index) {
        switch (index) {
            case 0:
                return THEME_WHITE;
            case 1:
                return THEME_SILVER;
            case 2:
                return THEME_GRAY;
            case 3:
                return THEME_BLACK;
            default:
                return THEME_SYSTEM;
        }
    }

    /** Outline colour over the gray and true-black backgrounds. */
    static boolean isSilverBorderTheme(Context context) {
        if (isDeveloper(context)) {
            return false;
        }
        int color = resolvedColor(context);
        return color == COLOR_GRAY || color == COLOR_BLACK;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
