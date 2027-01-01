package com.liujin.remote;

import android.app.Activity;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.PixelCopy;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * A blurred backdrop behind every app dialog. Android's window blur is only a
 * hint that some vendor builds ignore, so the Activity content is captured
 * once. A sharp full-resolution copy and a half-resolution blurred copy live
 * inside one scaled container: both therefore zoom by exactly the same amount,
 * and the blur simply cross-fades in place as the dialog rises. This avoids
 * the double-exposed "two backgrounds moving at different sizes" look while
 * still keeping the per-frame blur cost at quarter resolution.
 *
 * The blur, depth zoom and opacity are all advanced with the dialog entrance
 * progress. The page is sharp and at 1.0 when the entrance starts and reaches
 * the final depth at the same time the dialog settles. The backdrop is removed
 * when the dialog is dismissed.
 */
final class DepthBackdrop {
    private static final String TAG = "liujin_dialog_depth_overlay";
    private static final float FINAL_BLUR_DP = 12f;
    private static final float FINAL_SCALE = 1.03f;
    private static final long EXIT_MS = 300L;

    private static final class BackdropPlate extends FrameLayout {
        float progress;
        ValueAnimator exitAnimator;
        boolean exitCancelled;

        BackdropPlate(Context context) {
            super(context);
        }
    }

    private DepthBackdrop() {
    }

    private static float dp(Activity activity, float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                activity.getResources().getDisplayMetrics());
    }

    static void show(Activity activity) {
        if (activity == null || Build.VERSION.SDK_INT < 31) {
            return;
        }
        final ViewGroup decor =
                (ViewGroup) activity.getWindow().getDecorView();
        removeExisting(decor);
        int width = decor.getWidth();
        int height = decor.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        Bitmap sharp;
        try {
            sharp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(sharp);
            decor.draw(canvas);
        } catch (RuntimeException ignored) {
            return;
        }
        Bitmap blurred;
        try {
            int halfWidth = Math.max(1, width / 2);
            int halfHeight = Math.max(1, height / 2);
            blurred = Bitmap.createScaledBitmap(sharp, halfWidth, halfHeight, true);
            if (blurred == null) {
                sharp.recycle();
                return;
            }
        } catch (RuntimeException ignored) {
            sharp.recycle();
            return;
        }

        final BackdropPlate overlay = new BackdropPlate(activity);
        overlay.setTag(TAG);
        overlay.setAlpha(1f);
        overlay.setScaleX(1f);
        overlay.setScaleY(1f);
        // The dialog's whole backdrop — including its blur — sits above the
        // app navigation layer while a modal is open.
        overlay.setTranslationZ(1000f);
        overlay.setClickable(false);
        overlay.setFocusable(false);
        overlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        ImageView sharpView = new ImageView(activity);
        sharpView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        sharpView.setImageBitmap(sharp);
        sharpView.setAlpha(1f);
        sharpView.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        ImageView blurView = new ImageView(activity);
        blurView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        blurView.setImageBitmap(blurred);
        blurView.setAlpha(0f);
        blurView.setVisibility(View.INVISIBLE);
        blurView.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        overlay.addView(sharpView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.addView(blurView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        decor.addView(overlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
    }

    /**
     * Hardware-accurate variant of {@link #show(Activity)}. View.draw() into
     * a software bitmap does not apply clipToOutline, which made rounded card
     * avatars look square during the dialog animation. PixelCopy captures the
     * already-composited Activity window, so clips, rounded corners and masks
     * stay identical to the live page. The overlay is attached first with
     * empty ImageViews so its state can still be driven by setProgress().
     */
    static void showHardware(final Activity activity, final Runnable onReady) {
        if (activity == null || Build.VERSION.SDK_INT < 31) {
            if (onReady != null) {
                onReady.run();
            }
            return;
        }
        final ViewGroup decor =
                (ViewGroup) activity.getWindow().getDecorView();
        removeExisting(decor);
        final int width = decor.getWidth();
        final int height = decor.getHeight();
        if (width <= 0 || height <= 0) {
            if (onReady != null) {
                onReady.run();
            }
            return;
        }
        final BackdropPlate overlay = new BackdropPlate(activity);
        overlay.setTag(TAG);
        overlay.setAlpha(1f);
        overlay.setScaleX(1f);
        overlay.setScaleY(1f);
        overlay.setTranslationZ(1000f);
        overlay.setClickable(false);
        overlay.setFocusable(false);
        overlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        final ImageView sharpView = new ImageView(activity);
        sharpView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        sharpView.setAlpha(1f);
        sharpView.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final ImageView blurView = new ImageView(activity);
        blurView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        blurView.setAlpha(0f);
        blurView.setVisibility(View.INVISIBLE);
        blurView.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        overlay.addView(sharpView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.addView(blurView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        decor.addView(overlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        final Bitmap sharp;
        try {
            sharp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        } catch (RuntimeException error) {
            removeOverlay(decor, overlay);
            if (onReady != null) {
                onReady.run();
            }
            return;
        }
        try {
            PixelCopy.request(activity.getWindow(), sharp,
                    new PixelCopy.OnPixelCopyFinishedListener() {
                        @Override
                        public void onPixelCopyFinished(int result) {
                            if (decor.findViewWithTag(TAG) != overlay) {
                                sharp.recycle();
                                return;
                            }
                            if (result != PixelCopy.SUCCESS) {
                                try {
                                    sharp.eraseColor(Color.TRANSPARENT);
                                    Canvas canvas = new Canvas(sharp);
                                    decor.draw(canvas);
                                } catch (RuntimeException error) {
                                    sharp.recycle();
                                    removeOverlay(decor, overlay);
                                    if (onReady != null) {
                                        onReady.run();
                                    }
                                    return;
                                }
                            }
                            Bitmap blurred = null;
                            try {
                                blurred = Bitmap.createScaledBitmap(sharp,
                                        Math.max(1, width / 2),
                                        Math.max(1, height / 2), true);
                            } catch (RuntimeException ignored) {
                                // Fall through to cleanup.
                            }
                            if (blurred == null) {
                                sharp.recycle();
                                removeOverlay(decor, overlay);
                                if (onReady != null) {
                                    onReady.run();
                                }
                                return;
                            }
                            sharpView.setImageBitmap(sharp);
                            blurView.setImageBitmap(blurred);
                            if (onReady != null) {
                                onReady.run();
                            }
                        }
                    }, new Handler(Looper.getMainLooper()));
        } catch (RuntimeException error) {
            sharp.recycle();
            removeOverlay(decor, overlay);
            if (onReady != null) {
                onReady.run();
            }
        }
    }

    /**
     * Advances the backdrop's blur, depth zoom and sharp-to-soft focus
     * transition together with the dialog entrance. The caller passes an
     * eased progress over the whole motion (0 = clear page, 1 = final depth).
     */
    static void setProgress(Activity activity, float progress) {
        if (activity == null) {
            return;
        }
        progress = Math.max(0f, Math.min(1f, progress));
        final View decor = activity.getWindow().getDecorView();
        final View overlay = decor.findViewWithTag(TAG);
        if (!(overlay instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) overlay;
        if (group instanceof BackdropPlate) {
            ((BackdropPlate) group).progress = progress;
        }
        if (group.getChildCount() < 2) {
            return;
        }
        // Both the sharp and blurred snapshots live under this one container,
        // so the whole background zooms as a single aligned image. The live
        // page can never show through with a different scale.
        float scale = 1f + (FINAL_SCALE - 1f) * progress;
        group.setScaleX(scale);
        group.setScaleY(scale);

        View sharpView = group.getChildAt(0);
        View blurView = group.getChildAt(1);
        if (progress <= 0.001f) {
            sharpView.setVisibility(View.VISIBLE);
            blurView.setVisibility(View.INVISIBLE);
            blurView.setAlpha(0f);
            blurView.setRenderEffect(null);
            return;
        }
        float radius = dp(activity, FINAL_BLUR_DP) * progress;
        blurView.setRenderEffect(RenderEffect.createBlurEffect(
                radius, radius, Shader.TileMode.CLAMP));
        blurView.setAlpha(progress);
        blurView.setVisibility(View.VISIBLE);
        if (progress >= 0.999f) {
            // The now-opaque blurred snapshot fully covers the sharp copy.
            // Hide the full-resolution layer so only one background is drawn
            // once the dialog is at rest.
            sharpView.setVisibility(View.INVISIBLE);
        } else {
            sharpView.setVisibility(View.VISIBLE);
        }
    }

    /**
     * Reverses the backdrop with the same smooth motion used on entry:
     * depth zoom returns to 1.0, blur returns to 0 and the sharp snapshot
     * cross-fades back before the overlay is removed. Returns the duration so
     * the dialog scrim can fade out over the exact same interval.
     */
    static long hide(Activity activity) {
        if (activity == null) {
            return 0L;
        }
        final View decor = activity.getWindow().getDecorView();
        final View overlay = decor.findViewWithTag(TAG);
        if (overlay == null) {
            return 0L;
        }
        if (!(overlay instanceof BackdropPlate)) {
            overlay.animate().cancel();
            overlay.animate()
                    .alpha(0f)
                    .setDuration(180L)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            removeOverlay(decor, overlay);
                        }
                    })
                    .start();
            return 180L;
        }
        final BackdropPlate plate = (BackdropPlate) overlay;
        if (plate.exitAnimator != null) {
            plate.exitAnimator.cancel();
            plate.exitAnimator = null;
        }
        final float startProgress = Math.max(0f, Math.min(1f, plate.progress));
        if (startProgress <= 0.001f) {
            removeOverlay(decor, plate);
            return 0L;
        }
        final long duration = Math.max(120L, Math.round(EXIT_MS * startProgress));
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(duration);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float f = animation.getAnimatedFraction();
                float eased = f * f * (3f - 2f * f);
                setProgress(activity, startProgress * (1f - eased));
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationCancel(Animator animation) {
                plate.exitCancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (plate.exitAnimator == animation) {
                    plate.exitAnimator = null;
                }
                if (!plate.exitCancelled && plate.getParent() != null) {
                    removeOverlay(decor, plate);
                }
            }
        });
        plate.exitCancelled = false;
        plate.exitAnimator = animator;
        animator.start();
        return duration;
    }

    /** Removes the backdrop immediately for the "dialog motion off" opt-out. */
    static void removeImmediately(Activity activity) {
        if (activity == null) {
            return;
        }
        final View decor = activity.getWindow().getDecorView();
        if (decor.findViewWithTag(TAG) != null) {
            removeExisting(decor);
        }
    }

    private static void removeExisting(View decor) {
        View old = decor.findViewWithTag(TAG);
        if (old != null) {
            old.animate().cancel();
            if (old instanceof BackdropPlate) {
                BackdropPlate plate = (BackdropPlate) old;
                if (plate.exitAnimator != null) {
                    plate.exitAnimator.cancel();
                    plate.exitAnimator = null;
                }
            }
            removeOverlay(decor, old);
        }
    }

    private static void removeOverlay(View decor, View overlay) {
        if (overlay.getParent() instanceof View) {
            ((ViewGroup) overlay.getParent()).removeView(overlay);
        }
        if (overlay instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) overlay;
            for (int i = 0; i < group.getChildCount(); i++) {
                recycleBitmapView(group.getChildAt(i));
            }
        } else {
            recycleBitmapView(overlay);
        }
    }

    private static void recycleBitmapView(View view) {
        if (!(view instanceof ImageView)) {
            return;
        }
        ImageView image = (ImageView) view;
        android.graphics.drawable.Drawable drawable = image.getDrawable();
        if (drawable instanceof BitmapDrawable) {
            Bitmap bitmap = ((BitmapDrawable) drawable).getBitmap();
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
        image.setImageDrawable(null);
    }
}
