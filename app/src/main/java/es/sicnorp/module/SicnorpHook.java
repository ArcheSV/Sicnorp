package es.sicnorp.module;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.telecom.Call;
import android.telecom.InCallService;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.MotionEvent;

import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Only hooks framework classes: call apps are obfuscated and change with every update. */
public final class SicnorpHook implements IXposedHookLoadPackage {

    private static final String SYSTEM_UI = "com.android.systemui";
    private static final String ACTION_SICNORP = "es.sicnorp.module.ACTION_SICNORP";
    private static final String ACTION_PACLONK = "es.sicnorp.module.ACTION_PACLONK";

    private static final AtomicBoolean hooked = new AtomicBoolean();
    private static final Map<Activity, SicnorpButton> buttons = new WeakHashMap<>();
    private static Application app;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        // SystemUI can report its own package twice in the same process, and the hooks would stack.
        if (!lpparam.isFirstApplication || hooked.getAndSet(true)) {
            return;
        }
        if (SYSTEM_UI.equals(lpparam.packageName)) {
            FourButtonRow.hookSystemUi();
            return;
        }
        XposedBridge.log("Sicnorp: cargado en " + lpparam.processName);
        hookApplicationStart();
        hookCallScreens();
        hookCallService();
        hookCallNotification();
    }

    private static void hookApplicationStart() {
        XposedHelpers.findAndHookMethod(Instrumentation.class, "callApplicationOnCreate",
                Application.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        app = (Application) param.args[0];
                        registerNotificationReceiver(app);
                    }
                });
    }

    private static void hookCallScreens() {
        XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Activity activity = (Activity) param.thisObject;
                SicnorpButton button = buttons.get(activity);
                if (button == null) {
                    button = new SicnorpButton(activity);
                    buttons.put(activity, button);
                }
                button.onResume();
            }
        });
        XposedHelpers.findAndHookMethod(Activity.class, "dispatchTouchEvent", MotionEvent.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        SicnorpButton button = buttons.get(param.thisObject);
                        if (button != null && button.dispatchTouch((MotionEvent) param.args[0])) {
                            param.setResult(true);
                        }
                    }
                });
        XposedHelpers.findAndHookMethod(Activity.class, "onPause", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                SicnorpButton button = buttons.get(param.thisObject);
                if (button != null) {
                    button.onPause();
                }
            }
        });
        XposedHelpers.findAndHookMethod(Activity.class, "onDestroy", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                SicnorpButton button = buttons.remove(param.thisObject);
                if (button != null) {
                    button.onDestroy();
                }
            }
        });
    }

    private static void hookCallService() {
        XposedHelpers.findAndHookMethod(InCallService.class, "onBind", Intent.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                RingingCall.setCallService((InCallService) param.thisObject);
            }
        });
        XposedHelpers.findAndHookMethod(InCallService.class, "onUnbind", Intent.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                RingingCall.setCallService(null);
            }
        });

        XC_MethodHook hideButtons = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                RingingCall.markResolved((Call) param.thisObject);
                new Handler(Looper.getMainLooper()).postAtFrontOfQueue(() -> {
                    for (SicnorpButton button : buttons.values()) {
                        button.updateVisibility();
                    }
                });
            }
        };
        XposedHelpers.findAndHookMethod(Call.class, "answer", int.class, hideButtons);
        XposedHelpers.findAndHookMethod(Call.class, "reject", int.class, hideButtons);
        XposedHelpers.findAndHookMethod(Call.class, "reject", boolean.class, String.class, hideButtons);
    }

    private static void hookCallNotification() {
        XC_MethodHook addAction = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                for (Object arg : param.args) {
                    if (arg instanceof Notification) {
                        addCallActions((Notification) arg);
                        return;
                    }
                }
            }
        };
        // Google Phone posts the call as its foreground service notification.
        XposedHelpers.findAndHookMethod(Service.class, "startForeground",
                int.class, Notification.class, addAction);
        XposedHelpers.findAndHookMethod(Service.class, "startForeground",
                int.class, Notification.class, int.class, addAction);
        // System apps may skip notify() and call notifyAsUser() directly.
        try {
            XposedHelpers.findAndHookMethod(NotificationManager.class, "notifyAsUser",
                    String.class, int.class, Notification.class, UserHandle.class, addAction);
        } catch (Throwable t) {
            XposedBridge.log("Sicnorp: notifyAsUser no disponible, engancho notify(): " + t);
            XposedHelpers.findAndHookMethod(NotificationManager.class, "notify",
                    String.class, int.class, Notification.class, addAction);
        }
    }

    private static void addCallActions(Notification notification) {
        if (app == null || !isIncomingCall(notification) || hasOurActions(notification)) {
            return;
        }
        Notification.Action[] old = notification.actions == null ? new Notification.Action[0] : notification.actions;
        Notification.Action[] actions = Arrays.copyOf(old, old.length + 1);
        int middle = old.length / 2;
        System.arraycopy(old, middle, actions, middle + 1, old.length - middle);
        actions[middle] = callAction("Sicnorp", 0xFF0B57D0, SicnorpIcon.handsetOnly(), ACTION_SICNORP);
        notification.actions = actions;
        FourButtonRow.attachPaclonk(notification,
                callAction("Paclonk", 0xFFFFD600, SicnorpIcon.handsetOnlyFacingUp(), ACTION_PACLONK));
        XposedBridge.log("Sicnorp: acciones añadidas a la notificación de llamada");
    }

    private static boolean isIncomingCall(Notification notification) {
        if (!Notification.CATEGORY_CALL.equals(notification.category)) {
            return false;
        }
        // Without CallStyle, only the full-screen intent tells an incoming call apart.
        int callType = notification.extras.getInt(Notification.EXTRA_CALL_TYPE, 0);
        if (callType != 0) {
            return callType == Notification.CallStyle.CALL_TYPE_INCOMING;
        }
        return notification.fullScreenIntent != null;
    }

    private static Notification.Action callAction(String name, int color, SicnorpIcon icon, String broadcast) {
        // Android fills a call button with the color of a span covering its whole title.
        SpannableString title = new SpannableString(name);
        title.setSpan(new ForegroundColorSpan(color), 0, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        PendingIntent pending = PendingIntent.getBroadcast(app, 0,
                new Intent(broadcast).setPackage(app.getPackageName()),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(toIcon(icon), title, pending).build();
    }

    private static Icon toIcon(SicnorpIcon drawable) {
        int size = Math.round(48 * app.getResources().getDisplayMetrics().density);
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, size, size);
        drawable.draw(new Canvas(bitmap));
        return Icon.createWithBitmap(bitmap);
    }

    private static boolean hasOurActions(Notification notification) {
        if (notification.actions == null) {
            return false;
        }
        for (Notification.Action action : notification.actions) {
            if (action != null && "Sicnorp".contentEquals(action.title)) {
                return true;
            }
        }
        return false;
    }

    private static void registerNotificationReceiver(Context context) {
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                if (ACTION_PACLONK.equals(intent.getAction())) {
                    Paclonk.perform(ctx);
                    return;
                }
                Activity callScreen = null;
                for (Activity activity : buttons.keySet()) {
                    if (!activity.isFinishing()) {
                        callScreen = activity;
                    }
                }
                Sicnorp.perform(ctx, callScreen);
            }
        };
        IntentFilter filter = new IntentFilter(ACTION_SICNORP);
        filter.addAction(ACTION_PACLONK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            context.registerReceiver(receiver, filter);
        }
    }
}
