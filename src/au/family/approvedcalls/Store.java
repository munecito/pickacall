package au.family.approvedcalls;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import au.family.approvedcalls.core.CallRules;
import au.family.approvedcalls.core.DeletedLine;
import au.family.approvedcalls.core.ResetCode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Settings, list and log. Kept in storage that is readable straight after a restart, before the first unlock. */
final class Store {
    private static final int LOG_LINES = 200;
    private static final Object LOCK = new Object();
    private final Context context;
    private final SharedPreferences settings;
    private final SharedPreferences people; // number -> name

    Store(Context c) {
        context = c.createDeviceProtectedStorageContext();
        settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        people = context.getSharedPreferences("people", Context.MODE_PRIVATE);
    }

    boolean isOn() { return settings.getBoolean("on", false); }
    void setOn(boolean on) { settings.edit().putBoolean("on", on).commit(); }

    String pinHash() { return settings.getString("pin", null); }
    void setPinHash(String h) { settings.edit().putString("pin", h).commit(); }

    Map<String, String> people() {
        Map<String, String> m = new TreeMap<>();
        for (Map.Entry<String, ?> e : people.getAll().entrySet()) m.put(e.getKey(), String.valueOf(e.getValue()));
        return m;
    }
    Set<String> numbers() { return new HashSet<>(people.getAll().keySet()); }
    void add(String number, String name) { people.edit().putString(number, name).commit(); }
    void remove(String number) { people.edit().remove(number).commit(); }

    /** The contact this app made for a number, or 0. */
    long contactId(String number) { return settings.getLong("contact:" + number, 0); }
    void setContactId(String number, long id) {
        if (id > 0) settings.edit().putLong("contact:" + number, id).commit();
        else settings.edit().remove("contact:" + number).commit();
    }

    /** What to show for a person: a name from Faces.GRAPHICS, Faces.PHOTO, or empty for initials. */
    String face(String number) { return settings.getString("face:" + number, Faces.INITIALS); }
    void setFace(String number, String face) { put("face:" + number, face.isEmpty() ? null : face); }
    /** The file of the parent's photo of a person, or null. Kept when a graphic is chosen instead. */
    String photo(String number) { return settings.getString("photo:" + number, null); }
    void setPhoto(String number, String file) { put("photo:" + number, file); }
    /** True when this app put a graphic on a contact that it did not make. */
    boolean lent(String number) { return settings.getBoolean("lent:" + number, false); }
    void setLent(String number, boolean yes) {
        if (yes) settings.edit().putBoolean("lent:" + number, true).commit();
        else settings.edit().remove("lent:" + number).commit();
    }
    private void put(String key, String value) { settings.edit().putString(key, value).commit(); } // null removes it

    /** The two phones that get the Forgot PIN code. Empty when not set up. */
    List<String> resetNumbers() {
        List<String> l = new ArrayList<>();
        String a = settings.getString("reset1", null), b = settings.getString("reset2", null);
        if (a != null && b != null) { l.add(a); l.add(b); }
        return l;
    }
    void setResetNumbers(String a, String b) { settings.edit().putString("reset1", a).putString("reset2", b).commit(); }

    String codeHash() { return settings.getString("code", null); }
    int codesToday() {
        return ResetCode.sentToday(settings.getInt("codes", 0), now(), boot(), settings.getLong("codesAt", 0), settings.getInt("codesBoot", 0));
    }
    void saveCode(String hash) {
        int sent = codesToday();
        SharedPreferences.Editor e = settings.edit().putString("code", hash).putInt("codeTries", 0)
                .putLong("codeAt", now()).putInt("codeBoot", boot()).putInt("codes", sent + 1);
        if (sent == 0) e.putLong("codesAt", now()).putInt("codesBoot", boot());
        e.commit();
    }
    boolean codeUsable() {
        return codeHash() != null && ResetCode.usable(settings.getInt("codeTries", 0), now(), boot(),
                settings.getLong("codeAt", -1), settings.getInt("codeBoot", -1));
    }
    void addCodeTry() { settings.edit().putInt("codeTries", settings.getInt("codeTries", 0) + 1).commit(); }
    void clearCode() { settings.edit().remove("code").commit(); }

    int wrongTries() { return settings.getInt("wrong", 0); }
    long lastWrong() { return settings.getLong("wrongAt", 0); }
    int lastWrongBoot() { return settings.getInt("wrongBoot", 0); }
    void addWrongTry() {
        settings.edit().putInt("wrong", wrongTries() + 1).putLong("wrongAt", now()).putInt("wrongBoot", boot()).commit();
    }
    void clearWrongTries() { settings.edit().putInt("wrong", 0).commit(); }

    void emergencyCallMade() {
        settings.edit().putLong("emergencyAt", now()).putInt("emergencyBoot", boot()).commit();
    }
    boolean emergencyCallMadeRecently() {
        return CallRules.within(now(), boot(), settings.getLong("emergencyAt", -1),
                settings.getInt("emergencyBoot", -1), CallRules.EMERGENCY_WINDOW_MS);
    }

    static long now() { return SystemClock.elapsedRealtime(); }
    int boot() { return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, 0); }

    String log() { return settings.getString("log", ""); }
    void clearLog() { settings.edit().remove("log").commit(); }
    /** One line for each person and day, without the words of the message. */
    void logDeleted(String name) {
        synchronized (LOCK) {
            String all = log();
            int end = all.indexOf('\n');
            String today = new SimpleDateFormat("d MMM", Locale.ENGLISH).format(new Date());
            int already = DeletedLine.already(end < 0 ? all : all.substring(0, end), today, name);
            if (already > 0) settings.edit().putString("log", end < 0 ? "" : all.substring(end + 1)).commit();
            log(DeletedLine.make(already + 1, name));
        }
    }
    void log(String line) {
        synchronized (LOCK) {
            String[] old = log().split("\n");
            StringBuilder b = new StringBuilder(new SimpleDateFormat("d MMM HH:mm", Locale.ENGLISH).format(new Date()))
                    .append("  ").append(line);
            for (int i = 0; i < old.length && i < LOG_LINES - 1; i++) if (!old[i].isEmpty()) b.append('\n').append(old[i]);
            settings.edit().putString("log", b.toString()).apply();
        }
    }
}
