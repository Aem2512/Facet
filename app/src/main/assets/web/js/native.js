// Faces made of the band's own widgets: numbers, picture lists, pointers, arcs, animations
// and editable slots, drawn from their records.
import { KIND } from "./face.js";
import { toCanvas } from "./draw.js";
import { slide } from "./maker/deep.js";

export class NativeScreen {
  /** `part`: in a face with a script, only the parts that lie "under" or "over" what the script draws (their order in the file). */
  constructor(face, index, io, part) {
    // ids start again on every screen in some faces, so a screen looks in its own tables first
    this.face = Object.create(face, { tables: { value: null } }); const own = (face.screens[index] || {}).own;
    if (own) for (const k of Object.keys(own)) this.face[k] = own[k];
    this.io = io; this.index = index;
    const all = (face.screens[index] || { elements: [] }).elements, at = all.findIndex((e) => e.kind === KIND.FILE);
    this.elements = (part && at < 0 ? [] : part === "under" ? all.slice(0, at) : part === "over" ? all.slice(at + 1) : all).filter((e) => e.kind !== KIND.FILE);
    this.part = part;
    this.pics = new Map(); this.t0 = null; this.key = null; this.unknown = new Set();
  }
  img(id) {
    let c = this.pics.get(id);
    if (c === undefined) {
      const im = this.face.images.get(id);
      c = null;
      if (im && im.c) c = im.c;                                          // the maker's own pictures
      else if (im) try { c = toCanvas({ w: im.w, h: im.h, rgba: im.get() }); } catch (e) { this.io.log("warn", "A picture could not be read: " + e.message); }
      this.pics.set(id, c);
    }
    return c;
  }
  frame(id, i) {
    const k = id * 256 + i;
    let c = this.pics.get(k);
    if (c === undefined) {
      const l = this.face.lists.get(id);
      c = l && l.frames[i] ? (typeof l.frames[i] === "function" ? toCanvas({ w: l.w, h: l.h, rgba: l.frames[i]() }) : l.frames[i]) : null;
      this.pics.set(k, c);
    }
    return c;
  }
  value(src) {
    const v = this.io.source(src);
    if (v === undefined) { if (!this.unknown.has(src)) { this.unknown.add(src); this.io.log("warn", `Data source ${src} is not known; it shows 0.`); } return 0; }
    return v;
  }
  /** The option shown in an editable slot. */
  option(ref) {
    const s = this.face.slots.get(ref);
    if (!s || !s.options.length) return null;
    const i = Math.max(0, Math.min(s.options.length - 1, this.io.slot(ref)));
    return s.options[i];
  }
  /** The size of a part, as large as it can get. */
  size(ref) {
    const f = this.face, k = ref >>> 24, a = f.actions.get(ref), w = f.widgets.get(ref), l = f.lists.get(k === KIND.ANIM ? (f.anims.get(ref) || {}).list : w && w.ref), u = w && w.unit && f.images.get(w.unit);
    const p = k === KIND.IMAGE ? f.images.get(ref) : k === KIND.ACTION ? a : l;
    if (!p || !p.w) return [0, 0];
    return w && w.type === 1 ? [w.digits * p.w + (w.digits - 1) * w.spacing + (u ? u.w : 0), p.h] : [p.w, p.h];
  }
  /** A group that puts its parts side by side (or below each other) by itself: only its whole size is in the file. */
  row(a) {
    if (a.placed) return a.placed;
    const z = a.children.map((e) => this.size(e.ref)), sum = (i) => z.reduce((t, s) => t + s[i], 0), n = a.children.length;
    const down = Math.abs(sum(1) - a.h) < Math.abs(sum(0) - a.w) && a.w < sum(0) * 0.75, i = down ? 1 : 0, gap = n > 1 ? ((down ? a.h : a.w) - sum(i)) / (n - 1) : 0;
    let at = 0;
    return (a.placed = a.children.map((e, j) => { const p = Math.round(at); at += z[j][i] + gap; return { ...e, x: e.x + (down ? 0 : p), y: e.y + (down ? p : 0) }; }));
  }
  /** Flattens elements, slots and their groups into simple draw calls. */
  *walk(list, ox = 0, oy = 0, depth = 0, owner = null) {
    for (const e of list) {
      const [sx, sy] = slide(e.dz, this.tilt, this.power), x = ox + e.x + sx, y = oy + e.y + sy;          // only designs in the maker have a tilt here
      if (e.kind === KIND.SLOT) {
        const o = this.option(e.ref);
        if (o) yield* this.action(o, x, y, depth, e.ref);
      } else if (e.kind === KIND.ACTION) yield* this.action(e.ref, x, y, depth, owner);
      else yield { kind: e.kind, ref: e.ref, x, y, owner };
    }
  }
  *action(ref, x, y, depth, slot) {
    const a = this.face.actions.get(ref);
    if (!a || depth > 4) return;
    const before = { tap: ref, x, y, slot };
    if (a.children) { yield* this.walk(a.row ? this.row(a) : a.children, x, y, depth + 1, slot); if (a.choice) yield before; return; }
    const k = a.content >>> 24;
    x += a.x || 0; y += a.y || 0;
    if (k === KIND.ACTION) yield* this.action(a.content, x, y, depth + 1, slot);
    else if (k) yield { kind: k, ref: a.content, x, y, owner: slot };
    yield before;
  }
  /** With g = null it only tells whether the picture would change. */
  render(g, now, force) {
    if (this.t0 === null) this.t0 = now;
    const ops = [], key = [];
    for (const it of this.walk(this.elements)) {
      if (it.tap !== undefined) { ops.push(it); continue; }
      const op = this.prepare(it, now);
      if (op) { ops.push(op); key.push(op.k); }
    }
    if (this.tilt) key.push(this.tilt.map((v) => Math.round(v * 40)).join());
    const k = key.join("|");
    if (!g) return k !== this.key;
    if (!force && k === this.key) return null;
    this.key = k;
    const over = this.part === "over", { w, h } = this.face.device;
    g.setTransform(1, 0, 0, 1, 0, 0); g.globalAlpha = 1; if (!over) { g.fillStyle = "#000"; g.fillRect(0, 0, w, h); }
    let pics = 0, px = 0;
    this.taps = [];
    let box = null;
    const grow = (x, y, bw, bh) => { box = box ? [Math.min(box[0], x), Math.min(box[1], y), Math.max(box[2], x + bw), Math.max(box[3], y + bh)] : [x, y, x + bw, y + bh]; };
    const bg = this.face.screens[this.index].bg;
    if (!over && bg >>> 24 === KIND.IMAGE) { const c = this.img(bg); if (c) { g.drawImage(c, 0, 0); px += c.width * c.height; pics++; } }
    for (const o of ops) {
      if (o.tap !== undefined) { if (box) { this.taps.push({ ref: o.tap, slot: o.slot, box }); } box = null; continue; }
      const r = o.draw(g);
      if (o.owner) { if (r) grow(...r); } else box = null;
      pics += o.n || 1; px += o.px || 0;
    }
    return { pics, px, objects: ops.length };
  }
  prepare(it, now) {
    const { x, y } = it, f = this.face;
    if (it.kind === KIND.IMAGE) {
      const c = this.img(it.ref);
      return c && { k: "i", owner: it.owner, px: c.width * c.height, draw: (g) => { g.drawImage(c, x, y); return [x, y, c.width, c.height]; } };
    }
    if (it.kind === KIND.ANIM) {
      const a = f.anims.get(it.ref), l = a && f.lists.get(a.list);
      if (!l || !l.n) return null;
      const n = Math.floor((now - this.t0) / a.interval), done = a.repeat > 0 && n >= l.n * a.repeat;
      const i = done ? l.n - 1 : n % l.n;
      return { k: "a" + i, owner: it.owner, px: l.w * l.h, draw: (g) => { const c = this.frame(a.list, i); if (c) g.drawImage(c, x, y); return [x, y, l.w, l.h]; } };
    }
    if (it.kind !== KIND.WIDGET) return null;
    const w = f.widgets.get(it.ref);
    if (!w) return null;
    if (w.type === 1) {
      const l = f.lists.get(w.ref);
      if (!l) return null;
      const v = Math.round(this.value(w.src)), neg = v < 0;
      let s = String(Math.abs(v));
      if (s.length > w.digits) s = s.slice(-w.digits);
      if (w.pad) s = s.padStart(w.digits, "0");
      const idx = [...s].map(Number);
      if (neg && l.n > 10) idx.unshift(10);
      const unit = w.unit ? this.img(w.unit) : null;
      const step = l.w + w.spacing, tw = idx.length * step - w.spacing + (unit ? unit.width : 0);
      const turn = w.turn ? (w.turn * Math.PI) / 180 : 0;
      const sx = Math.round(w.align === 1 ? x : w.align === 0 ? x - tw : x - tw / 2);
      return { k: "n" + s + (neg ? "-" : ""), owner: it.owner, n: idx.length, px: tw * l.h, draw: (g) => {
        if (turn) { g.save(); g.translate(x, y); g.rotate(turn); g.translate(-x, -y); }
        idx.forEach((d, i) => { const c = this.frame(w.ref, Math.min(d, l.n - 1)); if (c) g.drawImage(c, sx + i * step, y); });
        if (unit) g.drawImage(unit, sx + idx.length * step - w.spacing, y);
        if (!turn) return [sx, y, tw, l.h];
        g.restore();
        const c = Math.cos(turn), n = Math.sin(turn), P = [[sx, y], [sx + tw, y], [sx, y + l.h], [sx + tw, y + l.h]].map(([a, b]) => [x + (a - x) * c - (b - y) * n, y + (a - x) * n + (b - y) * c]);
        const X = P.map((p) => p[0]), Y = P.map((p) => p[1]), x0 = Math.min(...X), y0 = Math.min(...Y);
        return [x0, y0, Math.max(...X) - x0, Math.max(...Y) - y0];
      } };
    }
    if (w.type === 2) {
      const l = f.lists.get(w.ref);
      if (!l) return null;
      const v = Math.floor(this.value(w.src));
      let i = v;
      if (w.values && w.values.length) { i = 0; for (let k = 0; k < w.values.length; k++) if (w.values[k] <= v) i = k; }
      i = Math.max(0, Math.min(l.n - 1, i));
      return { k: "l" + i, owner: it.owner, px: l.w * l.h, draw: (g) => { const c = this.frame(w.ref, i); if (c) g.drawImage(c, x, y); return [x, y, l.w, l.h]; } };
    }
    if (w.type === 3) {
      const c = this.img(w.ref);
      if (!c) return null;
      const span = w.max - w.min || 60, v = this.io.smooth(w.src, w.period, span);
      const t = Math.round(w.from + (((v === undefined ? this.value(w.src) : v) - w.min) / span) * (w.to - w.from));
      // hands without a place of their own turn around the middle of the screen
      const mid = x === 0 && y === 0 && c.width < f.device.w * 0.6;
      const cx = mid ? f.device.w / 2 : x + w.px, cy = mid ? f.device.h / 2 : y + w.py;
      return { k: "p" + t, owner: it.owner, px: c.width * c.height, draw: (g) => {
        g.save(); g.translate(cx, cy); g.rotate((t / 1800) * Math.PI); g.drawImage(c, -w.px, -w.py); g.restore();
        return [cx - w.px, cy - w.py, c.width, c.height];
      } };
    }
    if (w.type === 4) {
      const span = w.max - w.min || 100, v = Math.max(0, Math.min(1, (this.value(w.src) - w.min) / span));
      const c = this.img(w.ref), q = Math.round(v * 1000);
      return { k: "c" + q, owner: it.owner, px: (w.radius * 2) ** 2, draw: (g) => {
        const cx = x + w.px, cy = y + w.py, r = w.radius;
        if (q > 0) {
          const a0 = ((w.from / 10 - 90) * Math.PI) / 180, a1 = a0 + ((w.sweep / 10) * v * Math.PI) / 180;
          g.save(); g.beginPath(); g.lineWidth = w.width; g.lineCap = "butt";      // as on a real Band 11: straight ends, and the radius is the middle of the line
          let paint = "#fff";
          if (c) { const p = g.createPattern(c, "no-repeat"); p.setTransform(new DOMMatrix().translate(x, y)); paint = p; }
          g.strokeStyle = paint; g.arc(cx, cy, Math.max(1, r), a0, a1, w.sweep < 0); g.stroke(); g.restore();
        }
        const R = r + w.width / 2; return [cx - R, cy - R, 2 * R, 2 * R];
      } };
    }
    return null;
  }
  close() { this.pics.clear(); }
}
