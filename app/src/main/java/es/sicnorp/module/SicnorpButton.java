package es.sicnorp.module;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.telecom.Call;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import de.robv.android.xposed.XposedBridge;

/** Sicnorp and Paclonk buttons drawn over the incoming call screen. */
final class SicnorpButton {

    private static final long POLL_MS = 400;
    private static final int TRACK_LIGHT = 0xFFDEE3EA;
    private static final int TRACK_DARK = 0xFF33373D;
    private static final int BLUE_LIGHT = 0xFF0B57D0;
    private static final int BLUE_DARK = 0xFFA8C7FA;
    private static final int ON_BLUE_DARK = 0xFF062E6F;
    private static final int YELLOW_LIGHT = 0xFFFFD600;
    private static final int YELLOW_DARK = 0xFFFFE16D;
    private static final int ON_YELLOW = 0xFF3D2F00;
    // Yellow text is unreadable on the light track.
    private static final int YELLOW_LABEL_LIGHT = 0xFF755B00;
    private static final int TEXT_LIGHT = 0xFF1F1F1F;
    private static final int TEXT_DARK = 0xFFE3E3E3;
    private static final float CENTER_X = 0.5f;
    private static final float CENTER_Y = 0.918f;
    private static final String SICNORP_DESCRIPTION = "Sicnorp: ni coger ni colgar";
    private static final String PACLONK_DESCRIPTION = "Paclonk: colgar y devolver la llamada";

    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::refresh;
    private final ViewTreeObserver.OnGlobalLayoutListener fitOnLayout = this::fitToScreen;
    private final SwipeDownGesture swipe;
    private ViewGroup view;
    private CallPill sicnorp;
    private boolean isRound;
    private boolean hasSlider;
    private boolean wasRinging;

    SicnorpButton(Activity activity) {
        this.activity = activity;
        this.swipe = new SwipeDownGesture(activity, this);
    }

    /** Returns true if the event must not reach the call app. */
    boolean dispatchTouch(MotionEvent event) {
        return hasSlider && view != null && swipe.onTouch(event);
    }

    boolean isShowing() {
        return view != null && view.getVisibility() == View.VISIBLE && view.getWidth() > 0;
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
        if (view == null) {
            return;
        }
        decor().getViewTreeObserver().removeOnGlobalLayoutListener(fitOnLayout);
        decor().removeView(view);
        view = null;
    }

    private void refresh() {
        updateVisibility();
        handler.postDelayed(poll, POLL_MS);
    }

    /** Polling only finds new calls; answering and declining must call this right away. */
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
            // Also requests a layout pass, which triggers fitToScreen().
            view.bringToFront();
        }
    }

    // Calls can also be answered outside the app, for example from a headset.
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
        ViewGroup decor = decor();
        view = buildPills();
        view.setVisibility(View.GONE);
        XposedBridge.log("Sicnorp: botón preparado en " + activity.getClass().getName());
        decor.addView(view, wrapContent());
        decor.getViewTreeObserver().addOnGlobalLayoutListener(fitOnLayout);
    }

    private void fitToScreen() {
        if (!isShowing()) {
            return;
        }
        CallScreen screen = CallScreen.read(decor(), view);
        CallScreen.RoundPair answerButtons = screen.findAnswerButtons();
        hasSlider = answerButtons == null && screen.hasLabelsOnBothSides();
        if (answerButtons != null) {
            placeRoundButtons(screen, answerButtons);
        } else if (!isRound) {
            placePills(screen);
        }
    }

    private void placePills(CallScreen screen) {
        int left = Math.round(CENTER_X * decor().getWidth() - view.getWidth() / 2f);
        int top = Math.round(CENTER_Y * decor().getHeight() - view.getHeight() / 2f);
        Rect wanted = new Rect(left, top, left + view.getWidth(), top + view.getHeight());
        view.setX(left);
        view.setY(screen.findFreeTop(wanted, dp(8)));
    }

    private void placeRoundButtons(CallScreen screen, CallScreen.RoundPair answerButtons) {
        Rect left = answerButtons.left();
        Rect right = answerButtons.right();
        if (!isRound) {
            decor().removeView(view);
            view = buildRoundButtons(left.width(), screen.labelColorNear(left.top));
            decor().addView(view, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            isRound = true;
        }
        int margin = dp(24);
        int bottom = left.top - margin;
        int height = view.getChildAt(0).getMeasuredHeight();
        int top = screen.findFreeTop(new Rect(left.left, bottom - height, right.right, bottom), margin);
        moveTo(view.getChildAt(0), left.centerX(), top);
        moveTo(view.getChildAt(1), right.centerX(), top);
    }

    // Uses translation: changing margins would request a layout pass from inside another one.
    private static void moveTo(View button, int centerX, int top) {
        button.setX(centerX - button.getMeasuredWidth() / 2f);
        button.setY(top);
    }

    private LinearLayout buildPills() {
        boolean dark = isDark();
        int track = dark ? TRACK_DARK : TRACK_LIGHT;

        sicnorp = new CallPill(activity, "Sicnorp", sicnorpIcon(),
                track, dark ? BLUE_DARK : BLUE_LIGHT,
                () -> Sicnorp.perform(activity, activity));
        sicnorp.setContentDescription(SICNORP_DESCRIPTION);

        CallPill paclonk = new CallPill(activity, "Paclonk", paclonkIcon(),
                track, dark ? YELLOW_DARK : YELLOW_LABEL_LIGHT,
                () -> Paclonk.perform(activity));
        paclonk.setContentDescription(PACLONK_DESCRIPTION);

        LinearLayout row = new LinearLayout(activity);
        row.addView(sicnorp);
        LinearLayout.LayoutParams paclonkParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        paclonkParams.setMarginStart(dp(12));
        row.addView(paclonk, paclonkParams);
        return row;
    }

    private FrameLayout buildRoundButtons(int size, Integer nearbyLabelColor) {
        int themeTextColor = isDark() ? TEXT_DARK : TEXT_LIGHT;
        int textColor = nearbyLabelColor == null ? themeTextColor : nearbyLabelColor;
        FrameLayout overlay = new FrameLayout(activity);
        overlay.addView(new RoundCallButton(activity, "Sicnorp", SICNORP_DESCRIPTION, sicnorpIcon(),
                size, textColor, () -> Sicnorp.perform(activity, activity)), wrapContent());
        overlay.addView(new RoundCallButton(activity, "Paclonk", PACLONK_DESCRIPTION, paclonkIcon(),
                size, textColor, () -> Paclonk.perform(activity)), wrapContent());
        // Placed before its first layout pass, so it has to be measured by hand.
        overlay.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        return overlay;
    }

    private SicnorpIcon sicnorpIcon() {
        return isDark() ? new SicnorpIcon(BLUE_DARK, ON_BLUE_DARK) : new SicnorpIcon(BLUE_LIGHT, Color.WHITE);
    }

    private SicnorpIcon paclonkIcon() {
        return SicnorpIcon.facingUp(isDark() ? YELLOW_DARK : YELLOW_LIGHT, ON_YELLOW);
    }

    private boolean isDark() {
        return (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private static FrameLayout.LayoutParams wrapContent() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private ViewGroup decor() {
        return (ViewGroup) activity.getWindow().getDecorView();
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, activity.getResources().getDisplayMetrics()));
    }
}
