package com.liujin.remote;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.TimeInterpolator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.CompoundButton;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Static display page only. No network, no services, no device permissions,
 * no accessibility service and no screen capture.
 */
public class MainActivity extends Activity {
    private static final int REQUEST_SAVE_LOG = 0x4C47;
    private static final String DEVELOPER_QQ = "3694187674";
    private static final String DEVELOPER_EMAIL = "qq3694187674@gmail.com";
    // Discord's unique friend-request username, as shown under the account's
    // display name in the mobile app (not the display name or server nickname).
    private static final String DISCORD_USERNAME = "a_lice540";
    private static final String GITHUB_REPO_URL =
            "https://github.com/Liujinzhizhen/LiujinRemote";
    private static final String STATE_DISCLAIMER_HANDLED = "disclaimer_handled";
    private static final float HOME_FOCUS_X = 0.04f;
    private static final float HOME_FOCUS_Y = 0.12f;
    private static final float TERMINAL_FOCUS_X = 0.5f;
    private static final float TERMINAL_FOCUS_Y = 0.5f;
    private static final float PERMISSION_FOCUS_X = 0.5f;
    private static final float PERMISSION_FOCUS_Y = 0.5f;
    private static final float SETTINGS_FOCUS_X = 0.5f;
    private static final float SETTINGS_FOCUS_Y = 0.5f;
    private static final float MAIN_RIM_HALF_WIDTH_DP = 28f;
    private static final float MAIN_RIM_EXTRA_HEIGHT_DP = 4f;
    private static final float MAIN_RIM_CORNER_DP = 14f;
    private static final float CIRCLE_RIM_HALF_WIDTH_DP = 25f;
    private static final float CIRCLE_RIM_EXTRA_HEIGHT_DP = 2f;
    private static final float CIRCLE_RIM_CORNER_DP = 11f;
    private static final float CIRCLE_ACTIVE_RANGE_DP = 16f;
    private static final long PAGE_TRANSITION_MS = 700L;
    private static final float PAGE_OLD_SCALE_END = 1.032f;
    private static final float PAGE_NEW_SCALE_START = 1.045f;
    private static final int[] PAGE_BACKGROUNDS = {
            R.drawable.page_bg,
            R.drawable.page_terminal_bg,
            R.drawable.page_permission_bg,
            R.drawable.page_settings_bg
    };
    private static final int[] LAND_PAGE_BACKGROUNDS = {
            R.drawable.page_bg_land,
            R.drawable.page_terminal_bg_land,
            R.drawable.page_permission_bg_land,
            R.drawable.page_settings_bg_land
    };
    private static final int[] PAGE_GLASS = {
            R.drawable.page_bg_glass,
            R.drawable.page_terminal_bg_glass,
            R.drawable.page_permission_bg_glass,
            R.drawable.page_settings_bg_glass
    };
    private static final int[] LAND_PAGE_GLASS = {
            R.drawable.page_bg_land_glass,
            R.drawable.page_terminal_bg_land_glass,
            R.drawable.page_permission_bg_land_glass,
            R.drawable.page_settings_bg_land_glass
    };
    private static final float[] PAGE_FOCUS_X = {
            HOME_FOCUS_X, TERMINAL_FOCUS_X, PERMISSION_FOCUS_X, SETTINGS_FOCUS_X
    };
    private static final float[] PAGE_FOCUS_Y = {
            HOME_FOCUS_Y, TERMINAL_FOCUS_Y, PERMISSION_FOCUS_Y, SETTINGS_FOCUS_Y
    };
    private static final float[] LAND_PAGE_FOCUS = {0.5f, 0.5f, 0.5f, 0.5f};

    private LiquidGlassView mainNav;
    private LiquidGlassView circleNav;
    private NavIndicatorView navIndicator;
    private CoverImageView homePageImage;
    private CoverImageView terminalPageImage;
    private CoverImageView permissionPageImage;
    private CoverImageView settingsPageImage;
    private CoverImageView[] pageViews;
    private View scrimTop;
    private View scrimBottom;
    private View homeHeader;
    private View settingsCardRow;
    private View terminalActionRow;
    private View terminalStatusLight;
    private View terminalActionCard;
    private View terminalPlayPill;
    private ImageView terminalPlayArrow;
    private TextView terminalLogText;
    private View terminalPairCard;
    private View terminalPairStatusLight;
    private View terminalPairPill;
    private ImageView terminalPairIcon;
    private View terminalSoftwareCard;
    private View terminalSoftwarePill;
    private ImageView terminalSoftwareIcon;
    private Boolean terminalMasterPendingOn;
    private Boolean terminalSoftwarePendingOn;
    private Boolean terminalSoftwareVisualOn;
    private AnimatorSet terminalMasterLightAnimator;
    private AnimatorSet terminalMasterIconAnimator;
    private AnimatorSet terminalSoftwareIconAnimator;
    private AnimatorSet terminalPairLightAnimator;
    private AnimatorSet terminalPairIconAnimator;
    private Boolean terminalMasterVisualOn;
    private Boolean terminalPairVisualOn;
    private boolean activityResumed;
    private boolean lanDialogShowing;
    private final Object masterWorkerLock = new Object();
    private Boolean masterRequestedOn;
    private boolean masterWorkerRunning;
    private volatile boolean masterToggleBusy;
    private final Object softwareWorkerLock = new Object();
    private Boolean softwareRequestedOn;
    private boolean softwareWorkerRunning;
    private volatile boolean softwareToggleBusy;
    private volatile boolean pcBindingCheckRunning;
    private TerminalPanel terminalPanel;
    private final Handler terminalLogTickerHandler =
            new Handler(Looper.getMainLooper());
    private final Runnable terminalLogTicker = new Runnable() {
        @Override
        public void run() {
            updateTerminalServiceIndicator();
            terminalLogTickerHandler.postDelayed(this, 5000L);
        }
    };
    private int currentPage = -1;
    private String appliedBackgroundMode;
    private int appliedBackgroundColor = -1;
    private static Bitmap pendingBackgroundSnapshot;
    private static long pendingBackgroundSnapshotAt;
    private View backgroundTransitionOverlay;
    private Bitmap backgroundTransitionBitmap;
    private volatile boolean pagePreloadCancelled;
    private Thread pagePreloadThread;
    private final boolean[] pageLoaded = new boolean[PAGE_BACKGROUNDS.length];
    private final Bitmap[] pageBitmaps = new Bitmap[PAGE_BACKGROUNDS.length];
    private final Object pageBitmapLock = new Object();
    private AnimatorSet pageTransitionAnimator;
    private int transitionFromPage = -1;
    private boolean pageSwipeEnabled;
    private boolean swipeTracking;
    private boolean swipeConsumed;
    private float swipeDownX;
    private float swipeDownY;
    private int rimHostIndex;
    private final int[] indicatorLocation = new int[2];
    private final int[] glassLocation = new int[2];
    private boolean landscape;
    private float navRotation;
    private float iconBaseRotation = Float.NaN;
    private float pendingRestoreIconBase = Float.NaN;
    private final List<ObjectAnimator> iconRotationAnimators = new ArrayList<>();
    private PermissionPanel permissionPanel;
    private DisplayManager displayManager;
    private DisplayManager.DisplayListener displayListener;
    private int f7a;
    private int f7b;
    private boolean f7Date;
    private View f7Tool;
    private TextView f7Mark;
    private String pendingLogText;
    private View disclaimerBlocker;
    private boolean disclaimerDialogShowing;
    private boolean disclaimerScheduling;
    private boolean disclaimerHandledThisStart;
    private boolean skipDisclaimerNextStart;
    private boolean disclaimerResumeSkipped;
    private boolean disclaimerConfigChange;

    private static final class FileManagerChoice {
        final String packageName;
        final CharSequence label;
        final Drawable icon;
        final boolean supportsSaveDialog;

        FileManagerChoice(String packageName, CharSequence label, Drawable icon,
                          boolean supportsSaveDialog) {
            this.packageName = packageName;
            this.label = label;
            this.icon = icon;
            this.supportsSaveDialog = supportsSaveDialog;
        }
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(L10n.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!IntegrityGuard.verify(this)) {
            L10n.makeText(this, R.string.integrity_failed, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        AppRuntime.enforceStopped(this);
        appliedBackgroundMode = BackgroundStyle.mode(this);
        appliedBackgroundColor = BackgroundStyle.resolvedColor(this);
        Z8.applyOrientation(this);
        setContentView(R.layout.activity_main);
        applyThemeCardBorders();
        DiagLog.event("app start v" + AppInfo.versionName(this));
        Z8.applyRecents(this);
        final View l10nRoot = getWindow().getDecorView();
        L10n.localizeTree(l10nRoot);
        l10nRoot.getViewTreeObserver().addOnGlobalLayoutListener(
                new ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        L10n.localizeTree(l10nRoot);
                    }
                });
        // Must run after setContentView: on API 30+ Window.getInsetsController()
        // needs the DecorView that setContentView installs.
        EdgeToEdge.configure(getWindow());
        landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        int restoredPage = savedInstanceState != null
                ? savedInstanceState.getInt("page", 0)
                : (getIntent() != null ? getIntent().getIntExtra("g8", 0) : 0);
        final int startPage = (restoredPage >= 0 && restoredPage < PAGE_BACKGROUNDS.length)
                ? restoredPage : 0;
        if (savedInstanceState != null) {
            pendingRestoreIconBase =
                    savedInstanceState.getFloat("iconBaseRotation", Float.NaN);
        }

        OutlinedTextView titleOutline = (OutlinedTextView) findViewById(R.id.titleOutline);
        titleOutline.setOutlineWidthDp(1.7f);
        OutlinedTextView version = (OutlinedTextView) findViewById(R.id.versionText);
        version.setOutlineWidthDp(1.1f);
        version.setText("v" + AppInfo.versionName(this) + " · Android 12–17");
        TextView cardVersion = (TextView) findViewById(R.id.cardVersionText);
        cardVersion.setText("v" + AppInfo.versionName(this) + " · Android 12–17");

        homePageImage = (CoverImageView) findViewById(R.id.pageImage);
        // Keep the blue-haired girl's face and both ears visible while the image
        // still covers the complete screen.
        homePageImage.setFocus(HOME_FOCUS_X, HOME_FOCUS_Y);
        terminalPageImage = (CoverImageView) findViewById(R.id.terminalPageImage);
        terminalPageImage.setFocus(TERMINAL_FOCUS_X, TERMINAL_FOCUS_Y);
        permissionPageImage = (CoverImageView) findViewById(R.id.permissionPageImage);
        permissionPageImage.setFocus(PERMISSION_FOCUS_X, PERMISSION_FOCUS_Y);
        settingsPageImage = (CoverImageView) findViewById(R.id.settingsPageImage);
        settingsPageImage.setFocus(SETTINGS_FOCUS_X, SETTINGS_FOCUS_Y);
        pageViews = new CoverImageView[]{
                homePageImage, terminalPageImage, permissionPageImage, settingsPageImage
        };
        scrimTop = findViewById(R.id.scrimTop);
        scrimBottom = findViewById(R.id.scrimBottom);
        homeHeader = findViewById(R.id.homeHeader);
        settingsCardRow = findViewById(R.id.settingsCardRow);
        terminalActionRow = findViewById(R.id.terminalActionRow);
        if (terminalActionRow instanceof TerminalPanel) {
            terminalPanel = (TerminalPanel) terminalActionRow;
            terminalPanel.setBottomCardAnchor(findViewById(R.id.profileCard));
            terminalPanel.setMotionEnabled(
                    !Z8.terminalMotionDisabled(this));
        }
        terminalStatusLight = findViewById(R.id.terminalStatusLight);
        terminalActionCard = findViewById(R.id.terminalActionCard);
        terminalPlayPill = findViewById(R.id.terminalPlayPill);
        terminalPlayArrow = (ImageView) findViewById(R.id.terminalPlayArrow);
        terminalPlayPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleLanServiceFromCard();
            }
        });
        // Only the pill toggles the remote switch. The rest of the card is
        // inert, and a long press on the pill must not fall through as a tap.
        View.OnLongClickListener ignoreTerminalLongPress =
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        return true;
                    }
                };
        terminalPlayPill.setOnLongClickListener(ignoreTerminalLongPress);
        terminalLogText = (TextView) findViewById(R.id.terminalLogText);
        terminalPairCard = findViewById(R.id.terminalPairCard);
        terminalPairStatusLight = findViewById(R.id.terminalPairStatusLight);
        terminalPairPill = findViewById(R.id.terminalPairPill);
        terminalPairIcon = (ImageView) findViewById(R.id.terminalPairIcon);
        View.OnClickListener openPairing = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPcBindingGuide();
            }
        };
        terminalPairCard.setOnClickListener(openPairing);
        terminalPairPill.setOnClickListener(openPairing);
        terminalSoftwareCard = findViewById(R.id.terminalSoftwareCard);
        terminalSoftwarePill = findViewById(R.id.terminalSoftwarePill);
        terminalSoftwareIcon = (ImageView) findViewById(R.id.terminalSoftwareIcon);
        View.OnClickListener toggleSoftware = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleSoftwareRuntime();
            }
        };
        terminalSoftwareCard.setOnClickListener(toggleSoftware);
        terminalSoftwarePill.setOnClickListener(toggleSoftware);
        updateTerminalServiceIndicator();
        if (landscape) {
            configureLandscapeLayout();
        } else {
            float restoredBase = pendingRestoreIconBase;
            pendingRestoreIconBase = Float.NaN;
            View navRoot = findViewById(R.id.navContainer);
            if (!Float.isNaN(restoredBase) && Math.abs(restoredBase) > 1f
                    && !Z8.navMotionDisabled(this)) {
                animateIconsRotation(navRoot, restoredBase, 0f);
            } else {
                setIconsRotation(navRoot, 0f);
            }
            iconBaseRotation = 0f;
        }
        TextView updateLink = (TextView) findViewById(R.id.updateLink);
        updateLink.setPaintFlags(updateLink.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        updateLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showUpdateOrFeedbackDialog();
            }
        });

        mainNav = (LiquidGlassView) findViewById(R.id.mainNav);
        circleNav = (LiquidGlassView) findViewById(R.id.circleNav);
        circleNav.setShape(LiquidGlassView.Shape.SQUIRCLE);
        float navGlassInset = 12f * getResources().getDisplayMetrics().density;
        float circleNavInsetX = 13f * getResources().getDisplayMetrics().density;
        mainNav.setBaseInset(navGlassInset);
        circleNav.setBaseInset(navGlassInset);
        circleNav.setBaseInsetX(circleNavInsetX);

        // The house tab is the default selection. Clicking another tab moves
        // the frosted indicator; it stays inside the glass shapes.
        navIndicator = (NavIndicatorView) findViewById(R.id.navIndicator);
        navIndicator.setGlassContainers(mainNav, circleNav);
        centerNavRows();
        final int[] tabs = {
                R.id.tabHome, R.id.tabTerminal, R.id.tabBadge, R.id.tabGear
        };
        final DepthIconView[] activeIcons = {
                (DepthIconView) findViewById(R.id.activeIconHome),
                (DepthIconView) findViewById(R.id.activeIconTerminal),
                (DepthIconView) findViewById(R.id.activeIconBadge),
                (DepthIconView) findViewById(R.id.activeIconGear)
        };
        final float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < activeIcons.length; i++) {
            activeIcons[i].setVisibility(i == startPage ? View.VISIBLE : View.INVISIBLE);
            activeIcons[i].setScaleX(i == startPage ? 1.18f : 1f);
            activeIcons[i].setScaleY(i == startPage ? 1.18f : 1f);
            setIconScreenUpLift(activeIcons[i], i == startPage ? 2f * density : 0f);
        }
        final int[] activeTab = {startPage};
        setInitialRim(startPage);
        navIndicator.setPositionListener(new NavIndicatorView.PositionListener() {
            @Override
            public void onIndicatorPosition(float x, float velocity) {
                updateRimPosition(x, velocity);
            }
        });
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            findViewById(tabs[i]).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if ((index == 1 && Z8.hideTerminalIcon(MainActivity.this))
                            || (index == 2 && Z8.hidePermissionsIcon(MainActivity.this))) {
                        return;
                    }
                    if (activeTab[0] != index) {
                        showActiveIcon(activeIcons[activeTab[0]], false);
                        showActiveIcon(activeIcons[index], true);
                        activeTab[0] = index;
                    }
                    navIndicator.animateTo(v);
                    showPageForTab(index);
                }
            });
        }
        navIndicator.post(new Runnable() {
            @Override
            public void run() {
                navIndicator.jumpTo(findViewById(tabs[startPage]));
            }
        });

        // Keep the whole footer (old text + profile card) above the gesture bar.
        final View bottomGroup = findViewById(R.id.bottomGroup);
        final int baseBottom = bottomGroup.getPaddingBottom();
        bottomGroup.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                view.setPadding(view.getPaddingLeft(), view.getPaddingTop(),
                        view.getPaddingRight(), baseBottom + EdgeToEdge.bottomInset(insets));
                return insets;
            }
        });
        bottomGroup.requestApplyInsets();
        // Mirror the home profile card geometry: left 31‰, width 84%,
        // right 129‰ of the short side (in landscape that is the screen
        // height, matching bottomGroup's shortSide width).
        final int settingsPadTop = settingsCardRow.getPaddingTop();
        final View settingsCardStack = findViewById(R.id.settingsCardStack);
        settingsCardRow.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                DisplayMetrics metrics = getResources().getDisplayMetrics();
                int shortSide = Math.min(metrics.widthPixels, metrics.heightPixels);
                int sideStart = Math.round(shortSide * 0.031f);
                int sideEnd = Math.round(shortSide * 0.129f);
                int stackWidth = Math.round(shortSide * 0.84f);
                view.setPadding(
                        sideStart,
                        settingsPadTop + EdgeToEdge.topInset(insets),
                        sideEnd,
                        view.getPaddingBottom());
                ViewGroup.LayoutParams stackParams = settingsCardStack.getLayoutParams();
                if (stackParams.width != stackWidth) {
                    stackParams.width = stackWidth;
                    settingsCardStack.setLayoutParams(stackParams);
                }
                return insets;
            }
        });
        settingsCardRow.requestApplyInsets();
        permissionPanel = (PermissionPanel) findViewById(R.id.permissionPanel);
        permissionPanel.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                FrameLayout.LayoutParams lp =
                        (FrameLayout.LayoutParams) view.getLayoutParams();
                float density = getResources().getDisplayMetrics().density;
                int side = Math.round(16f * density);
                int leftInset = EdgeToEdge.leftInset(insets);
                int rightInset = EdgeToEdge.rightInset(insets);
                int topInset = EdgeToEdge.topInset(insets);
                int bottomInset = EdgeToEdge.bottomInset(insets);
                if (landscape) {
                    int clear = Math.round(98f * density);
                    lp.leftMargin = leftInset + (navRotation > 0f ? clear : side);
                    lp.rightMargin = rightInset + (navRotation < 0f ? clear : side);
                    // Keep the geometric curl anchored to the physical screen
                    // bottom in both landscape orientations. Any system
                    // gesture strip overlays the end of the band instead of
                    // pushing the curl upward.
                    lp.bottomMargin = 0;
                } else {
                    lp.leftMargin = leftInset + side;
                    lp.rightMargin = rightInset + side;
                    // Extend all the way to the physical bottom so the curled
                    // end of the strip runs behind the navigation glass; the
                    // bar (Z=21) covers the start of the roll.
                    lp.bottomMargin = 0;
                    // End the fade 24dp below the top of the navigation glass
                    // so the gradient runs into the bar with no empty strip.
                    permissionPanel.setBottomFadeInset(
                            bottomInset + Math.round(44f * density));
                }
                if (landscape) {
                    // Landscape has no bottom navigation glass to blend into.
                    // Push the alpha fade entirely past the physical bottom
                    // border, leaving the geometric curl at the list's end so
                    // the content reaches the screen edge like the system
                    // navigation bar instead of ending above it.
                    permissionPanel.setBottomFadeInset(
                            -Math.round(240f * density));
                }
                // Keep enough scrollable space below the last row that it can
                // be scrolled completely above the 280dp fade/curl band and
                // remain readable.
                view.setPadding(0, topInset + Math.round(10f * density), 0,
                        Math.round(304f * density));
                view.setLayoutParams(lp);
                return insets;
            }
        });
        // Keep the option list above the page artwork but below the glass
        // navigation bar (which lives in bottomGroup in portrait and is
        // reparented above the panel in landscape).
        ViewGroup rootLayer = (ViewGroup) findViewById(R.id.root);
        View navLayer = findViewById(R.id.bottomGroup);
        int navLayerIndex = rootLayer.indexOfChild(navLayer);
        if (navLayerIndex >= 0) {
            ViewGroup.LayoutParams panelParams = permissionPanel.getLayoutParams();
            rootLayer.removeView(permissionPanel);
            rootLayer.addView(permissionPanel, navLayerIndex, panelParams);
        }
        permissionPanel.requestApplyInsets();
        // The terminal cards also scroll behind the glass dock; keep the
        // dock above the page panel in both draw and touch order.
        if (terminalPanel != null) {
            int dockIndex = rootLayer.indexOfChild(navLayer);
            if (dockIndex >= 0) {
                ViewGroup.LayoutParams panelParams = terminalPanel.getLayoutParams();
                rootLayer.removeView(terminalPanel);
                rootLayer.addView(terminalPanel, dockIndex, panelParams);
            }
        }
        findViewById(R.id.settingsInternetIcon).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                permissionPanel.showInternetLanguageDialog();
            }
        });
        View moonIcon = findViewById(R.id.settingsMoonIcon);
        moonIcon.setAlpha(BackgroundStyle.isDeveloper(this) ? 0.35f : 1f);
        moonIcon.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showBackgroundThemeDialog();
            }
        });
        findViewById(R.id.settingsMegaphoneIcon).setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showAnnouncementDialog();
                    }
                });
        findViewById(R.id.settingsLanIcon).setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showLanRemoteDialog();
                    }
                });
        findViewById(R.id.settingsDocumentIcon).setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showTutorialDialog();
                    }
                });
        // The LAN icon must always be the right-most/top-most child in this
        // horizontal icon row; placing the document icon before it in XML is
        // also enforced here so future icon additions cannot change the order.
        View settingsLanIcon = findViewById(R.id.settingsLanIcon);
        if (settingsLanIcon != null && settingsLanIcon.getParent() instanceof ViewGroup) {
            ((ViewGroup) settingsLanIcon.getParent()).bringChildToFront(settingsLanIcon);
        }
        f7Tool = findViewById(R.id.f7Tool);
        f7Mark = findViewById(R.id.f7Mark);
        f7Mark.setText(Z8.stamp());
        f7Mark.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                DiagLog.event("log menu: long-press date");
                showLogDialog();
                return true;
            }
        });
        f7Tool.setVisibility(Z8.has(this) ? View.VISIBLE : View.GONE);
        findViewById(R.id.authorAvatar).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (f7a < Z8.aGoal()) {
                    f7a++;
                }
                if (f7a >= Z8.aGoal() && !f7Date) {
                    f7Date = true;
                    f7Mark.setText(Z8.stamp());
                    f7Mark.setVisibility(View.VISIBLE);
                    DiagLog.event("settings avatar: date stamp shown");
                }
            }
        });
        f7Tool.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DiagLog.event("developer page opened");
                startActivity(new Intent(MainActivity.this, V7Activity.class));
                if (Z8.otherMotionDisabled(MainActivity.this)) {
                    overridePendingTransition(0, 0);
                }
            }
        });
        showPage(startPage);
        registerLandscapeDockListener();
        startPageBitmapPreload();
        disclaimerHandledThisStart = false;
        Intent launchIntent = getIntent();
        disclaimerResumeSkipped = launchIntent != null
                && (launchIntent.hasExtra("g8")
                || launchIntent.getBooleanExtra("skip_disclaimer", false));
        // A rotation recreates this Activity with the saved state of the
        // previous instance. If that instance already handled the disclaimer
        // for this launch, the recreated one must not show it again.
        disclaimerConfigChange = savedInstanceState != null
                && savedInstanceState.getBoolean(STATE_DISCLAIMER_HANDLED, false);
        installBackgroundTransitionOverlay();
    }

    /** Silver-white outlines for cards over the gray and true-black backdrops. */
    private void applyThemeCardBorders() {
        boolean silver = BackgroundStyle.isSilverBorderTheme(this);
        int profile = silver
                ? R.drawable.bg_profile_card_silver
                : R.drawable.bg_profile_card;
        int glass = silver
                ? R.drawable.dialog_glass_bg_silver
                : R.drawable.dialog_glass_bg;
        int[] profileIds = {
                R.id.profileCard, R.id.settingsAuthorCard, R.id.settingsSmallCard
        };
        for (int id : profileIds) {
            View view = findViewById(id);
            if (view != null) {
                view.setBackgroundResource(profile);
            }
        }
        int[] glassIds = {
                R.id.terminalActionCard, R.id.terminalLogCard,
                R.id.terminalPairCard, R.id.terminalSoftwareCard
        };
        for (int id : glassIds) {
            View view = findViewById(id);
            if (view != null) {
                view.setBackgroundResource(glass);
            }
        }
    }

    private void showLogDialog() {
        float density = getResources().getDisplayMetrics().density;
        String defaultPath = DiagLog.defaultSaveDirectory();
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Math.round(20f * density), Math.round(4f * density),
                Math.round(20f * density), Math.round(4f * density));

        TextView saveDefault = logMenuOption(L10n.tr(
                "保存最近 1.5 分钟日志",
                "Save the last 1.5 minutes of logs"), density);
        content.addView(saveDefault, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView hint = new TextView(this);
        hint.setText(L10n.tr("保存位置（长按路径可复制）",
                "Save location (long-press the path to copy)"));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        hint.setTextColor(0x99FFFFFF);
        hint.setIncludeFontPadding(false);
        hint.setPadding(Math.round(3f * density), 0,
                Math.round(3f * density), 0);
        hint.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                copyLogPath(defaultPath);
                return true;
            }
        });
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        hintParams.topMargin = Math.round(2f * density);
        content.addView(hint, hintParams);

        final TextView pathView = new TextView(this);
        pathView.setText(defaultPath);
        pathView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        pathView.setTypeface(Typeface.MONOSPACE);
        pathView.setTextColor(0xCCF0D49B);
        pathView.setIncludeFontPadding(false);
        pathView.setLineSpacing(Math.round(2f * density), 1f);
        pathView.setPadding(Math.round(3f * density), Math.round(2f * density),
                Math.round(3f * density), Math.round(10f * density));
        pathView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                copyLogPath(defaultPath);
                return true;
            }
        });
        LinearLayout.LayoutParams pathParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        content.addView(pathView, pathParams);

        TextView saveAs = logMenuOption(L10n.tr(
                "保存最近 1.5 分钟日志至…",
                "Save the last 1.5 minutes of logs to…"), density);
        LinearLayout.LayoutParams saveAsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        saveAsParams.topMargin = Math.round(4f * density);
        content.addView(saveAs, saveAsParams);

        TextView deleteDefault = logMenuOption(L10n.tr(
                "删除默认路径下保存的全部日志",
                "Delete all logs saved in the default location"), density);
        deleteDefault.setTextColor(0xFFFF8A80);
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        deleteParams.topMargin = Math.round(2f * density);
        content.addView(deleteDefault, deleteParams);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(L10n.tr("日志", "Logs"))
                .setMessage(L10n.tr("选择保存方式：", "Choose how to save:"))
                .setView(content)
                .setNegativeButton(L10n.tr("取消", "Cancel"), null)
                .create();
        saveDefault.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                saveLogsToDefault();
            }
        });
        saveAs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                showFileManagerChooser();
            }
        });
        deleteDefault.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                deleteDefaultLogs();
            }
        });
        // Long dialog: use a smaller upward shift so it sits lower on screen.
        DialogChrome.show(this, dialog, null, true, 40f);
    }

    /**
     * The megaphone on the settings card opens a long dialog with three large
     * section headings and the same frosted indicator as the navigation bar.
     */
    private void showAnnouncementDialog() {
        final float density = getResources().getDisplayMetrics().density;
        final String version = AppInfo.versionName(this);
        final String notice = getString(R.string.megaphone_message, version);
        final String statement = getString(R.string.megaphone_statement, version);
        final String changelog = getString(R.string.megaphone_changelog, version);
        final String noticeLabel = getString(R.string.megaphone_tab_notice);
        final String statementLabel = getString(R.string.megaphone_tab_statement);
        final String changelogLabel = getString(R.string.megaphone_tab_changelog);
        // The megaphone entry itself is always visible. The Statement tab can
        // be hidden from the developer options; the other two tabs remain.
        final boolean showStatement = !Z8.hideStatementOption(this);
        final String[] contents = showStatement
                ? new String[]{notice, statement, changelog}
                : new String[]{notice, changelog};
        final String[] labels = showStatement
                ? new String[]{noticeLabel, statementLabel, changelogLabel}
                : new String[]{noticeLabel, changelogLabel};
        final int statementIndex = showStatement ? 1 : -1;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, Math.round(6f * density), 0, 0);

        LinearLayout headingRow = new LinearLayout(this);
        headingRow.setOrientation(LinearLayout.HORIZONTAL);
        headingRow.setPadding(Math.round(22f * density), 0,
                Math.round(22f * density), 0);
        final TextView[] tabs = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView tab = new TextView(this);
            tab.setText(labels[i]);
            tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
            tab.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tab.setIncludeFontPadding(false);
            tab.setGravity(Gravity.CENTER);
            tab.setSingleLine(true);
            tab.setPadding(0, Math.round(6f * density), 0, Math.round(8f * density));
            tab.setClickable(true);
            tab.setFocusable(true);
            TypedValue ripple = new TypedValue();
            if (getTheme().resolveAttribute(
                    android.R.attr.selectableItemBackgroundBorderless, ripple, true)) {
                tab.setBackgroundResource(ripple.resourceId);
            }
            headingRow.addView(tab, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tabs[i] = tab;
        }
        root.addView(headingRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        final NavIndicatorView indicator = new NavIndicatorView(this);
        indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(indicator, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.round(18f * density)));

        final TextView body = new TextView(this);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        body.setTextColor(0xE6FFFFFF);
        body.setIncludeFontPadding(false);
        body.setLineSpacing(Math.round(4f * density), 1.1f);
        body.setPadding(Math.round(2f * density), Math.round(10f * density),
                Math.round(2f * density), Math.round(2f * density));
        ScrollView scroll = new ScrollView(this);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setPadding(Math.round(22f * density), 0,
                Math.round(22f * density), 0);
        scroll.addView(body, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        int contentHeight = Math.round(Math.max(140f * density,
                Math.min(400f * density,
                        getResources().getDisplayMetrics().heightPixels * 0.45f)));
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, contentHeight));

        final View footerDivider = new View(this);
        footerDivider.setBackgroundColor(0x33FFFFFF);
        footerDivider.setVisibility(View.INVISIBLE);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.max(1, Math.round(density)));
        dividerParams.leftMargin = Math.round(22f * density);
        dividerParams.rightMargin = Math.round(22f * density);
        root.addView(footerDivider, dividerParams);

        final LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(Math.round(24f * density), Math.round(2f * density),
                Math.round(14f * density), Math.round(2f * density));
        TextView footerLabel = new TextView(this);
        footerLabel.setText(R.string.disclaimer_suppress_label);
        footerLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        footerLabel.setTextColor(0xCCFFFFFF);
        footerLabel.setIncludeFontPadding(false);
        footerLabel.setLineSpacing(Math.round(2f * density), 1f);
        footer.addView(footerLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final PermissionSwitch footerSwitch = new PermissionSwitch(this);
        footerSwitch.setChecked(Z8.disclaimerSuppressed(this));
        footerSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView,
                                                 boolean isChecked) {
                        Z8.setDisclaimerSuppressed(MainActivity.this, isChecked);
                    }
                });
        FrameLayout footerHost = new FrameLayout(this);
        footerHost.addView(footerSwitch);
        footer.addView(footerHost, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        // The row is reserved on every tab so switching tabs never changes the
        // dialog height; it is only shown for the Statement tab.
        footer.setVisibility(View.INVISIBLE);
        root.addView(footer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        final int[] selected = {0};
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            tabs[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectAnnouncementTab(index, tabs, body, indicator,
                            contents, selected, statementIndex, footer, footerSwitch,
                            footerDivider);
                }
            });
        }
        selectAnnouncementTab(0, tabs, body, indicator, contents, selected,
                statementIndex, footer, footerSwitch, footerDivider);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(root)
                .create();
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        DialogChrome.show(this, dialog, null, true, 160f, new Runnable() {
            @Override
            public void run() {
                if (tabs[selected[0]].getWidth() > 0) {
                    indicator.jumpTo(tabs[selected[0]]);
                }
            }
        });
        // Position the indicator once the dialog content has been measured.
        indicator.post(new Runnable() {
            @Override
            public void run() {
                if (tabs[0].getWidth() > 0) {
                    indicator.jumpTo(tabs[selected[0]]);
                } else {
                    indicator.post(this);
                }
            }
        });
    }

    /**
     * Documentation icon on the settings card. Reuses the long-dialog chrome
     * and height used by the announcement megaphone so the entrance, curl
     * reveal, lift and dismissal motion stay identical.
     */
    private void showTutorialDialog() {
        final float density = getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, Math.round(6f * density), 0, 0);

        LinearLayout headingRow = new LinearLayout(this);
        headingRow.setOrientation(LinearLayout.HORIZONTAL);
        headingRow.setGravity(Gravity.CENTER_VERTICAL);
        headingRow.setPadding(Math.round(22f * density), 0,
                Math.round(22f * density), 0);
        TextView title = new TextView(this);
        title.setText(R.string.tutorial_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setIncludeFontPadding(false);
        title.setTextColor(0xFFF0D49B);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setPadding(0, Math.round(6f * density), 0, Math.round(8f * density));
        headingRow.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(headingRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        View divider = new View(this);
        divider.setBackgroundColor(0x33FFFFFF);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.max(1, Math.round(density)));
        dividerParams.leftMargin = Math.round(22f * density);
        dividerParams.rightMargin = Math.round(22f * density);
        root.addView(divider, dividerParams);

        TextView body = new TextView(this);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        body.setTextColor(0xE6FFFFFF);
        body.setIncludeFontPadding(false);
        body.setLineSpacing(Math.round(4f * density), 1.1f);
        body.setPadding(Math.round(2f * density), Math.round(10f * density),
                Math.round(2f * density), Math.round(2f * density));
        body.setText(getString(R.string.tutorial_body, AppInfo.versionName(this)));
        ScrollView scroll = new ScrollView(this);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setPadding(Math.round(22f * density), 0,
                Math.round(22f * density), 0);
        scroll.addView(body, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        int contentHeight = Math.round(Math.max(140f * density,
                Math.min(400f * density,
                        getResources().getDisplayMetrics().heightPixels * 0.45f)));
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, contentHeight));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(root)
                .create();
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        DialogChrome.show(this, dialog, null, true, 160f);
    }

    private void showBackgroundThemeDialog() {
        final String[] values = {
                BackgroundStyle.THEME_WHITE,
                BackgroundStyle.THEME_SILVER,
                BackgroundStyle.THEME_GRAY,
                BackgroundStyle.THEME_BLACK,
                BackgroundStyle.THEME_SYSTEM
        };
        final String[] labels = {
                getString(R.string.bg_theme_white),
                getString(R.string.bg_theme_silver),
                getString(R.string.bg_theme_gray),
                getString(R.string.bg_theme_black),
                getString(R.string.bg_theme_system)
        };
        final boolean simpleMode = !BackgroundStyle.isDeveloper(this);
        final int[] selected = {
                BackgroundStyle.themeIndex(BackgroundStyle.themeChoice(this))
        };
        final boolean[] themeChanged = {false};
        RadioGroup group = new RadioGroup(this);
        group.setOrientation(RadioGroup.VERTICAL);
        group.setPadding(dp(20f), dp(4f), dp(20f), 0);
        for (int i = 0; i < labels.length; i++) {
            RadioButton button = new RadioButton(this);
            button.setId(0x5400 + i);
            button.setText(labels[i]);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            button.setTextColor(simpleMode ? 0xE6FFFFFF : 0x73FFFFFF);
            button.setPadding(dp(4f), dp(8f), dp(4f), dp(8f));
            button.setChecked(i == selected[0]);
            button.setEnabled(simpleMode);
            button.setAlpha(simpleMode ? 1f : 0.42f);
            group.addView(button);
        }
        group.setEnabled(simpleMode);
        group.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup radioGroup, int checkedId) {
                selected[0] = checkedId - 0x5400;
            }
        });
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.bg_theme_title)
                .setMessage(simpleMode
                        ? R.string.bg_theme_message
                        : R.string.bg_theme_unavailable)
                .setView(group)
                .setNegativeButton(L10n.tr("取消", "Cancel"), null)
                .setPositiveButton(L10n.tr("确定", "OK"),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                if (!simpleMode) {
                                    return;
                                }
                                int index = selected[0];
                                if (index < 0 || index >= values.length) {
                                    return;
                                }
                                String previous =
                                        BackgroundStyle.themeChoice(MainActivity.this);
                                BackgroundStyle.setThemeChoice(
                                        MainActivity.this, values[index]);
                                if (!previous.equals(values[index])) {
                                    themeChanged[0] = true;
                                }
                                L10n.makeText(MainActivity.this,
                                        L10n.tr("已选择背景主题：", "Background theme: ")
                                                + labels[index],
                                        Toast.LENGTH_SHORT).show();
                            }
                        })
                .create();
        DialogChrome.show(this, dialog, new Runnable() {
            @Override
            public void run() {
                if (!themeChanged[0]) {
                    return;
                }
                // Let the dialog window and its depth scrim finish exiting
                // before capturing the clean page for the cross-fade.
                getWindow().getDecorView().postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing() && !isDestroyed()) {
                            recreateForBackgroundChange();
                        }
                    }
                }, 420L);
            }
        }, true, 160f);
        if (!simpleMode) {
            android.widget.Button ok = dialog.getButton(
                    DialogInterface.BUTTON_POSITIVE);
            if (ok != null) {
                ok.setEnabled(false);
                ok.setAlpha(0.32f);
            }
        }
    }

    private void selectAnnouncementTab(int index, TextView[] tabs, TextView body,
                                       NavIndicatorView indicator, String[] contents,
                                       int[] selected, int statementIndex,
                                       LinearLayout footer,
                                       PermissionSwitch footerSwitch,
                                       View footerDivider) {
        if (index < 0 || index >= tabs.length) {
            return;
        }
        selected[0] = index;
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setTextColor(i == index ? 0xFFF0D49B : 0xCCFFFFFF);
        }
        body.setText(contents[index]);
        boolean statementTab = statementIndex >= 0 && index == statementIndex;
        footer.setVisibility(statementTab ? View.VISIBLE : View.INVISIBLE);
        footerDivider.setVisibility(statementTab ? View.VISIBLE : View.INVISIBLE);
        if (statementTab) {
            footerSwitch.setChecked(Z8.disclaimerSuppressed(this));
        }
        if (Z8.otherMotionDisabled(this)) {
            indicator.jumpTo(tabs[index]);
        } else {
            indicator.animateTo(tabs[index]);
        }
    }

    private View lanDialogDivider() {
        View divider = new View(this);
        divider.setBackgroundColor(0x33FFFFFF);
        return divider;
    }

    /**
     * Settings for the opt-in LAN service. The access token and every status
     * are shown here on the phone; the server never exposes the token through
     * an unauthenticated endpoint.
     */
    private void showLanRemoteDialog() {
        // This dialog is intentionally manual-only: never open it from
        // lifecycle callbacks, services or background refreshes.
        if (!activityResumed || isFinishing() || isDestroyed() || lanDialogShowing) {
            return;
        }
        lanDialogShowing = true;
        stopTerminalAnimations();
        final float density = getResources().getDisplayMetrics().density;
        final String initialToken = LanRemoteConfig.getOrCreateToken(this);
        if (LanRemoteConfig.isEnabled(this)) {
            LanRemoteService.sync(this);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22f), dp(6f), dp(22f), dp(6f));

        TextView title = new TextView(this);
        title.setText(R.string.lan_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTextColor(0xFFF0D49B);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setIncludeFontPadding(false);
        root.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout serviceRow = new LinearLayout(this);
        serviceRow.setOrientation(LinearLayout.HORIZONTAL);
        serviceRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams serviceRowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        serviceRowParams.topMargin = dp(14f);
        root.addView(serviceRow, serviceRowParams);

        LinearLayout serviceText = new LinearLayout(this);
        serviceText.setOrientation(LinearLayout.VERTICAL);
        TextView serviceLabel = new TextView(this);
        serviceLabel.setText(R.string.lan_service_label);
        serviceLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        serviceLabel.setTextColor(0xE6FFFFFF);
        serviceLabel.setIncludeFontPadding(false);
        serviceText.addView(serviceLabel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        final TextView statusView = new TextView(this);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        statusView.setTextColor(0xCCFFFFFF);
        statusView.setIncludeFontPadding(false);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(4f);
        serviceText.addView(statusView, statusParams);
        serviceRow.addView(serviceText, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final PermissionSwitch serviceSwitch = new PermissionSwitch(this);
        serviceSwitch.setChecked(LanRemoteConfig.isEnabled(this));
        FrameLayout serviceHost = new FrameLayout(this);
        serviceHost.addView(serviceSwitch);
        serviceRow.addView(serviceHost, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView serviceHint = new TextView(this);
        serviceHint.setText(R.string.lan_service_hint);
        serviceHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        serviceHint.setTextColor(0xCCFFFFFF);
        serviceHint.setIncludeFontPadding(false);
        serviceHint.setLineSpacing(dp(3f), 1f);
        LinearLayout.LayoutParams serviceHintParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        serviceHintParams.topMargin = dp(6f);
        root.addView(serviceHint, serviceHintParams);

        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1f)));
        dividerParams.topMargin = dp(12f);
        dividerParams.bottomMargin = dp(12f);
        root.addView(lanDialogDivider(), dividerParams);

        TextView addressLabel = new TextView(this);
        addressLabel.setText(R.string.lan_address_label);
        addressLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        addressLabel.setTextColor(0xCCFFFFFF);
        addressLabel.setIncludeFontPadding(false);
        root.addView(addressLabel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        final TextView addressView = new TextView(this);
        addressView.setText("—");
        addressView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        addressView.setTextColor(0xFFF0D49B);
        addressView.setTypeface(Typeface.MONOSPACE);
        addressView.setIncludeFontPadding(false);
        addressView.setTextIsSelectable(true);
        LinearLayout.LayoutParams addressParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        addressParams.topMargin = dp(4f);
        root.addView(addressView, addressParams);

        TextView tokenLabel = new TextView(this);
        tokenLabel.setText(R.string.lan_token_label);
        tokenLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tokenLabel.setTextColor(0xCCFFFFFF);
        tokenLabel.setIncludeFontPadding(false);
        LinearLayout.LayoutParams tokenLabelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        tokenLabelParams.topMargin = dp(10f);
        root.addView(tokenLabel, tokenLabelParams);
        final TextView tokenView = new TextView(this);
        tokenView.setText(initialToken);
        tokenView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tokenView.setTextColor(0xE6FFFFFF);
        tokenView.setTypeface(Typeface.MONOSPACE);
        tokenView.setIncludeFontPadding(false);
        tokenView.setTextIsSelectable(true);
        tokenView.setLineSpacing(dp(3f), 1f);
        LinearLayout.LayoutParams tokenParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        tokenParams.topMargin = dp(4f);
        root.addView(tokenView, tokenParams);

        TextView authHint = new TextView(this);
        authHint.setText(R.string.lan_auth_hint);
        authHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        authHint.setTextColor(0xB3FFFFFF);
        authHint.setIncludeFontPadding(false);
        authHint.setLineSpacing(dp(3f), 1f);
        LinearLayout.LayoutParams authHintParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        authHintParams.topMargin = dp(8f);
        root.addView(authHint, authHintParams);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView copyInfo = logMenuOption(
                getString(R.string.lan_copy_info), density);
        actions.addView(copyInfo);
        TextView resetToken = logMenuOption(
                getString(R.string.lan_reset_token), density);
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        resetParams.leftMargin = dp(10f);
        actions.addView(resetToken, resetParams);
        root.addView(actions, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams secondDividerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1f)));
        secondDividerParams.topMargin = dp(4f);
        secondDividerParams.bottomMargin = dp(12f);
        root.addView(lanDialogDivider(), secondDividerParams);

        LinearLayout controlRow = new LinearLayout(this);
        controlRow.setOrientation(LinearLayout.HORIZONTAL);
        controlRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView controlLabel = new TextView(this);
        controlLabel.setText(R.string.lan_allow_control_label);
        controlLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        controlLabel.setTextColor(0xE6FFFFFF);
        controlLabel.setIncludeFontPadding(false);
        controlLabel.setLineSpacing(dp(3f), 1f);
        controlRow.addView(controlLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final PermissionSwitch controlSwitch = new PermissionSwitch(this);
        controlSwitch.setChecked(LanRemoteConfig.allowControl(this));
        FrameLayout controlHost = new FrameLayout(this);
        controlHost.addView(controlSwitch);
        controlRow.addView(controlHost, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(controlRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView controlHint = new TextView(this);
        controlHint.setText(R.string.lan_allow_control_hint);
        controlHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        controlHint.setTextColor(0xFFF0D49B);
        controlHint.setIncludeFontPadding(false);
        controlHint.setLineSpacing(dp(3f), 1f);
        LinearLayout.LayoutParams controlHintParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        controlHintParams.topMargin = dp(6f);
        root.addView(controlHint, controlHintParams);

        LinearLayout.LayoutParams thirdDividerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1f)));
        thirdDividerParams.topMargin = dp(12f);
        thirdDividerParams.bottomMargin = dp(12f);
        root.addView(lanDialogDivider(), thirdDividerParams);

        final TextView backendView = new TextView(this);
        backendView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        backendView.setTextColor(0xCCFFFFFF);
        backendView.setIncludeFontPadding(false);
        backendView.setLineSpacing(dp(3f), 1f);
        root.addView(backendView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        final TextView storageView = new TextView(this);
        storageView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        storageView.setTextColor(0xCCFFFFFF);
        storageView.setIncludeFontPadding(false);
        storageView.setLineSpacing(dp(3f), 1f);
        LinearLayout.LayoutParams storageParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        storageParams.topMargin = dp(6f);
        root.addView(storageView, storageParams);

        TextView apiHint = new TextView(this);
        apiHint.setText(R.string.lan_api_hint);
        apiHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        apiHint.setTextColor(0x99FFFFFF);
        apiHint.setIncludeFontPadding(false);
        apiHint.setLineSpacing(dp(3f), 1f);
        LinearLayout.LayoutParams apiHintParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        apiHintParams.topMargin = dp(10f);
        root.addView(apiHint, apiHintParams);

        TextView bootHint = new TextView(this);
        bootHint.setText(R.string.lan_boot_hint);
        bootHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        bootHint.setTextColor(0x99FFFFFF);
        bootHint.setIncludeFontPadding(false);
        bootHint.setLineSpacing(dp(3f), 1f);
        LinearLayout.LayoutParams bootHintParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        bootHintParams.topMargin = dp(10f);
        root.addView(bootHint, bootHintParams);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(root)
                .create();
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);

        serviceSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView,
                                                 boolean isChecked) {
                        if (isChecked) {
                            AppRuntime.activate(MainActivity.this);
                        }
                        LanRemoteConfig.setEnabled(MainActivity.this, isChecked);
                        LanRemoteService.sync(MainActivity.this);
                        updateTerminalServiceIndicator();
                    }
                });
        controlSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView,
                                                 boolean isChecked) {
                        if (isChecked) {
                            AppRuntime.activate(MainActivity.this);
                        }
                        LanRemoteConfig.setAllowControl(MainActivity.this, isChecked);
                        updateTerminalServiceIndicator();
                    }
                });
        copyInfo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String url = LanRemoteService.getUrl();
                if (url == null) {
                    Toast.makeText(MainActivity.this, R.string.lan_not_ready,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                String infoData = "url=" + url + "\ntoken="
                        + LanRemoteConfig.getOrCreateToken(MainActivity.this);
                ClipboardManager clipboard = (ClipboardManager)
                        getSystemService(CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText(
                            "Liujin LAN access", infoData));
                    Toast.makeText(MainActivity.this, R.string.lan_copy_done,
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
        resetToken.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String token = LanRemoteConfig.regenerateToken(MainActivity.this);
                tokenView.setText(token);
                Toast.makeText(MainActivity.this, R.string.lan_token_reset,
                        Toast.LENGTH_SHORT).show();
            }
        });

        final Handler poll = new Handler(Looper.getMainLooper());
        final int[] pollCount = {0};
        final boolean[] backendBusy = {false};
        final Runnable refreshBackend = new Runnable() {
            @Override
            public void run() {
                if (backendBusy[0]) {
                    return;
                }
                backendBusy[0] = true;
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final String backendId =
                                PrivilegedShell.availableBackend(MainActivity.this);
                        final boolean allFiles = Environment.isExternalStorageManager();
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                backendBusy[0] = false;
                                if (!dialog.isShowing()) {
                                    return;
                                }
                                String backend;
                                if ("local_adb".equals(backendId)) {
                                    backend = getString(R.string.lan_backend_local_adb);
                                } else if ("shizuku".equals(backendId)) {
                                    backend = getString(R.string.lan_backend_shizuku);
                                } else if ("root".equals(backendId)) {
                                    backend = getString(R.string.lan_backend_root);
                                } else {
                                    backend = getString(R.string.lan_backend_none);
                                }
                                backendView.setText(getString(R.string.lan_backend_label)
                                        + ": " + backend);
                                storageView.setText(allFiles
                                        ? R.string.lan_storage_ok
                                        : R.string.lan_storage_missing);
                            }
                        });
                    }
                }, "liujin-lan-backend").start();
            }
        };
        poll.post(new Runnable() {
            @Override
            public void run() {
                boolean enabled = LanRemoteConfig.isEnabled(MainActivity.this);
                int state = LanRemoteService.getStatus();
                String status;
                if (!enabled) {
                    status = getString(R.string.lan_status_stopped);
                } else {
                    switch (state) {
                        case LanRemoteService.STATUS_STARTING:
                            status = getString(R.string.lan_status_starting);
                            break;
                        case LanRemoteService.STATUS_WAITING:
                            status = getString(R.string.lan_status_waiting);
                            break;
                        case LanRemoteService.STATUS_RUNNING:
                            status = getString(R.string.lan_status_running);
                            break;
                        case LanRemoteService.STATUS_ERROR:
                            int error = LanRemoteService.getErrorCode();
                            if (error == LanRemoteService.ERROR_LOCAL_PERMISSION) {
                                status = getString(
                                        R.string.lan_status_local_permission);
                            } else if (error == LanRemoteService.ERROR_BIND) {
                                status = getString(R.string.lan_status_bind_failed);
                            } else if (error == LanRemoteService.ERROR_FOREGROUND) {
                                status = getString(
                                        R.string.lan_status_foreground_failed);
                            } else {
                                status = getString(R.string.lan_status_failed);
                            }
                            break;
                        default:
                            status = getString(R.string.lan_status_stopped);
                            break;
                    }
                }
                statusView.setText(status);
                statusView.setTextColor(state == LanRemoteService.STATUS_RUNNING
                        && enabled ? 0xFFF0D49B : 0xCCFFFFFF);
                String url = LanRemoteService.getUrl();
                addressView.setText(url == null ? "—" : url);

                if ((pollCount[0]++ & 3) == 0) {
                    refreshBackend.run();
                }
                poll.postDelayed(this, 800L);
            }
        });

        dialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(DialogInterface d) {
                // Stop polling immediately when Back or the scrim is used,
                // before the exit animation finishes.
                poll.removeCallbacksAndMessages(null);
            }
        });
        DialogChrome.show(this, dialog, new Runnable() {
            @Override
            public void run() {
                poll.removeCallbacksAndMessages(null);
                lanDialogShowing = false;
                updateTerminalServiceIndicator();
            }
        }, true, 80f);
        refreshBackend.run();
    }

    private void updateTerminalServiceIndicator() {
        if (terminalStatusLight == null || terminalActionCard == null) {
            return;
        }
        boolean enabled;
        if (terminalMasterPendingOn != null) {
            enabled = terminalMasterPendingOn.booleanValue();
        } else if (Boolean.FALSE.equals(terminalSoftwarePendingOn)) {
            enabled = false;
        } else {
            enabled = isRemoteMasterOn();
        }
        boolean stateChanged = terminalMasterVisualOn != null
                && terminalMasterVisualOn.booleanValue() != enabled;
        terminalMasterVisualOn = Boolean.valueOf(enabled);
        terminalStatusLight.setBackgroundResource(enabled
                ? R.drawable.bg_status_on : R.drawable.bg_status_off);
        if (terminalPlayArrow != null) {
            terminalPlayArrow.setImageResource(enabled
                    ? R.drawable.ic_execution_close
                    : R.drawable.ic_execution_play);
        }
        terminalActionCard.setContentDescription(getString(enabled
                ? R.string.terminal_lan_card_on
                : R.string.terminal_lan_card_off));
        if (terminalPlayPill != null) {
            terminalPlayPill.setContentDescription(getString(enabled
                    ? R.string.terminal_lan_button_disable
                    : R.string.terminal_lan_button_enable));
        }
        updateTerminalLogCard();
        updateTerminalPairIndicator();
        updateTerminalSoftwareIndicator();
        updateTerminalMasterAnimations(stateChanged);
    }

    private void updateTerminalSoftwareIndicator() {
        if (terminalSoftwareCard == null || terminalSoftwareIcon == null) {
            return;
        }
        boolean running = terminalSoftwarePendingOn != null
                ? terminalSoftwarePendingOn.booleanValue()
                : AppRuntime.isRunning(this);
        boolean stateChanged = terminalSoftwareVisualOn != null
                && terminalSoftwareVisualOn.booleanValue() != running;
        terminalSoftwareVisualOn = Boolean.valueOf(running);
        terminalSoftwareIcon.setImageResource(running
                ? R.drawable.ic_execution_check : R.drawable.ic_execution_alert);
        terminalSoftwareCard.setContentDescription(getString(running
                ? R.string.terminal_software_card_on
                : R.string.terminal_software_card_off));
        if (terminalSoftwarePill != null) {
            terminalSoftwarePill.setContentDescription(getString(running
                    ? R.string.terminal_software_button_on
                    : R.string.terminal_software_button_off));
        }
        updateTerminalSoftwareAnimations(stateChanged, running);
    }

    private void updateTerminalLogCard() {
        if (terminalLogText == null || currentPage != 1) {
            return;
        }
        String value;
        if (!isRemoteMasterOn()) {
            value = getString(R.string.terminal_log_inactive);
        } else {
            ExecutionLogStore.refresh(this);
            String recent = ExecutionLogStore.getText();
            value = recent == null || recent.isEmpty()
                    ? getString(R.string.terminal_log_active)
                    : recent;
        }
        if (!value.contentEquals(terminalLogText.getText())) {
            terminalLogText.setText(value);
            animateTerminalLogTextUpdate();
        }
    }

    private void toggleLanServiceFromCard() {
        if (softwareToggleBusy) {
            return;
        }
        boolean currentlyOn;
        synchronized (masterWorkerLock) {
            currentlyOn = masterRequestedOn != null
                    ? masterRequestedOn.booleanValue() : isRemoteMasterOn();
        }
        final boolean enable = !currentlyOn;
        boolean startWorker = false;
        synchronized (masterWorkerLock) {
            masterRequestedOn = Boolean.valueOf(enable);
            terminalMasterPendingOn = Boolean.valueOf(enable);
            if (!masterWorkerRunning) {
                masterWorkerRunning = true;
                masterToggleBusy = true;
                startWorker = true;
            }
        }
        if (enable && !AppRuntime.isRunning(this)) {
            AppRuntime.activate(this);
        }
        updateTerminalServiceIndicator();
        if (!startWorker) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                runMasterWorker();
            }
        }, "liujin-master-toggle").start();
    }

    /**
     * Applies the latest requested remote state. Further taps only replace the
     * request, so the visual switch reacts immediately without overlapping
     * wireless-debugging writes.
     */
    private void runMasterWorker() {
        while (true) {
            Boolean requested;
            synchronized (masterWorkerLock) {
                requested = masterRequestedOn;
                if (requested == null) {
                    masterWorkerRunning = false;
                    masterToggleBusy = false;
                    break;
                }
            }
            applyMasterState(requested.booleanValue());
            synchronized (masterWorkerLock) {
                if (requested.equals(masterRequestedOn)) {
                    masterRequestedOn = null;
                    masterWorkerRunning = false;
                    masterToggleBusy = false;
                    break;
                }
            }
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                synchronized (masterWorkerLock) {
                    if (masterWorkerRunning || masterRequestedOn != null) {
                        return;
                    }
                }
                terminalMasterPendingOn = null;
                updateTerminalServiceIndicator();
            }
        });
    }

    private void applyMasterState(boolean enable) {
        try {
            if (!enable) {
                LanRemoteConfig.setEnabled(this, false);
                LanRemoteConfig.setAllowControl(this, false);
                LanRemoteService.sync(this);
                WirelessAdb.setWirelessDebuggingEnabled(this, false);
                DiagLog.event("master off: lan=off control=off");
                return;
            }
            boolean localReady = WirelessAdb.isLocalAdbReady(this);
            if (localReady) {
                // Obtain the development permission while the embedded
                // shell is alive, so the next enable can be silent.
                WirelessAdb.ensureMasterPermissions(this);
            }
            boolean bound;
            if (localReady) {
                Integer detected = WirelessAdb.detectPcBinding(this);
                bound = detected != null
                        ? detected.intValue() == 1
                        : WirelessAdb.isPcBindingVerified(this);
            } else {
                bound = WirelessAdb.isPcBindingVerified(this);
            }
            if (!bound) {
                DiagLog.event("master on blocked: phone-PC binding not verified");
                return;
            }
            if (!WirelessAdb.setWirelessDebuggingEnabled(this, true)) {
                DiagLog.event("master on failed: wireless ADB switch");
                return;
            }
            LanRemoteConfig.setEnabled(this, true);
            LanRemoteConfig.setAllowControl(this, true);
            LanRemoteService.sync(this);
            DiagLog.event("master on: lan=on control=on");
        } catch (Throwable error) {
            DiagLog.event("master toggle failed: " + error.getClass().getSimpleName());
        }
    }

    private boolean isRemoteMasterOn() {
        return AppRuntime.isRunning(this)
                && LanRemoteConfig.isEnabled(this) && LanRemoteConfig.allowControl(this)
                && WirelessAdb.isWirelessDebuggingEnabled(this);
    }

    private void toggleSoftwareRuntime() {
        if (masterToggleBusy) {
            return;
        }
        boolean currentlyOn;
        synchronized (softwareWorkerLock) {
            currentlyOn = softwareRequestedOn != null
                    ? softwareRequestedOn.booleanValue() : AppRuntime.isRunning(this);
        }
        final boolean enable = !currentlyOn;
        boolean startWorker = false;
        synchronized (softwareWorkerLock) {
            softwareRequestedOn = Boolean.valueOf(enable);
            terminalSoftwarePendingOn = Boolean.valueOf(enable);
            if (!softwareWorkerRunning) {
                softwareWorkerRunning = true;
                softwareToggleBusy = true;
                startWorker = true;
            }
        }
        updateTerminalServiceIndicator();
        if (!startWorker) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                runSoftwareWorker();
            }
        }, "liujin-software-toggle").start();
    }

    private void runSoftwareWorker() {
        while (true) {
            Boolean requested;
            synchronized (softwareWorkerLock) {
                requested = softwareRequestedOn;
                if (requested == null) {
                    softwareWorkerRunning = false;
                    softwareToggleBusy = false;
                    break;
                }
            }
            applySoftwareState(requested.booleanValue());
            synchronized (softwareWorkerLock) {
                if (requested.equals(softwareRequestedOn)) {
                    softwareRequestedOn = null;
                    softwareWorkerRunning = false;
                    softwareToggleBusy = false;
                    break;
                }
            }
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                synchronized (softwareWorkerLock) {
                    if (softwareWorkerRunning || softwareRequestedOn != null) {
                        return;
                    }
                }
                terminalSoftwarePendingOn = null;
                updateTerminalServiceIndicator();
            }
        });
    }

    private void applySoftwareState(boolean enable) {
        try {
            if (enable) {
                if (AppRuntime.isRunning(this)) {
                    return;
                }
                boolean resumeRemote = AppRuntime.consumeResumeRemote(this);
                AppRuntime.activate(this, !resumeRemote);
                DiagLog.event("software runtime on");
                if (resumeRemote
                        && WirelessAdb.setWirelessDebuggingEnabled(this, true)) {
                    LanRemoteService.sync(this);
                }
                return;
            }
            if (!AppRuntime.isRunning(this)) {
                return;
            }
            boolean resumeRemote = isRemoteMasterOn();
            AppRuntime.suspend(this, resumeRemote);
            DiagLog.event("software runtime off");
            if (resumeRemote) {
                WirelessAdb.setWirelessDebuggingEnabled(this, false);
            }
        } catch (Throwable error) {
            DiagLog.event("software toggle failed: " + error.getClass().getSimpleName());
        }
    }

    /**
     * The pairing card lights green only when the system has both ADB and
     * wireless debugging enabled. Its button opens the Developer options page
     * where the user can enable wireless debugging and pair with a code.
     */
    private void updateTerminalPairIndicator() {
        if (terminalPairStatusLight == null || terminalPairCard == null) {
            return;
        }
        boolean ready = WirelessAdb.isPcBindingVerified(this);
        boolean stateChanged = terminalPairVisualOn != null
                && terminalPairVisualOn.booleanValue() != ready;
        terminalPairVisualOn = Boolean.valueOf(ready);
        terminalPairStatusLight.setBackgroundResource(ready
                ? R.drawable.bg_status_on : R.drawable.bg_status_off);
        terminalPairCard.setContentDescription(getString(ready
                ? R.string.terminal_pair_card_on
                : R.string.terminal_pair_card_off));
        if (terminalPairPill != null) {
            terminalPairPill.setContentDescription(getString(ready
                    ? R.string.terminal_pair_button_on
                    : R.string.terminal_pair_button_off));
        }
        updateTerminalPairAnimations(stateChanged);
    }

    private boolean terminalAnimationsAllowed() {
        return activityResumed && currentPage == 1
                && terminalActionRow != null
                && terminalActionRow.getVisibility() == View.VISIBLE
                && !lanDialogShowing
                && !Z8.terminalMotionDisabled(this);
    }

    private void updateTerminalMasterAnimations(boolean stateChanged) {
        if (!terminalAnimationsAllowed()) {
            return;
        }
        boolean enabled = terminalMasterVisualOn != null
                && terminalMasterVisualOn.booleanValue();
        if (stateChanged || terminalMasterLightAnimator == null) {
            cancelAnimator(terminalMasterLightAnimator);
            terminalMasterLightAnimator =
                    startTerminalLightPulse(terminalStatusLight, enabled);
        }
        if (stateChanged || terminalMasterIconAnimator == null) {
            cancelAnimator(terminalMasterIconAnimator);
            terminalMasterIconAnimator = stateChanged
                    ? startTerminalMasterIconTransition(enabled)
                    : startTerminalMasterIconIdle();
        }
    }

    private void updateTerminalSoftwareAnimations(boolean stateChanged, boolean running) {
        if (!terminalAnimationsAllowed()) {
            return;
        }
        if (stateChanged || terminalSoftwareIconAnimator == null) {
            cancelAnimator(terminalSoftwareIconAnimator);
            terminalSoftwareIconAnimator = stateChanged
                    ? startTerminalSoftwareIconTransition(running)
                    : startTerminalSoftwareIconIdle();
        }
    }

    private void updateTerminalPairAnimations(boolean stateChanged) {
        if (!terminalAnimationsAllowed()) {
            return;
        }
        boolean bound = terminalPairVisualOn != null
                && terminalPairVisualOn.booleanValue();
        if (stateChanged || terminalPairLightAnimator == null) {
            cancelAnimator(terminalPairLightAnimator);
            terminalPairLightAnimator =
                    startTerminalLightPulse(terminalPairStatusLight, bound);
        }
        if (stateChanged || terminalPairIconAnimator == null) {
            cancelAnimator(terminalPairIconAnimator);
            terminalPairIconAnimator = stateChanged
                    ? startTerminalPairIconTransition(bound)
                    : startTerminalPairIconIdle();
        }
    }

    private void animateTerminalLogTextUpdate() {
        if (terminalLogText == null) {
            return;
        }
        terminalLogText.animate().cancel();
        if (!terminalAnimationsAllowed()) {
            terminalLogText.setAlpha(1f);
            terminalLogText.setTranslationY(0f);
            return;
        }
        terminalLogText.setAlpha(0.15f);
        terminalLogText.setTranslationY(dp(7f));
        terminalLogText.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(420L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private AnimatorSet startTerminalLightPulse(View light, boolean on) {
        if (light == null) {
            return null;
        }
        light.setScaleX(1f);
        light.setScaleY(1f);
        light.setAlpha(1f);
        float peakScale = on ? 1.32f : 1.18f;
        float lowAlpha = on ? 0.55f : 0.42f;
        long duration = on ? 1250L : 1900L;
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                light, View.SCALE_X, 1f, peakScale);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                light, View.SCALE_Y, 1f, peakScale);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(
                light, View.ALPHA, 1f, lowAlpha);
        configureRepeatingPulse(scaleX, duration);
        configureRepeatingPulse(scaleY, duration);
        configureRepeatingPulse(alpha, duration);
        AnimatorSet set = new AnimatorSet();
        set.playTogether(scaleX, scaleY, alpha);
        set.start();
        return set;
    }

    private void configureRepeatingPulse(ObjectAnimator animator, long duration) {
        animator.setDuration(duration);
        animator.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        animator.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        animator.setInterpolator(new DecelerateInterpolator());
    }

    private AnimatorSet startTerminalMasterIconIdle() {
        final ImageView icon = terminalPlayArrow;
        if (icon == null) {
            return null;
        }
        resetTerminalIcon(icon);
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                icon, View.SCALE_X, 1f, 1.07f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                icon, View.SCALE_Y, 1f, 1.07f);
        ObjectAnimator bob = ObjectAnimator.ofFloat(
                icon, View.TRANSLATION_Y, 0f, -dp(2f));
        ObjectAnimator alpha = ObjectAnimator.ofFloat(
                icon, View.ALPHA, 1f, 0.88f);
        configureRepeatingPulse(scaleX, 1700L);
        configureRepeatingPulse(scaleY, 1700L);
        configureRepeatingPulse(bob, 1700L);
        configureRepeatingPulse(alpha, 1700L);
        AnimatorSet set = new AnimatorSet();
        set.playTogether(scaleX, scaleY, bob, alpha);
        set.start();
        return set;
    }

    private AnimatorSet startTerminalMasterIconTransition(boolean on) {
        final ImageView icon = terminalPlayArrow;
        if (icon == null) {
            return null;
        }
        icon.setAlpha(0.15f);
        icon.setScaleX(0.35f);
        icon.setScaleY(0.35f);
        icon.setRotation(on ? -110f : 110f);
        icon.setTranslationY(0f);
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                icon, View.SCALE_X, 0.35f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                icon, View.SCALE_Y, 0.35f, 1f);
        ObjectAnimator rotation = ObjectAnimator.ofFloat(
                icon, View.ROTATION, on ? -110f : 110f, 0f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(
                icon, View.ALPHA, 0.15f, 1f);
        scaleX.setDuration(440L);
        scaleY.setDuration(440L);
        rotation.setDuration(440L);
        alpha.setDuration(300L);
        scaleX.setInterpolator(new android.view.animation.OvershootInterpolator(1.8f));
        scaleY.setInterpolator(new android.view.animation.OvershootInterpolator(1.8f));
        rotation.setInterpolator(new DecelerateInterpolator());
        alpha.setInterpolator(new DecelerateInterpolator());
        AnimatorSet set = new AnimatorSet();
        set.playTogether(scaleX, scaleY, rotation, alpha);
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (terminalMasterIconAnimator == animation
                        && terminalAnimationsAllowed()) {
                    terminalMasterIconAnimator = startTerminalMasterIconIdle();
                }
            }
        });
        set.start();
        return set;
    }

    private AnimatorSet startTerminalPairIconIdle() {
        final ImageView icon = terminalPairIcon;
        if (icon == null) {
            return null;
        }
        resetTerminalIcon(icon);
        ObjectAnimator rotation = ObjectAnimator.ofFloat(
                icon, View.ROTATION, 0f, 6f);
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                icon, View.SCALE_X, 1f, 1.05f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                icon, View.SCALE_Y, 1f, 1.05f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(
                icon, View.ALPHA, 1f, 0.9f);
        configureRepeatingPulse(rotation, 1900L);
        configureRepeatingPulse(scaleX, 1900L);
        configureRepeatingPulse(scaleY, 1900L);
        configureRepeatingPulse(alpha, 1900L);
        AnimatorSet set = new AnimatorSet();
        set.playTogether(rotation, scaleX, scaleY, alpha);
        set.start();
        return set;
    }

    private AnimatorSet startTerminalSoftwareIconIdle() {
        final ImageView icon = terminalSoftwareIcon;
        if (icon == null) {
            return null;
        }
        resetTerminalIcon(icon);
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                icon, View.SCALE_X, 1f, 1.06f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                icon, View.SCALE_Y, 1f, 1.06f);
        ObjectAnimator bob = ObjectAnimator.ofFloat(
                icon, View.TRANSLATION_Y, 0f, -dp(1.5f));
        ObjectAnimator alpha = ObjectAnimator.ofFloat(
                icon, View.ALPHA, 1f, 0.88f);
        configureRepeatingPulse(scaleX, 1800L);
        configureRepeatingPulse(scaleY, 1800L);
        configureRepeatingPulse(bob, 1800L);
        configureRepeatingPulse(alpha, 1800L);
        AnimatorSet set = new AnimatorSet();
        set.playTogether(scaleX, scaleY, bob, alpha);
        set.start();
        return set;
    }

    private AnimatorSet startTerminalSoftwareIconTransition(boolean on) {
        final ImageView icon = terminalSoftwareIcon;
        if (icon == null) {
            return null;
        }
        icon.setAlpha(0.15f);
        icon.setScaleX(0.4f);
        icon.setScaleY(0.4f);
        icon.setRotation(on ? -95f : 95f);
        icon.setTranslationY(0f);
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                icon, View.SCALE_X, 0.4f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                icon, View.SCALE_Y, 0.4f, 1f);
        ObjectAnimator rotation = ObjectAnimator.ofFloat(
                icon, View.ROTATION, on ? -95f : 95f, 0f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(
                icon, View.ALPHA, 0.15f, 1f);
        scaleX.setDuration(440L);
        scaleY.setDuration(440L);
        rotation.setDuration(440L);
        alpha.setDuration(300L);
        scaleX.setInterpolator(new android.view.animation.OvershootInterpolator(1.8f));
        scaleY.setInterpolator(new android.view.animation.OvershootInterpolator(1.8f));
        rotation.setInterpolator(new DecelerateInterpolator());
        alpha.setInterpolator(new DecelerateInterpolator());
        AnimatorSet set = new AnimatorSet();
        set.playTogether(scaleX, scaleY, rotation, alpha);
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (terminalSoftwareIconAnimator == animation
                        && terminalAnimationsAllowed()) {
                    terminalSoftwareIconAnimator = startTerminalSoftwareIconIdle();
                }
            }
        });
        set.start();
        return set;
    }

    private AnimatorSet startTerminalPairIconTransition(boolean bound) {
        final ImageView icon = terminalPairIcon;
        if (icon == null) {
            return null;
        }
        icon.setAlpha(0.2f);
        icon.setScaleX(0.4f);
        icon.setScaleY(0.4f);
        icon.setRotation(0f);
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                icon, View.SCALE_X, 0.4f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                icon, View.SCALE_Y, 0.4f, 1f);
        ObjectAnimator rotation = ObjectAnimator.ofFloat(
                icon, View.ROTATION, 0f, bound ? 360f : -360f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(
                icon, View.ALPHA, 0.2f, 1f);
        scaleX.setDuration(500L);
        scaleY.setDuration(500L);
        rotation.setDuration(680L);
        alpha.setDuration(320L);
        scaleX.setInterpolator(new android.view.animation.OvershootInterpolator(1.8f));
        scaleY.setInterpolator(new android.view.animation.OvershootInterpolator(1.8f));
        rotation.setInterpolator(new DecelerateInterpolator());
        alpha.setInterpolator(new DecelerateInterpolator());
        AnimatorSet set = new AnimatorSet();
        set.playTogether(scaleX, scaleY, rotation, alpha);
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (terminalPairIconAnimator == animation
                        && terminalAnimationsAllowed()) {
                    terminalPairIconAnimator = startTerminalPairIconIdle();
                }
            }
        });
        set.start();
        return set;
    }

    private void stopTerminalAnimations() {
        cancelAnimator(terminalMasterLightAnimator);
        terminalMasterLightAnimator = null;
        cancelAnimator(terminalMasterIconAnimator);
        terminalMasterIconAnimator = null;
        cancelAnimator(terminalSoftwareIconAnimator);
        terminalSoftwareIconAnimator = null;
        cancelAnimator(terminalPairLightAnimator);
        terminalPairLightAnimator = null;
        cancelAnimator(terminalPairIconAnimator);
        terminalPairIconAnimator = null;
        if (terminalLogText != null) {
            terminalLogText.animate().cancel();
            terminalLogText.setAlpha(1f);
            terminalLogText.setTranslationY(0f);
        }
        resetTerminalLight(terminalStatusLight);
        resetTerminalLight(terminalPairStatusLight);
        resetTerminalIcon(terminalPlayArrow);
        resetTerminalIcon(terminalSoftwareIcon);
        resetTerminalIcon(terminalPairIcon);
    }

    private void resetTerminalLight(View light) {
        if (light != null) {
            light.setScaleX(1f);
            light.setScaleY(1f);
            light.setAlpha(1f);
        }
    }

    private void resetTerminalIcon(View icon) {
        if (icon != null) {
            icon.setAlpha(1f);
            icon.setScaleX(1f);
            icon.setScaleY(1f);
            icon.setRotation(0f);
            icon.setTranslationY(0f);
        }
    }

    private void cancelAnimator(Animator animator) {
        if (animator != null) {
            animator.removeAllListeners();
            animator.cancel();
        }
    }

    private boolean isWirelessDebuggingReady() {
        int adbEnabled = 0;
        int wifiEnabled = 0;
        try {
            adbEnabled = Settings.Global.getInt(getContentResolver(),
                    Settings.Global.ADB_ENABLED, 0);
        } catch (RuntimeException ignored) {
            // Treat an unreadable switch as disabled.
        }
        try {
            wifiEnabled = Settings.Global.getInt(getContentResolver(),
                    "adb_wifi_enabled", 0);
        } catch (RuntimeException ignored) {
            // Wireless debugging is unavailable on this configuration.
        }
        return adbEnabled == 1 && wifiEnabled == 1;
    }

    /** Shows the complete computer-side ADB pairing instructions. */
    private void showPcBindingGuide() {
        final String pairCommand = L10n.tr(
                "adb pair 手机IP:配对端口",
                "adb pair <phone IP>:<pairing port>");
        final String connectCommand = L10n.tr(
                "adb connect 手机IP:连接端口",
                "adb connect <phone IP>:<connection port>");
        final String allCommands = pairCommand + "\n" + connectCommand;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20f), dp(6f), dp(20f), dp(10f));
        addGuideParagraph(content, L10n.tr(
                "1. 确保手机和电脑连接同一个 Wi-Fi / 局域网。",
                "1. Connect the phone and computer to the same Wi-Fi / local network."));
        addGuideParagraph(content, L10n.tr(
                "2. 点击下方「打开无线调试」，在系统页面打开「无线调试」，再点击「使用配对码配对设备」。记下弹窗中的 6 位配对码和「IP 地址和端口」（配对端口）。",
                "2. Tap Open wireless debugging below, turn on Wireless debugging on the system page, then tap Pair device with pairing code. Note the 6-digit pairing code and the IP address:port shown in that dialog (the pairing port)."));
        addGuideParagraph(content, L10n.tr(
                "3. 在电脑上打开命令行（需已安装 Android Platform-Tools / adb），运行：",
                "3. On the computer, open a command prompt (Android Platform-Tools / adb must be installed) and run:"));
        addGuideCommand(content, pairCommand);
        addGuideHint(content, L10n.tr(
                "长按上方划线指令可复制",
                "Long-press the underlined command above to copy"));
        addGuideParagraph(content, L10n.tr(
                "按提示输入手机上的 6 位配对码。",
                "Enter the 6-digit code shown on the phone when prompted."));
        addGuideParagraph(content, L10n.tr(
                "4. 看到 Successfully paired 后，再运行：",
                "4. After Successfully paired, run:"));
        addGuideCommand(content, connectCommand);
        addGuideHint(content, L10n.tr(
                "长按上方划线指令可复制",
                "Long-press the underlined command above to copy"));
        addGuideParagraph(content, L10n.tr(
                "连接端口是系统「无线调试」页顶部显示的「IP 地址和端口」。电脑端显示 connected 即连接成功。\n\n"
                        + "5. 返回本应用；底部绑定卡会重新检测，圆灯从红色变为绿色即绑定成功。绑定成功前，执行页总开关不会开启。\n\n"
                        + "注意：\n"
                        + "• 这是电脑与手机的配对；权限页的「独立激活配对」是给本应用内置 Shizuku 用的，两者用途不同，不能互相代替。\n"
                        + "• 总开关的静默切换和绑定检测依赖权限页已激活的内置 Shizuku；首次使用请先在权限页完成内置 Shizuku 配对。\n"
                        + "• 圆灯表示系统已保存电脑的 ADB 授权密钥（已配对），不代表电脑此刻在线；电脑执行 adb connect 后才建立连接。\n"
                        + "• 总开关关闭期间无法读取系统密钥列表，会使用上次检测结果；无线调试开启时回到本应用会自动刷新。\n"
                        + "• 如需重新验证红灯/绿灯状态，可在系统「已配对的设备」里移除旧电脑，再按以上步骤重新配对。",
                "The connection port is the IP address:port shown at the top of the system Wireless debugging page. A connected message on the computer means success.\n\n"
                        + "5. Return to this app. The binding card below re-checks the state; the light turns from red to green when the PC is bound. The master switch will not turn on until binding succeeds.\n\n"
                        + "Notes:\n"
                        + "• This flow binds the computer to the phone. The Independent activation pair flow on the Permissions page is for the app's built-in Shizuku; they are different and cannot replace each other.\n"
                        + "• Silent master switching and binding detection rely on the built-in Shizuku paired on the Permissions page; complete that pairing first.\n"
                        + "• The light means the system has a saved ADB authorization key for the computer (paired); it does not mean the computer is online. Run adb connect on the computer to establish the connection.\n"
                        + "• While the master switch is off, the app cannot read the system key list and uses the last verified result; returning to the app with wireless debugging on refreshes it.\n"
                        + "• To verify the red/green state again, remove the old computer from Paired devices on the system Wireless debugging page and pair again using the steps above."));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        int viewport = Math.round(Math.min(
                getResources().getDisplayMetrics().heightPixels * 0.56f,
                dp(560f)));
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(dp(180f), viewport)));
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(L10n.tr("绑定手机与电脑", "Bind phone and PC"))
                .setView(scroll)
                .setPositiveButton(L10n.tr("打开无线调试", "Open wireless debugging"),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                openWirelessDebuggingSettings();
                            }
                        })
                .setNegativeButton(L10n.tr("关闭", "Close"), null)
                .setNeutralButton(L10n.tr("复制指令", "Copy commands"), null)
                .create();
        DialogChrome.show(this, dialog, null, true, 120f);
        android.widget.Button copyButton =
                dialog.getButton(DialogInterface.BUTTON_NEUTRAL);
        if (copyButton != null) {
            // Replace the default dismiss handler so copying keeps the guide
            // open for the next steps.
            copyButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ClipboardManager clipboard =
                            (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText(
                                "ADB pairing commands", allCommands));
                        L10n.makeText(MainActivity.this,
                                L10n.tr("配对指令已复制", "Pairing commands copied"),
                                Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
    }

    private void addGuideParagraph(LinearLayout parent, String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        view.setTextColor(0xE6FFFFFF);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(4f), 1.1f);
        view.setPadding(0, 0, 0, dp(10f));
        parent.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addGuideCommand(LinearLayout parent, String command) {
        TextView view = new TextView(this);
        view.setText(command);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextColor(0xFFF0D49B);
        view.setPaintFlags(view.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        view.setTextIsSelectable(true);
        view.setPadding(dp(8f), dp(7f), dp(8f), dp(4f));
        parent.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addGuideHint(LinearLayout parent, String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        view.setTextColor(0xB3FFFFFF);
        view.setPadding(dp(8f), 0, 0, dp(10f));
        parent.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void showUpdateOrFeedbackDialog() {
        final CharSequence[] items = new CharSequence[]{
                L10n.tr("更新", "Update"),
                L10n.tr("反馈", "Feedback")
        };
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(L10n.tr("更新或反馈", "Update or feedback"))
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            showUpdateChannelDialog();
                        } else {
                            showFeedbackTypeDialog();
                        }
                    }
                })
                .setNegativeButton(L10n.tr("取消", "Cancel"), null)
                .create();
        DialogChrome.show(this, dialog, null, true, 160f);
    }

    private void showUpdateChannelDialog() {
        String message = L10n.tr(
                "请选择获取更新信息的渠道：\n\nQQ：打开我的 QQ 主页\nGitHub：打开我的软件发布仓库",
                "Choose where to get update information:\n\nQQ: open my QQ profile\nGitHub: open my software release repository");
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(L10n.tr("更新", "Update"))
                .setMessage(message)
                .setPositiveButton(L10n.tr("QQ", "QQ"),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                openDeveloperQqProfile();
                            }
                        })
                .setNeutralButton("GitHub",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                openGithubRepository();
                            }
                        })
                .setNegativeButton(L10n.tr("取消", "Cancel"), null)
                .create();
        DialogChrome.show(this, dialog, null, true, 160f);
    }

    private void openGithubRepository() {
        if (GITHUB_REPO_URL == null || GITHUB_REPO_URL.trim().isEmpty()) {
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle(L10n.tr("GitHub 仓库", "GitHub repository"))
                    .setMessage(L10n.tr(
                            "软件发布仓库正在准备中，尚未发布；发布后会在这里打开。",
                            "The software release repository is being prepared and has not been published yet. It will open here once published."))
                    .setPositiveButton(L10n.tr("关闭", "Close"), null)
                    .create();
            DialogChrome.show(this, dialog, null, true, 160f);
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_REPO_URL)));
            DiagLog.event("update open GitHub repository");
        } catch (Exception ignored) {
            showContactFallback("GitHub", GITHUB_REPO_URL);
        }
    }

    private void showFeedbackTypeDialog() {
        final CharSequence[] items = new CharSequence[]{
                L10n.tr("反馈问题", "Report a problem"),
                L10n.tr("其他问题", "Other feedback")
        };
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(L10n.tr("反馈", "Feedback"))
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        showFeedbackDetailsDialog(which == 0);
                    }
                })
                .setNegativeButton(L10n.tr("取消", "Cancel"), null)
                .create();
        DialogChrome.show(this, dialog, null, true, 160f);
    }

    private void showFeedbackDetailsDialog(final boolean problem) {
        final float density = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Math.round(22f * density), Math.round(6f * density),
                Math.round(22f * density), Math.round(4f * density));

        TextView guide = new TextView(this);
        guide.setText(L10n.tr(
                problem
                        ? "如果遇到 Bug、崩溃、显示异常或其他漏洞问题，请尽量说明问题现象、出现步骤、手机型号与系统版本，以及是否开启无线调试、能否重复出现；有相关截图也可以一并发送。\n\n点击下方 QQ 或 Discord 时，软件会自动保存最近 1.5 分钟的日志到 Download/LiujinRemote，再打开对应渠道；建议在问题出现后尽快反馈。"
                        : "如果有功能建议、使用体验上的想法或其他想反馈的内容，请尽量说明具体场景、你希望达到的效果，以及目前的不便之处；有相关截图也可以一并发送。\n\n无需特意准备日志；点击下方 QQ 或 Discord 仍会保存一份日志并打开对应渠道。",
                problem
                        ? "If you encounter a bug, crash, display glitch or other vulnerability, please describe what happens, the steps to reproduce it, whether it recurs, your phone model and system version, and whether wireless debugging is enabled; screenshots are welcome.\n\nSelecting QQ or Discord automatically saves the last 1.5 minutes of logs to Download/LiujinRemote, then opens the selected channel. Please report promptly after the issue occurs."
                        : "For feature suggestions, usability ideas or other feedback, please describe the situation, what you would like to achieve and what feels inconvenient. Screenshots are welcome.\n\nNo log needs to be prepared; selecting QQ or Discord still saves a log and opens that channel."));
        guide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        guide.setTextColor(0xE6FFFFFF);
        guide.setIncludeFontPadding(false);
        guide.setLineSpacing(Math.round(4f * density), 1.1f);
        guide.setTextIsSelectable(false);
        guide.setLongClickable(false);

        int maxGuideHeight = Math.round(Math.min(300f * density,
                getResources().getDisplayMetrics().heightPixels * 0.34f));
        ScrollView scroll = new CappedScrollView(this, maxGuideHeight);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.addView(guide, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout contacts = new LinearLayout(this);
        contacts.setOrientation(LinearLayout.VERTICAL);
        contacts.setPadding(0, Math.round(4f * density), 0, 0);
        addCopyableContactRow(contacts,
                L10n.tr("QQ 号：", "QQ number: "), DEVELOPER_QQ, density);
        addCopyableContactRow(contacts,
                L10n.tr("Discord 用户名：", "Discord username: "),
                DISCORD_USERNAME, density);
        root.addView(contacts, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView hint = new TextView(this);
        hint.setText(L10n.tr(
                "长按 QQ 号或 Discord 用户名可复制。\nDiscord 添加好友：选择「添加好友」→「通过用户名添加」，输入上方用户名。",
                "Long-press the QQ number or Discord username to copy.\nTo add on Discord: Add Friend → Add by username, then enter the username above."));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        hint.setTextColor(0xCCFFFFFF);
        hint.setIncludeFontPadding(false);
        hint.setLineSpacing(Math.round(2f * density), 1f);
        hint.setTextIsSelectable(false);
        hint.setLongClickable(false);
        hint.setPadding(0, Math.round(4f * density), 0, 0);
        root.addView(hint, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(L10n.tr(problem ? "反馈问题" : "其他问题",
                        problem ? "Report a problem" : "Other feedback"))
                .setView(root)
                .setPositiveButton(L10n.tr("QQ", "QQ"),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                saveFeedbackLogThenOpen(true);
                            }
                        })
                .setNeutralButton(L10n.tr("Discord", "Discord"),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                saveFeedbackLogThenOpen(false);
                            }
                        })
                .setNegativeButton(L10n.tr("取消", "Cancel"), null)
                .create();
        DialogChrome.show(this, dialog, null, true, 160f);
    }

    /**
     * Adds a label and a value where only the value is selectable. Keeping the
     * guidance, labels and hint as separate non-selectable TextViews means a
     * long-press can copy only the QQ number or Discord username.
     */
    private void addCopyableContactRow(LinearLayout parent, String label,
                                       String value, float density) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(5f * density), 0, Math.round(5f * density));

        TextView labelView = new TextView(this);
        labelView.setText(label);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        labelView.setTextColor(0xD9FFFFFF);
        labelView.setIncludeFontPadding(false);
        labelView.setTextIsSelectable(false);
        labelView.setLongClickable(false);
        labelView.setFocusable(false);
        row.addView(labelView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView valueView = new TextView(this);
        valueView.setText(value);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        valueView.setTextColor(0xFFF0D49B);
        valueView.setIncludeFontPadding(false);
        valueView.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        valueView.setTextIsSelectable(true);
        valueView.setLongClickable(true);
        valueView.setFocusable(true);
        valueView.setClickable(true);
        valueView.setPadding(Math.round(4f * density), Math.round(2f * density),
                Math.round(4f * density), Math.round(2f * density));
        row.addView(valueView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        parent.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    /** Allows long-press text selection/copy inside a dialog message. */
    private void makeDialogMessageSelectable(final AlertDialog dialog) {
        // The message TextView is not inflated until show, so enable
        // selection again from the onShow callback.
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                enableMessageSelection(dialog);
            }
        });
        enableMessageSelection(dialog);
    }

    private void enableMessageSelection(AlertDialog dialog) {
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            message.setTextIsSelectable(true);
            message.setFocusable(true);
            message.setLongClickable(true);
        }
    }

    private void saveFeedbackLogThenOpen(final boolean openQq) {
        final Context app = getApplicationContext();
        L10n.makeText(this,
                L10n.tr("正在保存日志文件…", "Saving log file…"),
                Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String path = null;
                try {
                    path = DiagLog.export(app, DiagLog.snapshot(app));
                } catch (Throwable ignored) {
                }
                final String savedPath = path;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (savedPath != null) {
                            DiagLog.event("feedback log saved: " + savedPath);
                            L10n.makeText(MainActivity.this,
                                    L10n.tr("日志已保存到 ", "Log saved to ") + savedPath,
                                    Toast.LENGTH_LONG).show();
                        } else {
                            DiagLog.event("feedback log save failed");
                            L10n.makeText(MainActivity.this,
                                    L10n.tr("日志保存失败", "Log save failed"),
                                    Toast.LENGTH_LONG).show();
                        }
                        if (openQq) {
                            openDeveloperQqProfile();
                        } else {
                            openDiscordContact();
                        }
                    }
                });
            }
        }, "liujin-feedback-log").start();
    }

    private void openDeveloperQqProfile() {
        try {
            Intent qq = new Intent(Intent.ACTION_VIEW, Uri.parse(
                    "mqqapi://card/show_pslcard?src_type=internal&version=1&uin="
                            + DEVELOPER_QQ + "&card_type=person&source=qrcode"));
            qq.setPackage("com.tencent.mobileqq");
            startActivity(qq);
            DiagLog.event("feedback open QQ profile");
            return;
        } catch (Exception ignored) {
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://user.qzone.qq.com/" + DEVELOPER_QQ)));
            DiagLog.event("feedback open QQ web profile");
            return;
        } catch (Exception ignored) {
        }
        showContactFallback(L10n.tr("QQ 主页", "QQ profile"), DEVELOPER_QQ);
    }

    private void openDiscordContact() {
        try {
            Intent app = getPackageManager().getLaunchIntentForPackage("com.discord");
            if (app != null) {
                startActivity(app);
                DiagLog.event("feedback open Discord app");
                return;
            }
        } catch (Exception ignored) {
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://discord.com/app")));
            DiagLog.event("feedback open Discord web");
        } catch (Exception ignored) {
            showContactFallback("Discord", DISCORD_USERNAME);
        }
    }

    private void showContactFallback(String label, final String value) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(L10n.tr("未找到可用的应用", "No app available"))
                .setMessage(L10n.tr("请手动打开并添加：", "Please open and use this manually:")
                        + "\n" + label + "：" + value
                        + L10n.tr("\n\n长按文本可复制。",
                        "\n\nLong-press the text to copy."))
                .setPositiveButton(L10n.tr("复制", "Copy"),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                ClipboardManager clipboard = (ClipboardManager)
                                        getSystemService(CLIPBOARD_SERVICE);
                                if (clipboard != null) {
                                    clipboard.setPrimaryClip(
                                            ClipData.newPlainText("feedback", value));
                                    L10n.makeText(MainActivity.this,
                                            L10n.tr("已复制", "Copied"),
                                            Toast.LENGTH_SHORT).show();
                                }
                            }
                        })
                .setNegativeButton(L10n.tr("关闭", "Close"), null)
                .create();
        makeDialogMessageSelectable(dialog);
        DialogChrome.show(this, dialog, null, true, 160f);
    }

    /**
     * Refreshes the "phone and PC are bound" indicator in the background
     * whenever the embedded local ADB shell is currently usable. This runs
     * after returning from the system wireless-debugging pairing page.
     */
    private void refreshPcBindingAsync() {
        if (pcBindingCheckRunning || masterToggleBusy
                || !WirelessAdb.isLocalAdbReady(this)) {
            return;
        }
        pcBindingCheckRunning = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    WirelessAdb.detectPcBinding(MainActivity.this);
                } finally {
                    pcBindingCheckRunning = false;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updateTerminalPairIndicator();
                        }
                    });
                }
            }
        }, "liujin-pc-binding-check").start();
    }

    void openWirelessDebuggingSettings() {
        // vivo/iQOO Settings only accepts its own fragment registry via the
        // "extra" route on VivoSubSettings. This opens the actual Wireless
        // debugging page instead of stopping at the Developer options list.
        try {
            Intent vivo = new Intent("android.settings.SETTINGS.SUB_SETTINGS");
            vivo.setClassName("com.android.settings",
                    "com.vivo.settings.VivoSubSettings");
            vivo.putExtra("extra",
                    "fragment:com.android.settings.development.WirelessDebuggingFragment");
            startActivity(vivo);
            return;
        } catch (RuntimeException ignored) {
            // Other Android builds and non-vivo Settings fall back below.
        }
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        } catch (RuntimeException error) {
            L10n.makeText(this,
                    L10n.tr("无法打开开发者选项", "Unable to open Developer options"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private TextView logMenuOption(String text, float density) {
        TextView row = new TextView(this);
        row.setText(text);
        row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        row.setTextColor(0xFFF0D49B);
        row.setIncludeFontPadding(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Math.round(2f * density), Math.round(12f * density),
                Math.round(2f * density), Math.round(12f * density));
        TypedValue background = new TypedValue();
        if (getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground, background, true)) {
            row.setBackgroundResource(background.resourceId);
        }
        row.setClickable(true);
        row.setFocusable(true);
        return row;
    }

    private void copyLogPath(String path) {
        try {
            ClipboardManager clipboard = (ClipboardManager)
                    getSystemService(CLIPBOARD_SERVICE);
            if (clipboard == null) {
                throw new IllegalStateException("clipboard unavailable");
            }
            clipboard.setPrimaryClip(ClipData.newPlainText(
                    "Liujin Remote log path", path));
            DiagLog.event("log path copied");
            L10n.makeText(this, L10n.tr(
                    "日志保存路径已复制", "Log save path copied"),
                    Toast.LENGTH_SHORT).show();
        } catch (RuntimeException error) {
            DiagLog.event("log path copy failed: " + error);
            L10n.makeText(this, L10n.tr(
                    "路径复制失败", "Could not copy the path"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void showFileManagerChooser() {
        final List<FileManagerChoice> choices = findFileManagers();
        if (choices.isEmpty()) {
            chooseLogSaveLocation(null);
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Math.round(20f * density), Math.round(4f * density),
                Math.round(20f * density), Math.round(4f * density));
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(L10n.tr("选择文件管理应用", "Choose a file manager"))
                .setMessage(L10n.tr("选择确认保存位置的应用：",
                        "Choose the app that will confirm where to save:"))
                .setView(content)
                .setNegativeButton(L10n.tr("取消", "Cancel"), null)
                .create();
        TypedValue background = new TypedValue();
        boolean hasRipple = getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground, background, true);
        for (int i = 0; i < choices.size(); i++) {
            final FileManagerChoice choice = choices.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Math.round(4f * density), Math.round(10f * density),
                    Math.round(4f * density), Math.round(10f * density));
            if (hasRipple) {
                row.setBackgroundResource(background.resourceId);
            }
            row.setClickable(true);
            row.setFocusable(true);
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(choice.icon);
            row.addView(icon, new LinearLayout.LayoutParams(
                    Math.round(30f * density), Math.round(30f * density)));
            LinearLayout textColumn = new LinearLayout(this);
            textColumn.setOrientation(LinearLayout.VERTICAL);
            TextView label = new TextView(this);
            label.setText(choice.label);
            label.setTextColor(0xFFF0D49B);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            label.setIncludeFontPadding(false);
            textColumn.addView(label);
            TextView detail = new TextView(this);
            detail.setText(choice.supportsSaveDialog
                    ? L10n.tr("直接选择保存位置", "Pick the save location")
                    : L10n.tr("打开日志所在文件夹后由你移动",
                    "Open the log folder for you to move it"));
            detail.setTextColor(0x99FFFFFF);
            detail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            detail.setIncludeFontPadding(false);
            LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            detailParams.topMargin = Math.round(2f * density);
            textColumn.addView(detail, detailParams);
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            textParams.leftMargin = Math.round(12f * density);
            row.addView(textColumn, textParams);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    DiagLog.event("log save target app: " + choice.packageName);
                    if (choice.supportsSaveDialog) {
                        chooseLogSaveLocation(choice.packageName);
                    } else {
                        openFileManagerWithStagedLog(choice);
                    }
                }
            });
            content.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        DialogChrome.show(this, dialog, null);
    }

    private List<FileManagerChoice> findFileManagers() {
        PackageManager pm = getPackageManager();
        Intent saveProbe = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        saveProbe.addCategory(Intent.CATEGORY_OPENABLE);
        saveProbe.setType("text/plain");
        List<ResolveInfo> saveHandlers = pm.queryIntentActivities(saveProbe, 0);
        Set<String> savePackages = new HashSet<>();
        for (ResolveInfo info : saveHandlers) {
            if (info.activityInfo != null) {
                savePackages.add(info.activityInfo.packageName);
            }
        }
        Intent directoryProbe = new Intent(Intent.ACTION_GET_CONTENT);
        directoryProbe.addCategory(Intent.CATEGORY_OPENABLE);
        directoryProbe.setType("vnd.android.document/directory");
        Map<String, FileManagerChoice> byPackage = new LinkedHashMap<>();
        addFileManagerChoices(byPackage,
                pm.queryIntentActivities(directoryProbe, 0), pm, savePackages);
        addFileManagerChoices(byPackage, saveHandlers, pm, savePackages);
        List<FileManagerChoice> choices = new ArrayList<>(byPackage.values());
        Collections.sort(choices, new Comparator<FileManagerChoice>() {
            @Override
            public int compare(FileManagerChoice a, FileManagerChoice b) {
                if (a.supportsSaveDialog != b.supportsSaveDialog) {
                    return a.supportsSaveDialog ? -1 : 1;
                }
                return String.valueOf(a.label)
                        .compareToIgnoreCase(String.valueOf(b.label));
            }
        });
        return choices;
    }

    private static void addFileManagerChoices(Map<String, FileManagerChoice> out,
                                               List<ResolveInfo> infos,
                                               PackageManager pm,
                                               Set<String> savePackages) {
        for (ResolveInfo info : infos) {
            if (info.activityInfo == null) {
                continue;
            }
            String packageName = info.activityInfo.packageName;
            if (out.containsKey(packageName)) {
                continue;
            }
            CharSequence label = info.activityInfo.applicationInfo != null
                    ? info.activityInfo.applicationInfo.loadLabel(pm)
                    : info.loadLabel(pm);
            if (label == null || label.length() == 0) {
                label = packageName;
            }
            out.put(packageName, new FileManagerChoice(packageName, label,
                    info.loadIcon(pm), savePackages.contains(packageName)));
        }
    }

    private void openFileManagerWithStagedLog(final FileManagerChoice choice) {
        DiagLog.event("log stage for file manager: " + choice.packageName);
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String path = DiagLog.export(app, DiagLog.snapshot(app));
                final Uri uri = path == null ? null
                        : DiagLog.uriForDefaultFile(app, path);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (path == null) {
                            DiagLog.event("log stage failed");
                            L10n.makeText(MainActivity.this, L10n.tr(
                                    "日志暂存失败", "Could not stage the log"),
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        Intent intent = null;
                        if ("com.android.filemanager".equals(choice.packageName)) {
                            intent = new Intent("android.intent.action.VIEW_DOWNLOADS");
                            intent.setPackage(choice.packageName);
                        } else if (uri != null) {
                            intent = new Intent(Intent.ACTION_SEND);
                            intent.setType("text/plain");
                            intent.putExtra(Intent.EXTRA_STREAM, uri);
                            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            intent.setPackage(choice.packageName);
                        }
                        if (intent == null) {
                            intent = getPackageManager()
                                    .getLaunchIntentForPackage(choice.packageName);
                        }
                        try {
                            if (intent == null) {
                                throw new IllegalStateException("no launch intent");
                            }
                            startActivity(intent);
                            DiagLog.event("log staged: " + path);
                            L10n.makeText(MainActivity.this, L10n.tr(
                                    "日志已暂存到默认目录，请在文件管理器中移动到目标位置",
                                    "The log is staged in the default folder; move it to your preferred location in the file manager"),
                                    Toast.LENGTH_LONG).show();
                        } catch (RuntimeException error) {
                            DiagLog.event("log file manager launch failed: " + error);
                            L10n.makeText(MainActivity.this, L10n.tr(
                                    "无法打开所选文件管理应用",
                                    "Could not open the selected file manager"),
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }, "diag-log-stage").start();
    }

    private void saveLogsToDefault() {
        DiagLog.event("log save started (default path)");
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String path = DiagLog.export(app, DiagLog.snapshot(app));
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (path != null) {
                            DiagLog.event("log save completed: " + path);
                            L10n.makeText(MainActivity.this,
                                    L10n.tr("日志已保存到 ", "Logs saved to ") + path,
                                    Toast.LENGTH_LONG).show();
                        } else {
                            DiagLog.event("log save failed");
                            L10n.makeText(MainActivity.this,
                                    L10n.tr("日志保存失败", "Log save failed"),
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }, "diag-log-save").start();
    }

    private void deleteDefaultLogs() {
        DiagLog.event("log delete-all started (default path)");
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final int count = DiagLog.deleteDefaultLogs(app);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (count > 0) {
                            DiagLog.event("log delete-all completed: "
                                    + count + " files");
                            L10n.makeText(MainActivity.this, L10n.tr(
                                    "已删除 " + count + " 个日志文件",
                                    "Deleted " + count + " log file(s)"),
                                    Toast.LENGTH_SHORT).show();
                        } else {
                            DiagLog.event("log delete-all: no files in default path");
                            L10n.makeText(MainActivity.this, L10n.tr(
                                    "默认路径没有可删除的日志",
                                    "No logs to delete in the default location"),
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }, "diag-log-delete").start();
    }

    private void chooseLogSaveLocation(final String packageName) {
        DiagLog.event("log save-as: choose destination");
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String logs = DiagLog.snapshot(app);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        pendingLogText = logs;
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("text/plain");
                        if (packageName != null) {
                            intent.setPackage(packageName);
                        }
                        intent.putExtra(Intent.EXTRA_TITLE,
                                DiagLog.suggestedFilename());
                        try {
                            startActivityForResult(intent, REQUEST_SAVE_LOG);
                        } catch (RuntimeException error) {
                            pendingLogText = null;
                            DiagLog.event("log save-as picker failed: " + error);
                            L10n.makeText(MainActivity.this,
                                    L10n.tr("无法打开保存位置选择",
                                            "Could not open the save location picker"),
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }, "diag-log-save-as").start();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_SAVE_LOG) {
            return;
        }
        final String logs = pendingLogText;
        pendingLogText = null;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            DiagLog.event("log save-as cancelled");
            return;
        }
        final Uri uri = data.getData();
        DiagLog.event("log save-as destination chosen");
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String content = logs != null ? logs : DiagLog.snapshot(app);
                final boolean ok = DiagLog.writeToUri(app, uri, content);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (ok) {
                            DiagLog.event("log save-as completed");
                            L10n.makeText(MainActivity.this, L10n.tr(
                                    "日志已保存到所选位置",
                                    "Logs saved to the selected location"),
                                    Toast.LENGTH_SHORT).show();
                        } else {
                            DiagLog.event("log save-as failed");
                            L10n.makeText(MainActivity.this,
                                    L10n.tr("日志保存失败", "Log save failed"),
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }, "diag-log-save-as-write").start();
    }

    private void showActiveIcon(final DepthIconView icon, boolean show) {
        icon.animate().cancel();
        icon.setTranslationX(0f);
        icon.setTranslationY(0f);
        if (Z8.navMotionDisabled(this)) {
            icon.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
            icon.setScaleX(show ? 1.18f : 1f);
            icon.setScaleY(show ? 1.18f : 1f);
            float lift = show ? 2f * getResources().getDisplayMetrics().density : 0f;
            setIconScreenUpLift(icon, lift);
            return;
        }
        if (show) {
            icon.setVisibility(View.VISIBLE);
            icon.setScaleX(1f);
            icon.setScaleY(1f);
            float lift = 2f * getResources().getDisplayMetrics().density;
            icon.animate()
                    .scaleX(1.18f)
                    .scaleY(1.18f)
                    .translationX(screenUpLiftX(lift))
                    .translationY(screenUpLiftY(lift))
                    .setDuration(240L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        } else {
            icon.setVisibility(View.INVISIBLE);
            icon.setScaleX(1f);
            icon.setScaleY(1f);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        f7a = 0;
        f7b = 0;
        f7Date = false;
        if (f7Mark != null) {
            f7Mark.setText(Z8.stamp());
            f7Mark.setVisibility(View.GONE);
        }
        if (f7Tool != null) {
            f7Tool.setVisibility(Z8.has(this) ? View.VISIBLE : View.GONE);
        }
        maybeHandleDisclaimerOnStart();
        if (LanRemoteConfig.isEnabled(this)) {
            LanRemoteService.sync(this);
        }
    }

    @Override
    public void startActivity(Intent intent) {
        skipDisclaimerNextStart = true;
        super.startActivity(intent);
    }

    @Override
    public void startActivityForResult(Intent intent, int requestCode) {
        skipDisclaimerNextStart = true;
        super.startActivityForResult(intent, requestCode);
    }

    /**
     * PermissionPanel calls Shizuku.requestPermission directly; that can open a
     * third-party permission Activity without going through this Activity's
     * startActivity override, so mark that flow explicitly.
     */
    void suppressDisclaimerForExternalFlow() {
        skipDisclaimerNextStart = true;
    }

    private void maybeHandleDisclaimerOnStart() {
        if (disclaimerHandledThisStart) {
            return;
        }
        // Master switch (on by default): no automatic disclaimer modal at
        // launch, including the very first launch. The Statement itself stays
        // available from its own tab when the settings entry is shown.
        if (Z8.disclaimerSuppressed(this)) {
            skipDisclaimerNextStart = false;
            disclaimerResumeSkipped = false;
            disclaimerConfigChange = false;
            disclaimerHandledThisStart = true;
            return;
        }
        boolean acknowledged = Z8.disclaimerAcknowledged(this);
        if (!acknowledged) {
            // The first-run notice is mandatory even if this instance was
            // recreated during rotation or arrived from an internal path.
            skipDisclaimerNextStart = false;
            disclaimerResumeSkipped = false;
            disclaimerConfigChange = false;
            disclaimerHandledThisStart = true;
            scheduleDisclaimerDialog(true);
            return;
        }
        if (skipDisclaimerNextStart) {
            skipDisclaimerNextStart = false;
            disclaimerHandledThisStart = true;
            return;
        }
        if (disclaimerResumeSkipped || disclaimerConfigChange) {
            disclaimerResumeSkipped = false;
            disclaimerConfigChange = false;
            disclaimerHandledThisStart = true;
            return;
        }
        disclaimerHandledThisStart = true;
        if (!Z8.disclaimerSuppressed(this)) {
            scheduleDisclaimerDialog(false);
        }
    }

    private void scheduleDisclaimerDialog(final boolean firstRun) {
        if (disclaimerDialogShowing || disclaimerScheduling
                || isFinishing() || isDestroyed()) {
            return;
        }
        final ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        if (disclaimerBlocker != null && disclaimerBlocker.getParent() == decor) {
            return;
        }
        // Keep the page non-interactive for the short time needed to finish
        // layout before the modal notice is attached.
        final View blocker = new View(this);
        blocker.setClickable(true);
        blocker.setFocusable(false);
        blocker.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        blocker.setTranslationZ(600f);
        disclaimerScheduling = true;
        disclaimerBlocker = blocker;
        decor.addView(blocker, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        decor.post(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed()) {
                    disclaimerScheduling = false;
                    removeDisclaimerBlocker();
                    return;
                }
                if (decor.getWidth() <= 0 || decor.getHeight() <= 0) {
                    decor.postDelayed(this, 16L);
                    return;
                }
                disclaimerScheduling = false;
                showDisclaimerDialog(firstRun);
                removeDisclaimerBlocker();
            }
        });
    }

    private void removeDisclaimerBlocker() {
        View blocker = disclaimerBlocker;
        disclaimerBlocker = null;
        if (blocker != null && blocker.getParent() instanceof ViewGroup) {
            ((ViewGroup) blocker.getParent()).removeView(blocker);
        }
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                value, getResources().getDisplayMetrics()));
    }

    private void showDisclaimerDialog(final boolean firstRun) {
        if (disclaimerDialogShowing || isFinishing() || isDestroyed()) {
            return;
        }
        final float density = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22f), dp(6f), dp(22f), dp(4f));

        TextView notice = new TextView(this);
        notice.setText(getString(firstRun
                ? R.string.disclaimer_notice_first
                : R.string.disclaimer_notice_soft));
        notice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        notice.setTextColor(0xFFF0D49B);
        notice.setIncludeFontPadding(false);
        notice.setLineSpacing(dp(2f), 1f);
        notice.setPadding(dp(2f), 0, dp(2f), dp(10f));
        root.addView(notice, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        final TextView body = new TextView(this);
        body.setText(getString(R.string.megaphone_statement,
                AppInfo.versionName(this)));
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        body.setTextColor(0xE6FFFFFF);
        body.setIncludeFontPadding(false);
        body.setLineSpacing(dp(4f), 1.1f);
        body.setPadding(dp(2f), dp(4f), dp(2f), dp(2f));
        ScrollView scroll = new ScrollView(this);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.addView(body, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        int contentHeight = Math.round(Math.max(180f * density,
                Math.min(520f * density,
                        getResources().getDisplayMetrics().heightPixels * 0.50f)));
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, contentHeight));

        if (firstRun) {
            // Separate the scrolling terms from the acknowledgement button.
            View divider = new View(this);
            divider.setBackgroundColor(0x33FFFFFF);
            LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    Math.max(1, dp(1f)));
            dividerParams.topMargin = dp(4f);
            root.addView(divider, dividerParams);
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this).setView(root);
        if (firstRun) {
            builder.setPositiveButton(R.string.disclaimer_confirm,
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int which) {
                            Z8.setDisclaimerAcknowledged(MainActivity.this, true);
                            DiagLog.event("disclaimer.acknowledged=true");
                        }
                    });
        }
        final AlertDialog dialog = builder.create();
        dialog.setCancelable(!firstRun);
        dialog.setCanceledOnTouchOutside(!firstRun);
        disclaimerDialogShowing = true;
        DialogChrome.show(this, dialog, new Runnable() {
            @Override
            public void run() {
                disclaimerDialogShowing = false;
            }
        }, !firstRun, 40f);
        if (!dialog.isShowing()) {
            disclaimerDialogShowing = false;
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                && currentPage == 3 && f7Date && f7b < Z8.bGoal()) {
            View root = findViewById(R.id.root);
            if (root != null && Z8.insideB(Math.round(event.getX()),
                    Math.round(event.getY()), root.getWidth(), root.getHeight())) {
                f7b++;
                if (f7b >= Z8.bGoal()) {
                    Z8.save(this);
                    f7Tool.setVisibility(View.VISIBLE);
                    DiagLog.event("developer entry unlocked");
                }
                return true;
            }
        }
        if (handlePageSwipe(event)) {
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private boolean handlePageSwipe(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            swipeConsumed = false;
            swipeTracking = pageSwipeEnabled && event.getPointerCount() == 1;
            if (swipeTracking) {
                swipeDownX = event.getX();
                swipeDownY = event.getY();
            }
            return false;
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            swipeTracking = false;
            return swipeConsumed;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (swipeConsumed) {
                return true;
            }
            if (swipeTracking && event.getPointerCount() == 1) {
                float dx = event.getX() - swipeDownX;
                float dy = event.getY() - swipeDownY;
                float threshold = 72f * getResources().getDisplayMetrics().density;
                if (Math.abs(dx) > threshold && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                    swipeTracking = false;
                    swipeConsumed = true;
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                    swipeToAdjacentPage(dx < 0f);
                    return true;
                }
            }
            return false;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            swipeTracking = false;
            if (swipeConsumed) {
                swipeConsumed = false;
                return true;
            }
        }
        return false;
    }

    private boolean isPageReachableBySwipe(int page) {
        if (page < 0 || page >= 4) {
            return false;
        }
        if (page == 1 && Z8.hideTerminalIcon(this)) {
            return false;
        }
        if (page == 2 && Z8.hidePermissionsIcon(this)) {
            return false;
        }
        return true;
    }

    private void swipeToAdjacentPage(boolean towardNext) {
        int direction = towardNext ? 1 : -1;
        int candidate = currentPage;
        int[] tabIds = {R.id.tabHome, R.id.tabTerminal, R.id.tabBadge, R.id.tabGear};
        for (int step = 0; step < 4; step++) {
            candidate = (candidate + direction + 4) % 4;
            if (candidate == currentPage || !isPageReachableBySwipe(candidate)) {
                continue;
            }
            View tab = findViewById(tabIds[candidate]);
            if (tab != null) {
                tab.performClick();
            }
            return;
        }
    }

    /** Local X translation that moves an icon toward the top of the screen. */
    private float screenUpLiftX(float liftPx) {
        if (Math.abs(navRotation) < 0.1f) {
            return 0f;
        }
        return navRotation < 0f ? liftPx : -liftPx;
    }

    /** Local Y translation that moves an icon toward the top of the screen. */
    private float screenUpLiftY(float liftPx) {
        return Math.abs(navRotation) < 0.1f ? -liftPx : 0f;
    }

    private void setIconScreenUpLift(DepthIconView icon, float liftPx) {
        icon.setTranslationX(screenUpLiftX(liftPx));
        icon.setTranslationY(screenUpLiftY(liftPx));
    }

    /**
     * The navigation rows used to be pinned 40dp from the left. On wider
     * devices (including this 410dp-wide portrait display) that left the
     * whole dock visibly off-centre. Move glass, indicator, tabs and active
     * icons together by updating the start padding of all three rows to the
     * same value: centred along the bar, with a small right-hand bias.
     * In landscape the rotated rows therefore also centre vertically.
     */
    private void centerNavRows() {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        float density = metrics.density;
        int shortSide = Math.min(metrics.widthPixels, metrics.heightPixels);
        float groupWidth = (216f + 70f - 5f) * density;
        int pad = Math.max(0, Math.round((shortSide - groupWidth) * 0.5f
                + 6f * density));
        int[] ids = {R.id.navGlassRow, R.id.navTabsRow, R.id.navActiveRow};
        for (int id : ids) {
            View row = findViewById(id);
            if (row != null) {
                row.setPadding(pad, row.getPaddingTop(),
                        row.getPaddingRight(), row.getPaddingBottom());
            }
        }
    }

    private void refreshActiveIconTranslations() {
        if (currentPage < 0) {
            return;
        }
        int[] ids = {
                R.id.activeIconHome, R.id.activeIconTerminal,
                R.id.activeIconBadge, R.id.activeIconGear
        };
        float lift = 2f * getResources().getDisplayMetrics().density;
        for (int i = 0; i < ids.length; i++) {
            DepthIconView icon = (DepthIconView) findViewById(ids[i]);
            boolean active = i == currentPage;
            icon.animate().cancel();
            icon.setVisibility(active ? View.VISIBLE : View.INVISIBLE);
            icon.setScaleX(active ? 1.18f : 1f);
            icon.setScaleY(active ? 1.18f : 1f);
            setIconScreenUpLift(icon, active ? lift : 0f);
        }
    }

    private void configureLandscapeLayout() {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        int shortSide = Math.min(metrics.widthPixels, metrics.heightPixels);
        float density = metrics.density;
        ViewGroup bottomGroup = (ViewGroup) findViewById(R.id.bottomGroup);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) bottomGroup.getLayoutParams();
        // Title/cards return to the same bottom-left spot as before. The
        // bottom margin reserves the old navigation-bar slot so they do not
        // drop down now that the navigation bar lives at the charging port.
        params.width = shortSide;
        params.gravity = Gravity.BOTTOM | Gravity.START;
        params.bottomMargin = Math.round(52f * density);
        bottomGroup.setLayoutParams(params);

        View navContainer = findViewById(R.id.navContainer);
        bottomGroup.removeView(navContainer);
        FrameLayout root = (FrameLayout) findViewById(R.id.root);
        int navHeight = Math.round(44f * density);
        FrameLayout.LayoutParams navParams =
                new FrameLayout.LayoutParams(shortSide, navHeight);
        root.addView(navContainer, navParams);
        updateLandscapeDockSide();

        ViewGroup.LayoutParams topParams = scrimTop.getLayoutParams();
        topParams.height = Math.round(72f * density);
        scrimTop.setLayoutParams(topParams);
        ViewGroup.LayoutParams bottomParams = scrimBottom.getLayoutParams();
        bottomParams.height = Math.round(120f * density);
        scrimBottom.setLayoutParams(bottomParams);
        // Landscape has much less vertical room. Compact all three cards so
        // the pairing card stays below the log card and the stack clears the
        // status bar; the portrait proportions remain unchanged.
        View terminalActionCard = findViewById(R.id.terminalActionCard);
        if (terminalActionCard != null) {
            ViewGroup.LayoutParams actionParams = terminalActionCard.getLayoutParams();
            actionParams.height = Math.round(64f * density);
            terminalActionCard.setLayoutParams(actionParams);
        }
        View terminalLogCard = findViewById(R.id.terminalLogCard);
        if (terminalLogCard != null) {
            ViewGroup.LayoutParams logParams = terminalLogCard.getLayoutParams();
            logParams.height = Math.round(128f * density);
            terminalLogCard.setLayoutParams(logParams);
        }
        View terminalPairCard = findViewById(R.id.terminalPairCard);
        if (terminalPairCard != null) {
            ViewGroup.LayoutParams pairParams = terminalPairCard.getLayoutParams();
            pairParams.height = Math.round(64f * density);
            terminalPairCard.setLayoutParams(pairParams);
        }
        View terminalSoftwareCard = findViewById(R.id.terminalSoftwareCard);
        if (terminalSoftwareCard != null) {
            ViewGroup.LayoutParams softwareParams = terminalSoftwareCard.getLayoutParams();
            softwareParams.height = Math.round(64f * density);
            terminalSoftwareCard.setLayoutParams(softwareParams);
        }
        if (terminalPanel != null) {
            terminalPanel.resetForDisplay();
        }
    }

    private void updateLandscapeDockSide() {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        int shortSide = Math.min(metrics.widthPixels, metrics.heightPixels);
        float density = metrics.density;
        View navContainer = findViewById(R.id.navContainer);
        // Keep the vertical dock on the right in every landscape orientation.
        // Earlier it followed the charging-port side, so a 180° flip moved the
        // whole navigation to the left; the requested position is the right
        // side, vertically centred, regardless of which way the phone is held.
        boolean portOnRight = true;
        float wantedRotation = portOnRight ? -90f : 90f;
        if (Math.abs(navContainer.getRotation() - wantedRotation) < 0.1f) {
            return;
        }
        float targetBase = -wantedRotation;
        boolean previousLandscapeDock = Math.abs(navRotation) > 89f;
        boolean landscapeSideChanged = previousLandscapeDock
                && Math.abs(wantedRotation - navRotation) > 1f;
        float startBase;
        if (!Float.isNaN(pendingRestoreIconBase)) {
            startBase = pendingRestoreIconBase;
            pendingRestoreIconBase = Float.NaN;
        } else if (!Float.isNaN(iconBaseRotation)) {
            startBase = iconBaseRotation;
        } else {
            // Cold start directly into landscape: no rotation to replay.
            startBase = targetBase;
        }
        navRotation = wantedRotation;
        // Keep the title/cards opposite the charging-port dock so the rotated
        // navigation bar never covers them.
        View bottomGroup = findViewById(R.id.bottomGroup);
        FrameLayout.LayoutParams bottomParams =
                (FrameLayout.LayoutParams) bottomGroup.getLayoutParams();
        bottomParams.gravity = Gravity.BOTTOM
                | (portOnRight ? Gravity.START : Gravity.END);
        bottomGroup.setLayoutParams(bottomParams);
        FrameLayout.LayoutParams navParams =
                (FrameLayout.LayoutParams) navContainer.getLayoutParams();
        float sideInset = 58f * density;
        float centerX = portOnRight ? metrics.widthPixels - sideInset : sideInset;
        float centerY = metrics.heightPixels * 0.5f;
        navParams.width = shortSide;
        navParams.leftMargin = Math.round(centerX - shortSide * 0.5f);
        navParams.topMargin = Math.round(centerY - navParams.height * 0.5f);
        navContainer.setLayoutParams(navParams);
        navContainer.setRotation(navRotation);
        if (Math.abs(startBase - targetBase) > 1f
                && !Z8.navMotionDisabled(this)) {
            animateIconsRotation(navContainer, startBase, targetBase);
        } else {
            setIconsRotation(navContainer, targetBase);
        }
        iconBaseRotation = targetBase;
        refreshActiveIconTranslations();
        if (permissionPanel != null) {
            permissionPanel.requestApplyInsets();
            if (landscapeSideChanged) {
                DiagLog.event("landscape flip bend sway");
                permissionPanel.animateLandscapeFlip(portOnRight);
            }
        }
    }

    private void registerLandscapeDockListener() {
        if (!landscape) {
            return;
        }
        displayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        if (displayManager == null) {
            return;
        }
        displayListener = new DisplayManager.DisplayListener() {
            @Override
            public void onDisplayAdded(int displayId) {
            }

            @Override
            public void onDisplayRemoved(int displayId) {
            }

            @Override
            public void onDisplayChanged(int displayId) {
                if (displayId == Display.DEFAULT_DISPLAY) {
                    updateLandscapeDockSide();
                }
            }
        };
        displayManager.registerDisplayListener(displayListener,
                new Handler(Looper.getMainLooper()));
    }

    private void cancelIconRotationAnimations() {
        for (int i = 0; i < iconRotationAnimators.size(); i++) {
            iconRotationAnimators.get(i).cancel();
        }
        iconRotationAnimators.clear();
    }

    private void setIconsRotation(View view, float rotation) {
        cancelIconRotationAnimations();
        setIconsRotationRecursive(view, rotation);
    }

    private void setIconsRotationRecursive(View view, float rotation) {
        if (view instanceof DepthIconView) {
            view.setRotation(rotation);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                setIconsRotationRecursive(group.getChildAt(i), rotation);
            }
        }
    }

    /**
     * Give the icons inertia when the screen orientation changes: they start
     * where they were before the turn, swing past upright, then rebound with
     * a progressively smaller oscillation until they settle.
     */
    private void animateIconsRotation(View view, float startRotation, float endRotation) {
        cancelIconRotationAnimations();
        animateIconsRotationRecursive(view, startRotation, endRotation);
    }

    private void animateIconsRotationRecursive(View view, float startRotation,
                                                float endRotation) {
        if (view instanceof DepthIconView) {
            view.setRotation(startRotation);
            ObjectAnimator animator =
                    ObjectAnimator.ofFloat(view, "rotation", startRotation, endRotation);
        animator.setDuration(3250L);
            animator.setInterpolator(new DampedSpringInterpolator());
            animator.start();
            iconRotationAnimators.add(animator);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                animateIconsRotationRecursive(group.getChildAt(i),
                        startRotation, endRotation);
            }
        }
    }

    /**
     * Under-damped spring: a large first swing past the target, then weaker
     * rebounds in both directions. A short tail blend guarantees the final
     * frame lands exactly upright instead of stopping on a tiny overshoot.
     */
    private static class DampedSpringInterpolator implements TimeInterpolator {
        private static final float DECAY = 5f;
        private static final float OMEGA = (float) (5.0 * Math.PI);

        @Override
        public float getInterpolation(float t) {
            if (t <= 0f) {
                return 0f;
            }
            if (t >= 1f) {
                return 1f;
            }
            float envelope = (float) Math.exp(-DECAY * t);
            float value = 1f - envelope * ((float) Math.cos(OMEGA * t)
                    + (DECAY / OMEGA) * (float) Math.sin(OMEGA * t));
            float tailStart = 0.93f;
            if (t > tailStart) {
                float k = (t - tailStart) / (1f - tailStart);
                k = k * k * (3f - 2f * k);
                value = value * (1f - k) + k;
            }
            return value;
        }
    }

    private void setInitialRim(int startPage) {
        rimHostIndex = 0;
        mainNav.setBulge(0f, 0f, 0f, 0f);
        circleNav.setBulge(0f, 0f, 0f, 0f);
        if (startPage != 0) {
            rimHostIndex = -1;
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        mainNav.setBulge(36f * density,
                MAIN_RIM_HALF_WIDTH_DP * density,
                MAIN_RIM_EXTRA_HEIGHT_DP * density,
                MAIN_RIM_CORNER_DP * density);
    }

    private void showPageForTab(int tabIndex) {
        // New pages are added to this mapping as they are created; the bottom
        // navigation bar in this Activity stays alive for every page.
        showPage(tabIndex);
    }

    private void showPage(int page) {
        if (page == currentPage) {
            return;
        }
        if (currentPage < 0) {
            currentPage = page;
            DiagLog.event("page -> " + pageName(page));
            ensurePageLoaded(page);
            for (int i = 0; i < pageViews.length; i++) {
                if (i != page) {
                    pageViews[i].setVisibility(View.INVISIBLE);
                    pageViews[i].setAlpha(1f);
                    pageViews[i].setScaleX(1f);
                    pageViews[i].setScaleY(1f);
                }
            }
            pageViews[page].setVisibility(View.VISIBLE);
            pageViews[page].setAlpha(1f);
            pageViews[page].setScaleX(1f);
            pageViews[page].setScaleY(1f);
            showScrims(page == 0);
            if (page == 1 && terminalPanel != null) {
                terminalPanel.resetForDisplay();
            }
            applyForegroundImmediately(page);
            applyPageBackdropAndBars(page);
            return;
        }
        if (pageTransitionAnimator != null) {
            // Finish the previous cross-fade instantly before starting the next.
            finishPageTransitionNow();
        }
        int oldPage = currentPage;
        currentPage = page;
        DiagLog.event("page " + pageName(oldPage) + " -> " + pageName(page));
        ensurePageLoaded(oldPage);
        ensurePageLoaded(page);
        startPageTransition(oldPage, page);
        applyPageBackdropAndBars(page);
    }

    private static String pageName(int page) {
        switch (page) {
            case 0:
                return "Home";
            case 1:
                return "Terminal";
            case 2:
                return "Permissions";
            case 3:
                return "Settings";
            default:
                return "Page" + page;
        }
    }

    private void ensurePageLoaded(int page) {
        if (!pageLoaded[page]) {
            Bitmap prepared = getPreparedPageBitmap(page);
            if (prepared != null) {
                pageViews[page].setBitmap(prepared);
                pageLoaded[page] = true;
            }
        }
    }

    private Bitmap getPreparedPageBitmap(int page) {
        synchronized (pageBitmapLock) {
            Bitmap cached = pageBitmaps[page];
            if (cached != null && !cached.isRecycled()) {
                return cached;
            }
        }
        Bitmap prepared = preparePageBitmap(page);
        if (prepared == null) {
            return null;
        }
        synchronized (pageBitmapLock) {
            if (pagePreloadCancelled) {
                prepared.recycle();
                return null;
            }
            Bitmap existing = pageBitmaps[page];
            if (existing == null || existing.isRecycled()) {
                pageBitmaps[page] = prepared;
                return prepared;
            }
            prepared.recycle();
            return existing;
        }
    }

    /** Resolves the current mode and theme to one page background resource. */
    private int pageBackgroundResource(int page) {
        if (BackgroundStyle.isDeveloper(this)) {
            return (landscape ? LAND_PAGE_BACKGROUNDS : PAGE_BACKGROUNDS)[page];
        }
        int color = BackgroundStyle.resolvedColor(this);
        if (color == BackgroundStyle.COLOR_SILVER) {
            return landscape ? R.drawable.bg_simple_silver_land
                    : R.drawable.bg_simple_silver;
        }
        if (color == BackgroundStyle.COLOR_GRAY) {
            return landscape ? R.drawable.bg_simple_gray_land
                    : R.drawable.bg_simple_gray;
        }
        if (color == BackgroundStyle.COLOR_BLACK) {
            return landscape ? R.drawable.bg_simple_black_land
                    : R.drawable.bg_simple_black;
        }
        return landscape ? R.drawable.bg_simple_white_land
                : R.drawable.bg_simple_white;
    }

    private int pageGlassResource(int page) {
        if (BackgroundStyle.isDeveloper(this)) {
            return (landscape ? LAND_PAGE_GLASS : PAGE_GLASS)[page];
        }
        int color = BackgroundStyle.resolvedColor(this);
        if (color == BackgroundStyle.COLOR_SILVER) {
            return landscape ? R.drawable.bg_simple_silver_glass_land
                    : R.drawable.bg_simple_silver_glass;
        }
        if (color == BackgroundStyle.COLOR_GRAY) {
            return landscape ? R.drawable.bg_simple_gray_glass_land
                    : R.drawable.bg_simple_gray_glass;
        }
        if (color == BackgroundStyle.COLOR_BLACK) {
            return landscape ? R.drawable.bg_simple_black_glass_land
                    : R.drawable.bg_simple_black_glass;
        }
        return landscape ? R.drawable.bg_simple_white_glass_land
                : R.drawable.bg_simple_white_glass;
    }

    private float pageFocusX(int page) {
        return BackgroundStyle.isDeveloper(this)
                ? (landscape ? LAND_PAGE_FOCUS : PAGE_FOCUS_X)[page] : 0.5f;
    }

    private float pageFocusY(int page) {
        return BackgroundStyle.isDeveloper(this)
                ? (landscape ? LAND_PAGE_FOCUS : PAGE_FOCUS_Y)[page] : 0.5f;
    }

    /**
     * Render a page's large source once into a screen-sized bitmap, applying
     * the same cover crop as CoverImageView. This runs on a worker thread so a
     * tab click never has to decode a multi-megapixel JPEG on the UI thread.
     */
    private Bitmap preparePageBitmap(int page) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap source = BitmapFactory.decodeResource(
                getResources(), pageBackgroundResource(page), options);
        if (source == null) {
            return null;
        }
        int targetWidth = getResources().getDisplayMetrics().widthPixels;
        int targetHeight = getResources().getDisplayMetrics().heightPixels;
        if (targetWidth <= 0 || targetHeight <= 0) {
            source.recycle();
            return null;
        }
        Bitmap target = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(target);
        Paint paint = new Paint(
                Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        float scale = Math.max(targetWidth / (float) source.getWidth(),
                targetHeight / (float) source.getHeight());
        float drawnWidth = source.getWidth() * scale;
        float drawnHeight = source.getHeight() * scale;
        float left = (targetWidth - drawnWidth) * pageFocusX(page);
        float top = (targetHeight - drawnHeight) * pageFocusY(page);
        Matrix matrix = new Matrix();
        matrix.setScale(scale, scale);
        matrix.postTranslate(left, top);
        canvas.drawBitmap(source, matrix, paint);
        source.recycle();
        return target;
    }

    private void startPageBitmapPreload() {
        if (pagePreloadThread != null && pagePreloadThread.isAlive()) {
            return;
        }
        pagePreloadCancelled = false;
        pagePreloadThread = new Thread(new Runnable() {
            @Override
            public void run() {
                for (int page = 0; page < PAGE_BACKGROUNDS.length; page++) {
                    if (pagePreloadCancelled || Thread.currentThread().isInterrupted()) {
                        return;
                    }
                    getPreparedPageBitmap(page);
                }
                if (pagePreloadCancelled || Thread.currentThread().isInterrupted()) {
                    return;
                }
                int[] glassResources = new int[PAGE_GLASS.length];
                for (int page = 0; page < glassResources.length; page++) {
                    glassResources[page] = pageGlassResource(page);
                }
                LiquidGlassView.preloadBlurred(getApplicationContext(), glassResources);
            }
        }, "page-bitmap-preload");
        pagePreloadThread.setPriority(Thread.NORM_PRIORITY - 1);
        pagePreloadThread.start();
    }

    private void showScrims(boolean visible) {
        int visibility = visible ? View.VISIBLE : View.INVISIBLE;
        scrimTop.setVisibility(visibility);
        scrimBottom.setVisibility(visibility);
    }

    private void applyForegroundImmediately(int page) {
        applyForegroundImmediately(page, true);
    }

    private void applyForegroundImmediately(int page, boolean refreshPermissions) {
        homeHeader.setVisibility(page == 0 ? View.VISIBLE : View.INVISIBLE);
        homeHeader.setAlpha(1f);
        homeHeader.setTranslationY(0f);
        settingsCardRow.setVisibility(page == 3 ? View.VISIBLE : View.GONE);
        settingsCardRow.setAlpha(1f);
        settingsCardRow.setTranslationY(0f);
        if (terminalActionRow != null) {
            terminalActionRow.setVisibility(page == 1 ? View.VISIBLE : View.GONE);
            terminalActionRow.setAlpha(1f);
            terminalActionRow.setTranslationY(0f);
            if (page == 1) {
                updateTerminalServiceIndicator();
            } else {
                stopTerminalAnimations();
            }
        }
        if (permissionPanel != null) {
            boolean showPermissions = page == 2;
            permissionPanel.setVisibility(showPermissions ? View.VISIBLE : View.GONE);
            permissionPanel.setAlpha(1f);
            permissionPanel.setTranslationY(0f);
            if (showPermissions) {
                if (refreshPermissions) {
                    permissionPanel.refresh();
                }
                permissionPanel.settleSwitches();
                permissionPanel.requestApplyInsets();
            }
        }
    }

    private void preparePageTransform(CoverImageView view) {
        if (view.getWidth() > 0 && view.getHeight() > 0) {
            view.setPivotX(view.getWidth() * 0.5f);
            view.setPivotY(view.getHeight() * 0.5f);
        }
    }

    private void addFadeAndSlide(List<Animator> animators, View view, boolean entering,
                                 float foregroundShift, TimeInterpolator interpolator) {
        if (entering) {
            view.setVisibility(View.VISIBLE);
            view.setAlpha(0f);
            view.setTranslationY(foregroundShift);
            ObjectAnimator alpha = ObjectAnimator.ofFloat(view, View.ALPHA, 0f, 1f);
            alpha.setDuration(340L);
            alpha.setStartDelay(260L);
            alpha.setInterpolator(interpolator);
            ObjectAnimator slide = ObjectAnimator.ofFloat(
                    view, View.TRANSLATION_Y, foregroundShift, 0f);
            slide.setDuration(380L);
            slide.setStartDelay(240L);
            slide.setInterpolator(interpolator);
            animators.add(alpha);
            animators.add(slide);
        } else {
            view.setVisibility(View.VISIBLE);
            view.setAlpha(1f);
            view.setTranslationY(0f);
            ObjectAnimator alpha = ObjectAnimator.ofFloat(view, View.ALPHA, 1f, 0f);
            alpha.setDuration(230L).setInterpolator(interpolator);
            ObjectAnimator slide = ObjectAnimator.ofFloat(
                    view, View.TRANSLATION_Y, 0f, -foregroundShift * 0.7f);
            slide.setDuration(260L).setInterpolator(interpolator);
            animators.add(alpha);
            animators.add(slide);
        }
    }

    private void startPageTransition(final int oldPage, final int newPage) {
        if (!Z8.pageTransitionMotionEnabled(this, oldPage, newPage)) {
            if (newPage == 1 && terminalPanel != null) {
                terminalPanel.resetForDisplay();
            }
            if (newPage == 2) {
                permissionPanel.refresh();
                permissionPanel.settleSwitches();
                permissionPanel.requestApplyInsets();
            }
            finishPageTransitionNow();
            return;
        }
        final float density = getResources().getDisplayMetrics().density;
        final float foregroundShift = 12f * density;
        final PathInterpolator backgroundEase = new PathInterpolator(0.4f, 0f, 0.2f, 1f);
        final PathInterpolator settleEase = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
        final List<Animator> animators = new ArrayList<>();

        for (int i = 0; i < pageViews.length; i++) {
            if (i != oldPage && i != newPage) {
                CoverImageView other = pageViews[i];
                other.setVisibility(View.INVISIBLE);
                other.setAlpha(1f);
                other.setScaleX(1f);
                other.setScaleY(1f);
            }
        }

        CoverImageView oldView = pageViews[oldPage];
        CoverImageView newView = pageViews[newPage];
        preparePageTransform(oldView);
        preparePageTransform(newView);
        oldView.setVisibility(View.VISIBLE);
        oldView.setAlpha(1f);
        oldView.setScaleX(1f);
        oldView.setScaleY(1f);
        newView.setVisibility(View.VISIBLE);
        newView.setAlpha(0f);
        newView.setScaleX(PAGE_NEW_SCALE_START);
        newView.setScaleY(PAGE_NEW_SCALE_START);

        // A soft cross-dissolve: the two alphas share the same easing and
        // duration, so their sum stays at full opacity throughout the switch.
        ObjectAnimator oldAlpha = ObjectAnimator.ofFloat(oldView, View.ALPHA, 1f, 0f);
        oldAlpha.setDuration(PAGE_TRANSITION_MS).setInterpolator(backgroundEase);
        animators.add(oldAlpha);
        ObjectAnimator newAlpha = ObjectAnimator.ofFloat(newView, View.ALPHA, 0f, 1f);
        newAlpha.setDuration(PAGE_TRANSITION_MS).setInterpolator(backgroundEase);
        animators.add(newAlpha);

        // A barely perceptible zoom gives the dissolve some depth instead of a
        // flat slide-show fade.
        ObjectAnimator oldScaleX = ObjectAnimator.ofFloat(
                oldView, View.SCALE_X, 1f, PAGE_OLD_SCALE_END);
        oldScaleX.setDuration(PAGE_TRANSITION_MS).setInterpolator(backgroundEase);
        animators.add(oldScaleX);
        ObjectAnimator oldScaleY = ObjectAnimator.ofFloat(
                oldView, View.SCALE_Y, 1f, PAGE_OLD_SCALE_END);
        oldScaleY.setDuration(PAGE_TRANSITION_MS).setInterpolator(backgroundEase);
        animators.add(oldScaleY);
        ObjectAnimator newScaleX = ObjectAnimator.ofFloat(
                newView, View.SCALE_X, PAGE_NEW_SCALE_START, 1f);
        newScaleX.setDuration(PAGE_TRANSITION_MS).setInterpolator(backgroundEase);
        animators.add(newScaleX);
        ObjectAnimator newScaleY = ObjectAnimator.ofFloat(
                newView, View.SCALE_Y, PAGE_NEW_SCALE_START, 1f);
        newScaleY.setDuration(PAGE_TRANSITION_MS).setInterpolator(backgroundEase);
        animators.add(newScaleY);

        // Text/cards leave quickly and the incoming ones settle a little later,
        // so the old and new words never stack on top of each other.
        if (oldPage == 0) {
            addFadeAndSlide(animators, homeHeader, false, foregroundShift, settleEase);
        } else if (newPage == 0) {
            addFadeAndSlide(animators, homeHeader, true, foregroundShift, settleEase);
        } else {
            homeHeader.setVisibility(View.INVISIBLE);
            homeHeader.setAlpha(1f);
            homeHeader.setTranslationY(0f);
        }
        if (oldPage == 3) {
            addFadeAndSlide(animators, settingsCardRow, false, foregroundShift, settleEase);
        } else if (newPage == 3) {
            addFadeAndSlide(animators, settingsCardRow, true, foregroundShift, settleEase);
        } else {
            settingsCardRow.setVisibility(View.GONE);
            settingsCardRow.setAlpha(1f);
            settingsCardRow.setTranslationY(0f);
        }
        if (oldPage == 1) {
            addFadeAndSlide(animators, terminalActionRow, false,
                    foregroundShift, settleEase);
        } else if (newPage == 1) {
            if (terminalPanel != null) {
                terminalPanel.resetForDisplay();
            }
            addFadeAndSlide(animators, terminalActionRow, true,
                    foregroundShift, settleEase);
            // addFadeAndSlide makes the row visible. Start the card
            // indicator/idle animations now instead of waiting for the next
            // five-second log refresh to notice the page.
            updateTerminalServiceIndicator();
        } else {
            terminalActionRow.setVisibility(View.GONE);
            terminalActionRow.setAlpha(1f);
            terminalActionRow.setTranslationY(0f);
        }
        if (oldPage == 2) {
            addFadeAndSlide(animators, permissionPanel, false, foregroundShift, settleEase);
        } else if (newPage == 2) {
            permissionPanel.refresh();
            permissionPanel.settleSwitches();
            permissionPanel.requestApplyInsets();
            addFadeAndSlide(animators, permissionPanel, true, foregroundShift, settleEase);
        } else {
            permissionPanel.setVisibility(View.GONE);
            permissionPanel.setAlpha(1f);
            permissionPanel.setTranslationY(0f);
        }

        showScrims(oldPage == 0 || newPage == 0);

        AnimatorSet set = new AnimatorSet();
        set.playTogether(animators);
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (pageTransitionAnimator == animation) {
                    pageTransitionAnimator = null;
                    finishPageTransitionNow();
                }
            }
        });
        transitionFromPage = oldPage;
        pageTransitionAnimator = set;
        set.start();
    }

    private void finishPageTransitionNow() {
        AnimatorSet running = pageTransitionAnimator;
        pageTransitionAnimator = null;
        if (running != null) {
            running.removeAllListeners();
            running.cancel();
        }
        int target = currentPage;
        for (int i = 0; i < pageViews.length; i++) {
            CoverImageView view = pageViews[i];
            view.setAlpha(1f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            if (i == target) {
                view.setVisibility(View.VISIBLE);
            } else {
                view.setVisibility(View.INVISIBLE);
            }
        }
        showScrims(target == 0);
        // The incoming permission page was already refreshed silently when its
        // transition started. Do not refresh it again after the page is fully
        // visible: that was the cause of status labels changing instantly at
        // the end of the page switch.
        applyForegroundImmediately(target, false);
        transitionFromPage = -1;
    }

    /**
     * Switch background scheme or theme with a soft cross-fade. A down-scaled
     * snapshot of the current screen is kept in memory, the Activity is
     * recreated so every page picks up the new backdrop, then the snapshot is
     * faded away over the fresh UI.
     */
    private void recreateForBackgroundChange() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        View decor = getWindow().getDecorView();
        int width = decor.getWidth();
        int height = decor.getHeight();
        if (width > 0 && height > 0) {
            int snapshotWidth = Math.max(1, Math.round(width * 0.55f));
            int snapshotHeight = Math.max(1, Math.round(height * 0.55f));
            try {
                Bitmap snapshot = Bitmap.createBitmap(snapshotWidth, snapshotHeight,
                        Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(snapshot);
                canvas.scale(snapshotWidth / (float) width,
                        snapshotHeight / (float) height);
                decor.draw(canvas);
                synchronized (MainActivity.class) {
                    if (pendingBackgroundSnapshot != null) {
                        pendingBackgroundSnapshot.recycle();
                    }
                    pendingBackgroundSnapshot = snapshot;
                    pendingBackgroundSnapshotAt = SystemClock.uptimeMillis();
                }
            } catch (Throwable error) {
                synchronized (MainActivity.class) {
                    if (pendingBackgroundSnapshot != null) {
                        pendingBackgroundSnapshot.recycle();
                        pendingBackgroundSnapshot = null;
                    }
                }
                DiagLog.event("background snapshot failed");
            }
        }
        recreate();
    }

    private void installBackgroundTransitionOverlay() {
        Bitmap snapshot;
        synchronized (MainActivity.class) {
            snapshot = pendingBackgroundSnapshot;
            pendingBackgroundSnapshot = null;
            long age = SystemClock.uptimeMillis() - pendingBackgroundSnapshotAt;
            if (snapshot != null && (snapshot.isRecycled() || age > 4000L)) {
                if (!snapshot.isRecycled()) {
                    snapshot.recycle();
                }
                snapshot = null;
            }
        }
        if (snapshot == null) {
            return;
        }
        final ImageView overlay = new ImageView(this);
        overlay.setImageBitmap(snapshot);
        overlay.setScaleType(ImageView.ScaleType.FIT_XY);
        overlay.setClickable(true);
        overlay.setFocusable(false);
        overlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        overlay.setAlpha(1f);
        backgroundTransitionOverlay = overlay;
        backgroundTransitionBitmap = snapshot;
        try {
            ViewGroup decor = (ViewGroup) getWindow().getDecorView();
            decor.addView(overlay, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
        } catch (RuntimeException error) {
            backgroundTransitionOverlay = null;
            backgroundTransitionBitmap = null;
            snapshot.recycle();
            return;
        }
        overlay.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (backgroundTransitionOverlay != overlay
                        || isFinishing() || isDestroyed()) {
                    return;
                }
                overlay.animate()
                        .alpha(0f)
                        .setDuration(480L)
                        .setInterpolator(new PathInterpolator(
                                0.22f, 0.61f, 0.36f, 1f))
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                if (backgroundTransitionOverlay == overlay) {
                                    clearBackgroundTransitionOverlay();
                                }
                            }
                        })
                        .start();
            }
        }, 48L);
    }

    private void clearBackgroundTransitionOverlay() {
        View overlay = backgroundTransitionOverlay;
        backgroundTransitionOverlay = null;
        if (overlay != null) {
            overlay.animate().cancel();
            if (overlay.getParent() instanceof ViewGroup) {
                ((ViewGroup) overlay.getParent()).removeView(overlay);
            }
            if (overlay instanceof ImageView) {
                ((ImageView) overlay).setImageDrawable(null);
            }
        }
        Bitmap bitmap = backgroundTransitionBitmap;
        backgroundTransitionBitmap = null;
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    private void applyPageBackdropAndBars(int page) {
        View backdrop = pageViews[page];
        float focusX = pageFocusX(page);
        float focusY = pageFocusY(page);
        int blurred = pageGlassResource(page);
        // The four landscape illustrations are bright at the top, so use dark
        // status icons there. Dark navigation icons are used only on the bright
        // lower edges; the darker bottom illustrations keep white icons.
        boolean darkStatus;
        boolean darkNavigation;
        if (!BackgroundStyle.isDeveloper(this)) {
            int color = BackgroundStyle.resolvedColor(this);
            if (color == BackgroundStyle.COLOR_WHITE) {
                // Home has the dark top/bottom scrims; the other three pages
                // use full light backdrops and need dark system-bar icons.
                darkStatus = page != 0;
                darkNavigation = page != 0;
            } else {
                // Dusk (gray) and night (black) use light system icons.
                darkStatus = false;
                darkNavigation = false;
            }
        } else if (landscape) {
            darkStatus = true;
            darkNavigation = page == 0 || page == 1;
        } else {
            darkStatus = page == 1;
            darkNavigation = page == 1 || page == 2;
        }
        int navigationBarColor = darkNavigation ? 0x66000000 : 0;
        mainNav.setBackdrop(backdrop, focusX, focusY, blurred);
        circleNav.setBackdrop(backdrop, focusX, focusY, blurred);
        EdgeToEdge.useSystemIcons(getWindow(), darkStatus, darkNavigation);
        if (Build.VERSION.SDK_INT < 26) {
            getWindow().setNavigationBarColor(navigationBarColor);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!BackgroundStyle.mode(this).equals(appliedBackgroundMode)
                || BackgroundStyle.resolvedColor(this) != appliedBackgroundColor) {
            recreateForBackgroundChange();
            return;
        }
        activityResumed = true;
        Z8.applyOrientation(this);
        if (permissionPanel != null) {
            permissionPanel.setMotionEnabled(
                    !Z8.permissionsMotionDisabled(this));
            permissionPanel.refreshAnimated();
        }
        if (terminalPanel != null) {
            terminalPanel.setMotionEnabled(
                    !Z8.terminalMotionDisabled(this));
        }
        pageSwipeEnabled = Z8.swipePages(this) || Z8.hideNavigationBar(this);
        applyHiddenNavigationBar();
        applyHiddenNavIcons();
        if (Z8.navMotionDisabled(this)) {
            refreshActiveIconTranslations();
        }
        updateTerminalServiceIndicator();
        refreshPcBindingAsync();
        terminalLogTickerHandler.removeCallbacks(terminalLogTicker);
        terminalLogTickerHandler.post(terminalLogTicker);
        // A runtime permission prompt or a third-party permission request may
        // return without stopping this Activity; clear the one-shot skip flag
        // once the app is interactive again.
        skipDisclaimerNextStart = false;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent == null) {
            return;
        }
        int page = intent.getIntExtra("g8", -1);
        if (page >= 0 && page < pageViews.length && page != currentPage) {
            showPage(page);
        }
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        terminalLogTickerHandler.removeCallbacks(terminalLogTicker);
        stopTerminalAnimations();
        super.onPause();
    }

    /** Applies the developer-page icon visibility switches to this activity's dock. */
    private void applyHiddenNavIcons() {
        boolean hideTerminal = Z8.hideTerminalIcon(this);
        boolean hidePermissions = Z8.hidePermissionsIcon(this);
        int[] tabs = {R.id.tabHome, R.id.tabTerminal, R.id.tabBadge, R.id.tabGear};
        int[] activeIds = {R.id.activeIconHome, R.id.activeIconTerminal,
                R.id.activeIconBadge, R.id.activeIconGear};
        for (int i = 0; i < tabs.length; i++) {
            boolean hidden = (i == 1 && hideTerminal) || (i == 2 && hidePermissions);
            View tab = findViewById(tabs[i]);
            if (tab != null) {
                tab.setVisibility(hidden ? View.INVISIBLE : View.VISIBLE);
                tab.setEnabled(!hidden);
            }
            View active = findViewById(activeIds[i]);
            if (active != null) {
                active.setVisibility(i == currentPage && !hidden
                        ? View.VISIBLE : View.INVISIBLE);
            }
        }
        View settingsLanIcon = findViewById(R.id.settingsLanIcon);
        if (settingsLanIcon != null) {
            settingsLanIcon.setVisibility(Z8.hideLanIcon(this)
                    ? View.GONE : View.VISIBLE);
        }
        boolean currentHidden = (currentPage == 1 && hideTerminal)
                || (currentPage == 2 && hidePermissions);
        if (currentHidden) {
            View homeTab = findViewById(R.id.tabHome);
            if (homeTab != null) {
                homeTab.performClick();
            }
        }
    }

    private void applyHiddenNavigationBar() {
        boolean hidden = Z8.hideNavigationBar(this);
        // The navigation layer is always above every page's content.
        View bottomGroup = findViewById(R.id.bottomGroup);
        if (bottomGroup != null) {
            bottomGroup.setTranslationZ(20f);
        }
        View nav = findViewById(R.id.navContainer);
        if (nav != null) {
            nav.setTranslationZ(21f);
            nav.setVisibility(hidden ? View.GONE : View.VISIBLE);
        }
        if (!hidden && navIndicator != null) {
            navIndicator.post(new Runnable() {
                @Override
                public void run() {
                    if (currentPage >= 0) {
                        int[] tabIds = {R.id.tabHome, R.id.tabTerminal,
                                R.id.tabBadge, R.id.tabGear};
                        View tab = findViewById(tabIds[currentPage]);
                        if (tab != null) {
                            navIndicator.jumpTo(tab);
                        }
                    }
                }
            });
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (permissionPanel != null) {
            permissionPanel.handleRequestPermissionsResult(requestCode, permissions,
                    grantResults);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_DISCLAIMER_HANDLED, disclaimerHandledThisStart);
        if (currentPage >= 0) {
            outState.putInt("page", currentPage);
        }
        outState.putFloat("iconBaseRotation",
                Float.isNaN(iconBaseRotation) ? -navRotation : iconBaseRotation);
    }

    @Override
    protected void onDestroy() {
        clearBackgroundTransitionOverlay();
        if (isFinishing()) {
            synchronized (MainActivity.class) {
                if (pendingBackgroundSnapshot != null) {
                    pendingBackgroundSnapshot.recycle();
                    pendingBackgroundSnapshot = null;
                }
            }
        }
        pagePreloadCancelled = true;
        if (pagePreloadThread != null) {
            pagePreloadThread.interrupt();
            pagePreloadThread = null;
        }
        removeDisclaimerBlocker();
        cancelIconRotationAnimations();
        if (displayManager != null && displayListener != null) {
            displayManager.unregisterDisplayListener(displayListener);
            displayManager = null;
            displayListener = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (currentPage != 0) {
            View homeTab = findViewById(R.id.tabHome);
            if (homeTab != null) {
                homeTab.performClick();
                return;
            }
        }
        super.onBackPressed();
    }

    private void updateRimPosition(float indicatorX, float indicatorVelocity) {
        if (mainNav == null || circleNav == null || navIndicator == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        // The raised rim belongs to one glass frame at a time. Leave the main
        // capsule when the rim no longer fits inside it, and only wake the
        // floating button once the indicator has entered it.
        float mainFitRight = leftInNavContainer(mainNav)
                + mainNav.getWidth() - mainNav.getBaseInsetX()
                - MAIN_RIM_HALF_WIDTH_DP * density;
        float circleCenter = leftInNavContainer(circleNav)
                + circleNav.getWidth() * 0.5f;
        float circleActiveLeft = circleCenter - CIRCLE_ACTIVE_RANGE_DP * density;
        int newHost;
        if (rimHostIndex == 0) {
            if (indicatorX <= mainFitRight) {
                newHost = 0;
            } else if (indicatorX >= circleActiveLeft) {
                newHost = 3;
            } else {
                newHost = -1;
            }
        } else if (rimHostIndex == 3) {
            if (indicatorX >= circleActiveLeft) {
                newHost = 3;
            } else if (indicatorX <= mainFitRight) {
                newHost = 0;
            } else {
                newHost = -1;
            }
        } else {
            if (indicatorX <= mainFitRight) {
                newHost = 0;
            } else if (indicatorX >= circleActiveLeft) {
                newHost = 3;
            } else {
                newHost = -1;
            }
        }
        if (newHost != rimHostIndex) {
            if (rimHostIndex == 0) {
                mainNav.retireBulge();
            } else if (rimHostIndex == 3) {
                circleNav.retireBulge();
            }
            rimHostIndex = newHost;
        }
        if (rimHostIndex == -1) {
            return;
        }
        LiquidGlassView host;
        float halfWidthDp;
        float extraHeightDp;
        float cornerDp;
        if (rimHostIndex == 3) {
            host = circleNav;
            halfWidthDp = CIRCLE_RIM_HALF_WIDTH_DP;
            extraHeightDp = CIRCLE_RIM_EXTRA_HEIGHT_DP;
            cornerDp = CIRCLE_RIM_CORNER_DP;
        } else {
            host = mainNav;
            halfWidthDp = MAIN_RIM_HALF_WIDTH_DP;
            extraHeightDp = MAIN_RIM_EXTRA_HEIGHT_DP;
            cornerDp = MAIN_RIM_CORNER_DP;
        }
        float localX = indicatorX - leftInNavContainer(host);
        // Rim elasticity: a small speed-dependent lead and widening of the
        // raised band, capped at 5dp. No afterimage is drawn.
        float elasticity = Math.min(5f,
                Math.abs(indicatorVelocity) / density * 0.012f) * density;
        float lead = 0f;
        if (indicatorVelocity > 0f) {
            lead = elasticity * 0.5f;
        } else if (indicatorVelocity < 0f) {
            lead = -elasticity * 0.5f;
        }
        float halfWidth = halfWidthDp * density + elasticity * 0.5f;
        host.setBulge(localX + lead, halfWidth,
                extraHeightDp * density, cornerDp * density);
    }

    /** Horizontal offset inside navContainer; unaffected by the bar's rotation. */
    private float leftInNavContainer(View view) {
        float left = 0f;
        View current = view;
        View stop = navIndicator != null ? (View) navIndicator.getParent() : null;
        while (current != null && current != stop) {
            left += current.getLeft();
            current = current.getParent() instanceof View
                    ? (View) current.getParent() : null;
        }
        return left;
    }

    /** ScrollView that wraps its content but never grows taller than maxHeight. */
    private static final class CappedScrollView extends ScrollView {
        private final int maxHeight;

        CappedScrollView(Context context, int maxHeight) {
            super(context);
            this.maxHeight = maxHeight;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec,
                    View.MeasureSpec.makeMeasureSpec(maxHeight,
                            View.MeasureSpec.AT_MOST));
        }
    }
}
