package com.zorvexa.imusic.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.os.Build;
import android.os.PowerManager;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Modern glass-sheen ShimmerFrameLayout that renders a smooth, eased diagonal
 * light sweep over its child skeleton views while visible.
 */
public class ShimmerFrameLayout extends FrameLayout {

    private static final long SHIMMER_DURATION_MS = 1450L;

    private final Paint shimmerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix shaderMatrix = new Matrix();

    private ValueAnimator animator;
    private LinearGradient shimmerGradient;
    private float animatedProgress = 0f;
    private int lastWidth = -1;
    private int lastHeight = -1;

    public ShimmerFrameLayout(@NonNull Context context) {
        super(context);
        init();
    }

    public ShimmerFrameLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ShimmerFrameLayout(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        shimmerPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0 && (w != lastWidth || h != lastHeight)) {
            lastWidth = w;
            lastHeight = h;
            shimmerGradient = new LinearGradient(
                    0f, 0f, w * 0.72f, h * 0.30f,
                    new int[]{
                            Color.TRANSPARENT,
                            0x0BFFFFFF,
                            0x24FFFFFF,
                            0x5CFFFFFF,
                            0x24FFFFFF,
                            0x0BFFFFFF,
                            Color.TRANSPARENT
                    },
                    new float[]{0f, 0.22f, 0.38f, 0.50f, 0.62f, 0.78f, 1f},
                    Shader.TileMode.CLAMP
            );
            shimmerPaint.setShader(shimmerGradient);
        }
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0 || shimmerGradient == null || animator == null || !animator.isRunning()) {
            super.dispatchDraw(canvas);
            return;
        }

        int saveCount = canvas.saveLayer(0f, 0f, width, height, null);
        super.dispatchDraw(canvas);

        float startX = -width * 0.95f;
        float endX = width * 1.55f;
        float dx = startX + (endX - startX) * animatedProgress;
        shaderMatrix.setTranslate(dx, 0f);
        shimmerGradient.setLocalMatrix(shaderMatrix);
        canvas.drawRect(0f, 0f, width, height, shimmerPaint);

        canvas.restoreToCount(saveCount);
    }

    public void startShimmer() {
        if (!shouldAnimateShimmer()) {
            stopShimmer();
            return;
        }
        if (animator != null && animator.isRunning()) {
            return;
        }
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(SHIMMER_DURATION_MS);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f));
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(@NonNull ValueAnimator animation) {
                    animatedProgress = (float) animation.getAnimatedValue();
                    invalidate();
                }
            });
        }
        animator.start();
    }

    private boolean shouldAnimateShimmer() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled()) {
            return false;
        }
        PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
        return pm == null || !pm.isPowerSaveMode();
    }

    public void stopShimmer() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    private void updateShimmerState() {
        if (isAttachedToWindow() && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE) {
            startShimmer();
        } else {
            stopShimmer();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateShimmerState();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopShimmer();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateShimmerState();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateShimmerState();
    }
}
