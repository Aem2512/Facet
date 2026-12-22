// Pictures of Smart Band 7 faces: TGA files (often named .png) with a 256-colour palette or plain pixels.
// Layout after zmake by melianmiko (GPL-3.0).

/** Size and kind without decoding: "png", "p" (palette), "rlp" (packed palette), "rgb"; null when it's neither. */
export function pictureInfo(b) {
  if (b.length > 24 && b[0] === 0x89 && b[1] === 0x50) return { kind: "png", w: (b[16] << 24) | (b[17] << 16) | (b[18] << 8) | b[19], h: (b[20] << 24) | (b[21] << 16) | (b[22] << 8) | b[23] };
  if (b.length < 19 || b[1] > 1 || ![1, 2, 9, 10].includes(b[2])) return null;
  const full = b[12] | (b[13] << 8), h = b[14] | (b[15] << 8), own = b[0] >= 6 && b[18] === 0x53 && b[19] === 0x4f && b[20] === 0x4d && b[21] === 0x48 ? b[22] | (b[23] << 8) : full;
  if (!full || !h || full > 4096 || h > 4096) return null;
  return { kind: b[2] === 9 ? "rlp" : b[2] === 1 ? "p" : "rgb", w: own && own <= full ? own : full, h, full };
}

export function decodeTga(b) {
  const f = pictureInfo(b);
  if (!f || f.kind === "png") throw new Error("Not a TGA picture");
  const { w, h, full } = f, n = b[5] | (b[6] << 8), depth = b[16], swap = full !== w;           // padded rows: made for watches that store red first
  let p = 18 + b[0];
  const pal = p; if (b[1]) p += n * (b[7] >> 3);
  const step = b[1] ? 1 : depth >> 3, px = new Uint8Array(full * h * step);
  if (b[2] >= 9) {
    for (let o = 0; o < px.length && p < b.length; ) {
      const c = b[p++], k = ((c & 127) + 1) * step;
      if (c & 128) { for (let i = 0; i < k && o < px.length; i++) px[o++] = b[p + (i % step)]; p += step; } else { px.set(b.subarray(p, p + Math.min(k, px.length - o)), o); o += k; p += k; }
    }
  } else px.set(b.subarray(p, p + px.length));
  const out = new Uint8ClampedArray(w * h * 4), up = !(b[17] & 0x20);
  for (let y = 0, o = 0; y < h; y++) {
    let i = (up ? h - 1 - y : y) * full * step;
    for (let x = 0; x < w; x++, o += 4, i += step) {
      if (b[1] || depth === 32) {
        const s = b[1] ? b : px, q = b[1] ? pal + px[i] * 4 : i;
        out[o] = s[q + (swap ? 0 : 2)]; out[o + 1] = s[q + 1]; out[o + 2] = s[q + (swap ? 2 : 0)]; out[o + 3] = s[q + 3];
      } else if (depth === 16) {
        const v = px[i] | (px[i + 1] << 8), a = v >> 11, g = (v >> 5) & 63, c = v & 31, r = swap ? c : a, l = swap ? a : c;
        out[o] = (r << 3) | (r >> 2); out[o + 1] = (g << 2) | (g >> 4); out[o + 2] = (l << 3) | (l >> 2); out[o + 3] = 255;
      } else { out[o] = px[i + 2]; out[o + 1] = px[i + 1]; out[o + 2] = px[i]; out[o + 3] = 255; }
    }
  }
  return { w, h, rgba: out };
}
