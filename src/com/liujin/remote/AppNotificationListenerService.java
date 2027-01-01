package com.liujin.remote;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Optional notification-listener access. It is declared for the permission
 * manager's "设备和应用通知" row; it does not store, log or transmit content.
 */
public class AppNotificationListenerService extends NotificationListenerService {
    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        // Intentionally unused: enabling this service only lets the user grant
        // "设备和应用通知" to the app from system settings.
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        // Intentionally unused.
    }
}
