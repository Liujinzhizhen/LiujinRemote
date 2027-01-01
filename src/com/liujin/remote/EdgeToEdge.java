package com.liujin.remote;

import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;

/**
 * Draws the page behind transparent system bars on Android 12–17.
 * API 30+ code lives in a nested class that is only loaded on those releases.
 */
final class EdgeToEdge {
    private EdgeToEdge() {
    }

    static void configure(Window window) {
        if (Build.VERSION.SDK_INT >= 30) {
            Api30.configure(window);
            return;
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    static int leftInset(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= 30) {
            return Api30.leftInset(insets);
        }
        return insets.getSystemWindowInsetLeft();
    }

    static int rightInset(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= 30) {
            return Api30.rightInset(insets);
        }
        return insets.getSystemWindowInsetRight();
    }

    static int bottomInset(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= 30) {
            return Api30.bottomInset(insets);
        }
        return insets.getSystemWindowInsetBottom();
    }

    static int topInset(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= 30) {
            return Api30.topInset(insets);
        }
        return insets.getSystemWindowInsetTop();
    }

    static void useDarkSystemIcons(Window window) {
        if (Build.VERSION.SDK_INT >= 30) {
            Api30.useDarkSystemIcons(window);
            return;
        }
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);
    }

    static void useLightSystemIcons(Window window) {
        if (Build.VERSION.SDK_INT >= 30) {
            Api30.useLightSystemIcons(window);
            return;
        }
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    static void useSystemIcons(Window window, boolean darkStatus, boolean darkNavigation) {
        if (Build.VERSION.SDK_INT >= 30) {
            Api30.useSystemIcons(window, darkStatus, darkNavigation);
            return;
        }
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (darkStatus && Build.VERSION.SDK_INT >= 23) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        if (darkNavigation && Build.VERSION.SDK_INT >= 26) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);
    }

    private static final class Api30 {
        static void configure(Window window) {
            window.setDecorFitsSystemWindows(false);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
            android.view.WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                // 0 clears the "light bars" flags, leaving white icons on the dark scrims.
                controller.setSystemBarsAppearance(0,
                        android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        }

        private static android.graphics.Insets bars(WindowInsets insets) {
            return insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout());
        }

        static int leftInset(WindowInsets insets) {
            return bars(insets).left;
        }

        static int topInset(WindowInsets insets) {
            return bars(insets).top;
        }

        static int rightInset(WindowInsets insets) {
            return bars(insets).right;
        }

        static int bottomInset(WindowInsets insets) {
            return bars(insets).bottom;
        }

        static void useDarkSystemIcons(Window window) {
            android.view.WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int appearance = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(appearance, appearance);
            }
        }

        static void useLightSystemIcons(Window window) {
            android.view.WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int appearance = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(0, appearance);
            }
        }

        static void useSystemIcons(Window window, boolean darkStatus,
                                   boolean darkNavigation) {
            android.view.WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int lightStatus = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
                int lightNavigation = android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                int mask = lightStatus | lightNavigation;
                int appearance = (darkStatus ? lightStatus : 0)
                        | (darkNavigation ? lightNavigation : 0);
                controller.setSystemBarsAppearance(appearance, mask);
            }
        }
    }
}
