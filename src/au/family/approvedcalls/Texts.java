package au.family.approvedcalls;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.provider.Telephony.Sms;
import android.telephony.SmsManager;
import au.family.approvedcalls.core.CallRules;
import au.family.approvedcalls.core.PhoneNumbers;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Receiving, sending and reading texts. Allowed texts are kept in Android's normal message store. */
final class Texts {
    private static final String CHANNEL = "texts";
    private static final int MAX_READ = 3000, MAX_SHOWN = 300;

    static final class Message {
        final String body; final long date; final int type;
        final String photo; // file name, or null
        final long id; final boolean picture; // the row, and which of the two stores it is in
        Message(long id, boolean picture, String body, long date, int type, String photo) {
            this.id = id; this.picture = picture; this.body = body; this.date = date; this.type = type; this.photo = photo;
        }
    }

    private Texts() {}

    /** One form for one number. Senders that are names, such as companies, are kept as they are. */
    static String key(String address) {
        String n = PhoneNumbers.normalise(address);
        return n != null ? n : address == null ? "" : address.trim();
    }

    static String nameOf(Context c, String key) {
        String name = new Store(c).people().get(key);
        return name != null ? name : key.isEmpty() ? "Hidden number" : key;
    }

    static void received(Context c, String address, String body, long sentAt, int subscription) {
        boolean allow = true;
        String note = null;
        Store store = null;
        try {
            store = new Store(c);
            allow = CallRules.allowIncoming(address, store.isOn(), store.numbers(), store.emergencyCallMadeRecently());
            if (!allow) note = "Blocked text from " + (address == null ? "hidden number" : address) + ": " + oneLine(body);
        } catch (Throwable t) {
            note = "ERROR, text allowed: " + t.getClass().getSimpleName();
        }
        IncomingService.log(store, note);
        if (!allow) return;
        ContentValues v = new ContentValues();
        v.put(Sms.ADDRESS, address == null ? "" : address);
        v.put(Sms.BODY, body);
        v.put(Sms.DATE, System.currentTimeMillis());
        v.put(Sms.DATE_SENT, sentAt);
        v.put(Sms.READ, 0);
        v.put(Sms.SEEN, 0);
        if (subscription >= 0) v.put(Sms.SUBSCRIPTION_ID, subscription);
        c.getContentResolver().insert(Sms.Inbox.CONTENT_URI, v);
        notify(c, key(address), body);
    }

    static void notify(Context c, String key, String body) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(CHANNEL, "Texts", NotificationManager.IMPORTANCE_HIGH));
        Intent open = new Intent(c, TextsActivity.class).setData(Uri.fromParts("smsto", key, null));
        m.notify(key, 1, new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.notify_texts)
                .setColor(c.getColor(R.color.icon_texts_back))
                .setLargeIcon(Icon.createWithResource(c, R.mipmap.icon_texts))
                .setContentTitle(nameOf(c, key))
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, 0, open,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .build());
    }

    static boolean maySend(Context c, String address) {
        Store store = new Store(c);
        return CallRules.allowOutgoing(address, false, store.isOn(), store.numbers());
    }

    /** Returns null when the text was handed to the phone, or the reason it was not. */
    static String send(Context c, String address, String body) {
        Uri row = null;
        try {
            if (!maySend(c, address)) {
                new Store(c).log("Blocked text to " + address);
                return "This number is not on the approved list. Ask your parent.";
            }
            ContentValues v = new ContentValues();
            v.put(Sms.ADDRESS, address);
            v.put(Sms.BODY, body);
            v.put(Sms.DATE, System.currentTimeMillis());
            v.put(Sms.READ, 1);
            v.put(Sms.SEEN, 1);
            v.put(Sms.TYPE, Sms.MESSAGE_TYPE_OUTBOX);
            row = c.getContentResolver().insert(Sms.CONTENT_URI, v);
            hand(c, address, body, row);
            return null;
        } catch (Exception e) {
            if (row != null) setType(c, row, Sms.MESSAGE_TYPE_FAILED);
            return "The text was not sent: " + e.getMessage();
        }
    }

    /** Tries a text marked "Not sent" again, in its own row. Returns null, or the reason it was not sent. */
    static String sendAgain(Context c, String address, Message m) {
        Uri row = ContentUris.withAppendedId(Sms.CONTENT_URI, m.id);
        try {
            if (!maySend(c, address)) {
                new Store(c).log("Blocked text to " + address);
                return "This number is not on the approved list. Ask your parent.";
            }
            ContentValues v = new ContentValues();
            v.put(Sms.TYPE, Sms.MESSAGE_TYPE_OUTBOX);
            v.put(Sms.DATE, System.currentTimeMillis());
            // Only a row still marked failed is taken, so two taps cannot send it twice.
            if (c.getContentResolver().update(row, v, Sms.TYPE + "=" + Sms.MESSAGE_TYPE_FAILED, null) == 0) return null;
            hand(c, address, m.body, row);
            return null;
        } catch (Exception e) {
            setType(c, row, Sms.MESSAGE_TYPE_FAILED);
            return "The text was not sent: " + e.getMessage();
        }
    }

    private static void hand(Context c, String address, String body, Uri row) {
        SmsManager sms = c.getSystemService(SmsManager.class);
        ArrayList<String> parts = sms.divideMessage(body);
        ArrayList<PendingIntent> sent = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            Intent done = new Intent(c, TextReceivers.Sent.class).setData(row);
            sent.add(PendingIntent.getBroadcast(c, i, done, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        }
        sms.sendMultipartTextMessage(address, null, parts, sent, null);
    }

    static void sendResult(Context c, Uri row, boolean ok) {
        if (row == null) return;
        // A long text has several parts: one failed part marks the whole text as failed.
        try (Cursor q = c.getContentResolver().query(row, new String[] {Sms.TYPE}, null, null, null)) {
            if (q == null || !q.moveToFirst() || q.getInt(0) == Sms.MESSAGE_TYPE_FAILED) return;
        }
        setType(c, row, ok ? Sms.MESSAGE_TYPE_SENT : Sms.MESSAGE_TYPE_FAILED);
    }

    private static void setType(Context c, Uri row, int type) {
        ContentValues v = new ContentValues();
        v.put(Sms.TYPE, type);
        c.getContentResolver().update(row, v, null, null);
    }

    /** Oldest first. */
    static List<Message> conversation(Context c, String key) {
        List<Message> out = new ArrayList<>();
        try (Cursor q = c.getContentResolver().query(Sms.CONTENT_URI,
                new String[] {Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.TYPE, Sms._ID}, null, null, Sms.DATE + " DESC")) {
            for (int n = 0; q != null && n < MAX_READ && out.size() < MAX_SHOWN && q.moveToNext(); n++) {
                if (key.equals(key(q.getString(0)))) out.add(new Message(q.getLong(4), false, q.getString(1), q.getLong(2), q.getInt(3), null));
            }
        }
        out.addAll(Pictures.conversation(c, key));
        out.sort((a, b) -> Long.compare(a.date, b.date));
        return out;
    }

    /** Deletes one message for good and notes it in the parent's log. False when it could not be deleted. */
    static boolean delete(Context c, String key, Message m) {
        try {
            boolean gone = m.picture ? Pictures.delete(c, m.id, m.photo)
                    : c.getContentResolver().delete(ContentUris.withAppendedId(Sms.CONTENT_URI, m.id), null, null) > 0;
            if (gone) new Store(c).logDeleted(nameOf(c, key));
            return gone;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static Set<String> unread(Context c) { return keys(c, Sms.READ + "=0"); }
    static Set<String> everyone(Context c) { return keys(c, null); }

    private static Set<String> keys(Context c, String where) {
        Set<String> s = new LinkedHashSet<>();
        try (Cursor q = c.getContentResolver().query(Sms.CONTENT_URI, new String[] {Sms.ADDRESS}, where, null, Sms.DATE + " DESC")) {
            for (int n = 0; q != null && n < MAX_READ && q.moveToNext(); n++) s.add(key(q.getString(0)));
        }
        s.addAll(Pictures.numbers(c, where != null));
        return s;
    }

    static void markRead(Context c, String key) {
        c.getSystemService(NotificationManager.class).cancel(key, 1);
        Pictures.markRead(c, key);
        ContentValues v = new ContentValues();
        v.put(Sms.READ, 1);
        v.put(Sms.SEEN, 1);
        try (Cursor q = c.getContentResolver().query(Sms.CONTENT_URI, new String[] {Sms._ID, Sms.ADDRESS}, Sms.READ + "=0", null, null)) {
            while (q != null && q.moveToNext()) {
                if (key.equals(key(q.getString(1))))
                    c.getContentResolver().update(ContentUris.withAppendedId(Sms.CONTENT_URI, q.getLong(0)), v, null, null);
            }
        }
    }

    private static String oneLine(String s) {
        String t = s == null ? "" : s.replaceAll("\\s+", " ");
        return t.length() > 300 ? t.substring(0, 300) + "..." : t;
    }
}
