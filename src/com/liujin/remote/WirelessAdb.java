package com.liujin.remote;

import android.Manifest;
import android.content.Context;
import android.content.ContentResolver;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;

import java.io.File;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import rikka.shizuku.Shizuku;

/** Shared state and helpers for the phone-local wireless ADB activation. */
final class WirelessAdb {
    static final String PREFS = "liujin_wireless_adb";
    static final String KEY_PAIRED = "paired";
    static final String KEY_LOCAL_VERIFIED = "local_adb_verified";
    static final String KEY_PENDING_MANUAL = "pending_manual_pairing";
    static final String KEY_PC_BOUND = "pc_bound_verified";
    static final String KEY_PC_BOUND_AT = "pc_bound_checked_at";
    static final String SERVICE_PAIRING = "_adb-tls-pairing._tcp";
    static final String SERVICE_CONNECT = "_adb-tls-connect._tcp";
    static final String MANAGER_SHEVERY = "com.hamondev.shevery";
    static final String MANAGER_SHIZUKU = "moe.shizuku.privileged.api";
    private static final Object LOCAL_SHELL_LOCK = new Object();
    private static volatile int cachedConnectPort = -1;
    private static volatile long cachedConnectPortAt = 0L;

    static final class LocalShellResult {
        final boolean timedOut;
        final int exitCode;
        final String output;

        LocalShellResult(boolean timedOut, int exitCode, String output) {
            this.timedOut = timedOut;
            this.exitCode = exitCode;
            this.output = output == null ? "" : output;
        }
    }

    private WirelessAdb() {
    }

    static boolean isPackageInstalled(Context context, String packageName) {
        try {
            context.getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        }
    }

    static String managerPackage(Context context) {
        if (isPackageInstalled(context, MANAGER_SHEVERY)) {
            return MANAGER_SHEVERY;
        }
        if (isPackageInstalled(context, MANAGER_SHIZUKU)) {
            return MANAGER_SHIZUKU;
        }
        return null;
    }

    static boolean hasPairedKey(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_PAIRED, false);
    }

    static void setPaired(Context context, boolean paired) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_PAIRED, paired)
                .putBoolean(KEY_LOCAL_VERIFIED, false).apply();
    }

    static void setLocalVerified(Context context, boolean verified) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_LOCAL_VERIFIED, verified).apply();
    }

    /** Last known result of "a PC/other ADB client key is authorized". */
    static boolean isPcBindingVerified(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_PC_BOUND, false);
    }

    static void setPcBindingVerified(Context context, boolean verified) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_PC_BOUND, verified)
                .putLong(KEY_PC_BOUND_AT, System.currentTimeMillis()).apply();
    }

    /**
     * Reads the ADB daemon's authorized key list through this app's own local
     * ADB channel. Our own key and the generic "shizuku" manager keys are
     * ignored; any other authorized key means a PC/tool has been bound.
     * Returns null when the state cannot be checked right now.
     */
    static Integer detectPcBinding(Context context) {
        if (!isLocalAdbReady(context)) {
            return null;
        }
        try {
            LocalShellResult result = execLocalShell(context, "dumpsys adb", 15000L);
            if (result.timedOut) {
                return null;
            }
            String output = result.output;
            String marker = "user_keys=";
            int start = output.indexOf(marker);
            if (start < 0) {
                DiagLog.event("pc binding check failed: user_keys missing");
                return null;
            }
            int end = output.indexOf("keystore=", start);
            String section = end > 0
                    ? output.substring(start + marker.length(), end)
                    : output.substring(start + marker.length());
            String ownKey;
            try {
                ownKey = AdbKey.get(context).adbPublicKeyBase64();
            } catch (Exception error) {
                DiagLog.event("pc binding check failed: " + error.getMessage());
                return null;
            }
            boolean peer = false;
            for (String rawLine : section.split("\\r?\\n")) {
                String line = rawLine.trim();
                if (line.isEmpty()) {
                    continue;
                }
                int space = line.indexOf(' ');
                String payload = space > 0 ? line.substring(0, space) : line;
                String comment = space > 0 ? line.substring(space + 1).trim() : "";
                if (payload.length() < 100) {
                    continue;
                }
                boolean base64 = true;
                for (int i = 0; i < payload.length(); i++) {
                    char ch = payload.charAt(i);
                    if (!((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z')
                            || (ch >= '0' && ch <= '9') || ch == '+' || ch == '/'
                            || ch == '=')) {
                        base64 = false;
                        break;
                    }
                }
                if (!base64 || payload.equals(ownKey)) {
                    continue;
                }
                // Both our embedded key and Shevery/Shizuku's own keys use
                // the legacy "shizuku" label. They are not the user's PC.
                if (comment.equalsIgnoreCase("shizuku")
                        || comment.equalsIgnoreCase("shevery")) {
                    continue;
                }
                peer = true;
                break;
            }
            setPcBindingVerified(context, peer);
            DiagLog.event("pc binding check: " + (peer ? "bound" : "not bound"));
            return Integer.valueOf(peer ? 1 : 0);
        } catch (Exception error) {
            DiagLog.event("pc binding check failed: " + error.getMessage());
            return null;
        }
    }

    static void setPendingManualPairing(Context context, boolean pending) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_PENDING_MANUAL, pending).apply();
    }

    /** Returns and clears the one-shot manual-code prompt flag. */
    static boolean consumePendingManualPairing(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean pending = prefs.getBoolean(KEY_PENDING_MANUAL, false);
        if (pending) {
            prefs.edit().putBoolean(KEY_PENDING_MANUAL, false).apply();
        }
        return pending;
    }

    static boolean isAdbEnabled(Context context) {
        try {
            return Settings.Global.getInt(context.getContentResolver(),
                    Settings.Global.ADB_ENABLED, 0) == 1;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    static boolean isWirelessDebuggingEnabled(Context context) {
        try {
            return isAdbEnabled(context) && Settings.Global.getInt(context.getContentResolver(),
                    "adb_wifi_enabled", 0) == 1;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static boolean isWirelessSwitchOn(Context context) {
        try {
            return Settings.Global.getInt(context.getContentResolver(),
                    "adb_wifi_enabled", 0) == 1;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    /**
     * Grants the app the development permissions it needs to switch the
     * system wireless-ADB setting without any dialog. Must run while the
     * embedded local ADB shell is usable (e.g. after pairing or before the
     * master switch disables wireless debugging).
     */
    static void ensureMasterPermissions(Context context) {
        if (!isLocalAdbReady(context)) {
            return;
        }
        StringBuilder command = new StringBuilder();
        if (context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                != PackageManager.PERMISSION_GRANTED) {
            command.append("pm grant ").append(context.getPackageName())
                    .append(" android.permission.WRITE_SECURE_SETTINGS; ");
        }
        if (Build.VERSION.SDK_INT >= 37
                && context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK)
                != PackageManager.PERMISSION_GRANTED) {
            command.append("pm grant ").append(context.getPackageName())
                    .append(" android.permission.ACCESS_LOCAL_NETWORK; ");
        }
        if (command.length() == 0) {
            return;
        }
        try {
            LocalShellResult result = execLocalShell(context, command.toString(), 15000L);
            DiagLog.event("master permissions grant exit=" + result.exitCode);
        } catch (Exception error) {
            DiagLog.event("master permissions grant failed: " + error.getMessage());
        }
    }

    /**
     * Silently turns the system wireless-debugging switch on or off. On enable
     * USB debugging is ensured on first because Android only starts the
     * wireless ADB service when ADB itself is enabled. On disable only the
     * wireless switch is cleared, leaving USB debugging untouched.
     */
    static boolean setWirelessDebuggingEnabled(Context context, boolean enabled) {
        ContentResolver resolver = context.getContentResolver();
        boolean success = false;
        try {
            if (enabled) {
                Settings.Global.putInt(resolver, Settings.Global.ADB_ENABLED, 1);
            }
            Settings.Global.putInt(resolver, "adb_wifi_enabled", enabled ? 1 : 0);
            success = enabled ? isWirelessDebuggingEnabled(context)
                    : !isWirelessSwitchOn(context);
        } catch (Throwable error) {
            DiagLog.event("settings write failed: " + error.getMessage());
        }
        if (!success && isLocalAdbReady(context)) {
            String command = (enabled ? "settings put global adb_enabled 1; " : "")
                    + "settings put global adb_wifi_enabled " + (enabled ? "1" : "0");
            try {
                LocalShellResult result = execLocalShell(context, command, 15000L);
                if (!result.timedOut && result.exitCode == 0) {
                    success = enabled ? isWirelessDebuggingEnabled(context)
                            : !isWirelessSwitchOn(context);
                }
            } catch (Exception error) {
                DiagLog.event("wireless adb shell toggle failed: "
                        + error.getMessage());
            }
        }
        DiagLog.event("wireless adb " + (enabled ? "on" : "off")
                + ": " + (success ? "ok" : "failed"));
        return success;
    }

    /**
     * True when this app already owns a paired ADB key and the system's
     * wireless-debugging endpoint is enabled. No Shevery or Shizuku app is
     * consulted by this state.
     */
    static boolean isLocalAdbReady(Context context) {
        return hasPairedKey(context) && isWirelessDebuggingEnabled(context)
                && hasLocalNetworkPermission(context)
                && context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_LOCAL_VERIFIED, false);
    }

    /** Android 17 gates local-network discovery behind a runtime permission. */
    static boolean hasLocalNetworkPermission(Context context) {
        return Build.VERSION.SDK_INT < 37
                || context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Runs a shell command through the phone's own wireless-debugging daemon
     * using this app's paired key. This is the embedded high-privilege backend:
     * it needs no external Shizuku-compatible app. Must run off the main thread.
     */
    static LocalShellResult execLocalShell(Context context, String command, long timeoutMs)
            throws IOException {
        final String marker = "__LJ_LOCAL_ADB_EXIT__:";
        String wrapped = (command == null ? "" : command)
                + "\n__lj_local_adb_rc=$?; echo " + marker + "$__lj_local_adb_rc";
        String raw;
        try {
            raw = runLocalShell(context, wrapped, timeoutMs);
        } catch (SocketTimeoutException timeout) {
            return new LocalShellResult(true, -1, "");
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("内置 Shizuku 执行失败: " + error.getMessage(), error);
        }
        int index = raw.lastIndexOf(marker);
        if (index >= 0) {
            int lineEnd = raw.indexOf('\n', index);
            String number = lineEnd >= 0
                    ? raw.substring(index + marker.length(), lineEnd).trim()
                    : raw.substring(index + marker.length()).trim();
            int exitCode = -1;
            try {
                exitCode = Integer.parseInt(number);
            } catch (NumberFormatException ignored) {
            }
            String out = raw.substring(0, index);
            if (out.endsWith("\n")) {
                out = out.substring(0, out.length() - 1);
            }
            if (out.endsWith("\r")) {
                out = out.substring(0, out.length() - 1);
            }
            return new LocalShellResult(false, exitCode, out);
        }
        return new LocalShellResult(false, -1, raw);
    }

    private static String runLocalShell(Context context, String command, long timeoutMs)
            throws Exception {
        synchronized (LOCAL_SHELL_LOCK) {
            if (!hasPairedKey(context)) {
                throw new IOException("尚未配对无线调试");
            }
            if (!isWirelessDebuggingEnabled(context)) {
                throw new IOException("系统无线调试未开启");
            }
            if (!hasLocalNetworkPermission(context)) {
                throw new IOException("需要授予本地网络权限");
            }
            Exception lastError = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                List<Integer> candidates = new ArrayList<>();
                int port = cachedConnectPort;
                long age = SystemClock.elapsedRealtime() - cachedConnectPortAt;
                if (port > 0 && age <= 30000L) {
                    candidates.add(port);
                } else {
                    int[] discovered = discoverPorts(context, SERVICE_CONNECT, 3000);
                    for (int discoveredPort : discovered) {
                        if (discoveredPort > 0 && !candidates.contains(discoveredPort)) {
                            candidates.add(discoveredPort);
                        }
                    }
                }
                if (candidates.isEmpty()) {
                    lastError = new IOException("没有发现本机无线调试连接端口");
                    cachedConnectPort = -1;
                    continue;
                }
                for (int candidate : candidates) {
                    AdbWirelessClient client = new AdbWirelessClient(AdbKey.get(context));
                    try {
                        client.connect("127.0.0.1", candidate, 8000);
                        String output = client.shell(command,
                                (int) Math.min(Integer.MAX_VALUE, timeoutMs));
                        cachedConnectPort = candidate;
                        cachedConnectPortAt = SystemClock.elapsedRealtime();
                        return output;
                    } catch (SocketTimeoutException timeout) {
                        lastError = timeout;
                    } catch (Exception error) {
                        lastError = error;
                    } finally {
                        client.close();
                    }
                }
                cachedConnectPort = -1;
            }
            if (lastError instanceof SocketTimeoutException) {
                throw (SocketTimeoutException) lastError;
            }
            throw new IOException(lastError == null ? "内置 Shizuku 执行失败"
                    : "内置 Shizuku 连接失败: " + lastError.getMessage(), lastError);
        }
    }

    /** Verifies that the embedded backend really gets shell UID, without any external manager. */
    static boolean verifyLocalShell(Context context) {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                LocalShellResult result = execLocalShell(context, "id", 15000L);
                if (!result.timedOut && result.exitCode == 0
                        && result.output.contains("uid=2000")) {
                    setLocalVerified(context, true);
                    // Once the embedded shell works, quietly obtain the
                    // development permission needed to toggle wireless ADB
                    // later, without any system dialog on the master switch.
                    ensureMasterPermissions(context);
                    detectPcBinding(context);
                    return true;
                }
            } catch (Exception ignored) {
            }
            cachedConnectPort = -1;
            try {
                Thread.sleep(800L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        setLocalVerified(context, false);
        return false;
    }

    static AdbKey key(Context context) throws Exception {
        return AdbKey.get(context.getApplicationContext());
    }

    /** The exact manager-side starter command, run through ADB shell. */
    static String buildStartCommand(Context context) throws Exception {
        String packageName = managerPackage(context);
        if (packageName == null) {
            throw new IllegalStateException("未安装 Shevery 或 Shizuku");
        }
        ApplicationInfo info = context.getPackageManager()
                .getApplicationInfo(packageName, 0);
        String library = new File(info.nativeLibraryDir, "libshizuku.so").getAbsolutePath();
        return "'" + library + "' --apk='" + info.sourceDir + "'";
    }

    static int discoverPort(Context context, String serviceType, int timeoutMs) {
        if (!hasLocalNetworkPermission(context)) {
            return -1;
        }
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicInteger found = new AtomicInteger(-1);
        final AdbMdnsDiscovery discovery = new AdbMdnsDiscovery(context, serviceType,
                new AdbMdnsDiscovery.Listener() {
                    @Override
                    public void onPort(int port) {
                        found.set(port);
                        latch.countDown();
                    }
                });
        discovery.start();
        try {
            latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } finally {
            discovery.stop();
        }
        return found.get();
    }

    /**
     * Collects every connect port currently advertised by Android's wireless
     * debugging mDNS record. Phones with multiple Wi-Fi interfaces can retain
     * a stale record alongside the current one, so the local shell tries all
     * candidates instead of trusting the first resolved port.
     */
    private static int[] discoverPorts(Context context, String serviceType,
                                       int timeoutMs) {
        if (!hasLocalNetworkPermission(context)) {
            return new int[0];
        }
        final List<Integer> ports = new ArrayList<>();
        final AdbMdnsDiscovery discovery = new AdbMdnsDiscovery(context, serviceType,
                new AdbMdnsDiscovery.Listener() {
                    @Override
                    public void onPort(int port) {
                        synchronized (ports) {
                            if (port > 0 && !ports.contains(port)) {
                                ports.add(port);
                            }
                        }
                    }
                }, false);
        discovery.start();
        try {
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (System.currentTimeMillis() < deadline) {
                synchronized (ports) {
                    if (!ports.isEmpty()) {
                        break;
                    }
                }
                Thread.sleep(100L);
            }
            // Give any second interface record a moment to resolve as well.
            Thread.sleep(1200L);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            discovery.stop();
        }
        synchronized (ports) {
            int[] result = new int[ports.size()];
            for (int i = 0; i < ports.size(); i++) {
                result[i] = ports.get(i);
            }
            return result;
        }
    }

    static boolean waitForBinder(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            try {
                if (Shizuku.pingBinder()) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            try {
                Thread.sleep(250L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return false;
    }

    /**
     * Uses the paired local ADB key to run the installed manager's own starter
     * through Android's wireless debugging daemon. Must not be called on the
     * main thread.
     */
    static boolean startShizuku(Context context, int portTimeoutMs, int shellTimeoutMs)
            throws Exception {
        int port = discoverPort(context, SERVICE_CONNECT, portTimeoutMs);
        if (port <= 0) {
            return false;
        }
        AdbKey key = AdbKey.get(context);
        String command = buildStartCommand(context);
        AdbWirelessClient client = new AdbWirelessClient(key);
        try {
            client.connect("127.0.0.1", port, 8000);
            client.shell(command, shellTimeoutMs);
        } finally {
            client.close();
        }
        return waitForBinder(10000L);
    }
}
