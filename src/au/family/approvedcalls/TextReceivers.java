package au.family.approvedcalls;

import android.app.Activity;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.IBinder;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import android.telephony.SubscriptionManager;
import android.widget.Toast;

/** The parts Android needs from a default SMS app. */
public final class TextReceivers {
    private TextReceivers() {}

    /** A text has arrived. */
    public static class Incoming extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            if (!Telephony.Sms.Intents.SMS_DELIVER_ACTION.equals(i.getAction())) return;
            SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(i);
            if (parts == null || parts.length == 0 || parts[0] == null) return;
            StringBuilder body = new StringBuilder();
            for (SmsMessage p : parts) if (p != null && p.getDisplayMessageBody() != null) body.append(p.getDisplayMessageBody());
            Texts.received(c, parts[0].getDisplayOriginatingAddress(), body.toString(),
                    parts[0].getTimestampMillis(), i.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, -1));
        }
    }

    /** A picture message is waiting at the phone company. */
    public static class Picture extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            if (!Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION.equals(i.getAction())) return;
            Pictures.noticeCame(c, i.getByteArrayExtra("data"), i.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, -1));
        }
    }

    /** A picture message has been fetched, or could not be. */
    public static class Fetched extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            Pictures.fetched(c, i.getData(), i.getStringExtra("location"), getResultCode() == Activity.RESULT_OK);
        }
    }

    /** The phone reports whether a photo was sent. */
    public static class PhotoSent extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            Pictures.sendResult(c, i.getData(), i.getLongExtra("row", -1), getResultCode());
        }
    }

    /** The phone reports whether a text was sent. */
    public static class Sent extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            Texts.sendResult(c, i.getData(), getResultCode() == Activity.RESULT_OK);
        }
    }

    /** The phone reports whether a Forgot PIN text was sent. */
    public static class PinTextSent extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            if (getResultCode() == Activity.RESULT_OK) return;
            new Store(c).log("A PIN text could not be sent (phone's code " + getResultCode() + ")");
            Toast.makeText(c, "A text to a parent phone could not be sent. Check the signal.", Toast.LENGTH_LONG).show();
        }
    }

    /** "Reply with a text" when declining a call. */
    public static class QuickReply extends Service {
        @Override
        public int onStartCommand(Intent i, int flags, int id) {
            Uri to = i == null ? null : i.getData();
            CharSequence body = i == null ? null : i.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (to != null && body != null && body.length() > 0) Texts.send(this, TextsActivity.numberIn(to), body.toString());
            stopSelf(id);
            return START_NOT_STICKY;
        }
        @Override
        public IBinder onBind(Intent i) { return null; }
    }
}
