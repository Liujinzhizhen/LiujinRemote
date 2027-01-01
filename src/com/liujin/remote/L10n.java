package com.liujin.remote;

import android.content.Context;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runtime English layer for the many strings that are built in Java rather
 * than loaded from resources. The language preference is stored as
 * zh-CN/en-US in liujin_settings; the Activity configuration is wrapped in
 * MainActivity.attachBaseContext so regular resource strings switch too.
 */
final class L10n {
    static final String PREFS = "liujin_settings";
    static final String KEY = "internet_language";
    private static volatile boolean english;
    private static final Map<String, String> EXACT = new HashMap<>();

    private static void m(String zh, String en) {
        EXACT.put(zh, en);
    }

    static {
        // System / shell / notification strings
        m("流金远程", "Liujin Remote");
        m("蓝发猫耳少女插画", "Blue-haired cat-eared girl illustration");
        m("流金远程头像", "Liujin Remote avatar");
        m("手机电脑 无线访问", "Phone & PC · Wireless access");
        m("安卓WINDOWS 无线连接", "Android ↔ Windows · Wireless connection");
        m("首页", "Home");
        m("终端", "Terminal");
        m("权限管理", "Permissions");
        m("设置", "Settings");
        m("安装包校验失败：签名不一致，已停止运行",
                "Integrity check failed: signature mismatch. The app has stopped.");
        m("终端页面背景图", "Terminal page background");
        m("权限管理页面背景图", "Permissions page background");
        m("设置页面背景图", "Settings page background");
        m("作者:流金至臻", "Author: Liujin Zhizhen");
        m("前往更新", "Check for updates");
        m("当前已是最新版本", "You're on the latest version");
        m("作者头像", "Author avatar");
        m("流金远程设备管理员", "Liujin Remote device administrator");
        m("用于权限管理页的「设备管理员」开关。",
                "Used for the \"Device administrator\" switch on the Permissions page.");
        m("用于权限管理页的「无障碍权限」开关；本服务不读取、不保存、不发送任何界面内容。",
                "Used for the \"Accessibility\" switch on the Permissions page. This service does not read, store, or send any screen content.");
        m("互联网语言设置", "Language settings");

        // Permission page headings, groups and request cards
        m("权限管理", "Permissions");
        m("只有系统已授权且右侧开关开启时，软件才可以使用对应权限；关闭开关后软件一律不使用该权限。",
                "A permission can only be used when the system has granted it and its switch is on. When a switch is off, the app never uses that permission.");
        m("应用权限", "App permissions");
        m("高级权限", "Advanced permissions");
        m("适配 Shizuku 与 Shevery；检测到 Shevery 时直接发起权限申请",
                "Works with Shizuku and Shevery; requests permission directly when Shevery is detected");
        m("打开开发者选项，开启 USB / 无线调试",
                "Open Developer options and enable USB / wireless debugging");
        m("通过 su 申请 Root 授权；需要已安装 su / Magisk",
                "Request Root access through su; su / Magisk must be installed");
        m("展开", "Expand");
        m("收起", "Collapse");
        m("权限", "permission");
        m("检测中…", "Checking…");
        m("申请", "Request");
        m("检查守护权限…", "Checking guard permission…");
        m("Shizuku 级守护程序", "Shizuku-level guard");
        m("是否启用守护程序：持续检查 Shizuku 权限与连接，并自动尝试恢复",
                "Enable the guard to continuously check Shizuku permission and connection, and try to restore them automatically");
        m("ADB 级守护程序", "ADB-level guard");
        m("是否启用守护程序：持续检查 ADB / 无线调试状态，进程退出后尝试恢复",
                "Enable the guard to continuously check ADB / wireless debugging status and try to restore it if the process stops");
        m("Root 级守护程序", "Root-level guard");
        m("是否启用守护程序：通过 su 定期检查 Root 权限并尝试恢复守护服务",
                "Enable the guard to check Root access through su periodically and try to restart the guard service");

        // Dynamic status values
        m("已拥有权限", "Granted");
        m("未拥有权限", "Not granted");
        m("未检测到 Shizuku / Shevery", "Shizuku / Shevery not detected");
        m("ADB 已开启 · 无线调试已开启", "ADB on · Wireless debugging on");
        m("ADB 已开启", "ADB on");
        m("ADB 未开启", "ADB off");
        m("正在申请 Root…", "Requesting Root…");
        m("已获得 Root 权限", "Root access granted");
        m("检测到 su，可申请授权", "su detected · Root access can be requested");
        m("未检测到 Root", "Root not detected");
        m("已启用 · 同等级守护中", "Enabled · Guard active");
        m("已启用 · 权限暂不可用，正在尝试恢复",
                "Enabled · Permission unavailable, trying to restore");
        m("可用 · 尚未启用", "Available · Not enabled");
        m("需要谷歌服务", "Requires Google Play services");

        // Request / elevation toasts
        m("Shevery / Shizuku 授权成功", "Shevery / Shizuku permission granted");
        m("Shevery / Shizuku 授权被拒绝", "Shevery / Shizuku permission denied");
        m("未检测到可用的 Shizuku / Shevery", "No available Shizuku / Shevery found");
        m("无法打开 Shizuku 官网", "Cannot open the Shizuku website");
        m("Shizuku / Shevery 服务尚未连接，请先启动服务",
                "Shizuku / Shevery service is not connected. Start the service first.");
        m("已获得 Shizuku / Shevery 授权", "Shizuku / Shevery permission granted");
        m("授权已被拒绝且不再询问，请在 Shevery / Shizuku 的授权管理中开启",
                "Permission was denied permanently. Enable it in Shevery / Shizuku permission management.");
        m("无法发起 Shizuku / Shevery 权限申请",
                "Unable to request Shizuku / Shevery permission");
        m("未检测到 Root：设备没有 su / Magisk",
                "Root not detected: no su / Magisk on this device");
        m("Root 申请未通过或设备未 Root",
                "Root request was denied or the device is not rooted");
        m("正在用 Root 模式开启 Shizuku…", "Starting Shizuku via Root…");
        m("Shizuku 服务已启动，请点申请授权",
                "Shizuku service started. Tap Request to grant access.");
        m("Shizuku 开启失败", "Failed to start Shizuku");
        m("ADB 权限开启成功", "ADB access enabled");
        m("ADB 权限开启失败", "Failed to enable ADB access");
        m("没有可用的 Shizuku 或 Root 权限",
                "No Shizuku or Root access is available");
        m("无法打开系统权限设置页面",
                "Cannot open the system permission settings page");
        m("Shizuku 服务已启动，请点申请授权",
                "Shizuku service started. Tap Request to grant access.");

        // Group cards
        m("定位", "Location");
        m("照片、音频与文件", "Photos, audio & files");
        m("运动与身体数据", "Activity & body data");
        m("附近连接", "Nearby devices");
        m("通知与提醒", "Notifications & reminders");
        m("悬浮窗与系统设置", "Overlay & system settings");
        m("设备与后台管理", "Device & background management");
        m("其他权限", "Other permissions");
        m("查看设备所在位置，包含三种定位权限",
                "Access the device location, including three location permissions");
        m("读取图片、视频、音频和文件，包含相关系统权限",
                "Read photos, videos, audio and files through the related system permissions");
        m("识别身体活动，读取身体与后台传感器数据",
                "Detect physical activity and read body and background sensor data");
        m("连接附近的蓝牙、Wi-Fi、UWB 与本地网络设备",
                "Connect to nearby Bluetooth, Wi-Fi, UWB and local network devices");
        m("发送通知，设置精确闹钟与勿扰模式",
                "Send notifications and set exact alarms and Do Not Disturb mode");
        m("显示悬浮窗，修改系统设置",
                "Display overlays and modify system settings");
        m("管理文件、安装应用与后台运行",
                "Manage files, install apps and run in the background");
        m("其他相关权限", "Other related permissions");

        // Copy / language chooser / common dialog buttons
        m("复制 ADB 代码", "Copy ADB commands");
        m("复制失败：剪贴板不可用", "Copy failed: clipboard unavailable");
        m("ADB 指令", "ADB commands");
        m("ADB 代码已复制", "ADB commands copied");
        m("复制失败", "Copy failed");
        m("语言切换", "Language");
        m("互联网", "Internet");
        m("请选择语言：", "Choose a language:");
        m("取消", "Cancel");
        m("确定", "OK");
        m("已选择：", "Selected: ");
        m("请求 ADB 权限 · 指令代码", "Request ADB access · Command");
        m("使用 Shizuku 模式开启 ADB", "Use Shizuku");
        m("使用 Root 模式开启 ADB", "Use Root");
        m("使用 Shizuku/Root 模式开启 ADB", "Use Shizuku/Root");
        m("使用 Shizuku 模式开启 ADB", "Enable ADB via Shizuku");
        m("使用特殊权限开启 Shizuku", "Enable Shizuku with elevated access");
        m("是否使用已拥有的 ADB / Root 模式开启 Shizuku？",
                "Enable Shizuku using an available ADB / Root mode?");
        m("使用所选模式开启 Shizuku", "Confirm");
        m("跳转系统权限设置", "Settings");
        m("使用 ADB 模式开启 Shizuku", "Enable Shizuku via ADB");
        m("我知道了", "Got it");
        m("使用特殊权限开启", "Enable with elevated access");
        m("使用所选模式开启", "Confirm");
        m("Shizuku（已拥有）", "Shizuku (available)");
        m("Shizuku（未拥有）", "Shizuku (not available)");
        m("ADB（未拥有）", "ADB (not available)");
        m("Root（未拥有）", "Root (not available)");
        m("无此权限", "Permission not available");
        m("ADB（已拥有 · 查看指令）", "ADB (available · view commands)");
        m("Root（已拥有）", "Root (available)");
        m("该权限没有对应的 ADB shell 指令。",
                "This permission has no matching ADB shell command.");
        m("授予设备管理员权限，用于本应用的权限管理。",
                "Grants device administrator access for this app's permission management.");

        // Permission titles and descriptions (PermissionManager)
        m("自启动权限", "Auto-start");
        m("允许在开机完成后尝试启动本软件",
                "Allow the app to try to start after the device finishes booting");
        m("精确位置", "Precise location");
        m("允许获取本机的精确位置信息",
                "Allow access to the device's precise location");
        m("大致位置", "Approximate location");
        m("允许获取本机的大致位置",
                "Allow access to the device's approximate location");
        m("后台位置", "Background location");
        m("允许应用在后台时获取位置",
                "Allow the app to access location in the background");
        m("读取外部存储", "Read external storage");
        m("允许读取共享存储中的文件",
                "Allow reading files in shared storage");
        m("写入外部存储", "Write external storage");
        m("允许写入和修改共享存储中的文件",
                "Allow writing and modifying files in shared storage");
        m("读取图片", "Read photos");
        m("允许读取设备中的图片", "Allow reading photos on the device");
        m("读取视频", "Read videos");
        m("允许读取设备中的视频", "Allow reading videos on the device");
        m("读取音频", "Read audio");
        m("允许读取设备中的音乐和音频文件",
                "Allow reading music and audio files on the device");
        m("读取所选照片", "Read selected photos");
        m("仅允许访问用户选中的照片和视频",
                "Allow access only to the photos and videos selected by the user");
        m("读取照片位置", "Read photo location");
        m("允许读取照片中的拍摄地点信息",
                "Allow reading the location where photos were taken");
        m("身体活动", "Physical activity");
        m("允许检测步行、跑步等身体活动",
                "Allow detecting physical activity such as walking and running");
        m("身体传感器", "Body sensors");
        m("允许读取心率数据", "Allow reading heart rate data");
        m("后台身体传感器", "Background body sensors");
        m("允许在后台读取已授权的心率等健康数据",
                "Allow reading authorized health data such as heart rate in the background");
        m("允许读取心率等身体数据", "Allow reading body data such as heart rate");
        m("允许在后台读取身体数据", "Allow reading body data in the background");
        m("扫描蓝牙设备", "Scan Bluetooth devices");
        m("允许扫描和发现附近的蓝牙设备",
                "Allow scanning for and discovering nearby Bluetooth devices");
        m("连接蓝牙设备", "Connect Bluetooth devices");
        m("允许连接和控制已配对的蓝牙设备",
                "Allow connecting to and controlling paired Bluetooth devices");
        m("广播蓝牙设备", "Advertise Bluetooth devices");
        m("允许向附近设备广播本机",
                "Allow broadcasting this device to nearby devices");
        m("附近 Wi-Fi 设备", "Nearby Wi-Fi devices");
        m("允许发现并连接附近的 Wi-Fi 设备",
                "Allow discovering and connecting to nearby Wi-Fi devices");
        m("超宽带测距", "Ultra-wideband ranging");
        m("允许通过 UWB 测量设备间的距离",
                "Allow measuring distance between devices using UWB");
        m("本地网络", "Local network");
        m("允许访问同一局域网中的设备",
                "Allow access to devices on the same local network");
        m("发送通知", "Send notifications");
        m("允许向通知栏发布通知",
                "Allow posting notifications to the notification shade");
        m("显示在其他应用上层", "Display over other apps");
        m("允许悬浮窗显示在其他应用上方",
                "Allow overlays to appear above other apps");
        m("修改系统设置", "Modify system settings");
        m("允许修改亮度、铃声等系统设置",
                "Allow modifying system settings such as brightness and ringtones");
        m("所有文件访问", "All files access");
        m("允许读取、修改和删除共享存储中的全部文件",
                "Allow reading, modifying and deleting all files in shared storage");
        m("安装未知应用", "Install unknown apps");
        m("允许安装来自未知来源的应用",
                "Allow installing apps from unknown sources");
        m("精确闹钟", "Exact alarms");
        m("允许安排精确时间触发的闹钟或任务",
                "Allow scheduling alarms or tasks at exact times");
        m("勿扰模式访问", "Do Not Disturb access");
        m("允许切换勿扰模式并管理相关通知策略",
                "Allow toggling Do Not Disturb and managing related notification policies");
        m("忽略电池优化", "Ignore battery optimizations");
        m("允许将本软件加入电池优化白名单，减少后台限制",
                "Allow adding this app to the battery optimization allowlist to reduce background restrictions");
        m("设备管理员", "Device administrator");
        m("允许在系统页将本软件激活为设备管理员（不申请设备策略）",
                "Allow activating this app as a device administrator in system settings (no device policies requested)");
        m("设备和应用通知", "Device & app notifications");
        m("允许在系统授权后访问通知栏中的设备与应用通知",
                "Allow access to device and app notifications in the notification shade after system authorization");
        m("有权查看使用情况的应用", "Usage access");
        m("允许查看应用使用记录和时长统计",
                "Allow viewing app usage history and duration statistics");
        m("无障碍权限", "Accessibility");
        m("允许在系统设置中启用本软件的无障碍服务",
                "Allow enabling this app's accessibility service in system settings");
        m("关联启动", "Start linked apps");
        m("应用内绑定：流金远程、Android 系统、设置、Google Play 服务（系统白名单需手动设置）",
                "In-app binding: Liujin Remote, Android System, Settings, Google Play services (system allowlist must be set manually)");

        // Guard service
        m("正在检查权限…", "Checking permissions…");
        m("Shizuku 正常", "Shizuku OK");
        m("Shizuku 权限丢失，尝试恢复",
                "Shizuku permission lost, attempting to restore");
        m("Shizuku 连接断开，等待恢复",
                "Shizuku disconnected, waiting to reconnect");
        m("ADB 正常", "ADB OK");
        m("ADB 已关闭（系统不允许软件自动开启）",
                "ADB is off (system does not allow apps to enable it automatically)");
        m("Root 正常", "Root OK");
        m("Root 正在检查/恢复", "Root checking / restoring");
        m("守护程序运行中", "Guard running");
        m("权限守护程序", "Permission guard");
        m("Shizuku、ADB、Root 的权限与进程守护",
                "Permission and process guard for Shizuku, ADB and Root");
        m("流金远程 · 权限守护程序", "Liujin Remote · Permission guard");
    }

    private static final Pattern GRANTED_SOURCE = Pattern.compile(
            "^已拥有权限 · (.+)权限开启$");
    private static final Pattern GRANTED_COUNT = Pattern.compile(
            "^已拥有 (\\d+)/(\\d+) 项$");
    private static final Pattern CANNOT_ENABLE = Pattern.compile(
            "^无法开启「(.+)」：需要权限$");
    private static final Pattern SELECTED = Pattern.compile("^已选择：(.+)$");
    private static final Pattern AUTHORIZED = Pattern.compile("^(.+?) 已授权$");
    private static final Pattern CONNECTED = Pattern.compile(
            "^(.+?) 已连接 · 可申请授权$");
    private static final Pattern INSTALLED = Pattern.compile(
            "^(.+?) 已安装 · 等待服务连接$");
    private static final Pattern NEEDS_PRIVILEGE = Pattern.compile(
            "^需要先获得 (.+) 权限$");
    private static final Pattern ENABLE_ADB = Pattern.compile(
            "^正在用 (.+) 模式开启 ADB…$");
    private static final Pattern ENABLE_SHIZUKU = Pattern.compile(
            "^正在用 (.+) 模式开启 Shizuku…$");
    private static final Pattern PRIVILEGED_GRANT = Pattern.compile(
            "^正在用(.+)权限开启「(.+)」…$");
    private static final Pattern GRANTED_OK = Pattern.compile("^「(.+)」开启成功$");
    private static final Pattern GRANTED_FAIL = Pattern.compile("^「(.+)」开启失败$");
    private static final Pattern EXPAND_DESC = Pattern.compile("^展开(.+)权限$");

    private L10n() {
    }

    static boolean isEnglish() {
        return english;
    }

    static boolean loadEnglish(Context context) {
        english = "en-US".equals(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, "en-US"));
        return english;
    }

    static void setEnglish(boolean value) {
        english = value;
    }

    static Context wrap(Context base) {
        boolean en = loadEnglish(base);
        Configuration configuration = new Configuration(
                base.getResources().getConfiguration());
        configuration.setLocale(en ? Locale.US : Locale.SIMPLIFIED_CHINESE);
        return base.createConfigurationContext(configuration);
    }

    static String tr(String zh, String en) {
        return english ? en : zh;
    }

    static String t(String text) {
        if (!english || text == null || text.length() == 0) {
            return text;
        }
        String exact = EXACT.get(text);
        if (exact != null) {
            return exact;
        }
        String dynamic = dynamic(text);
        return dynamic != null ? dynamic : text;
    }

    private static String dynamic(String text) {
        Matcher m = GRANTED_SOURCE.matcher(text);
        if (m.matches()) {
            return "Granted · enabled via " + m.group(1);
        }
        m = GRANTED_COUNT.matcher(text);
        if (m.matches()) {
            return m.group(1) + " of " + m.group(2) + " granted";
        }
        m = CANNOT_ENABLE.matcher(text);
        if (m.matches()) {
            return "Cannot enable \"" + t(m.group(1)) + "\": permission required";
        }
        m = SELECTED.matcher(text);
        if (m.matches()) {
            return "Selected: " + t(m.group(1));
        }
        m = AUTHORIZED.matcher(text);
        if (m.matches()) {
            return m.group(1) + " authorized";
        }
        m = CONNECTED.matcher(text);
        if (m.matches()) {
            return m.group(1) + " connected · permission can be requested";
        }
        m = INSTALLED.matcher(text);
        if (m.matches()) {
            return m.group(1) + " installed · waiting for service connection";
        }
        m = NEEDS_PRIVILEGE.matcher(text);
        if (m.matches()) {
            return "Requires " + m.group(1) + " permission first";
        }
        m = ENABLE_ADB.matcher(text);
        if (m.matches()) {
            return "Enabling ADB via " + m.group(1) + "…";
        }
        m = ENABLE_SHIZUKU.matcher(text);
        if (m.matches()) {
            return "Starting Shizuku via " + m.group(1) + "…";
        }
        m = PRIVILEGED_GRANT.matcher(text);
        if (m.matches()) {
            return "Enabling \"" + t(m.group(2)) + "\" via " + m.group(1) + "…";
        }
        m = GRANTED_OK.matcher(text);
        if (m.matches()) {
            return "\"" + t(m.group(1)) + "\" enabled";
        }
        m = GRANTED_FAIL.matcher(text);
        if (m.matches()) {
            return "Failed to enable \"" + t(m.group(1)) + "\"";
        }
        m = EXPAND_DESC.matcher(text);
        if (m.matches()) {
            return "Expand " + t(m.group(1)) + " permissions";
        }
        return null;
    }

    static Toast makeText(Context context, CharSequence text, int duration) {
        return Toast.makeText(context, t(text == null ? "" : text.toString()), duration);
    }

    static Toast makeText(Context context, int resId, int duration) {
        return Toast.makeText(context, t(context.getString(resId)), duration);
    }

    static void localizeWindow(Window window) {
        if (!english || window == null) {
            return;
        }
        final View decor = window.getDecorView();
        localizeTree(decor);
        decor.getViewTreeObserver().addOnGlobalLayoutListener(
                new ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        if (english) {
                            localizeTree(decor);
                        }
                    }
                });
    }

    static void localizeTree(View root) {
        if (!english || root == null) {
            return;
        }
        if (root instanceof TextView) {
            TextView textView = (TextView) root;
            CharSequence oldText = textView.getText();
            if (oldText != null) {
                String translated = t(oldText.toString());
                if (translated != null && !translated.contentEquals(oldText)) {
                    textView.setText(translated);
                }
            }
            CharSequence oldHint = textView.getHint();
            if (oldHint != null) {
                String translated = t(oldHint.toString());
                if (translated != null && !translated.contentEquals(oldHint)) {
                    textView.setHint(translated);
                }
            }
        }
        CharSequence oldDescription = root.getContentDescription();
        if (oldDescription != null) {
            String translated = t(oldDescription.toString());
            if (translated != null && !translated.contentEquals(oldDescription)) {
                root.setContentDescription(translated);
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                localizeTree(group.getChildAt(i));
            }
        }
    }
}
