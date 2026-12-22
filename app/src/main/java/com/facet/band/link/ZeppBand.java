// SPDX-License-Identifier: AGPL-3.0-or-later
package com.facet.band.link;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/**
 * A conversation with a Xiaomi Smart Band 7 (Zepp OS 1.0) over Bluetooth Low Energy: signs in with the pairing key and
 * installs a face. Knows nothing about Android; the phone's side of the radio is a Radio.
 * The protocol was worked out by the people of Gadgetbridge (AGPL-3.0).
 */
public final class ZeppBand {
    /** The band's characteristics. Each call returns when the packet is on its way. */
    public interface Radio {
        int WRITE = 0x16, READ = 0x17, CONTROL = 0x1531, DATA = 0x1532;
        void send(int where, byte[] packet) throws IOException;
        /** Bytes that fit in one packet. */
        int room();
    }
    private static final int SIGN_IN = 0x0082, FACES = 0x0023;
    private static final int ASK = 0xd0, INFO = 0xd2, START = 0xd3, NEXT = 0xd4, COMPLETE = 0xd5, FINISH = 0xd6;

    private final Radio radio;
    private final byte[] key;
    private final MiBand.Log log;
    private final long patience;
    private final ArrayDeque<Object[]> messages = new ArrayDeque<>();      // endpoint, bytes
    private final ArrayDeque<byte[]> replies = new ArrayDeque<>();          // of the transfer
    private byte[] session;
    private int number;
    private byte handle;
    private String broken;
    // the message coming in
    private ByteArrayOutputStream part;
    private int partType, partLength;

    public ZeppBand(Radio radio, byte[] key, MiBand.Log log) { this(radio, key, log, 12_000); }
    ZeppBand(Radio radio, byte[] key, MiBand.Log log, long patience) { this.radio = radio; this.key = key; this.log = log; this.patience = patience; }

    private static byte[] aes(int mode, byte[] key, byte[] b) {
        try { Cipher c = Cipher.getInstance("AES/ECB/NoPadding"); c.init(mode, new SecretKeySpec(key, "AES")); return c.doFinal(b); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    private static int le32(byte[] b, int p) { return (b[p] & 255) | (b[p + 1] & 255) << 8 | (b[p + 2] & 255) << 16 | (b[p + 3] & 255) << 24; }
    private static void put32(byte[] b, int p, int v) { b[p] = (byte) v; b[p + 1] = (byte) (v >>> 8); b[p + 2] = (byte) (v >>> 16); b[p + 3] = (byte) (v >>> 24); }
    private byte[] keyFor(byte h) { byte[] k = new byte[16]; for (int i = 0; i < 16; i++) k[i] = (byte) (session[i] ^ h); return k; }

    // ------------------------------------------------------------------ from the radio, on any thread
    /** A packet from the band. where: Radio.READ or Radio.CONTROL. */
    public void got(int where, byte[] p) {
        byte[] ack = null;
        synchronized (this) {
            if (where == Radio.CONTROL) { if (p.length > 1 && p[0] == 0x10) replies.add(p); }
            else if (where == Radio.READ && p.length >= 5 && p[0] == 3) {
                int flags = p[1], at = 5;
                if ((flags & 1) != 0) {
                    if (p.length < 11) return;
                    partLength = le32(p, 5); partType = (p[9] & 255) | (p[10] & 255) << 8; at = 11;
                    part = new ByteArrayOutputStream();
                }
                if (part == null) return;
                if (part.size() < 1 << 20) part.write(p, at, p.length - at);
                if ((flags & 2) != 0) {
                    byte[] b = part.toByteArray();
                    part = null;
                    if ((flags & 8) != 0) b = session == null || b.length % 16 != 0 ? new byte[0] : aes(Cipher.DECRYPT_MODE, keyFor(p[3]), b);
                    if (partLength >= 0 && b.length >= partLength) { messages.add(new Object[]{partType, Arrays.copyOf(b, partLength)}); while (messages.size() > 64) messages.poll(); }
                }
                if ((flags & 4) != 0) ack = new byte[]{4, 0, p[3], 1, p[4]};
            }
            notifyAll();
        }
        if (ack != null) { byte[] a = ack; new Thread(() -> { try { radio.send(Radio.READ, a); } catch (IOException ignored) { } }).start(); }
    }
    /** The connection ended. */
    public synchronized void lost(String why) { broken = why; notifyAll(); }

    // ------------------------------------------------------------------ to the band
    private void say(int type, byte[] body, boolean secret) throws IOException {
        byte h = ++handle;
        byte[] b = body;
        if (secret) {
            b = new byte[(body.length + 8 + 15) / 16 * 16];
            System.arraycopy(body, 0, b, 0, body.length);
            put32(b, body.length, number++);
            CRC32 c = new CRC32();
            c.update(b, 0, body.length + 4);
            put32(b, body.length + 4, (int) c.getValue());
            b = aes(Cipher.ENCRYPT_MODE, keyFor(h), b);
        }
        for (int at = 0, n = 0; at < b.length; n++) {
            int head = n == 0 ? 11 : 5, len = Math.min(b.length - at, radio.room() - head);
            byte[] p = new byte[head + len];
            p[0] = 3;
            p[1] = (byte) ((secret ? 8 : 0) | (n == 0 ? 1 : 0) | (at + len == b.length ? 6 : 0));
            p[3] = h; p[4] = (byte) n;
            if (n == 0) { put32(p, 5, body.length); p[9] = (byte) type; p[10] = (byte) (type >>> 8); }
            System.arraycopy(b, at, p, head, len);
            radio.send(Radio.WRITE, p);
            at += len;
        }
    }
    private byte[] hear(int type, int first, int second, long millis) throws IOException {
        long end = System.currentTimeMillis() + millis;
        synchronized (this) {
            for (;;) {
                for (Object[] m; (m = messages.poll()) != null; ) { byte[] b = (byte[]) m[1]; if ((int) m[0] == type && b.length > 1 && (b[0] & 255) == first && (second < 0 || (b[1] & 255) == second)) return b; }
                pause(end);
                if (System.currentTimeMillis() > end) return null;
            }
        }
    }
    private void pause(long end) throws IOException {
        if (broken != null) throw new MiBand.Trouble(MiBand.Why.LOST, broken);
        long left = end - System.currentTimeMillis();
        try { if (left > 0) wait(left); } catch (InterruptedException e) { throw new MiBand.Trouble(MiBand.Why.LOST, "stopped"); }
        if (broken != null) throw new MiBand.Trouble(MiBand.Why.LOST, broken);
    }

    /** Shows the band that we know the pairing key. */
    public void open() throws IOException {
        byte[] mine = new byte[24];
        new SecureRandom().nextBytes(mine);
        say(SIGN_IN, Keys.join(new byte[]{4, 2, 0, 2}, Curve.open(mine)), false);
        byte[] a = hear(SIGN_IN, 0x10, 4, patience);
        if (a == null) throw new MiBand.Trouble(MiBand.Why.SILENT, "no answer to the sign-in");
        if (a.length < 67 || a[2] != 1) throw new MiBand.Trouble(MiBand.Why.WRONG_KEY, "the band refused the sign-in");
        byte[] random = Arrays.copyOfRange(a, 3, 19), shared;
        try { shared = Curve.shared(mine, Arrays.copyOfRange(a, 19, 67)); } catch (IllegalArgumentException | ArithmeticException e) { throw new MiBand.Trouble(MiBand.Why.REFUSED, "unusable key"); }
        byte[] s = new byte[16];
        for (int i = 0; i < 16; i++) s[i] = (byte) (shared[i + 8] ^ key[i]);
        synchronized (this) { session = s; number = le32(shared, 0); }
        say(SIGN_IN, Keys.join(new byte[]{5}, aes(Cipher.ENCRYPT_MODE, key, random), aes(Cipher.ENCRYPT_MODE, s, random)), false);
        a = hear(SIGN_IN, 0x10, 5, patience);
        if (a == null) throw new MiBand.Trouble(MiBand.Why.SILENT, "no answer to the key");
        if (a.length < 3 || a[2] != 1) throw new MiBand.Trouble(MiBand.Why.WRONG_KEY, "the key doesn't belong to this band (" + (a.length > 2 ? a[2] : 0) + ")");
        log.line("signed in");
    }

    /** The numbers of the faces on the band; null when it doesn't tell. */
    public List<Integer> faces() throws IOException {
        say(FACES, new byte[]{5}, true);
        byte[] a = hear(FACES, 6, -1, patience / 2);
        if (a == null || a.length < 3 || a[1] != 1) return null;
        List<Integer> l = new ArrayList<>();
        for (int i = 0, n = a[2] & 255; i < n && 7 + 4 * i <= a.length; i++) l.add(le32(a, 3 + 4 * i));
        return l;
    }
    /** The number of the face it shows; 0 when it doesn't tell. */
    public int current() throws IOException {
        say(FACES, new byte[]{9}, true);
        byte[] a = hear(FACES, 10, -1, patience / 2);
        return a == null || a.length < 5 ? 0 : le32(a, 1);
    }
    public boolean use(int id) throws IOException {
        byte[] b = new byte[5];
        b[0] = 7;
        put32(b, 1, id);
        say(FACES, b, true);
        return hear(FACES, 8, -1, patience / 2) != null;
    }

    // ------------------------------------------------------------------ the transfer
    private byte[] control(int what, byte... more) throws IOException {
        byte[] b = new byte[1 + more.length];
        b[0] = (byte) what;
        System.arraycopy(more, 0, b, 1, more.length);
        synchronized (this) { replies.clear(); }
        radio.send(Radio.CONTROL, b);
        return reply(what);
    }
    private byte[] reply(int what) throws IOException {
        long end = System.currentTimeMillis() + patience * 2;
        synchronized (this) {
            for (;;) {
                for (byte[] r; (r = replies.poll()) != null; ) {
                    if ((r[1] & 255) != what) continue;
                    if (what == NEXT && r.length >= 6 || r.length > 2 && r[2] == 1) return r;
                    int code = r.length > 2 ? r[2] & 255 : 0;
                    log.line("step " + Integer.toHexString(what) + " refused (" + code + ")");
                    throw new MiBand.Trouble(what == START && code == 0x47 ? MiBand.Why.FULL : what == INFO && code == 0x22 ? MiBand.Why.LOW_BATTERY : what == FINISH || what == COMPLETE ? MiBand.Why.BROKEN : MiBand.Why.REFUSED, "step " + Integer.toHexString(what) + " (" + code + ")");
                }
                pause(end);
                if (System.currentTimeMillis() > end) throw new MiBand.Trouble(MiBand.Why.SILENT, "no answer to step " + Integer.toHexString(what));
            }
        }
    }

    public static boolean isFace(byte[] f) { return f.length > 100 && f[0] == 0x50 && f[1] == 0x4b && f[2] == 3 && f[3] == 4; }

    /** Sends a face file (a zip with app.json) and has the band install it. */
    public void install(byte[] file, MiBand.Progress p) throws IOException {
        if (!isFace(file)) throw new MiBand.Trouble(MiBand.Why.NOT_A_FACE, "not a Band 7 face");
        byte[] a = control(ASK);
        if (a.length < 6) throw new MiBand.Trouble(MiBand.Why.REFUSED, "no transfer size");
        int piece = (a[4] & 255) | (a[5] & 255) << 8;
        if (piece < 20) throw new MiBand.Trouble(MiBand.Why.REFUSED, "transfer size " + piece);
        log.line("face of " + file.length + " bytes, pieces of " + piece + ", packets of " + radio.room());
        CRC32 c = new CRC32();
        c.update(file);
        byte[] info = new byte[13];
        info[0] = 8;                                                       // a watch face or app
        put32(info, 1, file.length);
        put32(info, 5, (int) c.getValue());
        info[9] = a[4]; info[10] = a[5]; info[11] = 0; info[12] = (byte) 0xff;
        control(INFO, info);
        synchronized (this) { replies.clear(); }
        control(START, (byte) 1);
        int room = radio.room(), at = 0, back = 0;
        while (at < file.length) {
            int end = Math.min(file.length, at + piece);
            for (int i = at; i < end; i += room) radio.send(Radio.DATA, Arrays.copyOfRange(file, i, Math.min(end, i + room)));
            int next = le32(reply(NEXT), 2);
            if (next < 0 || next > file.length || next > end) throw new MiBand.Trouble(MiBand.Why.REFUSED, "asked for " + next);
            if (next != end) { log.line("goes back to " + next); if (++back > 40) throw new MiBand.Trouble(MiBand.Why.LOST, "the band keeps asking again"); }
            at = next;
            p.at((int) (99L * at / file.length));
        }
        control(COMPLETE);
        control(FINISH);
        log.line("installed");
        p.at(100);
    }
}
