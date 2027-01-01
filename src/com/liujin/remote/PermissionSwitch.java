package com.liujin.remote;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.TypedValue;
import android.view.animation.OvershootInterpolator;
import android.widget.Switch;

/**
 * Compact rounded pill switch drawn by hand so its off/on style matches the
 * permission cards on every Android version. The thumb travels with a small
 * overshoot and the track color fades between graphite and the app's gold.
 * It still extends Switch for native click, checked state and accessibility.
 */
final class PermissionSwitch extends Switch {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private float progress;
    private float animationTarget;
    private ValueAnimator animator;
    private boolean initialized;
    private boolean motionEnabled = true;

    PermissionSwitch(Context context) {
        super(context);
        setShowText(false);
        setText("");
        setTextOn("");
        setTextOff("");
        setThumbDrawable(null);
        setTrackDrawable(null);
        setButtonDrawable(null);
        setBackground(null);
        setPadding(0, 0, 0, 0);
        setMinimumWidth(0);
        progress = isChecked() ? 1f : 0f;
        animationTarget = progress;
        initialized = true;
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                value, getResources().getDisplayMetrics());
    }

    @Override
    public void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = Math.round(dp(58));
        int height = Math.round(dp(36));
        setMeasuredDimension(resolveSize(width, widthMeasureSpec),
                resolveSize(height, heightMeasureSpec));
    }

    @Override
    public void setChecked(boolean checked) {
        boolean before = isChecked();
        super.setChecked(checked);
        // A checked-change listener may immediately revert this switch (for
        // example when a permission popup is shown instead of granting it).
        // Animate toward the state after listeners ran, never the stale
        // "checked" argument that was originally requested.
        boolean actual = isChecked();
        if (!initialized || !motionEnabled) {
            finishAnimationNow();
            return;
        }
        if (!isShown()) {
            finishAnimationNow();
            return;
        }
        if (actual != before || Math.abs((actual ? 1f : 0f) - progress) > 0.001f) {
            animateTo(actual ? 1f : 0f);
        }
    }

    void finishAnimationNow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        progress = isChecked() ? 1f : 0f;
        animationTarget = progress;
        invalidate();
    }

    /**
     * Used by the developer "Permissions page motion" opt-out. The switch
     * still flips normally; only the 360ms thumb/track transition is skipped.
     * Other switches (including the developer page's own controls) keep their
     * normal animation.
     */
    void setMotionEnabled(boolean enabled) {
        motionEnabled = enabled;
        if (!enabled) {
            finishAnimationNow();
        }
    }

    private void animateTo(float target) {
        if (animator != null) {
            animator.cancel();
        }
        float start = progress;
        if (Math.abs(start - target) < 0.001f) {
            progress = target;
            animationTarget = target;
            invalidate();
            return;
        }
        animationTarget = target;
        animator = ValueAnimator.ofFloat(start, target);
        animator.setDuration(360L);
        animator.setInterpolator(new OvershootInterpolator(1.7f));
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                progress = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float trackWidth = dp(46);
        float trackHeight = dp(24);
        float left = (getWidth() - trackWidth) * 0.5f;
        float top = (getHeight() - trackHeight) * 0.5f;
        float right = left + trackWidth;
        float bottom = top + trackHeight;
        trackRect.set(left, top, right, bottom);

        float clamped = Math.max(0f, Math.min(1f, progress));
        float radius = dp(9.4f);
        float centerY = top + trackHeight * 0.5f;
        float round = trackHeight * 0.5f;

        // OFF is fully transparent. ON sweeps in a translucent white,
        // frosted-glass fill from left -> right; OFF drains it right -> left.
        if (clamped > 0.001f) {
            canvas.save();
            canvas.clipRect(left, top, left + trackWidth * clamped, bottom);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(left, top, left, bottom,
                    new int[]{0xE6FFFFFF, 0x99FFFFFF}, null, Shader.TileMode.CLAMP));
            // The Paint keeps the alpha of the last colour it drew (the thumb
            // outline, 0x22 when on). On a fresh view that alpha is still 255
            // for the first frame, so the fill flashed solid white and then
            // dimmed on the next redraw. Use the settled 0x22 every time so
            // the frosted fill keeps the same opacity from the first frame on.
            paint.setAlpha(0x22);
            canvas.drawRoundRect(trackRect, round, round, paint);
            paint.setShader(null);
            canvas.restore();
        }

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(0.8f));
        paint.setColor(mix(0x40FFFFFF, 0xB3FFFFFF, clamped));
        canvas.drawRoundRect(trackRect, round, round, paint);

        float startX = left + trackHeight * 0.5f;
        float endX = right - trackHeight * 0.5f;
        float cx = startX + (endX - startX) * progress;
        float cy = centerY;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(mix(0xFFA7ADB8, 0xFFFFFFFF, clamped));
        canvas.drawCircle(cx, cy, radius, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(0.8f));
        paint.setColor(mix(0x40FFFFFF, 0x22FFFFFF, clamped));
        canvas.drawCircle(cx, cy, radius - dp(0.6f), paint);
    }

    private static int mix(int from, int to, float fraction) {
        float t = Math.max(0f, Math.min(1f, fraction));
        int a = Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
        int r = Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.argb(a, r, g, b);
    }
}
