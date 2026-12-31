package au.family.approvedcalls.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reads and writes the parts of picture messages (MMS) that this app needs. Bad input gives null, never a crash. */
public final class MmsPdu {
    private static final int BCC_TO_TEXT_LIMIT = 0x80;
    private static final int H_CONTENT_LOCATION = 0x83, H_CONTENT_TYPE = 0x84, H_FROM = 0x89, H_TYPE = 0x8C,
            H_VERSION = 0x8D, H_STATUS = 0x95, H_TO = 0x97, H_TRANSACTION = 0x98;
    private static final int TYPE_SEND = 0x80, TYPE_NOTIFY_RESPONSE = 0x83, VERSION_1_2 = 0x92;

    public static final class Part {
        public final String type;
        public final byte[] data;
        final Charset charset;
        Part(String type, byte[] data, Charset charset) { this.type = type; this.data = data; this.charset = charset; }
        public String text() { return new String(data, charset); }
    }

    /** The sender's number, or null if it is hidden. */
    public String from;
    /** Where to fetch the message from (in a notice). */
    public String location;
    public String transaction;
    public final List<Part> parts = new ArrayList<>();

    private final byte[] d;
    private int i;

    private MmsPdu(byte[] d) { this.d = d; }

    /** Reads a notice or a fetched message. Returns null if it makes no sense. */
    public static MmsPdu read(byte[] data) {
        if (data == null || data.length == 0) return null;
        try {
            MmsPdu p = new MmsPdu(data);
            p.readAll();
            return p;
        } catch (RuntimeException e) { // cut short or damaged
            return null;
        }
    }

    private void readAll() {
        while (i < d.length) {
            int header = d[i++] & 0xff;
            if (header < BCC_TO_TEXT_LIMIT) { // a header written as text: skip its name and its value
                i--;
                readText();
                skipValue();
            } else if (header == H_CONTENT_TYPE) { // always the last header; the content follows
                readContentType();
                if (i < d.length) readParts();
                return;
            } else if (header == H_FROM) {
                int end = valueLength() + i;
                check(end);
                from = (d[i++] & 0xff) == 0x80 ? address(end) : null;
                i = end;
            } else if (header == H_CONTENT_LOCATION) {
                location = readText();
            } else if (header == H_TRANSACTION) {
                transaction = readText();
            } else {
                skipValue();
            }
        }
    }

    private String address(int end) {
        if ((d[i] & 0xff) <= 31) { // length and character set before the text
            valueLength();
            skipValue();
        }
        String s = readText();
        if (i > end) throw new IllegalArgumentException();
        int type = s.toUpperCase(Locale.ROOT).indexOf("/TYPE=");
        if (type >= 0) s = s.substring(0, type);
        return s.isEmpty() ? null : s;
    }

    private String contentType;
    private Charset contentCharset;

    private void readContentType() {
        contentCharset = StandardCharsets.UTF_8;
        int first = d[i] & 0xff;
        if (first >= 0x80) { i++; contentType = wellKnown(first & 0x7f); return; }
        if (first > 31) { contentType = readText().toLowerCase(Locale.ROOT); return; }
        int end = valueLength() + i;
        check(end);
        int media = d[i] & 0xff;
        if (media >= 0x80) { i++; contentType = wellKnown(media & 0x7f); }
        else contentType = readText().toLowerCase(Locale.ROOT);
        if (i < end && (d[i] & 0xff) == 0x81) { // character set
            i++;
            int v = d[i++] & 0xff, set = 0;
            if (v >= 0x80) set = v & 0x7f;
            else for (int n = 0; n < v && n < 4; n++) set = (set << 8) | (d[i++] & 0xff);
            if (set == 4) contentCharset = StandardCharsets.ISO_8859_1;
            else if (set == 1000 || set == 1015) contentCharset = StandardCharsets.UTF_16;
        }
        i = end;
    }

    private static String wellKnown(int n) {
        switch (n) {
            case 0x03: return "text/plain";
            case 0x1D: return "image/gif";
            case 0x1E: return "image/jpeg";
            case 0x20: return "image/png";
            case 0x23: return "application/vnd.wap.multipart.mixed";
            case 0x26: return "application/vnd.wap.multipart.alternative";
            case 0x33: return "application/vnd.wap.multipart.related";
            default: return "unknown/" + n;
        }
    }

    private void readParts() {
        if (!contentType.contains("multipart")) {
            parts.add(new Part(contentType, slice(i, d.length), contentCharset));
            return;
        }
        int count = uintvar();
        for (int n = 0; n < count && i < d.length; n++) {
            int headers = uintvar(), size = uintvar();
            int dataStart = i + headers;
            check(dataStart);
            check(dataStart + size);
            readContentType();
            parts.add(new Part(contentType, slice(dataStart, dataStart + size), contentCharset));
            i = dataStart + size;
        }
    }

    private byte[] slice(int from, int to) {
        byte[] b = new byte[to - from];
        System.arraycopy(d, from, b, 0, b.length);
        return b;
    }

    private void check(int end) { if (end < i || end > d.length) throw new IllegalArgumentException(); }

    private int uintvar() {
        int v = 0, b, n = 0;
        do {
            b = d[i++] & 0xff;
            v = (v << 7) | (b & 0x7f);
            if (++n > 5 || v < 0) throw new IllegalArgumentException();
        } while ((b & 0x80) != 0);
        return v;
    }

    private int valueLength() {
        int first = d[i++] & 0xff;
        if (first < 31) return first;
        if (first == 31) return uintvar();
        throw new IllegalArgumentException();
    }

    private void skipValue() {
        int first = d[i] & 0xff;
        if (first <= 31) { int n = valueLength(); check(i + n); i += n; }
        else if (first < 0x80) readText();
        else i++;
    }

    private String readText() {
        int start = i;
        while (d[i] != 0) i++;
        int end = i++;
        if (start < end && (d[start] == 0x7f || d[start] == '"')) start++;
        return new String(d, start, end - start, StandardCharsets.UTF_8);
    }

    // ---- writing ----

    /** A picture message ready to send. text may be null. */
    public static byte[] send(String to, String transaction, byte[] jpeg, String text) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(H_TYPE); o.write(TYPE_SEND);
        o.write(H_TRANSACTION); string(o, transaction);
        o.write(H_VERSION); o.write(VERSION_1_2);
        o.write(H_FROM); o.write(1); o.write(0x81); // the network fills in the number
        o.write(H_TO); string(o, to + "/TYPE=PLMN");
        o.write(H_CONTENT_TYPE); o.write(0x80 | 0x23);
        boolean hasText = text != null && !text.trim().isEmpty();
        uintvar(o, hasText ? 2 : 1);
        ByteArrayOutputStream h = new ByteArrayOutputStream();
        ByteArrayOutputStream type = new ByteArrayOutputStream();
        type.write(0x80 | 0x1E);
        type.write(0x85); string(type, "photo.jpg"); // name
        h.write(type.size()); write(h, type.toByteArray());
        h.write(0x8E); string(h, "photo.jpg"); // content location
        part(o, h.toByteArray(), jpeg);
        if (hasText) part(o, new byte[] {3, (byte) 0x83, (byte) 0x81, (byte) 0xEA}, text.getBytes(StandardCharsets.UTF_8));
        return o.toByteArray();
    }

    /** Tells the phone company that the message was fetched, so that it does not send the notice again. */
    public static byte[] fetched(String transaction) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(H_TYPE); o.write(TYPE_NOTIFY_RESPONSE);
        o.write(H_TRANSACTION); string(o, transaction);
        o.write(H_VERSION); o.write(VERSION_1_2);
        o.write(H_STATUS); o.write(0x81);
        return o.toByteArray();
    }

    private static void part(ByteArrayOutputStream o, byte[] headers, byte[] data) {
        uintvar(o, headers.length);
        uintvar(o, data.length);
        write(o, headers);
        write(o, data);
    }
    private static void write(ByteArrayOutputStream o, byte[] b) { o.write(b, 0, b.length); }
    private static void string(ByteArrayOutputStream o, String s) {
        write(o, s.getBytes(StandardCharsets.UTF_8));
        o.write(0);
    }
    private static void uintvar(ByteArrayOutputStream o, int v) {
        for (int shift = 28; shift > 0; shift -= 7) if (v >> shift != 0) o.write(0x80 | ((v >> shift) & 0x7f));
        o.write(v & 0x7f);
    }
}
