package com.limelight;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * Moonbeam: small battery indicator for the phone's own battery, shown in the stream's
 * top-right corner: a battery outline whose fill follows the level. Grey like the floating
 * buttons, red below 20%. The view keeps the width it had with a "100%" label after the icon,
 * so the icon's left edge stays put in the right-aligned spot.
 */
public class MoonbeamBatteryView extends View {
    private static final int NORMAL_COLOR = 0xFF808080;
    private static final int LOW_COLOR = 0xFFE53935;
    private static final int LOW_LEVEL = 20;

    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Paint boltEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bolt = new Path();
    private boolean charging;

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
        // Dark edge so the bolt shows over the fill and over a light stream
        boltEdgePaint.setStyle(Paint.Style.STROKE);
        boltEdgePaint.setStrokeWidth(dp(1));
        boltEdgePaint.setStrokeJoin(Paint.Join.ROUND);
        boltEdgePaint.setColor(0xCC000000);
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

    /** Shows a lightning bolt over the battery while it's charging. */
    public void setCharging(boolean charging) {
        if (charging != this.charging) {
            this.charging = charging;
            invalidate();
        }
    }

    /** Battery percentage, 0 to 100. */
    public void setLevel(int level) {
        level = Math.max(0, Math.min(100, level));
        if (level == this.level) {
            return;
        }
        this.level = level;
        setColor(level < LOW_LEVEL ? LOW_COLOR : NORMAL_COLOR);
        setContentDescription(level + "%");
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // Fixed width (as if "100%" followed the icon) so the icon never moves
        float textWidth = textPaint.measureText("100%");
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

        // Battery outline, at the left of the view
        float left = getPaddingLeft();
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

        if (charging) {
            // Lightning bolt like a Z tipped on its side and stretched, a little taller
            // than the battery so it stands out
            float w = bodyWidth, h = bodyHeight;
            bolt.reset();
            bolt.moveTo(left + 0.64f * w, top - 0.22f * h);
            bolt.lineTo(left + 0.28f * w, top + 0.58f * h);
            bolt.lineTo(left + 0.50f * w, top + 0.58f * h);
            bolt.lineTo(left + 0.36f * w, top + 1.22f * h);
            bolt.lineTo(left + 0.74f * w, top + 0.40f * h);
            bolt.lineTo(left + 0.52f * w, top + 0.40f * h);
            bolt.close();
            canvas.drawPath(bolt, fillPaint);
            canvas.drawPath(bolt, boltEdgePaint);
        }
    }
}
