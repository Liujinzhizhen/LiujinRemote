package com.liujin.remote;

import android.Manifest;
import android.content.Context;
import android.os.Build;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

/** Shell-based grant fallback for Shizuku (shell UID) and Root. */
final class PrivilegedGrant {
    private static final String TAG = "LiujinGuard";

    private PrivilegedGrant() {
    }

    static String commandFor(Context context, PermissionManager.Spec spec) {
        if (spec == null) {
            return null;
        }
        String pkg = context.getPackageName();
        String name = spec.name;
        if (spec.kind == PermissionManager.KIND_RUNTIME
                || spec.kind == PermissionManager.KIND_SELF_START) {
            String command = "pm grant " + pkg + " " + name;
            if (PermissionManager.KIND_SELF_START == spec.kind) {
                command += "; pm enable " + pkg + "/"
                        + AppBootReceiver.class.getName();
            }
            return command;
        }
        if (Manifest.permission.SYSTEM_ALERT_WINDOW.equals(name)) {
            return "appops set " + pkg + " SYSTEM_ALERT_WINDOW allow";
        }
        if (Manifest.permission.WRITE_SETTINGS.equals(name)) {
            return "appops set " + pkg + " WRITE_SETTINGS allow";
        }
        if (Manifest.permission.PACKAGE_USAGE_STATS.equals(name)) {
            return "appops set " + pkg + " GET_USAGE_STATS allow";
        }
        if (Manifest.permission.MANAGE_EXTERNAL_STORAGE.equals(name)) {
            return "appops set " + pkg + " MANAGE_EXTERNAL_STORAGE allow";
        }
        if (Manifest.permission.REQUEST_INSTALL_PACKAGES.equals(name)) {
            return "appops set " + pkg + " REQUEST_INSTALL_PACKAGES allow";
        }
        if (Manifest.permission.SCHEDULE_EXACT_ALARM.equals(name)) {
            return "appops set " + pkg + " SCHEDULE_EXACT_ALARM allow";
        }
        if (Manifest.permission.ACCESS_NOTIFICATION_POLICY.equals(name)) {
            return "appops set " + pkg + " ACCESS_NOTIFICATION_POLICY allow";
        }
        if (Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS.equals(name)) {
            return "appops set " + pkg
                    + " REQUEST_IGNORE_BATTERY_OPTIMIZATIONS allow; "
                    + "cmd deviceidle whitelist +" + pkg;
        }
        if (PermissionManager.ADV_DEVICE_ADMIN.equals(name)) {
            return "dpm set-active-admin " + pkg + "/"
                    + AppDeviceAdminReceiver.class.getName();
        }
        if (PermissionManager.ADV_NOTIFICATION_LISTENER.equals(name)) {
            return "cmd notification allow_listener " + pkg + "/"
                    + AppNotificationListenerService.class.getName();
        }
        if (PermissionManager.ADV_ACCESSIBILITY.equals(name)) {
            String component = pkg + "/" + AppAccessibilityService.class.getName();
            return "c=$(settings get secure enabled_accessibility_services); "
                    + "case \":$c:\" in *:" + component + ":*) ;; *) "
                    + "if [ -z \"$c\" ] || [ \"$c\" = \"null\" ]; then n=\""
                    + component + "\"; else n=\"$c:" + component + "\"; fi; "
                    + "settings put secure enabled_accessibility_services \"$n\";; "
                    + "esac; settings put secure accessibility_enabled 1";
        }
        // ADV_ASSOCIATED_START is app-defined state, not a shell-grantable
        // Android permission. INTERNET is install-time and is never revoked.
        return null;
    }

    static boolean grant(Context context, PermissionManager.Spec spec, String source) {
        String command = commandFor(context, spec);
        if (command == null) {
            return false;
        }
        if ("Root".equals(source)) {
            return runRoot(command);
        }
        if (WirelessAdb.isLocalAdbReady(context)) {
            return runLocalAdb(context, command);
        }
        return runShizuku(command);
    }

    static String adbCommandFor(Context context, PermissionManager.Spec spec) {
        String command = commandFor(context, spec);
        if (command == null) {
            return null;
        }
        return "adb shell \"" + command.replace("\"", "\\\"") + "\"";
    }

    static boolean setAdbEnabled(Context context, String source) {
        String command = "settings put global adb_enabled 1; "
                + "settings put global adb_wifi_enabled 1";
        if ("Root".equals(source)) {
            return runRoot(command);
        }
        if (WirelessAdb.isLocalAdbReady(context)) {
            return runLocalAdb(context, command);
        }
        return runShizuku(command);
    }

    /** Grants through this app's own paired wireless ADB shell; no manager app. */
    static boolean runLocalAdb(Context context, String command) {
        try {
            WirelessAdb.LocalShellResult result = WirelessAdb.execLocalShell(
                    context, command, 30000L);
            if (result.timedOut || result.exitCode != 0) {
                Log.w(TAG, "Local ADB grant exit=" + result.exitCode
                        + " timedOut=" + result.timedOut);
                return false;
            }
            return true;
        } catch (Throwable error) {
            Log.w(TAG, "Local ADB grant failed: " + error);
            return false;
        }
    }

    static boolean runShizuku(String command) {
        Process process = null;
        try {
            process = startShizukuProcess(new String[]{"sh", "-c", command},
                    null, "/");
            return finish(process);
        } catch (Throwable error) {
            Log.w(TAG, "Shizuku shell grant failed: " + error);
            return false;
        } finally {
            destroy(process);
        }
    }

    static boolean runRoot(String command) {
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{"su", "-c", command});
            return finish(process);
        } catch (Throwable error) {
            Log.w(TAG, "Root shell grant failed: " + error);
            return false;
        } finally {
            destroy(process);
        }
    }

    static Process startShizukuWatchdog(String command) throws Exception {
        return startShizukuProcess(new String[]{"sh", "-c", command}, null, "/");
    }

    private static Process startShizukuProcess(String[] command, String[] environment,
                                               String directory) throws Exception {
        Method newProcess = Shizuku.class.getDeclaredMethod("newProcess",
                String[].class, String[].class, String.class);
        newProcess.setAccessible(true);
        return (Process) newProcess.invoke(null, command, environment, directory);
    }

    private static boolean finish(Process process) throws Exception {
            boolean finished = PrivilegedShell.await(process, 25000L);
        if (!finished) {
            destroy(process);
            return false;
        }
        try (BufferedReader stdout = new BufferedReader(
                new InputStreamReader(process.getInputStream()));
             BufferedReader stderr = new BufferedReader(
                     new InputStreamReader(process.getErrorStream()))) {
            String line;
            while ((line = stdout.readLine()) != null) {
                Log.i(TAG, "shell out: " + line);
            }
            while ((line = stderr.readLine()) != null) {
                Log.w(TAG, "shell err: " + line);
            }
        }
        return process.exitValue() == 0;
    }

    private static void destroy(Process process) {
        if (process != null) {
            try {
                process.destroy();
            } catch (RuntimeException ignored) {
                // Already gone.
            }
        }
    }
}
