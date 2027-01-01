package com.liujin.remote;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/**
 * Scrollable execution page. The two cards sit at the lower-left, aligned to
 * the home profile card. Scrolling uses the same bottom-curl idea as the
 * permission page, but with a much smaller bend angle, no horizontal sway,
 * and a fade confined below the cards so labels and controls stay readable
 * and retain their normal touch targets even inside the curved band.
 */
public final class TerminalPanel extends ScrollView {
    private static final int BEND_COLS = 24;
    private static final int BEND_ROWS = 24;
    private static final float BEND_BAND_DP = 208f;
    private static final float THETA_MAX = 0.66f;
    private static final float CAMERA_DP = 360f;
    private static final float TOP_FADE_DP = 72f;
    private static final float PORTRAIT_SCROLL_DP = 132f;
    private static final float LANDSCAPE_SCROLL_DP = 72f;
    private static final long MESH_SETTLE_MS = 160L;

    private final Paint bendPaint =
            new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Bitmap bottomRollMask;
    private Bitmap topRollMask;
    private Bitmap surfaceBitmap;
    private Canvas surfaceCanvas;
    private float[] surfaceMesh;
    private int surfaceMeshRows;
    private boolean motionEnabled = true;
    private View bottomCardAnchor;
    private LinearLayout cardStack;
    private LinearLayout cardContent;
    private View moreGap;
    private LinearLayout moreStack;
    private float bottomFadeHeight;
    private int lastTopPadding = -1;
    private int lastBottomPadding = -1;
    private long lastScrollAt;
    private boolean meshActive;
    private boolean fingerDown;
    private boolean dragScrollActive;

    private final Runnable geometryRunnable = new Runnable() {
        @Override
        public void run() {
            updateGeometry();
        }
    };

    private final Runnable settleMeshRunnable = new Runnable() {
        @Override
        public void run() {
            if (meshActive) {
                invalidate();
            }
        }
    };

    private final View.OnLayoutChangeListener anchorLayoutListener =
            new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right,
                                           int bottom, int oldLeft, int oldTop,
                                           int oldRight, int oldBottom) {
                    post(geometryRunnable);
                }
            };

    public TerminalPanel(Context context, AttributeSet attrs) {
        super(context, attrs);
        setVerticalScrollBarEnabled(false);
        setOverScrollMode(View.OVER_SCROLL_NEVER);
        setNestedScrollingEnabled(true);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        cardStack = (LinearLayout) findViewById(R.id.terminalCardStack);
        moreGap = findViewById(R.id.terminalMoreGap);
        moreStack = (LinearLayout) findViewById(R.id.terminalMoreStack);
        View content = findViewById(R.id.terminalContent);
        if (content instanceof LinearLayout) {
            cardContent = (LinearLayout) content;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        requestApplyInsets();
        post(geometryRunnable);
    }

    /** Aligns the card stack with the home profile card's left and bottom. */
    void setBottomCardAnchor(View anchor) {
        if (bottomCardAnchor == anchor) {
            return;
        }
        if (bottomCardAnchor != null) {
            bottomCardAnchor.removeOnLayoutChangeListener(anchorLayoutListener);
        }
        bottomCardAnchor = anchor;
        if (anchor != null) {
            anchor.addOnLayoutChangeListener(anchorLayoutListener);
        }
        post(geometryRunnable);
    }

    void setMotionEnabled(boolean enabled) {
        if (motionEnabled != enabled) {
            motionEnabled = enabled;
            meshActive = false;
            invalidate();
        }
    }

    /** Resets the page to its resting position when it becomes visible. */
    void resetForDisplay() {
        scrollTo(0, 0);
        updateGeometry();
        post(geometryRunnable);
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        post(geometryRunnable);
        return super.onApplyWindowInsets(insets);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        post(geometryRunnable);
    }

    @Override
    protected void onScrollChanged(int left, int top, int oldLeft, int oldTop) {
        super.onScrollChanged(left, top, oldLeft, oldTop);
        if (fingerDown) {
            dragScrollActive = true;
        }
        lastScrollAt = SystemClock.uptimeMillis();
        removeCallbacks(settleMeshRunnable);
        postDelayed(settleMeshRunnable, MESH_SETTLE_MS + 16L);
        updateMoreStackReveal();
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            fingerDown = true;
            dragScrollActive = false;
        }
        boolean handled = super.onTouchEvent(event);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean wasDragging = dragScrollActive;
            fingerDown = false;
            dragScrollActive = false;
            if (wasDragging) {
                lastScrollAt = SystemClock.uptimeMillis();
                removeCallbacks(settleMeshRunnable);
                postDelayed(settleMeshRunnable, MESH_SETTLE_MS + 16L);
                invalidate();
            }
        }
        return handled;
    }

    /**
     * Content is viewport + a small scroll range tall. Its top padding keeps
     * the cards at the anchor's bottom at rest; its bottom padding lets the
     * cards be pulled above the gentle curl band.
     */
    private void updateGeometry() {
        if (bottomCardAnchor == null || cardStack == null || cardContent == null
                || moreGap == null || moreStack == null) {
            return;
        }
        int height = getHeight();
        if (height <= 0 || bottomCardAnchor.getWidth() <= 0) {
            return;
        }
        int[] anchorLocation = new int[2];
        int[] panelLocation = new int[2];
        layoutPositionInRoot(bottomCardAnchor, anchorLocation);
        layoutPositionInRoot(this, panelLocation);

        int anchorWidth = bottomCardAnchor.getWidth();
        int anchorLeft = Math.max(0, anchorLocation[0] - panelLocation[0]);
        int anchorBottom = anchorLocation[1] + bottomCardAnchor.getHeight()
                - panelLocation[1];
        anchorBottom = Math.max(0, Math.min(height, anchorBottom));

        int stackHeight = cardStack.getHeight();
        if (stackHeight <= 0) {
            stackHeight = Math.round(
                    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 384f,
                            getResources().getDisplayMetrics()));
        }
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        int topPadding = Math.max(0, anchorBottom - stackHeight);
        int topSafeArea = dp(10);
        WindowInsets rootInsets = getRootWindowInsets();
        if (rootInsets != null) {
            topSafeArea += rootInsets.getInsets(WindowInsets.Type.statusBars()).top;
        }
        boolean hasMoreCards = moreStack.getChildCount() > 0;
        int preferredRange = hasMoreCards
                ? dp(landscape ? LANDSCAPE_SCROLL_DP : PORTRAIT_SCROLL_DP) : 0;
        int scrollRange = hasMoreCards
                ? Math.max(0, Math.min(preferredRange, topPadding - topSafeArea)) : 0;
        // The default three cards stay at their usual bottom-left position.
        // Extra cards start immediately below them (normal card gap), but the
        // extra stack is hidden until an upward swipe and fades in as it clears
        // the navigation area.
        int bottomClearance = Math.max(0, height - anchorBottom);
        int bottomPadding = hasMoreCards ? bottomClearance + scrollRange : 0;
        bottomFadeHeight = bottomClearance;
        updateMoreStackReveal();

        if (topPadding != lastTopPadding || bottomPadding != lastBottomPadding) {
            lastTopPadding = topPadding;
            lastBottomPadding = bottomPadding;
            cardContent.setPadding(0, topPadding, 0, bottomPadding);
        }
        LinearLayout.LayoutParams params =
                (LinearLayout.LayoutParams) cardStack.getLayoutParams();
        if (params.width != anchorWidth || params.leftMargin != anchorLeft) {
            params.width = anchorWidth;
            params.leftMargin = anchorLeft;
            cardStack.setLayoutParams(params);
        }
        LinearLayout.LayoutParams moreParams =
                (LinearLayout.LayoutParams) moreStack.getLayoutParams();
        if (moreParams.width != anchorWidth || moreParams.leftMargin != anchorLeft) {
            moreParams.width = anchorWidth;
            moreParams.leftMargin = anchorLeft;
            moreStack.setLayoutParams(moreParams);
        }
        ViewGroup.LayoutParams gapParams = moreGap.getLayoutParams();
        if (gapParams.height != 0) {
            gapParams.height = 0;
            moreGap.setLayoutParams(gapParams);
        }
        invalidate();
    }

    /** Reveals extra cards only when the upward swipe clears the dock area. */
    private void updateMoreStackReveal() {
        if (moreStack == null) {
            return;
        }
        if (moreStack.getChildCount() == 0) {
            moreStack.setVisibility(View.VISIBLE);
            moreStack.setAlpha(1f);
            return;
        }
        float clearance = Math.max(1f, bottomFadeHeight);
        float fraction = Math.max(0f, Math.min(1f, getScrollY() / clearance));
        float alpha = Math.max(0f, Math.min(1f, (fraction - 0.30f) / 0.70f));
        moreStack.setAlpha(alpha);
        moreStack.setVisibility(alpha <= 0.001f ? View.INVISIBLE : View.VISIBLE);
    }

    /**
     * Layout position in the content root, intentionally excluding
     * translationX/Y from page entrance/exit animations. getLocationInWindow
     * includes the current translation of the home header, which used to make
     * the terminal cards follow that temporary offset and then jump when the
     * header animation was reset at the end of the page transition.
     */
    private static void layoutPositionInRoot(View view, int[] out) {
        int x = 0;
        int y = 0;
        View current = view;
        while (current != null) {
            x += current.getLeft();
            y += current.getTop();
            android.view.ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
        out[0] = x;
        out[1] = y;
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        // Keep the gentle bottom curl as a persistent part of the page. The
        // band used to be drawn only while dragging, so the Pairing card sat
        // flat at rest and snapped between two different drawing paths as
        // soon as a scroll started or settled. With the mesh always active
        // while motion is enabled, a card stays curved while it is inside the
        // band and its shape changes continuously as it scrolls through it.
        boolean useMesh = motionEnabled;
        meshActive = useMesh;
        if (!useMesh) {
            super.dispatchDraw(canvas);
            return;
        }
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            super.dispatchDraw(canvas);
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        float fade = BEND_BAND_DP * density;
        if (width > height) {
            fade = Math.min(fade, height * 0.42f);
        } else {
            fade = Math.min(fade, height * 0.36f);
        }
        float bandHeight = Math.max(1f, fade);
        float topFade = Math.min(TOP_FADE_DP * density, height * 0.22f);

        float viewportTop = getScrollY();
        float viewportBottom = viewportTop + height;
        int save = canvas.saveLayer(0f, viewportTop, width, viewportBottom, null);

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

        if (viewportTop > 0f && topFade > 0f) {
            Paint topPaint = new Paint(Paint.ANTI_ALIAS_FLAG
                    | Paint.FILTER_BITMAP_FLAG);
            topPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
            canvas.drawBitmap(getRollMask(true), new Rect(0, 0, 512, 512),
                    new android.graphics.RectF(0f, viewportTop,
                            width, viewportTop + topFade), topPaint);
        }
        if (bottomFadeHeight > 0f) {
            Paint bottomPaint = new Paint(Paint.ANTI_ALIAS_FLAG
                    | Paint.FILTER_BITMAP_FLAG);
            bottomPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
            canvas.drawBitmap(getRollMask(false), new Rect(0, 0, 512, 512),
                    new android.graphics.RectF(0f, viewportBottom - bottomFadeHeight,
                            width, viewportBottom), bottomPaint);
        }
        canvas.restoreToCount(save);
    }

    @Override
    public void onDescendantInvalidated(View child, View target) {
        super.onDescendantInvalidated(child, target);
        if (meshActive) {
            invalidate();
        }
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
     * Much gentler version of the permission page mesh: the same continuous
     * bottom band, but a small theta and a farther camera. The content remains
     * nearly flat while still showing a slight inward bend at the bottom.
     */
    private void buildSurfaceMesh(int width, int height, float bandHeight,
                                  float density) {
        float rowHeight = Math.max(1f, bandHeight / (float) BEND_ROWS);
        int rows = Math.max(BEND_ROWS,
                (int) Math.ceil(height / (double) rowHeight));
        int vertexCount = (BEND_COLS + 1) * (rows + 1) * 2;
        if (surfaceMesh == null || surfaceMesh.length != vertexCount) {
            surfaceMesh = new float[vertexCount];
        }
        surfaceMeshRows = rows;
        float camera = CAMERA_DP * density;
        float centerX = width * 0.5f;
        float bandTop = height - bandHeight;
        int p = 0;
        for (int j = 0; j <= rows; j++) {
            float sourceY = j / (float) rows * height;
            float projectedY = sourceY;
            float perspective = 1f;
            if (sourceY > bandTop) {
                float s = Math.min(1f, (sourceY - bandTop) / bandHeight);
                float theta = THETA_MAX * s;
                float depth = bandHeight * (1f - (float) Math.cos(theta))
                        / THETA_MAX;
                projectedY = bandTop
                        + bandHeight * (float) Math.sin(theta) / THETA_MAX;
                perspective = camera / (camera + depth);
            }
            for (int i = 0; i <= BEND_COLS; i++) {
                float sourceX = i / (float) BEND_COLS * width;
                surfaceMesh[p++] = centerX
                        + (sourceX - centerX) * perspective;
                surfaceMesh[p++] = projectedY;
            }
        }
    }

    /** Curved alpha falloff reused from the permission page roll mask. */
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
                float curve = 1.1f * (1f - u * u);
                float t = Math.min(1f, fromEdge * (1f + curve));
                float visibility = t <= 0f ? 0f
                        : (t >= 1f ? 1f : (float) Math.pow(t, 1.5f));
                int alpha = Math.round((1f - visibility) * 255f);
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

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                value, getResources().getDisplayMetrics()));
    }
}
