package es.sicnorp.module;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.telecom.Call;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;

import de.robv.android.xposed.XposedBridge;

/** Declines the call and calls back. */
final class Paclonk {

    private static final long CALL_BACK_DELAY_MS = 1000;
    // Telecom needs a moment to register the new call before its screen can be shown.
    private static final long SHOW_SCREEN_DELAY_MS = 500;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Paclonk() {}

    static void perform(Context context) {
        Call call = RingingCall.find();
        if (call == null) {
            XposedBridge.log("Paclonk: no encuentro la llamada que suena");
            return;
        }

        Uri number = call.getDetails().getHandle();
        PhoneAccountHandle line = call.getDetails().getAccountHandle();
        call.registerCallback(new Call.Callback() {
            @Override
            public void onStateChanged(Call rejected, int state) {
                if (state != Call.STATE_DISCONNECTED) {
                    return;
                }
                rejected.unregisterCallback(this);
                MAIN.postDelayed(() -> callBack(context, number, line), CALL_BACK_DELAY_MS);
            }
        }, MAIN);
        call.reject(false, null);
    }

    private static void callBack(Context context, Uri number, PhoneAccountHandle line) {
        TelecomManager telecom = context.getSystemService(TelecomManager.class);
        // If the original line can't call, Telecom would silently fall back to the SIM.
        if (number == null || !canCall(telecom, line, number.getScheme())) {
            XposedBridge.log("Paclonk: colgada, pero no se puede devolver la llamada (número oculto o línea no disponible)");
            return;
        }
        Bundle extras = new Bundle();
        extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, line);
        telecom.placeCall(number, extras);
        // Google Phone doesn't reopen the call screen by itself.
        MAIN.postDelayed(() -> telecom.showInCallScreen(false), SHOW_SCREEN_DELAY_MS);
        XposedBridge.log("Paclonk: devolviendo la llamada");
    }

    private static boolean canCall(TelecomManager telecom, PhoneAccountHandle line, String scheme) {
        PhoneAccount account = line == null ? null : telecom.getPhoneAccount(line);
        return account != null && account.isEnabled() && account.supportsUriScheme(scheme);
    }
}
