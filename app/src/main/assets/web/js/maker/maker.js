// The face maker: a project, its editor on a canvas, and the finished .bin. The app shows the
// settings this file describes (settings() in parts.js) and sends changes back.
import { KIND, parseFace, deviceFor } from "../face.js";
import { NativeScreen } from "../native.js";
import { Fonts, canvas, crop, inked, rgb } from "./raster.js";
import { TYPES, SRC, OPEN, settings, setIcons, icons, make, modern, changed, activity, title, iconOf, onAod, canHollow } from "./parts.js";
import { packFace } from "./pack.js";
import { lighten, indexed } from "./light.js";
import { TEMPLATES } from "./templates.js";
import { DEEP, isDeep, deepen, slide, swing, script, nightRecords, packScript, UPDOWN } from "./deep.js";

export const BANDS = { band11: ["Band 11 / 10", 212, 520], band9: ["Band 9 / 8", 192, 490], pro: ["Band Pro", 336, 480] };
const FAR = "Below 0 is behind, above 0 is in front";
const SCALE = { ring: ["size", "thick"], bar: ["w", "h"], shape: ["w", "h", "corner"], image: ["w", "h", "corner"], film: ["w", "h"], tap: ["w", "h"], hand: ["len", "tail", "wid", "hub"], dial: ["dia", "size", "l1", "w1", "l2", "w2", "numIn"], spot: ["size", "thick"] };
const copy = (x) => JSON.parse(JSON.stringify(x));
const NEVER = ["bg", "spot", "tap"];                                     // can't be on the always-on screen
const edited = (e) => Object.keys(e.set || {}).length > 0;
/** "l", "r", "u", "d" or "3,-1": how far to move. */
const steps = (a) => ({ l: [-1, 0], r: [1, 0], u: [0, -1], d: [0, 1] })[a] || String(a || "").split(",").map((v) => Math.round(+v) || 0).concat(0, 0).slice(0, 2);
const uid = () => Math.random().toString(36).slice(2, 9);

/** Parts with canvases, as a face the band's renderer (native.js) can draw at once. */
function live(screens, dev) {
  const f = { screens: [], images: new Map(), lists: new Map(), anims: new Map(), names: new Map(), widgets: new Map(), slots: new Map(), actions: new Map(), device: dev };
  let n = 1; const id = (k) => ((k << 24) | n++) >>> 0;
  const img = (c) => { const i = id(KIND.IMAGE); f.images.set(i, { w: c.width, h: c.height, c }); return i; };
  const list = (l) => { const i = id(KIND.LIST); f.lists.set(i, { w: l[0].width, h: l[0].height, n: l.length, frames: l }); return i; };
  const put = (w) => { const i = id(KIND.WIDGET); f.widgets.set(i, w); return i; };
  const one = (p) => {
    switch (p.t) {
      case "img": return img(p.c);
      case "anim": { const i = id(KIND.ANIM); f.anims.set(i, { list: list(p.frames), interval: p.ms, repeat: p.repeat || 0 }); return i; }
      case "num": return put({ type: 1, src: p.src, ref: list(p.frames), digits: p.digits, align: p.align, pad: p.pad, spacing: p.gap || 0, unit: p.unit ? img(p.unit) : undefined });
      case "list": return put({ type: 2, src: p.src, ref: list(p.frames), values: p.values });
      case "hand": return put({ type: 3, src: p.src, ref: img(p.c), period: p.ms, min: p.min || 0, max: p.max, px: p.px, py: p.py, from: p.from || 0, to: p.to });
      case "arc": return put({ type: 4, src: p.src, ref: img(p.c), min: p.min, max: p.max, px: p.px, py: p.py, from: p.from, sweep: p.sweep, radius: p.r, width: p.w });
      case "slot": {
        const i = id(KIND.SLOT), options = p.options.map((q) => {
          const g = id(KIND.ACTION), a = id(KIND.ACTION), nm = id(KIND.NAME);
          f.actions.set(g, { name: 0, children: q.parts.map((k) => { const ref = one(k); return { ref, kind: ref >>> 24, x: k.x, y: k.y }; }) });
          f.names.set(nm, [q.name, q.name]); f.actions.set(a, { name: nm, icon: 0, action: q.code, content: g }); return a;
        });
        f.slots.set(i, { options }); return i;
      }
    }
    return 0;
  };
  for (const s of screens) f.screens.push({ bg: 0, elements: s.map((p) => { const ref = one(p); return { ref, kind: ref >>> 24, x: p.x, y: p.y, dz: p.dz }; }) });
  return f;
}

export class Maker {
  constructor({ post, sim, el, base }) {
    this.post = post; this.sim = sim; this.el = el; this.g = el.getContext("2d");
    this.fonts = new Fonts(base + "fonts/"); this.base = base; this.assets = new Map(); this.cache = new Map();
    this.P = null; this.state = "wake"; this.sel = null; this.zoom = 1; this.pan = [0, 0]; this.ins = { t: 0, b: 0 }; this.fingers = new Map(); this.guides = []; this.active = false; this.q = 4; this.ghost = false;
    this.boot = (async () => { setIcons(await (await fetch(base + "js/maker/icons.json")).json()); await this.fonts.builtin(); await this.fonts.load("google"); if (this.ownFonts) this.fonts.own(this.ownFonts); })();
    this.touch();
  }

  // ------------------------------------------------------------------ the project
  get W() { return BANDS[this.P.dev][1]; }
  get H() { return BANDS[this.P.dev][2]; }
  static blank(dev = "band11") {
    return { v: 1, id: uid() + uid(), face: "16764" + String(Math.floor(Math.random() * 1e5)).padStart(5, "0"), name: "My Face", dev: BANDS[dev] ? dev : "band11", wake: [], aod: { own: true, follow: true, look: "hollow", line: 2, color: null, els: [], gone: [] }, deep: { ...DEEP } };
  }
  setFonts(l) { this.ownFonts = l; this.fonts.own(l); this.refresh(); }
  /** draft: the design comes with changes that weren't saved yet. */
  async open(json, draft) {
    await this.boot;
    const P = typeof json === "string" ? JSON.parse(json) : json, B = Maker.blank();
    this.P = { ...B, ...P, aod: { ...B.aod, ...P.aod }, deep: { ...B.deep, ...P.deep } };
    for (const e of this.P.wake) modern(e); for (const e of this.P.aod.els) if (e.link) modern(e.set, this.P.wake.find((w) => w.id === e.link)); else modern(e);
    for (const l of [this.P.wake, this.P.aod.els]) for (const e of l) if (TYPES[e.type]) for (const k in TYPES[e.type].d) if (e[k] === undefined) e[k] = copy(TYPES[e.type].d[k]);
    this.P.wake = this.P.wake.filter((e) => TYPES[e.type]);
    this.hist = []; this.next = []; this.sel = null; this.gid = null; this.state = "wake"; this.zoom = 1; this.pan = [0, 0]; this.cache.clear(); this.active = true; this.el.classList.add("on");
    this.sync(); this.clean = draft ? null : JSON.stringify(this.P); this.edited = !!draft; await this.need(); this.refresh(); this.tell(true);
  }
  close() { if (!this.P) return; clearTimeout(this.saver); clearTimeout(this.teller); this.active = false; this.el.classList.remove("on"); this.P = null; this.cache.clear(); }

  /** Keeps the always-on screen in step: new parts of the wake screen appear there too. */
  sync() {
    const { wake, aod } = this.P, have = new Set(aod.els.filter((e) => e.link).map((e) => e.link)), ids = new Set(wake.map((e) => e.id));
    aod.els = aod.els.filter((e) => !e.link || ids.has(e.link)); aod.gone = aod.gone.filter((i) => ids.has(i));
    if (!aod.follow) return;
    wake.forEach((w, i) => {
      if (have.has(w.id) || aod.gone.includes(w.id) || !onAod(w)) return;
      this.link(i);
    });
  }
  /** Puts wake part number i on the always-on screen, above what it is above on wake. */
  link(i) {
    const { wake, aod } = this.P; let at = 0; for (let k = i - 1; k >= 0; k--) { const j = aod.els.findIndex((e) => e.link === wake[k].id); if (j >= 0) { at = j + 1; break; } }
    const e = { id: uid(), link: wake[i].id, set: {} }; aod.els.splice(at, 0, e); aod.gone = aod.gone.filter((k) => k !== e.link); return e;
  }
  /** Whether wake parts show on the always-on screen too. A copy with changes of its own is only hidden, so they aren't lost. */
  onNight(ids, on) {
    const { wake, aod } = this.P;
    for (const id of ids) {
      const i = wake.findIndex((w) => w.id === id), e = aod.els.find((k) => k.link === id); if (i < 0 || NEVER.includes(wake[i].type)) continue;
      if (on) { if (e) e.hidden = false; else this.link(i); } else if (e && edited(e)) e.hidden = true; else { if (e) aod.els.splice(aod.els.indexOf(e), 1); if (!aod.gone.includes(id)) aod.gone.push(id); }
    }
  }
  /** The parts of a selection in wake, with their always-on copies: [part, copy]. */
  pairs(e) { return (e.type === "group" ? e.els : [e]).filter((w) => !NEVER.includes(w.type)).map((w) => [w, this.P.aod.els.find((k) => k.link === w.id)]); }
  /** How a wake part looks on the always-on screen before any changes of its own. */
  base4(w) {
    const { line: ln, color } = this.P.aod, look = w.nl && w.nl !== "auto" ? w.nl : this.P.aod.look, o = { fx: "none", deep: 0, solid: 0, cast: 0 };
    if (w.type === "shape" && w.look === "fill" && !w.grad && /^#0{3,6}$/.test(w.c1)) return o;                  // hides what is behind it: stays as it is
    const texty = ["time", "date", "ampm", "text", "value"].includes(w.type);
    // thin strokes have no inside: small texts stay filled, but quieter
    if (look === "hollow" && texty && w.size < 28) { o.look = "fill"; o.glow = 0; o.op = Math.round((w.op ?? 100) * 0.62); } else if (look === "hollow" && canHollow(w.type)) { o.look = "hollow"; o.inside = 0; o.glow = 0; o.lineC = null; const s = texty ? w.size : 99; o.line = Math.max(0.8, Math.min(ln, Math.round((s / 26) * 10) / 10)); if (w.type === "ring" || w.type === "bar") o.track = 0; }
    if (look === "dim") { o.op = Math.round((w.op ?? 100) * 0.55); o.glow = 0; }
    if (color) { o.c1 = color; o.grad = null; if ("cm" in w) o.cm = null; if ("unitC" in w) o.unitC = null; if (w.type === "weather") o.tint = true; }
    return o;
  }
  /** The elements of a screen as they are drawn. */
  all(state = this.state) {
    if (state === "wake") return this.P.wake;
    return this.P.aod.els.map((e) => { if (!e.link) return e; const w = this.P.wake.find((k) => k.id === e.link); return w && { ...w, ...this.base4(w), ...e.set, name: w.name, g: w.g, id: e.id, link: w.id, hidden: !!e.hidden, lock: !!e.lock, set: e.set }; }).filter(Boolean);
  }
  find(id = this.sel) { return String(id).startsWith("g:") ? this.group(id) : this.all().find((e) => e.id === id) || null; }

  // ------------------------------------------------------------------ groups: parts with the same g move and resize together
  /** The groups of a screen: "g:…" and its parts. One part alone is no group. */
  groups(state = this.state) {
    const m = new Map(); for (const e of this.all(state)) if (e.g) (m.get("g:" + e.g) || m.set("g:" + e.g, []).get("g:" + e.g)).push(e);
    for (const [k, l] of m) if (l.length < 2) m.delete(k); return m;
  }
  /** A group as if it were one element, placed at its middle. */
  group(id) {
    const els = this.groups().get(id); if (!els) return null;
    const b = this.cur && this.cur.boxes.get(id); return { id, type: "group", x: b ? b.cx : this.W / 2, y: b ? b.cy : this.H / 2, lock: els.some((e) => e.lock), hidden: els.every((e) => e.hidden), els };
  }
  groupName(id) { const n = (this.P.gn || {})[String(id).slice(2)], l = this.groups().get(id); return n || `Group of ${l ? l.length : 0}`; }
  groupOf(id) { const e = this.all().find((k) => k.id === id); return e && e.g && this.groups().has("g:" + e.g) ? "g:" + e.g : null; }
  /** Puts exactly these parts into a group; fewer than two end it. Returns its id. */
  bundle(ids, id) {
    const g = id ? id.slice(2) : uid(), own = this.state === "wake" ? this.P.wake : this.P.aod.els, real = (e) => (e.link ? this.P.wake.find((w) => w.id === e.link) : e);
    for (const e of own) { const r = real(e); if (!r) continue; if (ids.includes(e.id)) r.g = g; else if (r.g === g) delete r.g; }
    if (ids.length < 2) for (const l of [this.P.wake, this.P.aod.els]) for (const e of l) if (e.g === g) delete e.g;
    return "g:" + g;
  }

  // ------------------------------------------------------------------ pictures, fonts
  env(aod, q) {
    return { W: this.W, H: this.H, aod, q, full: !!this.full, script: !aod && isDeep(this.P), raw: aod && isDeep(this.P), fonts: this.fonts, asset: (i) => { const a = i && this.assets.get(i); return a && a.c ? a.c : null; }, sample: (s) => { const v = this.sim.source(s); return v === undefined ? 0 : v; } };
  }
  loadAsset(i) {
    if (!i) return Promise.resolve();
    if (!this.assets.has(i)) {
      const a = { c: null }; this.assets.set(i, a);
      a.p = (async () => {
        const [file, n] = i.split("#"), m = n === undefined ? await createImageBitmap(await (await fetch(this.base + "maker/" + file)).blob()) : (await (await this.gif(file)).decode({ frameIndex: +n })).image, mw = m.width || m.displayWidth, mh = m.height || m.displayHeight, k = Math.min(1, n === undefined ? 1100 / Math.max(mw, mh) : Math.max(212 / mw, 520 / mh)), c = canvas(Math.round(mw * k), Math.round(mh * k)), g = c.getContext("2d", { willReadFrequently: true });
        g.imageSmoothingQuality = "high"; g.drawImage(m, 0, 0, c.width, c.height); m.close(); a.c = c;
      })().catch(() => { a.bad = true; }).then(() => { this.fonts.v++; });
    }
    return this.assets.get(i).p;
  }
  /** A GIF opened for its single pictures. */
  gif(file) {
    this.gifs = this.gifs || new Map();
    if (!this.gifs.has(file)) this.gifs.set(file, (async () => {
      if (typeof ImageDecoder === "undefined") throw new Error("This phone's WebView can't open GIFs. Pick single pictures instead.");
      const b = await (await fetch(this.base + "maker/" + file)).arrayBuffer(), d = new ImageDecoder({ data: b, type: file.endsWith(".webp") ? "image/webp" : "image/gif" }); await d.tracks.ready; await d.completed; return d;
    })());
    return this.gifs.get(file);
  }
  /** The pictures of an animation. A GIF gives its own, or up to 72 at even steps when it is long or uneven. */
  async spread(l) {
    if (l.length !== 1 || !/\.(gif|webp)$/.test(l[0])) return { assets: l };
    const d = await this.gif(l[0]), n = d.tracks.selectedTrack.frameCount; if (n < 2) return { assets: l };
    const ends = []; let T = 0, min = Infinity;
    for (let i = 0; i < n; i++) { let ms = 100; if (i < 400) { const f = (await d.decode({ frameIndex: i })).image; ms = (f.duration || 0) / 1000; f.close(); if (ms <= 10) ms = 100; } else ms = T / i; if (ms < min) min = ms; ends.push((T += ms)); }
    const k = Math.max(2, Math.min(72, Math.round(T / Math.max(min, 1000 / 15)))), ms = T / k; let i = 0;
    return { assets: Array.from({ length: k }, (_, j) => { while (i < n - 1 && ends[i] <= (j + 0.5) * ms) i++; return `${l[0]}#${i}`; }), ms: Math.max(16, Math.round(ms)) };
  }
  /** Everything the project uses, loaded. */
  need() {
    const l = [];
    for (const s of ["wake", "aod"]) for (const e of this.all(s)) { if (e.font) l.push(this.fonts.load(e.font).catch((x) => this.post({ type: "mkerror", msg: x.message }))); l.push(this.loadAsset(e.asset)); for (const i of e.assets || []) l.push(this.loadAsset(i)); }
    return Promise.all(l);
  }

  // ------------------------------------------------------------------ drawing
  draw1(e, aod, q) {
    const { x, y, id, name, hidden, lock, link, set, g, nl, deep, solid, solidC, cast, ...look } = e, sc = isDeep(this.P) ? 1 : 0, now = SRC[e.src] ? this.sim.source(SRC[e.src].src) : 0, val = e.type === "value" ? String(now).length : e.type === "ring" ? (this.full ? "all" : now)
      : e.type === "spot" ? (this.full ? "all" : (e.opts || []).map((o) => { const k = OPEN.find((x) => x.id === o); return k ? [k.arc, k.val].map((a) => (SRC[a] ? this.sim.source(SRC[a].src) : "")).join() : ""; }).join()) : 0, k = `${id}${aod ? "a" : "w"}`, key = `${q}|${sc}|${this.fonts.v}|${this.P.dev}|${val}|${JSON.stringify(look)}`;
    let c = this.cache.get(k);
    if (!c || c.key !== key) {
      let r = null, bad = null; try { r = TYPES[e.type].make(e, this.env(aod, q)); } catch (x) { console.error(x); bad = x; }
      c = { key, r, bad }; this.cache.set(k, c);
    }
    return c.r;
  }
  /** One screen as parts at their places. */
  compile(state, q = this.q) {
    const out = [], boxes = new Map(), aod = state === "aod";
    for (const e of this.all(state)) {
      if (e.hidden) continue;
      const r = this.draw1(e, aod, q);
      if (!r) continue;
      const cx = r.fixed ? this.W / 2 : Math.round(e.x), cy = r.fixed ? this.H / 2 : Math.round(e.y);
      const far = !aod && e.type === "bg" && e.deep ? this.wider(r.parts, e.deep) : r.parts;
      for (const p of aod ? far : deepen(e, far, this.P.deep.power)) out.push({ ...p, x: Math.round(p.x + cx), y: Math.round(p.y + cy), of: e.id });
      boxes.set(e.id, { x: r.box[0] + cx, y: r.box[1] + cy, w: r.box[2] - r.box[0], h: r.box[3] - r.box[1], cx, cy, ghost: r.ghost, area: r.area, fixed: r.fixed });
    }
    for (const [id, l] of this.groups(state)) {
      const k = l.map((e) => boxes.get(e.id)).filter((b) => b && !b.fixed); if (!k.length) continue;
      const x = Math.min(...k.map((b) => b.x)), y = Math.min(...k.map((b) => b.y)), w = Math.max(...k.map((b) => b.x + b.w)) - x, h = Math.max(...k.map((b) => b.y + b.h)) - y;
      boxes.set(id, { x, y, w, h, cx: x + w / 2, cy: y + h / 2, of: l.map((e) => e.id) });
    }
    return { parts: out, boxes };
  }
  /** A background that moves needs more picture than the screen shows. */
  wider(parts, deep) {
    const m = Math.ceil((this.P.deep.power * Math.abs(deep)) / 100) + 1, k = `${m}`;
    return parts.map((p) => { if (!p.c.wide || p.c.wide.k !== k) { const c = canvas(this.W + 2 * m, this.H + 2 * m), g = c.getContext("2d", { willReadFrequently: true }); g.imageSmoothingQuality = "high"; g.drawImage(p.c, 0, 0, c.width, c.height); p.c.wide = { k, c }; } return { ...p, c: p.c.wide.c, x: p.x - m, y: p.y - m }; });
  }
  /** Shows the depth for a moment without tilting the phone; the phone's own tilt counts too. */
  sway(ms = 2600) { this.swayTo = performance.now() + ms; this.swayMs = ms; }
  /** The phone's own movement, taken the way the finished face takes the band's. */
  feel(a) {
    const g = Math.hypot(a.x || 0, a.y || 0, a.z || 0); if (g < 0.001) return; const x = a.x / g, y = a.y / g, t = performance.now(), dt = Math.min(200, t - (this.felt || t)); this.felt = t; if (!this.level) this.level = [x, y];
    const kr = 1 - Math.exp(-dt / 2600), kt = 1 - Math.exp(-dt / 80), L = this.level, T = this.tilt || [0, 0], lim = (v) => Math.max(-1, Math.min(1, v)); L[0] += (x - L[0]) * kr; L[1] += (y - L[1]) * kr; this.lean(T[0] + (lim(1.9 * (x - L[0])) - T[0]) * kt, T[1] + (lim(-1.9 * (y - L[1])) - T[1]) * kt);
  }
  lean(x, y) { this.tilt = [Math.max(-1, Math.min(1, x)), Math.max(-1, Math.min(1, y))]; }
  /** The tilt parts are drawn with, or null when nothing has depth. */
  leaning(t) {
    if (this.state !== "wake" || !isDeep(this.P)) return null;
    const left = (this.swayTo || 0) - t, a = this.fingers.size ? [0, 0] : this.tilt || [0, 0]; if (left <= 0) return a;
    const s = 1 - left / this.swayMs, w = Math.sin(Math.PI * s) ** 0.6; return [Math.max(-1, Math.min(1, a[0] + w * Math.sin(s * 4 * Math.PI))), Math.max(-1, Math.min(1, a[1] + w * 0.7 * Math.sin(s * 2 * Math.PI)))];
  }
  io(now) { const s = now ? Object.create(this.sim, { now: { value: () => now } }) : this.sim; return { log: () => {}, source: (k) => s.source(k), smooth: (a, b, c) => s.smooth(a, b, c), slot: () => 0 }; }
  screen(state, q, now) {
    const c = this.compile(state, q), f = live([c.parts], deviceFor(this.W, this.H)), n = new NativeScreen(f, 0, this.io(now));
    return { ...c, face: f, n };
  }
  /** Rebuilds what is on the canvas. fast: rougher edges while a finger or a slider moves. */
  refresh(fast) {
    if (!this.P) return;
    this.q = fast ? 2 : 4; this.cur = this.screen(this.state, this.q); this.shot = this.shot || canvas(1, 1);
    if (this.shot.width !== this.W || this.shot.height !== this.H) { this.shot.width = this.W; this.shot.height = this.H; }
    this.back = this.state === "aod" && this.ghost ? this.still("wake") : null;
    this.force = true; this.dirty = true;
    clearTimeout(this.fine); if (fast) this.fine = setTimeout(() => this.refresh(), 220);
  }
  /** A picture of one screen, at 10:09 unless told otherwise. */
  still(state, now) {
    const t = new Date(this.sim.now()); t.setHours(10, 9, 36, 0);
    const c = canvas(this.W, this.H), s = this.screen(state, 4, now || +t); s.n.render(c.getContext("2d", { willReadFrequently: true }), 0, true); return c;
  }
  frame(t) {
    if (!this.active || !this.P || !this.cur) return;
    const g = this.shot.getContext("2d", { willReadFrequently: true });
    this.cur.n.tilt = this.leaning(t); this.cur.n.power = this.P.deep.power;
    if (this.cur.n.render(g, t, this.force)) this.dirty = true;
    this.force = false;
    if (this.dirty) { this.dirty = false; this.paint(); }
  }
  fit() {
    const r = this.el.getBoundingClientRect(), t = this.ins.t + 14, h = Math.max(80, r.height - t - this.ins.b - 14), k = Math.min(h / this.H, (r.width - 48) / this.W) * this.zoom;
    return { k, x: r.width / 2 - (this.W * k) / 2 + this.pan[0], y: t + h / 2 - (this.H * k) / 2 + this.pan[1], w: r.width, h: r.height };
  }
  paint() {
    const d = Math.min(3, window.devicePixelRatio || 1), v = this.fit(), g = this.g, c = this.el;
    if (c.width !== Math.round(v.w * d) || c.height !== Math.round(v.h * d)) { c.width = Math.round(v.w * d); c.height = Math.round(v.h * d); }
    g.setTransform(d, 0, 0, d, 0, 0); g.clearRect(0, 0, v.w, v.h);
    const dark = document.documentElement.dataset.theme !== "light", r = this.P.dev === "pro" ? 48 : this.W / 2, box = () => { g.beginPath(); g.roundRect(v.x, v.y, this.W * v.k, this.H * v.k, r * v.k); };
    g.imageSmoothingEnabled = v.k * d < 5; g.imageSmoothingQuality = "high";
    g.save(); g.shadowColor = dark ? "rgba(0,0,0,.6)" : "rgba(0,0,0,.28)"; g.shadowBlur = 30; g.shadowOffsetY = 10; g.fillStyle = "#000"; box(); g.fill(); g.restore();
    g.save(); box(); g.clip(); if (this.back) { g.globalAlpha = 0.28; g.drawImage(this.back, v.x, v.y, this.W * v.k, this.H * v.k); g.globalAlpha = 1; g.globalCompositeOperation = "lighter"; } g.drawImage(this.shot, v.x, v.y, this.W * v.k, this.H * v.k); g.restore();
    g.strokeStyle = dark ? "rgba(255,255,255,.16)" : "rgba(0,0,0,.2)"; g.lineWidth = 1; box(); g.stroke();
    const S = (b) => [v.x + b.x * v.k, v.y + b.y * v.k, b.w * v.k, b.h * v.k];
    for (const [id, b] of this.cur.boxes) if ((b.area || b.ghost) && id !== this.sel) { const [x, y, w, h] = S(b); g.save(); g.globalAlpha = 0.5; if (b.ghost) g.drawImage(b.ghost, x + w / 2 - (b.ghost.width * v.k) / 2, y + h / 2 - (b.ghost.height * v.k) / 2, b.ghost.width * v.k, b.ghost.height * v.k); else { g.setLineDash([5, 4]); g.strokeStyle = "#7fb2ff"; g.beginPath(); g.roundRect(x, y, w, h, 8); g.stroke(); } g.restore(); }
    for (const q of this.guides) { g.strokeStyle = "#ff3b7f"; g.lineWidth = 1; g.beginPath(); if (q[0] === "x") { g.moveTo(v.x + q[1] * v.k, v.y); g.lineTo(v.x + q[1] * v.k, v.y + this.H * v.k); } else { g.moveTo(v.x, v.y + q[1] * v.k); g.lineTo(v.x + this.W * v.k, v.y + q[1] * v.k); } g.stroke(); }
    const b = this.sel && this.cur.boxes.get(this.sel);
    if (b && !b.fixed) {
      const [x, y, w, h] = S(b), e = this.find();
      if (b.of) { g.strokeStyle = "rgba(47,141,255,.55)"; g.lineWidth = 1; g.setLineDash([3, 3]); for (const id of b.of) { const k = this.cur.boxes.get(id); if (k) { const r = S(k); g.beginPath(); g.roundRect(r[0] - 2, r[1] - 2, r[2] + 4, r[3] + 4, 5); g.stroke(); } } }
      g.strokeStyle = "#2f8dff"; g.lineWidth = 1.5; g.setLineDash(e.lock ? [4, 4] : []); g.beginPath(); g.roundRect(x - 5, y - 5, w + 10, h + 10, 7); g.stroke(); g.setLineDash([]);
      if (!e.lock) { const dot = (a, o) => { g.beginPath(); g.arc(a, o, 7, 0, 7); g.fillStyle = "#fff"; g.shadowColor = "rgba(0,0,0,.4)"; g.shadowBlur = 5; g.fill(); g.shadowBlur = 0; g.lineWidth = 2.5; g.stroke(); }; dot(x + w + 5, y + h + 5); if (this.turns(e)) dot(x + w / 2, y - 27); }
    }
  }
  turns(e) { return e.type !== "group" && "rot" in TYPES[e.type].d && !["value", "dial", "spot"].includes(e.type); }

  // ------------------------------------------------------------------ fingers
  touch() {
    const c = this.el, at = (e) => { const r = c.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; };
    const boxOf = (id) => { const b = this.cur && this.cur.boxes.get(id), v = this.fit(); return b && { x: v.x + b.x * v.k, y: v.y + b.y * v.k, w: b.w * v.k, h: b.h * v.k, cx: v.x + b.cx * v.k, cy: v.y + b.cy * v.k, fixed: b.fixed }; };
    c.addEventListener("pointerdown", (ev) => {
      if (!this.P) return;
      try { c.setPointerCapture(ev.pointerId); } catch { /* a test's own finger */ }
      const [x, y] = at(ev); this.fingers.set(ev.pointerId, { x, y });
      const e = this.find(), b = e && boxOf(e.id);
      if (this.fingers.size === 2) {
        const [p, q] = [...this.fingers.values()]; this.dist = Math.hypot(p.x - q.x, p.y - q.y); this.ang = Math.atan2(q.y - p.y, q.x - p.x); this.mid = [(p.x + q.x) / 2, (p.y + q.y) / 2];
        this.mode = e && !e.lock && b && !b.fixed ? "pinch" : "zoom"; this.from = { e: e && copy(e), zoom: this.zoom, pan: [...this.pan] }; if (this.mode === "pinch") this.commit("pinch" + e.id); return;
      }
      this.start = [x, y]; this.moved = false; this.mode = "tap"; this.guides = [];
      if (e && !e.lock && b && !b.fixed) {
        if (Math.hypot(x - b.x - b.w - 5, y - b.y - b.h - 5) < 24) this.mode = "size"; else if (this.turns(e) && Math.hypot(x - b.x - b.w / 2, y - b.y + 27) < 24) this.mode = "turn"; else if (x > b.x - 12 && x < b.x + b.w + 12 && y > b.y - 12 && y < b.y + b.h + 12) this.mode = "move";
        this.from = { e: copy(e), b };
      }
    });
    c.addEventListener("pointermove", (ev) => {
      const f = this.fingers.get(ev.pointerId); if (!f || !this.P) return;
      [f.x, f.y] = at(ev); const v = this.fit();
      if (this.fingers.size === 2) {
        const [p, q] = [...this.fingers.values()], k = Math.hypot(p.x - q.x, p.y - q.y) / Math.max(20, this.dist), a = ((Math.atan2(q.y - p.y, q.x - p.x) - this.ang) * 180) / Math.PI;
        if (this.mode === "zoom") { this.zoom = Math.max(1, Math.min(8, this.from.zoom * k)); const m = [(p.x + q.x) / 2, (p.y + q.y) / 2]; this.pan = this.zoom === 1 ? [0, 0] : [this.from.pan[0] * (this.zoom / this.from.zoom) + m[0] - this.mid[0], this.from.pan[1] * (this.zoom / this.from.zoom) + m[1] - this.mid[1]]; this.dirty = true; } else if (this.mode === "pinch") this.scale(this.from.e, k, a);
        return;
      }
      const dx = f.x - this.start[0], dy = f.y - this.start[1];
      if (!this.moved && Math.hypot(dx, dy) < 7) return;
      if (!this.moved) { this.moved = true; if (this.mode === "tap") { this.mode = "pan"; this.from = { pan: [...this.pan] }; } if (["move", "size", "turn"].includes(this.mode)) this.commit(this.mode + this.sel); }
      if (this.mode === "pan") { if (this.zoom > 1) { this.pan = [this.from.pan[0] + dx, this.from.pan[1] + dy]; this.dirty = true; } return; }
      const { e, b } = this.from;
      if (this.mode === "move") this.move(e, dx / v.k, dy / v.k);
      else if (this.mode === "size") this.scale(e, Math.max(0.05, Math.hypot(f.x - b.cx, f.y - b.cy) / Math.max(12, Math.hypot(this.start[0] - b.cx, this.start[1] - b.cy))), 0);
      else if (this.mode === "turn") { let a = (Math.atan2(f.x - b.cx, b.cy - f.y) * 180) / Math.PI - (Math.atan2(this.start[0] - b.cx, b.cy - this.start[1]) * 180) / Math.PI; this.scale(e, 1, a); }
    });
    const up = (ev) => {
      if (!this.fingers.delete(ev.pointerId) || !this.P) return;
      if (this.fingers.size) { this.mode = "none"; return; }
      this.guides = [];
      if (!this.moved && ["tap", "pan", "move", "size", "turn"].includes(this.mode)) { const h = this.reach(this.start, this.sel); if (h && h === this.sel) this.post({ type: "mkfocus" }); this.pick(h); } else this.refresh();
      this.mode = "none"; this.tell(true); this.save();
    };
    c.addEventListener("pointerup", up); c.addEventListener("pointercancel", up);
  }
  /** What a finger takes: the whole group first, then, with the group chosen, its single parts. */
  reach(p, after) {
    const h = this.hit(p, after), g = h && this.groupOf(h); if (!g) return h;
    if (this.sel === g) return after ? h : g; return this.sel && this.groupOf(this.sel) === g ? h : g;
  }
  /** The element under a finger; a second tap at the same place reaches the one below. */
  hit([x, y], after) {
    const v = this.fit(), X = (x - v.x) / v.k, Y = (y - v.y) / v.k, s = 8 / v.k, l = this.all().filter((e) => { const b = this.cur.boxes.get(e.id); return b && !b.fixed && X > b.x - s && X < b.x + b.w + s && Y > b.y - s && Y < b.y + b.h + s; }).reverse();
    if (!l.length) return null;
    const big = (e) => { const b = this.cur.boxes.get(e.id); return b.w * b.h; }, best = [...l].sort((a, b) => (big(a) > 4 * big(b) ? 1 : big(b) > 4 * big(a) ? -1 : 0));
    const i = after ? best.findIndex((e) => e.id === after) : -1; return best[(i + 1) % best.length].id;
  }
  move(e, dx, dy) {
    const b = this.from.b && this.cur.boxes.get(e.id), v = this.fit(); if (!b) return;
    let x = e.x + dx, y = e.y + dy; const near = 5 / v.k, w = b.w, h = b.h, ox = b.x - b.cx, oy = b.y - b.cy, mine = (o, n) => [o, o + n / 2, o + n, 0], tx = [this.W / 2, 0, this.W], ty = [this.H / 2, 0, this.H, this.W / 2, this.H - this.W / 2];
    const own = new Set(b.of || []); for (const [id, k] of this.cur.boxes) if (id !== e.id && !k.fixed && !own.has(id) && !(k.of && k.of.includes(e.id))) { tx.push(k.cx, k.x, k.x + k.w); ty.push(k.cy, k.y, k.y + k.h); }
    const snap = (p, off, n, l) => { let r = null; for (const m of mine(off, n)) for (const t of l) { const d = t - (p + m); if (Math.abs(d) < near && (!r || Math.abs(d) < Math.abs(r[0]) - 0.01)) r = [d, t]; } return r; };
    const sx = snap(x, ox, w, tx), sy = snap(y, oy, h, ty), g = [];
    if (sx) { x += sx[0]; g.push(["x", sx[1]]); } if (sy) { y += sy[0]; g.push(["y", sy[1]]); }
    if (g.some((q) => !this.guides.some((o) => o[0] === q[0] && o[1] === q[1]))) this.post({ type: "vibrate", kind: "tick" });
    this.guides = g; this.put(e.id, { x: Math.round(x), y: Math.round(y) }, true);
  }
  scale(e, k, turn) {
    if (e.type === "group") {
      const all = {}; for (const m of e.els) if (!TYPES[m.type]) continue; else { const o = this.sized(m, k); o.x = Math.round(e.x + (m.x - e.x) * k); o.y = Math.round(e.y + (m.y - e.y) * k); if (m.bend) o.bend = Math.round(m.bend * k * 10) / 10; all[m.id] = o; }
      if (k !== 1) this.putAll(all, true); return;
    }
    const o = this.sized(e, k);
    if (turn && this.turns(e)) { let a = (e.rot || 0) + turn; a = ((((a + 180) % 360) + 360) % 360) - 180; const s = Math.round(a / 45) * 45; o.rot = Math.abs(a - s) < 4 ? (s === -180 ? 180 : s) : Math.round(a); }
    this.put(e.id, o, true);
  }
  sized(e, k) {
    const o = {}, keys = SCALE[e.type] || ("size" in TYPES[e.type].d ? ["size"] : []);
    if (k !== 1) for (const n of keys) if (typeof e[n] === "number") { const lim = { size: [6, 420], dia: [20, 420], len: [4, 300], w: [2, 336], h: [2, 560] }[n] || [0, 200]; o[n] = Math.max(lim[0], Math.min(lim[1], n === "thick" || n === "wid" || n === "w1" || n === "w2" ? Math.round(e[n] * k * 2) / 2 : Math.round(e[n] * k))); }
    return o;
  }

  // ------------------------------------------------------------------ changes
  commit(tag) {
    this.edited = true;
    const now = performance.now(); if (tag && tag === this.tag && now - this.tagAt < 900) { this.tagAt = now; return; }
    this.hist.push(JSON.stringify([this.P, this.state, this.sel])); if (this.hist.length > 100) this.hist.shift();
    this.next = []; this.tag = tag; this.tagAt = now;
  }
  step(from, to) { if (!from.length) return; to.push(JSON.stringify([this.P, this.state, this.sel])); [this.P, this.state, this.sel] = JSON.parse(from.pop()); this.tag = null; if (!this.find()) this.sel = null; this.need().then(() => { this.refresh(); this.tell(true); }); this.save(); }
  undo() { this.step(this.hist, this.next); }
  redo() { this.step(this.next, this.hist); }
  /** Changes an element of the current screen; a linked one only remembers what is different. */
  put(id, o, fast) {
    if (String(id).startsWith("g:")) { const g = this.group(id); if (!g) return; const dx = o.x === undefined ? 0 : o.x - Math.round(g.x), dy = o.y === undefined ? 0 : o.y - Math.round(g.y); if (dx || dy) this.putAll(Object.fromEntries(g.els.map((e) => [e.id, { x: Math.round(e.x) + dx, y: Math.round(e.y) + dy }])), fast); return; }
    const e = (this.state === "wake" ? this.P.wake : this.P.aod.els).find((k) => k.id === id); if (!e) return;
    if (e.link) Object.assign(e.set, o); else Object.assign(e, o);
    this.refresh(fast); this.tell();
  }
  putAll(all, fast) {
    for (const e of this.state === "wake" ? this.P.wake : this.P.aod.els) { const o = all[e.id]; if (o) Object.assign(e.link ? e.set : e, o); }
    this.refresh(fast); this.tell();
  }
  pick(id) { if (id === this.sel) return; this.gid = null; this.sel = id; this.dirty = true; this.tell(true); }
  show(state) { if (!this.P || state === this.state) return; const e = this.find(); this.state = state; this.sel = e && e.type === "group" ? (this.groups().has(e.id) ? e.id : null) : e ? (state === "aod" ? (this.P.aod.els.find((k) => k.link === e.id) || {}).id : e.link) || null : null; this.sync(); this.refresh(); this.tell(true); }

  set(k, v) {
    if (k.startsWith("face.")) return this.setFace(k.slice(5), v);
    // the list of parts that belong together, while it is open
    if (k === "@group") { this.commit("group"); const f = this.find(), was = f && f.type === "group" ? f.id : f && this.groupOf(f.id); this.gid = this.bundle([].concat(v || []), this.gid || was); if (f && f.type === "group" && !this.groups().has(f.id)) this.sel = null; this.refresh(); this.tell(true); this.save(); return; }
    const e = this.find(); if (!e) return;
    if (k === "name") { this.commit("name" + e.id); const t = String(v || "").trim().slice(0, 40); if (e.type === "group") { this.P.gn = this.P.gn || {}; if (t) this.P.gn[e.id.slice(2)] = t; else delete this.P.gn[e.id.slice(2)]; } else { const r = e.link ? this.P.wake.find((w) => w.id === e.link) : (this.state === "wake" ? this.P.wake : this.P.aod.els).find((w) => w.id === e.id); if (t) r.name = t; else delete r.name; } this.tell(true); this.save(); return; }
    if (k === "night.on") { this.commit(); this.onNight(this.pairs(e).map(([w]) => w.id), v); this.tell(true); this.save(); return; }
    if (k === "night.look") { this.commit(); for (const [w] of this.pairs(e)) this.P.wake.find((x) => x.id === w.id).nl = v; this.tell(true); this.save(); return; }
    if (e.type === "group" && k === "deep") { this.commit("deep" + e.id); this.putAll(Object.fromEntries(e.els.filter((w) => "deep" in TYPES[w.type].d).map((w) => [w.id, { deep: v }])), true); this.sway(); this.save(); return; }
    if (e.type === "group") return;
    if (k === "assets" && !arguments[2]) { this.spread([].concat(v || [])).then((r) => { if (r.ms) this.set("ms", r.ms); this.set("assets", r.assets, true); }).catch((x) => this.post({ type: "mkerror", msg: x.message })); return; }
    this.commit(k + e.id);
    const o = changed(e, k, v);
    if (k === "asset" || k === "assets") { const l = [].concat(v || []); Promise.all(l.map((i) => this.loadAsset(i))).then(() => { const a = this.assets.get(l[0]); if (a && a.c && ["image", "film"].includes(e.type)) { const r = a.c.width / a.c.height, w = Math.min(this.W, Math.max(e.w, e.h) * Math.min(1, r)); this.put(e.id, { w: Math.round(w), h: Math.round(w / r) }); } this.refresh(); this.tell(true); this.save(); }); }
    if (k === "kind" && v === "gradient" && e.type === "bg" && !e.grad) o.grad = copy(TYPES.bg.d.grad);
    if (k === "font") this.fonts.load(v).then(() => { this.refresh(); this.tell(true); }).catch((x) => this.post({ type: "mkerror", msg: x.message }));
    const live = typeof v === "number" || k === "grad"; this.put(e.id, o, live); if (["deep", "solid", "solidC", "cast"].includes(k)) this.sway(); if (!live) this.tell(true); this.save();
  }
  setFace(k, v) {
    this.commit("face" + k); const P = this.P;
    if (k === "name") P.name = String(v).slice(0, 40); else if (k === "dev" && BANDS[v] && v !== P.dev) { const a = [this.W, this.H]; P.dev = v; const sx = this.W / a[0], sy = this.H / a[1]; for (const l of [P.wake, P.aod.els.map((e) => (e.link ? e.set : e))]) for (const e of l) { if (e.x !== undefined) e.x = Math.round(e.x * sx); if (e.y !== undefined) e.y = Math.round(e.y * sy); } } else if (k.startsWith("deep.")) { P.deep[k.slice(5)] = v; this.sway(); } else if (k in P.aod) P.aod[k] = v;
    if (k === "ghost") this.ghost = v;
    this.sync(); this.refresh(typeof v === "number"); this.tell(typeof v !== "number"); this.save();
  }
  add(what) {
    this.gid = null;
    if (what === "split") {                                              // the four digits of the time, each a part of its own
      this.commit(); const l = this.state === "wake" ? this.P.wake : this.P.aod.els, s = Math.round(this.W * 0.56), dx = Math.round(s * 0.33), dy = Math.round(s * 0.42);
      for (const [layout, i, j] of [["h1", -1, -1], ["h2", 1, -1], ["m1", -1, 1], ["m2", 1, 1]]) l.push(make("time", { layout, size: s, weight: 700, x: Math.round(this.W / 2) + i * dx, y: Math.round(this.H / 2) + j * dy }));
      this.sel = null; this.sync(); this.need().then(() => { this.refresh(); this.tell(true); this.save(); }); return;
    }
    const [type, a, b] = what.split(":"); if (!TYPES[type]) return;
    this.commit(); const o = { x: Math.round(this.W / 2), y: Math.round(this.H / 2) };
    if (a && "src" in TYPES[type].d) o.src = a; if (type === "icon" && a) o.icon = a; if (type === "value" && SRC[a]) o.unit = SRC[a].u || ""; if (type === "shape" && a) o.kind = a;
    if (type === "ring" || type === "bar") Object.assign(o, activity(a));      // the band's own colours
    if (type === "dial" && a) { o.spin = a; o.nums = a === "hour" ? "12" : "60"; o.dia = 300; o.x = 0; o.upright = false; } if (type === "hand") { if (a === "hour") { o.len = 58; o.wid = 10; } if (a === "second") { o.len = 96; o.wid = 3; o.tail = 24; o.hub = 10; o.c1 = "#ff8d28"; } }
    if (type === "tap" && a) o.opts = [a]; if (type === "time" && a) o.layout = a; if (b) Object.assign(o, JSON.parse(b));
    const e = make(type, o), l = this.state === "wake" ? this.P.wake : this.P.aod.els;
    if (type === "bg") { const i = l.findIndex((k) => k.type === "bg"); if (i >= 0) { this.sel = l[i].id; this.tell(true); return; } l.unshift(e); } else l.push(e);
    this.sel = e.id; this.sync(); this.need().then(() => { this.refresh(); if (!b && !["bg", "hand", "dial"].includes(type)) { this.free(e); this.sync(); this.refresh(); } this.tell(true); this.save(); });
  }
  /** Moves a new part up or down to where it covers the others least, as near to the middle as it can. */
  free(e) {
    const b = this.cur.boxes.get(e.id); if (!b) return;
    const other = [...this.cur.boxes].filter(([id, o]) => id !== e.id && !o.fixed && o.w * o.h < this.W * this.H * 0.6).map(([, o]) => o), R = this.P.dev === "pro" ? 48 : this.W / 2;
    const cost = (dy) => {
      const y = b.y + dy; let c = Math.abs(dy) * 0.4;
      for (const o of other) c += (Math.max(0, Math.min(b.x + b.w, o.x + o.w) - Math.max(b.x, o.x)) * Math.max(0, Math.min(y + b.h + 4, o.y + o.h) - Math.max(y - 4, o.y)) * 900) / (b.w * b.h);
      for (const [px, py] of [[b.x, y], [b.x + b.w, y], [b.x, y + b.h], [b.x + b.w, y + b.h]]) { const cx = Math.min(Math.max(px, R), this.W - R), cy = Math.min(Math.max(py, R), this.H - R); if (Math.hypot(px - cx, py - cy) > R - 4) c += 400; }
      return c;
    };
    let best = 0, low = cost(0); for (let dy = -this.H / 2; dy <= this.H / 2; dy += 2) { const c = cost(dy); if (c < low - 1e-6) { low = c; best = dy; } }
    e.y = Math.round(e.y + best);
  }
  act(name, arg) {
    const P = this.P; if (!P) return; let arg2 = null; if (name === "nudge" || name === "by" || name === "turn") { arg2 = arg; arg = null; } if (name === "undo") return this.undo(); if (name === "redo") return this.redo();
    if (name === "select") return this.pick(arg || null);
    if (name === "sway") { this.sway(); return; }
    if (name === "byOrder") { this.commit(); this.byOrder(); this.refresh(); this.sway(3600); this.tell(true); this.save(); return; }
    if (name === "flatten") { this.commit(); for (const e of P.wake) for (const k of ["deep", "solid", "cast"]) if (k in e) e[k] = 0; this.refresh(); this.tell(true); this.save(); return; }
    if (name === "grouped") { const g = this.gid; this.gid = null; if (g && this.groups().has(g)) this.pick(g); return; }
    const team = name !== "copyWake" && this.group(arg || this.sel || ""); if (team) return this.actAll(name, team, arg2);
    if (name === "nightCopy") { const f = this.find(); if (!f) return; this.commit(); const p = this.pairs(f); this.onNight(p.map(([w]) => w.id), true); for (const [w] of p) this.P.aod.els.find((k) => k.link === w.id).set = {}; this.tell(true); this.save(); return; }
    const l = this.state === "wake" ? P.wake : P.aod.els, id = arg || this.sel, i = l.findIndex((e) => e.id === id), e = l[i], eff = this.find(id);
    if (name === "eye") {
      this.commit(); if (this.state === "aod" && !e) { P.aod.gone = P.aod.gone.filter((k) => k !== id); P.aod.els.push({ id: uid(), link: id, set: {} }); const order = P.wake.map((w) => w.id); P.aod.els.sort((a, b) => (a.link && b.link ? order.indexOf(a.link) - order.indexOf(b.link) : 0)); } else if (e && e.link) { if (e.hidden) e.hidden = false; else { this.onNight([e.link], false); if (this.sel === e.id) this.sel = null; } } else if (e) e.hidden = !e.hidden;
    } else if (name === "copyWake") { this.commit(); P.aod.els = P.aod.els.filter((k) => !k.link); P.aod.gone = []; P.aod.look = arg || "hollow"; P.aod.follow = true; P.aod.own = true; this.sel = null; } else if (!e) return;
    else if (name === "del") { this.commit(); l.splice(i, 1); if (e.link) P.aod.gone.push(e.link); this.sel = null; } else if (name === "dup") { this.commit(); const n = { ...copy(eff), id: uid(), x: eff.x + 8, y: eff.y + 8 }; delete n.link; delete n.set; l.splice(i + 1, 0, n); this.sel = n.id; } else if (name === "up" || name === "down") { const j = i + (name === "up" ? 1 : -1); if (j < 0 || j >= l.length || l[j].type === "bg" || e.type === "bg") return; this.commit(); [l[i], l[j]] = [l[j], l[i]]; } else if (name === "lock") { this.commit(); e.lock = !e.lock; } else if (name === "nudge" || name === "by") { if (e.lock) return; this.commit("nudge" + e.id); const d = steps(arg2); this.put(id, { x: Math.round(eff.x) + d[0], y: Math.round(eff.y) + d[1] }, true); this.save(); return; } else if (name === "turn") { if (e.lock || !this.turns(eff)) return; this.commit("turn" + e.id); const a = (eff.rot || 0) + (+arg2 || 0); this.put(id, { rot: ((((a + 180) % 360) + 360) % 360) - 180 }, true); this.save(); return; } else if (name === "relink") { this.commit(); e.set = {}; } else if (name === "unlink") { this.commit(); const n = { ...copy(eff), id: e.id }; delete n.link; delete n.set; l[i] = n; P.aod.gone.push(e.link); } else if (name === "toWake") { this.commit(); const n = { ...copy(eff), id: uid() }; delete n.link; delete n.set; P.wake.push(n); P.aod.gone.push(n.id); } else if (name === "centerX") { this.commit(); const b = this.cur.boxes.get(id); this.put(id, { x: Math.round(eff.x + this.W / 2 - (b.x + b.w / 2)) }); } else if (name === "centerY") { this.commit(); const b = this.cur.boxes.get(id); this.put(id, { y: Math.round(eff.y + this.H / 2 - (b.y + b.h / 2)) }); } else if (name === "edgeTop" || name === "edgeBottom") {
      // on the screen's own circle, with the same small gap to the edge all along
      this.commit(); const R = this.P.dev === "pro" ? 150 : this.W / 2, g = document.createElement("canvas").getContext("2d"); g.font = this.fonts.css(eff); const m = g.measureText("0"), r = Math.round((R - 9 - (m.actualBoundingBoxAscent + m.actualBoundingBoxDescent) / 2) * 10) / 10, top = name === "edgeTop"; this.put(id, { bend: top ? r : -r, rot: 0, x: Math.round(this.W / 2), y: Math.round(top ? R - r : this.H - R + r) });
    } else return;
    this.sync(); this.need().then(() => { this.refresh(); this.tell(true); this.save(); });
  }

  /** Depth from the order of the layers: the back goes far, the front comes near, the time stays still and readable. */
  byOrder() {
    const l = this.P.wake.filter((e) => !e.hidden && "deep" in TYPES[e.type].d), t = l.findIndex((e) => e.type === "time" || e.type === "dial" || e.type === "hand"), mid = t < 0 ? (l.length - 1) / 2 : t, unit = new Map();
    l.forEach((e, i) => { if (e.g && unit.has(e.g)) { e.deep = unit.get(e.g); return; } let d = i === t ? 0 : i < mid ? -Math.round((((mid - i) / Math.max(1, mid)) * 90 + 10) / 5) * 5 : Math.round((((i - mid) / Math.max(1, l.length - 1 - mid)) * 60 + 15) / 5) * 5; if (e.type === "time" || e.type === "dial" || e.type === "hand") d = 0; if (e.type === "bg") d = -100; e.deep = d; if (e.g) unit.set(e.g, d); });
  }

  /** The same for a whole group. */
  actAll(name, t, arg) {
    const P = this.P, l = this.state === "wake" ? P.wake : P.aod.els, ids = new Set(t.els.map((e) => e.id)), b = this.cur.boxes.get(t.id), mine = (e) => ids.has(e.id);
    if (name === "nudge" || name === "by") { if (t.lock) return; this.commit("nudge" + t.id); const d = steps(arg); this.put(t.id, { x: Math.round(t.x) + d[0], y: Math.round(t.y) + d[1] }); this.save(); return; }
    this.commit();
    if (name === "ungroup") { const first = t.els[t.els.length - 1].id; this.bundle([], t.id); this.sel = first; } else if (name === "centerX") { if (b) this.put(t.id, { x: Math.round(t.x) + Math.round(this.W / 2 - b.cx) }); } else if (name === "centerY") { if (b) this.put(t.id, { y: Math.round(t.y) + Math.round(this.H / 2 - b.cy) }); } else if (name === "lock") for (const e of l) { if (mine(e)) e.lock = !t.lock; } else if (name === "eye") {
      for (const e of [...l]) if (mine(e)) { if (e.link) { if (t.hidden) e.hidden = false; else this.onNight([e.link], false); } else e.hidden = !t.hidden; } if (!this.groups().has(t.id)) this.sel = null;
    } else if (name === "del") {
      { for (const e of l) if (mine(e) && e.link) P.aod.gone.push(e.link); const rest = l.filter((e) => !mine(e)); l.length = 0; l.push(...rest); this.sel = null; }
    } else if (name === "dup") {
      const g = uid(), at = Math.max(...l.map((e, i) => (mine(e) ? i : -1))), n = t.els.map((e) => { const c = { ...copy(e), id: uid(), x: e.x + 8, y: e.y + 8, g }; delete c.link; delete c.set; return c; }); l.splice(at + 1, 0, ...n); if (P.gn && P.gn[t.id.slice(2)]) P.gn[g] = P.gn[t.id.slice(2)]; this.sel = "g:" + g;
    } else if (name === "up" || name === "down") {
      // the parts keep their order and step over the next one that isn't theirs
      const up = name === "up", block = l.filter(mine), rest = l.filter((e) => !mine(e)), top = l.lastIndexOf(block[block.length - 1]), low = l.indexOf(block[0]);
      const next = up ? l.slice(top + 1).find((e) => !mine(e)) : l.slice(0, low).reverse().find((e) => !mine(e)), k = next && next.type !== "bg" ? rest.indexOf(next) + (up ? 1 : 0) : up ? rest.length : l.slice(0, low).filter((e) => !mine(e)).length;
      rest.splice(k, 0, ...block); l.length = 0; l.push(...rest);
    } else return;
    this.sync(); this.need().then(() => { this.refresh(); this.tell(true); this.save(); });
  }

  // ------------------------------------------------------------------ for the app
  /** Sends the state of the editor; often while something moves, but never faster than useful. */
  tell(now) {
    clearTimeout(this.teller); const wait = now ? 0 : 90 - (performance.now() - (this.told || 0));
    if (wait > 0) { this.teller = setTimeout(() => this.tell(true), wait); return; }
    this.told = performance.now(); if (!this.P) return;
    const P = this.P, e = this.find(), env = this.env(this.state === "aod", 4), aod = this.state === "aod";
    const layer = (k, off) => ({ id: k.id, name: title(k), icon: iconOf(k), hidden: !!off || !!k.hidden, linked: !!k.link, changed: !!(k.set && Object.keys(k.set).length), lock: !!k.lock });
    const layers = this.all().map((k) => layer(k)); if (aod) for (const w of P.wake) if (!P.aod.els.some((k) => k.link === w.id) && !["bg", "spot", "tap"].includes(w.type) && (onAod(w) || w.type === "image" || w.type === "film")) layers.unshift(layer(w, true));
    // front first; a group stands where its front part is, with its parts below it
    const teams = this.groups(), front = [], done = new Set(); layers.reverse();
    for (const k of layers) { const g = this.groupOf(k.id); if (!g) { front.push(k); continue; } if (done.has(g)) continue; done.add(g); const l = layers.filter((o) => teams.get(g).some((m) => m.id === o.id)); front.push({ id: g, name: this.groupName(g), icon: "", group: true, sub: l.map((o) => o.name).join(", "), hidden: l.every((o) => o.hidden), linked: false, changed: false, lock: l.some((o) => o.lock) }, ...l.map((o) => ({ ...o, inside: true }))); }
    const names = new Map(), opts = this.all().filter((k) => k.type !== "bg").reverse().map((k) => { const t = title(k), n = (names.get(t) || 0) + 1; names.set(t, n); return [k.id, n > 1 ? `${t} ${n}` : t]; });
    const bond = (l, v) => ({ k: "@group", t: "multi", l, s: "Parts of a group move and resize together. Tap a part again to change it alone.", o: opts, v }), tied = e && (e.type === "group" ? e.els : teams.get(this.groupOf(e.id)) || [e]).map((k) => k.id);
    const own = e && !aod ? this.pairs(e) : [], nights = own.length ? [{ name: "Always-On", rows: [{ k: "night.on", t: "switch", l: "On Always-On Too", s: P.aod.own ? null : "The face has no always-on screen of its own yet: Face, Always-On", v: own.some(([, c]) => c && !c.hidden) },
      ...(own.some(([, c]) => c && !c.hidden) ? [{ k: "night.look", t: "pick", l: "Looks", o: [["auto", "As Set for the Face"], ["hollow", "Hollow"], ["same", "The Same"], ["dim", "Dimmed"]], v: own[0][0].nl || "auto" }] : []),
      ...(own.some(([, c]) => c && edited(c)) ? [{ k: "@nightCopy", t: "do", l: "Copy to Always-On Again", s: "Its copy there has changes of its own", ask: "The copy on the always-on screen has changes of its own. Copying again replaces them." }] : [])] }] : [];
    const gang = () => [{ name: "Group", rows: [bond("Parts", tied), { k: "@align", t: "acts", l: "Line Up", o: [["centerX", "Middle Across"], ["centerY", "Middle Down"]], v: null }, { k: "@ungroup", t: "do", l: "Ungroup", v: null }] }, ...(aod ? [] : [{ name: "Depth", rows: [{ k: "deep", t: "slider", l: "Distance", min: -100, max: 100, step: 5, u: "", s: FAR, v: (e.els.find((w) => w.deep) || {}).deep || 0 }] }]), ...nights];
    const fill = (s) => ({ name: s.name, rows: s.rows.map((r) => ({ ...r, v: r.k === "curve" ? (e.bend ? Math.round(5000 / e.bend) : 0) : r.k === "paint" ? (e.grad ? e.grad.t : "none") : r.k === "grad" ? e.grad.s : r.k.startsWith("grad.") ? e.grad[r.k.slice(5)] ?? { a: 180, x: 50, y: 50 }[r.k.slice(5)] ?? null : e[r.k] ?? null, own: !!(e.set && r.k in e.set) })) });
    const face = [{ k: "face.name", t: "text", l: "Name", v: P.name }, { k: "face.dev", t: "pick", l: "Band", o: Object.entries(BANDS).map(([k, v]) => [k, v[0]]), v: P.dev },
      ...(isDeep(P) ? [{ k: "face.deep.power", t: "slider", l: "Strength of Depth", min: 4, max: 32, step: 1, u: " px", v: P.deep.power }, { k: "face.deep.swing", t: "switch", l: "Swing on Waking", s: "The layers swing once when the screen comes on", v: P.deep.swing }, { k: "@flatten", t: "do", l: "Take All Depth Away", ask: "Every part goes back to being flat." }] : []),
      ...(P.wake.length > 1 ? [{ k: "@byOrder", t: "do", l: "Depth from the Order of Layers", s: "The back goes far, the front comes near, the time stays still", ask: P.wake.some((w) => w.deep) ? "This replaces the distances you set." : null }] : [])];
    const night = [{ k: "face.own", t: "switch", l: "Own Always-On Screen", s: "Off: the band shows its own clock", v: P.aod.own }, ...(P.aod.own ? [{ k: "face.follow", t: "switch", l: "Follow Wake", s: "New parts appear here too, at the same place", v: P.aod.follow }, { k: "face.look", t: "pick", l: "Copied Parts Are", o: [["hollow", "Hollow"], ["same", "The Same"], ["dim", "Dimmed"]], v: P.aod.look }, ...(P.aod.look === "hollow" ? [{ k: "face.line", t: "slider", l: "Outline", min: 0.5, max: 6, step: 0.5, u: "", v: P.aod.line }] : []), { k: "face.color", t: "color", l: "One Colour for All", none: true, v: P.aod.color }, { k: "face.ghost", t: "switch", l: "Show Wake Behind", s: "Only here, to line things up", v: this.ghost }, { k: "@copyWake", t: "do", l: "Copy Everything from Wake Again", ask: P.aod.els.some((k) => !k.link || edited(k)) ? "Parts you changed on the always-on screen go back to how they are on wake." : null }] : [])];
    this.post({ type: "mk", id: P.id, name: P.name, state: this.state, undo: this.hist.length > 0, redo: this.next.length > 0, edited: this.edited, layers: front, bond: opts.length > 1 ? bond("Group Parts", []) : null, face, night, own: P.aod.own,
      sel: e && e.type === "group" ? { id: e.id, type: "group", name: this.groupName(e.id), icon: "", linked: false, changed: false, lock: e.lock, only: false, turn: false, groups: gang() } : e ? { id: e.id, type: e.type, name: title(e), icon: iconOf(e), linked: !!e.link, changed: !!(e.set && Object.keys(e.set).length), lock: !!e.lock, only: aod && !e.link, turn: this.turns(e), rot: Math.round(e.rot || 0), groups: [...settings(e, env).map(fill), ...nights].map((s) => (s.name === "Place" && opts.length > 1 ? { name: s.name, rows: [bond(this.groupOf(e.id) ? "In a Group With" : "Group With", tied), ...s.rows] } : s)) } : null });
  }
  save(now) {
    if (!this.P) return; clearTimeout(this.saver); const P = this.P;
    const go = () => { if (!P) return; if (this.P === P) { const was = this.edited; this.edited = JSON.stringify(P) !== this.clean; if (was !== this.edited) this.tell(true); } const c = this.P === P || now ? this.still("wake") : null, o = canvas(this.W, this.H); if (c) o.getContext("2d").drawImage(c, 0, 0); this.post({ type: "mksave", edited: this.edited, id: P.id, name: P.name, json: JSON.stringify(P), png: c ? o.toDataURL("image/png").split(",")[1] : null }); };
    if (now) go(); else this.saver = setTimeout(go, 700);
  }
  /** Things worth knowing before the face goes on the band. */
  check() {
    const out = [], say = (ok, msg) => out.push({ ok, msg }), P = this.P;
    const cut = (c) => { const d = c.getContext("2d", { willReadFrequently: true }).getImageData(0, 0, this.W, this.H).data, R = P.dev === "pro" ? 48 : this.W / 2; let lit = 0, sum = 0, off = 0; for (let y = 0, p = 0; y < this.H; y++) for (let x = 0; x < this.W; x++, p += 4) { const m = Math.max(d[p], d[p + 1], d[p + 2]); if (m > 24) { lit++; sum += m; const cy = Math.min(Math.max(y + 0.5, R), this.H - R), cx = Math.min(Math.max(x + 0.5, R), this.W - R); if (Math.hypot(x + 0.5 - cx, y + 0.5 - cy) > R + 0.7) off++; } } return { lit: lit / (this.W * this.H), sum: sum / 255 / (this.W * this.H), off }; };
    const w = cut(this.still("wake"));
    for (const e of this.all("wake")) if (!e.hidden && this.cache.get(e.id + "w")?.bad) say(false, `${title(e)} can't be drawn with these settings, so it's missing.`); if (!P.wake.length) say(false, "The face is empty. Add something first.");
    if (w.off > 25 && !P.wake.some((e) => e.type === "bg" && !e.hidden)) say(false, "Something on the wake screen is cut off by the round corners.");
    if (P.aod.own) { const a = cut(this.still("aod")), pc = Math.round(a.sum * 1000) / 10; say(a.sum < 0.16, a.sum < 0.16 ? `Always-on lights ${pc}% of the screen. That saves battery.` : `Always-on lights ${pc}% of the screen. Hollow or fewer parts save battery.`); if (a.off > 25) say(false, "Something on the always-on screen is cut off by the round corners."); if (!a.lit) say(false, "The always-on screen is empty."); const m = this.all("aod").filter((e) => e.set && ("x" in e.set || "y" in e.set)); say(!m.length, m.length ? `${m.map(title).slice(0, 3).join(", ")}: not at the same place as on wake.` : "Wake and always-on line up."); } else say(true, "Always-on shows the band's own clock.");
    for (const s of ["wake", "aod"]) for (const e of this.all(s)) { const f = e.font && this.fonts.get(e.font); if (f && f.miss) { const t = [e.text, e.unit, e.ownD, e.ownM, e.am, e.pm, e.type === "date" && e.lang === "tr" && /[WM]/.test(e.fmt) ? "ğış" : ""].join(""), l = [...new Set([...t])].filter((c) => f.miss.includes(c)); if (l.length && s === "wake") say(false, `${f.name} has no ${l.join(" ")}; another font fills in.`); } }
    return out;
  }
  /** The finished face. */
  async build() {
    await this.need(); this.full = true; try { return await this.finish(); } finally { this.full = false; this.refresh(); }
  }
  async finish() {
    const P = this.P, checks = this.check(), deep = isDeep(P);
    const im = (c) => (c.im = c.im && c.im.v === c.width * 1e4 + c.height ? c.im : { v: c.width * 1e4 + c.height, w: c.width, h: c.height, rgba: c.getContext("2d", { willReadFrequently: true }).getImageData(0, 0, c.width, c.height).data });
    // many large pictures for one value, like the steps of a ring: one byte a pixel is enough for their few colours. Rings that look the same share theirs.
    const shared = new Map(), few = (l) => {
      const r = l.map((c) => ({ w: c.width, h: c.height, rgba: c.getContext("2d", { willReadFrequently: true }).getImageData(0, 0, c.width, c.height).data })); let h = 2166136261, h2 = 5381;
      for (const f of r) { const d = f.rgba; for (let i = 0; i < d.length; i++) { h = Math.imul(h ^ d[i], 16777619); h2 = (Math.imul(h2, 33) + d[i]) | 0; } }
      const k = `${l.length}:${r[0].w}x${r[0].h}:${h >>> 0}:${h2 >>> 0}`; if (!shared.has(k)) { const z = indexed(r); if (z) z.key = k; shared.set(k, z); } return shared.get(k);
    };
    const out = (p) => {
      if (p.t === "hand") {
        // a real Band 11 turns a hand around the middle of its picture, whatever point the face names: so both are the same here
        const w = 2 * Math.max(p.px, p.c.width - p.px), h = 2 * Math.max(p.py, p.c.height - p.py), c = canvas(w, h); c.getContext("2d", { willReadFrequently: true }).drawImage(p.c, w / 2 - p.px, h / 2 - p.py);
        return { ...p, c, im: im(c), px: w / 2, py: h / 2, x: p.x + p.px - w / 2, y: p.y + p.py - h / 2 };
      }
      if (p.t === "img") return { t: "img", x: p.x, y: p.y, im: im(p.c), dz: p.dz };
      if (p.t === "slot") return { t: "slot", x: p.x, y: p.y, options: p.options.map((o) => ({ ...o, icon: im(o.icon), ring: im(o.ring), parts: o.parts.map(out) })) };
      if (p.t === "list" && !(deep && night) && p.frames.length * p.frames[0].width * p.frames[0].height >= 6e4) { const z = few(p.frames); if (z) return { ...p, frames: z }; }
      const q = { ...p }; if (p.c) q.im = im(p.c); if (p.frames) q.frames = p.frames.map(im); if (p.unit) q.unit = im(p.unit); return q;
    };
    let night = false; const screens = [], W = this.W, H = this.H, heavy = new Map(), rest = () => new Promise((r) => setTimeout(r)), raw = (c) => ({ w: c.width, h: c.height, rgba: c.getContext("2d", { willReadFrequently: true }).getImageData(0, 0, c.width, c.height).data });
    const large = (p) => p.t === "anim" && (p.tail > 0 || p.frames.length * p.frames[0].width * p.frames[0].height >= 6e4), films = this.compile("wake", 4).parts.filter(large).length;
    for (const s of P.aod.own ? ["wake", "aod"] : ["wake"]) {
      const l = []; night = s === "aod";
      for (const p of this.compile(s, 4).parts) {
        const area = [p.c, p.unit, ...(p.frames || [])].reduce((n, c) => n + (c ? c.width * c.height : 0), 0), root = (this.all(s).find((e) => e.id === p.of) || {}); heavy.set(root.link || p.of, (heavy.get(root.link || p.of) || 0) + area);
        if (large(p)) {
          const pics = new Map(), z = await lighten({ frames: p.frames.map((c) => pics.get(c) || pics.set(c, raw(c)).get(c)), ms: p.ms, x: p.x, y: p.y, tail: p.tail }, { W, H, R: P.dev === "pro" ? 48 : W / 2, room: (p.free ? 2.4e6 : 1.6e6) / films, free: p.free, rest });
          if (!z) continue;
          if (z.still) { const f = canvas(z.still.w, z.still.h); f.getContext("2d", { willReadFrequently: true }).putImageData(new ImageData(new Uint8ClampedArray(z.still.rgba), z.still.w, z.still.h), 0, 0); const k = inked(f); if (k) l.push(out({ t: "img", c: crop(f, k), x: z.still.x + k[0], y: z.still.y + k[1], dz: p.dz })); }
          if (z.frames.length) {
            l.push({ t: "anim", frames: z.frames, ms: z.ms, repeat: p.repeat, x: z.x, y: z.y, dz: p.dz }); const n = Math.round(z.fps), kb = Math.round(z.bytes / 1024), slow = z.flow > 7e5 || z.fps * z.frames[0].w * z.frames[0].h > 1.9e6;
            checks.push(slow ? { ok: false, msg: `${title(root)}: ${n} pictures a second, ${kb} KB. This may stutter on the band. A smaller size or fewer pictures a second run smoother.` } : { ok: true, msg: `${title(root)}: made light for the band, ${n} pictures a second, ${kb} KB.` });
          }
          continue;
        }
        if (p.t !== "img") { l.push(out(p)); continue; }
        // only the part of a fixed picture that is on the screen and not empty
        const k = inked(p.c); if (!k) continue;
        const m = Math.ceil(Math.abs(p.dz || 0) * P.deep.power) + (p.dz ? 1 : 0), x0 = Math.max(-m, p.x + k[0]), y0 = Math.max(-m, p.y + k[1]), x1 = Math.min(W + m, p.x + k[0] + k[2]), y1 = Math.min(H + m, p.y + k[1] + k[3]);      // what depth can slide into view stays
        if (x1 > x0 && y1 > y0) l.push(out({ t: "img", c: crop(p.c, [x0 - p.x, y0 - p.y, x1 - x0, y1 - y0]), x: x0, y: y0, dz: p.dz }));
      }
      screens.push(l);
    }
    const title0 = P.name.trim() || "My Face"; let bytes;
    if (deep) {
      // the motion sensor only answers scripts: the same parts, moved by one
      const n = script(screens[0], { W, H, power: P.deep.power, swing: P.deep.swing }), big = screens[0].filter((p) => p.dz).reduce((k, p) => { const f = p.im || (p.frames && p.frames[0]) || { w: 0, h: 0 }; return k + Math.min(W * H, f.w * f.h * (p.t === "num" ? p.digits : 1)); }, 0) / (W * H), odd = P.wake.filter((e) => !e.hidden && ["tap", "spot"].includes(e.type));
      bytes = packScript({ id: P.face, title: title0, files: n.files, recs: P.aod.own ? nightRecords(screens[1]) : [], preview: im(this.still("wake")) });
      checks.push(big > 5 ? { ok: false, msg: "Many large parts move at once. A real Band 11 showed about 50 pictures a second with five full screens; fewer or smaller parts run smoother." } : { ok: true, msg: "Depth: the parts slide when the wrist tilts." });
      if (odd.length) checks.push({ ok: false, msg: `${odd.map(title).slice(0, 3).join(", ")}: with depth, nothing on the band opens by a tap, and an editable part keeps its first choice.` });
    } else bytes = packFace({ id: P.face, title: title0, preview: im(this.still("wake")), screens });
    const f = parseFace(bytes); if (f.warnings.length || (deep ? !f.main || (P.aod.own && screens[1].length && f.screens[1].elements.length !== screens[1].length) : f.screens[0].elements.length !== screens[0].length)) throw new Error("The finished face didn't pass its own check. " + (f.warnings[0] || ""));
    // the biggest faces known to install are about 3 MB
    const mb = bytes.length / 1048576, top = [...heavy].sort((a, b) => b[1] - a[1])[0], most = top && [...P.wake, ...this.all("aod")].find((e) => e.id === top[0]);
    const size = mb < 0.95 ? `${Math.max(1, Math.round(mb * 1024))} KB` : `${mb.toFixed(1)} MB`;
    if (mb > 3.2) checks.unshift({ ok: false, msg: `The file is ${size}. The band may not take more than about 3 MB${most ? `: make ${title(most)} smaller or give it fewer pictures` : ""}.` }); else checks.push({ ok: true, msg: `The file is ${size}.` });
    return { bytes, checks, parts: screens.map((s) => s.length) };
  }
  starters() {
    return TEMPLATES.map((t) => { const P = t.make(Maker.blank()), keep = [this.P, this.state]; this.P = P; this.sync(); const c = this.still("wake"), a = this.still("aod"); [this.P, this.state] = keep; return { id: t.id, name: t.name, about: t.about, png: c.toDataURL().split(",")[1], aod: a.toDataURL().split(",")[1] }; });
  }
  async prepareStarters() { await this.boot; const f = new Set(); for (const t of TEMPLATES) { const P = t.make(Maker.blank()); for (const e of [...P.wake, ...P.aod.els]) { if (e.font) f.add(e.font); if (e.set && e.set.font) f.add(e.set.font); } } await Promise.all([...f].map((i) => this.fonts.load(i))); return this.starters(); }
  fresh(id, dev, name) { const t = TEMPLATES.find((k) => k.id === id) || TEMPLATES[0], P = t.make(Maker.blank()); P.name = name || t.name; if (dev && BANDS[dev] && dev !== P.dev) { this.P = P; this.hist = []; this.next = []; const o = this.post; this.post = () => {}; this.setFace("dev", dev); clearTimeout(this.saver); this.post = o; } return P; }
}
export { TYPES, icons, OPEN, SRC, inked, rgb };
