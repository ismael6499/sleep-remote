package com.nitsutech.sleepremote.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.nitsutech.sleepremote.R;

import java.util.Locale;

/**
 * Horizontal pill slider for Wear OS that disambiguates horizontal drags from
 * vertical ScrollView gestures cleanly.
 */
public class HorizontalSliderView extends View {

    public interface OnSliderChangeListener {
        void onChanging(int value);
        void onCommit(int value);
    }

    private int minValue = 0;
    private int maxValue = 100;
    private int currentValue = 100;

    private float downX = 0f;
    private float downY = 0f;
    private boolean decidedHorizontal = false;
    private boolean decidedVertical = false;
    private final int touchSlop;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final RectF fillRect = new RectF();

    private OnSliderChangeListener listener;

    public HorizontalSliderView(Context context) {
        this(context, null);
    }

    public HorizontalSliderView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public HorizontalSliderView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        float density = context.getResources().getDisplayMetrics().density;
        float scaledDensity = context.getResources().getDisplayMetrics().scaledDensity;

        trackPaint.setColor(ContextCompat.getColor(context, R.color.wear_card));
        trackPaint.setStyle(Paint.Style.FILL);

        borderPaint.setColor(0xFF243152);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1f * density);

        fillPaint.setColor(ContextCompat.getColor(context, R.color.wear_teal));
        fillPaint.setStyle(Paint.Style.FILL);

        thumbPaint.setColor(ContextCompat.getColor(context, R.color.wear_text));
        thumbPaint.setStyle(Paint.Style.FILL);

        textPaint.setColor(ContextCompat.getColor(context, R.color.wear_text));
        textPaint.setTextSize(13f * scaledDensity);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
    }

    public void setRange(int min, int max) {
        this.minValue = min;
        this.maxValue = Math.max(min + 1, max);
        this.currentValue = clamp(this.currentValue);
        invalidate();
    }

    public void setValue(int value) {
        int clamped = clamp(value);
        if (this.currentValue != clamped) {
            this.currentValue = clamped;
            invalidate();
        }
    }

    public int getValue() {
        return currentValue;
    }

    public boolean isDragging() {
        return decidedHorizontal;
    }

    public void setOnSliderChangeListener(OnSliderChangeListener listener) {
        this.listener = listener;
    }

    private int clamp(int val) {
        return Math.max(minValue, Math.min(maxValue, val));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float density = getResources().getDisplayMetrics().density;
        float pad = 2f * density;
        float radius = (h - pad * 2f) / 2f;
        trackRect.set(pad, pad, w - pad, h - pad);
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint);
        canvas.drawRoundRect(trackRect, radius, radius, borderPaint);

        float ratio = (float) (currentValue - minValue) / (float) (maxValue - minValue);
        float thumbRadius = Math.max(8f * density, (h - pad * 2f) * 0.34f);
        float minFillX = pad + thumbRadius * 2f;
        float fillRight = Math.max(minFillX, pad + ratio * (w - pad * 2f));

        if (currentValue > minValue) {
            canvas.save();
            fillRect.set(pad, pad, fillRight, h - pad);
            canvas.clipRect(fillRect);
            canvas.drawRoundRect(trackRect, radius, radius, fillPaint);
            canvas.restore();
        }

        float thumbX = Math.max(pad + thumbRadius + 2f * density,
                Math.min(w - pad - thumbRadius - 2f * density, pad + ratio * (w - pad * 2f)));
        float cy = h / 2f;
        canvas.drawCircle(thumbX, cy, thumbRadius, thumbPaint);

        String label = String.format(Locale.US, "%d%%", currentValue);
        textPaint.setColor(ContextCompat.getColor(getContext(),
                ratio > 0.55f ? R.color.wear_bg : R.color.wear_text));
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textY = cy - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(label, w / 2f, textY, textPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                decidedHorizontal = false;
                decidedVertical = false;
                return true;

            case MotionEvent.ACTION_MOVE:
                if (!decidedHorizontal && !decidedVertical) {
                    float dx = Math.abs(event.getX() - downX);
                    float dy = Math.abs(event.getY() - downY);
                    if (dx > touchSlop && dx > dy) {
                        decidedHorizontal = true;
                        if (getParent() != null) {
                            getParent().requestDisallowInterceptTouchEvent(true);
                        }
                    } else if (dy > touchSlop) {
                        decidedVertical = true;
                        return false;
                    }
                }
                if (decidedHorizontal) {
                    updateFromTouchX(event.getX());
                    return true;
                }
                return false;

            case MotionEvent.ACTION_UP:
                if (!decidedVertical) {
                    updateFromTouchX(event.getX());
                    if (listener != null) {
                        listener.onCommit(currentValue);
                    }
                    performClick();
                }
                decidedHorizontal = false;
                decidedVertical = false;
                return true;

            case MotionEvent.ACTION_CANCEL:
                decidedHorizontal = false;
                decidedVertical = false;
                return false;

            default:
                return super.onTouchEvent(event);
        }
    }

    private void updateFromTouchX(float x) {
        float w = Math.max(1f, getWidth());
        float density = getResources().getDisplayMetrics().density;
        float pad = 8f * density;
        float usable = Math.max(1f, w - pad * 2f);
        float ratio = Math.max(0f, Math.min(1f, (x - pad) / usable));
        int next = clamp(Math.round(minValue + ratio * (maxValue - minValue)));
        if (next != currentValue) {
            currentValue = next;
            invalidate();
            if (listener != null) {
                listener.onChanging(currentValue);
            }
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
