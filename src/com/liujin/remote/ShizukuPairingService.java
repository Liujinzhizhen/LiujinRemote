package com.liujin.remote;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.app.Service;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Real Android 11+ wireless-debugging pairing with a notification RemoteInput
 * for the 6-digit code. After pairing it uses the freshly paired local ADB
 * key to run the installed Shizuku/Shevery starter, so the next permission
 * request can bind to the running manager.
 */
public final class ShizukuPairingService extends Service {
    private static final String TAG = "LiujinAdbPairing";
    private static final String CHANNEL_ID = "liujin_adb_pairing";
    private static final int NOTIFICATION_ID = 0x50414952;
    private static final String REMOTE_INPUT_KEY = "paring_code";

    static final String ACTION_START = "com.liujin.remote.action.START_WIRELESS_PAIRING";
    static final String ACTION_REPLY = "com.liujin.remote.action.WIRELESS_PAIRING_CODE";
    static final String ACTION_CANCEL = "com.liujin.remote.action.CANCEL_WIRELESS_PAIRING";
    static final String EXTRA_CODE = "manual_code";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private NotificationManager notificationManager;
    private AdbMdnsDiscovery discovery;
    private volatile int pairingPort = -1;
    private volatile CountDownLatch portLatch = new CountDownLatch(1);
    private volatile boolean pairingInProgress;
    private boolean foregroundShown;
    private boolean waitingForPort;

    static void start(android.content.Context context) {
        AppRuntime.activate(context);
        Intent intent = new Intent(context, ShizukuPairingService.class)
                .setAction(ACTION_START);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to start pairing service", error);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                "无线调试配对", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("用于接收 Android 无线调试的 6 位配对码");
        channel.setSound(null, null);
        channel.setShowBadge(false);
        channel.enableVibration(false);
        notificationManager.createNotificationChannel(channel);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        Log.i(TAG, "onStart action=" + action);
        if (ACTION_CANCEL.equals(action)) {
            stopPairing();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_REPLY.equals(action)) {
            String code = extractCode(intent);
            Log.i(TAG, "reply received codeLength=" + digitsOnly(code).length());
            ensureForeground(buildProgress("正在配对…",
                    "正在校验配对码，请稍候。"));
            startDiscoveryIfNeeded();
            handleCode(code);
            return START_NOT_STICKY;
        }
        if (ACTION_START.equals(action) || action == null) {
            ensureForeground(buildWaitingNotification());
            startDiscoveryIfNeeded();
            return START_NOT_STICKY;
        }
        return START_NOT_STICKY;
    }

    private void ensureForeground(Notification notification) {
        try {
            startForeground(NOTIFICATION_ID, notification);
            foregroundShown = true;
        } catch (RuntimeException error) {
            Log.e(TAG, "startForeground failed", error);
            stopSelf();
        }
    }

    private void updateNotification(Notification notification, boolean alert) {
        if (notificationManager != null) {
            notificationManager.notify(NOTIFICATION_ID, notification);
        }
    }

    private Notification buildWaitingNotification() {
        return buildProgress("准备配对无线调试",
                "请打开系统无线调试，并点击「使用配对码配对设备」。出现配对码后，本通知会变为输入框。");
    }

    private void startDiscoveryIfNeeded() {
        if (discovery != null && pairingPort > 0) {
            return;
        }
        stopDiscovery();
        pairingPort = -1;
        portLatch = new CountDownLatch(1);
        waitingForPort = true;
        // Keep listening after the first pairing port: if the system dialog
        // is cancelled and reopened, Android publishes a new port/code and
        // the notification must use the new port instead of a stale one.
        discovery = new AdbMdnsDiscovery(this, WirelessAdb.SERVICE_PAIRING,
                new AdbMdnsDiscovery.Listener() {
                    @Override
                    public void onPort(int port) {
                        pairingPort = port;
                        CountDownLatch latch = portLatch;
                        if (latch != null) {
                            latch.countDown();
                        }
                        if (!pairingInProgress) {
                            showPairingInput(waitingForPort
                                    ? "请输入系统显示的 6 位配对码"
                                    : "配对码已更新，请输入新的 6 位配对码");
                        }
                    }
                }, false);
        discovery.start();
    }

    private void showPairingInput(String message) {
        waitingForPort = false;
        Notification notification = buildInputNotification(message);
        updateNotification(notification, true);
    }

    private Notification buildInputNotification(String message) {
        String actionLabel = "输入配对码";
        Intent reply = new Intent(this, ShizukuPairingService.class)
                .setAction(ACTION_REPLY);
        PendingIntent replyIntent = PendingIntent.getForegroundService(this, 2, reply,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        RemoteInput input = new RemoteInput.Builder(REMOTE_INPUT_KEY)
                .setLabel("6 位无线调试配对码")
                .build();
        Notification.Action inputAction = new Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.ic_wireless_pair),
                actionLabel, replyIntent).addRemoteInput(input).build();
        Intent cancel = new Intent(this, ShizukuPairingService.class)
                .setAction(ACTION_CANCEL);
        PendingIntent cancelIntent = PendingIntent.getService(this, 3, cancel,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return buildBaseNotification("输入无线调试配对码", message, true)
                .addAction(inputAction)
                .addAction(new Notification.Action.Builder(null, "取消", cancelIntent).build())
                .build();
    }

    private Notification buildProgress(String title, String text) {
        return buildBaseNotification(title, text, false).build();
    }

    private Notification.Builder buildBaseNotification(String title, String text,
                                                       boolean showReturnAction) {
        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_wireless_pair)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(returnToAppIntent())
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(false)
                // Keep the pairing prompt out of the app's collapsed group
                // (the LAN and guard foreground-service notifications). The
                // RemoteInput action must be reachable without first hunting
                // through a stacked group in the notification shade.
                .setGroup("liujin_wireless_pairing")
                .setSortKey("0")
                .setOngoing(true);
        if (showReturnAction) {
            builder.setOngoing(false).setAutoCancel(true);
            builder.addAction(new Notification.Action.Builder(null, "返回流金远程",
                    returnToAppIntent()).build());
        }
        return builder;
    }

    private PendingIntent returnToAppIntent() {
        Intent open = new Intent(this, MainActivity.class)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .putExtra("g8", 2)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private String extractCode(Intent intent) {
        if (intent == null) {
            return "";
        }
        CharSequence sequence = null;
        try {
            Bundle results = RemoteInput.getResultsFromIntent(intent);
            if (results != null) {
                sequence = results.getCharSequence(REMOTE_INPUT_KEY);
            }
        } catch (RuntimeException ignored) {
        }
        if (sequence == null) {
            sequence = intent.getCharSequenceExtra(EXTRA_CODE);
        }
        return sequence == null ? "" : sequence.toString();
    }

    private static String digitsOnly(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') {
                out.append(c);
            }
        }
        return out.toString();
    }

    private void handleCode(String rawCode) {
        final String code = digitsOnly(rawCode);
        Log.i(TAG, "handleCode length=" + code.length() + " pairingPort=" + pairingPort);
        if (code.length() != 6) {
            showPairingInput("配对码应为 6 位数字，请重新输入。");
            return;
        }
        if (pairingInProgress) {
            return;
        }
        pairingInProgress = true;
        waitingForPort = false;
        updateNotification(buildProgress("正在配对…", "正在连接系统无线调试配对服务。"), false);
        final CountDownLatch latch = portLatch;
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean success = false;
                Throwable error = null;
                try {
                    int port = pairingPort;
                    if (port <= 0) {
                        latch.await(9000L, TimeUnit.MILLISECONDS);
                        port = pairingPort;
                    }
                    if (port <= 0) {
                        throw new IllegalStateException("没有发现系统无线调试配对服务，请在系统页面点『使用配对码配对设备』后重试");
                    }
                    AdbKey key = WirelessAdb.key(ShizukuPairingService.this);
                    AdbPairingClient client = new AdbPairingClient(port, code, key);
                    try {
                        success = client.pair();
                    } finally {
                        client.close();
                    }
                    if (!success) {
                        throw new IllegalStateException("配对码不正确或配对会话已过期");
                    }
                    WirelessAdb.setPaired(ShizukuPairingService.this, true);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            updateNotification(buildProgress("配对成功，正在验证内置 Shizuku…",
                                    "无线 ADB 密钥已绑定，正在验证应用自有的高权限通道。"), false);
                        }
                    });
                    boolean localReady = false;
                    try {
                        localReady = WirelessAdb.verifyLocalShell(ShizukuPairingService.this);
                    } catch (Throwable verifyError) {
                        Log.w(TAG, "Pair succeeded but local ADB verification failed", verifyError);
                    }
                    final boolean ready = localReady;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            finishPairing(true, ready, null);
                        }
                    });
                } catch (Throwable failure) {
                    error = failure;
                    final Throwable finalError = error;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            finishPairing(false, false, finalError);
                        }
                    });
                }
            }
        }, "liujin-adb-pair").start();
    }

    private void finishPairing(boolean paired, boolean localReady, Throwable error) {
        pairingInProgress = false;
        stopDiscovery();
        String title;
        String text;
        if (paired) {
            if (localReady) {
                title = "配对成功，内置 Shizuku 已就绪";
                text = "无线调试已绑定。点击返回流金远程，在权限页点「申请」即可使用内置高权限，无需安装 Shevery 或 Shizuku。";
            } else {
                title = "配对成功，内置 Shizuku 尚未就绪";
                text = "无线调试已绑定。请保持系统无线调试开启，返回流金远程后在权限页再点一次「申请」。";
            }
        } else {
            title = "配对失败";
            String detail = error == null || error.getMessage() == null
                    ? "请确认配对码正确、系统配对页仍打开后重试。" : error.getMessage();
            text = detail + " 请返回流金远程重新发起独立激活。";
            Log.w(TAG, "Pairing failed", error);
        }
        Notification finalNotification = buildBaseNotification(title, text, true)
                .setOngoing(false)
                .setAutoCancel(true)
                .build();
        try {
            startForeground(NOTIFICATION_ID, finalNotification);
        } catch (RuntimeException ignored) {
        }
        stopForeground(STOP_FOREGROUND_DETACH);
        foregroundShown = false;
        updateNotification(finalNotification, true);
        if (notificationManager != null && !notificationManager.areNotificationsEnabled()) {
            Toast.makeText(getApplicationContext(), title + "：" + text,
                    Toast.LENGTH_LONG).show();
        }
        stopSelf();
    }

    private void stopDiscovery() {
        if (discovery != null) {
            discovery.stop();
            discovery = null;
        }
        waitingForPort = false;
    }

    private void stopPairing() {
        pairingInProgress = false;
        stopDiscovery();
    }

    @Override
    public void onDestroy() {
        stopDiscovery();
        super.onDestroy();
    }
}
