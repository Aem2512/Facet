// SPDX-License-Identifier: AGPL-3.0-or-later
package com.facet.band.link;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Just enough protobuf for the band's commands. */
final class Wire {
    private final ByteArrayOutputStream o = new ByteArrayOutputStream();

    private void raw(long v) {
        while ((v & ~0x7fL) != 0) { o.write((int) (v & 0x7f | 0x80)); v >>>= 7; }
        o.write((int) v);
    }
    Wire num(int field, long v) { raw((long) field << 3); raw(v); return this; }
    Wire bytes(int field, byte[] v) { raw((long) field << 3 | 2); raw(v.length); o.write(v, 0, v.length); return this; }
    Wire text(int field, String v) { return bytes(field, v.getBytes(StandardCharsets.UTF_8)); }
    Wire sub(int field, Wire v) { return bytes(field, v.done()); }
    Wire real(int field, float v) {
        raw((long) field << 3 | 5);
        int b = Float.floatToIntBits(v);
        for (int i = 0; i < 4; i++) o.write(b >>> (8 * i));
        return this;
    }
    byte[] done() { return o.toByteArray(); }

    /** A message that came in. Fields it doesn't have read as empty or the given value. */
    static final class In {
        private final List<Object[]> fields = new ArrayList<>();     // number, Long or byte[]

        In(byte[] b) {
            int[] p = {0};
            while (p[0] < b.length) {
                long tag = var(b, p);
                int f = (int) (tag >>> 3);
                switch ((int) (tag & 7)) {
                    case 0: fields.add(new Object[]{f, var(b, p)}); break;
                    case 1: p[0] += 8; break;
                    case 5: p[0] += 4; break;
                    case 2: {
                        long n = var(b, p);
                        if (n < 0 || n > b.length - p[0]) throw new IllegalArgumentException("cut off");
                        byte[] v = new byte[(int) n];
                        System.arraycopy(b, p[0], v, 0, v.length);
                        p[0] += v.length;
                        fields.add(new Object[]{f, v});
                        break;
                    }
                    default: throw new IllegalArgumentException("wire type");
                }
            }
            if (p[0] != b.length) throw new IllegalArgumentException("cut off");
        }
        private static long var(byte[] b, int[] p) {
            long v = 0;
            for (int s = 0; s < 64; s += 7) {
                if (p[0] >= b.length) throw new IllegalArgumentException("cut off");
                int x = b[p[0]++];
                v |= (long) (x & 0x7f) << s;
                if (x >= 0) return v;
            }
            throw new IllegalArgumentException("number");
        }
        boolean has(int field) { for (Object[] f : fields) if ((int) f[0] == field) return true; return false; }
        long num(int field, long none) { for (Object[] f : fields) if ((int) f[0] == field && f[1] instanceof Long) return (Long) f[1]; return none; }
        byte[] bytes(int field) { for (Object[] f : fields) if ((int) f[0] == field && f[1] instanceof byte[]) return (byte[]) f[1]; return new byte[0]; }
        String text(int field) { return new String(bytes(field), StandardCharsets.UTF_8); }
        In sub(int field) { return new In(bytes(field)); }
        List<In> all(int field) { List<In> l = new ArrayList<>(); for (Object[] f : fields) if ((int) f[0] == field && f[1] instanceof byte[]) l.add(new In((byte[]) f[1])); return l; }
    }
}
