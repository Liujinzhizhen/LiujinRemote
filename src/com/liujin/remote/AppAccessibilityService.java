package com.liujin.remote;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/**
 * Optional accessibility service for the permission manager's "无障碍权限"
 * row. It never reads window content, stores events, or performs gestures.
 */
public class AppAccessibilityService extends AccessibilityService {
    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Intentionally unused: no window content is read or retained.
    }

    @Override
    public void onInterrupt() {
        // Nothing to interrupt.
    }
}
