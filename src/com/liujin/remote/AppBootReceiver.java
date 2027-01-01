package com.liujin.remote;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Uses the auto-start permission: after BOOT_COMPLETED it launches the app
 * only when RECEIVE_BOOT_COMPLETED is granted and the in-app "自启动权限"
 * switch is on. If either condition is missing it does nothing.
 */
public class AppBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null
                || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        if (!AppRuntime.isRunning(context)) {
            AppRuntime.enforceStopped(context);
            return;
        }
        PermissionManager manager = new PermissionManager(context);
        if (!manager.canUse(Manifest.permission.RECEIVE_BOOT_COMPLETED)) {
            return;
        }
        try {
            Intent launch = new Intent(context, MainActivity.class);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            launch.putExtra("skip_disclaimer", true);
            context.startActivity(launch);
        } catch (RuntimeException ignored) {
            // Some Android versions block background activity starts; the
            // permission and gate remain valid for future foreground use.
        }
        PrivilegeGuardService.sync(context);
        LanRemoteService.sync(context);
    }
}
