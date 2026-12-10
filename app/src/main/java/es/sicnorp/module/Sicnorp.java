package es.sicnorp.module;

import android.app.Activity;
import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;

import de.robv.android.xposed.XposedBridge;

/**
 * La acción en sí: ni contestar ni colgar. El móvil deja de sonar y vibrar,
 * la pantalla de llamada se va al fondo y la llamada sigue entrando hasta que
 * el otro se canse o salte el buzón.
 */
final class Sicnorp {

    private static final long RESTORE_POLL_MS = 1000;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean ringMutedByUs;

    private Sicnorp() {}

    static boolean isRinging(Context context) {
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio != null && audio.getMode() == AudioManager.MODE_RINGTONE) {
            return true;
        }
        TelephonyManager telephony = context.getSystemService(TelephonyManager.class);
        if (telephony == null) {
            return false;
        }
        try {
            return telephony.getCallState() == TelephonyManager.CALL_STATE_RINGING;
        } catch (SecurityException e) {
            return false;
        }
    }

    static void perform(Context context, Activity callScreen) {
        silence(context);
        if (callScreen != null) {
            callScreen.moveTaskToBack(true);
        }
        XposedBridge.log("Sicnorp: llamada en el limbo");
    }

    private static void silence(Context context) {
        TelecomManager telecom = context.getSystemService(TelecomManager.class);
        try {
            telecom.silenceRinger();
            return;
        } catch (SecurityException e) {
            XposedBridge.log("Sicnorp: sin permiso para silenceRinger, silencio el canal de timbre");
        }
        muteRingUntilCallEnds(context);
    }

    // Plan B: silenciar el canal de timbre y devolverlo a su estado cuando deje de sonar.
    private static void muteRingUntilCallEnds(Context context) {
        if (ringMutedByUs) {
            return;
        }
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio.isStreamMute(AudioManager.STREAM_RING)) {
            return;
        }
        audio.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_MUTE, 0);
        ringMutedByUs = true;

        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isRinging(context)) {
                    MAIN.postDelayed(this, RESTORE_POLL_MS);
                    return;
                }
                audio.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_UNMUTE, 0);
                ringMutedByUs = false;
            }
        }, RESTORE_POLL_MS);
    }
}
