package com.mzy.osschat;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Three dots that bounce in sequence while the model is thinking. */
public class TypingDotsView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator animator;
    private float phase = 0f;
    private boolean active = false;

    public TypingDotsView(Context context) {
        super(context);
        init();
    }

    public TypingDotsView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public TypingDotsView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        paint.setColor(0xFF4D6BFE);
        setWillNotDraw(false);
    }

    public void setActive(boolean value) {
        active = value;
        if (value) {
            if (isAttachedToWindow()) start();
        } else {
            stop();
            phase = 0f;
            invalidate();
        }
    }

    private void start() {
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
            animator.setDuration(900);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
        }
        if (!animator.isStarted()) animator.start();
    }

    private void stop() {
        if (animator != null && animator.isStarted()) animator.cancel();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (active) start();
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float radius = 3.1f * density;
        float gap = 7.2f * density;
        float centerY = getHeight() / 2f;
        float startX = radius + density;
        for (int i = 0; i < 3; i++) {
            float wave = (float) Math.sin(phase + i * 0.9f);
            float lift = Math.max(0f, wave) * 3.0f * density;
            int alpha = (int) (255 * (0.35f + 0.65f * Math.max(0f, wave)));
            paint.setAlpha(active ? alpha : 90);
            canvas.drawCircle(startX + i * gap, centerY - lift, radius, paint);
        }
    }
}
