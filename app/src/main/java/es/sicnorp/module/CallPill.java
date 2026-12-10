package es.sicnorp.module;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Un óvalo como el de Rechazar/Responder: la pista gris, una bolita de color dentro
 * y el nombre al lado. Tocarlo o llevar la bolita hasta la derecha lanza la acción.
 */
final class CallPill extends LinearLayout {

    private static final float COMMIT_FRACTION = 0.8f;
    private static final long RESET_DELAY_MS = 600;

    private final Runnable action;
    private final View ball;
    private final TextView label;
    private final int slop;
    private float downX;
    private boolean sliding;

    CallPill(Context context, String name, Drawable icon, int trackColor, int labelColor, Runnable action) {
        super(context);
        this.action = action;
        this.slop = ViewConfiguration.get(context).getScaledTouchSlop();

        GradientDrawable track = new GradientDrawable();
        track.setColor(trackColor);
        track.setCornerRadius(dp(100));
        setBackground(track);
        setGravity(Gravity.CENTER_VERTICAL);
        int inset = dp(8);
        setPadding(inset, inset, dp(26), inset);
        // La bolita crece al acercar el círculo; el hueco del borde le deja sitio.
        setClipChildren(false);
        setClipToPadding(false);

        ball = new View(context);
        ball.setBackground(icon);
        int size = dp(52);
        addView(ball, new LayoutParams(size, size));

        label = new TextView(context);
        label.setText(name);
        label.setTextColor(labelColor);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LayoutParams labelParams = new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.setMarginStart(dp(14));
        addView(label, labelParams);
    }

    /** Centro de la bolita en reposo, en coordenadas del padre del óvalo. */
    float ballCenterX() {
        return getX() + ball.getLeft() + ball.getWidth() / 2f;
    }

    float ballCenterY() {
        return getY() + ball.getTop() + ball.getHeight() / 2f;
    }

    void setPull(float progress) {
        float scale = 1f + 0.22f * progress;
        ball.setScaleX(scale);
        ball.setScaleY(scale);
    }

    void pulse() {
        ball.animate().scaleX(1.3f).scaleY(1.3f).setDuration(90)
                .withEndAction(() -> scaleBall(1f, 160))
                .start();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                sliding = false;
                ball.animate().cancel();
                scaleBall(0.92f, 80);
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - downX;
                if (!sliding && dx > slop) {
                    sliding = true;
                    scaleBall(1f, 80);
                }
                if (sliding) {
                    slideTo(dx);
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (sliding) {
                    finishSlide();
                    return true;
                }
                scaleBall(1f, 80);
                if (isInside(event)) {
                    action.run();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                resetSlide();
                return true;
            default:
                return true;
        }
    }

    private void slideTo(float dx) {
        float max = travel();
        float x = Math.max(0f, Math.min(dx, max));
        ball.setTranslationX(x);
        label.setAlpha(1f - Math.min(1f, x / (max * 0.6f)));
    }

    private void finishSlide() {
        float max = travel();
        if (ball.getTranslationX() < max * COMMIT_FRACTION) {
            resetSlide();
            return;
        }
        ball.animate().translationX(max).setDuration(120)
                .withEndAction(() -> {
                    pulse();
                    action.run();
                    // La pantalla se va; se deja lista por si vuelve a salir.
                    postDelayed(this::resetSlide, RESET_DELAY_MS);
                }).start();
    }

    private void resetSlide() {
        ball.animate().translationX(0f).scaleX(1f).scaleY(1f).setDuration(220)
                .setInterpolator(new OvershootInterpolator(1.1f)).start();
        label.animate().alpha(1f).setDuration(220).start();
    }

    private float travel() {
        return getWidth() - getPaddingLeft() - ball.getRight();
    }

    private boolean isInside(MotionEvent event) {
        return event.getX() >= 0 && event.getX() <= getWidth()
                && event.getY() >= 0 && event.getY() <= getHeight();
    }

    private void scaleBall(float scale, long durationMs) {
        ball.animate().scaleX(scale).scaleY(scale).setDuration(durationMs).start();
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}
