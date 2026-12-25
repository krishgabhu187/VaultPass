package com.vaultpass.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Smooth animated 3x3 Pattern Lock grid (Titanium & Sapphire).
 * - Live glowing line tracks finger smoothly
 * - Dots pop/scale when selected with subtle halo rings
 * - Supports error (coral flash + auto-clear) and success (emerald flash) states
 */
public final class PatternLockView extends View {
    public interface Listener {
        void onPatternComplete(String patternCode);
    }

    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lineBloomPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ValueAnimator pulseAnim;
    private float pulsePhase = 0f;

    private final float[] cx = new float[9];
    private final float[] cy = new float[9];
    private final float[] scale = new float[9];
    private final boolean[] hit = new boolean[9];
    private final List<Integer> order = new ArrayList<>();

    private float touchX, touchY;
    private boolean dragging = false;
    private int state = 0; // 0 = normal, 1 = error, 2 = success
    private boolean inputEnabled = true;
    private int stateToken = 0;
    private Listener listener;

    private final Runnable clearTask = () -> {
        reset();
        invalidate();
    };

    public PatternLockView(Context ctx) {
        super(ctx);
        for (int i = 0; i < 9; i++) scale[i] = 1f;
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(UiHelper.dp(ctx, 2));
        lineBloomPaint.setStyle(Paint.Style.STROKE);
        lineBloomPaint.setStrokeCap(Paint.Cap.ROUND);
        lineBloomPaint.setStrokeJoin(Paint.Join.ROUND);
        lineBloomPaint.setStrokeWidth(UiHelper.dp(ctx, 11));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStrokeWidth(UiHelper.dp(ctx, 4));
    }

    private final List<ValueAnimator> dotAnims = new ArrayList<>();

    private void startPulse() {
        if (pulseAnim == null && AnimHelper.animatorsEnabled() && isAttachedToWindow()) {
            pulseAnim = ValueAnimator.ofFloat(0f, 1f);
            pulseAnim.setDuration(1100);
            pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnim.setRepeatMode(ValueAnimator.REVERSE);
            pulseAnim.addUpdateListener(a -> {
                pulsePhase = (float) a.getAnimatedValue();
                if (dragging && !order.isEmpty()) invalidate();
            });
            pulseAnim.start();
        }
    }

    private void stopPulse() {
        if (pulseAnim != null) {
            pulseAnim.cancel();
            pulseAnim = null;
        }
    }

    private void cancelDotAnims() {
        for (ValueAnimator va : dotAnims) va.cancel();
        dotAnims.clear();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) stopPulse();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) stopPulse();
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null);
        stopPulse();
        cancelDotAnims();
        super.onDetachedFromWindow();
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public void setInputEnabled(boolean enabled) {
        this.inputEnabled = enabled;
    }

    public void showError() {
        stateToken++;
        state = 1;
        inputEnabled = false;
        invalidate();
        AnimHelper.shake(this);
        handler.removeCallbacks(clearTask);
        handler.postDelayed(clearTask, 680);
    }

    public void showSuccess() {
        final int tok = ++stateToken;
        handler.removeCallbacks(clearTask);
        state = 2;
        inputEnabled = false;
        for (int k = 0; k < order.size(); k++) {
            final int idx = order.get(k);
            handler.postDelayed(() -> {
                if (!isAttachedToWindow() || tok != stateToken) return;
                if (!AnimHelper.animatorsEnabled()) {
                    scale[idx] = 1.05f;
                    invalidate();
                    return;
                }
                ValueAnimator va = ValueAnimator.ofFloat(1.0f, 1.32f, 1.05f);
                va.setDuration(260);
                va.setInterpolator(AnimHelper.EASE_OUT);
                va.addUpdateListener(a -> {
                    scale[idx] = (float) a.getAnimatedValue();
                    invalidate();
                });
                dotAnims.add(va);
                va.start();
            }, k * 35L);
        }
        invalidate();
    }

    public void reset() {
        stateToken++;
        handler.removeCallbacksAndMessages(null);
        stopPulse();
        cancelDotAnims();
        order.clear();
        for (int i = 0; i < 9; i++) {
            hit[i] = false;
            scale[i] = 1f;
        }
        dragging = false;
        state = 0;
        inputEnabled = true;
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int size = Math.min(w > 0 ? w : UiHelper.dp(getContext(), 280), UiHelper.dp(getContext(), 290));
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        float pad = Math.min(w, h) * 0.16f;
        float stepX = (w - pad * 2f) / 2f;
        float stepY = (h - pad * 2f) / 2f;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                int i = r * 3 + c;
                cx[i] = pad + c * stepX;
                cy[i] = pad + r * stepY;
            }
        }
    }

    private int activeColor() {
        if (state == 1) return UiHelper.DANGER;
        if (state == 2) return UiHelper.OK;
        return UiHelper.ACCENT_LIGHT;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int col = activeColor();

        // Draw connecting line
        if (!order.isEmpty()) {
            path.reset();
            int first = order.get(0);
            path.moveTo(cx[first], cy[first]);
            for (int k = 1; k < order.size(); k++) {
                int idx = order.get(k);
                path.lineTo(cx[idx], cy[idx]);
            }
            if (dragging) {
                path.lineTo(touchX, touchY);
            }
            lineBloomPaint.setColor((col & 0x00FFFFFF) | 0x33000000);
            canvas.drawPath(path, lineBloomPaint);
            linePaint.setColor((col & 0x00FFFFFF) | 0xDD000000);
            canvas.drawPath(path, linePaint);
        }

        float baseR = Math.min(getWidth(), getHeight()) * 0.032f;
        float ringR = Math.min(getWidth(), getHeight()) * 0.095f;
        int lastIdx = order.isEmpty() ? -1 : order.get(order.size() - 1);

        for (int i = 0; i < 9; i++) {
            if (hit[i]) {
                float extraPulse = (i == lastIdx && dragging) ? (0.14f * pulsePhase) : 0f;
                haloPaint.setColor((col & 0x00FFFFFF) | (i == lastIdx ? 0x3C000000 : 0x26000000));
                canvas.drawCircle(cx[i], cy[i], ringR * (scale[i] + extraPulse), haloPaint);
                ringPaint.setColor((col & 0x00FFFFFF) | 0x99000000);
                canvas.drawCircle(cx[i], cy[i], ringR * 0.86f * scale[i], ringPaint);
                dotPaint.setColor(col);
                canvas.drawCircle(cx[i], cy[i], baseR * 1.48f * scale[i], dotPaint);
            } else {
                ringPaint.setColor(UiHelper.STROKE_BRIGHT);
                canvas.drawCircle(cx[i], cy[i], ringR * 0.72f, ringPaint);
                dotPaint.setColor(UiHelper.TEXT_MUTED);
                canvas.drawCircle(cx[i], cy[i], baseR, dotPaint);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!inputEnabled) return false;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        touchX = event.getX();
        touchY = event.getY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                reset();
                dragging = true;
                startPulse();
                checkHit(touchX, touchY);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                checkHit(touchX, touchY);
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                dragging = false;
                stopPulse();
                reset();
                return true;
            case MotionEvent.ACTION_UP:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                dragging = false;
                stopPulse();
                if (!order.isEmpty()) {
                    StringBuilder sb = new StringBuilder(order.size());
                    for (int idx : order) sb.append(idx);
                    if (listener != null) listener.onPatternComplete(sb.toString());
                } else {
                    invalidate();
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void checkHit(float x, float y) {
        float threshold = Math.min(getWidth(), getHeight()) * 0.135f;
        for (int i = 0; i < 9; i++) {
            if (hit[i]) continue;
            float dx = x - cx[i];
            float dy = y - cy[i];
            if (dx * dx + dy * dy <= threshold * threshold) {
                // Auto-select skipped middle dot on straight lines (standard Android behavior)
                if (!order.isEmpty()) {
                    int prev = order.get(order.size() - 1);
                    int mid = middleDot(prev, i);
                    if (mid >= 0 && !hit[mid]) {
                        selectDot(mid);
                    }
                }
                selectDot(i);
            }
        }
    }

    private void selectDot(int idx) {
        hit[idx] = true;
        order.add(idx);
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if (!AnimHelper.animatorsEnabled()) {
            scale[idx] = 1f;
            invalidate();
            return;
        }
        ValueAnimator va = ValueAnimator.ofFloat(0.75f, 1.18f, 1.0f);
        va.setDuration(240);
        va.setInterpolator(AnimHelper.EASE_OUT);
        va.addUpdateListener(a -> {
            scale[idx] = (float) a.getAnimatedValue();
            invalidate();
        });
        dotAnims.add(va);
        va.start();
    }

    private static int middleDot(int a, int b) {
        int r1 = a / 3, c1 = a % 3;
        int r2 = b / 3, c2 = b % 3;
        if ((r1 + r2) % 2 == 0 && (c1 + c2) % 2 == 0) {
            int mr = (r1 + r2) / 2;
            int mc = (c1 + c2) / 2;
            int m = mr * 3 + mc;
            if (m != a && m != b) return m;
        }
        return -1;
    }
}
