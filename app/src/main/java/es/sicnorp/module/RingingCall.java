package es.sicnorp.module;

import android.telecom.Call;
import android.telecom.InCallService;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** La llamada entrante que está esperando respuesta, según el servicio de la app de llamadas. */
final class RingingCall {

    private static final Set<Call> resolved =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static volatile InCallService callService;

    private RingingCall() {}

    /** Servicio por el que la app ve las llamadas en curso; null cuando no hay ninguna. */
    static void setCallService(InCallService service) {
        callService = service;
    }

    /** Ya se ha contestado o rechazado, aunque Telecom tarde un momento en cambiarle el estado. */
    static void markResolved(Call call) {
        resolved.add(call);
    }

    static Call find() {
        InCallService service = callService;
        if (service == null) {
            return null;
        }
        for (Call call : service.getCalls()) {
            if (call.getState() == Call.STATE_RINGING && !resolved.contains(call)) {
                return call;
            }
        }
        return null;
    }
}
