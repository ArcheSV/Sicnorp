package es.sicnorp.module;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

final class RoundCallButton extends LinearLayout {

    RoundCallButton(Context context, String name, String description, SicnorpIcon icon,
            int ballSizePx, int labelColor, Runnable action) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);

        View ball = new View(context);
        ball.setBackground(icon);
        ball.setContentDescription(description);
        ball.setOnClickListener(v -> action.run());
        addView(ball, new LayoutParams(ballSizePx, ballSizePx));

        TextView label = new TextView(context);
        label.setText(name);
        label.setTextColor(labelColor);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LayoutParams labelParams = new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 12, getResources().getDisplayMetrics()));
        addView(label, labelParams);
    }
}
