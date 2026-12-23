// SPDX-License-Identifier: AGPL-3.0-or-later
package com.facet.band.link;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;

/**
 * A conversation with a Xiaomi Smart Band 9, 10 or 11 over Bluetooth serial: signs in with the pairing key,
 * lists the faces and installs one. Knows nothing about Android, so it can be tested on a computer.
 * The protocol was worked out by the people of Gadgetbridge (AGPL-3.0) and AstroBox (AGPL-3.0).
 *
 * One thread calls the public methods; a second one, started here, reads.
 */
public final class MiBand implements Closeable {
    public interface Log { void line(String s); }
    public interface Progress { void at(int percent); }

    /** Why something didn't work, for the app to explain. */
    public enum Why { SILENT, BUSY, WRONG_KEY, LOST, REFUSED, LOW_BATTERY, FULL, TOO_MANY, NOT_A_FACE, BROKEN }
    public static final class Trouble extends IOException {
        public final Why why;
        Trouble(Why why, String m) { super(m); this.why = why; }
    }
    public static final class Face {
        public final String id, name;
        public final boolean current, removable;
        public final long version;
        Face(Wire.In f) { id = f.text(1); name = f.text(2); current = f.num(3, 0) == 1; removable = f.num(4, 0) == 1; version = f.num(5, 0); }
    }
    public static final class Info {
        public final String model, firmware;
        public final int battery;
        Info(String model, String firmware, int battery) { this.model = model; this.firmware = firmware; this.battery = battery; }
    }

    private static final int ACK = 1, NAK = 0, SETUP = 2, DATA = 3, COMMANDS = 1, FILES = 2, PLAIN = 1, SECRET = 2;
    private static final int TRIES = 3;
    private final long patience;                          // how long an unanswered frame waits before it is sent again
    private final InputStream in;
    private final OutputStream out;
    private final byte[] key;
    private final Log log;
    private final Object writing = new Object();

    // everything below is guarded by this
    private final ArrayDeque<Wire.In> inbox = new ArrayDeque<>();
    private final ArrayDeque<byte[]> waiting = new ArrayDeque<>();      // frames the band hasn't confirmed, oldest first
    private int next, expect = -1, window = 32, largest = 64512, retries, nakAt = -1;
    private long since, nakTime;
    private boolean again, open, version;
    private byte[] encrypt, decrypt;
    private IOException broken;
    private volatile boolean closed;

    public MiBand(InputStream in, OutputStream out, byte[] key, Log log) { this(in, out, key, log, 10_000); }
    MiBand(InputStream in, OutputStream out, byte[] key, Log log, long patience) {
        this.in = in; this.out = out; this.key = key; this.log = log; this.patience = patience;
    }

    // ------------------------------------------------------------------ frames
    private static int le16(byte[] b, int p) { return (b[p] & 255) | (b[p + 1] & 255) << 8; }

    static int crc16(byte[] b, int from, int n) {
        int c = 0;
        for (int i = from; i < from + n; i++) { c ^= b[i] & 255; for (int j = 0; j < 8; j++) c = (c & 1) != 0 ? c >>> 1 ^ 0xa001 : c >>> 1; }
        return c;
    }
    static byte[] frame(int type, int seq, byte[] body) {
        byte[] f = new byte[8 + body.length];
        f[0] = f[1] = (byte) 0xa5;
        f[2] = (byte) type;
        f[3] = (byte) seq;
        f[4] = (byte) body.length; f[5] = (byte) (body.length >>> 8);
        int c = crc16(body, 0, body.length);
        f[6] = (byte) c; f[7] = (byte) (c >>> 8);
        System.arraycopy(body, 0, f, 8, body.length);
        return f;
    }
    private void write(byte[] b) throws IOException {
        try { synchronized (writing) { out.write(b); out.flush(); } } catch (IOException e) { throw new Trouble(Why.LOST, String.valueOf(e.getMessage())); }
    }

    private int filled;
    private byte[] buffer = new byte[1 << 17];
    private void fill(int n) throws IOException {
        while (filled < n) {
            int r = in.read(buffer, filled, buffer.length - filled);
            if (r < 0) throw new EOFException("closed");
            filled += r;
        }
    }
    private void drop(int n) { System.arraycopy(buffer, n, buffer, 0, filled - n); filled -= n; }

    private void read() {
        try {
            while (!closed) {
                fill(4);
                if (buffer[0] == (byte) 0xa5 && buffer[1] == (byte) 0xa5) {
                    fill(8);
                    int n = le16(buffer, 4);
                    fill(8 + n);
                    if (crc16(buffer, 8, n) != le16(buffer, 6)) { log.line("damaged frame"); drop(1); continue; }
                    int type = buffer[2] & 15, seq = buffer[3] & 255;
                    byte[] body = Arrays.copyOfRange(buffer, 8, 8 + n);
                    drop(8 + n);
                    take(type, seq, body);
                } else if (buffer[0] == (byte) 0xba && buffer[1] == (byte) 0xdc && buffer[2] == (byte) 0xfe) {
                    fill(8);
                    int n = le16(buffer, 5);                       // the answer to the version question, in the older framing
                    fill(8 + n);
                    log.line("protocol " + (n > 3 ? buffer[10] & 255 : 0));
                    drop(8 + n);
                    synchronized (this) { version = true; notifyAll(); }
                } else drop(1);
            }
        } catch (IOException | RuntimeException e) {
            synchronized (this) { if (broken == null) broken = closed ? new Trouble(Why.LOST, "closed") : new Trouble(Why.LOST, String.valueOf(e.getMessage())); notifyAll(); }
        }
    }

    private void take(int type, int seq, byte[] body) throws IOException {
        byte[] reply = null;
        synchronized (this) {
            if (type == ACK) confirmed(seq);
            else if (type == NAK) {
                confirmed(seq - 1 & 255);
                long now = System.currentTimeMillis();
                // the band asks for the same frame once for every later one it got; one answer is enough
                if (!waiting.isEmpty() && (nakAt != seq || now - nakTime > patience / 4)) { log.line("band asks for frame " + seq + " again"); nakAt = seq; nakTime = now; again = true; }
            } else if (type == SETUP && body.length > 0) {
                int op = body[0] & 255;
                for (int p = 1; p + 3 <= body.length; ) {
                    int k = body[p], n = le16(body, p + 1);
                    p += 3;
                    if (p + n > body.length) break;
                    if (k == 2 && n == 2 && le16(body, p) > 0) largest = le16(body, p);
                    if (k == 3 && n == 2 && le16(body, p) > 0) window = Math.min(le16(body, p), 100);
                    p += n;
                }
                log.line("session " + op + ", window " + window + ", largest " + largest);
                if (op == 2) open = true;
            } else if (type == DATA && body.length >= 2) {
                if (expect < 0) expect = seq;
                int ahead = seq - expect & 255;
                if (ahead == 0) {
                    expect = expect + 1 & 255;
                    reply = frame(ACK, seq, new byte[0]);
                    if ((body[0] & 15) == COMMANDS) {
                        byte[] b = Arrays.copyOfRange(body, 2, body.length);
                        if (body[1] == SECRET && decrypt != null) b = Keys.ctr(decrypt, b);
                        try { inbox.add(new Wire.In(b)); while (inbox.size() > 64) inbox.poll(); } catch (IllegalArgumentException e) { log.line("unreadable command, " + b.length + " bytes"); }
                    }
                } else reply = ahead < 128 ? frame(NAK, expect, new byte[0]) : frame(ACK, expect - 1 & 255, new byte[0]);
            }
            notifyAll();
        }
        if (reply != null) write(reply);
    }

    /** The band has everything up to this number. */
    private void confirmed(int seq) {
        boolean any = false;
        while (!waiting.isEmpty() && (seq - (waiting.peek()[3] & 255) & 255) < 128) { waiting.poll(); any = true; }
        if (any) { retries = 0; since = System.currentTimeMillis(); }
    }

    /** Waits a little for news from the band, and sends again what got lost. */
    private void rest() throws IOException {
        List<byte[]> lost = null;
        synchronized (this) {
            if (broken != null) throw broken;
            try { wait(100); } catch (InterruptedException e) { throw new Trouble(Why.LOST, "stopped"); }
            if (broken != null) throw broken;
            boolean late = !waiting.isEmpty() && System.currentTimeMillis() - since > patience;
            if (late || again) {
                again = false;
                if (!waiting.isEmpty()) {
                    if (++retries > TRIES) throw new Trouble(Why.LOST, "the band stopped answering");
                    log.line("sending " + waiting.size() + " frames again");
                    lost = new ArrayList<>(waiting);
                    since = System.currentTimeMillis();
                }
            }
        }
        if (lost != null) for (byte[] f : lost) write(f);
    }

    private void send(int channel, int how, byte[] body) throws IOException {
        byte[] f;
        for (;;) {
            synchronized (this) {
                if (broken != null) throw broken;
                if (waiting.size() < window) {
                    byte[] p = how == SECRET ? Keys.ctr(encrypt, body) : body;
                    f = frame(DATA, next, Keys.join(new byte[]{(byte) channel, (byte) how}, p));
                    next = next + 1 & 255;
                    if (waiting.isEmpty()) since = System.currentTimeMillis();
                    waiting.add(f);
                    break;
                }
            }
            rest();
        }
        write(f);
    }

    // ------------------------------------------------------------------ commands
    private void ask(int type, int sub, Wire w) throws IOException {
        Wire c = new Wire().num(1, type).num(2, sub);
        if (w != null) c.sub(type == 1 ? 3 : type == 2 ? 4 : type == 4 ? 6 : 24, w);
        send(COMMANDS, type == 1 ? PLAIN : SECRET, c.done());
    }
    /** The next answer of this kind; null when none comes in time. Other commands of the band are let go. */
    private Wire.In answer(int type, int sub, long millis) throws IOException {
        long end = System.currentTimeMillis() + millis;
        for (;;) {
            synchronized (this) {
                for (Wire.In c; (c = inbox.poll()) != null; ) if (c.num(1, -1) == type && c.num(2, 0) == sub) return c;
            }
            if (System.currentTimeMillis() > end) return null;
            rest();
        }
    }
    private synchronized void forget() { inbox.clear(); }

    /** Says hello and proves that we know the pairing key. */
    public void open(String phone, int api) throws IOException {
        Thread t = new Thread(this::read, "band");
        t.setDaemon(true);
        t.start();
        write(new byte[]{(byte) 0xba, (byte) 0xdc, (byte) 0xfe, 0, (byte) 0xc0, 3, 0, 0, 0, 0, (byte) 0xef});
        waitFor(() -> version, patience / 2);
        byte[] hello = {1, 1, 3, 0, 1, 0, 0, 2, 2, 0, 0, (byte) 0xfc, 3, 2, 0, 32, 0, 4, 2, 0, 0x10, 0x27};
        boolean up = false;
        for (int i = 0; i < 3 && !up; i++) { write(frame(SETUP, 0, hello)); up = waitFor(() -> open, patience / 2); }
        if (!up) throw new Trouble(Why.SILENT, "no session");

        byte[] mine = new byte[16];
        new SecureRandom().nextBytes(mine);
        ask(1, 26, new Wire().sub(30, new Wire().bytes(1, mine)));
        Wire.In a = answer(1, 26, 12_000);
        if (a == null) throw new Trouble(Why.SILENT, "no answer to the sign-in");
        Wire.In v = a.sub(3).sub(31);
        byte[] theirs = v.bytes(1), proof = v.bytes(2);
        if (theirs.length != 16) throw new Trouble(Why.WRONG_KEY, "the band refused the sign-in");
        byte[] k = Keys.session(key, mine, theirs), dec = Arrays.copyOf(k, 16), enc = Arrays.copyOfRange(k, 16, 32);
        if (!MessageDigest.isEqual(Keys.hmac(dec, Keys.join(theirs, mine)), proof)) throw new Trouble(Why.WRONG_KEY, "the key doesn't belong to this band");
        byte[] me = new Wire().num(1, 0).real(2, api).text(3, phone).num(4, 224).text(5, "EN").done();
        byte[] nonce = Keys.join(Arrays.copyOfRange(k, 36, 40), new byte[8]);
        synchronized (this) { decrypt = dec; encrypt = enc; }
        ask(1, 27, new Wire().sub(32, new Wire().bytes(1, Keys.hmac(enc, Keys.join(mine, theirs))).bytes(2, Keys.ccm(enc, nonce, me))));
        a = answer(1, 27, 12_000);
        if (a == null) throw new Trouble(Why.SILENT, "no answer to the key");
        Wire.In c = a.sub(3);
        if (a.num(100, 0) != 0 || c.has(33) && c.sub(33).num(1, 1) == 0) throw new Trouble(Why.WRONG_KEY, "the band refused the key");
        log.line("signed in");
    }
    private interface Test { boolean ok(); }
    private boolean waitFor(Test t, long millis) throws IOException {
        long end = System.currentTimeMillis() + millis;
        for (;;) {
            synchronized (this) { if (t.ok()) return true; }
            if (System.currentTimeMillis() > end) return false;
            rest();
        }
    }

    public Info info() throws IOException {
        ask(2, 2, null);
        Wire.In a = answer(2, 2, 6000);
        Wire.In d = a == null ? new Wire.In(new byte[0]) : a.sub(4).sub(3);
        ask(2, 1, null);
        a = answer(2, 1, 6000);
        return new Info(d.text(4), d.text(2), a == null ? -1 : (int) a.sub(4).sub(2).sub(1).num(1, -1));
    }

    /** The faces on the band; null when it doesn't tell. */
    public List<Face> faces() throws IOException {
        ask(4, 0, null);
        Wire.In a = answer(4, 0, 8000);
        if (a == null) return null;
        List<Face> l = new ArrayList<>();
        for (Wire.In f : a.sub(6).sub(1).all(1)) l.add(new Face(f));
        return l;
    }
    public boolean use(String id) throws IOException { return simple(1, id); }
    public boolean remove(String id) throws IOException { return simple(2, id); }
    private boolean simple(int sub, String id) throws IOException {
        ask(4, sub, new Wire().text(2, id));
        Wire.In a = answer(4, sub, 10_000);
        return a != null && a.sub(6).num(4, 1) == 1;
    }

    /** The number a face file carries for itself; null when it isn't a face for these bands. */
    public static String idOf(byte[] f) {
        if (f.length < 0xa8 || f[0] != 0x5a || f[1] != (byte) 0xa5 || f[2] != 0x34 || f[3] != 0x12) return null;
        int n = 0;
        while (n < 32 && f[0x28 + n] != 0) n++;
        String id = new String(f, 0x28, n, java.nio.charset.StandardCharsets.US_ASCII);
        return id.matches("[0-9]{1,31}") ? id : null;
    }

    /** The same file under another number; null when the number stands in the face's own code too, which would then look for its files in the wrong place. */
    static byte[] renumber(byte[] f, String from, String to) {
        byte[] a = from.getBytes(java.nio.charset.StandardCharsets.US_ASCII), b = to.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        if (a.length != b.length) return null;
        for (int i = 0x28 + a.length; i <= f.length - a.length; i++) { int k = 0; while (k < a.length && f[i + k] == a[k]) k++; if (k == a.length) return null; }
        byte[] o = f.clone();
        System.arraycopy(b, 0, o, 0x28, b.length);
        return o;
    }
    /** A number for the next version of a face: its own if that one is free, or one close to it. */
    private static String fresh(String id, List<Face> l) {
        for (int n = 0; n < 1000; n++) {
            String t = n == 0 ? id : id.substring(0, id.length() - 3) + String.format(java.util.Locale.ROOT, "%03d", (Integer.parseInt(id.substring(id.length() - 3)) + n * 7) % 1000);
            boolean free = true;
            for (Face f : l) free &= !f.id.equals(t);
            if (free) return t;
        }
        return id;
    }

    /**
     * Sends a face, waits until the band has installed it and shows it. A band goes on showing the
     * version it has when a new one comes with the same number. So a new version gets another number,
     * and the old one is removed once the new one is there.
     * before: the number an earlier version got, or null. Returns the number this one has now.
     */
    public String install(byte[] file, String before, Progress p) throws IOException {
        String own = idOf(file), id = own;
        if (id == null) throw new Trouble(Why.NOT_A_FACE, "not a face");
        long version = le16(file, 4) | (long) le16(file, 6) << 16;
        List<Face> l = faces();
        Face old = null;
        if (l != null) for (Face f : l) if (f.id.equals(before) || old == null && f.id.equals(own)) old = f;
        boolean there = false;
        if (old != null) {
            String next = own.length() > 6 ? fresh(own, l) : own;
            byte[] moved = next.equals(own) ? file : renumber(file, own, next);
            if (moved != null && !next.equals(old.id)) { file = moved; id = next; } else {
                // its number has to stay: the old one goes first
                if (clear(l, old.id)) l = faces();
                if (l != null) for (Face f : l) if (f.id.equals(id)) { there = true; version = Math.max(version, f.version + 1); }
                old = null;
            }
        }
        log.line("face " + own + (id.equals(own) ? "" : " as " + id) + ", " + file.length + " bytes, " + (old != null ? "takes the place of " + old.id : there ? "replaces one" : "new"));
        int slice;
        try { slice = prepare(id, file.length, version, there); } catch (Trouble e) {
            if (old == null || e.why != Why.FULL && e.why != Why.TOO_MANY) throw e;
            log.line("no room for both");                            // then the old one has to go first after all
            clear(l, old.id);
            old = null;
            slice = prepare(id, file.length, version, there);
        }

        byte[] md5 = Keys.hash("MD5", file);
        ask(22, 0, new Wire().sub(1, new Wire().num(1, 16).bytes(2, md5).num(3, file.length)));
        Wire.In a = answer(22, 0, 30_000);
        if (a == null) throw new Trouble(Why.SILENT, "no answer to the transfer");
        Wire.In r = a.sub(24).sub(2);
        refuse((int) r.num(2, 0), "transfer");
        if (r.num(5, 0) > 0) slice = (int) r.num(5, 0);
        if (slice <= 0) slice = 2048;
        slice = Math.min(slice, largest);
        int have = (int) Math.min(Math.max(0, r.num(4, 0)), file.length);          // kept from an earlier try
        byte[] rest = Arrays.copyOfRange(file, have, file.length);
        byte[] head = Keys.join(new byte[]{0, 16}, md5, int32(rest.length));
        CRC32 crc = new CRC32();
        crc.update(head);
        crc.update(rest);
        byte[] all = Keys.join(head, rest, int32((int) crc.getValue()));
        int size = Math.max(16, slice - 6), parts = (all.length + size - 1) / size;
        log.line("slices of " + slice + ", " + parts + " parts" + (have > 0 ? ", continues at " + have : ""));
        if (parts > 65535) throw new Trouble(Why.REFUSED, "too many parts");
        forget();
        for (int i = 0, shown = -1; i < parts; i++) {
            int from = i * size, n = Math.min(size, all.length - from);
            byte[] b = new byte[4 + n];
            b[0] = (byte) parts; b[1] = (byte) (parts >>> 8); b[2] = (byte) (i + 1); b[3] = (byte) (i + 1 >>> 8);
            System.arraycopy(all, from, b, 4, n);
            send(FILES, PLAIN, b);
            int left;
            synchronized (this) { left = waiting.size(); }
            int now = (int) (99L * Math.max(0, i + 1 - left) / parts);
            if (now != shown) p.at(shown = now);
        }
        if (!waitFor(waiting::isEmpty, patience * (TRIES + 1))) throw new Trouble(Why.LOST, "the last parts weren't confirmed");
        p.at(99);
        a = answer(4, 5, patience * 6);
        if (a != null) {
            int code = (int) a.sub(6).sub(7).num(2, 2);
            log.line("result " + code);
            if (code < 2) throw new Trouble(Why.BROKEN, "the band couldn't install it (" + code + ")");
        } else {
            l = faces();
            boolean ok = l == null;
            if (l != null) for (Face f : l) ok |= f.id.equals(id);
            if (!ok) throw new Trouble(Why.BROKEN, "the band didn't keep it");
        }
        if (there) away(l, id);                                      // makes it load the face again
        if (!use(id)) log.line("not shown by itself");
        if (old != null) { boolean gone = remove(old.id); if (!gone) { waitFor(() -> false, patience / 4); gone = remove(old.id); } log.line(gone ? "the old one is gone" : "the old one stays"); }
        p.at(100);
        return id;
    }

    /** Shows another face, since the one in use can't be removed. */
    private boolean away(List<Face> l, String id) throws IOException {
        Face other = null;
        for (Face f : l) if (!f.id.equals(id) && (other == null || other.removable && !f.removable)) other = f;
        return other != null && use(other.id);
    }
    /** Takes the face with this number off the band; false when it isn't there. */
    private boolean clear(List<Face> l, String id) throws IOException {
        Face old = null;
        if (l != null) for (Face f : l) if (f.id.equals(id)) old = f;
        if (old == null) return false;
        if (old.current && !away(l, id)) log.line("no other face to show meanwhile");
        for (int i = 0; i < 2; i++) { if (remove(id)) { log.line("the old one is gone"); return true; } waitFor(() -> false, patience / 4); }
        log.line("the old one stays");
        return true;
    }

    private int prepare(String id, int size, long version, boolean there) throws IOException {
        for (int turn = 0; ; turn++) {
            ask(4, 4, new Wire().sub(6, new Wire().text(1, id).num(2, size).num(3, version)));
            Wire.In a = answer(4, 4, 30_000);
            if (a == null) throw new Trouble(Why.SILENT, "no answer to the install");
            Wire.In f = a.sub(6), reply = f.sub(9);                 // newer bands answer with more
            int status = (int) (f.has(9) ? reply.num(2, 0) : f.num(5, 0));
            if ((status == 2 || status == 5) && there && turn == 0) { log.line("status " + status + ", removing the old one"); remove(id); continue; }
            refuse(status, "install");
            return (int) reply.num(4, 0);
        }
    }
    private static void refuse(int status, String what) throws Trouble {
        if (status == 0) return;
        Why w = status == 1 ? Why.BUSY : status == 3 ? Why.FULL : status == 4 ? Why.LOW_BATTERY : status == 7 ? Why.TOO_MANY : Why.REFUSED;
        throw new Trouble(w, what + " refused (" + status + ")");
    }
    private static byte[] int32(int v) { return new byte[]{(byte) v, (byte) (v >>> 8), (byte) (v >>> 16), (byte) (v >>> 24)}; }

    @Override public void close() {
        closed = true;
        try { in.close(); } catch (IOException ignored) { }
        try { out.close(); } catch (IOException ignored) { }
    }
}
