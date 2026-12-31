package au.family.approvedcalls;

import android.net.Uri;
import android.telecom.Call;
import android.telecom.CallScreeningService;
import android.telephony.TelephonyManager;
import au.family.approvedcalls.core.CallRules;

/** Android asks this service about each incoming call. Any error lets the call ring. */
public class IncomingService extends CallScreeningService {
    @Override
    public void onScreenCall(Call.Details d) {
        Uri handle = d.getHandle();
        String number = handle == null ? null : handle.getSchemeSpecificPart();
        if (d.getCallDirection() != Call.Details.DIRECTION_INCOMING) {
            noteEmergencyCall(number);
            return;
        }
        boolean allow = true;
        String note = null;
        Store store = null;
        try {
            store = new Store(this);
            allow = CallRules.allowIncoming(number, store.isOn(), store.numbers(), store.emergencyCallMadeRecently());
            if (!allow) note = "Blocked incoming: " + (number == null || number.isEmpty() ? "hidden number" : number);
        } catch (Throwable t) {
            allow = true;
            note = "ERROR, incoming call allowed: " + t.getClass().getSimpleName();
        }
        CallResponse.Builder r = new CallResponse.Builder();
        if (!allow) r.setDisallowCall(true).setRejectCall(true);
        respondToCall(d, r.build());
        log(store, note);
    }

    /** After an emergency call, everyone can ring for an hour, so that the operator or ambulance can call back. */
    private void noteEmergencyCall(String number) {
        try {
            if (number != null && Emergency.is(this, number)) new Store(this).emergencyCallMade();
        } catch (Throwable ignored) {
            // must never get in the way of a call
        }
    }

    static void log(Store store, String note) {
        try {
            if (store != null && note != null) store.log(note);
        } catch (Throwable ignored) {
            // the log is not important enough to affect a call
        }
    }

    static final class Emergency {
        static boolean is(android.content.Context c, String number) {
            if (CallRules.isKnownEmergency(number)) return true;
            try {
                return c.getSystemService(TelephonyManager.class).isEmergencyNumber(number);
            } catch (Throwable t) {
                return false;
            }
        }
    }
}
