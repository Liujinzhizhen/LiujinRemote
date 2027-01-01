package com.liujin.remote;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.SparseArray;
import android.view.View;
import android.widget.LinearLayout;

/**
 * Light gray frosted "liquid glass" container similar to the bottom navigation
 * bar in Blue River Toolbox. The page artwork is blurred and aligned underneath
 * a neutral light-gray frosted layer, with a soft top highlight and glass rim.
 */
public class LiquidGlassView extends LinearLayout {
    public enum Shape { PILL, SQUIRCLE, OVAL }

    private static final float SQUIRCLE_EXPONENT = 2.5f;
    private static final SparseArray<Bitmap> BLURRED_CACHE = new SparseArray<>();

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final Rect sourceRect = new Rect();
    private final RectF destinationRect = new RectF();
    private final int[] backdropLocation = new int[2];
    private final int[] selfLocation = new int[2];

    private View backdropView;
    private Bitmap blurredBitmap;
    private float focusX = 0.04f;
    private float focusY = 0.12f;
    private Shape shape = Shape.PILL;
    private int lastGradientHeight = -1;
    private float baseInset;
    private float baseInsetX;
    private float bulgeCenterX;
    private float bulgeHalfWidth;
    private float bulgeHeight;
    private float bulgeCornerRadius;
    public LiquidGlassView(Context context) {
        this(context, null);
    }

    public LiquidGlassView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        float density = getResources().getDisplayMetrics().density;
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(density * 1.0f);
        strokePaint.setColor(0x80FFFFFF);
        innerStrokePaint.setStyle(Paint.Style.STROKE);
        innerStrokePaint.setStrokeWidth(density * 1.0f);
        innerStrokePaint.setColor(0x33FFFFFF);
        tintPaint.setStyle(Paint.Style.FILL);
        sheenPaint.setStyle(Paint.Style.FILL);
        glossPaint.setStyle(Paint.Style.FILL);
        // Blue River style: a mostly light frosted gray layer, with the page
        // artwork showing through as a soft, low-contrast blurred texture.
        bitmapPaint.setAlpha(140);
    }

    public void setBackdrop(View backdrop, float focusX, float focusY) {
        setBackdrop(backdrop, focusX, focusY, R.drawable.page_bg_glass);
    }

    public void setBackdrop(View backdrop, float focusX, float focusY,
                            int blurredResource) {
        this.backdropView = backdrop;
        this.focusX = focusX;
        this.focusY = focusY;
        synchronized (BLURRED_CACHE) {
            Bitmap cached = BLURRED_CACHE.get(blurredResource);
            if (cached == null || cached.isRecycled()) {
                cached = BitmapFactory.decodeResource(getResources(), blurredResource);
                BLURRED_CACHE.put(blurredResource, cached);
            }
            blurredBitmap = cached;
        }
        invalidate();
    }

    /** Warm the small blurred glass textures off the UI thread. */
    public static void preloadBlurred(Context context, int... resourceIds) {
        for (int resourceId : resourceIds) {
            synchronized (BLURRED_CACHE) {
                Bitmap cached = BLURRED_CACHE.get(resourceId);
                if (cached == null || cached.isRecycled()) {
                    cached = BitmapFactory.decodeResource(context.getResources(), resourceId);
                    if (cached != null) {
                        BLURRED_CACHE.put(resourceId, cached);
                    }
                }
            }
        }
    }

    public void setShape(Shape shape) {
        this.shape = shape;
        invalidate();
    }

    public Shape getShape() {
        return shape;
    }

    /** Vertical padding reserved around the actual glass band. */
    public void setBaseInset(float inset) {
        baseInset = Math.max(0f, inset);
        lastGradientHeight = -1;
        invalidate();
    }

    public float getBaseInset() {
        return baseInset;
    }

    public float getContentHeight() {
        return Math.max(0f, getHeight() - baseInset * 2f);
    }

    /** Horizontal padding reserved around the actual glass band. */
    public void setBaseInsetX(float inset) {
        baseInsetX = Math.max(0f, inset);
        lastGradientHeight = -1;
        invalidate();
    }

    public float getBaseInsetX() {
        return baseInsetX;
    }

    public float getContentWidth() {
        return Math.max(0f, getWidth() - baseInsetX * 2f);
    }

    /**
     * Raises a horizontal rounded-rectangle band around a local X position.
     * The caller reserves padding with {@link #setBaseInset} and
     * {@link #setBaseInsetX} so the raised band stays inside the view.
     */
    public void setBulge(float centerX, float halfWidth, float extraHeight,
                         float cornerRadius) {
        bulgeCenterX = centerX;
        bulgeHalfWidth = halfWidth;
        bulgeHeight = Math.max(0f, extraHeight);
        bulgeCornerRadius = Math.max(0f, cornerRadius);
        invalidate();
    }

    /** Stops the raised shape when the indicator leaves this glass frame. */
    public void retireBulge() {
        if (bulgeHeight <= 0.01f && bulgeHalfWidth <= 0.01f) {
            return;
        }
        bulgeHeight = 0f;
        bulgeHalfWidth = 0f;
        bulgeCornerRadius = 0f;
        invalidate();
    }

    private void ensureGradients(int contentHeight) {
        if (contentHeight == lastGradientHeight) {
            return;
        }
        lastGradientHeight = contentHeight;
        float top = baseInset;
        // Light gray frosted wash, close to Blue River Toolbox's navigation bar.
        tintPaint.setShader(new LinearGradient(
                0f, top, 0f, top + contentHeight,
                new int[]{0xB8F5F5F5, 0xC4E5E5E5},
                null, Shader.TileMode.CLAMP));
        sheenPaint.setShader(new LinearGradient(
                0f, top, 0f, top + contentHeight * 0.58f,
                0x33FFFFFF, 0x00FFFFFF,
                Shader.TileMode.CLAMP));
    }

    private Path buildSquirclePath(float left, float top, float right, float bottom) {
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

    @Override
    protected void onDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        float contentTop = baseInset;
        float contentBottom = height - baseInset;
        float contentLeft = baseInsetX;
        float contentRight = width - baseInsetX;
        float contentWidth = contentRight - contentLeft;
        float contentHeight = contentBottom - contentTop;
        if (contentWidth <= 0f || contentHeight <= 0f) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;

        clipPath.set(buildGlassPath(0f));

        canvas.save();
        canvas.clipPath(clipPath);
        float extraHeight = bulgeHeight;
        boolean drewBackdrop = false;
        if (blurredBitmap != null && backdropView != null
                && backdropView.getWidth() > 0 && backdropView.getHeight() > 0) {
            backdropView.getLocationInWindow(backdropLocation);
            getLocationInWindow(selfLocation);
            float backdropWidth = backdropView.getWidth();
            float backdropHeight = backdropView.getHeight();
            float blurredWidth = blurredBitmap.getWidth();
            float blurredHeight = blurredBitmap.getHeight();
            float scale = Math.max(backdropWidth / blurredWidth, backdropHeight / blurredHeight);
            float drawnWidth = blurredWidth * scale;
            float drawnHeight = blurredHeight * scale;
            float offsetX = (backdropWidth - drawnWidth) * focusX;
            float offsetY = (backdropHeight - drawnHeight) * focusY;
            float left = selfLocation[0] - backdropLocation[0];
            float top = selfLocation[1] - backdropLocation[1] + contentTop;
            sourceRect.set(
                    Math.round((left - offsetX) / scale),
                    Math.round((top - extraHeight - offsetY) / scale),
                    Math.round((left + width - offsetX) / scale),
                    Math.round((top + contentHeight + extraHeight - offsetY) / scale));
            destinationRect.set(0f, contentTop - extraHeight,
                    width, contentBottom + extraHeight);
            canvas.drawBitmap(blurredBitmap, sourceRect, destinationRect, bitmapPaint);
            drewBackdrop = true;
        }
        if (!drewBackdrop) {
            canvas.drawColor(0xB3E8E8E8);
        }

        ensureGradients(Math.round(contentHeight));
        canvas.drawRect(0f, contentTop - extraHeight,
                width, contentBottom + extraHeight, tintPaint);
        canvas.drawRect(0f, contentTop - extraHeight,
                width, contentBottom + extraHeight, sheenPaint);

        if (shape != Shape.PILL) {
            float glossX = contentLeft + contentWidth * 0.32f;
            float glossY = contentTop + contentHeight * 0.26f;
            float glossRadius = contentHeight * 0.58f;
            glossPaint.setShader(new RadialGradient(
                    glossX, glossY, glossRadius,
                    0x4DFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawCircle(glossX, glossY, glossRadius, glossPaint);
        }
        canvas.restore();

        float inset = density * 0.5f;
        canvas.drawPath(buildGlassPath(inset), strokePaint);
        float innerInset = inset + density * 2f;
        canvas.drawPath(buildGlassPath(innerInset), innerStrokePaint);
    }

    private Path buildGlassPath(float inset) {
        int width = getWidth();
        int height = getHeight();
        Path path = new Path();
        float left = baseInsetX + inset;
        float contentTop = baseInset;
        float contentBottom = height - baseInset;
        float top = contentTop + inset;
        float right = width - baseInsetX - inset;
        float bottom = contentBottom - inset;
        if (shape == Shape.OVAL) {
            path.addOval(left, top, right, bottom, Path.Direction.CW);
        } else if (shape == Shape.SQUIRCLE) {
            path.set(buildSquirclePath(left, top, right, bottom));
        } else {
            float radius = Math.max(0f, (bottom - top) / 2f);
            path.addRoundRect(left, top, right, bottom, radius, radius, Path.Direction.CW);
        }
        if (bulgeHeight > 0.01f && bulgeHalfWidth > 0.01f) {
            path.op(buildBulgePath(inset), Path.Op.UNION);
        }
        return path;
    }

    private Path buildBulgePath(float insetFromPlatform) {
        int height = getHeight();
        float contentTop = baseInset;
        float contentBottom = height - baseInset;
        float halfWidth = Math.max(0f, bulgeHalfWidth - insetFromPlatform);
        float left = bulgeCenterX - halfWidth;
        float right = bulgeCenterX + halfWidth;
        float top = contentTop - bulgeHeight + insetFromPlatform;
        float bottom = contentBottom + bulgeHeight - insetFromPlatform;
        Path bulge = new Path();
        if (right <= left || bottom <= top) {
            return bulge;
        }
        float corner = Math.max(0f, Math.min(
                bulgeCornerRadius - insetFromPlatform,
                Math.min((right - left) / 2f, (bottom - top) / 2f)));
        bulge.addRoundRect(left, top, right, bottom,
                corner, corner, Path.Direction.CW);
        return bulge;
    }

}
