// SPDX-License-Identifier: AGPL-3.0-or-later
package com.facet.band.link;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/** Installs faces on a pretend Smart Band 7. Run with: java -cp ... Link7Test [face files], or Link7Test serve <port> <key> for the app on an emulator. */
public final class Link7Test {
    // secrets of both sides and what they must agree on, from the implementation in Gadgetbridge
    static final String[][] AGREED = {{"4c9326bb9805fa8f85882c12eae724cef0c62e118427f594", "8aefa5c428c43c93a69a323a734632dae3b40aa98428525a", "96d5e56426edf8f5631bca525c8a8a40f6d97d3205000000a4c116f8e1d5b2064e2ba754d48eeb34ffaa99bf03000000"}, {"8b2882ce1db70511aa21a207cc6f5c6960d8a8cf13559d22", "3ccc06f2a7df67dd9e8c192748ac3fb673dd07e9b6d79c93", "d7538020870a2daa70337cc7d74306a48058e2cf03000000d9e89ed26ff9234344c76111f3a1af08a25bebb106000000"}};

    static final class Case { String name; boolean wrongKey, dies; int refuse, code = 1, back, room = 244, piece = 4096, pace; MiBand.Why expected; }

    static final class PretendBand7 {
        interface Phone { void got(int where, byte[] p) throws IOException; }
        final Case c; final byte[] key; final Phone phone; final List<String> wrong = Collections.synchronizedList(new ArrayList<>()); final Random r = new Random(4);
        final byte[] mine = new byte[24], random = new byte[16]; byte[] theirs, session; int number, size, crc, asked, shown, id = 0x12345; boolean signed; byte out;
        final ByteArrayOutputStream file = new ByteArrayOutputStream(); ByteArrayOutputStream in; int inType, inLength, inCount; byte inHandle; int backs; boolean installed;
        PretendBand7(Case c, byte[] key, Phone phone) { this.c = c; this.key = key; this.phone = phone; r.nextBytes(mine); r.nextBytes(random); }
        static byte[] aes(int m, byte[] k, byte[] b) { try { Cipher x = Cipher.getInstance("AES/ECB/NoPadding"); x.init(m, new SecretKeySpec(k, "AES")); return x.doFinal(b); } catch (Exception e) { throw new IllegalStateException(e); } }
        static int le(byte[] b, int p, int n) { int v = 0; for (int i = n - 1; i >= 0; i--) v = v << 8 | b[p + i] & 255; return v; }
        byte[] by(int h) { byte[] k = session.clone(); for (int i = 0; i < 16; i++) k[i] ^= (byte) h; return k; }
        void say(int type, byte[] b, boolean secret) throws IOException {
            byte h = ++out; byte[] x = b; if (secret) { x = Arrays.copyOf(b, (b.length + 23) / 16 * 16); x = aes(1, by(h), x); }
            for (int at = 0, n = 0; at < x.length; n++) { boolean first = n == 0; int len = Math.min(x.length - at, 60); ByteArrayOutputStream o = new ByteArrayOutputStream(); o.write(3); o.write((secret ? 8 : 0) | (first ? 1 : 0) | (at + len == x.length ? 6 : 0)); o.write(0); o.write(h); o.write(n); if (first) { for (int i = 0; i < 4; i++) o.write(b.length >> 8 * i); o.write(type); o.write(type >> 8); } o.write(x, at, len); at += len; phone.got(0x17, o.toByteArray()); }
        }
        void control(int what, int code, byte... more) throws IOException { byte[] b = new byte[3 + more.length]; b[0] = 0x10; b[1] = (byte) what; b[2] = (byte) code; System.arraycopy(more, 0, b, 3, more.length); phone.got(0x1531, b); }
        synchronized void got(int where, byte[] p) throws IOException {
            if (p.length > c.room) wrong.add("packet of " + p.length);
            if (where == 0x17) { if (p.length != 5 || p[0] != 4 || p[3] != 1) wrong.add("ack"); return; }
            if (where == 0x16) {
                int f = p[1], at = 5; if (p[0] != 3 || p[2] != 0) wrong.add("chunk head");
                if ((f & 1) != 0) { in = new ByteArrayOutputStream(); inLength = le(p, 5, 4); inType = le(p, 9, 2); inHandle = p[3]; inCount = 0; at = 11; } else if (p[3] != inHandle) wrong.add("handle"); if ((p[4] & 255) != inCount++) wrong.add("count");
                in.write(p, at, p.length - at); if ((f & 2) == 0) return; if ((f & 4) == 0) wrong.add("last without ack request");
                byte[] b = in.toByteArray(); if ((f & 8) != 0) { b = aes(2, by(p[3]), b); CRC32 k = new CRC32(); k.update(b, 0, inLength + 4); if (le(b, inLength, 4) != number++) wrong.add("sequence"); if (le(b, inLength + 4, 4) != (int) k.getValue()) wrong.add("message checksum"); b = Arrays.copyOf(b, inLength); } else if (b.length != inLength) wrong.add("length");
                message(inType, b, (f & 8) != 0); return;
            }
            if (where == 0x1532) { if (!signed || size == 0) wrong.add("data too early"); if (c.pace > 0) try { Thread.sleep(c.pace); } catch (InterruptedException e) { } file.write(p); if (c.dies && file.size() > size / 2) throw new IOException("out of reach"); int n = file.size(); if (n == Math.min(asked + c.piece, size)) { if (backs < c.back) { backs++; byte[] keep = Arrays.copyOf(file.toByteArray(), asked); file.reset(); file.write(keep); } else asked = n; phone.got(0x1531, new byte[]{0x10, (byte) 0xd4, (byte) asked, (byte) (asked >> 8), (byte) (asked >> 16), (byte) (asked >> 24)}); } else if (n > asked + c.piece) wrong.add("more than a piece"); return; }
            int w = p[0] & 255; if (!signed) wrong.add("transfer before the sign-in");
            if (c.refuse == w) { control(w, c.code); return; }
            switch (w) {
                case 0xd0: control(w, 1, (byte) 0, (byte) c.piece, (byte) (c.piece >> 8), (byte) 0); break;
                case 0xd2: if (p.length != 14 || p[1] != 8 || p[12] != 0 || p[13] != -1 || le(p, 10, 2) != c.piece) wrong.add("info"); size = le(p, 2, 4); crc = le(p, 6, 4); control(w, 1); break;
                case 0xd3: if (p.length != 2 || p[1] != 1) wrong.add("start"); asked = 0; file.reset(); control(w, 1); break;
                case 0xd5: { CRC32 k = new CRC32(); k.update(file.toByteArray()); if (file.size() != size || (int) k.getValue() != crc) { wrong.add("file checksum"); control(w, 4); } else control(w, 1); break; }
                case 0xd6: installed = true; control(w, 1); break;
                default: wrong.add("step " + w);
            }
        }
        void message(int type, byte[] b, boolean secret) throws IOException {
            if (type == 0x82) {
                if (secret) wrong.add("secret sign-in");
                if (b[0] == 4) { if (b.length != 52 || b[1] != 2 || b[2] != 0 || b[3] != 2) wrong.add("public key"); theirs = Arrays.copyOfRange(b, 4, 52); byte[] s = Curve.shared(mine, theirs); session = new byte[16]; for (int i = 0; i < 16; i++) session[i] = (byte) (s[8 + i] ^ key[i]); number = le(s, 0, 4); say(0x82, Keys.join(new byte[]{0x10, 4, 1}, random, Curve.open(mine)), false); }
                else if (b[0] == 5) { boolean ok = b.length == 33 && Arrays.equals(b, Keys.join(new byte[]{5}, aes(1, key, random), aes(1, session, random))); if (!ok && !c.wrongKey) wrong.add("proof"); signed = ok; say(0x82, new byte[]{0x10, 5, (byte) (ok ? 1 : 0x25)}, false); if (ok) say(0x29, new byte[]{1, 2, 3}, true); }
                return;
            }
            if (!secret) wrong.add("open message " + type);
            if (type == 0x23) { if (b[0] == 5) { byte[] l = new byte[3 + 8]; l[0] = 6; l[1] = 1; l[2] = 2; l[3] = (byte) 0xf1; l[4] = 0x2c; for (int i = 0; i < 4; i++) l[7 + i] = (byte) (id >> 8 * i); say(0x23, l, true); } else if (b[0] == 7) { shown = le(b, 1, 4); say(0x23, new byte[]{8, 1}, true); } else if (b[0] == 9) say(0x23, new byte[]{10, (byte) 0xf1, 0x2c, 0, 0}, true); }
        }
    }

    static String run(Case c, byte[] f) throws Exception {
        byte[] key = new byte[16]; new Random(8).nextBytes(key); byte[] k = key.clone(); if (c.wrongKey) k[5] ^= 4;
        ZeppBand[] z = new ZeppBand[1]; java.util.concurrent.ExecutorService air = java.util.concurrent.Executors.newSingleThreadExecutor(t -> { Thread q = new Thread(t); q.setDaemon(true); return q; });
        PretendBand7 band = new PretendBand7(c, key, (w, p) -> air.execute(() -> z[0].got(w, p))); StringBuilder log = new StringBuilder(); List<String> bad = new ArrayList<>(); int[] last = {0};
        z[0] = new ZeppBand(new ZeppBand.Radio() { public void send(int w, byte[] p) throws IOException { try { band.got(w, p); } catch (IOException e) { z[0].lost(e.getMessage()); } } public int room() { return c.room; } }, k, s -> { synchronized (log) { log.append(s).append('\n'); } }, 700);
        MiBand.Why why = null; String how = "";
        try { z[0].open(); List<Integer> l = z[0].faces(); if (l == null || l.size() != 2 || l.get(1) != band.id) bad.add("faces " + l); if (z[0].current() != 0x2cf1) bad.add("current"); z[0].install(f, p -> { if (p < last[0]) bad.add("progress"); last[0] = p; }); if (!z[0].use(band.id) || band.shown != band.id) bad.add("use"); } catch (MiBand.Trouble e) { why = e.why; how = e.getMessage(); }
        if (why != c.expected) bad.add("ended with " + why + " (" + how + ")"); bad.addAll(band.wrong);
        if (c.expected == null && (!band.installed || !Arrays.equals(band.file.toByteArray(), f) || last[0] != 100)) bad.add("the file arrived different");
        air.shutdownNow(); return bad.isEmpty() ? null : bad + "\n" + log;
    }
    interface Set { void on(Case c); }
    static Case of(String n, MiBand.Why e, Set s) { Case c = new Case(); c.name = n; c.expected = e; s.on(c); return c; }

    public static void main(String[] a) throws Exception {
        if (a.length > 2 && a[0].equals("serve")) { serve(Integer.parseInt(a[1]), Keys.parse(a[2])); return; }
        int bad = 0, n = 0; HexFormat h = HexFormat.of();
        for (String[] v : AGREED) { byte[] x = h.parseHex(v[0]), y = h.parseHex(v[1]), s = h.parseHex(v[2]); n++; if (!Arrays.equals(Curve.shared(x, Curve.open(y)), s) || !Arrays.equals(Curve.shared(y, Curve.open(x)), s)) { bad++; System.out.println("WRONG curve"); } }
        byte[] f = new byte[180_000]; new Random(2).nextBytes(f); f[0] = 0x50; f[1] = 0x4b; f[2] = 3; f[3] = 4;
        List<Object[]> l = new ArrayList<>(); for (Case c : List.of(of("plain", null, c -> { }), of("small packets", null, c -> c.room = 20), of("small pieces", null, c -> { c.piece = 700; c.room = 100; }), of("asks again", null, c -> c.back = 3), of("asks forever", MiBand.Why.LOST, c -> c.back = 1 << 30), of("wrong key", MiBand.Why.WRONG_KEY, c -> c.wrongKey = true), of("full", MiBand.Why.FULL, c -> { c.refuse = 0xd3; c.code = 0x47; }), of("low battery", MiBand.Why.LOW_BATTERY, c -> { c.refuse = 0xd2; c.code = 0x22; }), of("not installed", MiBand.Why.BROKEN, c -> { c.refuse = 0xd6; c.code = 3; }), of("walks away", MiBand.Why.LOST, c -> c.dies = true))) l.add(new Object[]{c, f});
        for (String p : a) l.add(new Object[]{of(Path.of(p).getFileName().toString(), null, c -> { }), Files.readAllBytes(Path.of(p))});
        for (Object[] o : l) { Case c = (Case) o[0]; long t = System.currentTimeMillis(); String e = run(c, (byte[]) o[1]); n++; if (e != null) bad++; System.out.println((e == null ? "ok    " : "WRONG ") + c.name + "  " + (System.currentTimeMillis() - t) + " ms" + (e == null ? "" : "  " + e)); }
        System.out.println(n + " runs, wrong: " + bad); if (bad > 0) System.exit(1);
    }

    /** The radio as a socket: where (4 bytes), length (4), packet. Only the emulator check uses it. */
    static void serve(int port, byte[] key) throws Exception {
        try (java.net.ServerSocket ss = new java.net.ServerSocket(port)) {
            System.out.println("pretend band 7 on " + port);
            for (;;) { java.net.Socket s = ss.accept(); DataOutputStream o = new DataOutputStream(s.getOutputStream()); DataInputStream i = new DataInputStream(s.getInputStream()); Case c = new Case(); c.name = "app"; c.pace = 2;
                PretendBand7 b = new PretendBand7(c, key, (w, p) -> { synchronized (o) { o.writeInt(w); o.writeInt(p.length); o.write(p); o.flush(); } });
                try { for (;;) { int w = i.readInt(); byte[] p = new byte[i.readInt()]; i.readFully(p); b.got(w, p); } } catch (EOFException | java.net.SocketException e) { }
                System.out.println("wrong: " + b.wrong + ", got " + b.file.size() + " of " + b.size + ", installed " + b.installed + ", shows " + b.shown); System.out.flush(); }
        }
    }
}
