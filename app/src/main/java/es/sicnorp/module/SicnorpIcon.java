package es.sicnorp.module;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * Una bolita de color con un teléfono dentro. Se dibuja a mano porque el código del
 * módulo corre dentro de la app de llamadas y no puede usar recursos propios.
 */
final class SicnorpIcon extends Drawable {

    private static final float VIEWPORT = 24f;
    private static final float BALL_ICON_FRACTION = 0.52f;

    private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path handset = buildHandset();
    private final float iconFraction;
    private final float iconRotation;

    SicnorpIcon(int circleColor, int iconColor) {
        this(circleColor, iconColor, BALL_ICON_FRACTION, 0f);
    }

    private SicnorpIcon(int circleColor, int iconColor, float iconFraction, float iconRotation) {
        circlePaint.setColor(circleColor);
        iconPaint.setColor(iconColor);
        this.iconFraction = iconFraction;
        this.iconRotation = iconRotation;
    }

    /** El teléfono tumbado mirando hacia arriba, como el de Paclonk. */
    static SicnorpIcon facingUp(int circleColor, int iconColor) {
        return new SicnorpIcon(circleColor, iconColor, BALL_ICON_FRACTION, -45f);
    }

    /** Solo el auricular, sin bolita: los iconos de acción de las notificaciones se tiñen de un color. */
    static SicnorpIcon handsetOnly() {
        return new SicnorpIcon(Color.TRANSPARENT, Color.WHITE, 1f, 0f);
    }

    static SicnorpIcon handsetOnlyFacingUp() {
        return new SicnorpIcon(Color.TRANSPARENT, Color.WHITE, 1f, -45f);
    }

    // Auricular de teléfono en un lienzo de 24x24 (mismo trazo que el icono "call" de Material).
    private static Path buildHandset() {
        Path p = new Path();
        p.moveTo(6.62f, 10.79f);
        p.rCubicTo(1.44f, 2.83f, 3.76f, 5.14f, 6.59f, 6.59f);
        p.rLineTo(2.2f, -2.2f);
        p.rCubicTo(0.27f, -0.27f, 0.67f, -0.36f, 1.02f, -0.24f);
        p.rCubicTo(1.12f, 0.37f, 2.33f, 0.57f, 3.57f, 0.57f);
        p.rCubicTo(0.55f, 0f, 1f, 0.45f, 1f, 1f);
        p.lineTo(21f, 20f);
        p.rCubicTo(0f, 0.55f, -0.45f, 1f, -1f, 1f);
        p.rCubicTo(-9.39f, 0f, -17f, -7.61f, -17f, -17f);
        p.rCubicTo(0f, -0.55f, 0.45f, -1f, 1f, -1f);
        p.rLineTo(3.5f, 0f);
        p.rCubicTo(0.55f, 0f, 1f, 0.45f, 1f, 1f);
        p.rCubicTo(0f, 1.25f, 0.2f, 2.45f, 0.57f, 3.57f);
        p.rCubicTo(0.11f, 0.35f, 0.03f, 0.74f, -0.25f, 1.02f);
        p.rLineTo(-2.2f, 2.2f);
        p.close();
        return p;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float radius = Math.min(b.width(), b.height()) / 2f;
        canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), radius, circlePaint);

        float iconSize = radius * 2f * iconFraction;
        canvas.save();
        canvas.rotate(iconRotation, b.exactCenterX(), b.exactCenterY());
        canvas.translate(b.exactCenterX() - iconSize / 2f, b.exactCenterY() - iconSize / 2f);
        canvas.scale(iconSize / VIEWPORT, iconSize / VIEWPORT);
        canvas.drawPath(handset, iconPaint);
        canvas.restore();
    }

    @Override
    public void getOutline(Outline outline) {
        outline.setOval(getBounds());
    }

    @Override
    public void setAlpha(int alpha) {
        circlePaint.setAlpha(alpha);
        iconPaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        circlePaint.setColorFilter(colorFilter);
        iconPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
