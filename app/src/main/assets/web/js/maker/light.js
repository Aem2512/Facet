// Makes animations light enough for the band. A full-screen picture in full colour is 441 KB, and
// the band unpacks one for every step of an animation. Here an animation gets
//   - no more pictures a second than its size allows,
//   - only the area where something moves; what stands still goes into one fixed picture,
//   - 256 colours, one byte a pixel (format 0x10, used by published Band 10 faces),
//   - no noise: tiny changes from picture to picture and between neighbours are left out.
// Works on plain arrays, so tools/test_light.mjs can run it without a browser.
import { CMAGIC } from "../face.js";

/** Pictures a second an area of this many pixels can have, and how many pictures at most. */
export const pace = (area) => Math.max(8, Math.min(15, 1.35e6 / Math.max(1, area)));
export const most = (area) => Math.max(8, Math.min(120, Math.floor(5.3e6 / Math.max(1, area))));
/** Which of n pictures (ms each) to show: { at: [indexes], ms }. */
export function thin(n, ms, area, fps) {
  const T = n * ms, k = Math.max(Math.min(2, n), Math.min(n, Math.ceil((T * (fps || pace(area))) / 1000 - 1e-6), most(area)));
  return { at: Array.from({ length: k }, (_, i) => Math.floor((i * n) / k)), ms: Math.max(16, Math.round(T / k)) };
}

/** Byte runs: 0x01-0x7F repeats the next byte, 0x80 | n copies n bytes. */
export function rle1(px) {
  const n = px.length, out = new Uint8Array(n + (n >> 6) + 16); let o = 0, i = 0, from = 0;
  const copy = (to) => { while (from < to) { const k = Math.min(127, to - from); out[o++] = 0x80 | k; out.set(px.subarray(from, from + k), o); o += k; from += k; } };
  while (i < n) {
    let r = 1; const v = px[i]; while (i + r < n && px[i + r] === v) r++;
    if (r > 2) { copy(i); i += r; while (r) { const k = Math.min(127, r); out[o++] = k; out[o++] = v; r -= k; } from = i; } else i += r;
  }
  copy(n); return out.slice(0, o);
}

// ------------------------------------------------------------------ colours
// a pixel's key: 3 bits of alpha, 5-6-5 of colour. Sums are kept premultiplied, so see-through
// pixels count as little as they show.
const BINS = 1 << 19, WR = 0.65, WB = 0.45, keyOf = (r, g, b, a) => ((a === 255 ? 7 : (a * 7) >> 8) << 16) | ((r >> 3) << 11) | ((g >> 2) << 5) | (b >> 3);
class Colours {
  constructor() { this.n = new Uint32Array(BINS); this.s = new Float32Array(BINS * 4); this.used = []; this.lut = new Uint8Array(BINS); this.two = new Uint8Array(BINS); this.mix = new Uint8Array(BINS); }
  clear() { for (const k of this.used) { this.n[k] = 0; this.s.fill(0, k * 4, k * 4 + 4); } this.used = []; }
  add(px, skip) {
    for (let i = 0, p = 0; p < px.length; i++, p += 4) {
      const a = px[p + 3]; if (!a || (skip && skip[i])) continue;
      const k = keyOf(px[p], px[p + 1], px[p + 2], a), m = a / 255, q = k * 4; if (!this.n[k]++) this.used.push(k);
      this.s[q] += px[p] * m * WR; this.s[q + 1] += px[p + 1] * m; this.s[q + 2] += px[p + 2] * m * WB; this.s[q + 3] += a;
    }
  }
  /** The best `size` colours: { pal: 4 numbers each, weighted and premultiplied, err }. Fills the look-up table. */
  pick(size, rounds = 3) {
    const M = this.used.length, c = new Float32Array(M * 4), w = new Float32Array(M), ix = new Uint32Array(M); let total = 0;
    this.used.forEach((k, i) => { const n = this.n[k]; w[i] = n; total += n; ix[i] = i; for (let j = 0; j < 4; j++) c[i * 4 + j] = this.s[k * 4 + j] / n; });
    const stat = (a, b) => {
      const m = [0, 0, 0, 0], v = [0, 0, 0, 0]; let n = 0;
      for (let i = a; i < b; i++) { const q = ix[i], k = w[q]; n += k; for (let j = 0; j < 4; j++) { const x = c[q * 4 + j]; m[j] += x * k; v[j] += x * x * k; } }
      let ax = 0; for (let j = 0; j < 4; j++) { m[j] /= n || 1; v[j] = Math.max(0, v[j] - m[j] * m[j] * n); if (v[j] > v[ax]) ax = j; }
      return { a, b, m, ax, e: v[0] + v[1] + v[2] + v[3], v: v[ax] };
    };
    const box = M ? [stat(0, M)] : [];
    while (box.length < size) {
      let t = -1; for (let i = 0; i < box.length; i++) if (box[i].b - box[i].a > 1 && box[i].v > 0.5 && (t < 0 || box[i].e > box[t].e)) t = i;
      if (t < 0) break;
      const { a, b, m, ax } = box[t]; let i = a, j = b - 1;
      while (i <= j) { if (c[ix[i] * 4 + ax] <= m[ax]) i++; else { const x = ix[i]; ix[i] = ix[j]; ix[j] = x; j--; } }
      if (i === a || i === b) { box[t].v = 0; continue; }
      box[t] = stat(a, i); box.push(stat(i, b));
    }
    const K = box.length, pal = new Float32Array(Math.max(1, K) * 4), of = new Uint8Array(M); box.forEach((b, i) => pal.set(b.m, i * 4));
    let err = 0;
    for (let r = 0; r < rounds; r++) {
      const s = new Float64Array(K * 5); err = 0;
      for (let i = 0; i < M; i++) {
        const x = c[i * 4], y = c[i * 4 + 1], z = c[i * 4 + 2], a = c[i * 4 + 3]; let best = 0, low = Infinity;
        for (let k = 0, q = 0; k < K; k++, q += 4) { let d = y - pal[q + 1]; d *= d; if (d >= low) continue; let e = x - pal[q]; d += e * e; e = z - pal[q + 2]; d += e * e; e = a - pal[q + 3]; d += e * e; if (d < low) { low = d; best = k; } }
        of[i] = best; err += low * w[i]; const q = best * 5, n = w[i]; s[q] += x * n; s[q + 1] += y * n; s[q + 2] += z * n; s[q + 3] += a * n; s[q + 4] += n;
      }
      if (r < rounds - 1) for (let k = 0; k < K; k++) if (s[k * 5 + 4]) for (let j = 0; j < 4; j++) pal[k * 4 + j] = s[k * 5 + j] / s[k * 5 + 4];
    }
    // a colour between two of the palette is shown as rows of the one and rows of the other: at this
    // pixel size the eye mixes them, and equal neighbours stay equal, so it still packs well
    for (let i = 0; i < M; i++) {
      const u = this.used[i], q = of[i] * 4, d = [0, 0, 0, 0]; let far = 0, best = -1, low = Infinity; this.lut[u] = this.two[u] = of[i] + 1; this.mix[u] = 0;
      for (let j = 0; j < 4; j++) { d[j] = c[i * 4 + j] - pal[q + j]; far += d[j] * d[j]; } if (far < 6) continue;
      for (let k = 0, o = 0; k < K; k++, o += 4) { if (k === of[i]) continue; let e = 0; for (let j = 0; j < 4; j++) { const x = pal[o + j] - pal[q + j] - 2 * d[j]; e += x * x; } if (e < low) { low = e; best = k; } }
      if (best < 0) continue;
      let dot = 0, len = 0; for (let j = 0; j < 4; j++) { const x = pal[best * 4 + j] - pal[q + j]; dot += x * d[j]; len += x * x; }
      const t = Math.min(0.5, dot / len); if (t <= 0.08 || len > 1400) continue;
      let left = 0; for (let j = 0; j < 4; j++) { const x = d[j] - t * (pal[best * 4 + j] - pal[q + j]); left += x * x; }
      if (left < far * 0.75) { this.two[u] = best + 1; this.mix[u] = Math.round(t * 256); }
    }
    return { pal, n: K, err: Math.sqrt(err / Math.max(1, total)) };
  }
}
/** The palette as the band reads it: 256 times blue, green, red, alpha. Number 0 is see-through. */
function table({ pal, n }) {
  const t = new Uint8Array(1024), b = (v) => Math.max(0, Math.min(255, Math.round(v)));
  for (let k = 0; k < n; k++) { const q = k * 4, o = q + 4, a = Math.max(1, pal[q + 3]), m = 255 / a; t[o] = b((pal[q + 2] / WB) * m); t[o + 1] = b(pal[q + 1] * m); t[o + 2] = b((pal[q] / WR) * m); t[o + 3] = b(a); }
  return t;
}

/** One picture as numbers. A pixel keeps its left neighbour's colour when nobody would see it (tol). */
const ROWS = [16, 144, 80, 208, 48, 176, 112, 240];
function numbers(px, w, skip, { lut, two, mix }, { pal }, tol) {
  const n = px.length >> 2, out = new Uint8Array(n); let last = 0, row = 0, x = 0;
  for (let i = 0, p = 0; i < n; i++, p += 4) {
    if (x === w) { x = 0; row++; } x++;
    const a = px[p + 3]; if (!a || (skip && skip[i])) { last = 0; continue; }
    const u = keyOf(px[p], px[p + 1], px[p + 2], a), k = mix[u] > ROWS[row & 7] ? two[u] : lut[u];
    if (last && k !== last && tol) {
      const m = a / 255, q = (last - 1) * 4, y = px[p + 1] * m, d0 = px[p] * m * WR - pal[q], d1 = y - pal[q + 1], d2 = px[p + 2] * m * WB - pal[q + 2], d3 = a - pal[q + 3], t = tol * (0.4 + y / 280);
      if (d0 * d0 + d1 * d1 + d2 * d2 + d3 * d3 <= t * t) { out[i] = last; continue; }
    }
    out[i] = last = k;
  }
  return out;
}

function stream(pal, ix) {
  const raw = new Uint8Array(1024 + ix.length); raw.set(pal); raw.set(ix, 1024);
  const z = rle1(raw), o = new Uint8Array(z.length + 8), v = new DataView(o.buffer); v.setUint32(0, CMAGIC, true); v.setUint32(4, ((raw.length << 4) | 1) >>> 0, true); o.set(z, 8); return o;
}

/**
 * p: { frames: [{ w, h, rgba }], ms, x, y, tail } on a W x H screen with corners of radius R.
 * tail: so many of the frames, at the end, only repeat the last picture.
 * free: the owner chose the speed, so only the size of the file is kept in bounds.
 * Returns { still: { w, h, rgba, x, y } | null, frames: [{ w, h, z }], ms, x, y, bytes, was }.
 */
export async function lighten(p, { W, H, R, room = 1.5e6, free = false, rest = async () => {} }) {
  const { w, h } = p.frames[0], x0 = Math.max(0, -p.x), y0 = Math.max(0, -p.y), x1 = Math.min(w, W - p.x), y1 = Math.min(h, H - p.y);
  if (x1 <= x0 || y1 <= y0) return null;
  const n = w * h, out = new Uint8Array(n);                            // 1: never on the screen
  for (let y = 0, i = 0; y < h; y++) for (let x = 0; x < w; x++, i++) {
    if (x < x0 || x >= x1 || y < y0 || y >= y1) { out[i] = 1; continue; }
    const X = x + p.x + 0.5, Y = y + p.y + 0.5, dx = X - Math.min(Math.max(X, R), W - R), dy = Y - Math.min(Math.max(Y, R), H - R);
    if ((dx || dy) && dx * dx + dy * dy > (R + 1.5) * (R + 1.5)) out[i] = 1;
  }
  const tail = p.tail || 0; if (tail) p = { ...p, frames: p.frames.slice(0, p.frames.length - tail) };
  const T = p.frames.length * p.ms, colours = new Colours(); let best = null, count = p.frames.length;
  for (let round = 0; round < 12; round++) {
    const level = Math.min(round, 2), hold = [9, 13, 18][level], tol = [4, 8, 14][level];
    if (round > 2) { const k = Math.max(4, Math.floor(count * 0.8)); if (k === count) break; count = k; }
    const at = Array.from({ length: count }, (_, i) => Math.floor((i * p.frames.length) / count)), ms = T / count;
    // tiny changes don't happen; what never changes stands still
    const seen = new Uint8Array(p.frames[at[0]].rgba.buffer.slice(p.frames[at[0]].rgba.byteOffset, p.frames[at[0]].rgba.byteOffset + n * 4)), moves = new Uint8Array(n), kept = [];
    for (let i = 0; i < n; i++) if (out[i]) seen[i * 4] = seen[i * 4 + 1] = seen[i * 4 + 2] = seen[i * 4 + 3] = 0;
    for (const f of at) {
      const s = p.frames[f].rgba;
      for (let i = 0, q = 0; i < n; i++, q += 4) {
        if (out[i]) continue;
        const a = s[q + 3], b = seen[q + 3]; if (!a && !b) continue;
        if (Math.abs(a - b) <= hold && (a === 0) === (b === 0) && (a === 255) === (b === 255) && Math.abs(s[q] - seen[q]) <= hold && Math.abs(s[q + 1] - seen[q + 1]) <= hold && Math.abs(s[q + 2] - seen[q + 2]) <= hold * 1.4) continue;
        seen[q] = s[q]; seen[q + 1] = s[q + 1]; seen[q + 2] = s[q + 2]; seen[q + 3] = a; moves[i] = 1;
      }
      kept.push(seen.slice()); await rest();
    }
    let l = w, t = h, r = -1, b = -1, m = 0;
    for (let y = 0, i = 0; y < h; y++) for (let x = 0; x < w; x++, i++) if (moves[i]) { m++; if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; b = y; }
    if (r < 0) return { still: { w, h, rgba: kept[0], x: p.x, y: p.y }, frames: [], ms, x: 0, y: 0, bytes: 0, fps: 0 };
    r++; b++; if ((r - l) & 1) { if (r < w) r++; else if (l) l--; else r++; }        // even widths, like in known faces
    const bw = r - l, bh = b - t, holes = m < bw * bh * 0.6;
    // the fixed picture: everything outside the moving area, and inside it what stands still
    // while it rests, the pictures are empty and the last one shows from below; for that, all must cover it fully
    const last = kept[kept.length - 1]; let solid = tail > 0; if (solid) for (const f of kept) for (let i = 0; i < n && solid; i++) if (moves[i] && f[i * 4 + 3] !== 255) solid = false;
    let still = null; const S = (solid ? last : kept[0]).slice(); let ink = 0;
    for (let y = 0, i = 0; y < h; y++) for (let x = 0; x < w; x++, i++) if (!solid && ((x >= l && x < r && y >= t && y < b && !holes) || moves[i])) S[i * 4 + 3] = 0; else if (S[i * 4 + 3]) ink++;
    if (ink) still = { w, h, rgba: S, x: p.x, y: p.y };
    const cut = (src) => { const o = new Uint8Array(bw * bh * 4); for (let y = 0; y < bh; y++) o.set(src.subarray(((y + t) * w + l) * 4, ((y + t) * w + Math.min(w, r)) * 4), y * bw * 4); return o; };
    let skip = null; if (holes) { skip = new Uint8Array(bw * bh); for (let y = 0; y < bh; y++) for (let x = 0; x < bw; x++) skip[y * bw + x] = x + l < w && moves[(y + t) * w + x + l] ? 0 : 1; }
    const part = kept.map(cut); kept.length = 0;
    // one set of colours for all pictures; if the scenes differ too much, one for each
    colours.clear(); for (const f of part) colours.add(f, skip); await rest();
    let set = colours.pick(255), frames;
    if (set.err <= 2.5) { const tb = table(set); frames = part.map((f) => ({ w: bw, h: bh, z: stream(tb, numbers(f, bw, skip, colours, set, tol)) })); } else {
      frames = []; for (const f of part) { colours.clear(); colours.add(f, skip); set = colours.pick(255, 2); frames.push({ w: bw, h: bh, z: stream(table(set), numbers(f, bw, skip, colours, set, tol)) }); await rest(); }
    }
    if (tail) { const k = Math.min(250 - frames.length, Math.round((tail * p.ms) / Math.max(16, Math.round(ms)))), z = solid ? { w: bw, h: bh, z: stream(new Uint8Array(1024), new Uint8Array(bw * bh)) } : frames[frames.length - 1]; for (let i = 0; i < k; i++) frames.push(z); }
    const bytes = frames.reduce((k, f) => k + f.z.length, 0), flow = bytes / (T / 1000);
    best = { still, frames, ms: Math.max(16, Math.round(ms)), x: p.x + l, y: p.y + t, bytes, flow, fps: 1000 / ms, moving: m / n };
    if (bytes <= room && (free || flow <= 6.5e5 || (round > 2 && 1000 / ms <= 6))) break;
    await rest();
  }
  return best;
}

/** Pictures of one size, each { w, h, rgba }, with one byte a pixel. Up to 255 different colours stay exactly as they are; more become the closest 255, or null if those are too far off. */
export function indexed(frames) {
  return exact(frames) || closest(frames, 2);
}
/** The same with the closest 255 colours, however far off they are. */
export function closest(frames, most = Infinity) {
  const c = new Colours(); for (const f of frames) c.add(f.rgba); const set = c.pick(255), tb = table(set);
  return set.err > most ? null : frames.map((f) => ({ w: f.w, h: f.h, z: stream(tb, numbers(f.rgba, f.w, null, c, set, 0)) }));
}
function exact(frames) {
  const map = new Map([[0, 0]]), pal = new Uint8Array(1024), all = [];
  for (const f of frames) {
    const n = f.w * f.h, ix = new Uint8Array(n), d = f.rgba; let was = 0, at = 0;
    for (let i = 0, p = 0; i < n; i++, p += 4) {
      const a = d[p + 3]; if (!a) continue;
      const c = ((d[p] << 24) | (d[p + 1] << 16) | (d[p + 2] << 8) | a) >>> 0;
      if (c !== was) { let k = map.get(c); if (k === undefined) { k = map.size; if (k > 255) return null; map.set(c, k); pal[k * 4] = d[p + 2]; pal[k * 4 + 1] = d[p + 1]; pal[k * 4 + 2] = d[p]; pal[k * 4 + 3] = a; } was = c; at = k; }
      ix[i] = at;
    }
    all.push(ix);
  }
  return all.map((ix, i) => ({ w: frames[i].w, h: frames[i].h, z: stream(pal, ix) }));
}
