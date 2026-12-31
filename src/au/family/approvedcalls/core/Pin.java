package au.family.approvedcalls.core;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Salted, slow hash of the parent PIN, and the waiting time after wrong tries. */
public final class Pin {
    private static final int ITERATIONS = 150_000;
    private static final long[] DELAYS_MS = {30_000L, 60_000L, 300_000L, 900_000L, 3_600_000L};
    private static final int FREE_TRIES = 4;

    private Pin() {}

    public static boolean isAcceptable(String pin) {
        if (pin == null || !pin.matches("[0-9]{6,12}")) return false;
        if (pin.matches("(\\d)\\1+")) return false;
        return !"01234567890123".contains(pin) && !"98765432109876".contains(pin);
    }

    public static String create(String pin) throws GeneralSecurityException {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return ITERATIONS + ":" + hex(salt) + ":" + hex(hash(pin, salt, ITERATIONS));
    }

    public static boolean matches(String pin, String stored) throws GeneralSecurityException {
        String[] p = stored.split(":");
        return MessageDigest.isEqual(hash(pin, unhex(p[1]), Integer.parseInt(p[0])), unhex(p[2]));
    }

    /** Milliseconds still to wait. A restart starts the current wait again. */
    public static long waitLeft(int wrongTries, long nowElapsed, int nowBoot, long failElapsed, int failBoot) {
        if (wrongTries <= FREE_TRIES) return 0;
        long delay = DELAYS_MS[Math.min(wrongTries - FREE_TRIES - 1, DELAYS_MS.length - 1)];
        long since = nowBoot == failBoot ? nowElapsed - failElapsed : nowElapsed;
        return Math.max(0, delay - Math.max(0, since));
    }

    private static byte[] hash(String pin, byte[] salt, int iterations) throws GeneralSecurityException {
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec(pin.toCharArray(), salt, iterations, 256)).getEncoded();
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x & 0xff));
        return s.toString();
    }

    private static byte[] unhex(String s) {
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        return b;
    }
}
