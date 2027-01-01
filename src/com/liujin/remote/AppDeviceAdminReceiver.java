package com.liujin.remote;

import android.app.admin.DeviceAdminReceiver;

/**
 * Minimal device administrator receiver. It declares no device policies; it
 * exists so the permission page's "设备管理员" row can be activated through
 * the system's own device-admin consent screen.
 */
public class AppDeviceAdminReceiver extends DeviceAdminReceiver {
}
