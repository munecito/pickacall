package au.family.approvedcalls.core;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** The allow or block decision, kept free of Android code so that it can be tested on a PC. */
public final class CallRules {
    public static final long EMERGENCY_WINDOW_MS = 60 * 60 * 1000L;
    private static final Set<String> ALWAYS_EMERGENCY =
            new HashSet<>(Arrays.asList("000", "112", "106", "911"));

    private CallRules() {}

    public static boolean isKnownEmergency(String raw) {
        return ALWAYS_EMERGENCY.contains(PhoneNumbers.dialled(raw));
    }

    public static boolean allowOutgoing(String raw, boolean phoneSaysEmergency, boolean on, Set<String> approved) {
        if (phoneSaysEmergency || isKnownEmergency(raw) || !on) return true;
        String n = PhoneNumbers.normalise(raw);
        return n != null && approved.contains(n);
    }

    /** raw is null when the caller's number is hidden. */
    public static boolean allowIncoming(String raw, boolean on, Set<String> approved,
            boolean emergencyCallMadeRecently) {
        if (!on || emergencyCallMadeRecently || isKnownEmergency(raw)) return true;
        String n = PhoneNumbers.normalise(raw);
        return n != null && approved.contains(n);
    }

    /** Uses time since start-up, so changing the phone's clock has no effect. */
    public static boolean within(long nowElapsed, int nowBoot, long thenElapsed, int thenBoot, long window) {
        return thenElapsed >= 0 && nowBoot == thenBoot && nowElapsed >= thenElapsed
                && nowElapsed - thenElapsed <= window;
    }
}
