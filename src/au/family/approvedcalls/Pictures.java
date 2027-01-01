package au.family.approvedcalls;

import android.app.PendingIntent;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.provider.Telephony.Sms;
import android.telephony.SmsManager;
import au.family.approvedcalls.core.CallRules;
import au.family.approvedcalls.core.MmsPdu;
import au.family.approvedcalls.core.PhoneNumbers;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Photos sent and received as picture messages. Kept inside this app. */
final class Pictures {
    static final Uri CHANGED = Uri.parse("content://" + FileProvider.AUTHORITY + "/changed");
    private static final String NOT_OPENED = "[A photo or attachment came, but it could not be fetched.]";

    private Pictures() {}

    private static final class Db extends SQLiteOpenHelper {
        Db(Context c) { super(c, "pictures", null, 1); }
        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE picture (_id INTEGER PRIMARY KEY, number TEXT NOT NULL, body TEXT, file TEXT, "
                    + "date INTEGER NOT NULL, type INTEGER NOT NULL, read INTEGER NOT NULL)");
            db.execSQL("CREATE TABLE notice (location TEXT PRIMARY KEY, sender TEXT, tid TEXT, sub INTEGER)");
        }
        @Override
        public void onUpgrade(SQLiteDatabase db, int from, int to) { }
    }
    private static Db db;
    private static synchronized SQLiteDatabase db(Context c) {
        if (db == null) db = new Db(c.getApplicationContext());
        return db.getWritableDatabase();
    }

    private static File photoDir(Context c) {
        File f = new File(c.getFilesDir(), "photos");
        f.mkdirs();
        return f;
    }

    // ---- receiving ----

    static void noticeCame(Context c, byte[] data, int sub) {
        MmsPdu n = MmsPdu.read(data);
        if (n == null || n.location == null) return;
        boolean allow = true;
        String note = null;
        Store store = null;
        try {
            store = new Store(c);
            allow = CallRules.allowIncoming(n.from, store.isOn(), store.numbers(), store.emergencyCallMadeRecently());
            if (!allow) note = "Blocked picture message from " + (n.from == null ? "hidden number" : n.from);
        } catch (Throwable t) {
            note = "ERROR, picture message allowed: " + t.getClass().getSimpleName();
        }
        ContentValues v = new ContentValues();
        v.put("location", n.location);
        v.put("sender", n.from);
        v.put("tid", n.transaction);
        v.put("sub", sub);
        // The phone company may send the same notice again: handle it once.
        if (db(c).insertWithOnConflict("notice", null, v, SQLiteDatabase.CONFLICT_IGNORE) < 0) return;
        IncomingService.log(store, note);
        if (!allow) return;
        String name = "in-" + UUID.randomUUID();
        try {
            Intent done = new Intent(c, TextReceivers.Fetched.class)
                    .setData(FileProvider.uri(name)).putExtra("location", n.location);
            sms(c, sub).downloadMultimediaMessage(c, n.location, FileProvider.uri(name), null,
                    PendingIntent.getBroadcast(c, 0, done, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT));
        } catch (Exception e) {
            save(c, n.from, NOT_OPENED, null, Sms.MESSAGE_TYPE_INBOX);
            Texts.notify(c, Texts.key(n.from), NOT_OPENED);
        }
    }

    static void fetched(Context c, Uri uri, String location, boolean ok) {
        File file = FileProvider.file(c, uri);
        String sender = null, tid = null;
        int sub = -1;
        try (Cursor q = db(c).query("notice", null, "location=?", new String[] {location}, null, null, null)) {
            if (q.moveToFirst()) {
                sender = q.getString(q.getColumnIndexOrThrow("sender"));
                tid = q.getString(q.getColumnIndexOrThrow("tid"));
                sub = q.getInt(q.getColumnIndexOrThrow("sub"));
            }
        }
        StringBuilder text = new StringBuilder();
        List<String> photos = new ArrayList<>();
        boolean other = false;
        try {
            MmsPdu m = ok && file != null ? MmsPdu.read(Files.readAllBytes(file.toPath())) : null;
            ok = m != null && !m.parts.isEmpty();
            if (ok) {
                for (MmsPdu.Part p : m.parts) {
                    if (p.type.startsWith("image/")) {
                        File f = new File(photoDir(c), UUID.randomUUID() + ".img");
                        Files.write(f.toPath(), p.data);
                        photos.add(f.getName());
                    } else if (p.type.equals("text/plain")) {
                        if (text.length() > 0) text.append('\n');
                        text.append(p.text());
                    } else if (!p.type.contains("smil")) {
                        other = true;
                    }
                }
            }
        } catch (IOException e) {
            ok = false;
        } finally {
            if (file != null) file.delete();
        }
        if (!ok) text.append(NOT_OPENED);
        if (other) text.append(text.length() > 0 ? "\n" : "").append("[An attachment that this app cannot open.]");
        String body = text.toString();
        if (photos.isEmpty()) save(c, sender, body, null, Sms.MESSAGE_TYPE_INBOX);
        for (int n = 0; n < photos.size(); n++)
            save(c, sender, n == photos.size() - 1 ? body : "", photos.get(n), Sms.MESSAGE_TYPE_INBOX);
        Texts.notify(c, Texts.key(sender), body.isEmpty() ? "Photo" : body);
        if (ok && tid != null) sayFetched(c, tid, sub);
    }

    private static void sayFetched(Context c, String tid, int sub) {
        try {
            String name = "ack-" + UUID.randomUUID();
            Files.write(FileProvider.file(c, FileProvider.uri(name)).toPath(), MmsPdu.fetched(tid));
            Intent done = new Intent(c, TextReceivers.PhotoSent.class).setData(FileProvider.uri(name));
            sms(c, sub).sendMultimediaMessage(c, FileProvider.uri(name), null, null,
                    PendingIntent.getBroadcast(c, 0, done, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT));
        } catch (Exception ignored) {
            // only a courtesy to the phone company
        }
    }

    // ---- sending ----

    /** Runs off the main thread. Returns null when handed to the phone, or the reason it was not. */
    static String send(Context c, String key, Uri photo, String text) {
        long row = -1;
        try {
            if (!Texts.maySend(c, key)) return "This number is not on the approved list. Ask your parent.";
            SmsManager sms = sms(c, -1);
            android.os.Bundle rules = sms.getCarrierConfigValues();
            int max = rules == null ? 300 * 1024 : rules.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE, 300 * 1024);
            int limit = Math.min(Math.max(max, 100 * 1024), 1024 * 1024) - 8 * 1024 - (text == null ? 0 : text.length() * 4);
            byte[] jpeg = shrink(c, photo, limit);
            if (jpeg == null) return "This photo could not be made small enough to send.";
            File kept = new File(photoDir(c), UUID.randomUUID() + ".img");
            Files.write(kept.toPath(), jpeg);
            row = save(c, key, text, kept.getName(), Sms.MESSAGE_TYPE_OUTBOX);
            hand(c, sms, key, jpeg, text, row);
            return null;
        } catch (Exception e) {
            if (row >= 0) setType(c, row, Sms.MESSAGE_TYPE_FAILED);
            return "The photo was not sent: " + e.getMessage();
        }
    }

    /** Tries a photo marked "Not sent" again, in its own row. Runs off the main thread. */
    static String sendAgain(Context c, String key, Texts.Message m) {
        try {
            if (!Texts.maySend(c, key)) return "This number is not on the approved list. Ask your parent.";
            byte[] jpeg = Files.readAllBytes(new File(photoDir(c), m.photo).toPath());
            ContentValues v = new ContentValues();
            v.put("type", Sms.MESSAGE_TYPE_OUTBOX);
            v.put("date", System.currentTimeMillis());
            // Only a row still marked failed is taken, so two taps cannot send it twice.
            if (db(c).update("picture", v, "_id=? AND type=?",
                    new String[] {String.valueOf(m.id), String.valueOf(Sms.MESSAGE_TYPE_FAILED)}) == 0) return null;
            c.getContentResolver().notifyChange(CHANGED, null);
            hand(c, sms(c, -1), key, jpeg, m.body, m.id);
            return null;
        } catch (Exception e) {
            setType(c, m.id, Sms.MESSAGE_TYPE_FAILED);
            return "The photo was not sent: " + e.getMessage();
        }
    }

    private static void hand(Context c, SmsManager sms, String key, byte[] jpeg, String text, long row) throws IOException {
        String name = "out-" + UUID.randomUUID();
        Files.write(FileProvider.file(c, FileProvider.uri(name)).toPath(),
                MmsPdu.send(PhoneNumbers.international(key), "T" + Long.toHexString(System.nanoTime()), jpeg, text));
        Intent done = new Intent(c, TextReceivers.PhotoSent.class).setData(FileProvider.uri(name)).putExtra("row", row);
        sms.sendMultimediaMessage(c, FileProvider.uri(name), null, null,
                PendingIntent.getBroadcast(c, 0, done, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT));
    }

    static void sendResult(Context c, Uri file, long row, int code) {
        File f = FileProvider.file(c, file);
        if (f != null) f.delete();
        if (row < 0) return;
        boolean ok = code == android.app.Activity.RESULT_OK;
        setType(c, row, ok ? Sms.MESSAGE_TYPE_SENT : Sms.MESSAGE_TYPE_FAILED);
        if (!ok) IncomingService.log(new Store(c), "A photo could not be sent (phone's code " + code + ")");
    }

    private static byte[] shrink(Context c, Uri photo, int limit) throws IOException {
        for (int side : new int[] {1600, 1200, 900, 640}) {
            Bitmap b = decode(ImageDecoder.createSource(c.getContentResolver(), photo), side);
            for (int quality = 85; quality >= 55; quality -= 15) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.JPEG, quality, o);
                if (o.size() <= limit) return o.toByteArray();
            }
        }
        return null;
    }

    private static Bitmap decode(ImageDecoder.Source s, int side) throws IOException {
        return ImageDecoder.decodeBitmap(s, (d, info, src) -> {
            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            int w = info.getSize().getWidth(), h = info.getSize().getHeight(), big = Math.max(w, h);
            if (big > side) d.setTargetSize(Math.max(1, (int) ((long) w * side / big)), Math.max(1, (int) ((long) h * side / big)));
        });
    }

    /** Returns null if the photo cannot be shown. */
    static Bitmap load(Context c, String file, int side) {
        try {
            return decode(ImageDecoder.createSource(new File(photoDir(c), file)), side);
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    // ---- storage ----

    private static long save(Context c, String number, String body, String file, int type) {
        ContentValues v = new ContentValues();
        v.put("number", Texts.key(number));
        v.put("body", body == null ? "" : body);
        v.put("file", file);
        v.put("date", System.currentTimeMillis());
        v.put("type", type);
        v.put("read", type == Sms.MESSAGE_TYPE_INBOX ? 0 : 1);
        long id = db(c).insert("picture", null, v);
        c.getContentResolver().notifyChange(CHANGED, null);
        return id;
    }
    private static void setType(Context c, long row, int type) {
        ContentValues v = new ContentValues();
        v.put("type", type);
        db(c).update("picture", v, "_id=?", new String[] {String.valueOf(row)});
        c.getContentResolver().notifyChange(CHANGED, null);
    }
    static boolean delete(Context c, long row, String file) {
        if (db(c).delete("picture", "_id=?", new String[] {String.valueOf(row)}) == 0) return false;
        if (file != null) new File(photoDir(c), file).delete();
        c.getContentResolver().notifyChange(CHANGED, null);
        return true;
    }
    static List<Texts.Message> conversation(Context c, String key) {
        List<Texts.Message> out = new ArrayList<>();
        try (Cursor q = db(c).query("picture", new String[] {"body", "date", "type", "file", "_id"}, "number=?",
                new String[] {key}, null, null, "date DESC", "100")) {
            while (q.moveToNext()) out.add(new Texts.Message(q.getLong(4), true, q.getString(0), q.getLong(1), q.getInt(2), q.getString(3)));
        }
        return out;
    }
    static Set<String> numbers(Context c, boolean unreadOnly) {
        Set<String> s = new LinkedHashSet<>();
        try (Cursor q = db(c).query(true, "picture", new String[] {"number"}, unreadOnly ? "read=0" : null, null, null, null, null, null)) {
            while (q.moveToNext()) s.add(q.getString(0));
        }
        return s;
    }
    static void markRead(Context c, String key) {
        ContentValues v = new ContentValues();
        v.put("read", 1);
        db(c).update("picture", v, "number=? AND read=0", new String[] {key});
    }

    private static SmsManager sms(Context c, int sub) {
        SmsManager m = c.getSystemService(SmsManager.class);
        return sub >= 0 ? m.createForSubscriptionId(sub) : m;
    }
}
