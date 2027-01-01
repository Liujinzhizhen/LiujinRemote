package com.liujin.remote;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * Full-screen "cover" image with a configurable crop focus. The bitmap always
 * fills the whole view; focusX/focusY pick which part survives the crop.
 */
public class CoverImageView extends View {
    private final Paint paint = new Paint(
            Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final RectF destination = new RectF();
    private Bitmap bitmap;
    private float focusX = 0.04f;
    private float focusY = 0.12f;

    public CoverImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public void setImageResource(int resourceId) {
        clearImage();
        bitmap = BitmapFactory.decodeResource(getResources(), resourceId);
        invalidate();
    }

    /** Install an already prepared screen-sized bitmap without decoding on the UI thread. */
    public void setBitmap(Bitmap prepared) {
        if (bitmap != null && bitmap != prepared && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
        bitmap = prepared;
        invalidate();
    }

    /** Release the full-size page bitmap while this page is not visible. */
    public void clearImage() {
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
        bitmap = null;
        invalidate();
    }

    /** 0 = crop from the left/top edge, 1 = crop from the right/bottom edge. */
    public void setFocus(float x, float y) {
        focusX = Math.max(0f, Math.min(1f, x));
        focusY = Math.max(0f, Math.min(1f, y));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bitmap == null || bitmap.isRecycled() || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        float viewWidth = getWidth();
        float viewHeight = getHeight();
        float bitmapWidth = bitmap.getWidth();
        float bitmapHeight = bitmap.getHeight();
        float scale = Math.max(viewWidth / bitmapWidth, viewHeight / bitmapHeight);
        float drawWidth = bitmapWidth * scale;
        float drawHeight = bitmapHeight * scale;
        float left = (viewWidth - drawWidth) * focusX;
        float top = (viewHeight - drawHeight) * focusY;
        destination.set(left, top, left + drawWidth, top + drawHeight);
        canvas.drawBitmap(bitmap, null, destination, paint);
    }
}
