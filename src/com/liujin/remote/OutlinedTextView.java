package com.liujin.remote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.Layout;
import android.util.AttributeSet;
import android.widget.TextView;

/**
 * White text with a thin dark outline. Used for the text that sits directly
 * on the full-screen illustration so it stays readable without a background
 * plate/box behind it.
 */
public class OutlinedTextView extends TextView {
    private float outlineWidthPx;
    private int outlineColor = Color.BLACK;

    public OutlinedTextView(Context context) {
        this(context, null);
    }

    public OutlinedTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
        outlineWidthPx = 1.2f * getResources().getDisplayMetrics().density;
    }

    public void setOutlineWidthDp(float dp) {
        outlineWidthPx = dp * getResources().getDisplayMetrics().density;
        invalidate();
    }

    public void setOutlineColor(int color) {
        outlineColor = color;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Layout layout = getLayout();
        if (layout == null) {
            super.onDraw(canvas);
            return;
        }
        Paint paint = getPaint();
        int fillColor = getCurrentTextColor();
        Paint.Style style = paint.getStyle();
        float strokeWidth = paint.getStrokeWidth();
        Paint.Join join = paint.getStrokeJoin();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(outlineWidthPx);
        paint.setColor(outlineColor);
        // Layout.draw() uses the paint as-is; TextView.onDraw() would reset the
        // color/style, so the outline pass is drawn explicitly.
        canvas.save();
        canvas.translate(getCompoundPaddingLeft(), getExtendedPaddingTop());
        layout.draw(canvas);
        canvas.restore();
        paint.setStyle(style);
        paint.setStrokeJoin(join);
        paint.setStrokeWidth(strokeWidth);
        paint.setColor(fillColor);
        super.onDraw(canvas);
    }
}
