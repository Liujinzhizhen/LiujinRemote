package com.liujin.remote;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.text.InputType;
import android.text.InputFilter;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

/**
 * Scrollable permission manager shown on the permission page. Same-type
 * permissions are merged into one expandable card. Turning a row on never
 * marks it enabled until the OS has actually granted that permission.
 */
public final class PermissionPanel extends ScrollView {
    private static final int REQUEST_BASE = 0x6100;
    private static final int SHEVERY_PERMISSION_REQUEST = 0x5348;
    private static final int PAIR_NOTIFY_REQUEST = 0x534A;
    private static final int PAIR_LOCAL_NETWORK_REQUEST = 0x534B;
    private static final int ACTIVATE_LOCAL_NETWORK_REQUEST = 0x534C;

    private final Activity activity;
    private final PermissionManager manager;
    private final LinearLayout list;
    private final boolean darkCards;
    private final boolean silverBorders;
    private final List<Row> rows = new ArrayList<>();
    private final List<Group> groups = new ArrayList<>();
    private final List<RequestRow> requestRows = new ArrayList<>();
    private final List<GuardRow> guardRows = new ArrayList<>();
    private boolean updatingSwitches;
    private boolean rootGranted;
    private boolean rootChecking;
    private boolean shizukuBinderReady;
    private boolean shizukuPermissionGranted;
    private boolean localAdbReady;
    private boolean shizukuStarting;
    private boolean pendingManualPairing;
    private Shizuku.OnBinderReceivedListener shizukuBinderReceivedListener;
    private Shizuku.OnBinderDeadListener shizukuBinderDeadListener;
    private Shizuku.OnRequestPermissionResultListener shizukuPermissionListener;
    private Bitmap bottomRollMask;
    private Bitmap topRollMask;
    private Bitmap surfaceBitmap;
    private Canvas surfaceCanvas;
    private float[] surfaceMesh;
    private int surfaceMeshRows;
    private ValueAnimator bendFlipAnimator;
    /** Normalized left/right sway of the bottom curl during a landscape flip. */
    private float bendFlipSway;
    private final Map<TextView, StatusTransition> statusTransitions = new HashMap<>();
    /** External refresh (e.g. returning to the page) fades changed labels. */
    private boolean animateStatusRefresh;
    /** Developer opt-out: draw the list flat and skip all page-local motion. */
    private boolean motionEnabled;
    private final Paint bendPaint =
            new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private float bottomFadeInset;
    private static final int BEND_COLS = 24;
    private static final int BEND_ROWS = 24;
    private static final float BOTTOM_BAND_DP = 280f;

    private static final class Row {
        final PermissionManager.Spec spec;
        final PermissionSwitch toggle;
        final OutlinedTextView status;
        final LinearLayout view;

        Row(PermissionManager.Spec spec, PermissionSwitch toggle,
            OutlinedTextView status, LinearLayout view) {
            this.spec = spec;
            this.toggle = toggle;
            this.status = status;
            this.view = view;
        }
    }

    private static final class Group {
        String title;
        LinearLayout card;
        LinearLayout children;
        LinearLayout expandControl;
        OutlinedTextView summary;
        OutlinedTextView expandLabel;
        OutlinedTextView arrow;
        final List<Row> rows = new ArrayList<>();
        boolean expanded;
        ValueAnimator animator;
    }

    private static final class RequestRow {
        final String kind;
        final OutlinedTextView status;
        final TextView action;

        RequestRow(String kind, OutlinedTextView status, TextView action) {
            this.kind = kind;
            this.status = status;
            this.action = action;
        }
    }

    private static final class GuardRow {
        final String kind;
        final LinearLayout card;
        final OutlinedTextView status;
        final PermissionSwitch toggle;

        GuardRow(String kind, LinearLayout card, OutlinedTextView status,
                 PermissionSwitch toggle) {
            this.kind = kind;
            this.card = card;
            this.status = status;
            this.toggle = toggle;
        }
    }

    private static final class StatusTransition {
        final String text;
        final int color;
        final int version;

        StatusTransition(String text, int color, int version) {
            this.text = text;
            this.color = color;
            this.version = version;
        }
    }

    public PermissionPanel(Context context) {
        this(context, null);
    }

    public PermissionPanel(Context context, AttributeSet attrs) {
        super(context, attrs);
        activity = (Activity) context;
        motionEnabled = !Z8.permissionsMotionDisabled(context);
        manager = new PermissionManager(context);
        darkCards = !BackgroundStyle.isDeveloper(context)
                && BackgroundStyle.resolvedColor(context) == BackgroundStyle.COLOR_WHITE;
        silverBorders = BackgroundStyle.isSilverBorderTheme(context);
        rootGranted = activity.getSharedPreferences("liujin_root",
                Context.MODE_PRIVATE).getBoolean("granted", false);
        registerShizukuListeners();
        setFillViewport(true);
        setVerticalScrollBarEnabled(false);
        setOverScrollMode(View.OVER_SCROLL_NEVER);
        // The bottom padding is scrollable breathing room; content must still
        // draw through it so the fade/curl band above the navigation bar stays
        // visible.
        setClipToPadding(false);

        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        buildRows();
        applySwitchMotion();
        refresh();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (!motionEnabled) {
            super.dispatchDraw(canvas);
            return;
        }
        int width = getWidth();
        int height = getHeight();
        float density = getResources().getDisplayMetrics().density;
        float fade = BOTTOM_BAND_DP * density;
        if (width <= 0 || height <= 0 || fade <= 0f) {
            super.dispatchDraw(canvas);
            return;
        }
        fade = Math.min(fade, height * 0.5f);
        // Keep the full previous geometric curl band, now positioned at the
        // bottom because the panel extends down behind the navigation bar.
        int bandHeight = Math.max(1, Math.min(Math.round(fade), height / 2));
        if (width > height) {
            // Landscape: keep the bend closer to the bottom border so more of
            // the permission list is shown as flat, readable content below the
            // cards. (Portrait keeps the full 280dp band.)
            bandHeight = Math.max(1, Math.min(bandHeight,
                    Math.round(height * 0.40f)));
        }
        // View.draw() translates the canvas by -scrollY before dispatchDraw,
        // so the layer and masks must use the visible viewport in content
        // coordinates rather than the unscrolled 0..height rectangle.
        float viewportTop = getScrollY();
        float viewportBottom = viewportTop + height;
        int save = canvas.saveLayer(0f, viewportTop, width, viewportBottom, null);

        // Render the whole visible viewport once, then bend it with one
        // continuous mesh. Capturing only the bottom strip creates a hard
        // horizontal seam: a switch (or any other child) crossing that seam
        // is drawn by two different paths, and a child-only invalidation can
        // leave the lower half on an older frame while the upper half has
        // already changed. With a single capture each child has exactly one
        // image and its animation stays intact across the bend boundary.
        ensureSurfaceBuffer(width, height);
        surfaceBitmap.eraseColor(Color.TRANSPARENT);
        surfaceCanvas.save();
        surfaceCanvas.translate(0f, -viewportTop);
        super.dispatchDraw(surfaceCanvas);
        surfaceCanvas.restore();
        buildSurfaceMesh(width, height, bandHeight, density);
        canvas.save();
        canvas.translate(0f, viewportTop);
        canvas.drawBitmapMesh(surfaceBitmap, BEND_COLS, surfaceMeshRows,
                surfaceMesh, 0, null, 0, bendPaint);
        canvas.restore();

        if (viewportTop > 0f) {
            Paint topPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            topPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
            canvas.drawBitmap(getRollMask(true), new Rect(0, 0, 512, 512),
                    new android.graphics.RectF(0f, viewportTop,
                            width, viewportTop + fade), topPaint);
        }
        Paint bottomPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        bottomPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        float bottomFadeEnd = viewportBottom - bottomFadeInset;
        canvas.drawBitmap(getRollMask(false), new Rect(0, 0, 512, 512),
                new android.graphics.RectF(0f, bottomFadeEnd - fade,
                        width, bottomFadeEnd), bottomPaint);
        canvas.restoreToCount(save);
    }

    /** Distance from the panel bottom up to the navigation bar top. */
    void setBottomFadeInset(float insetPx) {
        bottomFadeInset = insetPx;
    }

    /**
     * {@link #dispatchDraw(Canvas)} samples its children into a software
     * bitmap. A child-only invalidation (the switch thumb animation is the
     * common case) normally does not re-run the parent's dispatchDraw, so the
     * sampled bitmap must invalidate the panel explicitly to refresh itself.
     */
    @Override
    public void onDescendantInvalidated(View child, View target) {
        super.onDescendantInvalidated(child, target);
        invalidate();
    }

    private void ensureSurfaceBuffer(int width, int height) {
        if (surfaceBitmap != null && surfaceBitmap.getWidth() == width
                && surfaceBitmap.getHeight() == height) {
            return;
        }
        if (surfaceBitmap != null) {
            surfaceBitmap.recycle();
        }
        surfaceBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        surfaceCanvas = new Canvas(surfaceBitmap);
    }

    /**
     * The bottom band bends backward like a strip curling away: the arc
     * length stays linear, while vertical projection compresses and the
     * horizontal perspective narrows the farther the strip has curled. The
     * mesh spans the whole viewport; vertices above the band stay at their
     * original positions, and every row below the band moves continuously, so
     * nothing is cut or duplicated at the band's top edge.
     */
    private void buildSurfaceMesh(int width, int height, int bandHeight,
                                  float density) {
        // Keep the same vertex density inside the bend as the old strip mesh
        // (24 rows over 200dp), now extended uniformly across the full height.
        float rowHeight = Math.max(1f, bandHeight / (float) BEND_ROWS);
        int rows = Math.max(BEND_ROWS,
                (int) Math.ceil(height / (double) rowHeight));
        int vertexCount = (BEND_COLS + 1) * (rows + 1) * 2;
        if (surfaceMesh == null || surfaceMesh.length != vertexCount) {
            surfaceMesh = new float[vertexCount];
        }
        surfaceMeshRows = rows;
        float thetaMax = 1.5f;
        float camera = 320f * density;
        float centerX = width * 0.5f;
        float bandTop = height - bandHeight;
        float bandShift = bendFlipSway * width * 0.045f;
        int p = 0;
        for (int j = 0; j <= rows; j++) {
            float sourceY = j / (float) rows * height;
            float projectedY = sourceY;
            float perspective = 1f;
            float xShift = 0f;
            if (sourceY > bandTop) {
                float s = Math.min(1f, (sourceY - bandTop) / bandHeight);
                float theta = thetaMax * s;
                float depth = bandHeight * (1f - (float) Math.cos(theta)) / thetaMax;
                projectedY = bandTop
                        + bandHeight * (float) Math.sin(theta) / thetaMax;
                perspective = camera / (camera + depth);
                // Sway the visible upper/middle part of the curl band while
                // keeping both the flat seam above and the faded bottom edge
                // anchored, so the motion reads as a sideways bend rather
                // than the whole list sliding.
                xShift = bandShift * (float) Math.pow(
                        Math.sin(Math.PI * s), 0.7f);
            }
            for (int i = 0; i <= BEND_COLS; i++) {
                float sourceX = i / (float) BEND_COLS * width;
                surfaceMesh[p++] = centerX
                        + (sourceX - centerX) * perspective + xShift;
                surfaceMesh[p++] = projectedY;
            }
        }
    }

    /**
     * Gives the bottom curl a short damped left/right sway when the device is
     * flipped between the two landscape orientations. Only the bend band
     * moves; the flat content above it stays fixed.
     */
    void animateLandscapeFlip(boolean towardRight) {
        if (!motionEnabled) {
            bendFlipSway = 0f;
            invalidate();
            return;
        }
        if (bendFlipAnimator != null) {
            bendFlipAnimator.cancel();
        }
        final float direction = towardRight ? 1f : -1f;
        bendFlipAnimator = ValueAnimator.ofFloat(0f, 1f);
        bendFlipAnimator.setDuration(1800L);
        bendFlipAnimator.setInterpolator(
                new android.view.animation.LinearInterpolator());
        bendFlipAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float t = animation.getAnimatedFraction();
                bendFlipSway = direction
                        * (float) Math.sin(t * Math.PI * 3f) * (1f - t);
                invalidate();
            }
        });
        bendFlipAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                bendFlipSway = 0f;
                invalidate();
            }
        });
        bendFlipAnimator.start();
    }

    /**
     * A curved gradient inside a fixed-height alpha band. The band's outer
     * boundary stays level, so the content itself is not warped; only the
     * disappearing gradient bows, the centre clearing faster than the sides.
     */
    private Bitmap getRollMask(boolean top) {
        Bitmap cached = top ? topRollMask : bottomRollMask;
        if (cached != null) {
            return cached;
        }
        final int size = 512;
        int[] pixels = new int[size * size];
        for (int y = 0; y < size; y++) {
            float yn = (y + 0.5f) / size;
            float fromEdge = top ? yn : 1f - yn;
            for (int x = 0; x < size; x++) {
                float u = ((x + 0.5f) / size) * 2f - 1f;
                // Keep the fade band itself rectangular: the content before
                // the band stays flat and fully opaque. Only the opacity
                // gradient inside the band is bowed, with the centre moving
                // faster to clear than the sides.
                float curve = 1.1f * (1f - u * u);
                float t = Math.min(1f, fromEdge * (1f + curve));
                float visibility = t <= 0f ? 0f
                        : (t >= 1f ? 1f : (float) Math.pow(t, 1.5f));
                float removal = 1f - visibility;
                int alpha = Math.round(removal * 255f);
                pixels[y * size + x] = (alpha << 24) | 0x00FFFFFF;
            }
        }
        Bitmap mask = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        mask.setPixels(pixels, 0, size, 0, 0, size, size);
        if (top) {
            topRollMask = mask;
        } else {
            bottomRollMask = mask;
        }
        return mask;
    }

    /** The activity forwards its runtime permission result here. */
    boolean handleRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        if (requestCode == PAIR_NOTIFY_REQUEST) {
            if (Build.VERSION.SDK_INT >= 37 && activity.checkSelfPermission(
                    Manifest.permission.ACCESS_LOCAL_NETWORK)
                    != PackageManager.PERMISSION_GRANTED) {
                L10n.makeText(activity, "需要授予本地网络权限",
                        Toast.LENGTH_LONG).show();
                return true;
            }
            startIndependentPairingFlow();
            return true;
        }
        if (requestCode == PAIR_LOCAL_NETWORK_REQUEST) {
            if (Build.VERSION.SDK_INT >= 37 && activity.checkSelfPermission(
                    Manifest.permission.ACCESS_LOCAL_NETWORK)
                    != PackageManager.PERMISSION_GRANTED) {
                L10n.makeText(activity, "需要授予本地网络权限",
                        Toast.LENGTH_LONG).show();
                return true;
            }
            startIndependentPairingFlow();
            return true;
        }
        if (requestCode == ACTIVATE_LOCAL_NETWORK_REQUEST) {
            refresh();
            if (Build.VERSION.SDK_INT >= 37 && activity.checkSelfPermission(
                    Manifest.permission.ACCESS_LOCAL_NETWORK)
                    != PackageManager.PERMISSION_GRANTED) {
                L10n.makeText(activity, "需要授予本地网络权限",
                        Toast.LENGTH_LONG).show();
                return true;
            }
            attemptLocalAdbActivation();
            return true;
        }
        int index = requestCode - REQUEST_BASE;
        List<PermissionManager.Spec> specs = manager.specs();
        if (index < 0 || index >= specs.size()) {
            return false;
        }
        PermissionManager.Spec spec = specs.get(index);
        if (spec.kind != PermissionManager.KIND_RUNTIME) {
            return false;
        }
        boolean granted = manager.isSystemGranted(spec);
        if (granted) {
            manager.setEnabled(spec, true);
            manager.setGrantSource(spec, "");
            refresh();
            return true;
        }
        manager.setEnabled(spec, false);
        L10n.makeText(activity, "无法开启「" + spec.title + "」：需要权限",
                Toast.LENGTH_SHORT).show();
        refresh();
        offerPrivilegedGrant(spec);
        return true;
    }

    /** Reconciles UI/profiles with the OS after returning from settings. */
    void refresh() {
        if (rows.isEmpty()) {
            return;
        }
        updatingSwitches = true;
        try {
            for (int i = 0; i < rows.size(); i++) {
                Row row = rows.get(i);
                boolean granted = manager.isSystemGranted(row.spec);
                boolean enabled = manager.isEnabled(row.spec);
                if (enabled && !granted
                        && !PrivilegeGuardService.isEnabled(activity, "shizuku")) {
                    manager.setEnabled(row.spec, false);
                    enabled = false;
                }
                // The switch reflects the actual granted state. When a
                // Shizuku guard is recovering a revoked permission, the
                // enabled preference is intentionally kept so the service
                // can restore it, but the switch must stay off until the
                // OS really grants the permission again.
                row.toggle.setChecked(enabled && granted);
                if (granted) {
                    String source = manager.getGrantSource(row.spec);
                    applyPlainStatus(row.status,
                            source.length() > 0
                                    ? "已拥有权限 · " + source + "权限开启" : "已拥有权限",
                            0xFF79E79B);
                } else {
                    applyPlainStatus(row.status, "未拥有权限", 0xFFFF7676);
                }
            }
            for (int i = 0; i < groups.size(); i++) {
                Group group = groups.get(i);
                int grantedCount = 0;
                for (int r = 0; r < group.rows.size(); r++) {
                    if (manager.isSystemGranted(group.rows.get(r).spec)) {
                        grantedCount++;
                    }
                }
                int total = group.rows.size();
                if (grantedCount == total) {
                    applyPlainStatus(group.summary, "已拥有权限", 0xFF79E79B);
                } else if (grantedCount == 0) {
                    applyPlainStatus(group.summary, "未拥有权限", 0xFFFF7676);
                } else {
                    applyPlainStatus(group.summary,
                            "已拥有 " + grantedCount + "/" + total + " 项", 0xFFF0D49B);
                }
            }
            refreshRequestRows();
        } finally {
            updatingSwitches = false;
        }
    }

    /**
     * Refresh while the page is already visible (for example when returning
     * from another Activity). Any status label that actually changes fades
     * instead of snapping; entering the page for the first time still uses the
     * silent refresh so nothing flashes during the page transition.
     */
    void refreshAnimated() {
        animateStatusRefresh = motionEnabled;
        if (WirelessAdb.consumePendingManualPairing(activity)) {
            post(new Runnable() {
                @Override
                public void run() {
                    showManualPairingCodeDialog();
                }
            });
        }
        try {
            refresh();
        } finally {
            animateStatusRefresh = false;
            // Switches are state readouts here; settle them immediately after
            // a refresh so recreation (theme change / rotation) or returning
            // to the page cannot animate every ON switch from off to on as a
            // bright white flash.
            settleSwitches();
        }
    }

    boolean canUse(String permission) {
        return manager.canUse(permission);
    }

    /** Called on page entry so switches appear in their settled state. */
    void settleSwitches() {
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).toggle.finishAnimationNow();
        }
        for (int i = 0; i < guardRows.size(); i++) {
            guardRows.get(i).toggle.finishAnimationNow();
        }
    }

    /**
     * Developer "Permissions page motion" opt-out. With motion off the list is
     * drawn without the geometric curl, switches and expandable groups settle
     * instantly, and status labels change without their fade/slide transition.
     */
    void setMotionEnabled(boolean enabled) {
        if (motionEnabled == enabled) {
            applySwitchMotion();
            return;
        }
        motionEnabled = enabled;
        applySwitchMotion();
        if (!enabled) {
            settleSwitches();
            if (bendFlipAnimator != null) {
                bendFlipAnimator.cancel();
                bendFlipAnimator = null;
            }
            bendFlipSway = 0f;
            finishStatusTransitions();
            for (int i = 0; i < groups.size(); i++) {
                finishGroupMotion(groups.get(i));
            }
        }
        invalidate();
    }

    private void applySwitchMotion() {
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).toggle.setMotionEnabled(motionEnabled);
        }
        for (int i = 0; i < guardRows.size(); i++) {
            guardRows.get(i).toggle.setMotionEnabled(motionEnabled);
        }
    }

    private void finishGroupMotion(Group group) {
        cancelGroupAnimator(group);
        group.arrow.animate().cancel();
        group.arrow.setRotation(group.expanded ? 180f : 0f);
        LinearLayout children = group.children;
        if (children == null) {
            return;
        }
        children.animate().cancel();
        children.setAlpha(1f);
        children.setTranslationY(0f);
        LinearLayout.LayoutParams params =
                (LinearLayout.LayoutParams) children.getLayoutParams();
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        children.setLayoutParams(params);
        children.setVisibility(group.expanded ? View.VISIBLE : View.GONE);
        children.requestLayout();
    }

    private void finishStatusTransitions() {
        if (statusTransitions.isEmpty()) {
            return;
        }
        ArrayList<TextView> views = new ArrayList<>(statusTransitions.keySet());
        for (int i = 0; i < views.size(); i++) {
            TextView view = views.get(i);
            StatusTransition pending = statusTransitions.remove(view);
            if (pending == null) {
                continue;
            }
            view.animate().cancel();
            view.setAlpha(1f);
            view.setTranslationY(0f);
            view.setText(pending.text);
            view.setTextColor(pending.color);
        }
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                value, getResources().getDisplayMetrics()));
    }

    private TextView text(String value, float sizeSp, int color) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private OutlinedTextView outlinedText(String value, float sizeSp, int color,
                                          float outlineDp) {
        OutlinedTextView view = new OutlinedTextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        view.setOutlineWidthDp(outlineDp);
        view.setOutlineColor(0xE61A1512);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private void buildRows() {
        int sidePad = dp(28);
        list.setPadding(sidePad, dp(6), sidePad, dp(24));

        TextView heading = text("权限管理", 29f,
                darkCards ? 0xFF2A211C : Color.WHITE);
        heading.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        if (!darkCards) {
            heading.setShadowLayer(dp(6), 0, dp(2), 0xB0000000);
        }
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headingParams.topMargin = dp(10);
        headingParams.bottomMargin = dp(8);
        list.addView(heading, headingParams);

        TextView intro = text("只有系统已授权且右侧开关开启时，软件才可以使用对应权限；关闭开关后软件一律不使用该权限。", 13f,
                darkCards ? 0xCC2A211C : 0xE6FFFFFF);
        if (!darkCards) {
            intro.setShadowLayer(dp(4), 0, dp(1), 0x99000000);
        }
        LinearLayout.LayoutParams introParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        introParams.bottomMargin = dp(18);
        list.addView(intro, introParams);

        addSectionTitle("应用权限");

        Map<String, List<PermissionManager.Spec>> grouped = new LinkedHashMap<>();
        List<PermissionManager.Spec> advanced = new ArrayList<>();
        List<PermissionManager.Spec> selfStart = new ArrayList<>();
        for (int i = 0; i < manager.specs().size(); i++) {
            PermissionManager.Spec spec = manager.specs().get(i);
            if (spec.kind == PermissionManager.KIND_ADVANCED) {
                advanced.add(spec);
                continue;
            }
            if (spec.kind == PermissionManager.KIND_SELF_START) {
                selfStart.add(spec);
                continue;
            }
            String key = groupKeyFor(spec.name);
            List<PermissionManager.Spec> bucket = grouped.get(key);
            if (bucket == null) {
                bucket = new ArrayList<>();
                grouped.put(key, bucket);
            }
            bucket.add(spec);
        }
        for (int i = 0; i < selfStart.size(); i++) {
            addAdvancedCard(selfStart.get(i));
        }
        String[] order = {
                "window_settings", "device_mgmt", "reminders",
                "nearby", "location", "health", "media"
        };
        for (int i = 0; i < order.length; i++) {
            List<PermissionManager.Spec> bucket = grouped.remove(order[i]);
            if (bucket != null) {
                addGroupCard(order[i], bucket);
            }
        }
        for (Map.Entry<String, List<PermissionManager.Spec>> entry : grouped.entrySet()) {
            addGroupCard(entry.getKey(), entry.getValue());
        }
        if (!advanced.isEmpty()) {
            addSectionTitle("高级权限");
            for (int i = 0; i < advanced.size(); i++) {
                addAdvancedCard(advanced.get(i));
            }
        }
        addRequestCard("shizuku", "Shizuku",
                "无需安装 Shevery / Shizuku：通知栏配对码激活内置 Shizuku；也可选择通过其他软件申请权限");
        addRequestCard("adb", "ADB",
                "打开开发者选项，开启 USB / 无线调试");
        addRequestCard("root", "Root",
                "通过 su 申请 Root 授权；需要已安装 su / Magisk");
    }

    private void addSectionTitle(String title) {
        TextView section = text(title, 14f,
                darkCards ? 0xFF8C6B38 : 0xFFF0D49B);
        section.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        if (!darkCards) {
            section.setShadowLayer(dp(4), 0, dp(1), 0xAA000000);
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.leftMargin = dp(4);
        p.topMargin = dp(6);
        p.bottomMargin = dp(10);
        list.addView(section, p);
    }

    private GradientDrawable outlineBackground(float radiusDp) {
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.RECTANGLE);
        background.setCornerRadius(dp(radiusDp));
        background.setColor(darkCards ? 0xA6232832 : Color.TRANSPARENT);
        background.setStroke(dp(2),
                silverBorders ? 0xE6EAF0F7 : 0xE62A211C);
        return background;
    }

    private GradientDrawable expandControlBackground() {
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.RECTANGLE);
        background.setCornerRadius(dp(18));
        background.setColor(Color.TRANSPARENT);
        background.setStroke(dp(1.2f),
                silverBorders ? 0xE6EAF0F7 : 0xB3D8B36A);
        return background;
    }

    private void addGroupCard(String groupKey, List<PermissionManager.Spec> specs) {
        final Group group = new Group();
        group.title = groupTitle(groupKey);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(outlineBackground(22));
        group.card = card;

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(20), dp(13), dp(12), dp(13));
        header.setClickable(true);
        header.setFocusable(true);

        LinearLayout textColumn = new LinearLayout(activity);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        header.addView(textColumn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        group.summary = outlinedText("未拥有权限", 11.5f, 0xFFFF7676, 1.1f);
        group.summary.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        summaryParams.bottomMargin = dp(4);
        textColumn.addView(group.summary, summaryParams);

        OutlinedTextView title = outlinedText(group.title, 18f, Color.WHITE, 1.5f);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        textColumn.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        OutlinedTextView description = outlinedText(groupDescription(groupKey), 12f,
                Color.WHITE, 0.9f);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descParams.topMargin = dp(4);
        textColumn.addView(description, descParams);

        LinearLayout expandControl = new LinearLayout(activity);
        expandControl.setOrientation(LinearLayout.HORIZONTAL);
        expandControl.setGravity(Gravity.CENTER);
        expandControl.setPadding(dp(12), dp(6), dp(12), dp(6));
        expandControl.setBackground(expandControlBackground());
        expandControl.setClickable(true);
        expandControl.setFocusable(true);
        group.expandControl = expandControl;

        group.expandLabel = outlinedText("展开", 12f, 0xFFF3D9A4, 0.9f);
        group.expandLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        expandControl.addView(group.expandLabel);
        group.arrow = outlinedText("▾", 15f, 0xFFF3D9A4, 0.9f);
        LinearLayout.LayoutParams arrowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        arrowParams.leftMargin = dp(4);
        expandControl.addView(group.arrow, arrowParams);

        LinearLayout.LayoutParams expandParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        expandParams.leftMargin = dp(8);
        header.addView(expandControl, expandParams);

        final View.OnClickListener toggleListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleGroup(group);
            }
        };
        header.setOnClickListener(toggleListener);
        expandControl.setOnClickListener(toggleListener);
        expandControl.setContentDescription("展开" + group.title + "权限");
        card.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout children = new LinearLayout(activity);
        children.setOrientation(LinearLayout.VERTICAL);
        children.setVisibility(View.GONE);
        group.children = children;
        for (int i = 0; i < specs.size(); i++) {
            addDivider(children);
            Row row = createPermissionRow(specs.get(i));
            group.rows.add(row);
            children.addView(row.view, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        card.addView(children, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(10);
        list.addView(card, cardParams);
        groups.add(group);
    }

    private void addAdvancedCard(final PermissionManager.Spec spec) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(20), dp(14), dp(12), dp(14));
        card.setBackground(outlineBackground(22));

        LinearLayout textColumn = new LinearLayout(activity);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        card.addView(textColumn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        OutlinedTextView status = outlinedText("未拥有权限", 11.5f, 0xFFFF7676, 1.1f);
        status.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusParams.bottomMargin = dp(4);
        textColumn.addView(status, statusParams);

        OutlinedTextView title = outlinedText(spec.title, 17f, Color.WHITE, 1.4f);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        textColumn.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        OutlinedTextView description = outlinedText(spec.description, 12f,
                Color.WHITE, 0.9f);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descParams.topMargin = dp(4);
        textColumn.addView(description, descParams);

        final PermissionSwitch toggle = new PermissionSwitch(activity);
        toggle.setChecked(false);
        toggle.setMotionEnabled(motionEnabled);
        LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        toggleParams.leftMargin = dp(10);
        card.addView(toggle, toggleParams);

        rows.add(new Row(spec, toggle, status, card));
        toggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (updatingSwitches) {
                    return;
                }
                handleToggle(spec, toggle, isChecked);
            }
        });

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(10);
        list.addView(card, cardParams);
    }

    private void addRequestCard(final String kind, String title, String description) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(outlineBackground(22));

        LinearLayout mainRow = new LinearLayout(activity);
        mainRow.setOrientation(LinearLayout.HORIZONTAL);
        mainRow.setGravity(Gravity.CENTER_VERTICAL);
        mainRow.setPadding(dp(20), dp(14), dp(12), dp(14));
        card.addView(mainRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout textColumn = new LinearLayout(activity);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        mainRow.addView(textColumn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        OutlinedTextView status = outlinedText("检测中…", 11.5f, 0xFFF0D49B, 1.1f);
        status.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusParams.bottomMargin = dp(4);
        textColumn.addView(status, statusParams);

        OutlinedTextView titleView = outlinedText(title, 17f, Color.WHITE, 1.4f);
        titleView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        textColumn.addView(titleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        OutlinedTextView descriptionView = outlinedText(description, 12f,
                Color.WHITE, 0.9f);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descParams.topMargin = dp(4);
        textColumn.addView(descriptionView, descParams);

        final TextView action = new TextView(activity);
        action.setText("申请");
        action.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        action.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        action.setTextColor(0xFFF0D49B);
        action.setGravity(Gravity.CENTER);
        action.setPadding(dp(18), dp(8), dp(18), dp(8));
        GradientDrawable buttonBackground = new GradientDrawable();
        buttonBackground.setColor(0x332A211C);
        buttonBackground.setCornerRadius(dp(20));
        buttonBackground.setStroke(dp(1.1f),
                silverBorders ? 0xE6EAF0F7 : 0xFFD8B36A);
        action.setBackground(buttonBackground);
        action.setClickable(true);
        action.setFocusable(true);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionParams.leftMargin = dp(10);
        mainRow.addView(action, actionParams);

        requestRows.add(new RequestRow(kind, status, action));
        action.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestElevated(kind);
            }
        });

        addDivider(card);

        LinearLayout guardRow = new LinearLayout(activity);
        guardRow.setOrientation(LinearLayout.HORIZONTAL);
        guardRow.setGravity(Gravity.CENTER_VERTICAL);
        guardRow.setPadding(dp(18), dp(10), dp(12), dp(10));
        card.addView(guardRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout guardText = new LinearLayout(activity);
        guardText.setOrientation(LinearLayout.VERTICAL);
        guardRow.addView(guardText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        OutlinedTextView guardStatus = outlinedText("检查守护权限…", 11f,
                0xFFBDBDBD, 1.0f);
        guardStatus.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams guardStatusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        guardStatusParams.bottomMargin = dp(3);
        guardText.addView(guardStatus, guardStatusParams);

        String guardTitle;
        String guardDescription;
        if ("shizuku".equals(kind)) {
            guardTitle = "Shizuku 级守护程序";
            guardDescription = "是否启用守护程序：持续检查 Shizuku 权限与连接，并自动尝试恢复";
        } else if ("adb".equals(kind)) {
            guardTitle = "ADB 级守护程序";
            guardDescription = "是否启用守护程序：持续检查 ADB / 无线调试状态，进程退出后尝试恢复";
        } else {
            guardTitle = "Root 级守护程序";
            guardDescription = "是否启用守护程序：通过 su 定期检查 Root 权限并尝试恢复守护服务";
        }
        OutlinedTextView guardTitleView = outlinedText(guardTitle, 15.5f,
                Color.WHITE, 1.3f);
        guardTitleView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        guardText.addView(guardTitleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        OutlinedTextView guardDescriptionView = outlinedText(guardDescription, 11.5f,
                Color.WHITE, 0.9f);
        LinearLayout.LayoutParams guardDescParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        guardDescParams.topMargin = dp(3);
        guardText.addView(guardDescriptionView, guardDescParams);

        final PermissionSwitch toggle = new PermissionSwitch(activity);
        toggle.setChecked(false);
        toggle.setMotionEnabled(motionEnabled);
        LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        toggleParams.leftMargin = dp(10);
        guardRow.addView(toggle, toggleParams);

        guardRows.add(new GuardRow(kind, guardRow, guardStatus, toggle));
        toggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (updatingSwitches) {
                    return;
                }
                if (isChecked && !isGuardAvailable(kind)) {
                    updatingSwitches = true;
                    try {
                        toggle.setChecked(false);
                    } finally {
                        updatingSwitches = false;
                    }
                    if (unrestricted()) {
                        showNoPermission(privilegeLabel(kind));
                    }
                    return;
                }
                if (isChecked) {
                    AppRuntime.activate(activity);
                }
                PrivilegeGuardService.setEnabled(activity, kind, isChecked);
                PrivilegeGuardService.sync(activity);
                DiagLog.event("guard " + kind + "=" + (isChecked ? "on" : "off"));
                // Only this switch's own status label may run its text
                // transition. Every other row is updated in place (or left
                // untouched when its text and colour did not change).
                refreshRequestRows(kind);
            }
        });

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(10);
        list.addView(card, cardParams);
    }

    private void refreshRequestRows() {
        refreshRequestRows(null);
    }

    private void refreshRequestRows(String animatedGuardKind) {
        queryShizukuState();
        if (!rootChecking) {
            rootGranted = activity.getSharedPreferences("liujin_root",
                    Context.MODE_PRIVATE).getBoolean("granted", false);
        }
        // A guard switch click must not touch any other status label, including
        // the Shizuku / ADB / Root request rows. Their labels refresh on the
        // next full page refresh instead.
        if (animatedGuardKind == null) {
        for (int i = 0; i < requestRows.size(); i++) {
            RequestRow row = requestRows.get(i);
            if ("shizuku".equals(row.kind)) {
                boolean shevery = isPackageInstalled("com.hamondev.shevery");
                boolean shizuku = isPackageInstalled("moe.shizuku.privileged.api");
                if (shizukuStarting) {
                    setRequestStatus(row, "正在验证内置 Shizuku…", 0xFFF0D49B);
                } else if (localAdbReady) {
                    setRequestStatus(row, "内置 Shizuku 已就绪 · 等同 Shizuku 权限",
                            0xFF79E79B);
                } else if (WirelessAdb.hasPairedKey(activity)
                        && WirelessAdb.isWirelessDebuggingEnabled(activity)) {
                    setRequestStatus(row, "内置 Shizuku 已配对 · 点申请验证", 0xFFF0D49B);
                } else if (!shevery && !shizuku) {
                    setRequestStatus(row, "未安装 Shizuku · 可独立激活内置 Shizuku",
                            0xFFF0D49B);
                } else if (shizukuBinderReady && shizukuPermissionGranted) {
                    setRequestStatus(row,
                            (shevery ? "Shevery" : "Shizuku") + " 已授权",
                            0xFF79E79B);
                } else if (shizukuBinderReady) {
                    setRequestStatus(row,
                            (shevery ? "Shevery" : "Shizuku") + " 已连接 · 可申请授权",
                            0xFFF0D49B);
                } else {
                    setRequestStatus(row,
                            (shevery ? "Shevery" : "Shizuku") + " 已安装 · 等待服务连接",
                            0xFFF0D49B);
                }
            } else if ("adb".equals(row.kind)) {
                int adbEnabled = 0;
                int wifiEnabled = 0;
                try {
                    adbEnabled = Settings.Global.getInt(activity.getContentResolver(),
                            Settings.Global.ADB_ENABLED, 0);
                } catch (RuntimeException ignored) {
                    // Fall through with the disabled status.
                }
                try {
                    wifiEnabled = Settings.Global.getInt(activity.getContentResolver(),
                            "adb_wifi_enabled", 0);
                } catch (RuntimeException ignored) {
                    // Wireless debugging is optional.
                }
                if (adbEnabled == 1) {
                    setRequestStatus(row, wifiEnabled == 1
                                    ? "ADB 已开启 · 无线调试已开启" : "ADB 已开启",
                            wifiEnabled == 1 ? 0xFF79E79B : 0xFFF0D49B);
                } else {
                    setRequestStatus(row, "ADB 未开启", 0xFFFF7676);
                }
            } else if ("root".equals(row.kind)) {
                if (rootChecking) {
                    setRequestStatus(row, "正在申请 Root…", 0xFFF0D49B);
                } else if (rootGranted) {
                    setRequestStatus(row, "已获得 Root 权限", 0xFF79E79B);
                } else if (hasRootBinary()) {
                    setRequestStatus(row, "检测到 su，可申请授权", 0xFFF0D49B);
                } else {
                    setRequestStatus(row, "未检测到 Root", 0xFFFF7676);
                }
            }
        }
        }
        refreshGuardRows(animatedGuardKind);
    }

    private boolean isGuardAvailable(String kind) {
        if ("shizuku".equals(kind)) {
            queryShizukuState();
            return shizukuBinderReady && shizukuPermissionGranted;
        }
        if ("adb".equals(kind)) {
            return isAdbEnabled();
        }
        if ("root".equals(kind)) {
            return rootGranted;
        }
        return false;
    }

    private boolean isAdbEnabled() {
        try {
            return Settings.Global.getInt(activity.getContentResolver(),
                    Settings.Global.ADB_ENABLED, 0) == 1;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private boolean unrestricted() {
        return Z8.unrestrictedPermissions(activity);
    }

    private boolean modeAvailable(String source) {
        if ("Shizuku".equals(source)) {
            queryShizukuState();
            return shizukuBinderReady && shizukuPermissionGranted;
        }
        if ("ADB".equals(source)) {
            return isAdbEnabled();
        }
        if ("Root".equals(source)) {
            return rootGranted;
        }
        return false;
    }

    private String privilegeLabel(String source) {
        if ("shizuku".equalsIgnoreCase(source)) {
            return "Shizuku";
        }
        if ("adb".equalsIgnoreCase(source)) {
            return "ADB";
        }
        return "Root";
    }

    private void showNoPermission(String source) {
        L10n.makeText(activity,
                L10n.tr("无此权限", "Permission not available") + " · " + source,
                Toast.LENGTH_SHORT).show();
    }

    private void refreshGuardRows(String animatedGuardKind) {
        boolean oldUpdating = updatingSwitches;
        boolean restrict = animatedGuardKind != null;
        updatingSwitches = true;
        try {
            for (int i = 0; i < guardRows.size(); i++) {
                GuardRow guard = guardRows.get(i);
                boolean enabled = PrivilegeGuardService.isEnabled(activity, guard.kind);
                boolean available = isGuardAvailable(guard.kind);
                boolean bypass = unrestricted();
                boolean interactive = available || enabled || bypass;
                guard.toggle.setEnabled(interactive);
                guard.card.setAlpha(interactive ? 1f : 0.36f);
                guard.toggle.setChecked(enabled);
                if (restrict && !guard.kind.equals(animatedGuardKind)) {
                    // Only the clicked switch's own status label may change
                    // during that click; leave every other guard's small text
                    // completely untouched (no instant refresh).
                    continue;
                }
                boolean animate = restrict || animateStatusRefresh;
                if (enabled) {
                    if (available) {
                        setGuardStatus(guard, "已启用 · 同等级守护中", 0xFF79E79B,
                                animate);
                    } else {
                        setGuardStatus(guard, "已启用 · 权限暂不可用，正在尝试恢复",
                                0xFFF0D49B, animate);
                    }
                } else if (available) {
                    setGuardStatus(guard, "可用 · 尚未启用", 0xFFF0D49B,
                            animate);
                } else if (bypass) {
                    setGuardStatus(guard, L10n.tr("未获得 ", "Not granted: ")
                            + privilegeLabel(guard.kind)
                            + L10n.tr(" 权限 · 点击将检测", " · tap to check"),
                            0xFFF0D49B, animate);
                } else {
                    setGuardStatus(guard, "需要先获得 " + privilegeLabel(guard.kind)
                            + " 权限", 0xFF9E9E9E,
                            animate);
                }
            }
        } finally {
            updatingSwitches = oldUpdating;
        }
    }

    private void setGuardStatus(GuardRow guard, String text, int color,
                                boolean animate) {
        setAnimatedStatusText(guard.status, text, color, animate);
    }

    /**
     * Status labels next to switches change with the switch animation, so a
     * hard setText() feels abrupt. Fade the old label up and out, then bring
     * the new state up from below. A per-view version prevents a cancelled
     * animation from overwriting a newer state.
     */
    private void setAnimatedStatusText(final TextView view, final String text,
                                       final int color, boolean animate) {
        CharSequence before = view.getText();
        String current = before == null ? "" : before.toString();
        StatusTransition pending = statusTransitions.get(view);
        if (pending != null && pending.text.equals(text) && pending.color == color) {
            return;
        }
        if (pending == null && current.equals(text)
                && view.getCurrentTextColor() == color) {
            return;
        }
        final int version = pending == null ? 1 : pending.version + 1;
        statusTransitions.put(view, new StatusTransition(text, color, version));
        view.animate().cancel();
        if (!animate || !motionEnabled
                || !view.isAttachedToWindow() || view.getHeight() <= 0) {
            statusTransitions.remove(view);
            view.setAlpha(1f);
            view.setTranslationY(0f);
            view.setText(text);
            view.setTextColor(color);
            return;
        }
        final float shift = dp(3f);
        view.animate()
                .alpha(0f)
                .translationY(-shift)
                .setDuration(80L)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        StatusTransition latest = statusTransitions.get(view);
                        if (latest == null || latest.version != version
                                || !view.isAttachedToWindow()) {
                            return;
                        }
                        view.setText(text);
                        view.setTextColor(color);
                        view.setTranslationY(shift);
                        view.animate()
                                .alpha(1f)
                                .translationY(0f)
                                .setDuration(200L)
                                .setInterpolator(new DecelerateInterpolator())
                                .withEndAction(new Runnable() {
                                    @Override
                                    public void run() {
                                        StatusTransition settled =
                                                statusTransitions.get(view);
                                        if (settled != null
                                                && settled.version == version) {
                                            statusTransitions.remove(view);
                                        }
                                    }
                                })
                                .start();
                    }
                })
                .start();
    }

    private void setRequestStatus(RequestRow row, String text, int color) {
        applyPlainStatus(row.status, text, color);
    }

    /**
     * Writes a status label only when its text or colour really changed. A
     * refresh caused by one switch must not invalidate or flicker the status
     * labels of untouched rows.
     */
    private void applyPlainStatus(TextView view, String text, int color) {
        setAnimatedStatusText(view, text, color, animateStatusRefresh);
    }

    private boolean isPackageInstalled(String packageName) {
        try {
            activity.getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        }
    }

    private void registerShizukuListeners() {
        Handler handler = new Handler(Looper.getMainLooper());
        shizukuBinderReceivedListener = new Shizuku.OnBinderReceivedListener() {
            @Override
            public void onBinderReceived() {
                refreshRequestRows();
            }
        };
        shizukuBinderDeadListener = new Shizuku.OnBinderDeadListener() {
            @Override
            public void onBinderDead() {
                shizukuBinderReady = false;
                shizukuPermissionGranted = false;
                refreshRequestRows();
            }
        };
        shizukuPermissionListener = new Shizuku.OnRequestPermissionResultListener() {
            @Override
            public void onRequestPermissionResult(int requestCode, int grantResult) {
                if (requestCode != SHEVERY_PERMISSION_REQUEST) {
                    return;
                }
                boolean granted = grantResult == PackageManager.PERMISSION_GRANTED;
                L10n.makeText(activity,
                        granted ? "Shizuku 已启动，权限申请成功" : "Shizuku 权限被拒绝，可在 Shevery / Shizuku 授权管理中开启",
                        Toast.LENGTH_LONG).show();
                refreshRequestRows();
            }
        };
        try {
            Shizuku.addBinderReceivedListenerSticky(
                    shizukuBinderReceivedListener, handler);
            Shizuku.addBinderDeadListener(shizukuBinderDeadListener, handler);
            Shizuku.addRequestPermissionResultListener(
                    shizukuPermissionListener, handler);
        } catch (Throwable ignored) {
            // The manager may not be running yet.
        }
    }

    private void unregisterShizukuListeners() {
        try {
            if (shizukuBinderReceivedListener != null) {
                Shizuku.removeBinderReceivedListener(shizukuBinderReceivedListener);
            }
            if (shizukuBinderDeadListener != null) {
                Shizuku.removeBinderDeadListener(shizukuBinderDeadListener);
            }
            if (shizukuPermissionListener != null) {
                Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener);
            }
        } catch (Throwable ignored) {
            // Nothing left to unregister.
        }
    }

    private void queryShizukuState() {
        boolean ready = false;
        boolean granted = false;
        try {
            ready = Shizuku.pingBinder();
            if (ready) {
                granted = Shizuku.checkSelfPermission()
                        == PackageManager.PERMISSION_GRANTED;
            }
        } catch (Throwable ignored) {
            // Not connected to a Shizuku-compatible manager.
        }
        shizukuBinderReady = ready;
        shizukuPermissionGranted = granted;
        localAdbReady = WirelessAdb.isLocalAdbReady(activity);
    }

    private void openShizukuManager() {
        String packageName = null;
        if (isPackageInstalled("com.hamondev.shevery")) {
            packageName = "com.hamondev.shevery";
        } else if (isPackageInstalled("moe.shizuku.privileged.api")) {
            packageName = "moe.shizuku.privileged.api";
        }
        if (packageName != null) {
            Intent launch = activity.getPackageManager()
                    .getLaunchIntentForPackage(packageName);
            if (launch != null) {
                try {
                    activity.startActivity(launch);
                    return;
                } catch (RuntimeException ignored) {
                    // Fall through to the website.
                }
            }
        }
        launchShizukuWebsite();
    }

    private void launchShizukuWebsite() {
        L10n.makeText(activity, "未检测到可用的 Shizuku / Shevery",
                Toast.LENGTH_LONG).show();
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://shizuku.rikka.app/")));
        } catch (RuntimeException ignored) {
            L10n.makeText(activity, "无法打开 Shizuku 官网", Toast.LENGTH_LONG).show();
        }
    }

    private boolean hasRootBinary() {
        String[] paths = {
                "/system/bin/su", "/system/xbin/su", "/sbin/su",
                "/su/bin/su", "/debug_ramdisk/su"
        };
        for (int i = 0; i < paths.length; i++) {
            if (new File(paths[i]).exists()) {
                return true;
            }
        }
        return false;
    }

    private void requestElevated(final String kind) {
        DiagLog.event("request " + kind);
        if ("shizuku".equals(kind)) {
            queryShizukuState();
            if (localAdbReady || (WirelessAdb.hasPairedKey(activity)
                    && WirelessAdb.isWirelessDebuggingEnabled(activity))) {
                attemptLocalAdbActivation();
                return;
            }
            if (shizukuBinderReady) {
                if (shizukuPermissionGranted) {
                    L10n.makeText(activity, "Shizuku 已经启动，权限已获得",
                            Toast.LENGTH_LONG).show();
                    refreshRequestRows();
                } else {
                    requestShizukuPermission();
                }
                return;
            }
            if (shizukuStarting) {
                L10n.makeText(activity, "正在验证内置 Shizuku，请稍候…",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            showShizukuActivationChoiceDialog();
            return;
        }
        if ("adb".equals(kind)) {
            showAdbRequestDialog(null);
            return;
        }
        if ("root".equals(kind)) {
            if (rootChecking) {
                return;
            }
            if (!hasRootBinary()) {
                if (unrestricted()) {
                    showNoPermission("Root");
                } else {
                    L10n.makeText(activity, "未检测到 Root：设备没有 su / Magisk",
                            Toast.LENGTH_LONG).show();
                }
                return;
            }
            rootChecking = true;
            refreshRequestRows();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    boolean granted = false;
                    Process process = null;
                    try {
                        process = Runtime.getRuntime().exec(
                                new String[]{"su", "-c", "id"});
                        boolean finished;
                        if (Build.VERSION.SDK_INT >= 26) {
                            finished = process.waitFor(25, TimeUnit.SECONDS);
                        } else {
                            process.waitFor();
                            finished = true;
                        }
                        if (finished && process.exitValue() == 0) {
                            BufferedReader reader = new BufferedReader(
                                    new InputStreamReader(process.getInputStream()));
                            String line = reader.readLine();
                            granted = line != null && line.contains("uid=0");
                        } else if (!finished) {
                            process.destroy();
                        }
                    } catch (Exception ignored) {
                        // No su binary or the root prompt was denied.
                    } finally {
                        if (process != null) {
                            try {
                                process.destroy();
                            } catch (RuntimeException ignored) {
                                // Nothing left to clean up.
                            }
                        }
                    }
                    final boolean result = granted;
                    activity.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            rootChecking = false;
                            if (result) {
                                rootGranted = true;
                                SharedPreferences prefs = activity.getSharedPreferences(
                                        "liujin_root", Context.MODE_PRIVATE);
                                prefs.edit().putBoolean("granted", true).apply();
                                L10n.makeText(activity, "已获得 Root 权限",
                                        Toast.LENGTH_LONG).show();
                            } else {
                                L10n.makeText(activity, "Root 申请未通过或设备未 Root",
                                        Toast.LENGTH_LONG).show();
                            }
                            refreshRequestRows();
                        }
                    });
                }
            }, "liujin-root-request").start();
        }
    }

    private void addDivider(LinearLayout parent) {
        View divider = new View(activity);
        divider.setBackgroundColor(0x33FFFFFF);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.7f)));
        p.leftMargin = dp(20);
        p.rightMargin = dp(20);
        parent.addView(divider, p);
    }

    private Row createPermissionRow(final PermissionManager.Spec spec) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(10), dp(12), dp(10));

        LinearLayout textColumn = new LinearLayout(activity);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        row.addView(textColumn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        OutlinedTextView status = outlinedText("未拥有权限", 11.5f, 0xFFFF7676, 1.1f);
        status.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusParams.bottomMargin = dp(4);
        textColumn.addView(status, statusParams);

        OutlinedTextView title = outlinedText(spec.title, 16.5f, Color.WHITE, 1.4f);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        textColumn.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        OutlinedTextView description = outlinedText(spec.description, 12f,
                Color.WHITE, 0.9f);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descParams.topMargin = dp(4);
        textColumn.addView(description, descParams);
        if (spec.needsGoogleServices) {
            OutlinedTextView googleHint = outlinedText("需要谷歌服务", 10.5f,
                    0xFFFFD27C, 0.9f);
            googleHint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            hintParams.topMargin = dp(4);
            textColumn.addView(googleHint, hintParams);
        }

        final PermissionSwitch toggle = new PermissionSwitch(activity);
        toggle.setChecked(false);
        toggle.setMotionEnabled(motionEnabled);
        LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        toggleParams.leftMargin = dp(10);
        row.addView(toggle, toggleParams);

        final Row holder = new Row(spec, toggle, status, row);
        rows.add(holder);
        toggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (updatingSwitches) {
                    return;
                }
                handleToggle(spec, toggle, isChecked);
            }
        });
        return holder;
    }

    private void toggleGroup(final Group group) {
        cancelGroupAnimator(group);
        final boolean expand = !group.expanded;
        group.expanded = expand;
        group.expandLabel.setText(expand ? "收起" : "展开");
        group.expandControl.setContentDescription(
                (expand ? "收起" : "展开") + group.title + "权限");
        if (!motionEnabled) {
            group.arrow.animate().cancel();
            group.arrow.setRotation(expand ? 180f : 0f);
            final LinearLayout children = group.children;
            final LinearLayout.LayoutParams childParams =
                    (LinearLayout.LayoutParams) children.getLayoutParams();
            children.animate().cancel();
            children.setAlpha(1f);
            children.setTranslationY(0f);
            childParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            children.setVisibility(expand ? View.VISIBLE : View.GONE);
            children.requestLayout();
            return;
        }
        group.arrow.animate().rotation(expand ? 180f : 0f)
                .setDuration(260L)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        final LinearLayout children = group.children;
        final LinearLayout.LayoutParams childParams =
                (LinearLayout.LayoutParams) children.getLayoutParams();
        final int targetHeight;
        final int startHeight;
        if (expand) {
            children.animate().cancel();
            children.setAlpha(0f);
            children.setTranslationY(-dp(4));
            childParams.height = 0;
            children.setVisibility(View.VISIBLE);
            children.requestLayout();
            int width = group.card.getWidth();
            if (width <= 0) {
                width = Math.max(0, getWidth() - getPaddingLeft() - getPaddingRight() - dp(32));
            }
            children.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            targetHeight = children.getMeasuredHeight();
            startHeight = 0;
            children.animate().alpha(1f).translationY(0f)
                    .setDuration(220L).setStartDelay(30L)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            children.animate().cancel();
            children.setAlpha(1f);
            children.setTranslationY(0f);
            startHeight = children.getHeight();
            targetHeight = 0;
        }
        if (startHeight == targetHeight) {
            if (expand) {
                childParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            } else {
                childParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                children.setVisibility(View.GONE);
            }
            children.requestLayout();
            return;
        }

        ValueAnimator animator = ValueAnimator.ofInt(startHeight, targetHeight);
        animator.setDuration(expand ? 280L : 220L);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                childParams.height = (Integer) animation.getAnimatedValue();
                children.requestLayout();
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                childParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                if (!expand) {
                    children.setVisibility(View.GONE);
                }
                children.requestLayout();
                group.animator = null;
            }
        });
        group.animator = animator;
        animator.start();
    }

    private void cancelGroupAnimator(Group group) {
        if (group.animator != null) {
            ValueAnimator animator = group.animator;
            group.animator = null;
            animator.removeAllListeners();
            animator.cancel();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (PrivilegeGuardService.anyEnabled(activity)) {
            PrivilegeGuardService.sync(activity);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        for (int i = 0; i < groups.size(); i++) {
            cancelGroupAnimator(groups.get(i));
        }
        if (bendFlipAnimator != null) {
            bendFlipAnimator.cancel();
            bendFlipAnimator = null;
        }
        bendFlipSway = 0f;
        unregisterShizukuListeners();
        super.onDetachedFromWindow();
    }

    private String groupTitle(String key) {
        if ("location".equals(key)) {
            return "定位";
        }
        if ("media".equals(key)) {
            return "照片、音频与文件";
        }
        if ("health".equals(key)) {
            return "运动与身体数据";
        }
        if ("nearby".equals(key)) {
            return "附近连接";
        }
        if ("reminders".equals(key)) {
            return "通知与提醒";
        }
        if ("window_settings".equals(key)) {
            return "悬浮窗与系统设置";
        }
        if ("device_mgmt".equals(key)) {
            return "设备与后台管理";
        }
        return "其他权限";
    }

    private String groupDescription(String key) {
        if ("location".equals(key)) {
            return "查看设备所在位置，包含三种定位权限";
        }
        if ("media".equals(key)) {
            return "读取图片、视频、音频和文件，包含相关系统权限";
        }
        if ("health".equals(key)) {
            return "识别身体活动，读取身体与后台传感器数据";
        }
        if ("nearby".equals(key)) {
            return "连接附近的蓝牙、Wi-Fi、UWB 与本地网络设备";
        }
        if ("reminders".equals(key)) {
            return "发送通知，设置精确闹钟与勿扰模式";
        }
        if ("window_settings".equals(key)) {
            return "显示悬浮窗，修改系统设置";
        }
        if ("device_mgmt".equals(key)) {
            return "管理文件、安装应用与后台运行";
        }
        return "其他相关权限";
    }

    private String groupKeyFor(String permission) {
        if (Manifest.permission.ACCESS_FINE_LOCATION.equals(permission)
                || Manifest.permission.ACCESS_COARSE_LOCATION.equals(permission)
                || Manifest.permission.ACCESS_BACKGROUND_LOCATION.equals(permission)) {
            return "location";
        }
        if (Manifest.permission.READ_EXTERNAL_STORAGE.equals(permission)
                || Manifest.permission.WRITE_EXTERNAL_STORAGE.equals(permission)
                || Manifest.permission.READ_MEDIA_IMAGES.equals(permission)
                || Manifest.permission.READ_MEDIA_VIDEO.equals(permission)
                || Manifest.permission.READ_MEDIA_AUDIO.equals(permission)
                || Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED.equals(permission)
                || Manifest.permission.ACCESS_MEDIA_LOCATION.equals(permission)) {
            return "media";
        }
        if (Manifest.permission.ACTIVITY_RECOGNITION.equals(permission)
                || Manifest.permission.BODY_SENSORS.equals(permission)
                || Manifest.permission.BODY_SENSORS_BACKGROUND.equals(permission)
                || "android.permission.health.READ_HEART_RATE".equals(permission)
                || "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
                .equals(permission)) {
            return "health";
        }
        if (Manifest.permission.BLUETOOTH_SCAN.equals(permission)
                || Manifest.permission.BLUETOOTH_CONNECT.equals(permission)
                || Manifest.permission.BLUETOOTH_ADVERTISE.equals(permission)
                || Manifest.permission.NEARBY_WIFI_DEVICES.equals(permission)
                || Manifest.permission.UWB_RANGING.equals(permission)
                || Manifest.permission.ACCESS_LOCAL_NETWORK.equals(permission)) {
            return "nearby";
        }
        if (Manifest.permission.POST_NOTIFICATIONS.equals(permission)
                || Manifest.permission.SCHEDULE_EXACT_ALARM.equals(permission)
                || Manifest.permission.ACCESS_NOTIFICATION_POLICY.equals(permission)) {
            return "reminders";
        }
        if (Manifest.permission.SYSTEM_ALERT_WINDOW.equals(permission)
                || Manifest.permission.WRITE_SETTINGS.equals(permission)) {
            return "window_settings";
        }
        if (Manifest.permission.PACKAGE_USAGE_STATS.equals(permission)
                || Manifest.permission.MANAGE_EXTERNAL_STORAGE.equals(permission)
                || Manifest.permission.REQUEST_INSTALL_PACKAGES.equals(permission)
                || Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS.equals(permission)) {
            return "device_mgmt";
        }
        return "other";
    }

    private void handleToggle(PermissionManager.Spec spec, PermissionSwitch toggle,
                              boolean wantsOn) {
        DiagLog.event("permission " + spec.name + " switch="
                + (wantsOn ? "on" : "off"));
        if (!wantsOn) {
            manager.setEnabled(spec, false);
            return;
        }
        if (PermissionManager.ADV_ASSOCIATED_START.equals(spec.name)) {
            if (!manager.isSystemGranted(spec)) {
                manager.bindAssociatedStart();
            }
            manager.setEnabled(spec, true);
            refresh();
            return;
        }
        if (manager.isSystemGranted(spec)) {
            manager.setEnabled(spec, true);
            return;
        }
        if (spec.kind == PermissionManager.KIND_RUNTIME) {
            manager.setEnabled(spec, false);
            int index = manager.specs().indexOf(spec);
            if (activity instanceof MainActivity) {
                ((MainActivity) activity).suppressDisclaimerForExternalFlow();
            }
            activity.requestPermissions(new String[]{spec.name}, REQUEST_BASE + index);
            return;
        }

        // Settings-based access cannot be turned on from here. Explain why,
        // put the switch immediately back to off, then take the user to the
        // exact system settings page so they can grant it deliberately.
        manager.setEnabled(spec, false);
        updatingSwitches = true;
        try {
            toggle.setChecked(false);
        } finally {
            updatingSwitches = false;
        }
        L10n.makeText(activity, "无法开启「" + spec.title + "」：需要权限",
                Toast.LENGTH_LONG).show();
        if (offerPrivilegedGrant(spec)) {
            return;
        }
        Intent intent = manager.specialSettingsIntent(spec);
        try {
            activity.startActivity(intent);
        } catch (RuntimeException first) {
            try {
                activity.startActivity(new Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + activity.getPackageName())));
            } catch (RuntimeException ignored) {
                // Toast above already explains that permission is required.
            }
        }
    }

    private View createModeSelector(List<String> labels, int defaultIndex,
                                    final int[] selected) {
        RadioGroup group = new RadioGroup(activity);
        group.setOrientation(RadioGroup.VERTICAL);
        group.setPadding(dp(20), dp(4), dp(20), 0);
        for (int i = 0; i < labels.size(); i++) {
            RadioButton button = new RadioButton(activity);
            button.setId(0x5200 + i);
            button.setText(labels.get(i));
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            button.setTextColor(0xE6FFFFFF);
            button.setPadding(dp(4), dp(8), dp(4), dp(8));
            button.setChecked(i == defaultIndex);
            group.addView(button);
        }
        group.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                selected[0] = checkedId - 0x5200;
            }
        });
        return group;
    }

    private View createCopyAdbView(final String code) {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setPadding(dp(24), 0, dp(24), dp(8));
        TextView copy = new TextView(activity);
        copy.setText("复制 ADB 代码");
        copy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        copy.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        copy.setTextColor(0xFF23190F);
        copy.setGravity(Gravity.CENTER);
        copy.setPadding(dp(18), dp(9), dp(18), dp(9));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFFD8B36A);
        background.setCornerRadius(dp(22));
        copy.setBackground(background);
        copy.setClickable(true);
        copy.setFocusable(true);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyAdbCode(code);
            }
        });
        wrap.addView(copy, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private void installLongPressCopy(AlertDialog dialog, final String code) {
        TextView message = dialog.findViewById(android.R.id.message);
        if (message == null) {
            return;
        }
        message.setTextIsSelectable(true);
        message.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                copyAdbCode(code);
                return true;
            }
        });
    }

    private void copyAdbCode(String code) {
        try {
            ClipboardManager clipboard =
                    (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) {
                L10n.makeText(activity, "复制失败：剪贴板不可用", Toast.LENGTH_SHORT).show();
                return;
            }
            clipboard.setPrimaryClip(ClipData.newPlainText("ADB 指令", code));
            L10n.makeText(activity, "ADB 代码已复制", Toast.LENGTH_SHORT).show();
        } catch (RuntimeException ignored) {
            L10n.makeText(activity, "复制失败", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Settings-page internet icon opens a language chooser using the same
     * glass background, spring/scale window animation and blur/dim transition
     * as the special-permission grant dialog.
     */
    void showInternetLanguageDialog() {
        final String[] codes = {"zh-CN", "en-US"};
        // Language names stay in their own language in both UI modes.
        final String[] labels = {"中文简体", "English"};
        SharedPreferences prefs = activity.getSharedPreferences(
                "liujin_settings", Context.MODE_PRIVATE);
        String current = prefs.getString("internet_language", "en-US");
        int defaultIndex = "en-US".equals(current) ? 1 : 0;
        final int[] selected = {defaultIndex};
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("语言切换")
                .setMessage("请选择语言：")
                .setView(createModeSelector(
                        java.util.Arrays.asList(labels), defaultIndex, selected))
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        int index = selected[0];
                        if (index < 0 || index >= codes.length) {
                            index = 0;
                        }
                        activity.getSharedPreferences(
                                        "liujin_settings", Context.MODE_PRIVATE)
                                .edit()
                                .putString("internet_language", codes[index])
                                .apply();
                        DiagLog.event("language=" + codes[index]);
                        L10n.setEnglish("en-US".equals(codes[index]));
                        PrivilegeGuardService.sync(activity);
                        L10n.makeText(activity,
                                "已选择：" + labels[index],
                                Toast.LENGTH_SHORT).show();
                        activity.recreate();
                    }
                })
                .create();
        styleAndShow(dialog);
    }

    private void styleAndShow(AlertDialog dialog) {
        DialogChrome.show(activity, dialog, new Runnable() {
            @Override
            public void run() {
                // Closing a permission popup must leave every switch in the
                // state the OS actually reports, never a pending on-position.
                refresh();
            }
        });
    }

    private void styleAndShowPlain(AlertDialog dialog) {
        final boolean dialogMotion = !Z8.dialogMotionDisabled(activity);
        try {
            Window window = dialog.getWindow();
            if (window != null) {
                window.setWindowAnimations(dialogMotion
                        ? R.style.LiujinDialogAnimation : 0);
            }
        } catch (RuntimeException ignored) {
            // Fall back to the platform dialog animation.
        }
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (dialogMotion) {
                    DepthBackdrop.hide(activity);
                } else {
                    DepthBackdrop.removeImmediately(activity);
                }
            }
        });
        DepthBackdrop.show(activity);
        if (!dialogMotion) {
            DepthBackdrop.setProgress(activity, 1f);
        }
        dialog.show();
        L10n.localizeWindow(dialog.getWindow());
    }

    private void openSystemPermissionSettings(PermissionManager.Spec spec) {
        Intent intent = null;
        if (spec != null && spec.kind != PermissionManager.KIND_RUNTIME) {
            try {
                intent = manager.specialSettingsIntent(spec);
            } catch (RuntimeException ignored) {
                intent = null;
            }
        }
        if (intent == null) {
            intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + activity.getPackageName()));
        }
        try {
            activity.startActivity(intent);
        } catch (RuntimeException first) {
            try {
                activity.startActivity(new Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + activity.getPackageName())));
            } catch (RuntimeException ignored) {
                L10n.makeText(activity, "无法打开系统权限设置页面",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showAdbRequestDialog(final PermissionManager.Spec spec) {
        queryShizukuState();
        final String code;
        final String message;
        if (spec == null) {
            String permissionPlaceholder = L10n.tr("<权限名>", "<permission>");
            String grantLine = "adb shell pm grant " + activity.getPackageName()
                    + " " + permissionPlaceholder;
            String appOpsLine = "adb shell appops set " + activity.getPackageName()
                    + " <OP> allow";
            code = "adb devices\n"
                    + "adb shell settings put global adb_enabled 1\n"
                    + "adb shell settings put global adb_wifi_enabled 1\n\n"
                    + grantLine + "\n"
                    + appOpsLine;
            message = L10n.tr("在电脑命令行执行以下 ADB 指令请求 ADB 权限：\n\n",
                            "Run the following ADB commands on a computer to request ADB permission:\n\n")
                    + "adb devices\n"
                    + "adb shell settings put global adb_enabled 1\n"
                    + "adb shell settings put global adb_wifi_enabled 1\n\n"
                    + L10n.tr("也可用 ADB 为单个权限授权：\n",
                            "You can also grant a single permission with ADB:\n")
                    + grantLine + "\n"
                    + appOpsLine;
        } else {
            String command = PrivilegedGrant.adbCommandFor(activity, spec);
            code = command == null ? "" : command;
            message = L10n.tr("在电脑命令行执行以下 ADB 指令为「",
                            "Run the following ADB command on a computer to grant \"")
                    + L10n.t(spec.title)
                    + L10n.tr("」授权：\n\n", "\":\n\n")
                    + (code.length() == 0
                            ? L10n.tr("该权限没有对应的 ADB shell 指令。",
                                    "This permission has no matching ADB shell command.")
                            : code);
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle("请求 ADB 权限 · 指令代码")
                .setMessage(message)
                .setNegativeButton("取消", null);
        if (code.length() > 0) {
            builder.setView(createCopyAdbView(code));
        }
        final boolean shizuku = shizukuBinderReady && shizukuPermissionGranted;
        if (shizuku) {
            builder.setPositiveButton("使用 Shizuku 模式开启 ADB",
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            attemptEnableAdb("Shizuku");
                        }
                    });
        } else if (rootGranted) {
            builder.setPositiveButton("使用 Root 模式开启 ADB",
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            attemptEnableAdb("Root");
                        }
                    });
        } else {
            builder.setPositiveButton("使用 Shizuku/Root 模式开启 ADB",
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            if (unrestricted()) {
                                showNoPermission("Shizuku/Root");
                            } else {
                                L10n.makeText(activity, "没有可用的 Shizuku 或 Root 权限",
                                        Toast.LENGTH_LONG).show();
                            }
                        }
                    });
        }
        if (shizuku && rootGranted) {
            builder.setNeutralButton("使用 Root 模式开启 ADB",
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            attemptEnableAdb("Root");
                        }
                    });
        }
        AlertDialog dialog = builder.create();
        styleAndShow(dialog);
        if (code.length() > 0) {
            // Long-press copies only executable ADB lines, never the
            // explanatory Chinese text surrounding them.
            installLongPressCopy(dialog, code);
        }
    }

    private void attemptEnableAdb(final String source) {
        L10n.makeText(activity, "正在用 " + source + " 模式开启 ADB…",
                Toast.LENGTH_SHORT).show();
        final Context appContext = activity.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                PrivilegedGrant.setAdbEnabled(appContext, source);
                boolean enabled = false;
                try {
                    enabled = Settings.Global.getInt(appContext.getContentResolver(),
                            Settings.Global.ADB_ENABLED, 0) == 1;
                } catch (RuntimeException ignored) {
                    enabled = false;
                }
                final boolean success = enabled;
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refreshRequestRows();
                        L10n.makeText(activity,
                                success ? "ADB 权限开启成功" : "ADB 权限开启失败",
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }, "liujin-enable-adb").start();
    }

    private void requestShizukuPermission() {
        queryShizukuState();
        if (shizukuPermissionGranted) {
            L10n.makeText(activity, "Shizuku 已经启动，权限已获得",
                    Toast.LENGTH_LONG).show();
            refreshRequestRows();
            return;
        }
        try {
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                L10n.makeText(activity,
                        "Shizuku 权限已被拒绝，请在 Shevery / Shizuku 的授权管理中开启",
                        Toast.LENGTH_LONG).show();
                openShizukuManager();
                return;
            }
            if (activity instanceof MainActivity) {
                ((MainActivity) activity).suppressDisclaimerForExternalFlow();
            }
            Shizuku.requestPermission(SHEVERY_PERMISSION_REQUEST);
        } catch (Throwable ignored) {
            L10n.makeText(activity, "无法发起 Shizuku / Shevery 权限申请",
                    Toast.LENGTH_LONG).show();
            openShizukuManager();
        }
    }

    private void attemptLocalAdbActivation() {
        if (shizukuStarting) {
            return;
        }
        // On Android 17 discovery of the wireless-debugging port needs the
        // local-network permission. Ask for it before verifying the embedded
        // shell so the system never shows its NSD device picker instead.
        if (Build.VERSION.SDK_INT >= 37 && activity.checkSelfPermission(
                Manifest.permission.ACCESS_LOCAL_NETWORK)
                != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{
                    Manifest.permission.ACCESS_LOCAL_NETWORK},
                    ACTIVATE_LOCAL_NETWORK_REQUEST);
            return;
        }
        shizukuStarting = true;
        refreshRequestRows();
        L10n.makeText(activity, "正在验证内置 Shizuku 权限…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ready = false;
                try {
                    ready = WirelessAdb.verifyLocalShell(activity);
                } catch (Throwable ignored) {
                    ready = false;
                }
                final boolean success = ready;
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        shizukuStarting = false;
                        if (activity.isFinishing()) {
                            return;
                        }
                        queryShizukuState();
                        refreshRequestRows();
                        if (success && localAdbReady) {
                            L10n.makeText(activity,
                                    "内置 Shizuku 权限已就绪，无需 Shevery 或 Shizuku",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            L10n.makeText(activity,
                                    "内置 Shizuku 尚未就绪，请确认无线调试保持开启并已配对",
                                    Toast.LENGTH_LONG).show();
                            showShizukuActivationChoiceDialog();
                        }
                     }
                });
            }
        }, "liujin-local-adb-verify").start();
    }

    private void showShizukuActivationChoiceDialog() {
        if (activity.isFinishing()) {
            return;
        }
        boolean externalManager = isPackageInstalled("com.hamondev.shevery")
                || isPackageInstalled("moe.shizuku.privileged.api");
        String zh = "未检测到正在运行的外部 Shizuku / Shevery。\n\n独立激活配对：无需电脑，也无需安装或打开 Shevery、Shizuku 等其他软件。按本应用引导打开系统无线调试，在通知栏输入 6 位配对码，即可启用本应用内置的 ADB 高权限能力。";
        String en = "No running external Shizuku / Shevery service was detected.\n\nIndependent pairing: no computer and no Shevery, Shizuku or other app is required. Follow this app's guide to open system Wireless debugging and enter the 6-digit pairing code in the notification to enable this app's built-in Shizuku high-privilege capability.";
        if (externalManager) {
            zh += "\n\n通过其他软件：打开已安装的 Shevery / Shizuku，启动服务后返回本页再点「申请」。";
            en += "\n\nThrough another app: open the installed Shevery / Shizuku, start its service, then return and tap Request.";
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle("激活 Shizuku / 内置 Shizuku")
                .setMessage(L10n.tr(
                        zh, en))
                .setPositiveButton("独立激活配对", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        showIndependentPairingGuide();
                    }
                })
                .setNegativeButton("取消", null);
        if (externalManager) {
            builder.setNeutralButton("通过其他软件", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        L10n.makeText(activity,
                                "请在 Shevery / Shizuku 中启动服务，完成后返回本页再点「申请」",
                                Toast.LENGTH_LONG).show();
                        openShizukuManager();
                    }
                });
        }
        AlertDialog dialog = builder.create();
        styleAndShow(dialog);
    }

    private void showIndependentPairingGuide() {
        if (activity.isFinishing()) {
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("独立激活配对")
                .setMessage(L10n.tr(
                        "全程不需要电脑，也不需要安装或打开 Shevery、Shizuku 等其他软件。\n\n1. 在系统页面打开「无线调试」开关。\n2. 点击「使用配对码配对设备」，系统会显示 6 位配对码。\n3. 从屏幕顶部下拉通知栏，找到「输入无线调试配对码」。若多条通知折叠在一起，先点通知左侧的数字展开，再点「输入配对码」填入这 6 位数字。\n4. 配对成功后软件会自动启用内置 Shizuku 高权限能力。点击完成通知返回本页，再点一次「申请」即可验证并使用。",
                        "No computer and no installation or opening of Shevery, Shizuku or other apps is required.\n\n1. Turn on Wireless debugging on the system page.\n2. Tap Pair device with pairing code; the system shows a 6-digit code.\n3. Pull down the notification shade and find Enter wireless debugging pairing code. If notifications are grouped, tap the number on the left to expand, then tap Enter pairing code and type the 6 digits.\n4. After pairing this app enables its built-in Shizuku high-privilege capability. Tap the result notification to return here, then tap Request again to verify and use it."))
                .setPositiveButton("打开无线调试", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        beginIndependentPairing();
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        styleAndShow(dialog);
    }

    private void beginIndependentPairing() {
        boolean needNotifications = Build.VERSION.SDK_INT >= 33
                && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED;
        boolean needLocalNetwork = Build.VERSION.SDK_INT >= 37
                && activity.checkSelfPermission(
                Manifest.permission.ACCESS_LOCAL_NETWORK)
                != PackageManager.PERMISSION_GRANTED;
        if (needNotifications || needLocalNetwork) {
            List<String> missing = new ArrayList<>();
            if (needNotifications) {
                missing.add(Manifest.permission.POST_NOTIFICATIONS);
            }
            if (needLocalNetwork) {
                missing.add(Manifest.permission.ACCESS_LOCAL_NETWORK);
            }
            if (activity instanceof MainActivity) {
                ((MainActivity) activity).suppressDisclaimerForExternalFlow();
            }
            activity.requestPermissions(missing.toArray(new String[0]),
                    needLocalNetwork ? PAIR_LOCAL_NETWORK_REQUEST
                            : PAIR_NOTIFY_REQUEST);
            return;
        }
        startIndependentPairingFlow();
    }

    private void startIndependentPairingFlow() {
        NotificationManager manager = (NotificationManager) activity.getSystemService(
                Context.NOTIFICATION_SERVICE);
        boolean canShowNotification = manager == null || manager.areNotificationsEnabled();
        if (!canShowNotification) {
            WirelessAdb.setPendingManualPairing(activity, true);
        }
        ShizukuPairingService.start(activity);
        if (activity instanceof MainActivity) {
            ((MainActivity) activity).openWirelessDebuggingSettings();
        }
        L10n.makeText(activity,
                canShowNotification
                        ? "已开始配对：在系统页点「使用配对码配对设备」，然后下拉通知栏输入 6 位配对码"
                        : "请点「使用配对码配对设备」并记下 6 位配对码，返回本页后输入",
                Toast.LENGTH_LONG).show();
    }

    private void showManualPairingCodeDialog() {
        if (activity.isFinishing()) {
            return;
        }
        final EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        input.setHint("6 位数字");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(0xFF9E9E9E);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        input.setGravity(Gravity.CENTER);
        LinearLayout box = new LinearLayout(activity);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("输入无线调试配对码")
                .setMessage("请在系统「使用配对码配对设备」页面查看 6 位配对码，然后输入：")
                .setView(box)
                .setPositiveButton("开始配对", null)
                .setNegativeButton("取消", null)
                .setNeutralButton("重新打开无线调试", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        ShizukuPairingService.start(activity);
                        if (activity instanceof MainActivity) {
                            ((MainActivity) activity).openWirelessDebuggingSettings();
                        }
                    }
                })
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                String code = digitsOnly(input.getText().toString());
                                if (code.length() != 6) {
                                    input.setError("请输入 6 位数字配对码");
                                    return;
                                }
                                dialog.dismiss();
                                sendManualPairingCode(code);
                            }
                        });
            }
        });
        styleAndShow(dialog);
    }

    private void sendManualPairingCode(String code) {
        AppRuntime.activate(activity);
        Intent reply = new Intent(activity, ShizukuPairingService.class)
                .setAction(ShizukuPairingService.ACTION_REPLY)
                .putExtra(ShizukuPairingService.EXTRA_CODE, code);
        if (Build.VERSION.SDK_INT >= 26) {
            activity.startForegroundService(reply);
        } else {
            activity.startService(reply);
        }
        L10n.makeText(activity, "正在配对…", Toast.LENGTH_SHORT).show();
    }

    private static String digitsOnly(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') {
                out.append(c);
            }
        }
        return out.toString();
    }

    private boolean offerEnableShizukuViaSpecial() {
        queryShizukuState();
        final boolean bypass = unrestricted();
        final java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        final java.util.ArrayList<String> sources = new java.util.ArrayList<>();
        if (isAdbEnabled()) {
            labels.add("ADB（已拥有 · 查看指令）");
            sources.add("ADB");
        } else if (bypass) {
            labels.add("ADB（未拥有）");
            sources.add("ADB");
        }
        if (rootGranted) {
            labels.add("Root（已拥有）");
            sources.add("Root");
        } else if (bypass) {
            labels.add("Root（未拥有）");
            sources.add("Root");
        }
        if (labels.isEmpty()) {
            return false;
        }
        int defaultIndex = 0;
        if (bypass) {
            for (int i = 0; i < sources.size(); i++) {
                if (modeAvailable(sources.get(i))) {
                    defaultIndex = i;
                    break;
                }
            }
        }
        final int[] selected = {defaultIndex};
        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("使用特殊权限开启 Shizuku")
                .setMessage(L10n.tr("选择用于启动或配对 Shizuku 的方式：",
                        "Choose how to start or pair Shizuku:"))
                .setView(createModeSelector(labels, defaultIndex, selected))
                .setPositiveButton("使用所选模式开启 Shizuku", null)
                .setNegativeButton("取消", null)
                .setNeutralButton("跳转系统权限设置",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                openSystemPermissionSettings(null);
                            }
                        })
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                String chosen = sources.get(selected[0]);
                                dialog.dismiss();
                                if ("ADB".equals(chosen)) {
                                    if (modeAvailable("ADB")) {
                                        showShizukuAdbCommandDialog();
                                    } else {
                                        showNoPermission("ADB");
                                    }
                                } else if (modeAvailable("Root")) {
                                    attemptEnableShizukuViaRoot();
                                } else {
                                    showNoPermission("Root");
                                }
                            }
                        });
            }
        });
        styleAndShow(dialog);
        return true;
    }

    private void showShizukuAdbCommandDialog() {
        String first = "adb shell sh /storage/emulated/0/Android/data/"
                + "com.hamondev.shevery/start.sh";
        String second = "adb shell sh /storage/emulated/0/Android/data/"
                + "com.hamondev.shevery/files/start.sh";
        String code = first + "\n" + second;
        String message = L10n.tr("在电脑命令行执行（路径以 Shevery 实际版本为准）：\n\n",
                        "Run these commands on a computer (paths may vary by Shevery version):\n\n")
                + first + "\n\n"
                + L10n.tr("如果提示文件不存在，可尝试：\n",
                        "If the file is not found, try:\n")
                + second + "\n\n"
                + L10n.tr("启动 Shevery 服务后回到本页点「申请」。",
                        "After starting Shevery, return here and tap \"Request\".");
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("使用 ADB 模式开启 Shizuku")
                .setMessage(message)
                .setView(createCopyAdbView(code))
                .setNegativeButton("取消", null)
                .setPositiveButton("我知道了", null)
                .setNeutralButton("跳转系统权限设置",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                openSystemPermissionSettings(null);
                            }
                        })
                .create();
        styleAndShow(dialog);
        installLongPressCopy(dialog, code);
    }

    private void attemptEnableShizukuViaRoot() {
        L10n.makeText(activity, "正在用 Root 模式开启 Shizuku…",
                Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String command = "for f in "
                        + "/sdcard/Android/data/com.hamondev.shevery/start.sh "
                        + "/sdcard/Android/data/com.hamondev.shevery/files/start.sh "
                        + "/storage/emulated/0/Android/data/com.hamondev.shevery/start.sh "
                        + "/storage/emulated/0/Android/data/com.hamondev.shevery/files/start.sh; "
                        + "do if [ -f \"$f\" ]; then sh \"$f\"; exit $?; fi; done; exit 1";
                PrivilegedGrant.runRoot(command);
                try {
                    Thread.sleep(1000L);
                } catch (InterruptedException ignored) {
                    // Continue with the readiness check.
                }
                boolean ready = false;
                try {
                    ready = Shizuku.pingBinder();
                } catch (Throwable ignored) {
                    ready = false;
                }
                final boolean success = ready;
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refreshRequestRows();
                        L10n.makeText(activity,
                                success ? "Shizuku 服务已启动，请点申请授权"
                                        : "Shizuku 开启失败",
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }, "liujin-enable-shizuku-root").start();
    }

    private boolean offerPrivilegedGrant(final PermissionManager.Spec spec) {
        if (spec == null) {
            return false;
        }
        queryShizukuState();
        final boolean bypass = unrestricted();
        final java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        final java.util.ArrayList<String> sources = new java.util.ArrayList<>();
        if (shizukuBinderReady && shizukuPermissionGranted) {
            labels.add("Shizuku（已拥有）");
            sources.add("Shizuku");
        } else if (bypass) {
            labels.add("Shizuku（未拥有）");
            sources.add("Shizuku");
        }
        if (isAdbEnabled()) {
            labels.add("ADB（已拥有 · 查看指令）");
            sources.add("ADB");
        } else if (bypass) {
            labels.add("ADB（未拥有）");
            sources.add("ADB");
        }
        if (rootGranted) {
            labels.add("Root（已拥有）");
            sources.add("Root");
        } else if (bypass) {
            labels.add("Root（未拥有）");
            sources.add("Root");
        }
        if (labels.isEmpty()) {
            return false;
        }
        if (PrivilegedGrant.commandFor(activity, spec) == null) {
            return false;
        }
        int defaultIndex = 0;
        if (bypass) {
            for (int i = 0; i < sources.size(); i++) {
                if (modeAvailable(sources.get(i))) {
                    defaultIndex = i;
                    break;
                }
            }
        } else {
            for (int i = 0; i < sources.size(); i++) {
                if (!"ADB".equals(sources.get(i))) {
                    defaultIndex = i;
                    break;
                }
            }
        }
        StringBuilder modes = new StringBuilder();
        for (int i = 0; i < labels.size(); i++) {
            if (i > 0) {
                modes.append(L10n.tr("、", ", "));
            }
            modes.append(sources.get(i));
        }
        try {
            final int[] selected = {defaultIndex};
            final AlertDialog dialog = new AlertDialog.Builder(activity)
                    .setTitle("使用特殊权限开启")
                    .setMessage(L10n.tr(bypass ? "全部权限模式（使用时检测）："
                                    : "已拥有的权限模式：",
                                    bypass ? "All permission modes (checked when used): "
                                            : "Available permission modes: ") + modes
                            + "\n\n" + L10n.tr("「", "\"")
                            + L10n.t(spec.title)
                            + L10n.tr(bypass ? "」申请失败，请选择要尝试使用的模式："
                                            : "」申请失败，请选择用于开启的已拥有模式：",
                                    bypass ? "\" failed. Choose a mode to try:"
                                            : "\" failed. Choose an available mode to grant it:"))
                    .setView(createModeSelector(labels, defaultIndex, selected))
                    .setPositiveButton("使用所选模式开启", null)
                    .setNegativeButton("取消", null)
                    .setNeutralButton("跳转系统权限设置",
                            new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    openSystemPermissionSettings(spec);
                                }
                            })
                    .create();
            dialog.setOnShowListener(new DialogInterface.OnShowListener() {
                @Override
                public void onShow(DialogInterface d) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                            .setOnClickListener(new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    String chosen = sources.get(selected[0]);
                                    dialog.dismiss();
                                    if ("ADB".equals(chosen)) {
                                        if (modeAvailable("ADB")) {
                                            showAdbRequestDialog(spec);
                                        } else {
                                            showNoPermission("ADB");
                                        }
                                    } else if (modeAvailable(chosen)) {
                                        attemptPrivilegedGrant(spec, chosen);
                                    } else {
                                        showNoPermission(chosen);
                                    }
                                }
                            });
                }
            });
            styleAndShow(dialog);
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private void attemptPrivilegedGrant(final PermissionManager.Spec spec,
                                        final String source) {
        if ("ADB".equals(source)) {
            // ADB debugging being enabled is not an API that grants this app
            // a shell. Do not silently borrow Shizuku or Root for ADB mode.
            showAdbRequestDialog(spec);
            return;
        }
        L10n.makeText(activity, "正在用" + source + "权限开启「"
                + spec.title + "」…", Toast.LENGTH_SHORT).show();
        final Context appContext = activity.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                PrivilegedGrant.grant(appContext, spec, source);
                PermissionManager backgroundManager = new PermissionManager(appContext);
                final boolean granted = backgroundManager.isSystemGranted(spec);
                if (granted) {
                    backgroundManager.setEnabled(spec, true);
                    backgroundManager.setGrantSource(spec, source);
                }
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refresh();
                        L10n.makeText(activity,
                                granted ? "「" + spec.title + "」开启成功"
                                        : "「" + spec.title + "」开启失败",
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }, "liujin-privileged-grant").start();
    }
}
