package com.liujin.remote;

import android.Manifest;
import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.app.admin.DevicePolicyManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Declares the app's user-controllable permission gates and owns the two-key
 * rule: a capability is usable only while the OS has granted it AND the user
 * has left this app's own switch on.
 *
 * Contacts, telephony/SMS, microphone, camera and clipboard permissions are
 * intentionally never declared or requested here.
 */
final class PermissionManager {
    static final int KIND_RUNTIME = 0;
    static final int KIND_SPECIAL = 1;
    static final int KIND_ADVANCED = 2;
    static final int KIND_SELF_START = 3;
    static final String ADV_DEVICE_ADMIN = "com.liujin.remote.ADV_DEVICE_ADMIN";
    static final String ADV_NOTIFICATION_LISTENER =
            "com.liujin.remote.ADV_NOTIFICATION_LISTENER";
    static final String ADV_ASSOCIATED_START =
            "com.liujin.remote.ADV_ASSOCIATED_START";
    static final String ADV_ACCESSIBILITY = "com.liujin.remote.ADV_ACCESSIBILITY";
    static final String ASSOCIATED_START_PROCESSES =
            "com.liujin.remote,android,com.android.settings,com.google.android.gms";
    static final String PREFS = "liujin_permission_gates";
    private static final String KEY_PREFIX = "allow.";

    static final class Spec {
        final String name;
        final String title;
        final String description;
        final int kind;
        final int minSdk;
        final int maxSdk;
        boolean needsGoogleServices;

        Spec(String name, String title, String description, int kind,
             int minSdk, int maxSdk) {
            this.name = name;
            this.title = title;
            this.description = description;
            this.kind = kind;
            this.minSdk = minSdk;
            this.maxSdk = maxSdk;
        }
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final List<Spec> specs = new ArrayList<>();

    PermissionManager(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        buildSpecs();
    }

    List<Spec> specs() {
        return specs;
    }

    Spec find(String permission) {
        if (permission == null) {
            return null;
        }
        for (int i = 0; i < specs.size(); i++) {
            if (permission.equals(specs.get(i).name)) {
                return specs.get(i);
            }
        }
        return null;
    }

    boolean isSystemGranted(Spec spec) {
        if (spec == null) {
            return false;
        }
        if (spec.kind == KIND_RUNTIME || spec.kind == KIND_SELF_START) {
            return context.checkSelfPermission(spec.name)
                    == PackageManager.PERMISSION_GRANTED;
        }
        String n = spec.name;
        if (ADV_DEVICE_ADMIN.equals(n)) {
            DevicePolicyManager policy = (DevicePolicyManager)
                    context.getSystemService(Context.DEVICE_POLICY_SERVICE);
            return policy != null && policy.isAdminActive(
                    new ComponentName(context, AppDeviceAdminReceiver.class));
        }
        if (ADV_NOTIFICATION_LISTENER.equals(n)) {
            ComponentName component =
                    new ComponentName(context, AppNotificationListenerService.class);
            if (Build.VERSION.SDK_INT >= 27) {
                NotificationManager notifications = (NotificationManager)
                        context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (notifications != null
                        && notifications.isNotificationListenerAccessGranted(component)) {
                    return true;
                }
            }
            return isServiceEnabled("enabled_notification_listeners", component);
        }
        if (ADV_ASSOCIATED_START.equals(n)) {
            return prefs.getBoolean("associated_start.bound", false);
        }
        if (ADV_ACCESSIBILITY.equals(n)) {
            return isServiceEnabled("enabled_accessibility_services",
                    new ComponentName(context, AppAccessibilityService.class));
        }
        if (Manifest.permission.SYSTEM_ALERT_WINDOW.equals(n)) {
            return Settings.canDrawOverlays(context);
        }
        if (Manifest.permission.WRITE_SETTINGS.equals(n)) {
            return Settings.System.canWrite(context);
        }
        if (Manifest.permission.PACKAGE_USAGE_STATS.equals(n)) {
            AppOpsManager ops = (AppOpsManager) context.getSystemService(
                    Context.APP_OPS_SERVICE);
            if (ops == null) {
                return false;
            }
            int mode;
            if (Build.VERSION.SDK_INT >= 29) {
                mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(), context.getPackageName());
            } else {
                mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(), context.getPackageName());
            }
            return mode == AppOpsManager.MODE_ALLOWED;
        }
        if (Manifest.permission.MANAGE_EXTERNAL_STORAGE.equals(n)) {
            return Build.VERSION.SDK_INT >= 30
                    && Environment.isExternalStorageManager();
        }
        if (Manifest.permission.REQUEST_INSTALL_PACKAGES.equals(n)) {
            return Build.VERSION.SDK_INT >= 26
                    && context.getPackageManager().canRequestPackageInstalls();
        }
        if (Manifest.permission.SCHEDULE_EXACT_ALARM.equals(n)) {
            if (Build.VERSION.SDK_INT < 31) {
                return false;
            }
            AlarmManager alarm = (AlarmManager) context.getSystemService(
                    Context.ALARM_SERVICE);
            return alarm != null && alarm.canScheduleExactAlarms();
        }
        if (Manifest.permission.ACCESS_NOTIFICATION_POLICY.equals(n)) {
            NotificationManager notifications = (NotificationManager)
                    context.getSystemService(Context.NOTIFICATION_SERVICE);
            return notifications != null
                    && notifications.isNotificationPolicyAccessGranted();
        }
        if (Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS.equals(n)) {
            PowerManager power = (PowerManager) context.getSystemService(
                    Context.POWER_SERVICE);
            return power != null
                    && power.isIgnoringBatteryOptimizations(context.getPackageName());
        }
        return false;
    }

    boolean isEnabled(Spec spec) {
        return spec != null && prefs.getBoolean(KEY_PREFIX + spec.name, false);
    }

    void setEnabled(Spec spec, boolean enabled) {
        if (spec == null) {
            return;
        }
        prefs.edit().putBoolean(KEY_PREFIX + spec.name, enabled).apply();
    }

    /** Which privileged helper last successfully granted this permission. */
    String getGrantSource(Spec spec) {
        if (spec == null) {
            return "";
        }
        return prefs.getString("source." + spec.name, "");
    }

    void setGrantSource(Spec spec, String source) {
        if (spec == null) {
            return;
        }
        if (source == null || source.length() == 0) {
            prefs.edit().remove("source." + spec.name).apply();
        } else {
            prefs.edit().putString("source." + spec.name, source).apply();
        }
    }

    /**
     * App-level associated-start binding for this app + Android system +
     * Settings + Google Play services. The binding is recorded as soon as the
     * user explicitly turns this row on; it does not alter a vendor ROM's
     * private background-start whitelist, for which Android exposes no public
     * runtime permission API.
     */
    void bindAssociatedStart() {
        prefs.edit()
                .putBoolean("associated_start.bound", true)
                .putString("associated_start.processes", ASSOCIATED_START_PROCESSES)
                .apply();
    }

    /**
     * The single gate future app code must consult before accessing a
     * capability. Both the OS grant and the in-app switch must be present.
     */
    boolean canUse(String permission) {
        Spec spec = find(permission);
        return spec != null && isSystemGranted(spec) && isEnabled(spec);
    }

    boolean canUse(Spec spec) {
        return spec != null && isSystemGranted(spec) && isEnabled(spec);
    }

    Intent specialSettingsIntent(Spec spec) {
        Intent intent;
        Uri packageUri = Uri.parse("package:" + context.getPackageName());
        String n = spec.name;
        if (ADV_DEVICE_ADMIN.equals(n)) {
            ComponentName admin = new ComponentName(context, AppDeviceAdminReceiver.class);
            intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "授予设备管理员权限，用于本应用的权限管理。");
        } else if (ADV_NOTIFICATION_LISTENER.equals(n)) {
            intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        } else if (ADV_ACCESSIBILITY.equals(n)) {
            intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        } else if (Manifest.permission.SYSTEM_ALERT_WINDOW.equals(n)) {
            intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri);
        } else if (Manifest.permission.WRITE_SETTINGS.equals(n)) {
            intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, packageUri);
        } else if (Manifest.permission.PACKAGE_USAGE_STATS.equals(n)) {
            intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            intent.putExtra(Intent.EXTRA_PACKAGE_NAME, context.getPackageName());
        } else if (Manifest.permission.MANAGE_EXTERNAL_STORAGE.equals(n)) {
            intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    packageUri);
        } else if (Manifest.permission.REQUEST_INSTALL_PACKAGES.equals(n)) {
            intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri);
        } else if (Manifest.permission.SCHEDULE_EXACT_ALARM.equals(n)) {
            intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    packageUri);
        } else if (Manifest.permission.ACCESS_NOTIFICATION_POLICY.equals(n)) {
            intent = new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
        } else if (Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS.equals(n)) {
            intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    packageUri);
        } else {
            intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri);
        }
        return intent;
    }

    private boolean isServiceEnabled(String secureSetting, ComponentName component) {
        String value = Settings.Secure.getString(context.getContentResolver(), secureSetting);
        if (TextUtils.isEmpty(value)) {
            return false;
        }
        String full = component.flattenToString();
        String shortName = component.flattenToShortString();
        String[] entries = value.split(":");
        for (int i = 0; i < entries.length; i++) {
            if (full.equals(entries[i]) || shortName.equals(entries[i])) {
                return true;
            }
        }
        return false;
    }

    private void runtime(String name, String title, String description,
                         int minSdk, int maxSdk) {
        if (Build.VERSION.SDK_INT >= minSdk && Build.VERSION.SDK_INT <= maxSdk) {
            specs.add(new Spec(name, title, description, KIND_RUNTIME, minSdk, maxSdk));
        }
    }

    private void runtimeGoogle(String name, String title, String description,
                               int minSdk, int maxSdk) {
        if (Build.VERSION.SDK_INT >= minSdk && Build.VERSION.SDK_INT <= maxSdk) {
            Spec spec = new Spec(name, title, description, KIND_RUNTIME,
                    minSdk, maxSdk);
            spec.needsGoogleServices = true;
            specs.add(spec);
        }
    }

    private void selfStart(String name, String title, String description) {
        specs.add(new Spec(name, title, description, KIND_SELF_START, 24,
                Integer.MAX_VALUE));
    }

    private void special(String name, String title, String description, int minSdk) {
        if (Build.VERSION.SDK_INT >= minSdk) {
            specs.add(new Spec(name, title, description, KIND_SPECIAL, minSdk,
                    Integer.MAX_VALUE));
        }
    }

    private void advanced(String name, String title, String description, int minSdk) {
        if (Build.VERSION.SDK_INT >= minSdk) {
            specs.add(new Spec(name, title, description, KIND_ADVANCED, minSdk,
                    Integer.MAX_VALUE));
        }
    }

    private void buildSpecs() {
        // Normal install-time permission: granted automatically when declared,
        // while the in-app gate still decides whether AppBootReceiver may act.
        selfStart(Manifest.permission.RECEIVE_BOOT_COMPLETED, "自启动权限",
                "允许在开机完成后尝试启动本软件");

        // Location
        runtime(Manifest.permission.ACCESS_FINE_LOCATION, "精确位置",
                "允许获取本机的精确位置信息", 24, Integer.MAX_VALUE);
        runtime(Manifest.permission.ACCESS_COARSE_LOCATION, "大致位置",
                "允许获取本机的大致位置", 24, Integer.MAX_VALUE);
        runtime(Manifest.permission.ACCESS_BACKGROUND_LOCATION, "后台位置",
                "允许应用在后台时获取位置", 29, Integer.MAX_VALUE);

        // Files and media (microphone / camera are intentionally excluded)
        runtime(Manifest.permission.READ_EXTERNAL_STORAGE, "读取外部存储",
                "允许读取共享存储中的文件", 24, 32);
        runtime(Manifest.permission.WRITE_EXTERNAL_STORAGE, "写入外部存储",
                "允许写入和修改共享存储中的文件", 24, 28);
        runtime(Manifest.permission.READ_MEDIA_IMAGES, "读取图片",
                "允许读取设备中的图片", 33, Integer.MAX_VALUE);
        runtime(Manifest.permission.READ_MEDIA_VIDEO, "读取视频",
                "允许读取设备中的视频", 33, Integer.MAX_VALUE);
        runtime(Manifest.permission.READ_MEDIA_AUDIO, "读取音频",
                "允许读取设备中的音乐和音频文件", 33, Integer.MAX_VALUE);
        runtime(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED, "读取所选照片",
                "仅允许访问用户选中的照片和视频", 34, Integer.MAX_VALUE);
        runtime(Manifest.permission.ACCESS_MEDIA_LOCATION, "读取照片位置",
                "允许读取照片中的拍摄地点信息", 29, Integer.MAX_VALUE);

        // Activity and body sensors. Apps targeting Android 16+ (API 36)
        // must use the granular Health Connect permissions instead of the
        // deprecated BODY_SENSORS / BODY_SENSORS_BACKGROUND pair.
        runtime(Manifest.permission.ACTIVITY_RECOGNITION, "身体活动",
                "允许检测步行、跑步等身体活动", 29, Integer.MAX_VALUE);
        if (Build.VERSION.SDK_INT >= 36) {
            runtimeGoogle("android.permission.health.READ_HEART_RATE", "身体传感器",
                    "允许读取心率数据", 36, Integer.MAX_VALUE);
            runtimeGoogle("android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND",
                    "后台身体传感器", "允许在后台读取已授权的心率等健康数据", 36,
                    Integer.MAX_VALUE);
        } else {
            runtimeGoogle(Manifest.permission.BODY_SENSORS, "身体传感器",
                    "允许读取心率等身体数据", 24, Integer.MAX_VALUE);
            runtimeGoogle(Manifest.permission.BODY_SENSORS_BACKGROUND,
                    "后台身体传感器", "允许在后台读取身体数据", 33,
                    Integer.MAX_VALUE);
        }

        // Nearby devices and connectivity
        runtime(Manifest.permission.BLUETOOTH_SCAN, "扫描蓝牙设备",
                "允许扫描和发现附近的蓝牙设备", 31, Integer.MAX_VALUE);
        runtime(Manifest.permission.BLUETOOTH_CONNECT, "连接蓝牙设备",
                "允许连接和控制已配对的蓝牙设备", 31, Integer.MAX_VALUE);
        runtime(Manifest.permission.BLUETOOTH_ADVERTISE, "广播蓝牙设备",
                "允许向附近设备广播本机", 31, Integer.MAX_VALUE);
        runtime(Manifest.permission.NEARBY_WIFI_DEVICES, "附近 Wi-Fi 设备",
                "允许发现并连接附近的 Wi-Fi 设备", 33, Integer.MAX_VALUE);
        runtime(Manifest.permission.UWB_RANGING, "超宽带测距",
                "允许通过 UWB 测量设备间的距离", 31, Integer.MAX_VALUE);
        runtime(Manifest.permission.ACCESS_LOCAL_NETWORK, "本地网络",
                "允许访问同一局域网中的设备", 37, Integer.MAX_VALUE);

        // Notifications
        runtime(Manifest.permission.POST_NOTIFICATIONS, "发送通知",
                "允许向通知栏发布通知", 33, Integer.MAX_VALUE);

        // Special app access: granted in system settings, not by a normal
        // runtime dialog. These are user-visible access switches, not hidden
        // background services.
        special(Manifest.permission.SYSTEM_ALERT_WINDOW, "显示在其他应用上层",
                "允许悬浮窗显示在其他应用上方", 24);
        special(Manifest.permission.WRITE_SETTINGS, "修改系统设置",
                "允许修改亮度、铃声等系统设置", 24);
        special(Manifest.permission.MANAGE_EXTERNAL_STORAGE, "所有文件访问",
                "允许读取、修改和删除共享存储中的全部文件", 30);
        special(Manifest.permission.REQUEST_INSTALL_PACKAGES, "安装未知应用",
                "允许安装来自未知来源的应用", 26);
        special(Manifest.permission.SCHEDULE_EXACT_ALARM, "精确闹钟",
                "允许安排精确时间触发的闹钟或任务", 31);
        special(Manifest.permission.ACCESS_NOTIFICATION_POLICY, "勿扰模式访问",
                "允许切换勿扰模式并管理相关通知策略", 24);
        special(Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                "忽略电池优化", "允许将本软件加入电池优化白名单，减少后台限制", 24);

        // Advanced permissions: these grant or bind to system-level services.
        advanced(ADV_DEVICE_ADMIN, "设备管理员",
                "允许在系统页将本软件激活为设备管理员（不申请设备策略）", 24);
        advanced(ADV_NOTIFICATION_LISTENER, "设备和应用通知",
                "允许在系统授权后访问通知栏中的设备与应用通知", 24);
        advanced(Manifest.permission.PACKAGE_USAGE_STATS, "有权查看使用情况的应用",
                "允许查看应用使用记录和时长统计", 24);
        advanced(ADV_ACCESSIBILITY, "无障碍权限",
                "允许在系统设置中启用本软件的无障碍服务", 24);
        advanced(ADV_ASSOCIATED_START, "关联启动",
                "应用内绑定：流金远程、Android 系统、设置、Google Play 服务（系统白名单需手动设置）", 24);
    }
}
