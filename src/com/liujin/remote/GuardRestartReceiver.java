package com.liujin.remote;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restarts the user-enabled foreground guard after task swipes or process loss. */
public class GuardRestartReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        PrivilegeGuardService.sync(context);
        LanRemoteService.sync(context);
    }
}
