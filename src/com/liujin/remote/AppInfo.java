package com.liujin.remote;

import android.content.Context;
import android.content.pm.PackageInfo;

/** Version helpers. Current four-part version: 6.38.89.228. */
final class AppInfo {
    private static final String FALLBACK_VERSION = "6.38.89.228";

    private AppInfo() {
    }

    static String versionName(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (info.versionName != null && info.versionName.length() > 0) {
                return info.versionName;
            }
        } catch (Exception ignored) {
        }
        return FALLBACK_VERSION;
    }

    static long versionCode(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                return info.getLongVersionCode();
            }
            return info.versionCode;
        } catch (Exception ignored) {
        return 113889228L;
        }
    }
}
