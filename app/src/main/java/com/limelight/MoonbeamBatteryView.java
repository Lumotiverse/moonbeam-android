package com.limelight;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * Moonbeam: small battery indicator for the phone's own battery, shown in the stream's
 * top-right corner. A percentage then a battery outline whose fill follows the level.
 * Grey like the floating buttons, red below 20%.
 */
public class MoonbeamBatteryView extends View {
    private static final int NORMAL_COLOR = 0xFF808080;
    private static final int LOW_COLOR = 0xFFE53935;
    private static final int LOW_LEVEL = 20;

    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private final float bodyWidth, bodyHeight, nubWidth, nubHeight, gap, stroke, corner;
    private int level = -1;

    public MoonbeamBatteryView(Context context) {
        this(context, null);
    }

    public MoonbeamBatteryView(Context context, AttributeSet attrs) {
        super(context, attrs);
        bodyWidth = dp(20);
        bodyHeight = dp(10);
        nubWidth = dp(1.5f);
        nubHeight = dp(4);
        gap = dp(4);
        stroke = dp(1);
        corner = dp(2);

        textPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11,
                getResources().getDisplayMetrics()));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(stroke);
        fillPaint.setStyle(Paint.Style.FILL);
        setColor(NORMAL_COLOR);
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    private void setColor(int color) {
        textPaint.setColor(color);
        linePaint.setColor(color);
        fillPaint.setColor(color);
    }

    /** Battery percentage, 0 to 100. */
    public void setLevel(int level) {
        level = Math.max(0, Math.min(100, level));
        if (level == this.level) {
            return;
        }
        boolean widthChanged = String.valueOf(level).length() != String.valueOf(this.level).length();
        this.level = level;
        setColor(level < LOW_LEVEL ? LOW_COLOR : NORMAL_COLOR);
        setContentDescription(level + "%");
        if (widthChanged) {
            requestLayout();
        }
        invalidate();
    }

    private String text() {
        return level < 0 ? "" : level + "%";
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float textWidth = textPaint.measureText(text());
        Paint.FontMetrics metrics = textPaint.getFontMetrics();
        float textHeight = metrics.descent - metrics.ascent;
        int width = (int) Math.ceil(getPaddingLeft() + textWidth + gap + bodyWidth + nubWidth + getPaddingRight());
        int height = (int) Math.ceil(getPaddingTop() + Math.max(textHeight, bodyHeight) + getPaddingBottom());
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (level < 0) {
            return;
        }
        float centerY = getHeight() / 2f;

        // Percentage
        Paint.FontMetrics metrics = textPaint.getFontMetrics();
        float baseline = centerY - (metrics.ascent + metrics.descent) / 2f;
        String text = text();
        canvas.drawText(text, getPaddingLeft(), baseline, textPaint);

        // Battery outline
        float left = getPaddingLeft() + textPaint.measureText(text) + gap;
        float top = centerY - bodyHeight / 2f;
        float half = stroke / 2f;
        rect.set(left + half, top + half, left + bodyWidth - half, top + bodyHeight - half);
        canvas.drawRoundRect(rect, corner, corner, linePaint);

        // Nub
        rect.set(left + bodyWidth, centerY - nubHeight / 2f, left + bodyWidth + nubWidth, centerY + nubHeight / 2f);
        canvas.drawRect(rect, fillPaint);

        // Fill, inset from the outline
        float inset = stroke * 2;
        float innerWidth = bodyWidth - inset * 2;
        float fillWidth = innerWidth * level / 100f;
        if (fillWidth > 0) {
            rect.set(left + inset, top + inset, left + inset + fillWidth, top + bodyHeight - inset);
            canvas.drawRect(rect, fillPaint);
        }
    }
}
