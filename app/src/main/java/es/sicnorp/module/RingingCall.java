package es.sicnorp.module;

import android.telecom.Call;
import android.telecom.InCallService;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** The incoming call waiting for an answer. */
final class RingingCall {

    private static final Set<Call> resolved =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static volatile InCallService callService;

    private RingingCall() {}

    /** {@code service} is null when there are no calls. */
    static void setCallService(InCallService service) {
        callService = service;
    }

    /** Telecom takes a moment to update the state after answering or declining. */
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
