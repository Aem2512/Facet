// SPDX-License-Identifier: AGPL-3.0-or-later
package com.facet.band.link;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;

/** Installs faces on a pretend band that loses frames, refuses keys and checks everything it gets. Run with: java -cp ... LinkTest [face files] */
public final class LinkTest {
    static final class Case { String name; double lose, loseBack; String earlier; boolean inCode, crowded; boolean wrongKey, oldReply, silentResult, closes, noVersion, keeps; int status, slice = 4096, window = 8, code = 2, kept, pace; long installed = -1; MiBand.Why expected; }

    /** The other end of the wire. Written from the frame descriptions, not from MiBand. */
    static final class PretendBand extends Thread {
        final DataInputStream in; final OutputStream out; final byte[] key; final Case c; final Random r; final List<String> wrong = new ArrayList<>();
        final String had; byte[] enc, dec, phone, mine = new byte[16], md5, got; int seq = 200, expect, total, part, size, most; long reported = -1; boolean signed; String shown, id = ""; boolean stale, fresh;
        final ByteArrayOutputStream file = new ByteArrayOutputStream(); int removed;
        PretendBand(InputStream in, OutputStream out, byte[] key, Case c, long seed) { this.in = new DataInputStream(in); this.out = out; this.key = key; this.c = c; had = c.earlier != null ? c.earlier : "1676121220"; shown = c.installed < 0 ? "100000001" : had; r = new Random(seed); r.nextBytes(mine); setDaemon(true); }
        static int crc(byte[] b) { int crc = 0; for (byte x : b) for (int j = 0; j < 8; j++) { crc <<= 1; if ((((crc >> 16) & 1) ^ ((x >> j) & 1)) == 1) crc ^= 0x8005; } return Integer.reverse(crc) >>> 16; }
        void frame(int type, int s, byte[] b) throws IOException {
            if (type != 2 && r.nextDouble() < c.loseBack) return;
            int k = crc(b); ByteArrayOutputStream o = new ByteArrayOutputStream();
            o.write(0xa5); o.write(0xa5); o.write(type); o.write(s); o.write(b.length); o.write(b.length >> 8); o.write(k); o.write(k >> 8); o.write(b); out.write(o.toByteArray()); out.flush();
        }
        void say(Wire w) throws IOException { byte[] b = w.done(); if (signed) b = Keys.ctr(enc, b); double keep = c.loseBack; c.loseBack = 0; frame(3, seq, Keys.join(new byte[]{1, (byte) (signed ? 2 : 1)}, b)); c.loseBack = keep; seq = seq + 1 & 255; }
        static Wire cmd(int t, int s) { return new Wire().num(1, t).num(2, s); }
        @Override public void run() {
            try {
                for (;;) {
                    int a = in.readUnsignedByte();
                    if (a == 0xba) {
                        byte[] v = new byte[10]; in.readFully(v);
                        if (!Arrays.equals(v, new byte[]{(byte) 0xdc, (byte) 0xfe, 0, (byte) 0xc0, 3, 0, 0, 0, 0, (byte) 0xef})) wrong.add("version question");
                        if (!c.noVersion) { out.write(new byte[]{(byte) 0xba, (byte) 0xdc, (byte) 0xfe, 0, (byte) 0x80, 7, 0, 1, 0, 0, 2, 0, 0, 0, (byte) 0xef}); out.flush(); }
                        continue;
                    }
                    if (a != 0xa5 || in.readUnsignedByte() != 0xa5) { wrong.add("frame start"); return; }
                    int type = in.readUnsignedByte(), s = in.readUnsignedByte(), n = in.readUnsignedByte() | in.readUnsignedByte() << 8, k = in.readUnsignedByte() | in.readUnsignedByte() << 8;
                    byte[] b = new byte[n]; in.readFully(b);
                    if (crc(b) != k) wrong.add("checksum");
                    if (type == 2) { if (b[0] != 1) wrong.add("session opcode"); expect = 0; frame(2, 0, new byte[]{2, 1, 3, 0, 1, 0, 0, 2, 2, 0, 0, (byte) 0xfc, 3, 2, 0, (byte) c.window, 0, 4, 2, 0, 0x10, 0x27}); continue; }
                    if (type != 3) continue;
                    int ahead = s - expect & 255;
                    if (ahead < 128) most = Math.max(most, ahead + 1);
                    if (r.nextDouble() < c.lose) continue;                                    // lost on the way
                    if (ahead != 0) { if (ahead < 128) frame(0, expect, new byte[0]); else frame(1, expect - 1 & 255, new byte[0]); continue; }
                    expect = expect + 1 & 255;
                    frame(1, s, new byte[0]);
                    if (b[0] == 1) command(new Wire.In(b[1] == 2 ? Keys.ctr(dec, Arrays.copyOfRange(b, 2, n)) : Arrays.copyOfRange(b, 2, n)), b[1] == 2);
                    else if (b[0] == 2) { if (part(Arrays.copyOfRange(b, 2, n), n)) return; }
                    else wrong.add("channel " + b[0]);
                }
            } catch (EOFException e) { } catch (IOException e) { if (!String.valueOf(e.getMessage()).matches("(?i).*(closed|dead|broken).*")) wrong.add(e.toString()); } catch (RuntimeException e) { wrong.add(e.toString()); }
        }
        void command(Wire.In m, boolean secret) throws IOException {
            int t = (int) m.num(1, -1), s = (int) m.num(2, 0);
            if (t != 1 && !(signed && secret)) { wrong.add("open command " + t); return; }
            if (t == 1 && s == 26) {
                phone = m.sub(3).sub(30).bytes(1); byte[] x = Keys.session(key, phone, mine); enc = Arrays.copyOf(x, 16); dec = Arrays.copyOfRange(x, 16, 32); got = Arrays.copyOfRange(x, 36, 40);
                say(cmd(1, 26).sub(3, new Wire().sub(31, new Wire().bytes(1, mine).bytes(2, Keys.hmac(enc, Keys.join(mine, phone))))));
            } else if (t == 1 && s == 27) {
                Wire.In a = m.sub(3).sub(32); boolean ok = Arrays.equals(a.bytes(1), Keys.hmac(dec, Keys.join(phone, mine)));
                if (!ok) wrong.add("proof");
                byte[] info = a.bytes(2), plain = Arrays.copyOf(info, info.length - 4), again = Keys.ccm(dec, Keys.join(got, new byte[8]), plain), open = Arrays.copyOf(again, plain.length);
                if (!Arrays.equals(Keys.ccm(dec, Keys.join(got, new byte[8]), open), info)) wrong.add("device info tag");
                if (c.pace == 0 && !new Wire.In(open).text(3).equals("Test Phone")) wrong.add("device info");
                say(cmd(1, 27).sub(3, new Wire().sub(33, new Wire().num(1, 1)))); signed = true;
                say(cmd(20, 3));                                                               // a band also asks for things of its own
            } else if (t == 2 && s == 2) say(cmd(2, 2).sub(4, new Wire().sub(3, new Wire().text(1, "SERIAL").text(2, "3.1.0").text(4, "M2400B1"))));
            else if (t == 2 && s == 1) say(cmd(2, 1).sub(4, new Wire().sub(2, new Wire().sub(1, new Wire().num(1, 77).num(2, 2)))));
            else if (t == 4 && s == 0) { Wire l = new Wire().sub(1, new Wire().text(1, "100000001").text(2, "Built In").num(3, shown.equals("100000001") ? 1 : 0).num(4, 0).num(5, 65536)); if (c.installed >= 0) l.sub(1, new Wire().text(1, had).text(2, "Zoom Dial").num(3, shown.equals(had) ? 1 : 0).num(4, 1).num(5, c.installed)); if (file.size() > 0 && !(c.installed >= 0 && id.equals(had))) l.sub(1, new Wire().text(1, id).text(2, "New").num(3, 0).num(4, 1).num(5, 1)); say(cmd(4, 0).sub(6, new Wire().sub(1, l))); }
            else if (t == 4 && s == 1) { if (stale && !m.sub(6).text(2).equals(shown)) stale = false; shown = m.sub(6).text(2); say(cmd(4, 1).sub(6, new Wire().num(4, 1))); }
            else if (t == 4 && s == 2) { boolean ok = !c.keeps && !shown.equals(m.sub(6).text(2)); if (ok) { removed++; c.installed = -1; } say(cmd(4, 2).sub(6, new Wire().num(4, ok ? 1 : 0))); }
            else if (t == 4 && s == 4) {
                Wire.In p = m.sub(6).sub(6); id = p.text(1); size = (int) p.num(2, -1); reported = p.num(3, -1);
                int st = c.status != 0 ? c.status : c.crowded && c.installed >= 0 ? 3 : c.installed >= reported && id.equals(had) ? 5 : 0;
                say(cmd(4, 4).sub(6, c.oldReply ? new Wire().num(5, st) : new Wire().sub(9, new Wire().text(1, id).num(2, st).num(4, c.slice))));
            } else if (t == 22 && s == 0) {
                Wire.In q = m.sub(24).sub(1); md5 = q.bytes(2); if (q.num(1, 0) != 16 || q.num(3, 0) != size) wrong.add("transfer request");
                Wire x = new Wire().bytes(1, md5).num(2, 0); if (c.kept > 0) x.num(4, c.kept); if (!c.oldReply) x.num(5, c.slice); say(cmd(22, 0).sub(24, new Wire().sub(2, x)));
            } else wrong.add("command " + t + "/" + s);
        }
        boolean part(byte[] b, int whole) throws IOException {
            if (whole > (c.oldReply ? 2048 : c.slice)) wrong.add("slice of " + whole);
            int all = b[0] & 255 | (b[1] & 255) << 8, i = b[2] & 255 | (b[3] & 255) << 8;
            if (total == 0) total = all; if (all != total || i != part + 1) wrong.add("part " + i + " after " + part + " of " + all);
            part = i; file.write(b, 4, b.length - 4); if (c.pace > 0) try { Thread.sleep(c.pace); } catch (InterruptedException e) { }
            if (c.closes && i == all / 2) { in.close(); out.close(); return true; }
            if (i == all) {
                byte[] f = file.toByteArray(), head = Arrays.copyOf(f, f.length - 4); CRC32 crc = new CRC32(); crc.update(head); long k = crc.getValue(), sent = 0; for (int j = 0; j < 4; j++) sent |= (f[f.length - 4 + j] & 255L) << (8 * j);
                if (k != sent) wrong.add("crc32"); if (f[0] != 0 || f[1] != 16 || !Arrays.equals(Arrays.copyOfRange(f, 2, 18), md5)) wrong.add("file head");
                if (f.length - 26 != size - c.kept) wrong.add("size " + (f.length - 26));
                stale = c.installed >= 0 && id.equals(had); if (!c.silentResult) say(cmd(4, 5).sub(6, new Wire().sub(7, new Wire().text(1, id).num(2, c.code))));
            }
            return false;
        }
    }

    static byte[] face(int size, Random r) { byte[] b = new byte[size]; r.nextBytes(b); byte[] h = {0x5a, (byte) 0xa5, 0x34, 0x12, 0, 10, 0, 0}; System.arraycopy(h, 0, b, 0, 8); Arrays.fill(b, 0x28, 0xa8, (byte) 0); byte[] id = "1676121220".getBytes(); System.arraycopy(id, 0, b, 0x28, id.length); return b; }

    static String run(Case c, byte[] file, long seed) throws Exception {
        byte[] key = new byte[16]; new Random(seed).nextBytes(key);
        try (java.net.ServerSocket ss = new java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
            java.net.Socket a = new java.net.Socket(ss.getInetAddress(), ss.getLocalPort()), b = ss.accept(); a.setTcpNoDelay(true); b.setTcpNoDelay(true);
            PretendBand band = new PretendBand(b.getInputStream(), b.getOutputStream(), key, c, seed); band.start();
            byte[] k = key.clone(); if (c.wrongKey) k[3] ^= 1;
            StringBuilder log = new StringBuilder(); int[] last = {-1}; List<String> bad = new ArrayList<>();
            MiBand m = new MiBand(a.getInputStream(), a.getOutputStream(), k, s -> { synchronized (log) { log.append(s).append('\n'); } }, 400);
            MiBand.Why why = null; String how = ""; String[] now = {null};
            try {
                m.open("Test Phone", 36); MiBand.Info i = m.info(); if (i.battery != 77 || !i.model.equals("M2400B1")) bad.add("info " + i.battery + i.model);
                now[0] = m.install(file, c.earlier, p -> { if (p < last[0]) bad.add("progress back to " + p); last[0] = p; });
            } catch (MiBand.Trouble e) { why = e.why; how = e.getMessage(); }
            m.close(); a.close(); band.join(2000);
            if (why != c.expected) bad.add("ended with " + why + " (" + how + ")");
            bad.addAll(band.wrong);
            if (c.expected == null) {
                byte[] f = band.file.toByteArray(); if (f.length < 26 || !Arrays.equals(Arrays.copyOfRange(f, 22, f.length - 4), Arrays.copyOfRange(now[0].equals(MiBand.idOf(file)) ? file : MiBand.renumber(file, MiBand.idOf(file), now[0]), c.kept, file.length))) bad.add("the file arrived different");
                if (!band.shown.equals(now[0])) bad.add("not shown"); if (c.installed >= 0 && !c.keeps) bad.add("two versions stayed"); if (c.inCode && !now[0].equals("1676121220")) bad.add("renumbered a face that names its number"); if (band.stale) bad.add("the band still shows the old version"); if (last[0] != 100) bad.add("progress ended at " + last[0]); if (band.most > c.window) bad.add("window " + band.most);
            }
            if (log.toString().contains("SERIAL")) bad.add("serial in the log");
            return bad.isEmpty() ? null : bad + "\n" + log;
        }
    }

    interface Set { void on(Case c); }
    static Case of(String name, MiBand.Why expected, Set s) { Case c = new Case(); c.name = name; c.expected = expected; s.on(c); return c; }

    public static void main(String[] a) throws Exception {
        if (a.length > 0 && a[0].equals("vectors")) { vectors(); return; }
        if (a.length > 2 && a[0].equals("serve")) { serve(Integer.parseInt(a[1]), Keys.parse(a[2])); return; }
        Random r = new Random(5); byte[] f = face(300_000, r);
        List<Case> l = new ArrayList<>(List.of(
            of("plain", null, c -> { }), of("older replies", null, c -> c.oldReply = true), of("no version answer", null, c -> c.noVersion = true), of("loses 5%", null, c -> c.lose = 0.05), of("loses 5% both ways", null, c -> { c.lose = 0.05; c.loseBack = 0.05; c.slice = 2048; }),
            of("window 1", null, c -> c.window = 1), of("window 64", null, c -> { c.window = 64; c.lose = 0.02; }), of("small slices", null, c -> { c.slice = 244; c.window = 32; }), of("continues", null, c -> c.kept = 123_456), of("same face, newer there", null, c -> c.installed = 999_999), of("same face, can't be removed", null, c -> { c.installed = 5; c.keeps = true; }), of("new version", null, c -> c.installed = 65536), of("third version", null, c -> { c.installed = 65536; c.earlier = "1676121227"; }), of("number in its code", null, c -> { c.installed = 65536; c.inCode = true; }), of("no room for both", null, c -> { c.installed = 65536; c.crowded = true; }),
            of("no result", null, c -> c.silentResult = true), of("wrong key", MiBand.Why.WRONG_KEY, c -> c.wrongKey = true), of("low battery", MiBand.Why.LOW_BATTERY, c -> c.status = 4), of("full", MiBand.Why.FULL, c -> c.status = 3), of("busy", MiBand.Why.BUSY, c -> c.status = 1),
            of("failed install", MiBand.Why.BROKEN, c -> c.code = 1), of("walks away", MiBand.Why.LOST, c -> c.closes = true)));
        List<Object[]> jobs = new ArrayList<>(); byte[] named = f.clone(); System.arraycopy("/market/1676121220/x".getBytes(), 0, named, 150_000, 20); for (Case c : l) jobs.add(new Object[]{c, c.inCode ? named : f});
        for (String p : a) { byte[] real = Files.readAllBytes(Path.of(p)); jobs.add(new Object[]{of(Path.of(p).getFileName().toString(), null, c -> c.lose = 0.01), real}); }
        long t0 = System.currentTimeMillis(); int[] bad = {0};
        jobs.parallelStream().forEach(j -> { Case c = (Case) j[0]; try { long t = System.currentTimeMillis(); String e = run(c, (byte[]) j[1], c.name.hashCode()); synchronized (bad) { if (e != null) bad[0]++; System.out.println((e == null ? "ok    " : "WRONG ") + c.name + "  " + (System.currentTimeMillis() - t) + " ms" + (e == null ? "" : "  " + e)); } } catch (Exception e) { synchronized (bad) { bad[0]++; System.out.println("WRONG " + c.name + " " + e); } } });
        try { MiBand.idOf(new byte[10]); if (MiBand.idOf("PK....".getBytes()) != null) bad[0]++; } catch (RuntimeException e) { bad[0]++; System.out.println("WRONG idOf " + e); }
        System.out.println(jobs.size() + " runs, wrong: " + bad[0] + ", " + (System.currentTimeMillis() - t0) + " ms"); if (bad[0] > 0) System.exit(1);
    }

    /** A pretend band for the app on an emulator. */
    static void serve(int port, byte[] key) throws Exception {
        try (java.net.ServerSocket ss = new java.net.ServerSocket(port)) {
            System.out.println("pretend band on " + port);
            for (;;) {
                java.net.Socket s = ss.accept(); Case c = new Case(); c.name = "app"; c.installed = 5; c.pace = 6;
                PretendBand b = new PretendBand(s.getInputStream(), s.getOutputStream(), key, c, System.nanoTime()); b.start(); b.join(); s.close();
                System.out.println("wrong: " + b.wrong + ", got " + b.file.size() + " of " + b.size + ", shows " + b.shown + ", removed " + b.removed); System.out.flush();
            }
        }
    }

    /** Prints ciphers' results for tools/test_link.py to compare with other implementations. */
    static void vectors() {
        Random r = new Random(9); java.util.HexFormat h = HexFormat.of();
        for (int i = 0; i < 40; i++) {
            byte[] k = new byte[16], n = new byte[12], m = new byte[i * 7 % 90], p = new byte[16], b = new byte[16], x = new byte[8]; for (byte[] q : new byte[][]{k, n, m, p, b, x}) r.nextBytes(q);
            String sec = Keys.b64(k), nonce = Keys.nonce(x, 1_790_000_000_000L + i * 1_000_003L); Map<String, String> q = Keys.request("POST", "/app/v1/source/get_source_list", new HashMap<>(Map.of("data", "{\"page_size\":" + i + ",\"status\":1}")), nonce, sec);
            System.out.println(String.join(" ", h.formatHex(k), h.formatHex(n), "x" + h.formatHex(m), h.formatHex(p), h.formatHex(b), h.formatHex(Keys.ccm(k, n, m)), "x" + h.formatHex(Keys.ctr(k, m)), h.formatHex(Keys.session(k, p, b)), nonce, q.get("data"), q.get("rc4_hash__"), q.get("signature"), Keys.answer(q.get("data"), nonce, sec).equals("{\"page_size\":" + i + ",\"status\":1}") ? "1" : "0"));
        }
    }
}
