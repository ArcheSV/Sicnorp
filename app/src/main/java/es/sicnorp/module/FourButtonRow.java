package es.sicnorp.module;

import android.app.Notification;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Adds Paclonk as a fourth call button inside SystemUI, because Android cuts the row to three. */
final class FourButtonRow {

    private static final String EXTRA_PACLONK = "es.sicnorp.module.PACLONK";
    private static final int STYLE_HINT_ICON_ONLY = 3;
    private static final int EMPHASIS_HINT_FILLED = 1;

    private FourButtonRow() {}

    static void attachPaclonk(Notification notification, Notification.Action paclonk) {
        notification.extras.putParcelable(EXTRA_PACLONK, paclonk);
    }

    static void hookSystemUi() {
        try {
            // Builder.getExtras() only returns what was added to the builder, not the notification's extras.
            Field built = Notification.Builder.class.getDeclaredField("mN");
            built.setAccessible(true);
            XposedHelpers.findAndHookMethod(Notification.Builder.class, "getEffectiveActions", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Notification notification = (Notification) built.get(param.thisObject);
                        Notification.Action paclonk = notification.extras.getParcelable(EXTRA_PACLONK);
                        if (paclonk != null) {
                            addBeforeAnswer(param.getResult(), paclonk);
                        }
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        XposedBridge.log(e);
                    }
                }
            });
            XposedBridge.log("Paclonk: cuarto botón listo en la interfaz del sistema");
        } catch (Throwable t) {
            // Android 17 only, other versions keep the three-button row.
            XposedBridge.log("Paclonk: este Android no deja poner el cuarto botón: " + t);
        }
    }

    // God please don't make me touch this again
    private static void addBeforeAnswer(Object actionButtons, Notification.Action paclonk)
            throws ReflectiveOperationException {
        @SuppressWarnings("unchecked")
        List<Object> row = (List<Object>) read(actionButtons, "actions");
        Class<?> buttonClass = Class.forName("android.app.Notification$Builder$ActionButton");
        Constructor<?> newButton = buttonClass.getDeclaredConstructor(Notification.Action.class, int.class);
        newButton.setAccessible(true);

        Object paclonkButton = newButton.newInstance(iconOnly(paclonk), row.size());
        Object[] shrunk = new Object[row.size()];
        for (int i = 0; i < shrunk.length; i++) {
            Object button = row.get(i);
            shrunk[i] = newButton.newInstance(
                    iconOnly((Notification.Action) read(button, "action")), read(button, "originalIndex"));
        }

        for (int i = 0; i < shrunk.length; i++) {
            row.set(i, shrunk[i]);
        }
        row.add(row.size() - 1, paclonkButton);
    }

    private static Object read(Object record, String component) throws ReflectiveOperationException {
        return record.getClass().getMethod(component).invoke(record);
    }

    private static Notification.Action iconOnly(Notification.Action action) throws ReflectiveOperationException {
        Notification.Action.Builder builder =
                new Notification.Action.Builder(action.getIcon(), action.title, action.actionIntent);
        Notification.Action.Builder.class.getMethod("setStyleHint", int.class).invoke(builder, STYLE_HINT_ICON_ONLY);
        Notification.Action.Builder.class.getMethod("setEmphasisHint", int.class).invoke(builder, EMPHASIS_HINT_FILLED);
        return builder.build();
    }
}
