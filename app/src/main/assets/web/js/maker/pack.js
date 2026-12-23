// Writes real band faces (.bin), in the container of a native face that is known to run on a
// Smart Band 11 with its own always-on screen, hands, rings, shortcuts and editable parts.
// tools/test_pack.mjs rebuilds such faces from their records and compares every byte.
//
// Input: screens of simple parts (see addPart), pictures as { w, h, rgba }.
import { KIND, CMAGIC } from "../face.js";

export class Bytes {                                                    // a growing little-endian buffer
  constructor(n = 1 << 16) { this.b = new Uint8Array(n); this.n = 0; this.v = new DataView(this.b.buffer); }
  room(k) { if (this.n + k > this.b.length) { const b = new Uint8Array(Math.max(this.b.length * 2, this.n + k)); b.set(this.b); this.b = b; this.v = new DataView(b.buffer); } }
  u8(x) { this.room(1); this.b[this.n++] = x; return this; }
  i16(x) { this.room(2); this.v.setInt16(this.n, x, true); this.n += 2; return this; }
  u16(x) { this.room(2); this.v.setUint16(this.n, x, true); this.n += 2; return this; }
  u32(x) { this.room(4); this.v.setUint32(this.n, x >>> 0, true); this.n += 4; return this; }
  i32(x) { return this.u32(x | 0); }
  raw(a) { this.room(a.length); this.b.set(a, this.n); this.n += a.length; return this; }
  zero(k) { this.room(k); this.n += k; return this; }
  done() { return this.b.slice(0, this.n); }
}

/** Runs of 4-byte pixels: 0x01-0x7F repeats the next pixel, 0x80 | n copies n pixels. */
export function rle4(px) {
  const p = new Uint32Array(px.buffer, px.byteOffset, px.length >> 2), n = p.length, out = new Uint8Array(px.length + (n >> 5) + 64), q = new Uint8Array(px.buffer, px.byteOffset, px.length);
  let o = 0, i = 0;
  while (i < n) {
    let r = 1;
    while (i + r < n && r < 127 && p[i + r] === p[i]) r++;
    if (r > 1 || i + 1 === n) { out[o++] = r; out.set(q.subarray(i * 4, i * 4 + 4), o); o += 4; i += r; continue; }
    let k = 1;
    while (i + k < n && k < 127 && !(i + k + 1 < n && p[i + k] === p[i + k + 1])) k++;
    out[o++] = 0x80 | k; out.set(q.subarray(i * 4, (i + k) * 4), o); o += k * 4; i += k;
  }
  return out.subarray(0, o);
}

function bgra(im) {
  const s = im.rgba, d = new Uint8Array(im.w * im.h * 4);
  // colours of see-through pixels don't matter: zeros pack best
  for (let i = 0; i < d.length; i += 4) if (s[i + 3]) { d[i] = s[i + 2]; d[i + 1] = s[i + 1]; d[i + 2] = s[i]; d[i + 3] = s[i + 3]; }
  return d;
}
function packed(im) {
  const px = bgra(im), z = rle4(px);
  return new Bytes(z.length + 8).u32(CMAGIC).u32((px.length << 4 | 4) >>> 0).raw(z).done();
}
export function imageRecord(im) { const z = packed(im); return new Bytes(z.length + 12).u8(0).u8(4).u16(0).u16(im.w).u16(im.h).u32(z.length).raw(z).done(); }
export function listRecord(ims) {
  if (ims.length > 255) throw new Error("A part has more than 255 pictures.");
  const { w, h } = ims[0], zs = ims.map((im) => { if (im.w !== w || im.h !== h) throw new Error("The pictures of one part differ in size."); return packed(im); });
  const out = new Bytes(64 + zs.reduce((n, z) => n + z.length + 4, 0));
  out.u8(0).u8(ims.length).u8(4).u8(0).u16(w).u16(h).u32(zs.reduce((n, z) => n + z.length + 4, 0));
  for (const z of zs) out.u32(z.length);
  for (const z of zs) out.raw(z);
  return out.done();
}
/** Pictures of 256 colours that are packed already (light.js). */
export function indexedRecord(l) {
  if (l.length > 255) throw new Error("A part has more than 255 pictures.");
  const n = l.reduce((k, f) => k + f.z.length + 4, 0), out = new Bytes(16 + n).u8(0x10).u8(l.length).u8(4).u8(0).u16(l[0].w).u16(l[0].h).u32(n);
  for (const f of l) out.u32(f.z.length);
  for (const f of l) out.raw(f.z);
  return out.done();
}
export function nameRecord(a, b) {
  const t = new TextEncoder(), x = t.encode(a), y = t.encode(b);
  return new Bytes().u32(0x81).u32(0).u32(x.length).u32(y.length).raw(x).raw(y).done();
}
const src = (o, s) => o.u8(parseInt(s.slice(0, 2), 16)).u8(parseInt(s.slice(2, 4), 16));

/**
 * The container. screens: [{ bg, name, tables: [10 arrays of { id, d }] }], preview: a finished
 * picture record. `behind`: records written after the pictures, in the order they were made.
 */
export function layout({ id, title, screens, preview, tail }) {
  const HEAD = 0xa8 + screens.length * 160;
  const rows = screens.map((s) => s.tables.reduce((n, t) => n + t.length, 0));
  let at = HEAD + rows.reduce((a, b) => a + b, 0) * 16;
  const off = new Map(), order = [], put = (r) => { if (off.has(r)) return; off.set(r, at); order.push(r); at += r.d.length; };
  for (const s of screens) for (const r of s.tables[0]) put(r);
  for (const s of screens) for (const r of s.tables[6]) put(r);
  const pv = { d: preview }; put(pv);
  for (const t of [2, 3]) for (const s of screens) for (const r of s.tables[t]) put(r);
  for (const r of tail || []) put(r);
  for (const s of screens) for (const t of s.tables) for (const r of t) put(r);

  const o = new Bytes(at + 16), t = new TextEncoder();
  const fixed = (str, n) => { let b = t.encode(str); while (b.length > n) { str = str.slice(0, -1); b = t.encode(str); } o.raw(b).zero(n - b.length); };
  o.u32(0x1234a55a).u16(0).u16(1).zero(8).u32(0x800).u16(0).u16(1).u32(0).u16(screens.length).u16(screens.length > 1 ? 6 : 1).u32(off.get(pv)).u32(0);
  fixed(id, 14); o.zero(0x68 - o.n); fixed(title, 56); o.zero(0xa8 - o.n);
  let row = HEAD;
  screens.forEach((s, k) => {
    o.u32(s.bg ?? 0x80000000).u32(k ? 0 : off.get(pv));
    for (const tb of s.tables) { o.u32(tb.length).u32(row); row += tb.length * 16; }
    const m = o.n; o.raw(t.encode(s.name || (k ? "night" : "norm"))); o.zero(m + 68 - o.n).u32(k);
  });
  for (const s of screens) for (const tb of s.tables) for (const r of tb) o.u32(r.id).u32(0).u32(off.get(r)).u32(r.d.length);
  for (const r of order) { if (o.n !== off.get(r)) throw new Error("layout"); o.raw(r.d); }
  return o.done();
}

/** Builds a face from parts. Pictures used twice are stored once. */
export function packFace({ id, title, preview, screens }) {
  const n = [0, 0, 0, 0, 0, 0, 1, 0, 0, 0], tail = [], seen = new Map();
  const out = screens.map((s, k) => ({ name: k ? "night" : "norm", tables: Array.from({ length: 10 }, () => []) }));
  let T;
  const rec = (kind, d) => { const r = { id: ((kind << 24) | n[kind]++) >>> 0, d }; T[kind].push(r); if (kind >= KIND.ANIM && kind !== KIND.NAME) tail.push(r); return r.id; };
  const once = (key, kind, make) => { const m = seen.get(T) || seen.set(T, new Map()).get(T); if (!m.has(key)) m.set(key, rec(kind, make())); return m.get(key); };
  // equal pictures (also made separately) share one record
  const sig = (im) => { if (im.sig) return im.sig; let h = 2166136261, h2 = 5381; const p = im.rgba; for (let i = 0; i < p.length; i++) { h = Math.imul(h ^ p[i], 16777619); h2 = (Math.imul(h2, 33) + p[i]) | 0; } return (im.sig = `${im.w}x${im.h}:${h >>> 0}:${h2 >>> 0}`); };
  const image = (im) => once("i" + sig(im), KIND.IMAGE, () => imageRecord(im));
  const list = (ims) => once("l" + ims.map(sig).join(), KIND.LIST, () => listRecord(ims));
  const widget = (d) => rec(KIND.WIDGET, d);
  const clampI8 = (v) => Math.max(-128, Math.min(127, Math.round(v)));

  /** Returns the id of what goes into an element or a group. */
  const make = (p) => {
    switch (p.t) {
      case "img": return image(p.im);
      case "anim": return rec(KIND.ANIM, new Bytes().u32(p.frames[0].z ? rec(KIND.LIST, indexedRecord(p.frames)) : list(p.frames)).u16(0).u16(p.ms).u16(p.repeat || 0).u16(0).done());
      case "num": {
        const o = src(new Bytes(), p.src).u8(p.digits).u8(0x10 | (p.pad ? 4 : 0) | p.align).u16(0).u16(1000).u32(list(p.frames)).u8(0).u8(clampI8(p.gap || 0) & 255).u16(0);
        return widget(o.u32(p.unit ? image(p.unit) : 0).done());
      }
      case "list": {
        const o = src(new Bytes(), p.src).u8(0).u8(0x20).u16(0).u16(1000).u32(p.frames[0].z ? once("z" + p.frames.key, KIND.LIST, () => indexedRecord(p.frames)) : list(p.frames)).u32(0x200);
        for (const v of p.values) o.i32(v);
        return widget(o.done());
      }
      case "hand": return widget(src(new Bytes(), p.src).u8(0).u8(0x30).u16(0).u16(p.ms).u32(image(p.im)).i32((p.min || 0) * 256).i32(p.max * 256).i16(p.px).i16(p.py).i16(p.from || 0).i16(p.to).u32(0).done());
      case "arc": return widget(src(new Bytes(), p.src).u8(0).u8(0x40).u32(0).u32(image(p.im)).u32(0).u32(0).i32(p.min * 256).i32(p.max * 256).i16(p.px).i16(p.py).i16(p.from).i16(p.sweep).u16(p.r).u16(p.w).done());
      case "slot": {
        const refs = p.options.map((q) => once("o" + q.key, KIND.ACTION, () => {
          const nm = once("n" + q.name, KIND.NAME, () => nameRecord(q.name, q.name2 || q.name));
          const content = q.parts.length === 1 && q.parts[0].t === "img" && !q.parts[0].x && !q.parts[0].y ? image(q.parts[0].im) : group(q.parts);
          return new Bytes().u32(0xffffffff).u32(nm).zero(24).u32(0x80000000).u32(image(q.icon)).u32(q.code).u32(0).u32(content).u32(image(q.ring)).done();
        }));
        const o = new Bytes().u32(refs.length); for (const r of refs) o.u32(r);
        return rec(KIND.SLOT, o.done());
      }
    }
    throw new Error("Unknown part " + p.t);
  };
  const group = (parts) => {
    const kids = parts.map((p) => [p, make(p)]), o = new Bytes().zero(32).u32(0x80000000).u32(0).u32(kids.length);
    for (const [p, r] of kids) o.i16(Math.round(p.x)).i16(Math.round(p.y)).u32(r);
    return rec(KIND.ACTION, o.done());
  };
  screens.forEach((parts, k) => {
    T = out[k].tables;
    parts.forEach((p, i) => { const r = make(p); T[0].push({ id: i, d: new Bytes(16).u32(r).i16(Math.round(p.x)).i16(Math.round(p.y)).u32(0).u32(0).done() }); });
  });
  return layout({ id, title, screens: out, preview: imageRecord(preview), tail });
}
