package es.sicnorp.module;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.telecom.Call;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import de.robv.android.xposed.XposedBridge;

/**
 * Los óvalos de Sicnorp y Paclonk que se pintan encima de la pantalla de llamada entrante.
 * La bolita de Sicnorp es también el destino al bajar el círculo de la barra.
 * Sigue el estilo plano de Material 3 del Teléfono de Google, en claro y en oscuro.
 */
final class SicnorpButton {

    private static final long POLL_MS = 400;
    // Gris de la pista de la barra Rechazar/Responder (medido en pantalla).
    private static final int TRACK_LIGHT = 0xFFDEE3EA;
    private static final int TRACK_DARK = 0xFF33373D;
    // Colores "primary" de Material 3 de Google, para que case con la pantalla de llamada.
    private static final int BLUE_LIGHT = 0xFF0B57D0;
    private static final int BLUE_DARK = 0xFFA8C7FA;
    private static final int ON_BLUE_DARK = 0xFF062E6F;
    private static final int YELLOW_LIGHT = 0xFFFFD600;
    private static final int YELLOW_DARK = 0xFFFFE16D;
    private static final int ON_YELLOW = 0xFF3D2F00;
    // El amarillo no se lee como texto sobre el gris claro.
    private static final int YELLOW_LABEL_LIGHT = 0xFF755B00;
    // Centro de la fila: debajo de la barra Rechazar/Responder.
    private static final float CENTER_X = 0.5f;
    private static final float CENTER_Y = 0.918f;

    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::refresh;
    private final SwipeDownGesture swipe;
    private LinearLayout view;
    private CallPill sicnorp;
    private boolean placed;
    private boolean wasRinging;

    SicnorpButton(Activity activity) {
        this.activity = activity;
        this.swipe = new SwipeDownGesture(activity, this);
    }

    /** Lo llama el hook de Activity.dispatchTouchEvent; true = el evento es nuestro. */
    boolean dispatchTouch(MotionEvent event) {
        return view != null && swipe.onTouch(event);
    }

    boolean isShowing() {
        return view != null && view.getVisibility() == View.VISIBLE && placed;
    }

    boolean contains(float x, float y) {
        return isShowing() && x >= view.getX() && x <= view.getX() + view.getWidth()
                && y >= view.getY() && y <= view.getY() + view.getHeight();
    }

    float ballCenterX() {
        return view.getX() + sicnorp.ballCenterX();
    }

    float ballCenterY() {
        return view.getY() + sicnorp.ballCenterY();
    }

    void setPull(float progress) {
        sicnorp.setPull(progress);
    }

    void pulse() {
        sicnorp.pulse();
    }

    void bringToFront() {
        if (view != null) {
            view.bringToFront();
        }
    }

    void onResume() {
        if (view == null) {
            attach();
        }
        handler.removeCallbacks(poll);
        refresh();
    }

    void onPause() {
        handler.removeCallbacks(poll);
    }

    void onDestroy() {
        handler.removeCallbacks(poll);
        if (view != null && view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
        view = null;
    }

    private void refresh() {
        updateVisibility();
        handler.postDelayed(poll, POLL_MS);
    }

    /** El sondeo solo descubre llamadas nuevas; al contestar o colgar se llama aquí al momento. */
    void updateVisibility() {
        if (view == null) {
            return;
        }
        Call call = RingingCall.find();
        boolean ringing = call != null;
        if (ringing != wasRinging) {
            if (ringing) {
                hideWhenAnswered(call);
            }
            XposedBridge.log("Sicnorp: " + (ringing ? "suena, muestro" : "no suena, oculto")
                    + " el botón en " + activity.getClass().getName());
            wasRinging = ringing;
        }
        view.setVisibility(ringing ? View.VISIBLE : View.GONE);
        if (ringing) {
            view.bringToFront();
            placeIfNeeded();
        }
    }

    // También se puede contestar desde fuera de la app, por ejemplo con unos auriculares.
    private void hideWhenAnswered(Call ringing) {
        ringing.registerCallback(new Call.Callback() {
            @Override
            public void onStateChanged(Call call, int state) {
                call.unregisterCallback(this);
                updateVisibility();
            }
        }, handler);
    }

    private void attach() {
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        view = buildView();
        view.setVisibility(View.GONE);
        XposedBridge.log("Sicnorp: botón preparado en " + activity.getClass().getName());
        decor.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        decor.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) {
                placed = false;
                placeIfNeeded();
            }
        });
    }

    private LinearLayout buildView() {
        boolean dark = (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int track = dark ? TRACK_DARK : TRACK_LIGHT;

        sicnorp = new CallPill(activity, "Sicnorp",
                dark ? new SicnorpIcon(BLUE_DARK, ON_BLUE_DARK) : new SicnorpIcon(BLUE_LIGHT, Color.WHITE),
                track, dark ? BLUE_DARK : BLUE_LIGHT,
                () -> Sicnorp.perform(activity, activity));
        sicnorp.setContentDescription("Sicnorp: ni coger ni colgar");

        CallPill paclonk = new CallPill(activity, "Paclonk",
                SicnorpIcon.facingUp(dark ? YELLOW_DARK : YELLOW_LIGHT, ON_YELLOW),
                track, dark ? YELLOW_DARK : YELLOW_LABEL_LIGHT,
                () -> Paclonk.perform(activity));
        paclonk.setContentDescription("Paclonk: colgar y devolver la llamada");

        LinearLayout row = new LinearLayout(activity);
        row.addView(sicnorp);
        LinearLayout.LayoutParams paclonkParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        paclonkParams.setMarginStart(dp(12));
        row.addView(paclonk, paclonkParams);
        return row;
    }

    private void placeIfNeeded() {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return;
        }
        View parent = (View) view.getParent();
        if (placed || parent == null || parent.getWidth() == 0 || view.getWidth() == 0) {
            if (!placed) {
                view.post(this::placeIfNeeded);
            }
            return;
        }
        view.setX(CENTER_X * parent.getWidth() - view.getWidth() / 2f);
        view.setY(CENTER_Y * parent.getHeight() - view.getHeight() / 2f);
        placed = true;
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, activity.getResources().getDisplayMetrics()));
    }
}
