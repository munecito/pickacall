package au.family.approvedcalls;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.telecom.CallRedirectionService;
import android.telecom.PhoneAccountHandle;
import android.widget.Toast;
import au.family.approvedcalls.core.CallRules;

/** Android asks this service about each outgoing call, from any phone app. Any error lets the call through. */
public class OutgoingService extends CallRedirectionService {
    @Override
    public void onPlaceCall(Uri handle, PhoneAccountHandle account, boolean interactive) {
        boolean allow = true;
        String note = null;
        Store store = null;
        try {
            String number = handle == null ? null : handle.getSchemeSpecificPart();
            boolean emergency = number != null && IncomingService.Emergency.is(this, number);
            if (!emergency) {
                store = new Store(this);
                allow = CallRules.allowOutgoing(number, false, store.isOn(), store.numbers());
                if (!allow) note = "Blocked outgoing: " + number;
            }
        } catch (Throwable t) {
            allow = true;
            note = "ERROR, outgoing call allowed: " + t.getClass().getSimpleName();
        }
        if (allow) placeCallUnmodified(); else cancelCall();
        IncomingService.log(store, note);
        if (!allow) {
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    Toast.makeText(getApplicationContext(), "This number is not on the approved list. Ask your parent.",
                            Toast.LENGTH_LONG).show();
                } catch (Throwable ignored) {
                    // message only
                }
            });
        }
    }
}
