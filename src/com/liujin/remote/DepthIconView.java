package com.liujin.remote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.widget.ImageView;

/**
 * A normal 2D vector icon with a very light offset highlight and shadow.
 * The icon itself stays a flat 2D drawing; the tiny raised edge gives it a
 * subtle three-dimensional feel without changing the artwork.
 */
public class DepthIconView extends ImageView {
    private final float density;
    private final Rect iconRect = new Rect();
    private Drawable shadowDrawable;
    private Drawable highlightDrawable;

    public DepthIconView(Context context) {
        this(context, null);
    }

    public DepthIconView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        prepareDepthDrawables();
    }

    private void prepareDepthDrawables() {
        Drawable source = getDrawable();
        if (source == null) {
            return;
        }
        Drawable.ConstantState state = source.getConstantState();
        if (state == null) {
            return;
        }
        shadowDrawable = state.newDrawable(getResources()).mutate();
        highlightDrawable = state.newDrawable(getResources()).mutate();
        shadowDrawable.setTint(Color.argb(70, 0, 0, 0));
        highlightDrawable.setTint(Color.argb(48, 255, 255, 255));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Drawable source = getDrawable();
        if (source == null || shadowDrawable == null || highlightDrawable == null) {
            super.onDraw(canvas);
            return;
        }
        int left = getPaddingLeft();
        int top = getPaddingTop();
        int right = getWidth() - getPaddingRight();
        int bottom = getHeight() - getPaddingBottom();
        if (right <= left || bottom <= top) {
            return;
        }
        iconRect.set(left, top, right, bottom);

        int highlightX = Math.round(-0.6f * density);
        int highlightY = Math.round(-0.8f * density);
        highlightDrawable.setBounds(
                iconRect.left + highlightX, iconRect.top + highlightY,
                iconRect.right + highlightX, iconRect.bottom + highlightY);
        highlightDrawable.draw(canvas);

        int shadowX = Math.round(0.9f * density);
        int shadowY = Math.round(1.3f * density);
        shadowDrawable.setBounds(
                iconRect.left + shadowX, iconRect.top + shadowY,
                iconRect.right + shadowX, iconRect.bottom + shadowY);
        shadowDrawable.draw(canvas);

        // Draw the original flat 2D icon on top.
        source.setBounds(iconRect);
        source.draw(canvas);
    }
}
