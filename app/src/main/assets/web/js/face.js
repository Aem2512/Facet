// Xiaomi "5A A5 34 12" watch faces (.bin and .face are the same bytes): header, screens,
// records, pictures. Read-only; everything is bounds-checked, because faces come from anywhere.
//
// header   0x1C u8 screens, 0x18/0x1D extra words before the first screen, 0x16 = 1 for the
//          longer factory screen headers, 0x20 preview offset, 0x28 id, 0x68 title
// screen   u32 flag, u32, then 10 pairs of (count, offset): elements, -, pictures, picture
//          lists, animations, packaged files, names, widgets, editable slots, actions
// record   u32 id (kind << 24 | index), u32 0, u32 offset, u32 size
const MAGIC = 0x1234A55A;
export const CMAGIC = 0x5AA521E0;
const utf8 = new TextDecoder("utf-8");

export const KIND = { IMAGE: 2, LIST: 3, ANIM: 4, FILE: 5, NAME: 6, WIDGET: 7, SLOT: 8, ACTION: 9 };

/** Screen sizes by the preview's size (Watch S previews are smaller than the screen). */
export function deviceFor(w, h) {
  const k = w + "x" + h;
  const T = {
    "212x520": ["Smart Band 11 / 10", 212, 520, 106], "192x490": ["Smart Band 9 / 8", 192, 490, 96],
    "336x480": ["Smart Band 10 / 9 / 8 Pro", 336, 480, 48], "390x450": ["Redmi Watch 4", 390, 450, 78],
    "432x514": ["Redmi Watch 6 / 5", 432, 514, 90], "326x326": ["Watch S3 / S4", 466, 466, 233],
    "466x466": ["Watch S3 / S4", 466, 466, 233], "480x480": ["Watch S4", 480, 480, 240],
    "172x320": ["Smart Band 8 Active", 172, 320, 30], "194x368": ["Redmi Band Pro", 194, 368, 20],
    "280x456": ["Smart Band 7 Pro", 280, 456, 48], "320x360": ["Redmi Watch 2", 320, 360, 60],
  };
  let d = T[k];
  // some makers put a smaller preview in: the same shape as a known screen, only shrunk
  if (!d && w > 0 && h > 0) d = Object.values(T).find(([, W, H]) => w < W && W !== H && Math.abs((w * H) / (h * W) - 1) < 0.013);
  if (d) return { name: d[0], w: d[1], h: d[2], r: d[3], exact: true };
  if (w > 40 && h > 40 && w <= 600 && h <= 600)
    return { name: w === h ? "Round watch" : "Watch", w, h, r: w === h ? w / 2 : Math.min(w, h) * 0.2, exact: false };
  return { name: "Smart Band 11", w: 212, h: 520, r: 106, exact: false };
}

/** Byte runs of `unit` bytes: flag < 0x80 repeats the next unit, else copies flag & 0x7F units. */
export function unrle(src, total, unit) {
  const out = new Uint8Array(total);
  let i = 0, o = 0;
  const n = src.length;
  while (o < total && i < n) {
    const f = src[i++];
    if (f & 0x80) {
      const len = Math.min(((f & 0x7f) || 1) * unit, total - o, n - i);
      out.set(src.subarray(i, i + len), o);
      i += len; o += len;
    } else {
      const k = f || 1;
      if (unit === 1) { out.fill(src[i], o, Math.min(total, o + k)); o += k; }
      else {
        for (let r = 0; r < k && o < total; r++) for (let b = 0; b < unit; b++) if (o < total) out[o++] = src[i + b];
      }
      i += unit;
    }
  }
  return out;
}

function toRGBA(raw, w, h, fmt) {
  const n = w * h, out = new Uint8ClampedArray(n * 4);
  if (fmt === 0x10 || raw.length === n + 1024) {                       // 256-colour palette (BGRA) + indexes
    for (let i = 0, o = 0; i < n; i++, o += 4) {
      const p = raw[1024 + i] * 4;
      out[o] = raw[p + 2]; out[o + 1] = raw[p + 1]; out[o + 2] = raw[p]; out[o + 3] = raw[p + 3];
    }
    return out;
  }
  const bpp = Math.min(4, Math.floor(raw.length / n));
  if (bpp === 4) {
    for (let o = 0; o < n * 4; o += 4) { out[o] = raw[o + 2]; out[o + 1] = raw[o + 1]; out[o + 2] = raw[o]; out[o + 3] = raw[o + 3]; }
  } else if (bpp >= 2) {                                               // RGB565, with an alpha byte if 3
    for (let i = 0, p = 0, o = 0; i < n; i++, p += bpp, o += 4) {
      const v = raw[p] | (raw[p + 1] << 8), r = v >> 11, g = (v >> 5) & 63, b = v & 31;
      out[o] = (r << 3) | (r >> 2); out[o + 1] = (g << 2) | (g >> 4); out[o + 2] = (b << 3) | (b >> 2);
      out[o + 3] = bpp === 3 ? raw[p + 2] : 255;
    }
  } else if (bpp === 1) {
    for (let i = 0, o = 0; i < n; i++, o += 4) { out[o] = out[o + 1] = out[o + 2] = 255; out[o + 3] = raw[i]; }
  }
  return out;
}

function decodeStream(b, w, h, fmt) {
  if (b.length >= 8) {
    const v = new DataView(b.buffer, b.byteOffset, b.byteLength);
    if (v.getUint32(0, true) === CMAGIC) {
      const x = v.getUint32(4, true), unit = Math.max(1, Math.min(4, x & 15)), total = Math.min(x >>> 4, w * h * 4 + 1024);
      return toRGBA(unrle(b.subarray(8), total, unit), w, h, fmt);
    }
  }
  return toRGBA(b, w, h, fmt);
}

/** An LVGL picture file (.rle / .bin inside Lua faces): v8 or v9 header. Null if it is not one. */
export function decodeLvgl(b) {
  if (b.length < 8) return null;
  const v = new DataView(b.buffer, b.byteOffset, b.byteLength);
  let cf, w, h, off;
  if (b[0] === 0x19 && b.length > 12) { cf = "9:" + b[1]; w = v.getUint16(4, true); h = v.getUint16(6, true); off = 12; }
  else { const x = v.getUint32(0, true); cf = "8:" + (x & 31); w = (x >>> 10) & 2047; h = x >>> 21; off = 4; }
  if (!w || !h || w > 2048 || h > 2048) return null;
  const body = b.subarray(off), n = w * h;
  const comp = body.length >= 8 && new DataView(body.buffer, body.byteOffset, 8).getUint32(0, true) === CMAGIC;
  const plain = { "8:4": 1, "8:5": 1, "8:10": 1, "8:14": 1, "9:10": 1, "9:14": 1, "9:16": 1, "9:17": 1, "9:18": 1, "9:15": 1, "9:20": 1 };
  if (!comp && !plain[cf]) return null;
  if (!comp && body.length < n) return null;
  if (!comp && cf === "9:20") {                                       // RGB565A8: colours, then alpha
    const raw = new Uint8Array(n * 3);
    for (let i = 0; i < n; i++) { raw[i * 3] = body[i * 2]; raw[i * 3 + 1] = body[i * 2 + 1]; raw[i * 3 + 2] = body[n * 2 + i]; }
    return { w, h, rgba: toRGBA(raw, w, h, 0) };
  }
  if (!comp && cf === "9:15") {
    const raw = new Uint8Array(n * 4);
    for (let i = 0; i < n; i++) { raw.set(body.subarray(i * 3, i * 3 + 3), i * 4); raw[i * 4 + 3] = 255; }
    return { w, h, rgba: toRGBA(raw, w, h, 0) };
  }
  const idx = cf === "8:10" || cf === "9:10";
  return { w, h, rgba: decodeStream(body, w, h, idx ? 0x10 : 0) };
}

/** Width and height of a PNG / JPEG / GIF / WebP without decoding it. */
export function sniffSize(b) {
  const v = new DataView(b.buffer, b.byteOffset, b.byteLength);
  if (b.length > 24 && v.getUint32(0) === 0x89504e47) return { type: "image/png", w: v.getUint32(16), h: v.getUint32(20) };
  if (b.length > 10 && b[0] === 0x47 && b[1] === 0x49 && b[2] === 0x46) return { type: "image/gif", w: v.getUint16(6, true), h: v.getUint16(8, true) };
  if (b[0] === 0xff && b[1] === 0xd8) {
    for (let i = 2; i + 9 < b.length;) {
      if (b[i] !== 0xff) { i++; continue; }
      const m = b[i + 1];
      if (m >= 0xc0 && m <= 0xcf && m !== 0xc4 && m !== 0xc8 && m !== 0xcc) return { type: "image/jpeg", w: v.getUint16(i + 7), h: v.getUint16(i + 5) };
      i += 2 + (m >= 0xd0 && m <= 0xd9 ? 0 : v.getUint16(i + 2));
    }
    return { type: "image/jpeg", w: 0, h: 0 };
  }
  if (b.length > 30 && v.getUint32(0) === 0x52494646 && v.getUint32(8) === 0x57454250) return { type: "image/webp", w: 0, h: 0 };
  return null;
}

const cstr = (b, o, max) => {
  let e = o;
  while (e < o + max && e < b.length && b[e]) e++;
  return utf8.decode(b.subarray(o, e)).replace(/[\u0000-\u001f\ufffd]/g, "").trim();
};

export function parseFace(buf) {
  const b = buf instanceof Uint8Array ? buf : new Uint8Array(buf);
  if (b.length < 0x100) throw new Error("This file is too small to be a watch face.");
  const v = new DataView(b.buffer, b.byteOffset, b.byteLength);
  if (v.getUint32(0, true) !== MAGIC) throw new Error("This isn't a Xiaomi watch face (.bin or .face).");
  const u32 = (o) => (o + 4 <= b.length ? v.getUint32(o, true) : 0);
  const u16 = (o) => (o + 2 <= b.length ? v.getUint16(o, true) : 0);
  const count = Math.max(1, Math.min(4, b[0x1c])), long = u16(0x16) === 1;

  const face = { id: cstr(b, 0x28, 0x20), title: "", screens: [], images: new Map(), lists: new Map(), anims: new Map(),
    files: new Map(), fileIds: new Map(), names: new Map(), widgets: new Map(), slots: new Map(), actions: new Map(),
    size: b.length, warnings: [] };
  if (u32(0x68) !== 0xffffffff) face.title = cstr(b, 0x68, 0x40);
  else {                                                               // several languages: use the first
    const o = u32(0x74);
    if (o && u32(o) === 7) face.title = cstr(b, o + 8 + 12, Math.min(200, u32(o + 8)));
  }

  // a screen's header: every table lies in the file and starts with a record of its own kind
  const fits = (o) => {
    let some = 0;
    if (o + 88 > b.length) return false;
    for (let t = 0; t < 10; t++) {
      const n = u32(o + 8 + 8 * t), off = u32(o + 12 + 8 * t);
      if (!n) continue;
      if (n > 20000 || off < o + 88 || off + 16 * n > b.length || u32(off + 8) + u32(off + 12) > b.length || (t && b[off + 3] !== t)) return false;
      some++;
    }
    return some > 0 && u32(o + 8) > 0;
  };
  let o = 0xa8 + 4 * (b[0x1d] + b[0x18]);
  for (let s = 0; s < count; s++) {
    if (s) {
      o += 88;
      if (long) { const t = (u32(o + 0x44) & 0xff) >> 2; o += 0x48 + (t > 1 ? t * 4 : 0); }
    }
    if (s && !fits(o)) for (let q = o - 88; q < o + 512; q += 4) if (fits(q)) { o = q; break; }      // some makers' files have a longer header here
    if (o + 88 > b.length) break;
    const screen = { elements: [], bg: u32(o) }, T = ["images", "lists", "anims", "names", "widgets", "slots", "actions"];
    // some faces number the pictures and parts of every screen from 0 again
    const into = s ? { ...face, ...Object.fromEntries(T.map((k) => [k, new Map()])) } : face;
    for (let t = 0; t < 10; t++) {
      const n = u32(o + 8 + 8 * t), off = u32(o + 12 + 8 * t);
      if (n > 20000 || off > b.length) { face.warnings.push(`Screen ${s + 1}: table ${t} is damaged and was skipped.`); continue; }
      for (let r = 0; r < n; r++) {
        const p = off + 16 * r, id = u32(p), ro = u32(p + 8), rs = u32(p + 12);
        if (p + 16 > b.length || ro >= b.length) continue;
        const d = b.subarray(ro, Math.min(b.length, ro + rs));
        const dv = new DataView(d.buffer, d.byteOffset, d.byteLength);
        try { record(into, screen, t, id, d, dv, b, ro); } catch (e) { face.warnings.push(`Record ${id.toString(16)}: ${e.message}`); }
      }
    }
    if (s) {
      screen.own = {};
      for (const k of T) { screen.own[k] = new Map([...face[k], ...into[k]]); for (const [id, v] of into[k]) if (!face[k].has(id)) face[k].set(id, v); }
    }
    face.screens.push(screen);
  }

  for (const s of face.screens) for (const e of s.elements) if (e.first) { const q = (s.own || face).slots.get(e.ref); if (q) q.first = e.first; }

  // preview picture, which also tells the screen size
  const po = u32(0x20);
  if (po && po + 12 < b.length) {
    const w = u16(po + 4), h = u16(po + 6), len = u32(po + 8);
    if (w && h && w <= 1000 && h <= 1000) {
      face.previewSize = [w, h];
      face.preview = () => ({ w, h, rgba: decodeStream(b.subarray(po + 12, Math.min(b.length, po + 12 + len)), w, h, b[po]) });
    }
  }
  face.device = deviceFor(...(face.previewSize || [212, 520]));
  const el = face.screens[0] && face.screens[0].elements.find((e) => e.kind === KIND.FILE);
  let main = el && face.fileIds.get(el.ref);
  if (!main || !/\.lua$/i.test(main)) main = [...face.files.keys()].find((n) => /(^|\/)main\.lua$/i.test(n)) || (main && /\.lua$/i.test(main) ? main : null);
  face.main = main || null;
  face.hasAod = face.screens.length > 1 && face.screens[1].elements.length > 0;
  return face;
}

function record(face, screen, t, id, d, dv, b, ro) {
  const u32 = (o) => (o + 4 <= d.length ? dv.getUint32(o, true) : 0);
  const u16 = (o) => (o + 2 <= d.length ? dv.getUint16(o, true) : 0);
  const i16 = (o) => (o + 2 <= d.length ? dv.getInt16(o, true) : 0);
  const i32 = (o) => (o + 4 <= d.length ? dv.getInt32(o, true) : 0);
  if (t === 0) {
    const ref = u32(0);
    screen.elements.push({ ref, kind: ref >>> 24, x: i16(4), y: i16(6), ...(ref >>> 24 === KIND.SLOT && u32(8) < 128 ? { first: u32(8) } : {}) });      // first: the choice a fresh face starts with
  } else if (t === 2) {
    // pictures can be a few bytes longer than their record says
    const w = u16(4), h = u16(6), len = u32(8), fmt = d[0];
    face.images.set(id, { w, h, bytes: len, get: () => decodeStream(b.subarray(ro + 12, Math.min(b.length, ro + 12 + Math.max(len, d.length - 12))), w, h, fmt) });
  } else if (t === 3) {
    const fmt = d[0], n = d[1], w = u16(4), h = u16(6);
    const table = n > 0 && u32(12 + 4 * n) === CMAGIC;
    const frames = [];
    let p = 12 + (table ? 4 * n : 0);
    const flat = Math.floor(Math.min(u32(8), d.length - 12) / Math.max(1, n));
    for (let i = 0; i < n; i++) {
      const len = table ? u32(12 + 4 * i) : flat, s = p;
      frames.push(() => decodeStream(d.subarray(s, s + len), w, h, fmt));
      p += len;
    }
    face.lists.set(id, { w, h, n, frames });
  } else if (t === 4) {
    face.anims.set(id, { list: u32(0), interval: Math.max(10, u16(6)), repeat: u16(8) });
  } else if (t === 5) {
    const size = u32(0) & 0xffffff, nl = d[3], name = utf8.decode(d.subarray(20, 20 + nl)).replace(/\\/g, "/").replace(/^\/+/, "");
    const start = ro + 20 + nl;
    face.files.set(name, b.subarray(start, Math.min(b.length, start + size)));
    face.fileIds.set(id, name);
  } else if (t === 6) {
    const a = u32(8), c = u32(12);
    if (d.length >= 16 && 16 + a + c <= d.length) face.names.set(id, [utf8.decode(d.subarray(16, 16 + a)), utf8.decode(d.subarray(16 + a, 16 + a + c))]);
  } else if (t === 7) {
    const type = d[3] >> 4, w = { type, src: hex2(d[0]) + hex2(d[1]), ref: u32(8) };
    if (type === 1) {
      w.digits = /^(09|0A|11|12|19|1A)1[12]$/.test(w.src) ? 1 : Math.max(1, d[2]);
      w.align = d[3] & 3; w.pad = (d[3] & 4) !== 0;                    // align: 0 right, 1 left, 2 centre
      w.spacing = d.length > 13 ? dv.getInt8(13) : 0;
      if (u32(16) >>> 24 === KIND.IMAGE) w.unit = u32(16);
      if (i16(14)) w.turn = i16(14) / 10;                              // degrees, around its own place
    } else if (type === 2) {
      if (u16(12) === 0x200) { w.values = []; for (let o = 16; o + 4 <= d.length; o += 4) w.values.push(i32(o)); }
    } else if (type === 3) {
      w.period = u16(6); w.min = i32(12) / 256; w.max = i32(16) / 256; w.px = i16(20); w.py = i16(22);
      w.from = i16(24); w.to = i16(26);
      if (!w.to) w.to = 3600;
    } else if (type === 4 && d.length >= 44 && u32(16) === 2 && u32(40) >>> 24 === KIND.IMAGE) {
      // the longer record of a turning picture: Xiaomi's own faces use it for hour and minute hands
      w.type = 3; w.ref = u32(40); w.period = 1000; w.min = i32(20) / 256; w.max = i32(24) / 256; w.px = i16(28); w.py = i16(30);
      w.from = i16(32); w.to = i16(34) || 3600;
    } else if (type === 4) {
      w.min = i32(20) / 256; w.max = i32(24) / 256; w.px = i16(28); w.py = i16(30);
      w.from = i16(32); w.sweep = i16(34); w.radius = u16(36); w.width = u16(38);
    }
    face.widgets.set(id, w);
  } else if (t === 8) {
    const n = Math.min(u16(0), 128), options = [];
    for (let i = 0; i < n; i++) options.push(u32(4 + 4 * i));
    face.slots.set(id, { options });
  } else if (t === 9) {
    const a = { name: u32(4) };
    // a group: its name (or zeros), how many parts, then their places; what comes after them is the group's size
    const n = d[40], ok = (z, tail) => { if (44 + n * z + tail !== d.length) return false; for (let i = 0; i < n; i++) if (![2, 3, 4, 7, 9].includes(d[44 + i * z + 7])) return false; return true; };
    const choice = n === 1 && d.length >= 56 && u32(52) >>> 24 === KIND.IMAGE;      // one choice of an editable place, with its picture for the editor
    const z = 44 + 8 * n, several = n > 1 && n < 17 && u32(36) >>> 24 === KIND.IMAGE && z + 4 <= d.length && d.length - z <= 12 && u32(z) >>> 24 === KIND.IMAGE;      // the same with several parts
    const [step, tail] = several ? [8, 0] : n > 0 && !choice && u32(4) >>> 24 !== KIND.NAME ? [[8, 0], [8, 4], [8, 8], [12, 4], [12, 8], [12, 0]].find(([z, t]) => ok(z, t)) || [0, 0] : [0, 0];
    if (step) {
      a.children = [];
      for (let i = 0; i < n; i++) { const q = 44 + step * i; a.children.push({ ref: u32(q + 4), kind: u32(q + 4) >>> 24, x: i16(q), y: i16(q + 2) }); }
      if (several) { a.choice = true; a.icon = u32(36); a.action = ((u32(40) & ~255) | 1) >>> 0; }
      if (tail) { a.h = u16(d.length - tail); a.w = u16(d.length - tail + 2); a.row = (d[43] & 0x40) !== 0; }
    } else {
      a.icon = [u32(36), u32(32)].find((x) => x >>> 24 === KIND.IMAGE) || 0;
      a.action = d.length >= 48 ? u32(40) : 0;
      a.content = [u32(48), u32(44)].find((x) => x >>> 24 === KIND.ACTION || x >>> 24 === KIND.IMAGE || x >>> 24 === KIND.WIDGET) || a.icon;
      if (choice) { a.x = i16(44); a.y = i16(46); }                      // its place inside the editable one
    }
    face.actions.set(id, a);
  }
}

const hex2 = (x) => x.toString(16).toUpperCase().padStart(2, "0");
