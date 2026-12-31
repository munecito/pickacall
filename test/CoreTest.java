import au.family.approvedcalls.core.*;
import java.util.*;

/** Plain Java tests. Made-up numbers only (ACMA's ranges for fiction). */
public class CoreTest {
    static int run, failed;
    static void eq(String name, Object want, Object got) {
        run++;
        if (!Objects.equals(want, got)) { failed++; System.out.println("FAIL " + name + ": wanted " + want + ", got " + got); }
    }
    static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x & 0xff));
        return s.toString();
    }
    /** A made-up picture message notice: type, id, version, sender, class, size, expiry, address. */
    static byte[] mms(String from, boolean charset) throws Exception {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        o.write(new byte[] {(byte) 0x8C, (byte) 0x82, (byte) 0x98});
        o.write("T123\0".getBytes("UTF-8"));
        o.write(new byte[] {(byte) 0x8D, (byte) 0x92, (byte) 0x89});
        byte[] f = (from + "\0").getBytes("UTF-8");
        if (charset) { o.write(f.length + 3); o.write(0x80); o.write(f.length + 1); o.write(0xEA); }
        else { o.write(f.length + 1); o.write(0x80); }
        o.write(f);
        o.write(new byte[] {(byte) 0x8A, (byte) 0x80, (byte) 0x8E, 2, 0x10, 0x00, (byte) 0x88, 3, (byte) 0x81, 1, 60, (byte) 0x83});
        o.write("http://example.invalid/m\0".getBytes("UTF-8"));
        return o.toByteArray();
    }
    public static void main(String[] a) throws Exception {
        String m = "0491570156";
        for (String s : new String[] {"0491 570 156", "0491-570-156", "(0491) 570 156", "+61 491 570 156", "+61491570156",
                "+61 (0)491 570 156", "61491570156", "0011 61 491 570 156", "491570156", "1831 0491 570 156",
                "#31#0491570156", "*31#+61491570156", "0491570156,,123", "\u00a00491\u2011570\u2011156"}) eq("mobile " + s, m, PhoneNumbers.normalise(s));
        for (String area : new String[] {"2", "3", "7", "8"}) {
            eq("landline 0" + area, "0" + area + "70101234", PhoneNumbers.normalise("(0" + area + ") 7010 1234"));
            eq("landline +61" + area, "0" + area + "70101234", PhoneNumbers.normalise("+61 " + area + " 7010 1234"));
        }
        eq("1300", "1300975707", PhoneNumbers.normalise("1300 975 707"));
        eq("+61 1300", "1300975707", PhoneNumbers.normalise("+61 1300 975 707"));
        eq("1800", "1800975707", PhoneNumbers.normalise("1800 975 707"));
        eq("+61 1800", "1800975707", PhoneNumbers.normalise("+611800975707"));
        eq("13", "139999", PhoneNumbers.normalise("13 99 99"));
        eq("+61 13", "139999", PhoneNumbers.normalise("+61 13 9999"));
        eq("overseas", "+442079460000", PhoneNumbers.normalise("+44 20 7946 0000"));
        eq("overseas 0011", "+442079460000", PhoneNumbers.normalise("0011 44 20 7946 0000"));
        for (String bad : new String[] {null, "", "  ", "70101234", "049157015", "04915701567", "*21*0491570156#", "*#06#",
                "1900123456", "abc", "+", "++61491570156", "0491570156+1", "0000", "123"}) eq("not a number: " + bad, null, PhoneNumbers.normalise(bad));

        Set<String> ok = new HashSet<>(Arrays.asList(m, "0270101234"));
        eq("out approved", true, CallRules.allowOutgoing("+61491570156", false, true, ok));
        eq("out other", false, CallRules.allowOutgoing("0491570157", false, true, ok));
        eq("out one digit extra", false, CallRules.allowOutgoing("04915701561", false, true, ok));
        eq("out divert code", false, CallRules.allowOutgoing("*21*0491570156#", false, true, ok));
        eq("out null", false, CallRules.allowOutgoing(null, false, true, ok));
        eq("out switched off", true, CallRules.allowOutgoing("0491570157", false, false, ok));
        for (String e : new String[] {"000", "112", "106", "911", "0 0 0", "1831000", "#31#112"}) {
            eq("emergency out " + e, true, CallRules.allowOutgoing(e, false, true, Collections.<String>emptySet()));
            eq("emergency in " + e, true, CallRules.allowIncoming(e, true, Collections.<String>emptySet(), false));
        }
        eq("phone says emergency", true, CallRules.allowOutgoing("999", true, true, ok));
        eq("0000 is not emergency", false, CallRules.allowOutgoing("0000", false, true, ok));
        eq("in approved", true, CallRules.allowIncoming("+61270101234", true, ok, false));
        eq("in other", false, CallRules.allowIncoming("0270101235", true, ok, false));
        eq("in hidden", false, CallRules.allowIncoming(null, true, ok, false));
        eq("in switched off", true, CallRules.allowIncoming(null, false, ok, false));
        eq("in after emergency", true, CallRules.allowIncoming(null, true, ok, true));
        long h = CallRules.EMERGENCY_WINDOW_MS;
        eq("window open", true, CallRules.within(1000 + h, 5, 1000, 5, h));
        eq("window over", false, CallRules.within(1001 + h, 5, 1000, 5, h));
        eq("window other boot", false, CallRules.within(2000, 6, 1000, 5, h));
        eq("window never", false, CallRules.within(2000, 0, -1, 0, h));

        for (String s : new String[] {"Telstra", "myGov", "ALDImobile", "62226", "+62226", ""}) {
            eq("text from company " + s, false, CallRules.allowIncoming(s, true, ok, false));
        }
        MmsPdu n = MmsPdu.read(mms("+61491570156/TYPE=PLMN", false));
        eq("mms number", "+61491570156", n.from);
        eq("mms location", "http://example.invalid/m", n.location);
        eq("mms transaction", "T123", n.transaction);
        eq("mms with charset", "0491570156", MmsPdu.read(mms("0491570156/TYPE=PLMN", true)).from);
        eq("mms hidden", null, MmsPdu.read(new byte[] {(byte) 0x8C, (byte) 0x82, (byte) 0x89, 1, (byte) 0x81}).from);
        eq("mms empty", null, MmsPdu.read(new byte[0]));
        eq("mms null", null, MmsPdu.read(null));
        eq("mms bad length", null, MmsPdu.read(new byte[] {(byte) 0x89, 31, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x7f}));

        byte[] jpeg = new byte[70_000];
        new Random(1).nextBytes(jpeg);
        String words = "Hi \uD83D\uDE00 caf\u00e9";
        byte[] out = MmsPdu.send("+61491570156", "T9", jpeg, words);
        MmsPdu back = MmsPdu.read(out);
        eq("photo parts", 2, back.parts.size());
        eq("photo type", "image/jpeg", back.parts.get(0).type);
        eq("photo same", true, Arrays.equals(jpeg, back.parts.get(0).data));
        eq("photo text type", "text/plain", back.parts.get(1).type);
        eq("photo text and emoji", words, back.parts.get(1).text());
        eq("photo from is left to the network", null, back.from);
        eq("photo alone", 1, MmsPdu.read(MmsPdu.send("+61491570156", "T9", jpeg, " ")).parts.size());
        eq("ack", "8c83985439008d929581", hex(MmsPdu.fetched("T9")));
        eq("international", "+61491570156", PhoneNumbers.international(m));
        eq("international 1300", "1300975707", PhoneNumbers.international("1300975707"));

        // Related type with parameters, a SMIL page, a PNG and UTF-16 text, as other phones send it.
        java.io.ByteArrayOutputStream r = new java.io.ByteArrayOutputStream();
        r.write(new byte[] {(byte) 0x8C, (byte) 0x84, (byte) 0x8D, (byte) 0x92, (byte) 0x84, 5, (byte) 0xB3, (byte) 0x8A, 'a', 'b', 0, 3});
        byte[] smil = "application/smil\0".getBytes("UTF-8");
        r.write(smil.length); r.write(1); r.write(smil); r.write('x');
        r.write(1); r.write(4); r.write(0xA0); r.write(new byte[] {1, 2, 3, 4});
        r.write(6); r.write(4); r.write(new byte[] {5, (byte) 0x83, (byte) 0x81, 2, 3, (byte) 0xE8}); r.write(new byte[] {0, 'O', 0, 'K'});
        MmsPdu rel = MmsPdu.read(r.toByteArray());
        eq("related parts", 3, rel.parts.size());
        eq("related smil", "application/smil", rel.parts.get(0).type);
        eq("related png", "image/png", rel.parts.get(1).type);
        eq("related utf16", "OK", rel.parts.get(2).text());

        // Damaged messages must never crash the app.
        Random rnd = new Random(7);
        byte[] small = MmsPdu.send("+61491570156", "T9", new byte[] {1, 2, 3}, "Hi");
        for (byte[] src : new byte[][] {small, r.toByteArray(), mms("0491570156", true)}) {
            for (int i = 0; i <= src.length; i++) MmsPdu.read(Arrays.copyOf(src, i));
            for (int i = 0; i < 20_000; i++) {
                byte[] c = src.clone();
                for (int k = 0; k < 3; k++) c[rnd.nextInt(c.length)] = (byte) rnd.nextInt(256);
                MmsPdu.read(c);
            }
        }

        for (String weak : new String[] {null, "", "12345", "123456", "987654", "111111", "12345a", "1234567890123"}) eq("weak PIN " + weak, false, Pin.isAcceptable(weak));
        eq("good PIN", true, Pin.isAcceptable("295038"));
        String s1 = Pin.create("295038"), s2 = Pin.create("295038");
        eq("PIN right", true, Pin.matches("295038", s1));
        eq("PIN wrong", false, Pin.matches("295039", s1));
        eq("salt differs", false, s1.equals(s2));
        eq("PIN not stored", false, s1.contains("295038"));
        eq("4 tries free", 0L, Pin.waitLeft(4, 100, 1, 100, 1));
        eq("5th waits", 30_000L, Pin.waitLeft(5, 100, 1, 100, 1));
        eq("5th half", 15_000L, Pin.waitLeft(5, 15_100, 1, 100, 1));
        eq("5th over", 0L, Pin.waitLeft(5, 30_100, 1, 100, 1));
        eq("many", 3_600_000L, Pin.waitLeft(50, 100, 1, 100, 1));
        for (int i = 0; i < 200; i++) if (!ResetCode.make().matches("[0-9]{6}")) eq("code has 6 digits", true, false);
        long ten = ResetCode.LASTS_MS, day = ResetCode.DAY_MS;
        eq("code at once", true, ResetCode.usable(0, 1000, 5, 1000, 5));
        eq("code at 10 minutes", true, ResetCode.usable(4, 1000 + ten, 5, 1000, 5));
        eq("code too old", false, ResetCode.usable(0, 1001 + ten, 5, 1000, 5));
        eq("code after 5 tries", false, ResetCode.usable(5, 1000, 5, 1000, 5));
        eq("code after a restart", false, ResetCode.usable(0, 2000, 6, 1000, 5));
        eq("code never sent", false, ResetCode.usable(0, 2000, 0, -1, 0));
        eq("codes same day", 3, ResetCode.sentToday(3, 999 + day, 5, 1000, 5));
        eq("codes next day", 0, ResetCode.sentToday(3, 1000 + day, 5, 1000, 5));
        eq("restart gives no more codes", 3, ResetCode.sentToday(3, 2000, 6, 1000, 5));
        eq("code text has the code", true, ResetCode.codeText("012345").contains("012345"));
        eq("code text fits one SMS", true, ResetCode.codeText("012345").length() <= 160 && ResetCode.changedText().length() <= 160);
        eq("code hash hides it", false, Pin.create("012345").contains("012345"));
        eq("code right", true, Pin.matches("012345", Pin.create("012345")));
        eq("mobile", true, PhoneNumbers.isMobile(PhoneNumbers.normalise("+61 491 570 156")));
        eq("not a mobile", false, PhoneNumbers.isMobile("0270101234") || PhoneNumbers.isMobile(null) || PhoneNumbers.isMobile("1300975707"));
        eq("restart restarts wait", 3_590_000L, Pin.waitLeft(50, 10_000, 2, 900_000, 1));
        String one = "1 Jan 06:20  " + DeletedLine.make(1, "Nan"), many = "1 Jan 06:20  " + DeletedLine.make(12, "Nan");
        eq("deleted, one", "Deleted in Texts: 1 message with Nan", DeletedLine.make(1, "Nan"));
        eq("deleted, same person and day", 1, DeletedLine.already(one, "1 Jan", "Nan"));
        eq("deleted, counts on", 12, DeletedLine.already(many, "1 Jan", "Nan"));
        eq("deleted, other person", 0, DeletedLine.already(one, "1 Jan", "Mum"));
        eq("deleted, longer name", 0, DeletedLine.already(one, "1 Jan", "an"));
        eq("deleted, other day", 0, DeletedLine.already("11 Jan 06:20  " + DeletedLine.make(1, "Nan"), "1 Jan", "Nan"));
        eq("deleted, next day", 0, DeletedLine.already(one, "2 Jan", "Nan"));
        eq("deleted, blocked text with the same words", 0, DeletedLine.already("1 Jan 06:20  Blocked text from 1:  " + DeletedLine.make(3, "Nan"), "1 Jan", "Nan"));
        eq("deleted, empty log", 0, DeletedLine.already("", "1 Jan", "Nan") + DeletedLine.already(null, "1 Jan", "Nan"));
        System.out.println(run + " checks, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
