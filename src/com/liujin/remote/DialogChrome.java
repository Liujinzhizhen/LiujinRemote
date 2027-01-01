package com.liujin.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;

/**
 * Shared chrome for the app's glass dialogs. The dialog is shown while
 * invisible so its exact content can be captured once and revealed with the
 * same bottom-band curl mesh as the permission management page: it comes up
 * from behind the bottom border, passes over the navigation bar, straightens at
 * its final centre position and settles with a short damped vertical bounce.
 * The real dialog window is revealed at the end, so buttons and listeners
 * remain the native AlertDialog ones.
 *
 * The dim scrim and the blurred activity snapshot are views in the activity's
 * decor above its navigation layer; the whole dialog effect therefore sits
 * above the navigation bar.
 */
final class DialogChrome {
    private static final String SCRIM_TAG = "liujin_dialog_scrim";

    private DialogChrome() {
    }

    static void show(final Activity activity, final AlertDialog dialog,
                     final Runnable onDismiss) {
        show(activity, dialog, onDismiss, true, 160f);
    }

    /**
     * @param scrimDismisses false for a mandatory notice that must be closed
     *                       through its own acknowledgement button.
     */
    static void show(final Activity activity, final AlertDialog dialog,
                     final Runnable onDismiss, final boolean scrimDismisses) {
        show(activity, dialog, onDismiss, scrimDismisses, 160f);
    }

    /**
     * @param maxLiftDp upper bound of the upward shift from the centre. Tall
     *                  dialogs pass a smaller value so they do not crowd the
     *                  status bar while short dialogs keep the original
     *                  slightly-raised position.
     */
    static void show(final Activity activity, final AlertDialog dialog,
                     final Runnable onDismiss, final boolean scrimDismisses,
                     final float maxLiftDp) {
        show(activity, dialog, onDismiss, scrimDismisses, maxLiftDp, null);
    }

    static void show(final Activity activity, final AlertDialog dialog,
                     final Runnable onDismiss, final boolean scrimDismisses,
                     final float maxLiftDp, final Runnable beforeCapture) {
        final ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        // A previous dismissal may still be fading its scrim and background.
        // Clear those stale views before capturing the new backdrop so they
        // cannot be baked into the fresh snapshot.
        removeStaleScrims(decor);
        final boolean dialogMotion = !Z8.dialogMotionDisabled(activity);
        final View scrim = new View(activity);
        scrim.setTag(SCRIM_TAG);
        scrim.setBackgroundColor(0x73000000);
        // The dim follows the dialog entrance from 0 to its final value, so
        // the background is never darkened/blurred before the card moves and
        // still ends at exactly the final dim.
        scrim.setAlpha(dialogMotion ? 0f : 1f);
        scrim.setTranslationZ(1500f);
        scrim.setClickable(true);
        scrim.setFocusable(false);
        scrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        scrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (scrimDismisses && dialog.isShowing()) {
                    dialog.cancel();
                }
            }
        });
        final DialogScrollCurlReveal reveal =
                new DialogScrollCurlReveal(activity, dialog, beforeCapture,
                        new DialogScrollCurlReveal.ProgressListener() {
                            @Override
                            public void onProgress(float progress) {
                                scrim.setAlpha(progress);
                                DepthBackdrop.setProgress(activity, progress);
                            }
                        });
        float density = activity.getResources().getDisplayMetrics().density;
        // Sit a little above the geometric centre, matching the requested
        // higher resting position, but never jump into the status bar in
        // landscape. The same window offset is used by the capture/reveal.
        int lift = Math.round(Math.min(maxLiftDp * density,
                activity.getWindow().getDecorView().getHeight() * 0.15f));
        boolean windowPrepared = true;
        try {
            Window window = dialog.getWindow();
            if (window == null) {
                windowPrepared = false;
            } else {
                window.setBackgroundDrawableResource(
                        BackgroundStyle.isSilverBorderTheme(activity)
                                ? R.drawable.dialog_glass_bg_silver
                                : R.drawable.dialog_glass_bg);
                if (dialogMotion) {
                    window.setWindowAnimations(R.style.LiujinDialogCurlAnimation);
                } else {
                    // No window enter/exit animation at all when the developer
                    // opt-out is on; the dialog appears and vanishes instantly.
                    window.setWindowAnimations(0);
                }
                window.setDimAmount(0f);
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                WindowManager.LayoutParams params = window.getAttributes();
                params.gravity = Gravity.CENTER;
                params.y = -lift;
                // Keep the window opaque and hide its content at the view
                // level. The decor becomes visible in the same frame the
                // snapshot overlay is removed, so no WMS alpha round-trip can
                // leave a frame with the cards exposed or the two glass layers
                // compositing over each other after the motion stops.
                params.alpha = 1f;
                window.setAttributes(params);
                window.getDecorView().setAlpha(dialogMotion ? 0f : 1f);
                if (dialogMotion) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                }
            }
        } catch (RuntimeException ignored) {
            windowPrepared = false;
        }
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                reveal.cancel();
                if (!dialogMotion) {
                    scrim.animate().cancel();
                    if (scrim.getParent() instanceof ViewGroup) {
                        ((ViewGroup) scrim.getParent()).removeView(scrim);
                    }
                    DepthBackdrop.removeImmediately(activity);
                } else {
                    final long exitMs = DepthBackdrop.hide(activity);
                    if (scrim.getParent() instanceof ViewGroup) {
                        final ViewGroup scrimParent = (ViewGroup) scrim.getParent();
                        scrim.animate().cancel();
                        if (exitMs <= 0L) {
                            scrimParent.removeView(scrim);
                        } else {
                            scrim.animate()
                                    .alpha(0f)
                                    .setDuration(exitMs)
                                    .setInterpolator(
                                            new AccelerateDecelerateInterpolator())
                                    .withEndAction(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (scrim.getParent() == scrimParent) {
                                                scrimParent.removeView(scrim);
                                            }
                                        }
                                    })
                                    .start();
                        }
                    }
                }
                if (onDismiss != null) {
                    onDismiss.run();
                }
            }
        });
        if (!dialogMotion) {
            // The no-motion path keeps the synchronous software snapshot.
            DepthBackdrop.show(activity);
            DepthBackdrop.setProgress(activity, 1f);
        }
        decor.addView(scrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        try {
            dialog.show();
        } catch (RuntimeException error) {
            if (dialogMotion) {
                DepthBackdrop.hide(activity);
            } else {
                DepthBackdrop.removeImmediately(activity);
            }
            decor.removeView(scrim);
            return;
        }
        L10n.localizeWindow(dialog.getWindow());
        try {
            Window shownWindow = dialog.getWindow();
            if (shownWindow != null) {
                WindowManager.LayoutParams shown = shownWindow.getAttributes();
                shown.gravity = Gravity.CENTER;
                shown.y = -lift;
                shownWindow.setAttributes(shown);
            }
        } catch (RuntimeException ignored) {
            // The dialog may already be dismissing.
        }
        if (windowPrepared) {
            if (dialogMotion) {
                DepthBackdrop.showHardware(activity, new Runnable() {
                    @Override
                    public void run() {
                        if (dialog.isShowing()) {
                            reveal.start();
                        } else {
                            DepthBackdrop.removeImmediately(activity);
                        }
                    }
                });
            }
        } else {
            try {
                Window window = dialog.getWindow();
                if (window != null) {
                    WindowManager.LayoutParams params = window.getAttributes();
                    params.alpha = 1f;
                    window.setAttributes(params);
                    window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                    window.getDecorView().setAlpha(1f);
                }
            } catch (RuntimeException ignored) {
                // The dialog may already be dismissing.
            }
            if (dialogMotion) {
                DepthBackdrop.show(activity);
            }
            scrim.setAlpha(1f);
            DepthBackdrop.setProgress(activity, 1f);
            try {
                Window fallbackWindow = dialog.getWindow();
                if (fallbackWindow != null) {
                    View fallbackDecor = fallbackWindow.getDecorView();
                    fallbackDecor.setTranslationY(0f);
                    fallbackDecor.setRotationX(0f);
                    fallbackDecor.setLayerType(View.LAYER_TYPE_NONE, null);
                }
            } catch (RuntimeException ignored) {
                // Nothing else can be restored safely.
            }
        }
    }

    private static void removeStaleScrims(ViewGroup decor) {
        for (int i = decor.getChildCount() - 1; i >= 0; i--) {
            View child = decor.getChildAt(i);
            if (SCRIM_TAG.equals(child.getTag())) {
                child.animate().cancel();
                decor.removeViewAt(i);
            }
        }
    }
}
