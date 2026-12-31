package au.family.approvedcalls;

import android.app.PendingIntent;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.telephony.SmsManager;
import au.family.approvedcalls.core.Pin;
import au.family.approvedcalls.core.ResetCode;
import java.util.List;

/** Forgot PIN: a one-time code goes by text to both reset numbers, and to nobody else. */
final class PinReset {
    private PinReset() {}

    /** Returns null when the code is on its way, or the reason it is not. */
    static String sendCode(Context c, Store store) {
        List<String> to = store.resetNumbers();
        if (to.size() < 2) return "Forgot PIN is not set up on this phone.";
        // Android keeps a copy of texts sent by any app that is not the SMS app. The code would then be on this phone.
        if (!c.getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_SMS))
            return "Texts is not the phone's SMS app, so no code was sent.";
        if (Settings.Global.getInt(c.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0)
            return "Airplane mode is on. Turn it off first.";
        if (store.codesToday() >= ResetCode.PER_DAY) return "Only " + ResetCode.PER_DAY + " codes a day. Try again tomorrow.";
        try {
            String code = ResetCode.make();
            store.saveCode(Pin.create(code));
            if (!text(c, store, to, ResetCode.codeText(code))) {
                store.clearCode();
                return "The code could not be sent.";
            }
            store.log("Forgot PIN: a code was sent to the reset numbers");
            return null;
        } catch (Exception e) {
            store.clearCode();
            return "The code could not be sent: " + e.getClass().getSimpleName();
        }
    }

    /** Returns null when the code is right, or what to tell the person. */
    static String check(Store store, String typed) {
        if (!store.codeUsable()) return "This code no longer works. Ask for a new one.";
        store.addCodeTry(); // counted first, so closing the app cannot avoid it
        try {
            if (Pin.matches(typed, store.codeHash())) return null;
        } catch (Exception e) {
            return "Could not check the code: " + e.getClass().getSimpleName();
        }
        store.log("Wrong reset code");
        return store.codeUsable() ? "Wrong code." : "Wrong code. Ask for a new one.";
    }

    /** After the new PIN is saved: the code is used up, and both phones are told. */
    static void done(Context c, Store store) {
        store.clearCode();
        store.log("The parent PIN was changed with a texted code");
        if (!text(c, store, store.resetNumbers(), ResetCode.changedText()))
            store.log("The text about the new PIN could not be sent");
    }

    /** True when at least one was handed to the phone. The words are never written to the log or the message store. */
    private static boolean text(Context c, Store store, List<String> to, String words) {
        SmsManager sms = c.getSystemService(SmsManager.class);
        boolean any = false;
        for (int i = 0; i < to.size(); i++) {
            try {
                PendingIntent result = PendingIntent.getBroadcast(c, i, new Intent(c, TextReceivers.PinTextSent.class),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                sms.sendTextMessage(to.get(i), null, words, result, null);
                any = true;
            } catch (Exception e) {
                store.log("A PIN text could not be sent: " + e.getClass().getSimpleName());
            }
        }
        return any;
    }
}
