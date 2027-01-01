package com.liujin.remote;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

/**
 * User-enabled privilege watchdog. It runs as a foreground service so Android
 * gives the app process a higher priority and restarts it with START_STICKY.
 * For Shizuku it can re-request a lost permission through the Shizuku binder;
 * for Root it re-checks su; ADB can only be observed because Android does not
 * let a regular app enable debugging silently.
 */
public class PrivilegeGuardService extends Service {
    static final String PREFS = "liujin_guard";
    static final String CHANNEL_ID = "liujin_privilege_guard";
    static final int NOTIFICATION_ID = 0x4C48;
    static final int SHIZUKU_GUARD_REQUEST = 0x5349;
    private static final long TICK_MS = 15000L;
    private static final long SHIZUKU_RETRY_MS = 300000L;
    private static final long ROOT_CHECK_MS = 60000L;
    private static final long PERMISSION_RESTORE_MS = 60000L;
    private static final long WATCHDOG_RESPAWN_MS = 480000L;
    private static final String TAG = "LiujinGuard";

    private Handler handler;
    private long lastShizukuRequest;
    private long lastRootCheck;
    private boolean rootCheckRunning;
    private String statusText = L10n.t("正在检查权限…");
    private long lastPermissionRestore;
    private volatile boolean permissionRestoreRunning;
    private volatile Process shizukuWatchdog;
    private long lastWatchdogStart;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tick();
            if (handler != null) {
                handler.postDelayed(this, TICK_MS);
            }
        }
    };

    static boolean isEnabled(Context context, String kind) {
        return AppRuntime.isRunning(context)
                && context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(kind, false);
    }

    static void setEnabled(Context context, String kind, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(kind, enabled).apply();
    }

    static boolean anyEnabled(Context context) {
        return isEnabled(context, "shizuku")
                || isEnabled(context, "adb")
                || isEnabled(context, "root");
    }

    static void sync(Context context) {
        Context app = context.getApplicationContext();
        if (!anyEnabled(app)) {
            app.stopService(new Intent(app, PrivilegeGuardService.class));
            return;
        }
        Intent intent = new Intent(app, PrivilegeGuardService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                app.startForegroundService(intent);
            } else {
                app.startService(intent);
            }
        } catch (RuntimeException ignored) {
            // Background launch restrictions can still block this; the user
            // can re-open the app or a guard alarm will retry.
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        L10n.loadEnglish(this);
        statusText = L10n.t("正在检查权限…");
        handler = new Handler(Looper.getMainLooper());
        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!anyEnabled(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        L10n.loadEnglish(this);
        createChannel();
        statusText = L10n.t("正在检查权限…");
        try {
            startForeground(NOTIFICATION_ID, buildNotification(statusText));
        } catch (RuntimeException ignored) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (handler != null) {
            handler.removeCallbacks(ticker);
            handler.post(ticker);
        }
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        if (anyEnabled(this)) {
            scheduleRestart(30000L);
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        if (handler != null) {
            handler.removeCallbacks(ticker);
        }
        if (anyEnabled(this)) {
            scheduleRestart(30000L);
        }
        if (!isEnabled(this, "shizuku")) {
            destroyShizukuWatchdog();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void scheduleRestart(long delayMs) {
        try {
            AlarmManager alarm = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (alarm == null) {
                return;
            }
            Intent intent = new Intent(this, GuardRestartReceiver.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pending = PendingIntent.getBroadcast(this, 0x4C48, intent, flags);
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + delayMs, pending);
        } catch (RuntimeException ignored) {
            // A later START_STICKY restart or next app launch can resync.
        }
    }

    private void tick() {
        if (!anyEnabled(this)) {
            stopSelf();
            return;
        }
        if (!isEnabled(this, "shizuku") && shizukuWatchdog != null) {
            destroyShizukuWatchdog();
        }
        StringBuilder summary = new StringBuilder();
        if (isEnabled(this, "shizuku")) {
            boolean ready = false;
            boolean granted = false;
            try {
                ready = Shizuku.pingBinder();
                if (ready) {
                    granted = Shizuku.checkSelfPermission()
                            == PackageManager.PERMISSION_GRANTED;
                }
            } catch (Throwable ignored) {
                // Binder not ready.
            }
            if (granted) {
                append(summary, L10n.t("Shizuku 正常"));
                startShizukuWatchdogIfNeeded();
                restorePermissionsIfNeeded();
            } else if (ready) {
                append(summary, L10n.t("Shizuku 权限丢失，尝试恢复"));
                long now = SystemClock.elapsedRealtime();
                if (now - lastShizukuRequest >= SHIZUKU_RETRY_MS) {
                    boolean canAsk = true;
                    try {
                        canAsk = !Shizuku.shouldShowRequestPermissionRationale();
                    } catch (Throwable ignored) {
                        canAsk = false;
                    }
                    if (canAsk) {
                        lastShizukuRequest = now;
                        try {
                            Shizuku.requestPermission(SHIZUKU_GUARD_REQUEST);
                        } catch (Throwable ignored) {
                            // The next tick retries later.
                        }
                    }
                }
            } else {
                append(summary, L10n.t("Shizuku 连接断开，等待恢复"));
            }
        }
        if (isEnabled(this, "adb")) {
            if (adbEnabled()) {
                append(summary, L10n.t("ADB 正常"));
            } else {
                append(summary, L10n.t("ADB 已关闭（系统不允许软件自动开启）"));
            }
        }
        if (isEnabled(this, "root")) {
            if (!rootCheckRunning
                    && SystemClock.elapsedRealtime() - lastRootCheck >= ROOT_CHECK_MS) {
                lastRootCheck = SystemClock.elapsedRealtime();
                rootCheckRunning = true;
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        checkRoot();
                        rootCheckRunning = false;
                    }
                }, "liujin-root-guard-check").start();
            }
            boolean rootStored = getSharedPreferences("liujin_root",
                    MODE_PRIVATE).getBoolean("granted", false);
            append(summary, rootStored ? L10n.t("Root 正常") : L10n.t("Root 正在检查/恢复"));
        }
        statusText = summary.length() == 0 ? L10n.t("守护程序运行中") : summary.toString();
        try {
            NotificationManager nm =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(NOTIFICATION_ID, buildNotification(statusText));
            }
        } catch (RuntimeException ignored) {
            // The service stays alive even if notification refresh fails.
        }
    }

    private void startShizukuWatchdogIfNeeded() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastWatchdogStart < WATCHDOG_RESPAWN_MS) {
            return;
        }
        lastWatchdogStart = now;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // Runs in a shell-UID Shizuku remote process. It lives for
                    // at most 10 minutes; the foreground guard renews it.
                    String script = "i=0; while [ $i -lt 20 ]; do "
                            + "if ! pidof com.liujin.remote >/dev/null 2>&1; then "
                            + "am start -n com.liujin.remote/.MainActivity "
                            + ">/dev/null 2>&1; fi; sleep 30; i=$((i+1)); done";
                    shizukuWatchdog = PrivilegedGrant.startShizukuWatchdog(script);
                    Log.i(TAG, "Shizuku watchdog started");
                } catch (Throwable error) {
                    Log.w(TAG, "Shizuku watchdog failed: " + error);
                }
            }
        }, "liujin-shizuku-watchdog").start();
    }

    private void destroyShizukuWatchdog() {
        Process process = shizukuWatchdog;
        shizukuWatchdog = null;
        if (process != null) {
            try {
                process.destroy();
            } catch (RuntimeException ignored) {
                // The process is already gone.
            }
        }
    }

    private void restorePermissionsIfNeeded() {
        long now = SystemClock.elapsedRealtime();
        if (permissionRestoreRunning
                || now - lastPermissionRestore < PERMISSION_RESTORE_MS) {
            return;
        }
        lastPermissionRestore = now;
        permissionRestoreRunning = true;
        final Context appContext = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    PermissionManager manager = new PermissionManager(appContext);
                    int restored = 0;
                    for (int i = 0; i < manager.specs().size(); i++) {
                        PermissionManager.Spec spec = manager.specs().get(i);
                        if (!manager.isEnabled(spec) || manager.isSystemGranted(spec)) {
                            continue;
                        }
                        if (PrivilegedGrant.commandFor(appContext, spec) == null) {
                            continue;
                        }
                        boolean commandOk = PrivilegedGrant.grant(appContext, spec,
                                "Shizuku");
                        if (commandOk && manager.isSystemGranted(spec)) {
                            manager.setGrantSource(spec, "Shizuku");
                            restored++;
                        }
                    }
                    Log.i(TAG, "permission guard restored=" + restored);
                } catch (Throwable error) {
                    Log.w(TAG, "permission guard failed: " + error);
                } finally {
                    permissionRestoreRunning = false;
                }
            }
        }, "liujin-permission-guard").start();
    }

    private static void append(StringBuilder builder, String text) {
        if (builder.length() > 0) {
            builder.append(" · ");
        }
        builder.append(text);
    }

    private boolean adbEnabled() {
        try {
            return Settings.Global.getInt(getContentResolver(),
                    Settings.Global.ADB_ENABLED, 0) == 1;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private void checkRoot() {
        boolean granted = false;
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
            boolean finished;
            if (Build.VERSION.SDK_INT >= 26) {
                finished = process.waitFor(20, TimeUnit.SECONDS);
            } else {
                process.waitFor();
                finished = true;
            }
            if (finished && process.exitValue() == 0) {
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(process.getInputStream()));
                String line = reader.readLine();
                granted = line != null && line.contains("uid=0");
            }
        } catch (Exception ignored) {
            granted = false;
        } finally {
            if (process != null) {
                try {
                    process.destroy();
                } catch (RuntimeException ignored) {
                    // Nothing left to stop.
                }
            }
        }
        getSharedPreferences("liujin_root", MODE_PRIVATE)
                .edit().putBoolean("granted", granted).apply();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                L10n.t("权限守护程序"), NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(L10n.t("Shizuku、ADB、Root 的权限与进程守护"));
        channel.setShowBadge(false);
        nm.createNotificationChannel(channel);
    }

    private Notification buildNotification(String text) {
        Intent launch = new Intent(this, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent contentIntent = PendingIntent.getActivity(this, 0x4C48,
                launch, flags);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        // Back to the original white-background app icon for the notification.
        builder.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(L10n.t("流金远程 · 权限守护程序"))
                .setContentText(text)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true);
        return builder.build();
    }
}
