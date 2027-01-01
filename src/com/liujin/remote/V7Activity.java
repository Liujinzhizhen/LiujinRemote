package com.liujin.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.CompoundButton;

import java.io.File;

public class V7Activity extends Activity {
    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(L10n.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Z8.has(this)) {
            finish();
            return;
        }
        Z8.normalizeOrientation(this);
        Z8.applyOrientation(this);
        Z8.applyRecents(this);
        setContentView(R.layout.activity_v7);
        DiagLog.event("developer page opened");
        EdgeToEdge.configure(getWindow());
        EdgeToEdge.useDarkSystemIcons(getWindow());
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        ImageView backdrop = findViewById(R.id.v7Backdrop);
        backdrop.setImageResource(landscape ? R.drawable.bg_f7l : R.drawable.bg_f7p);
        configureNavigation(backdrop);

        final TextView title = findViewById(R.id.v7Title);
        title.setText(Z8.label());
        final View closeRow = findViewById(R.id.v7CloseRow);
        closeRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Z8.clearEntry(V7Activity.this);
                DiagLog.event("developer entry closed");
                finish();
            }
        });
        View clearDataRow = findViewById(R.id.v7ClearDataRow);
        if (clearDataRow != null) {
            clearDataRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showClearAllDataDialog();
                }
            });
        }
        final View hideRow = findViewById(R.id.v7HideRow);
        FrameLayout switchHost = findViewById(R.id.v7HideSwitchHost);
        final PermissionSwitch hideSwitch = new PermissionSwitch(this);
        hideSwitch.setChecked(Z8.hideBackground(this));
        switchHost.addView(hideSwitch);
        hideSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Z8.setHideBackground(V7Activity.this, isChecked);
                Z8.applyRecents(V7Activity.this);
                DiagLog.event("dev.hide_background=" + isChecked);
            }
        });
        final View unrestrictedRow = findViewById(R.id.v7UnrestrictedRow);
        FrameLayout unrestrictedHost = findViewById(R.id.v7UnrestrictedSwitchHost);
        final PermissionSwitch unrestrictedSwitch = new PermissionSwitch(this);
        unrestrictedSwitch.setChecked(Z8.unrestrictedPermissions(this));
        unrestrictedHost.addView(unrestrictedSwitch);
        unrestrictedSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        Z8.setUnrestrictedPermissions(V7Activity.this, isChecked);
                        DiagLog.event("dev.unrestricted=" + isChecked);
                    }
                });
        FrameLayout disclaimerOffHost =
                findViewById(R.id.v7DisclaimerOffSwitchHost);
        PermissionSwitch disclaimerOffSwitch = new PermissionSwitch(this);
        disclaimerOffSwitch.setChecked(Z8.disclaimerSuppressed(this));
        disclaimerOffHost.addView(disclaimerOffSwitch);
        disclaimerOffSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView,
                                                 boolean isChecked) {
                        Z8.setDisclaimerSuppressed(V7Activity.this, isChecked);
                        DiagLog.event("dev.disclaimer_popups_off=" + isChecked);
                    }
                });
        final TextView backgroundSimple = findViewById(R.id.v7BackgroundSimple);
        final TextView backgroundDeveloper = findViewById(R.id.v7BackgroundDeveloper);
        final Runnable refreshBackgroundChoice = new Runnable() {
            @Override
            public void run() {
                boolean developer = BackgroundStyle.isDeveloper(V7Activity.this);
                backgroundSimple.setSelected(!developer);
                backgroundDeveloper.setSelected(developer);
            }
        };
        View.OnClickListener backgroundListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BackgroundStyle.setMode(V7Activity.this,
                        v == backgroundSimple
                                ? BackgroundStyle.MODE_SIMPLE
                                : BackgroundStyle.MODE_DEVELOPER);
                refreshBackgroundChoice.run();
            }
        };
        backgroundSimple.setOnClickListener(backgroundListener);
        backgroundDeveloper.setOnClickListener(backgroundListener);
        refreshBackgroundChoice.run();
        final TextView hiddenIconsArrow = findViewById(R.id.v7HiddenIconsArrow);
        final View hiddenIconsBody = findViewById(R.id.v7HiddenIconsBody);
        View hiddenIconsHeader = findViewById(R.id.v7HiddenIconsHeader);
        final boolean initiallyExpanded = savedInstanceState != null
                && savedInstanceState.getBoolean("hidden_icons_expanded", false);
        hiddenIconsBody.setVisibility(initiallyExpanded ? View.VISIBLE : View.GONE);
        hiddenIconsArrow.setText(initiallyExpanded ? "▾" : "▸");
        hiddenIconsHeader.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean expanded = hiddenIconsBody.getVisibility() == View.VISIBLE;
                hiddenIconsBody.setVisibility(expanded ? View.GONE : View.VISIBLE);
                hiddenIconsArrow.setText(expanded ? "▸" : "▾");
            }
        });
        FrameLayout terminalHost = findViewById(R.id.v7HideTerminalSwitchHost);
        PermissionSwitch terminalSwitch = new PermissionSwitch(this);
        terminalSwitch.setChecked(Z8.hideTerminalIcon(this));
        terminalHost.addView(terminalSwitch);
        terminalSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Z8.setHideTerminalIcon(V7Activity.this, isChecked);
                DiagLog.event("dev.hide_terminal=" + isChecked);
                applyHiddenNavTabs();
            }
        });
        FrameLayout permissionsHost = findViewById(R.id.v7HidePermissionsSwitchHost);
        PermissionSwitch permissionsSwitch = new PermissionSwitch(this);
        permissionsSwitch.setChecked(Z8.hidePermissionsIcon(this));
        permissionsHost.addView(permissionsSwitch);
        permissionsSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Z8.setHidePermissionsIcon(V7Activity.this, isChecked);
                DiagLog.event("dev.hide_permissions=" + isChecked);
                applyHiddenNavTabs();
            }
        });
        FrameLayout lanHost = findViewById(R.id.v7HideLanSwitchHost);
        PermissionSwitch lanSwitch = new PermissionSwitch(this);
        lanSwitch.setChecked(Z8.hideLanIcon(this));
        lanHost.addView(lanSwitch);
        lanSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Z8.setHideLanIcon(V7Activity.this, isChecked);
                DiagLog.event("dev.hide_lan=" + isChecked);
            }
        });
        FrameLayout statementHost = findViewById(R.id.v7HideStatementSwitchHost);
        PermissionSwitch statementSwitch = new PermissionSwitch(this);
        statementSwitch.setChecked(Z8.hideStatementOption(this));
        statementHost.addView(statementSwitch);
        statementSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView,
                                                 boolean isChecked) {
                        Z8.setHideStatementOption(V7Activity.this, isChecked);
                        DiagLog.event("dev.hide_statement=" + isChecked);
                    }
                });
        FrameLayout swipeHost = findViewById(R.id.v7SwipeSwitchHost);
        final PermissionSwitch swipeSwitch = new PermissionSwitch(this);
        swipeSwitch.setChecked(Z8.swipePages(this));
        swipeHost.addView(swipeSwitch);
        FrameLayout hideNavHost = findViewById(R.id.v7HideNavSwitchHost);
        final PermissionSwitch hideNavSwitch = new PermissionSwitch(this);
        hideNavSwitch.setChecked(Z8.hideNavigationBar(this));
        hideNavHost.addView(hideNavSwitch);
        swipeSwitch.setEnabled(!Z8.hideNavigationBar(this));
        swipeSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (!isChecked && Z8.hideNavigationBar(V7Activity.this)) {
                    swipeSwitch.setChecked(true);
                    return;
                }
                Z8.setSwipePages(V7Activity.this, isChecked);
                DiagLog.event("dev.swipe_pages=" + isChecked);
            }
        });
        hideNavSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Z8.setHideNavigationBar(V7Activity.this, isChecked);
                DiagLog.event("dev.hide_nav=" + isChecked);
                swipeSwitch.setEnabled(!isChecked);
                swipeSwitch.setChecked(Z8.swipePages(V7Activity.this));
                applyHiddenNavigation();
            }
        });
        applyHiddenNavigation();

        final TextView motionArrow = findViewById(R.id.v7MotionArrow);
        final View motionBody = findViewById(R.id.v7MotionBody);
        View motionHeader = findViewById(R.id.v7MotionHeader);
        final boolean motionExpanded = savedInstanceState != null
                && savedInstanceState.getBoolean("motion_expanded", false);
        motionBody.setVisibility(motionExpanded ? View.VISIBLE : View.GONE);
        motionArrow.setText(motionExpanded ? "▾" : "▸");
        motionHeader.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean expanded = motionBody.getVisibility() == View.VISIBLE;
                motionBody.setVisibility(expanded ? View.GONE : View.VISIBLE);
                motionArrow.setText(expanded ? "▸" : "▾");
            }
        });
        bindMotionToggle(R.id.v7MotionSettingsSwitchHost,
                3, MOTION_PAGE, "dev.motion_settings");
        bindMotionToggle(R.id.v7MotionPermissionsSwitchHost,
                2, MOTION_PAGE, "dev.motion_permissions");
        bindMotionToggle(R.id.v7MotionHomeSwitchHost,
                0, MOTION_PAGE, "dev.motion_home");
        bindMotionToggle(R.id.v7MotionTerminalSwitchHost,
                1, MOTION_PAGE, "dev.motion_terminal");
        bindMotionToggle(R.id.v7MotionNavSwitchHost,
                0, MOTION_NAV, "dev.motion_nav");
        bindMotionToggle(R.id.v7MotionDialogSwitchHost,
                0, MOTION_DIALOG, "dev.motion_dialog");
        bindToggle(R.id.v7MotionOtherSwitchHost, Z8.otherMotionDisabled(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView,
                                                 boolean isChecked) {
                        Z8.setOtherMotionDisabled(V7Activity.this, isChecked);
                        DiagLog.event("dev.motion_other=" + isChecked);
                        applyOtherMotionToSwitches(findViewById(R.id.v7Root));
                    }
                });
        applyOtherMotionToSwitches(findViewById(R.id.v7Root));

        final boolean[] orientationSyncing = {false};
        final PermissionSwitch disableLandscapeSwitch = bindToggle(
                R.id.v7DisableLandscapeSwitchHost, Z8.landscapeDisabled(this), null);
        final PermissionSwitch disablePortraitSwitch = bindToggle(
                R.id.v7DisablePortraitSwitchHost, Z8.portraitDisabled(this), null);
        disableLandscapeSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        if (orientationSyncing[0]) {
                            return;
                        }
                        orientationSyncing[0] = true;
                        try {
                            Z8.setLandscapeDisabled(V7Activity.this, isChecked);
                            if (isChecked) {
                                disablePortraitSwitch.setChecked(false);
                                DiagLog.event("dev.disable_portrait=false (auto)");
                            }
                            DiagLog.event("dev.disable_landscape=" + isChecked);
                        } finally {
                            orientationSyncing[0] = false;
                        }
                        Z8.applyOrientation(V7Activity.this);
                    }
                });
        disablePortraitSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        if (orientationSyncing[0]) {
                            return;
                        }
                        orientationSyncing[0] = true;
                        try {
                            Z8.setPortraitDisabled(V7Activity.this, isChecked);
                            if (isChecked) {
                                disableLandscapeSwitch.setChecked(false);
                                DiagLog.event("dev.disable_landscape=false (auto)");
                            }
                            DiagLog.event("dev.disable_portrait=" + isChecked);
                        } finally {
                            orientationSyncing[0] = false;
                        }
                        Z8.applyOrientation(V7Activity.this);
                    }
                });

        final int baseStart = Math.round(24f * getResources().getDisplayMetrics().density);
        final int baseTop = Math.round(24f * getResources().getDisplayMetrics().density);
        final int optionsBaseTop = Math.round(84f * getResources().getDisplayMetrics().density);
        final ScrollView optionsScroll = findViewById(R.id.v7OptionsScroll);
        final View optionsStack = findViewById(R.id.v7OptionsStack);
        View root = findViewById(R.id.v7Root);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                ViewGroup.MarginLayoutParams lp =
                        (ViewGroup.MarginLayoutParams) title.getLayoutParams();
                lp.leftMargin = EdgeToEdge.leftInset(insets) + baseStart;
                lp.topMargin = EdgeToEdge.topInset(insets) + baseTop;
                title.setLayoutParams(lp);
                float density = getResources().getDisplayMetrics().density;
                DisplayMetrics metrics = getResources().getDisplayMetrics();
                int cardWidth = Math.min(Math.round(420f * density),
                        Math.max(0, metrics.widthPixels
                                - EdgeToEdge.leftInset(insets)
                                - EdgeToEdge.rightInset(insets) - 2 * baseStart));
                ViewGroup.LayoutParams stackParams = optionsStack.getLayoutParams();
                stackParams.width = cardWidth;
                optionsStack.setLayoutParams(stackParams);
                int bottomPadding = EdgeToEdge.bottomInset(insets)
                        + Math.round((landscape ? 24f : 96f) * density);
                optionsScroll.setPadding(
                        EdgeToEdge.leftInset(insets) + baseStart,
                        EdgeToEdge.topInset(insets) + optionsBaseTop,
                        EdgeToEdge.rightInset(insets) + baseStart,
                        bottomPadding);
                if (!landscape) {
                    View nav = root.findViewById(R.id.navContainer);
                    FrameLayout.LayoutParams navParams =
                            (FrameLayout.LayoutParams) nav.getLayoutParams();
                    navParams.bottomMargin = EdgeToEdge.bottomInset(insets)
                            + Math.round(12f * density);
                    nav.setLayoutParams(navParams);
                }
                return insets;
            }
        });
        root.requestApplyInsets();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        View body = findViewById(R.id.v7HiddenIconsBody);
        outState.putBoolean("hidden_icons_expanded",
                body != null && body.getVisibility() == View.VISIBLE);
        View motionBody = findViewById(R.id.v7MotionBody);
        outState.putBoolean("motion_expanded",
                motionBody != null && motionBody.getVisibility() == View.VISIBLE);
    }

    private static final int MOTION_PAGE = 0;
    private static final int MOTION_NAV = 1;
    private static final int MOTION_DIALOG = 2;

    private PermissionSwitch bindMotionToggle(int hostId, final int page,
                                              final int scope, final String event) {
        boolean checked;
        if (scope == MOTION_PAGE) {
            checked = Z8.pageMotionDisabled(this, page);
        } else if (scope == MOTION_NAV) {
            checked = Z8.navMotionDisabled(this);
        } else {
            checked = Z8.dialogMotionDisabled(this);
        }
        return bindToggle(hostId, checked,
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView,
                                                 boolean isChecked) {
                        if (scope == MOTION_PAGE) {
                            Z8.setPageMotionDisabled(V7Activity.this, page, isChecked);
                        } else if (scope == MOTION_NAV) {
                            Z8.setNavMotionDisabled(V7Activity.this, isChecked);
                        } else {
                            Z8.setDialogMotionDisabled(V7Activity.this, isChecked);
                        }
                        DiagLog.event(event + "=" + isChecked);
                    }
                });
    }

    private PermissionSwitch bindToggle(int hostId, boolean checked,
                                        CompoundButton.OnCheckedChangeListener listener) {
        FrameLayout host = findViewById(hostId);
        PermissionSwitch toggle = new PermissionSwitch(this);
        toggle.setChecked(checked);
        host.addView(toggle);
        toggle.setOnCheckedChangeListener(listener);
        return toggle;
    }

    /**
     * "Other motion" covers app-owned motion that is not one of the six page,
     * navigation-bar or dialog categories. Today that is the developer page's
     * own switch animation (and its window transition); the preference is kept
     * as a catch-all for future non-category motion as well.
     */
    private void applyOtherMotionToSwitches(View view) {
        if (view instanceof PermissionSwitch) {
            ((PermissionSwitch) view).setMotionEnabled(
                    !Z8.otherMotionDisabled(V7Activity.this));
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyOtherMotionToSwitches(group.getChildAt(i));
            }
        }
    }

    @Override
    public void finish() {
        super.finish();
        if (Z8.otherMotionDisabled(this)) {
            overridePendingTransition(0, 0);
        }
    }

    private void applyHiddenNavTabs() {
        View terminal = findViewById(R.id.tabTerminal);
        if (terminal != null) {
            terminal.setVisibility(Z8.hideTerminalIcon(this)
                    ? View.INVISIBLE : View.VISIBLE);
        }
        View permissions = findViewById(R.id.tabBadge);
        if (permissions != null) {
            permissions.setVisibility(Z8.hidePermissionsIcon(this)
                    ? View.INVISIBLE : View.VISIBLE);
        }
    }

    private void showClearAllDataDialog() {
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(L10n.tr("清除本应用所有数据", "Clear all app data"))
                .setMessage(L10n.tr(
                        "此操作只清除流金远程自己的数据：设置、权限开关记录、内置 Shizuku 配对信息、局域网访问令牌、应用内日志、开发者选项等，并停止本应用的服务。\n"
                                + "不会清除手机上的其他应用、照片、共享存储文件、系统设置或已导出到公共目录的日志。\n\n"
                                + "内置 Shizuku 可用时会调用系统「清除应用数据」功能，同样只作用于流金远程；清除后本应用的部分权限授权会恢复默认，内置 Shizuku 配对和激活需要重新完成。\n"
                                + "内置 Shizuku 不可用时会退化为清除应用内数据，系统已授予的权限保持不变。\n\n"
                                + "清除后应用会退出，此操作不可撤销。",
                        "This operation clears only Liujin Remote's own data: settings, permission switch records, built-in Shizuku pairing data, the LAN access token, in-app logs, developer options and more, and stops this app's services.\n"
                                + "It does not clear other apps, photos, shared-storage files, system settings or logs already exported to public folders.\n\n"
                                + "When the built-in Shizuku is available, the system Clear app data function is invoked and still applies only to Liujin Remote; some app permission grants are reset to default, and built-in Shizuku pairing and activation must be completed again afterwards.\n"
                                + "When the built-in Shizuku is unavailable, only in-app data is cleared and system-granted permissions remain unchanged.\n\n"
                                + "The app will exit after clearing. This operation cannot be undone."))
                .setPositiveButton(L10n.tr("清除并退出", "Clear and exit"),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                performClearAllData();
                            }
                        })
                .setNegativeButton(L10n.tr("取消", "Cancel"), null)
                .create();
        DialogChrome.show(this, dialog, null, true, 160f);
    }

    private void performClearAllData() {
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean clearedByShell = false;
                try {
                    if (WirelessAdb.isLocalAdbReady(app)) {
                        WirelessAdb.LocalShellResult result =
                                WirelessAdb.execLocalShell(app,
                                        "pm clear " + app.getPackageName(), 20000L);
                        clearedByShell = result != null && !result.timedOut
                                && result.exitCode == 0;
                    }
                } catch (Throwable ignored) {
                }
                if (!clearedByShell) {
                    clearLocalAppData(app);
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(app,
                                L10n.tr("已清除本应用数据，应用将退出",
                                        "App data cleared. The app will close."),
                                Toast.LENGTH_LONG).show();
                        finishAffinity();
                        new android.os.Handler(android.os.Looper.getMainLooper())
                                .postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        android.os.Process.killProcess(
                                                android.os.Process.myPid());
                                    }
                                }, 700L);
                    }
                });
            }
        }, "liujin-clear-all-data").start();
    }

    private void clearLocalAppData(Context app) {
        app.stopService(new Intent(app, LanRemoteService.class));
        app.stopService(new Intent(app, PrivilegeGuardService.class));
        app.stopService(new Intent(app, ShizukuPairingService.class));
        String[] prefs = {
                "lj_internal", "liujin_guard", "liujin_lan",
                "liujin_permission_gates", "liujin_root",
                "liujin_settings", "liujin_wireless_adb", "liujin_runtime",
                "liujin_background"
        };
        for (String name : prefs) {
            try {
                app.getSharedPreferences(name, Context.MODE_PRIVATE)
                        .edit().clear().commit();
            } catch (Throwable ignored) {
            }
        }
        deleteChildren(app.getFilesDir());
        deleteChildren(app.getCacheDir());
        deleteChildren(app.getNoBackupFilesDir());
        deleteChildren(app.getExternalFilesDir(null));
        deleteChildren(app.getExternalCacheDir());
        File databaseDir = app.getDatabasePath("liujin_clear_probe").getParentFile();
        deleteChildren(databaseDir);
        app.stopService(new Intent(app, LanRemoteService.class));
        app.stopService(new Intent(app, PrivilegeGuardService.class));
        app.stopService(new Intent(app, ShizukuPairingService.class));
    }

    private void deleteChildren(File directory) {
        if (directory == null || !directory.exists()) {
            return;
        }
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                deleteChildren(child);
            } else {
                child.delete();
            }
        }
    }

    private void applyHiddenNavigation() {
        View nav = findViewById(R.id.navContainer);
        if (nav != null) {
            nav.setVisibility(Z8.hideNavigationBar(this)
                    ? View.GONE : View.VISIBLE);
        }
    }

    private void configureNavigation(ImageView backdrop) {
        LiquidGlassView mainNav = findViewById(R.id.mainNav);
        LiquidGlassView circleNav = findViewById(R.id.circleNav);
        float density = getResources().getDisplayMetrics().density;
        circleNav.setShape(LiquidGlassView.Shape.SQUIRCLE);
        mainNav.setBaseInset(12f * density);
        circleNav.setBaseInset(12f * density);
        circleNav.setBaseInsetX(13f * density);
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        int blurred = landscape ? R.drawable.bg_f7l_glass : R.drawable.bg_f7p_glass;
        mainNav.setBackdrop(backdrop, 0.5f, 0.5f, blurred);
        circleNav.setBackdrop(backdrop, 0.5f, 0.5f, blurred);
        NavIndicatorView indicator = findViewById(R.id.navIndicator);
        indicator.setGlassContainers(mainNav, circleNav);
        indicator.setVisibility(View.INVISIBLE);

        View nav = findViewById(R.id.navContainer);
        float rotation = 0f;
        if (landscape) {
            DisplayMetrics metrics = getResources().getDisplayMetrics();
            int shortSide = Math.min(metrics.widthPixels, metrics.heightPixels);
            Display display = getWindowManager().getDefaultDisplay();
            // Developer page uses the same fixed right-hand dock as the main pages.
            boolean portOnRight = true;
            float sideInset = 58f * density;
            float centerX = portOnRight ? metrics.widthPixels - sideInset : sideInset;
            float centerY = metrics.heightPixels * 0.5f;
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    shortSide, Math.round(44f * density));
            params.leftMargin = Math.round(centerX - params.width * 0.5f);
            params.topMargin = Math.round(centerY - params.height * 0.5f);
            nav.setLayoutParams(params);
            rotation = portOnRight ? -90f : 90f;
            nav.setRotation(rotation);
        } else {
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(44f * density));
            params.gravity = Gravity.BOTTOM | Gravity.START;
            params.bottomMargin = Math.round(12f * density);
            nav.setLayoutParams(params);
            nav.setRotation(0f);
        }

        int[] tabs = {R.id.tabHome, R.id.tabTerminal, R.id.tabBadge, R.id.tabGear};
        for (int i = 0; i < tabs.length; i++) {
            View tab = findViewById(tabs[i]);
            if (tab instanceof ViewGroup && ((ViewGroup) tab).getChildCount() > 0) {
                ((ViewGroup) tab).getChildAt(0).setRotation(landscape ? -rotation : 0f);
            }
            final int page = i;
            tab.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent intent = new Intent(V7Activity.this, MainActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    intent.putExtra("g8", page);
                    startActivity(intent);
                    finish();
                }
            });
        }
        applyHiddenNavTabs();
        nav.setVisibility(View.VISIBLE);
    }
}
