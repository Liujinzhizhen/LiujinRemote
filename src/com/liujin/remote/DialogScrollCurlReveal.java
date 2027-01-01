package com.liujin.remote;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;

/**
 * Dialog entrance using the same fixed bottom curl band as the permission
 * management page. The band is anchored at the bottom of the viewport (not at
 * the bottom of the card): the captured dialog rises from behind the bottom
 * border and passes through a 24x24 circular-projection band (thetaMax 1.5,
 * camera 320dp) with the same curved alpha fade as PermissionPanel. Content
 * above the band is drawn flat; content inside it is compressed, narrowed and
 * faded; after it leaves the band it is completely straight. The band is
 * therefore a true viewport curl exactly like scrolling the permission list.
 *
 * The dialog itself is still the real AlertDialog; it is kept invisible only
 * while the capture plays and is restored at the end of one continuous motion.
 */
final class DialogScrollCurlReveal {
    private static final int COLS = 24;
    private static final int ROWS = 24;
    private static final long MOTION_MS = 520L;
    private static final float SPRING_DAMPING = 0.82f;
    private static final float SPRING_OMEGA = 7.5f;
    private static final float THETA_MAX = 1.5f;
    private static final float CAMERA_DP = 320f;
    private static final float BAND_DP = 280f;

    private final Activity activity;
    private final AlertDialog dialog;
    private final Window window;
    private final View dialogDecor;
    private final View activityDecor;
    private final float density;
    private final ProgressListener progressListener;
    private final Runnable beforeCapture;
    private final float springNormalizer;
    private final float springFrequency;
    private boolean startRequested;
    private boolean prepared;
    private boolean cancelled;
    private boolean finished;
    private BandCurlView overlay;
    private Bitmap snapshot;
    private ValueAnimator motionAnimator;
    private ViewTreeObserver.OnPreDrawListener preDrawListener;

    interface ProgressListener {
        void onProgress(float progress);
    }

    DialogScrollCurlReveal(Activity activity, AlertDialog dialog,
                           Runnable beforeCapture,
                           ProgressListener progressListener) {
        this.activity = activity;
        this.dialog = dialog;
        this.window = dialog.getWindow();
        this.dialogDecor = window.getDecorView();
        this.activityDecor = activity.getWindow().getDecorView();
        this.density = activity.getResources().getDisplayMetrics().density;
        this.progressListener = progressListener;
        this.beforeCapture = beforeCapture;
        float root = (float) Math.sqrt(1f - SPRING_DAMPING * SPRING_DAMPING);
        springFrequency = SPRING_OMEGA * root;
        // Normalise the underdamped step response so t = 1 lands exactly on
        // the final position even though the analytical tail is asymptotic.
        springNormalizer = 1f - (float) (Math.exp(-SPRING_DAMPING * SPRING_OMEGA)
                * (Math.cos(springFrequency)
                + SPRING_DAMPING / root * Math.sin(springFrequency)));
    }

    void start() {
        if (startRequested || cancelled) {
            return;
        }
        startRequested = true;
        // Always wait for the first pre-draw after the window offset has been
        // applied. Capturing immediately after show() could use the pre-lift
        // window position and make the real dialog jump when it takes over.
        preDrawListener = new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (cancelled) {
                    removePreDrawListener();
                    return true;
                }
                if (dialogDecor.getWidth() <= 0 || dialogDecor.getHeight() <= 0) {
                    return true;
                }
                removePreDrawListener();
                if (!prepared) {
                    prepareAndRun();
                }
                return true;
            }
        };
        dialogDecor.getViewTreeObserver().addOnPreDrawListener(preDrawListener);
        dialogDecor.postInvalidateOnAnimation();
        dialogDecor.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!prepared && !cancelled) {
                    fallbackShow();
                }
            }
        }, 1200L);
    }

    private void removePreDrawListener() {
        if (preDrawListener != null) {
            try {
                dialogDecor.getViewTreeObserver().removeOnPreDrawListener(preDrawListener);
            } catch (RuntimeException ignored) {
                // The view may already be detached.
            }
            preDrawListener = null;
        }
    }

    private void prepareAndRun() {
        prepared = true;
        removePreDrawListener();
        if (progressListener != null) {
            progressListener.onProgress(0f);
        }
        if (beforeCapture != null) {
            // Let the caller place measured/animated header views (for
            // example the megaphone tab indicator) before taking the
            // snapshot used for the entrance overlay.
            beforeCapture.run();
        }
        int width = dialogDecor.getWidth();
        int height = dialogDecor.getHeight();
        if (width <= 0 || height <= 0
                || !(activityDecor instanceof android.view.ViewGroup)) {
            fallbackShow();
            return;
        }
        try {
            snapshot = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(snapshot);
            // The real dialog is normally hidden at the view level during
            // the reveal. Draw the capture with the content visible, then put
            // it back before the next traversal.
            boolean hidden = dialogDecor.getAlpha() == 0f;
            if (hidden) {
                dialogDecor.setAlpha(1f);
            }
            try {
                dialogDecor.draw(canvas);
            } finally {
                if (hidden) {
                    dialogDecor.setAlpha(0f);
                }
            }
        } catch (RuntimeException error) {
            fallbackShow();
            return;
        }
        int[] dialogLocation = new int[2];
        int[] activityLocation = new int[2];
        dialogDecor.getLocationOnScreen(dialogLocation);
        activityDecor.getLocationOnScreen(activityLocation);
        final int left = dialogLocation[0] - activityLocation[0];
        final int top = dialogLocation[1] - activityLocation[1];
        final int overlayWidth = activityDecor.getWidth();
        final int overlayHeight = activityDecor.getHeight();
        final float startTranslation = overlayHeight - top + 4f * density;
        final BandCurlView view = new BandCurlView(activity, snapshot, left, top,
                overlayWidth, overlayHeight, density);
        view.setTranslationZ(2000f);
        view.setClickable(true);
        view.setFocusable(false);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Consume taps while the dialog is still rising.
            }
        });
        ((android.view.ViewGroup) activityDecor).addView(view,
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
        overlay = view;
        view.setState(startTranslation, 0f, 1f);

        motionAnimator = ValueAnimator.ofFloat(0f, 1f);
        motionAnimator.setDuration(MOTION_MS);
        motionAnimator.setInterpolator(new LinearInterpolator());
        motionAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (cancelled || overlay == null) {
                    return;
                }
                float t = animation.getAnimatedFraction();
                // One continuous underdamped spring replaces the old
                // "ease to target, then start a separate bounce" sequence.
                // The old settle started with a large non-zero velocity and
                // produced a visible final jerk. Here the velocity stays
                // continuous through the single subtle overshoot and the
                // card settles onto its final position.
                float remaining = springRemaining(t);
                // The backdrop gets its own full-duration ease-in-out. It
                // therefore never snaps into its final zoom/blur early while
                // the card is still settling, and because this curve is
                // monotonic the background cannot zoom back and forth with
                // the spring overshoot.
                float progress = t * t * (3f - 2f * t);
                // Straighten the mesh continuously before the real dialog
                // takes over. In landscape the bottom fade is disabled, so
                // leaving a curled mesh visible at hand-off made the last
                // frame jump from bent to flat. At progress=1 the overlay is
                // now geometrically identical to the real dialog.
                overlay.setState(startTranslation * remaining, 0f,
                        1f - progress);
                if (progressListener != null) {
                    progressListener.onProgress(progress);
                }
            }
        });
        motionAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (!cancelled && !finished) {
                    if (overlay != null) {
                        overlay.setState(0f, 0f, 0f);
                    }
                    if (progressListener != null) {
                        progressListener.onProgress(1f);
                    }
                    finish();
                }
            }
        });
        motionAnimator.start();
    }

    /** Remaining travel: 1 at the start, 0 on target, tiny negative overshoot. */
    private float springRemaining(float t) {
        float root = (float) Math.sqrt(1f - SPRING_DAMPING * SPRING_DAMPING);
        float decay = (float) Math.exp(-SPRING_DAMPING * SPRING_OMEGA * t);
        float step = 1f - decay * (float) (Math.cos(springFrequency * t)
                + SPRING_DAMPING / root * Math.sin(springFrequency * t));
        return 1f - step / springNormalizer;
    }

    private void fallbackShow() {
        prepared = true;
        cancelled = true;
        removePreDrawListener();
        cancelAnimators();
        removeOverlay();
        restoreWindow();
        if (progressListener != null) {
            progressListener.onProgress(1f);
        }
    }

    private void finish() {
        if (finished || cancelled) {
            return;
        }
        finished = true;
        restoreWindow();
        // The real decor is now visible and the overlay is at its exact final
        // geometry. Remove it in this same UI-thread turn so both windows
        // commit together. Do not cross-fade the capture with the real dialog:
        // the dialog background is translucent, so two stacked copies briefly
        // double the glass and look like a refresh when the motion stops.
        removeOverlay();
    }

    private void restoreWindow() {
        try {
            WindowManager.LayoutParams params = window.getAttributes();
            params.alpha = 1f;
            window.setAttributes(params);
            window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            dialogDecor.setAlpha(1f);
        } catch (RuntimeException ignored) {
            // The dialog may already be dismissing.
        }
    }

    void cancel() {
        cancelled = true;
        removePreDrawListener();
        cancelAnimators();
        removeOverlay();
    }

    private void cancelAnimators() {
        if (motionAnimator != null) {
            motionAnimator.cancel();
            motionAnimator = null;
        }
    }

    private void removeOverlay() {
        View view = overlay;
        overlay = null;
        if (view != null && view.getParent() instanceof android.view.ViewGroup) {
            view.animate().cancel();
            ((android.view.ViewGroup) view.getParent()).removeView(view);
        }
    }

    /**
     * Viewport fixed-band curl: the dialog capture is drawn flat above the
     * band, and only the part inside the bottom band is copied into a band
     * bitmap, meshed and faded with the permission page's curved roll mask.
     */
    private static final class BandCurlView extends View {
        private static final float BAND_SCALE = 0.4f;
        private final Bitmap snapshot;
        private final Bitmap bandSnapshot;
        private final Bitmap bandBitmap;
        private final Canvas bandCanvas;
        private final Bitmap rollMask;
        private final float[] mesh;
        private final float[] bentMesh;
        private final float[] flatMesh;
        private final Paint flatPaint = new Paint(
                Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint meshPaint = new Paint(
                Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int left;
        private final int top;
        private final int overlayWidth;
        private final int overlayHeight;
        private final int bandHeight;
        private final int bandTop;
        private final boolean fadeBand;
        private float translationY;
        private float settleDy;

        BandCurlView(Context context, Bitmap snapshot, int left, int top,
                     int overlayWidth, int overlayHeight, float density) {
            super(context);
            this.snapshot = snapshot;
            this.left = left;
            this.top = top;
            this.overlayWidth = overlayWidth;
            this.overlayHeight = overlayHeight;
            float wantedBand = BAND_DP * density;
            boolean landscape = overlayWidth > overlayHeight;
            int band = Math.round(Math.min(wantedBand,
                    overlayHeight * (landscape ? 0.40f : 0.50f)));
            bandHeight = Math.max(1, Math.min(overlayHeight, band));
            bandTop = overlayHeight - bandHeight;
            fadeBand = !landscape;
            int bandW = Math.max(1, Math.round(overlayWidth * BAND_SCALE));
            int bandH = Math.max(1, Math.round(bandHeight * BAND_SCALE));
            bandBitmap = Bitmap.createBitmap(bandW, bandH,
                    Bitmap.Config.ARGB_8888);
            bandCanvas = new Canvas(bandBitmap);
            bandSnapshot = Bitmap.createScaledBitmap(snapshot,
                    Math.max(1, Math.round(snapshot.getWidth() * BAND_SCALE)),
                    Math.max(1, Math.round(snapshot.getHeight() * BAND_SCALE)),
                    true);
            rollMask = fadeBand ? createRollMask(bandW, bandH) : null;
            maskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));

            mesh = new float[(COLS + 1) * (ROWS + 1) * 2];
            bentMesh = new float[mesh.length];
            flatMesh = new float[mesh.length];
            float camera = CAMERA_DP * density;
            float centerX = overlayWidth * 0.5f;
            int p = 0;
            for (int j = 0; j <= ROWS; j++) {
                float u = j / (float) ROWS;
                float theta = THETA_MAX * u;
                float depth = bandHeight
                        * (1f - (float) Math.cos(theta)) / THETA_MAX;
                float perspective = camera / (camera + depth);
                float destinationY = bandTop + bandHeight
                        * (float) Math.sin(theta) / THETA_MAX;
                for (int i = 0; i <= COLS; i++) {
                    float sourceX = i / (float) COLS * overlayWidth;
                    flatMesh[p] = sourceX;
                    flatMesh[p + 1] = bandTop + u * bandHeight;
                    bentMesh[p] = centerX + (sourceX - centerX) * perspective;
                    bentMesh[p + 1] = destinationY;
                    mesh[p] = bentMesh[p];
                    mesh[p + 1] = bentMesh[p + 1];
                    p += 2;
                }
            }
        }

        void setState(float translationY, float settleDy, float bendFactor) {
            this.translationY = translationY;
            this.settleDy = settleDy;
            float bend = Math.max(0f, Math.min(1f, bendFactor));
            for (int i = 0; i < mesh.length; i++) {
                mesh[i] = flatMesh[i] + (bentMesh[i] - flatMesh[i]) * bend;
            }
            invalidate();
        }

        private static Bitmap createRollMask(int width, int height) {
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                float yn = (y + 0.5f) / height;
                float fromEdge = 1f - yn;
                for (int x = 0; x < width; x++) {
                    float u = ((x + 0.5f) / width) * 2f - 1f;
                    float curve = 1.1f * (1f - u * u);
                    float t = Math.min(1f, fromEdge * (1f + curve));
                    float visibility = t <= 0f ? 0f
                            : (t >= 1f ? 1f : (float) Math.pow(t, 1.5f));
                    int alpha = Math.round((1f - visibility) * 255f);
                    pixels[y * width + x] = (alpha << 24) | 0x00FFFFFF;
                }
            }
            Bitmap mask = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            mask.setPixels(pixels, 0, width, 0, 0, width, height);
            return mask;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float drawTop = top + translationY + settleDy;
            if (drawTop + snapshot.getHeight() <= bandTop) {
                canvas.drawBitmap(snapshot, left, drawTop, flatPaint);
                return;
            }
            // Flat content above the fixed bottom curl band.
            canvas.save();
            canvas.clipRect(0, 0, overlayWidth, bandTop);
            canvas.drawBitmap(snapshot, left, drawTop, flatPaint);
            canvas.restore();

            // Copy only the part of the card currently inside the bottom band.
            bandBitmap.eraseColor(Color.TRANSPARENT);
            bandCanvas.drawBitmap(bandSnapshot, left * BAND_SCALE,
                    (drawTop - bandTop) * BAND_SCALE, flatPaint);
            if (rollMask != null) {
                bandCanvas.drawBitmap(rollMask, 0f, 0f, maskPaint);
            }
            canvas.drawBitmapMesh(bandBitmap, COLS, ROWS, mesh, 0, null, 0,
                    meshPaint);
        }
    }
}
