package au.family.approvedcalls.core;

import java.security.SecureRandom;

/** The rules for the code that is texted when the parent PIN is forgotten. Free of Android code, for testing on a PC. */
public final class ResetCode {
    public static final long LASTS_MS = 10 * 60 * 1000L;
    public static final long DAY_MS = 24 * 60 * 60 * 1000L;
    public static final int TRIES = 5, PER_DAY = 3;

    private ResetCode() {}

    public static String make() { return String.format("%06d", new SecureRandom().nextInt(1_000_000)); }

    /** A code stops working after 10 minutes, after 5 tries, or when the phone restarts. */
    public static boolean usable(int tries, long now, int boot, long sentAt, int sentBoot) {
        return tries < TRIES && CallRules.within(now, boot, sentAt, sentBoot, LASTS_MS);
    }

    /** Codes already sent in the current day. A restart starts the day again, so it does not give more codes. */
    public static int sentToday(int count, long now, int boot, long firstAt, int firstBoot) {
        long since = boot == firstBoot ? now - firstAt : now;
        return since >= DAY_MS ? 0 : count;
    }

    public static String codeText(String code) {
        return "Pickacall: " + code + " is the code to reset the parent PIN. It lasts 10 minutes. "
                + "Not you? Someone pressed Forgot PIN on the phone.";
    }
    public static String changedText() {
        return "Pickacall: the parent PIN was just changed with a texted code. Not you? Check the phone.";
    }
}
