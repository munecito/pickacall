package au.family.approvedcalls.core;

/**
 * The log line about messages deleted in Texts. Messages with one person deleted on one day share a line,
 * so that deleting many cannot push the blocked calls and texts out of the log. Free of Android code, for testing on a PC.
 */
public final class DeletedLine {
    private static final String START = "Deleted in Texts: ", MIDDLE = " with ";

    private DeletedLine() {}

    public static String make(int count, String name) {
        return START + count + (count == 1 ? " message" : " messages") + MIDDLE + name;
    }

    /** How many the newest log line already counts for this person today, or 0 when a new line is needed. */
    public static int already(String newest, String today, String name) {
        if (newest == null || !newest.startsWith(today + " ")) return 0;
        int from = newest.indexOf("  " + START);
        if (from != today.length() + 6) return 0; // the day, a space and the time, such as "1 Jan 06:20"
        String rest = newest.substring(from + 2 + START.length());
        int space = rest.indexOf(' ');
        try {
            int count = space <= 0 ? 0 : Integer.parseInt(rest.substring(0, space));
            return count > 0 && newest.endsWith("  " + make(count, name)) ? count : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
