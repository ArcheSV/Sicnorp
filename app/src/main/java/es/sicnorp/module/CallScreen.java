package es.sicnorp.module;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XposedBridge;

/**
 * What a call app is showing, in window coordinates. Controls are recognized by shape and
 * position rather than by id or text, so it works across brands, versions and languages.
 */
final class CallScreen {

    record RoundPair(Rect left, Rect right) {}

    /** labelColor is null when unknown: Compose does not expose it. */
    private record Element(Rect bounds, boolean isLabel, Integer labelColor) {}

    private static final int MIN_BUTTON_DP = 44;
    private static final int MAX_BUTTON_DP = 120;
    private static final int HEIGHT_TOLERANCE_DP = 4;
    private static final float CENTER_TOLERANCE = 0.05f;
    private static final float SIZE_TOLERANCE = 0.1f;
    private static final float ROUNDNESS_TOLERANCE = 0.25f;
    private static final Method GET_CHILD_ID = findGetChildId();

    private final List<Element> elements = new ArrayList<>();
    private final ViewGroup decor;
    private final float density;

    private CallScreen(ViewGroup decor) {
        this.decor = decor;
        this.density = decor.getResources().getDisplayMetrics().density;
    }

    static CallScreen read(ViewGroup decor, View ours) {
        CallScreen screen = new CallScreen(decor);
        screen.collect(decor, ours);
        return screen;
    }

    /** Returns null if the app answers some other way, such as a slider. */
    RoundPair findAnswerButtons() {
        RoundPair lowest = null;
        for (Element left : elements) {
            for (Element right : elements) {
                boolean isPair = isRoundButton(left.bounds) && isRoundButton(right.bounds)
                        && isMirrored(left.bounds, right.bounds)
                        && Math.abs(left.bounds.width() - right.bounds.width())
                                < left.bounds.width() * SIZE_TOLERANCE;
                if (isPair && (lowest == null || left.bounds.top > lowest.left.top)) {
                    lowest = new RoundPair(left.bounds, right.bounds);
                }
            }
        }
        return lowest;
    }

    /** Without round buttons, this is what tells a slider apart. */
    boolean hasLabelsOnBothSides() {
        for (Element left : elements) {
            for (Element right : elements) {
                if (left.isLabel && right.isLabel && isMirrored(left.bounds, right.bounds)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Moves {@code wanted} up until nothing touches it, or returns its original top if it never fits. */
    int findFreeTop(Rect wanted, int margin) {
        Rect spot = new Rect(wanted);
        Element obstacle = findObstacle(spot, margin);
        while (obstacle != null) {
            spot.offsetTo(spot.left, obstacle.bounds.top - margin - spot.height());
            if (spot.top < margin) {
                return wanted.top;
            }
            obstacle = findObstacle(spot, margin);
        }
        return spot.top;
    }

    /** Nearest label color, which already contrasts with the background, or null if unknown. */
    Integer labelColorNear(int y) {
        Element nearest = null;
        for (Element element : elements) {
            if (element.labelColor != null && (nearest == null
                    || Math.abs(element.bounds.centerY() - y) < Math.abs(nearest.bounds.centerY() - y))) {
                nearest = element;
            }
        }
        return nearest == null ? null : nearest.labelColor;
    }

    private Element findObstacle(Rect spot, int margin) {
        for (Element element : elements) {
            Rect bounds = element.bounds;
            if (bounds.left - margin < spot.right && spot.left < bounds.right + margin
                    && bounds.top - margin < spot.bottom && spot.top < bounds.bottom + margin) {
                return element;
            }
        }
        return null;
    }

    private boolean isRoundButton(Rect bounds) {
        float sizeDp = bounds.width() / density;
        return sizeDp >= MIN_BUTTON_DP && sizeDp <= MAX_BUTTON_DP
                && Math.abs(bounds.width() - bounds.height()) < bounds.width() * ROUNDNESS_TOLERANCE;
    }

    private boolean isMirrored(Rect left, Rect right) {
        int middle = decor.getWidth() / 2;
        return left.right < middle && right.left > middle
                && left.centerY() > decor.getHeight() / 2
                && Math.abs(left.centerY() - right.centerY()) < HEIGHT_TOLERANCE_DP * density
                && Math.abs((left.centerX() + right.centerX()) / 2 - middle) < decor.getWidth() * CENTER_TOLERANCE;
    }

    private void collect(View view, View ours) {
        if (view == ours || view.getVisibility() != View.VISIBLE || view.getAlpha() == 0f) {
            return;
        }
        // Compose draws everything in one view and only exposes its elements to accessibility.
        AccessibilityNodeProvider provider = view.getAccessibilityNodeProvider();
        if (provider != null && GET_CHILD_ID != null) {
            int[] windowOnScreen = new int[2];
            decor.getLocationOnScreen(windowOnScreen);
            try {
                collectVirtual(provider, AccessibilityNodeProvider.HOST_VIEW_ID, windowOnScreen);
            } catch (RuntimeException e) {
                // This runs the call app's own code: a bad position beats crashing it mid-call.
                XposedBridge.log(e);
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), ours);
            }
        }
        if (drawsSomething(view)) {
            // Laid-out position, ignoring entry animations. Centered one-line labels scroll their own text.
            Rect bounds = new Rect();
            view.getDrawingRect(bounds);
            decor.offsetDescendantRectToMyCoords(view, bounds);
            if (view instanceof ImageView && view.getBackground() == null) {
                // ColorOS buttons have transparent padding, so only the image is visible.
                bounds.set(bounds.left + view.getPaddingLeft(), bounds.top + view.getPaddingTop(),
                        bounds.right - view.getPaddingRight(), bounds.bottom - view.getPaddingBottom());
            }
            if (view instanceof TextView text && text.length() > 0 && !text.isClickable()) {
                add(new Element(bounds, true, text.getCurrentTextColor()));
            } else {
                add(new Element(bounds, false, null));
            }
        }
    }

    private void collectVirtual(AccessibilityNodeProvider provider, int id, int[] windowOnScreen) {
        AccessibilityNodeInfo node = provider.createAccessibilityNodeInfo(id);
        if (node == null) {
            return;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            int childId = virtualChildId(node, i);
            // Real child views carry the host id and would recurse forever, and collect() already handles them.
            if (childId != AccessibilityNodeProvider.HOST_VIEW_ID) {
                collectVirtual(provider, childId, windowOnScreen);
            }
        }
        if (node.getText() != null || node.getContentDescription() != null || node.isClickable()) {
            Rect bounds = new Rect();
            node.getBoundsInScreen(bounds);
            bounds.offset(-windowOnScreen[0], -windowOnScreen[1]);
            add(new Element(bounds, node.getText() != null && !node.isClickable(), null));
        }
    }

    // Anything this tall is a background: contact photos, clickable containers.
    private void add(Element element) {
        if (!element.bounds.isEmpty() && element.bounds.height() < decor.getHeight() / 2) {
            elements.add(element);
        }
    }

    private static boolean drawsSomething(View view) {
        if (view.isClickable()) {
            return true;
        }
        if (view instanceof TextView text) {
            return text.length() > 0;
        }
        if (view instanceof ImageView image) {
            return image.getDrawable() != null;
        }
        // Plain Views are dividers or gradients.
        return view.getClass() != View.class && !(view instanceof ViewGroup);
    }

    private static int virtualChildId(AccessibilityNodeInfo node, int index) {
        try {
            // High 32 bits: virtual id. Low 32 bits: host view.
            return (int) ((long) GET_CHILD_ID.invoke(node, index) >> 32);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("getChildId", e);
        }
    }

    private static Method findGetChildId() {
        try {
            return AccessibilityNodeInfo.class.getMethod("getChildId", int.class);
        } catch (NoSuchMethodException e) {
            XposedBridge.log("Sicnorp: este Android no deja leer las pantallas hechas con Compose");
            return null;
        }
    }
}
