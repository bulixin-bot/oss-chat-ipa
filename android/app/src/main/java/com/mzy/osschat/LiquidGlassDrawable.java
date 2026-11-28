package com.mzy.osschat;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.view.animation.LinearInterpolator;

/** Animated translucent colour field behind the glass surfaces. */
public class LiquidGlassDrawable extends Drawable implements Animatable {
    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator animator;
    private float phase = 0f;
    private boolean running = false;
    private int lastWidth = -1;
    private int lastHeight = -1;

    private static final int[] BLOB_COLORS = {
            0x664D6BFE, 0x558B5CF6, 0x4422D3EE, 0x3DF472B6
    };

    @Override public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        if (b.width() != lastWidth || b.height() != lastHeight) {
            rebuildShaders(b.width(), b.height());
        }
        canvas.drawRect(b, basePaint);

        float min = Math.min(b.width(), b.height());
        for (int i = 0; i < BLOB_COLORS.length; i++) {
            float speed = 0.55f + i * 0.13f;
            float cx = b.width() * (0.16f + i * 0.24f)
                    + (float) Math.sin(phase * speed + i * 1.7f) * b.width() * 0.17f;
            float cy = b.height() * (0.20f + i * 0.18f)
                    + (float) Math.cos(phase * (speed * 0.8f) + i * 1.3f) * b.height() * 0.15f;
            float radius = min * (0.42f + (i % 2) * 0.10f);
            RadialGradient shader = new RadialGradient(cx, cy, radius,
                    new int[]{BLOB_COLORS[i], BLOB_COLORS[i] & 0x00FFFFFF}, new float[]{0f, 1f},
                    Shader.TileMode.CLAMP);
            blobPaint.setShader(shader);
            canvas.drawCircle(cx, cy, radius, blobPaint);
        }
        blobPaint.setShader(null);
        canvas.drawRect(b, glossPaint);
    }

    private void rebuildShaders(int w, int h) {
        lastWidth = w;
        lastHeight = h;
        basePaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFF07080C, 0xFF0C1220, 0xFF080B12},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        glossPaint.setShader(new LinearGradient(0, 0, w * 0.62f, h * 0.50f,
                new int[]{0x12FFFFFF, 0x00FFFFFF},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override public void start() {
        if (running) return;
        running = true;
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
            animator.setDuration(9000);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidateSelf();
            });
        }
        animator.start();
    }

    @Override public void stop() {
        running = false;
        if (animator != null) animator.cancel();
    }

    @Override public boolean isRunning() { return running; }

    @Override public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (visible) start();
        else stop();
        return changed;
    }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter colorFilter) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
