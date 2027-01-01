package com.liujin.remote;

import android.Manifest;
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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * User-enabled foreground LAN service. It binds only to the current Wi-Fi or
 * Ethernet IPv4 address and exposes the token-protected API implemented by
 * {@link LanHttpServer}. The service never asks for privileges by itself: the
 * remote command endpoint only works after the user separately enables remote
 * control and has already authorized Shizuku or Root.
 */
public class LanRemoteService extends Service {
    static final String CHANNEL_ID = "liujin_lan_remote";
    static final String MESSAGE_CHANNEL_ID = "liujin_remote_messages";
    static final int NOTIFICATION_ID = 0x4C49;
    private static final int RESTART_REQUEST = 0x4C49;
    private static final int MESSAGE_NOTIFICATION_BASE = 0x4D00;
    private static final long REFRESH_MS = 5000L;
    private static final long RESTART_DELAY_MS = 30000L;

    static final int STATUS_STOPPED = 0;
    static final int STATUS_STARTING = 1;
    static final int STATUS_WAITING = 2;
    static final int STATUS_RUNNING = 3;
    static final int STATUS_ERROR = 4;

    static final int ERROR_NONE = 0;
    static final int ERROR_LOCAL_PERMISSION = 1;
    static final int ERROR_NO_LAN = 2;
    static final int ERROR_BIND = 3;
    static final int ERROR_FOREGROUND = 4;

    private static volatile int status = STATUS_STOPPED;
    private static volatile int errorCode = ERROR_NONE;
    private static volatile String boundAddress;
    private static volatile int boundPort;
    private static volatile String errorDetail;
    private static final AtomicInteger MESSAGE_SEQUENCE = new AtomicInteger(0);

    private Handler handler;
    private ExecutorService control;
    private final AtomicBoolean refreshInFlight = new AtomicBoolean(false);
    private final Object serverLock = new Object();
    private LanHttpServer server;
    private String lastNotificationText = "";

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!LanRemoteConfig.isEnabled(LanRemoteService.this)) {
                stopSelf();
                return;
            }
            ExecutionLogStore.refresh(LanRemoteService.this);
            requestRefresh();
            if (handler != null) {
                handler.postDelayed(this, REFRESH_MS);
            }
        }
    };

    static boolean isEnabled(Context context) {
        return LanRemoteConfig.isEnabled(context);
    }

    static boolean isRunning() {
        return status != STATUS_STOPPED;
    }

    static int getStatus() {
        return status;
    }

    static int getErrorCode() {
        return errorCode;
    }

    static String getErrorDetail() {
        return errorDetail;
    }

    static String getBoundAddress() {
        return boundAddress;
    }

    static int getBoundPort() {
        return boundPort;
    }

    static String getUrl() {
        String address = boundAddress;
        int port = boundPort;
        return address == null || port <= 0 ? null
                : "http://" + address + ":" + port;
    }

    static void sync(Context context) {
        Context app = context.getApplicationContext();
        if (!LanRemoteConfig.isEnabled(app)) {
            app.stopService(new Intent(app, LanRemoteService.class));
            status = STATUS_STOPPED;
            errorCode = ERROR_NONE;
            errorDetail = null;
            boundAddress = null;
            boundPort = 0;
            return;
        }
        if (status == STATUS_STOPPED) {
            status = STATUS_STARTING;
        }
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                app.startForegroundService(new Intent(app, LanRemoteService.class));
            } else {
                app.startService(new Intent(app, LanRemoteService.class));
            }
        } catch (RuntimeException error) {
            status = STATUS_ERROR;
            errorCode = ERROR_FOREGROUND;
            errorDetail = error.getMessage();
        }
    }

    static boolean postMessageNotification(Context context, String title, String text) {
        Context app = context.getApplicationContext();
        if (Build.VERSION.SDK_INT >= 33
                && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        L10n.loadEnglish(app);
        try {
            createMessageChannel(app);
            NotificationManager manager = (NotificationManager)
                    app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) {
                return false;
            }
            Intent launch = new Intent(app, MainActivity.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent contentIntent = PendingIntent.getActivity(
                    app, MESSAGE_NOTIFICATION_BASE, launch, flags);
            String safeTitle = title == null || title.trim().isEmpty()
                    ? L10n.tr("流金远程", "Liujin Remote") : title.trim();
            Notification.Builder builder = new Notification.Builder(
                    app, MESSAGE_CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(safeTitle)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setContentIntent(contentIntent)
                    .setAutoCancel(true)
                    .setShowWhen(true);
            int id = MESSAGE_NOTIFICATION_BASE
                    + (MESSAGE_SEQUENCE.incrementAndGet() & 0x3F);
            manager.notify(id, builder.build());
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        L10n.loadEnglish(this);
        handler = new Handler(Looper.getMainLooper());
        control = Executors.newSingleThreadExecutor();
        createServiceChannel();
        createMessageChannel(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!LanRemoteConfig.isEnabled(this)) {
            status = STATUS_STOPPED;
            stopSelf();
            return START_NOT_STICKY;
        }
        L10n.loadEnglish(this);
        createServiceChannel();
        if (status == STATUS_STOPPED) {
            status = STATUS_STARTING;
        }
        try {
            startForeground(NOTIFICATION_ID, buildServiceNotification());
        } catch (RuntimeException error) {
            status = STATUS_ERROR;
            errorCode = ERROR_FOREGROUND;
            errorDetail = error.getMessage();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (handler != null) {
            handler.removeCallbacks(ticker);
            handler.post(ticker);
        }
        requestRefresh();
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        if (LanRemoteConfig.isEnabled(this)) {
            scheduleRestart();
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        if (handler != null) {
            handler.removeCallbacks(ticker);
        }
        if (control != null) {
            control.shutdownNow();
        }
        synchronized (serverLock) {
            stopServerInternal();
        }
        status = STATUS_STOPPED;
        errorCode = ERROR_NONE;
        errorDetail = null;
        boundAddress = null;
        boundPort = 0;
        if (LanRemoteConfig.isEnabled(this)) {
            scheduleRestart();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void scheduleRestart() {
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
            PendingIntent pending = PendingIntent.getBroadcast(
                    this, RESTART_REQUEST, intent, flags);
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + RESTART_DELAY_MS, pending);
        } catch (RuntimeException ignored) {
            // START_STICKY and the next app launch are the remaining fallbacks.
        }
    }

    private void requestRefresh() {
        if (control == null || control.isShutdown()) {
            return;
        }
        if (!refreshInFlight.compareAndSet(false, true)) {
            return;
        }
        try {
            control.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        refreshServer();
                    } finally {
                        refreshInFlight.set(false);
                    }
                }
            });
        } catch (RuntimeException rejected) {
            refreshInFlight.set(false);
        }
    }

    private void refreshServer() {
        if (!LanRemoteConfig.isEnabled(this)) {
            return;
        }
        LanNetwork.State network = LanNetwork.find(this);
        boolean changed = false;
        synchronized (serverLock) {
            if (network.address == null) {
                if (server != null) {
                    stopServerInternal();
                    changed = true;
                }
                boundAddress = null;
                boundPort = 0;
                errorDetail = null;
                if (network.error == LanNetwork.ERROR_LOCAL_PERMISSION) {
                    setState(STATUS_ERROR, ERROR_LOCAL_PERMISSION);
                } else {
                    setState(STATUS_WAITING, ERROR_NO_LAN);
                }
                changed = true;
            } else if (server != null && network.address.equals(server.address())) {
                setState(STATUS_RUNNING, ERROR_NONE);
                boundAddress = server.address();
                boundPort = server.port();
            } else {
                stopServerInternal();
                LanHttpServer created = bindServer(network.address);
                if (created == null) {
                    setState(STATUS_ERROR, ERROR_BIND);
                } else {
                    created.start();
                    server = created;
                    boundAddress = created.address();
                    boundPort = created.port();
                    errorDetail = null;
                    setState(STATUS_RUNNING, ERROR_NONE);
                    DiagLog.event("lan remote service listening on "
                            + boundAddress + ":" + boundPort);
                }
                changed = true;
            }
        }
        if (changed || !lastNotificationText.equals(statusText())) {
            updateServiceNotification();
        }
    }

    private LanHttpServer bindServer(String address) {
        IOException lastError = null;
        for (int offset = 0; offset < 10; offset++) {
            try {
                return new LanHttpServer(this, address,
                        LanRemoteConfig.DEFAULT_PORT + offset);
            } catch (IOException error) {
                lastError = error;
            }
        }
        try {
            return new LanHttpServer(this, address, 0);
        } catch (IOException error) {
            lastError = error;
        }
        errorDetail = lastError == null ? null : lastError.getMessage();
        return null;
    }

    private void stopServerInternal() {
        if (server != null) {
            try {
                server.stop();
            } catch (RuntimeException ignored) {
                // Best effort.
            }
            server = null;
        }
        boundAddress = null;
        boundPort = 0;
    }

    private void setState(int newStatus, int newErrorCode) {
        status = newStatus;
        errorCode = newErrorCode;
    }

    private String statusText() {
        switch (status) {
            case STATUS_STARTING:
                return L10n.tr("正在启动…", "Starting…");
            case STATUS_WAITING:
                return L10n.tr("等待 Wi-Fi/以太网连接", "Waiting for Wi-Fi/Ethernet");
            case STATUS_RUNNING:
                return L10n.tr("运行中", "Running")
                        + " · " + boundAddress + ":" + boundPort;
            case STATUS_ERROR:
                if (errorCode == ERROR_LOCAL_PERMISSION) {
                    return L10n.tr("需要授予本地网络权限",
                            "Local network permission required");
                }
                if (errorCode == ERROR_BIND) {
                    return L10n.tr("端口绑定失败", "Could not bind port")
                            + (errorDetail == null ? "" : "：" + errorDetail);
                }
                if (errorCode == ERROR_FOREGROUND) {
                    return L10n.tr("无法启动前台服务", "Could not start foreground service");
                }
                return L10n.tr("启动失败", "Failed to start");
            default:
                return L10n.tr("已停止", "Stopped");
        }
    }

    private Notification buildServiceNotification() {
        Intent launch = new Intent(this, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent contentIntent = PendingIntent.getActivity(
                this, NOTIFICATION_ID, launch, flags);
        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(L10n.tr("流金远程 · 局域网远程服务",
                        "Liujin Remote · LAN remote service"))
                .setContentText(statusText())
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();
    }

    private void updateServiceNotification() {
        try {
            NotificationManager manager = (NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (manager == null) {
                return;
            }
            String text = statusText();
            if (text.equals(lastNotificationText)) {
                return;
            }
            lastNotificationText = text;
            manager.notify(NOTIFICATION_ID, buildServiceNotification());
        } catch (RuntimeException ignored) {
            // The service stays alive if refreshing the notification fails.
        }
    }

    private void createServiceChannel() {
        NotificationManager manager = (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                L10n.tr("局域网远程服务", "LAN remote service"),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(L10n.tr(
                "显示局域网远程服务的启动状态与访问地址",
                "Shows LAN remote service status and its listening address"));
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }

    private static void createMessageChannel(Context context) {
        NotificationManager manager = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(MESSAGE_CHANNEL_ID,
                L10n.tr("远程消息", "Remote messages"),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(L10n.tr(
                "由已授权的局域网设备发送的通知",
                "Notifications sent by authorized local-network devices"));
        manager.createNotificationChannel(channel);
    }
}
