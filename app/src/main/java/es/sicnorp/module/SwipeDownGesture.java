package es.sicnorp.module;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Deslizar el círculo de la barra Rechazar/Responder hacia abajo = sicnorp.
 *
 * La barra es Compose dentro del Teléfono de Google y su código está ofuscado, así
 * que no se toca: al empezar un arrastre hacia abajo se cancela el gesto de la barra,
 * se tapa el círculo con el color de la pista y se mueve una copia exacta de él
 * (sacada de una captura de la ventana) hasta la bolita azul de debajo.
 */
final class SwipeDownGesture {

    private enum State { IDLE, ARMED, CAPTURED }

    // Zona donde puede empezar el gesto, en fracciones de la ventana.
    private static final float ZONE_HALF_WIDTH = 0.25f;
    private static final float ZONE_TOP = 0.60f;
    private static final float ZONE_BOTTOM = 0.95f;
    private static final int COLOR_TOLERANCE = 14;

    private final Activity activity;
    private final SicnorpButton button;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int slop;

    private State state = State.IDLE;
    private float downX, downY;
    private Bitmap band;
    private int bandTop;
    private Rect thumb;
    private View patch;
    private ImageView ghost;
    private float travel;
    private boolean pastThreshold;

    SwipeDownGesture(Activity activity, SicnorpButton button) {
        this.activity = activity;
        this.button = button;
        this.slop = ViewConfiguration.get(activity).getScaledTouchSlop();
    }

    /** Devuelve true si el evento es nuestro y la app no debe verlo. */
    boolean onTouch(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                reset();
                arm(e);
                return false;
            case MotionEvent.ACTION_MOVE:
                if (state == State.ARMED) {
                    return maybeCapture(e);
                }
                if (state == State.CAPTURED) {
                    drag(e.getY() - downY);
                    return true;
                }
                return false;
            case MotionEvent.ACTION_UP:
                if (state == State.CAPTURED) {
                    release(pastThreshold);
                    return true;
                }
                state = State.IDLE;
                return false;
            case MotionEvent.ACTION_CANCEL:
                if (state == State.CAPTURED) {
                    release(false);
                    return true;
                }
                state = State.IDLE;
                return false;
            default:
                return state == State.CAPTURED;
        }
    }

    private void arm(MotionEvent e) {
        View decor = decor();
        int w = decor.getWidth();
        int h = decor.getHeight();
        float x = e.getX();
        float y = e.getY();
        if (!button.isShowing() || w == 0
                || Math.abs(x - w / 2f) > w * ZONE_HALF_WIDTH
                || y < h * ZONE_TOP || y > h * ZONE_BOTTOM
                || button.contains(x, y)) {
            return;
        }
        state = State.ARMED;
        downX = x;
        downY = y;
        snapshot(w, h);
    }

    // Captura solo la franja de la barra; llega en un frame, antes de que el dedo se haya movido lo bastante.
    private void snapshot(int w, int h) {
        int top = Math.round(h * ZONE_TOP);
        int bottom = Math.round(h * ZONE_BOTTOM);
        Bitmap bitmap = Bitmap.createBitmap(w, bottom - top, Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(activity.getWindow(), new Rect(0, top, w, bottom), bitmap, result -> {
                if (result == PixelCopy.SUCCESS && state == State.ARMED) {
                    band = bitmap;
                    bandTop = top;
                }
            }, main);
        } catch (IllegalArgumentException e) {
            // Ventana sin superficie todavía: el gesto funciona igual, solo que sin la copia del círculo.
        }
    }

    private boolean maybeCapture(MotionEvent e) {
        float dx = e.getX() - downX;
        float dy = e.getY() - downY;
        if (Math.abs(dx) > slop * 1.5f && Math.abs(dx) > dy) {
            state = State.IDLE; // Es el deslizamiento normal a los lados: no es asunto nuestro.
            return false;
        }
        if (dy < slop * 1.5f || dy < Math.abs(dx) * 1.6f) {
            return false;
        }

        MotionEvent cancel = MotionEvent.obtain(e);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        activity.getWindow().superDispatchTouchEvent(cancel);
        cancel.recycle();

        state = State.CAPTURED;
        thumb = band == null ? null : findThumb(band, Math.round(downX), Math.round(downY) - bandTop);
        if (thumb != null) {
            thumb.offset(0, bandTop);
            showGhost();
        }
        travel = travelDistance();
        drag(dy);
        return true;
    }

    private float travelDistance() {
        float startY = thumb != null ? thumb.exactCenterY() : downY;
        float target = button.ballCenterY();
        return target > startY + dp(40) ? target - startY : dp(110);
    }

    private void drag(float dy) {
        float pull = Math.max(0f, dy);
        float progress = pull / travel;
        // Más allá de la bolita se frena, como una goma.
        float offset = pull <= travel ? pull : travel + (pull - travel) * 0.25f;
        if (ghost != null) {
            ghost.setTranslationY(offset);
            // Mientras baja, se va desviando hacia la bolita, que no está en el centro.
            ghost.setTranslationX(Math.min(progress, 1f) * (button.ballCenterX() - thumb.exactCenterX()));
        }
        button.setPull(Math.min(progress, 1f));

        boolean past = progress >= 0.85f;
        if (past != pastThreshold) {
            pastThreshold = past;
            decor().performHapticFeedback(past
                    ? HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
                    : HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE);
        }
    }

    private void release(boolean commit) {
        state = State.IDLE;
        if (commit) {
            button.setPull(1f);
            if (ghost != null) {
                float targetOffset = button.ballCenterY() - thumb.exactCenterY();
                ghost.animate().translationY(targetOffset)
                        .translationX(button.ballCenterX() - thumb.exactCenterX()).scaleX(0.4f).scaleY(0.4f).alpha(0f)
                        .setDuration(160).setInterpolator(new DecelerateInterpolator())
                        .withEndAction(this::removeOverlay).start();
            }
            button.pulse();
            Sicnorp.perform(activity, activity);
            return;
        }
        button.setPull(0f);
        if (ghost != null) {
            ghost.animate().translationY(0f).translationX(0f).setDuration(220)
                    .setInterpolator(new OvershootInterpolator(1.2f))
                    .withEndAction(this::removeOverlay).start();
        }
    }

    private void showGhost() {
        ViewGroup decor = decor();
        int w = thumb.width();
        int h = thumb.height();
        int localTop = thumb.top - bandTop;

        // Hueco con la forma del círculo y el color de la pista justo al lado de su borde.
        GradientDrawable slot = new GradientDrawable();
        slot.setColor(trackColor(localTop + h / 2));
        slot.setCornerRadius(Math.min(w, h) / 2f);
        patch = new View(activity);
        patch.setBackground(slot);
        decor.addView(patch, at(thumb.left - 1, thumb.top - 1, w + 2, h + 2));

        ghost = new ImageView(activity);
        ghost.setImageBitmap(Bitmap.createBitmap(band, thumb.left, localTop, w, h));
        float radius = Math.min(w, h) / 2f;
        ghost.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        ghost.setClipToOutline(true);
        ghost.setElevation(dp(3));
        // Posición por márgenes: la translationY queda libre para seguir al dedo.
        decor.addView(ghost, at(thumb.left, thumb.top, w, h));
        button.bringToFront();
    }

    private static FrameLayout.LayoutParams at(int left, int top, int width, int height) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, height);
        params.gravity = Gravity.TOP | Gravity.START;
        params.leftMargin = left;
        params.topMargin = top;
        return params;
    }

    private int trackColor(int row) {
        int x = Math.max(0, thumb.left - dp(2));
        return band.getPixel(x, Math.min(Math.max(row, 0), band.getHeight() - 1));
    }

    private void removeOverlay() {
        ViewGroup decor = decor();
        if (ghost != null) {
            decor.removeView(ghost);
            ghost = null;
        }
        if (patch != null) {
            decor.removeView(patch);
            patch = null;
        }
    }

    private void reset() {
        state = State.IDLE;
        band = null;
        thumb = null;
        pastThreshold = false;
        removeOverlay();
    }

    // ---- Localizar el círculo de la barra en la captura ----

    /**
     * Toma el color de relleno dominante alrededor del dedo y recorre fila y columna
     * hasta salirse de él. El hueco del icono verde del centro se salta.
     */
    private Rect findThumb(Bitmap bmp, int x, int y) {
        if (x < 0 || y < 0 || x >= bmp.getWidth() || y >= bmp.getHeight()) {
            return null;
        }
        int fill = dominantColorAround(bmp, x, y, dp(18));
        int maxGap = dp(30);

        int[] vertical = scan(bmp, x, y, fill, maxGap, false);
        int cy = (vertical[0] + vertical[1]) / 2;
        int[] horizontal = scan(bmp, x, cy, fill, maxGap, true);
        int cx = (horizontal[0] + horizontal[1]) / 2;
        vertical = scan(bmp, cx, y, fill, maxGap, false);

        Rect r = new Rect(horizontal[0], vertical[0], horizontal[1] + 1, vertical[1] + 1);
        boolean plausible = r.width() >= dp(40) && r.width() <= bmp.getWidth() * 0.6f
                && r.height() >= dp(30) && r.height() <= dp(150);
        return plausible ? r : null;
    }

    private static int[] scan(Bitmap bmp, int x, int y, int fill, int maxGap, boolean horizontal) {
        int limit = horizontal ? bmp.getWidth() : bmp.getHeight();
        int start = horizontal ? x : y;
        int[] bounds = new int[2];
        for (int dir = -1; dir <= 1; dir += 2) {
            int last = start;
            int gap = 0;
            for (int i = start; i >= 0 && i < limit; i += dir) {
                int c = horizontal ? bmp.getPixel(i, y) : bmp.getPixel(x, i);
                if (close(c, fill)) {
                    last = i;
                    gap = 0;
                } else if (++gap > maxGap) {
                    break;
                }
            }
            bounds[dir < 0 ? 0 : 1] = last;
        }
        return bounds;
    }

    private static int dominantColorAround(Bitmap bmp, int x, int y, int radius) {
        int samples = 32;
        int[] colors = new int[samples];
        int[] votes = new int[samples];
        int distinct = 0;
        for (int i = 0; i < samples; i++) {
            double a = 2 * Math.PI * i / samples;
            int px = clamp(x + (int) Math.round(radius * Math.cos(a)), bmp.getWidth());
            int py = clamp(y + (int) Math.round(radius * Math.sin(a)), bmp.getHeight());
            int c = bmp.getPixel(px, py);
            int k = 0;
            while (k < distinct && !close(colors[k], c)) {
                k++;
            }
            if (k == distinct) {
                colors[distinct++] = c;
            }
            votes[k]++;
        }
        int best = 0;
        for (int k = 1; k < distinct; k++) {
            if (votes[k] > votes[best]) {
                best = k;
            }
        }
        return colors[best];
    }

    private static boolean close(int a, int b) {
        return Math.abs(Color.red(a) - Color.red(b)) <= COLOR_TOLERANCE
                && Math.abs(Color.green(a) - Color.green(b)) <= COLOR_TOLERANCE
                && Math.abs(Color.blue(a) - Color.blue(b)) <= COLOR_TOLERANCE;
    }

    private static int clamp(int v, int size) {
        return Math.max(0, Math.min(v, size - 1));
    }

    private ViewGroup decor() {
        return (ViewGroup) activity.getWindow().getDecorView();
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, activity.getResources().getDisplayMetrics()));
    }
}
