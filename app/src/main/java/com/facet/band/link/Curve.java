// SPDX-License-Identifier: AGPL-3.0-or-later
package com.facet.band.link;

import java.math.BigInteger;

/** Key exchange on the curve NIST B-163, which the Smart Band 7 uses and Android doesn't offer. */
final class Curve {
    private static final int M = 163, SIZE = 24;
    private static final BigInteger ONE = BigInteger.ONE, ZERO = BigInteger.ZERO,
        POLY = ONE.shiftLeft(163).or(BigInteger.valueOf(0xc9)),                                     // x^163 + x^7 + x^6 + x^3 + 1
        X = new BigInteger("3f0eba16286a2d57ea0991168d4994637e8343e36", 16), Y = new BigInteger("d51fbc6c71a0094fa2cdd545b11c5c0c797324f1", 16);

    private Curve() { }

    private static BigInteger reduce(BigInteger a) { for (int n; (n = a.bitLength() - 1) >= M; ) a = a.xor(POLY.shiftLeft(n - M)); return a; }
    private static BigInteger mul(BigInteger a, BigInteger b) { BigInteger r = ZERO; for (int i = b.bitLength() - 1; i >= 0; i--) { r = r.shiftLeft(1); if (r.testBit(M)) r = r.xor(POLY); if (b.testBit(i)) r = r.xor(a); } return r; }
    private static BigInteger inverse(BigInteger a) {
        BigInteger u = a, v = POLY, g = ONE, h = ZERO;
        while (!u.equals(ONE)) {
            int j = u.bitLength() - v.bitLength();
            if (j < 0) { BigInteger t = u; u = v; v = t; t = g; g = h; h = t; j = -j; }
            u = u.xor(v.shiftLeft(j)); g = g.xor(h.shiftLeft(j));
        }
        return reduce(g);
    }
    /** null is the point at infinity; a = 1 on this curve. */
    private static BigInteger[] add(BigInteger[] p, BigInteger[] q) {
        if (p == null) return q;
        if (q == null) return p;
        BigInteger l, x, y;
        if (p[0].equals(q[0])) {
            if (!p[1].equals(q[1]) || p[0].signum() == 0) return null;
            l = p[0].xor(mul(p[1], inverse(p[0])));
            x = mul(l, l).xor(l).xor(ONE);
            y = mul(p[0], p[0]).xor(mul(l.xor(ONE), x));
        } else {
            l = mul(p[1].xor(q[1]), inverse(p[0].xor(q[0])));
            x = mul(l, l).xor(l).xor(p[0]).xor(q[0]).xor(ONE);
            y = mul(l, p[0].xor(x)).xor(x).xor(p[1]);
        }
        return new BigInteger[]{x, y};
    }
    private static BigInteger[] times(BigInteger k, BigInteger[] p) { BigInteger[] r = null; for (int i = k.bitLength() - 1; i >= 0; i--) { r = add(r, r); if (k.testBit(i)) r = add(r, p); } return r; }

    // numbers travel with the lowest byte first
    private static BigInteger in(byte[] b, int at) { byte[] r = new byte[SIZE + 1]; for (int i = 0; i < SIZE; i++) r[SIZE - i] = b[at + i]; return new BigInteger(r); }
    private static byte[] out(BigInteger[] p) { byte[] o = new byte[2 * SIZE]; for (int k = 0; k < 2; k++) { byte[] b = p[k].toByteArray(); for (int i = 0; i < b.length && i < SIZE; i++) o[k * SIZE + i] = b[b.length - 1 - i]; } return o; }
    /** Below 2^162, so always less than the order of the base point. */
    private static BigInteger secret(byte[] b) { return in(b, 0).mod(ONE.shiftLeft(M - 1)); }

    static byte[] open(byte[] secret) { return out(times(secret(secret), new BigInteger[]{X, Y})); }
    static byte[] shared(byte[] secret, byte[] theirs) {
        BigInteger[] p = {in(theirs, 0), in(theirs, SIZE)}, r = p[0].bitLength() > M || p[1].bitLength() > M ? null : times(secret(secret), p);
        if (r == null) throw new IllegalArgumentException("bad key from the band");
        return out(r);
    }
}
