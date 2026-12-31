package au.family.approvedcalls.core;

/** Turns the different ways of writing one phone number into a single form (Australian rules). */
public final class PhoneNumbers {
    private PhoneNumbers() {}

    /** Returns one standard form, or null if this is not a number that can be approved. */
    public static String normalise(String raw) {
        if (raw == null) return null;
        String s = stripCallerIdPrefix(clean(raw));
        if (s == null || s.isEmpty() || s.indexOf('*') >= 0 || s.indexOf('#') >= 0) return null;
        if (s.lastIndexOf('+') > 0) return null;

        if (s.startsWith("+")) {
            s = s.substring(1);
        } else if (s.startsWith("0011")) {
            s = s.substring(4);
        } else if (s.startsWith("61") && s.length() == 11) {
            // 61491570156: international form with the plus sign missing
        } else {
            return domestic(s);
        }
        if (s.startsWith("61")) {
            String rest = s.substring(2);
            if (rest.startsWith("0")) rest = rest.substring(1); // +61 (0)4...
            if (rest.matches("[23478]\\d{8}")) return "0" + rest;
            return domestic(rest);
        }
        return s.matches("[1-9]\\d{6,14}") ? "+" + s : null;
    }

    /** True for an Australian mobile in the form that normalise returns. */
    public static boolean isMobile(String n) { return n != null && n.matches("04\\d{8}"); }

    /** The +61 form of a number from normalise, for picture messages. Others are returned unchanged. */
    public static String international(String n) {
        return n != null && n.matches("0[23478]\\d{8}") ? "+61" + n.substring(1) : n;
    }

    private static String domestic(String s) {
        if (s.matches("0[23478]\\d{8}")) return s;
        if (s.matches("4\\d{8}")) return "0" + s;
        if (s.matches("1[38]00\\d{6}")) return s;
        if (s.matches("180\\d{4}")) return s;
        if (s.matches("13\\d{4}")) return s;
        return null;
    }

    /** Digits for the emergency check: separators and any hide/show caller ID prefix removed. */
    public static String dialled(String raw) {
        if (raw == null) return "";
        String s = clean(raw);
        return s == null ? "" : stripCallerIdPrefix(s);
    }

    private static String clean(String raw) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == ',' || c == ';') break; // digits sent after the call is answered
            int digit = Character.digit(c, 10);
            if (digit >= 0) b.append((char) ('0' + digit));
            else if (c == '+' || c == '*' || c == '#') b.append(c);
            else if (Character.isLetter(c)) return null;
        }
        return b.toString();
    }

    private static String stripCallerIdPrefix(String s) {
        if (s == null) return null;
        for (String p : new String[] {"1831", "1832", "#31#", "*31#"}) {
            if (s.startsWith(p) && s.length() > p.length()) return s.substring(p.length());
        }
        return s;
    }
}
