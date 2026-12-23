// Pictures for the maker. Everything is first drawn as a shape at several times the size; the
// filled and the hollow version are cut from that same shape, so they lie exactly on each other.

const cv = (w, h) => { const c = document.createElement("canvas"); c.width = Math.max(1, w); c.height = Math.max(1, h); return c; };
let scratch = null;                                                     // one reused drawing surface

/** Draws fn(ctx) at `s` times the size and keeps only its shape. */
export function shape(w, h, s, fn) {
  const W = w * s, H = h * s;
  if (!scratch || scratch.width < W || scratch.height < H) scratch = cv(Math.max(W, scratch ? scratch.width : 0), Math.max(H, scratch ? scratch.height : 0));
  const g = scratch.getContext("2d", { willReadFrequently: true });
  g.setTransform(1, 0, 0, 1, 0, 0); g.clearRect(0, 0, W, H); g.save(); g.scale(s, s); g.fillStyle = g.strokeStyle = "#fff";
  fn(g); g.restore();
  const d = g.getImageData(0, 0, W, H).data, a = new Uint8Array(W * H);
  for (let i = 0, p = 3; i < a.length; i++, p += 4) a[i] = d[p];
  return { w, h, s, a };
}

/** For every point inside the shape: its distance to the edge (exact, in fine pixels). */
function depth(m) {
  const W = m.w * m.s, H = m.h * m.s, INF = 1e9, d = new Float32Array(W * H), n = Math.max(W, H), f = new Float32Array(n), v = new Int32Array(n), z = new Float32Array(n + 1);
  for (let i = 0; i < d.length; i++) d[i] = m.a[i] >= 128 ? INF : 0;
  const line = (at, step, len) => {
    let any = false;
    for (let q = 0; q < len; q++) { f[q] = d[at + q * step]; if (f[q]) any = true; }
    if (!any) return;
    let k = 0; v[0] = 0; z[0] = -INF; z[1] = INF;
    for (let q = 1; q < len; q++) {
      let s = (f[q] + q * q - (f[v[k]] + v[k] * v[k])) / (2 * q - 2 * v[k]);
      while (s <= z[k]) { k--; s = (f[q] + q * q - (f[v[k]] + v[k] * v[k])) / (2 * q - 2 * v[k]); }
      k++; v[k] = q; z[k] = s; z[k + 1] = INF;
    }
    k = 0;
    for (let q = 0; q < len; q++) { while (z[k + 1] < q) k++; d[at + q * step] = (q - v[k]) ** 2 + f[v[k]]; }
  };
  for (let x = 0; x < W; x++) line(x, W, H);
  for (let y = 0; y < H; y++) line(y * W, 1, W);
  return d;
}

export const rgb = (h) => { h = String(h || "#ffffff").replace("#", ""); if (h.length === 3) h = [...h].map((c) => c + c).join(""); const n = parseInt(h.slice(0, 6), 16) || 0; return [n >> 16, (n >> 8) & 255, n & 255]; };
export const hex = (r, g, b) => "#" + [r, g, b].map((v) => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, "0")).join("");
export const mix = (a, b, t) => { const p = rgb(a), q = rgb(b); return hex(...p.map((v, i) => v + (q[i] - v) * t)); };

/**
 * Colour at a place: plain, or a gradient over the box [x, y, w, h].
 * grad: { t: line | round | sweep | along, a: direction (0 up, 90 right), x, y: its middle in %,
 *         s: [[colour, place in %], ...], m: there and back, h: hard edges }
 */
export function ramp(G) {                                               // 257 steps of red, green, blue
  const l = G.s.map(([c, p]) => [rgb(c), p / 100]).sort((a, b) => a[1] - b[1]), n = l.length, o = new Float32Array(257 * 3);
  for (let i = 0; i <= 256; i++) {
    let t = i / 256; if (G.m) t = 1 - Math.abs(2 * t - 1);
    let k = 0; while (k < n - 1 && t >= l[k + 1][1]) k++;
    let c = l[k][0], d = c, f = 0;
    if (k < n - 1 && t > l[k][1]) { const at = (t - l[k][1]) / Math.max(1e-6, l[k + 1][1] - l[k][1]); d = l[k + 1][0]; f = G.h ? 0 : at; }
    if (G.h) { const j = Math.min(n - 1, Math.floor(t * n)); c = d = l[j][0]; f = 0; }
    for (let j = 0; j < 3; j++) o[i * 3 + j] = c[j] + (d[j] - c[j]) * f;
  }
  return o;
}
function paint(st, box) {
  const a = rgb(st.c1), G = st.grad;
  if (!G || !G.s || G.s.length < 2) return () => a;
  const [bx, by, bw, bh] = box, out = [0, 0, 0], L = ramp(G), A = ((G.a ?? 180) * Math.PI) / 180, cx = bx + (bw * (G.x ?? 50)) / 100, cy = by + (bh * (G.y ?? 50)) / 100;
  const sx = Math.sin(A), sy = -Math.cos(A), len = Math.abs(bw * sx) + Math.abs(bh * sy) || 1, mx = bx + bw / 2, my = by + bh / 2;
  const t = G.t === "round" ? (x, y) => Math.hypot((x - cx) / (bw / 2), (y - cy) / (bh / 2)) / 1.1
    : G.t === "sweep" ? (x, y) => ((((Math.atan2(x - cx, cy - y) - A) / (2 * Math.PI)) % 1) + 1) % 1
      : G.t === "along" && st.along ? st.along : (x, y) => ((x - mx) * sx + (y - my) * sy) / len + 0.5;
  return (x, y) => { const k = Math.round(Math.max(0, Math.min(1, t(x, y))) * 256) * 3; out[0] = L[k]; out[1] = L[k + 1]; out[2] = L[k + 2]; return out; };
}

/**
 * A finished picture from a shape. style: c1, grad, look (fill, hollow, both), line (outline
 * width), lineC, inside (0-100, how much of the fill stays when hollow), op, glow, glowC.
 * box: where the gradient runs, in this picture's pixels.
 */
export function finish(m, st, box) {
  const { w, h, s } = m, W = w * s, n = s * s, c = cv(w, h), g = c.getContext("2d", { willReadFrequently: true }), im = g.createImageData(w, h), o = im.data;
  const look = st.look || "fill", ring = look !== "fill", t = Math.max(0.5, st.line || 2) * s, d = ring ? depth(m) : null;
  const inside = look === "both" ? 1 : look === "hollow" ? (st.inside || 0) / 100 : 1, op = (st.op ?? 100) / 100;
  const fill = paint(st, box || [0, 0, w, h]), edge = st.lineC ? rgb(st.lineC) : null;
  for (let y = 0, p = 0; y < h; y++) for (let x = 0; x < w; x++, p += 4) {
    let F = 0, L = 0;
    for (let j = 0; j < s; j++) {
      let q = (y * s + j) * W + x * s;
      for (let i = 0; i < s; i++, q++) {
        const a = m.a[q]; if (!a) continue;
        if (ring) { const e = t + 0.5 - Math.sqrt(d[q]), l = e >= 1 ? 1 : e <= 0 ? 0 : e; L += a * l; F += a * (1 - l); } else F += a;
      }
    }
    if (!F && !L) continue;
    F = (F / n) * inside; L /= n;
    const A = F + L; if (A < 0.5) continue;
    const f = fill(x + 0.5, y + 0.5);
    for (let k = 0; k < 3; k++) o[p + k] = edge && L ? (f[k] * F + edge[k] * L) / A : f[k];
    o[p + 3] = Math.min(255, A) * op;
  }
  g.putImageData(im, 0, 0);
  if (!(st.glow > 0)) return c;
  const out = cv(w, h), k = out.getContext("2d", { willReadFrequently: true }), tint = cv(w, h), q = tint.getContext("2d");
  q.drawImage(c, 0, 0); q.globalCompositeOperation = "source-in"; q.fillStyle = st.glowC || st.c1; if (st.glowC || !st.grad) q.fillRect(0, 0, w, h);
  k.filter = `blur(${(st.glow / 2.2).toFixed(2)}px)`; k.drawImage(tint, 0, 0); k.drawImage(tint, 0, 0); k.filter = "none"; k.drawImage(c, 0, 0);
  return out;
}

/** The part of a canvas that isn't empty: [x, y, w, h], or null. */
export function inked(c) {
  const { width: w, height: h } = c, d = c.getContext("2d", { willReadFrequently: true }).getImageData(0, 0, w, h).data;
  let x0 = w, y0 = h, x1 = -1, y1 = -1;
  for (let y = 0, p = 3; y < h; y++) for (let x = 0; x < w; x++, p += 4) if (d[p]) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; y1 = y; }
  return x1 < 0 ? null : [x0, y0, x1 - x0 + 1, y1 - y0 + 1];
}
export function crop(c, [x, y, w, h]) { const o = cv(w, h); o.getContext("2d", { willReadFrequently: true }).drawImage(c, -x, -y); return o; }
/** Cuts the empty border off pictures that must keep one size. Returns { frames, x, y }. */
export function trim(frames) {
  let b = null;
  for (const c of frames) { const k = inked(c); if (k) b = b ? [Math.min(b[0], k[0]), Math.min(b[1], k[1]), Math.max(b[2], k[0] + k[2]), Math.max(b[3], k[1] + k[3])] : [k[0], k[1], k[0] + k[2], k[1] + k[3]]; }
  if (!b) return { frames: frames.map(() => cv(2, 2)), x: 0, y: 0 };
  const r = [b[0], b[1], b[2] - b[0], b[3] - b[1]];
  if (r[0] === 0 && r[1] === 0 && r[2] === frames[0].width && r[3] === frames[0].height) return { frames, x: 0, y: 0 };
  return { frames: frames.map((c) => crop(c, r)), x: r[0], y: r[1] };
}
export const canvas = cv;

// ------------------------------------------------------------------ fonts
export class Fonts {
  constructor(base) { this.base = base; this.list = []; this.ready = new Map(); this.v = 0; }
  async builtin() { const l = await (await fetch(this.base + "fonts.json")).json(); this.list = [...l.map((f) => ({ ...f, url: this.base + f.id + ".ttf" })), ...this.list.filter((f) => f.own)]; }
  own(l) { this.list = [...this.list.filter((f) => !f.own), ...l.map((f) => ({ ...f, own: true, cat: "Yours" }))]; }
  get(id) { return this.list.find((f) => f.id === id) || this.list.find((f) => f.id === "google"); }
  /** Loads a font; the promise ends when text can be drawn with it. */
  load(id) {
    const f = this.get(id);
    if (!f) return Promise.resolve();
    if (!this.ready.has(f.id)) this.ready.set(f.id, (async () => {
      const b = await (await fetch(f.url)).arrayBuffer();
      if (f.own) f.w = axis(new DataView(b));
      const face = new FontFace("mk-" + f.id, b, { weight: f.w ? `${f.w[0]} ${f.w[1]}` : "1 1000" });
      await face.load(); document.fonts.add(face); this.v++;
    })().catch((e) => { f.bad = true; this.v++; throw new Error(`The font ${f.name} can't be used.`); }));
    return this.ready.get(f.id);
  }
  css(e, size) {
    const f = this.get(e.font), w = f && f.w ? Math.max(f.w[0], Math.min(f.w[1], e.weight || 500)) : 400;
    return `${e.italic ? "italic " : ""}${Math.round(w)} ${size || e.size}px "mk-${f ? f.id : "google"}","mk-google",sans-serif`;
  }
}
/** The weight range of a variable font, read from its fvar table; null for a plain one. */
function axis(v) {
  try {
    const n = v.getUint16(4);
    for (let i = 0; i < n; i++) {
      const p = 12 + 16 * i;
      if (v.getUint32(p) !== 0x66766172) continue;
      const o = v.getUint32(p + 8), at = o + v.getUint16(o + 4), k = v.getUint16(o + 8), sz = v.getUint16(o + 10);
      for (let j = 0; j < k; j++) if (v.getUint32(at + j * sz) === 0x77676874) return [v.getInt32(at + j * sz + 4) / 65536, v.getInt32(at + j * sz + 12) / 65536];
    }
  } catch { /* a plain or packed font */ }
  return null;
}
