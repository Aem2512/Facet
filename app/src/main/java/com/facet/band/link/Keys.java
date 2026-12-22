// SPDX-License-Identifier: AGPL-3.0-or-later
package com.facet.band.link;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** The ciphers the band and Xiaomi's health service use. */
public final class Keys {
    private Keys() { }

    static byte[] join(byte[]... parts) {
        int n = 0;
        for (byte[] p : parts) n += p.length;
        byte[] o = new byte[n];
        n = 0;
        for (byte[] p : parts) { System.arraycopy(p, 0, o, n, p.length); n += p.length; }
        return o;
    }
    static byte[] hash(String how, byte[] b) {
        try { return MessageDigest.getInstance(how).digest(b); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    static byte[] hmac(byte[] key, byte[] b) {
        try { Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(key, "HmacSHA256")); return m.doFinal(b); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    /** 64 bytes of session keys from the pairing key and both random numbers. */
    static byte[] session(byte[] key, byte[] phone, byte[] band) {
        byte[] k = hmac(join(phone, band), key), name = "miwear-auth".getBytes(StandardCharsets.UTF_8), out = new byte[0], last = new byte[0];
        for (byte i = 1; out.length < 64; i++) { last = hmac(k, join(last, name, new byte[]{i})); out = join(out, last); }
        return Arrays.copyOf(out, 64);
    }
    /** Commands of the session. The key is also the start value: that's how the band does it. */
    static byte[] ctr(byte[] key, byte[] b) {
        try { Cipher c = Cipher.getInstance("AES/CTR/NoPadding"); c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(key)); return c.doFinal(b); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    /** AES-CCM with a 12 byte nonce and a 4 byte tag at the end (Android and the JDK have none). */
    static byte[] ccm(byte[] key, byte[] nonce, byte[] b) {
        try {
            Cipher c = Cipher.getInstance("AES/ECB/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"));
            byte[] x = new byte[16];
            x[0] = 0x0a;
            System.arraycopy(nonce, 0, x, 1, 12);
            x[13] = (byte) (b.length >>> 16); x[14] = (byte) (b.length >>> 8); x[15] = (byte) b.length;
            x = c.doFinal(x);
            for (int i = 0; i < b.length; i += 16) { for (int j = 0; j < 16 && i + j < b.length; j++) x[j] ^= b[i + j]; x = c.doFinal(x); }
            byte[] a = new byte[16], o = new byte[b.length + 4];
            a[0] = 2;
            System.arraycopy(nonce, 0, a, 1, 12);
            byte[] s = c.doFinal(a);
            for (int j = 0; j < 4; j++) o[b.length + j] = (byte) (x[j] ^ s[j]);
            for (int i = 0, n = 1; i < b.length; i += 16, n++) {
                a[13] = (byte) (n >>> 16); a[14] = (byte) (n >>> 8); a[15] = (byte) n;
                s = c.doFinal(a);
                for (int j = 0; j < 16 && i + j < b.length; j++) o[i + j] = (byte) (b[i + j] ^ s[j]);
            }
            return o;
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    /** The pairing key as people copy it: 32 hex digits, with or without 0x. Null when it isn't one. */
    public static byte[] parse(String t) {
        String s = t == null ? "" : t.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[\\s:-]", "");
        if (s.startsWith("0x")) s = s.substring(2);
        if (!s.matches("[0-9a-f]{32}")) return null;
        byte[] k = new byte[16];
        for (int i = 0; i < 16; i++) k[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return k;
    }

    // ------------------------------------------------------------------ the health service's requests
    static String b64(byte[] b) { return Base64.getEncoder().encodeToString(b); }
    static byte[] un64(String s) { return Base64.getMimeDecoder().decode(s); }

    private static byte[] rc4(byte[] key, byte[][] parts, int which) {
        int[] s = new int[256];
        for (int i = 0; i < 256; i++) s[i] = i;
        for (int i = 0, j = 0; i < 256; i++) { j = (j + s[i] + (key[i % key.length] & 255)) & 255; int t = s[i]; s[i] = s[j]; s[j] = t; }
        int a = 0, b = 0;
        byte[] out = null;
        for (int p = -1; p < parts.length; p++) {
            int n = p < 0 ? 1024 : parts[p].length;                // the first 1024 bytes of the stream are thrown away
            byte[] o = new byte[n];
            for (int i = 0; i < n; i++) { a = (a + 1) & 255; b = (b + s[a]) & 255; int t = s[a]; s[a] = s[b]; s[b] = t; o[i] = (byte) ((p < 0 ? 0 : parts[p][i]) ^ s[(s[a] + s[b]) & 255]); }
            if (p >= 0) { parts[p] = o; if (p == which) out = o; }
        }
        return out;
    }
    static String requestKey(String security, String nonce) { return b64(hash("SHA-256", join(un64(security), un64(nonce)))); }
    static String nonce(byte[] random8, long millis) {
        int m = (int) (millis / 60000);
        return b64(join(random8, new byte[]{(byte) (m >>> 24), (byte) (m >>> 16), (byte) (m >>> 8), (byte) m}));
    }
    private static String sign(String method, String path, Map<String, String> p, String key) {
        StringBuilder s = new StringBuilder(method).append('&').append(path);
        for (Map.Entry<String, String> e : p.entrySet()) s.append('&').append(e.getKey()).append('=').append(e.getValue());
        return b64(hash("SHA-1", s.append('&').append(key).toString().getBytes(StandardCharsets.UTF_8)));
    }
    /** Encrypts and signs the fields of a request. */
    static Map<String, String> request(String method, String path, Map<String, String> fields, String nonce, String security) {
        String key = requestKey(security, nonce);
        TreeMap<String, String> p = new TreeMap<>(fields);
        p.put("rc4_hash__", sign(method, path, p, key));
        byte[][] v = new byte[p.size()][];
        int i = 0;
        for (String x : p.values()) v[i++] = x.getBytes(StandardCharsets.UTF_8);
        rc4(un64(key), v, -1);
        i = 0;
        for (Map.Entry<String, String> e : p.entrySet()) e.setValue(b64(v[i++]));
        String s = sign(method, path, p, key);
        p.put("signature", s);
        p.put("_nonce", nonce);
        return p;
    }
    static String answer(String body, String nonce, String security) {
        return new String(rc4(un64(requestKey(security, nonce)), new byte[][]{un64(body)}, 0), StandardCharsets.UTF_8);
    }
}
