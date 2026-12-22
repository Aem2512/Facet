// Pictures of a face, and painting: plain 2D canvas, in the band's own pixels.
import { decodeLvgl, sniffSize } from "./face.js";

export const FONT = '"MiSans","OplusSans","OPPO Sans","Roboto","Segoe UI",system-ui,sans-serif';
const css = (c, a = 1) => `rgba(${(c >> 16) & 255},${(c >> 8) & 255},${c & 255},${a})`;

export function toCanvas({ w, h, rgba }) {
  const c = document.createElement("canvas");
  c.width = w; c.height = h;
  c.getContext("2d").putImageData(new ImageData(rgba, w, h), 0, 0);
  return c;
}

/** The files inside a Lua face, found the way scripts ask for them. */
export class Assets {
  constructor(face) {
    this.face = face;
    this.dir = face.main ? face.main.replace(/[^/]*$/, "") : "";
    this.base = `/data/app/watchface/market/${face.id || "0"}/${this.dir}`;
    this.map = new Map(); this.byName = new Map(); this.cache = new Map(); this.order = [];
    for (const k of face.files.keys()) { this.byName.set(k.split("/").pop(), this.byName.has(k.split("/").pop()) ? null : k); this.order.push(k); }
    this.pending = 0; this.pixels = 0;
  }
  find(path) {
    if (this.cache.has(path)) return this.cache.get(path);
    let p = String(path).replace(/\\/g, "/").replace(/^[A-Za-z]:/, "").replace(/\/\.?\//g, "/");
    const f = this.face.files;
    let hit = null;
    if (p.startsWith(this.base)) hit = this.dir + p.slice(this.base.length);
    const tries = [hit, p, p.replace(/^\/+/, ""), this.dir + p.replace(/^\/+/, "")];
    let key = tries.find((k) => k != null && f.has(k));
    if (!key) { const n = p.split("/").pop(); key = this.byName.get(n) || null; }
    this.cache.set(path, key || null);
    return key || null;
  }
  /** {w, h, bmp} or null; bmp may still be loading. */
  image(path) {
    const key = this.find(path);
    if (!key) return null;
    let e = this.map.get(key);
    if (e) return e;
    const b = this.face.files.get(key);
    const s = sniffSize(b);
    if (s) {
      e = { w: s.w, h: s.h, bmp: null, type: s.type, key };
    } else {
      const d = decodeLvgl(b);
      if (!d) { this.map.set(key, null); return null; }
      e = { w: d.w, h: d.h, bmp: toCanvas(d), key };
    }
    this.map.set(key, e);
    return e;
  }
  decode(e) {
    if (!e || e.bmp || e.job) return e && e.job;
    const b = this.face.files.get(e.key);
    this.pending++;
    e.job = createImageBitmap(new Blob([b], { type: e.type }))
      .then((m) => { e.bmp = m; e.w = e.w || m.width; e.h = e.h || m.height; })
      .catch(() => { e.broken = true; })
      .finally(() => { e.job = null; this.pending--; this.onready && this.onready(); });
    return e.job;
  }
  /** Decodes everything up front when it fits; big frame animations load as they play. */
  async preload(limit = 48e6) {
    const list = [];
    let px = 0;
    for (const k of this.order) if (/\.(png|jpe?g|gif|webp|bmp|rle|bin)$/i.test(k)) { const e = this.image(k); if (e) { list.push(e); px += e.w * e.h; } }
    this.pixels = px;
    this.lazy = px > limit / 4 * 3;
    const go = this.lazy ? list.slice(0, 24) : list;
    // sizes that are only known after decoding (WebP) always load first
    await Promise.all([...new Set([...go, ...list.filter((e) => !e.w)])].map((e) => this.decode(e)));
  }
  /** Bitmap to draw now, or null; when loading lazily also fetches the next frames. */
  bitmap(path) {
    const e = this.image(path);
    if (!e) return null;
    e.used = performance.now();
    if (!e.bmp) this.decode(e);
    if (this.lazy) {
      const i = this.order.indexOf(e.key);
      for (let k = 1; k <= 4; k++) { const n = this.order[(i + k) % this.order.length]; if (/\.(png|jpe?g|webp)$/i.test(n)) { const x = this.image(n); if (x && !x.bmp) this.decode(x); } }
      if (++this.tick > 200) this.trim();
    }
    return e.bmp;
  }
  tick = 0;
  trim() {
    this.tick = 0;
    const live = [...this.map.values()].filter((e) => e && e.bmp && e.type).sort((a, b) => (b.used || 0) - (a.used || 0));
    for (const e of live.slice(90)) { e.bmp.close && e.bmp.close(); e.bmp = null; }
  }
  close() { for (const e of this.map.values()) if (e && e.bmp && e.bmp.close) e.bmp.close(); this.map.clear(); }
}

function roundRect(g, x, y, w, h, r) {
  g.beginPath();
  if (r > 0) g.roundRect(x, y, w, h, Math.min(r, w / 2, h / 2)); else g.rect(x, y, w, h);
}

const measurer = document.createElement("canvas").getContext("2d");
const fontOf = (size, weight) => `${weight} ${size}px ${FONT}`;
export function measure(s, size, weight) { measurer.font = fontOf(size, weight); return measurer.measureText(s).width; }

let tintC;
function tint(bmp, color, k) {
  tintC = tintC || document.createElement("canvas");
  tintC.width = bmp.width; tintC.height = bmp.height;
  const t = tintC.getContext("2d");
  t.drawImage(bmp, 0, 0);
  t.globalCompositeOperation = "source-atop"; t.fillStyle = css(color, k); t.fillRect(0, 0, bmp.width, bmp.height);
  t.globalCompositeOperation = "source-over";
  return tintC;
}

/** Paints the draw list the Lua side made. Returns what it cost: {pics, px}. */
export function paint(g, list, assets, last) {
  let pics = 0, px = 0;
  const marks = [];
  for (const line of list.split("\n")) {
    const f = line.split("\t");
    switch (f[0]) {
      case "I": {
        const id = f[1], x = +f[3], y = +f[4], w = +f[5], h = +f[6], ang = +f[7], zoom = +f[8] / 256, cx = +f[9], cy = +f[10], a = +f[11];
        let b = assets.bitmap(f[2]);
        if (b) { if (assets.lazy) last.set(id, b); } else { b = last.get(id); if (b && b.width === 0) b = null; }
        if (!b || a <= 0) break;
        const iw = b.width, ih = b.height, ox = +f[14], oy = +f[15];
        pics++; px += Math.min(iw, w || iw) * Math.min(ih, h || ih) * zoom * zoom;
        const src = +f[13] > 0 ? tint(b, +f[12], +f[13]) : b;
        g.globalAlpha = a;
        if (ang || zoom !== 1) {
          g.save();
          g.translate(x + cx, y + cy); g.rotate((ang / 1800) * Math.PI); g.scale(zoom, zoom);
          g.drawImage(src, -cx, -cy);
          g.restore();
        } else if (w > iw + 1 || h > ih + 1 || ox || oy) {              // LVGL repeats a picture in a bigger box
          g.save(); g.beginPath(); g.rect(x, y, w, h); g.clip();
          const sx = ((ox % iw) + iw) % iw, sy = ((oy % ih) + ih) % ih;
          for (let yy = y - (sy ? ih - sy : 0); yy < y + h; yy += ih) for (let xx = x - (sx ? iw - sx : 0); xx < x + w; xx += iw) g.drawImage(src, xx, yy);
          g.restore();
        } else if (w < iw || h < ih) g.drawImage(src, 0, 0, w, h, x, y, w, h);
        else g.drawImage(src, x, y);
        g.globalAlpha = 1;
        break;
      }
      case "R": {
        const x = +f[1], y = +f[2], w = +f[3], h = +f[4], r = +f[7], bw = +f[8];
        px += +f[6] > 0 ? w * h : 0;
        if (+f[18] > 0) { const p = +f[21] + +f[18] / 2; roundRect(g, x - p, y - p, w + 2 * p, h + 2 * p, r + p); g.lineWidth = +f[18]; g.strokeStyle = css(+f[19], +f[20]); g.stroke(); }
        if (+f[13] > 0) { g.save(); g.shadowColor = css(+f[14], +f[15]); g.shadowBlur = +f[13]; g.shadowOffsetX = +f[16]; g.shadowOffsetY = +f[17]; }
        if (+f[6] > 0) {
          let fill = css(+f[5], +f[6]);
          if (+f[11] === 1 || +f[11] === 2) {
            const q = +f[11] === 1 ? g.createLinearGradient(0, y, 0, y + h) : g.createLinearGradient(x, 0, x + w, 0);
            q.addColorStop(0, css(+f[5], +f[6])); q.addColorStop(1, css(+f[12], +f[6])); fill = q;
          }
          g.fillStyle = fill; roundRect(g, x, y, w, h, r); g.fill();
        }
        if (+f[13] > 0) g.restore();
        if (bw > 0) { g.lineWidth = bw; g.strokeStyle = css(+f[9], +f[10]); roundRect(g, x + bw / 2, y + bw / 2, w - bw, h - bw, Math.max(0, r - bw / 2)); g.stroke(); }
        break;
      }
      case "T": {
        const x = +f[1], y = +f[2], w = +f[3], h = +f[4], size = +f[5], al = +f[7];
        g.font = fontOf(size, +f[6]); g.fillStyle = css(+f[8], +f[9]); g.textBaseline = "alphabetic";
        g.textAlign = al === 2 ? "center" : al === 3 ? "right" : "left";
        if (g.letterSpacing !== undefined) g.letterSpacing = +f[11] + "px";
        const tx = al === 2 ? x + w / 2 : al === 3 ? x + w : x, lh = size * 1.25 + +f[10];
        if (+f[12]) { g.save(); g.beginPath(); g.rect(x, y, w, h); g.clip(); }
        f[13].split("\u0001").forEach((s, i) => g.fillText(s, tx, y + i * lh + size * 0.98));
        if (+f[12]) g.restore();
        if (g.letterSpacing !== undefined) g.letterSpacing = "0px";
        break;
      }
      case "C": {
        const cx = +f[1], cy = +f[2], r = +f[3], size = +f[6];
        g.font = fontOf(size, +f[7]); g.fillStyle = css(+f[8], +f[9]); g.textAlign = "center"; g.textBaseline = "alphabetic";
        let a = +f[4];
        for (const ch of f[10]) {
          const da = (g.measureText(ch).width / r) * 180 / Math.PI;
          const t = ((a + da / 2) * Math.PI) / 180;
          g.save(); g.translate(cx + r * Math.cos(t), cy + r * Math.sin(t)); g.rotate(t + Math.PI / 2); g.fillText(ch, 0, 0); g.restore();
          a += da;
          if (a - +f[4] > +f[5]) break;
        }
        break;
      }
      case "B": {
        const b = assets.bitmap(f[2]);
        if (!b) break;
        const x = +f[3], y = +f[4];
        g.save(); g.globalAlpha = +f[11];
        if (f[13]) {                                                   // straight bar: value 0..100
          const k = Math.max(0, Math.min(1, +f[14] / 100)), w = b.width, h = b.height;
          g.beginPath();
          if (f[13] === "left") g.rect(x + w * (1 - k), y, w * k, h); else if (f[13] === "top") g.rect(x, y + h * (1 - k), w, h * k);
          else if (f[13] === "bottom") g.rect(x, y, w, h * k); else g.rect(x, y, w * k, h);
        } else {
          const cx = x + +f[5], cy = y + +f[6], r = +f[7], wd = +f[8], s = (+f[9] * Math.PI) / 180, e = (+f[10] * Math.PI) / 180;
          g.beginPath(); g.arc(cx, cy, r, s, Math.min(e, s + Math.PI * 2)); g.arc(cx, cy, Math.max(0, r - wd), Math.min(e, s + Math.PI * 2), s, true); g.closePath();
        }
        g.clip(); g.drawImage(b, x, y); g.restore(); g.globalAlpha = 1;
        pics++; px += b.width * b.height;
        break;
      }
      case "P": g.save(); roundRect(g, +f[1], +f[2], +f[3], +f[4], +f[5]); g.clip(); break;
      case "U": g.restore(); break;
      case "K": marks.push(f); break;
    }
  }
  for (const m of marks) { g.strokeStyle = "rgba(255,196,0,.95)"; g.fillStyle = "rgba(255,196,0,.16)"; g.lineWidth = 1; g.fillRect(+m[1], +m[2], +m[3], +m[4]); g.strokeRect(+m[1] + 0.5, +m[2] + 0.5, +m[3] - 1, +m[4] - 1); }
  return { pics, px };
}
