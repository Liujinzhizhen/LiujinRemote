package com.liujin.remote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/**
 * Frosted gray active-tab indicator with the original two-stage spring:
 * first a fast approach to the target, then a separately damped wobble that
 * overshoots, rebounds and settles around it. The bar stretches with speed
 * and is clipped to the glass shapes of the navigation bar.
 */
public class NavIndicatorView extends View {
    public interface PositionListener {
        void onIndicatorPosition(float x, float velocity);
    }

    private static final float BAR_WIDTH_DP = 30f;
    private static final float BAR_HEIGHT_DP = 5f;
    private static final float BOTTOM_MARGIN_DP = 8f;
    private static final float SECONDARY_HEIGHT_DP = 2.5f;
    private static final float SECONDARY_GAP_DP = 0.8f;
    private static final float SQUIRCLE_EXPONENT = 2.5f;
    private static final float SPRING_STIFFNESS = 280f;
    private static final float APPROACH_DAMPING_RATIO = 0.55f;
    private static final float WOBBLE_DAMPING_RATIO = 0.2f;
    private static final float WOBBLE_MAX_AMPLITUDE_DP = 12f;
    private static final float MAX_STRETCH = 0.32f;
    private static final float STRETCH_SPEED_DP_PER_SECOND = 1400f;
    private static final int MODE_APPROACH = 0;
    private static final int MODE_WOBBLE = 1;
    private static final float STOP_OFFSET_PX = 0.4f;
    private static final float STOP_SPEED_PX_PER_SECOND = 12f;
    private static final float SECONDARY_LAG_MS = 60f;
    private static final float SECONDARY_MAX_LAG_DP = 14f;
    private static final int HISTORY_SIZE = 16;

    private final float density;
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint secondaryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float barWidth;
    private final float barHeight;
    private final float bottomMargin;
    private final float secondaryHeight;
    private final float secondaryGap;
    private final float approachDamping;
    private final float wobbleDamping;
    private final float wobbleDampedOmega;
    private float barTop;

    private View mainGlass;
    private View circleGlass;

    private float currentX = -100000f;
    private float endX;
    private float velocity;
    private long lastFrameTime;
    private boolean moving;
    private boolean frameScheduled;
    private int motionMode = MODE_APPROACH;
    private boolean secondarySettling;
    private float secondarySettleRemainingMs;
    private float secondaryX = -100000f;
    private final long[] historyTime = new long[HISTORY_SIZE];
    private final float[] historyX = new float[HISTORY_SIZE];
    private int historyHead;
    private int historyCount;
    private PositionListener positionListener;

    private final Runnable frameRunnable = new Runnable() {
        @Override
        public void run() {
            frameScheduled = false;
            if (!moving && !secondarySettling) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            float dt = (now - lastFrameTime) / 1000f;
            lastFrameTime = now;
            if (dt <= 0f) {
                scheduleFrame();
                return;
            }
            dt = Math.min(dt, 0.032f);
            int steps = Math.max(1, (int) Math.ceil(dt / 0.008f));
            float step = dt / steps;
            if (moving) {
                float damping = motionMode == MODE_APPROACH
                        ? approachDamping : wobbleDamping;
                for (int i = 0; i < steps; i++) {
                    float diff = currentX - endX;
                    float acceleration = -SPRING_STIFFNESS * diff
                            - damping * velocity;
                    velocity += acceleration * step;
                    currentX += velocity * step;
                    if (motionMode == MODE_APPROACH) {
                        float after = currentX - endX;
                        if ((diff > 0f && after < 0f)
                                || (diff < 0f && after > 0f)) {
                            motionMode = MODE_WOBBLE;
                            currentX = endX;
                            float maxVelocity = density
                                    * WOBBLE_MAX_AMPLITUDE_DP * wobbleDampedOmega;
                            if (velocity > maxVelocity) {
                                velocity = maxVelocity;
                            } else if (velocity < -maxVelocity) {
                                velocity = -maxVelocity;
                            }
                            damping = wobbleDamping;
                        }
                    }
                }
                if (Math.abs(currentX - endX) < STOP_OFFSET_PX
                        && Math.abs(velocity) < STOP_SPEED_PX_PER_SECOND) {
                    currentX = endX;
                    velocity = 0f;
                    moving = false;
                    motionMode = MODE_APPROACH;
                    // Keep the frame loop alive long enough for the smaller
                    // trailing bar to finish its slightly delayed rebound.
                    secondarySettling = true;
                    secondarySettleRemainingMs = SECONDARY_LAG_MS + 32f;
                }
            }
            pushHistory(now, currentX);
            updateSecondaryX(now);
            if (!moving && secondarySettling) {
                secondarySettleRemainingMs -= dt * 1000f;
                if (secondarySettleRemainingMs <= 0f) {
                    secondarySettling = false;
                    secondaryX = currentX;
                }
            }
            if (positionListener != null) {
                positionListener.onIndicatorPosition(currentX, velocity);
            }
            invalidate();
            if (moving || secondarySettling) {
                scheduleFrame();
            }
        }
    };

    public NavIndicatorView(Context context) {
        this(context, null);
    }

    public NavIndicatorView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        barWidth = BAR_WIDTH_DP * density;
        barHeight = BAR_HEIGHT_DP * density;
        bottomMargin = BOTTOM_MARGIN_DP * density;
        secondaryHeight = SECONDARY_HEIGHT_DP * density;
        secondaryGap = SECONDARY_GAP_DP * density;
        float rootStiffness = (float) Math.sqrt(SPRING_STIFFNESS);
        approachDamping = 2f * APPROACH_DAMPING_RATIO * rootStiffness;
        wobbleDamping = 2f * WOBBLE_DAMPING_RATIO * rootStiffness;
        wobbleDampedOmega = (float) Math.sqrt(Math.max(1f,
                SPRING_STIFFNESS
                        - (wobbleDamping * 0.5f) * (wobbleDamping * 0.5f)));
        barPaint.setStyle(Paint.Style.FILL);
        barPaint.setDither(true);
        barEdgePaint.setStyle(Paint.Style.STROKE);
        barEdgePaint.setStrokeWidth(0.5f * density);
        barEdgePaint.setColor(0x66FFFFFF);
        secondaryPaint.setStyle(Paint.Style.FILL);
        secondaryPaint.setDither(true);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        barTop = height - bottomMargin - barHeight;
        barPaint.setShader(new LinearGradient(
                0f, barTop, 0f, barTop + barHeight,
                new int[]{0xE6A0A0A0, 0xE67E7E7E},
                null, Shader.TileMode.CLAMP));
        float secondaryTop = barTop + barHeight + secondaryGap;
        secondaryPaint.setShader(new LinearGradient(
                0f, secondaryTop, 0f, secondaryTop + secondaryHeight,
                new int[]{0xD9B8B8B8, 0xD99A9A9A},
                null, Shader.TileMode.CLAMP));
    }

    /** The two glass shapes the indicator must stay inside. */
    public void setGlassContainers(View mainContainer, View circleContainer) {
        this.mainGlass = mainContainer;
        this.circleGlass = circleContainer;
        invalidate();
    }

    public void setPositionListener(PositionListener listener) {
        positionListener = listener;
    }

    public float getCurrentX() {
        return currentX;
    }

    public float getVelocity() {
        return velocity;
    }

    /** Place the indicator directly under a tab without animation. */
    public void jumpTo(View target) {
        if (target == null) {
            return;
        }
        currentX = centerXOf(target);
        endX = currentX;
        velocity = 0f;
        moving = false;
        motionMode = MODE_APPROACH;
        secondarySettling = false;
        secondarySettleRemainingMs = 0f;
        secondaryX = currentX;
        resetHistory(SystemClock.uptimeMillis(), currentX);
        if (positionListener != null) {
            positionListener.onIndicatorPosition(currentX, velocity);
        }
        invalidate();
    }

    /** Spring toward a tab; retargeting mid-flight keeps the current momentum. */
    public void animateTo(View target) {
        if (target == null) {
            return;
        }
        if (currentX < -1000f) {
            jumpTo(target);
            return;
        }
        float targetX = centerXOf(target);
        if (Math.abs(targetX - endX) < 0.5f) {
            return;
        }
        endX = targetX;
        long now = SystemClock.uptimeMillis();
        if (!moving && !secondarySettling) {
            velocity = 0f;
            secondaryX = currentX;
            resetHistory(now, currentX);
        } else if (!moving) {
            velocity = 0f;
        }
        motionMode = MODE_APPROACH;
        moving = true;
        lastFrameTime = now;
        invalidate();
        scheduleFrame();
    }

    private void resetHistory(long now, float x) {
        historyHead = 0;
        historyCount = 0;
        pushHistory(now, x);
    }

    private void pushHistory(long now, float x) {
        historyTime[historyHead] = now;
        historyX[historyHead] = x;
        historyHead = (historyHead + 1) % HISTORY_SIZE;
        if (historyCount < HISTORY_SIZE) {
            historyCount++;
        }
    }

    /**
     * The small bar follows the main bar with a short time delay. The delay is
     * capped so a fast sweep still leaves only a slight visual gap, while the
     * subsequent rebound peaks a little later than the main bar.
     */
    private void updateSecondaryX(long now) {
        if (historyCount == 0) {
            secondaryX = currentX;
            return;
        }
        float delayed = delayedX(now - SECONDARY_LAG_MS);
        float maxLag = SECONDARY_MAX_LAG_DP * density;
        float lag = currentX - delayed;
        if (lag > maxLag) {
            lag = maxLag;
        } else if (lag < -maxLag) {
            lag = -maxLag;
        }
        secondaryX = currentX - lag;
    }

    private float delayedX(float targetTime) {
        int oldest = (historyHead - historyCount + HISTORY_SIZE) % HISTORY_SIZE;
        long prevT = historyTime[oldest];
        float prevX = historyX[oldest];
        if (targetTime <= prevT || historyCount == 1) {
            return prevX;
        }
        for (int n = 1; n < historyCount; n++) {
            int idx = (oldest + n) % HISTORY_SIZE;
            long t = historyTime[idx];
            float x = historyX[idx];
            if (t >= targetTime) {
                if (t == prevT) {
                    return x;
                }
                float f = (targetTime - prevT) / (float) (t - prevT);
                if (f < 0f) {
                    f = 0f;
                } else if (f > 1f) {
                    f = 1f;
                }
                return prevX + (x - prevX) * f;
            }
            prevT = t;
            prevX = x;
        }
        return prevX;
    }

    private float centerXOf(View target) {
        // Work inside the nav container's own coordinate space. This stays
        // correct when the whole bar is rotated for the landscape dock.
        float center = target.getWidth() * 0.5f;
        View current = target;
        View stop = (View) getParent();
        while (current != null && current != stop) {
            center += current.getLeft();
            current = current.getParent() instanceof View
                    ? (View) current.getParent() : null;
        }
        return center;
    }

    private void positionInIndicatorCoords(View view, int[] out) {
        float left = 0f;
        float top = 0f;
        View current = view;
        View stop = (View) getParent();
        while (current != null && current != stop) {
            left += current.getLeft();
            top += current.getTop();
            current = current.getParent() instanceof View
                    ? (View) current.getParent() : null;
        }
        out[0] = Math.round(left);
        out[1] = Math.round(top);
    }

    private Path buildGlassClip() {
        if (mainGlass == null || circleGlass == null) {
            return null;
        }
        int[] localPosition = new int[2];
        Path clip = new Path();

        positionInIndicatorCoords(mainGlass, localPosition);
        float baseInsetX = 0f;
        float glassWidth = mainGlass.getWidth();
        float baseInset = 0f;
        float glassHeight = mainGlass.getHeight();
        if (mainGlass instanceof LiquidGlassView) {
            LiquidGlassView glass = (LiquidGlassView) mainGlass;
            baseInsetX = glass.getBaseInsetX();
            glassWidth = glass.getContentWidth();
            baseInset = glass.getBaseInset();
            glassHeight = glass.getContentHeight();
        }
        float left = localPosition[0] + baseInsetX;
        float top = localPosition[1] + baseInset;
        float right = left + glassWidth;
        float bottom = top + glassHeight;
        float radius = glassHeight / 2f;
        clip.addRoundRect(left, top, right, bottom, radius, radius, Path.Direction.CW);

        positionInIndicatorCoords(circleGlass, localPosition);
        baseInsetX = 0f;
        glassWidth = circleGlass.getWidth();
        baseInset = 0f;
        glassHeight = circleGlass.getHeight();
        if (circleGlass instanceof LiquidGlassView) {
            LiquidGlassView glass = (LiquidGlassView) circleGlass;
            baseInsetX = glass.getBaseInsetX();
            glassWidth = glass.getContentWidth();
            baseInset = glass.getBaseInset();
            glassHeight = glass.getContentHeight();
        }
        left = localPosition[0] + baseInsetX;
        top = localPosition[1] + baseInset;
        right = left + glassWidth;
        bottom = top + glassHeight;
        Path circle = buildSquirclePath(left, top, right, bottom);
        clip.op(circle, Path.Op.UNION);
        return clip;
    }

    private static Path buildSquirclePath(float left, float top, float right, float bottom) {
        Path path = new Path();
        float centerX = (left + right) / 2f;
        float centerY = (top + bottom) / 2f;
        float radiusX = (right - left) / 2f;
        float radiusY = (bottom - top) / 2f;
        float power = 2f / SQUIRCLE_EXPONENT;
        int steps = 96;
        for (int i = 0; i <= steps; i++) {
            double angle = Math.PI * 2.0 * i / steps;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            float x = centerX + radiusX * (float) Math.signum(cos)
                    * (float) Math.pow(Math.abs(cos), power);
            float y = centerY + radiusY * (float) Math.signum(sin)
                    * (float) Math.pow(Math.abs(sin), power);
            if (i == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        path.close();
        return path;
    }

    private void scheduleFrame() {
        if (!frameScheduled) {
            frameScheduled = true;
            postOnAnimation(frameRunnable);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (currentX < -1000f || barTop <= 0f) {
            return;
        }
        Path clip = buildGlassClip();
        if (clip != null) {
            canvas.save();
            canvas.clipPath(clip);
        }

        float stretch = Math.min(MAX_STRETCH,
                Math.abs(velocity) / density / STRETCH_SPEED_DP_PER_SECOND
                        * MAX_STRETCH);
        float drawnWidth = barWidth * (1f + stretch);
        rect.set(
                currentX - drawnWidth / 2f,
                barTop,
                currentX + drawnWidth / 2f,
                barTop + barHeight);
        canvas.drawRoundRect(rect, barHeight / 2f, barHeight / 2f, barPaint);
        canvas.drawRoundRect(rect, barHeight / 2f, barHeight / 2f, barEdgePaint);

        // Secondary indicator: always shorter than the primary bar and tucked
        // against its underside. It trails the primary bar by a small delay.
        float secondaryWidth = drawnWidth * 0.42f;
        float secondaryTop = barTop + barHeight + secondaryGap;
        float secondaryCenterX = secondaryX < -1000f ? currentX : secondaryX;
        rect.set(
                secondaryCenterX - secondaryWidth / 2f,
                secondaryTop,
                secondaryCenterX + secondaryWidth / 2f,
                secondaryTop + secondaryHeight);
        canvas.drawRoundRect(rect, secondaryHeight / 2f, secondaryHeight / 2f, secondaryPaint);
        if (clip != null) {
            canvas.restore();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(frameRunnable);
        frameScheduled = false;
    }
}
