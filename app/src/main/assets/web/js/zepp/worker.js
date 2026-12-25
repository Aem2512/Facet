// Runs the script of a Smart Band 7 face and draws it, away from the page: no page, no app, no network here.
// How Zepp OS behaves was learned from ZeppPlayer by melianmiko (GPL-3.0) and the Zepp OS documentation.
import { decodeTga, pictureInfo } from "./tga.js";

const say = self.postMessage.bind(self), RealDate = Date, later = self.setTimeout.bind(self), stopLater = self.clearTimeout.bind(self), W = 192, H = 490;
// what a face has no business with
for (const k of ["fetch", "XMLHttpRequest", "WebSocket", "EventSource", "importScripts", "indexedDB", "caches", "BroadcastChannel", "Worker", "WebTransport", "Notification", "postMessage", "close"]) for (let o = self; o && o !== Object.prototype; o = Object.getPrototypeOf(o)) if (o === self || Object.prototype.hasOwnProperty.call(o, k)) try { Object.defineProperty(o, k, { value: undefined, configurable: false }); } catch { /* fixed by the browser */ }

let files = new Map(), V = {}, offset = 0, speed = 1, realAt = RealDate.now(), fs = {}, appCode = null, code = "", run = null, base = null, dirty = true, marks = false, vRev = 0;
const now = () => realAt + offset + (RealDate.now() - realAt) * speed;
class FaceDate extends RealDate { constructor(...a) { if (a.length) super(...a); else super(now()); } static now() { return Math.floor(now()); } }
const pad = (n, l = 2) => String(n).padStart(l, "0"), clock = (m) => `${pad((m / 60) | 0)}:${pad(m % 60)}`;
const log = (level, ...a) => say({ t: "log", level, msg: a.map((x) => { if (x instanceof Error) return x.message + (x.stack ? "\n" + x.stack.split("\n").slice(1, 3).join("\n") : ""); if (typeof x === "object") try { return JSON.stringify(x); } catch { return String(x); } return String(x); }).join(" ") });

// ------------------------------------------------------------------ pictures
const pics = new Map(), warned = new Set();
function once(k, msg) { if (!warned.has(k)) { warned.add(k); log("warn", msg); } }
function pic(src) {
  if (typeof src !== "string" || !src) return null;
  let p = pics.get(src);
  if (p !== undefined) return p;
  const b = files.get("assets/" + src.replace(/^\/+/, "")) || files.get("assets/" + src + ".png"); p = null;
  if (!b) once("f" + src, `Picture not found: ${src}`);
  else {
    const i = pictureInfo(b);
    if (!i) once("p" + src, `Picture can't be read: ${src}`);
    else if (i.kind === "png") { p = { w: i.w, h: i.h, c: null, kind: "png" }; const q = p; createImageBitmap(new Blob([b])).then((x) => { q.c = x; dirty = true; }, () => once("p" + src, `Picture can't be read: ${src}`)); }
    else try { const d = decodeTga(b), c = new OffscreenCanvas(d.w, d.h); c.getContext("2d").putImageData(new ImageData(d.rgba, d.w, d.h), 0, 0); p = { w: d.w, h: d.h, c, kind: i.kind }; } catch (e) { once("p" + src, `Picture can't be read: ${src}`); }
  }
  pics.set(src, p); return p;
}

// ------------------------------------------------------------------ what the band knows
const frac = (a, b) => Math.max(0, Math.min(1, a / Math.max(1, b)));
/** A data type as text, 0..1, its longest length and as yes/no. */
function data(type) {
  const v = V, d = new RealDate(now()), n = (x, p, l) => ({ s: String(x), p, l, b: !!x, v: x });
  switch (type) {
    case "BATTERY": return n(v.battery, v.battery / 100, 3);
    case "STEP": return n(v.steps, frac(v.steps, v.stepGoal), 5); case "STEP_TARGET": return n(v.stepGoal, 1, 5);
    case "CAL": return n(v.calories, frac(v.calories, v.calGoal), 4); case "CAL_TARGET": return n(v.calGoal, 1, 4);
    case "HEART": return n(v.heart, frac(v.heart - 40, 140), 3);
    case "PAI_DAILY": return n(18, 0.24, 3); case "PAI_WEEKLY": return n(76, 0.76, 3);
    case "DISTANCE": return { s: (v.distance / 1000).toFixed(2), p: frac(v.distance, 10000), l: 4, b: true, v: v.distance };
    case "STAND": return n(v.stand, frac(v.stand, v.standGoal), 2); case "STAND_TARGET": return n(v.standGoal, 1, 2);
    case "WEATHER_CURRENT": return n(v.temp, frac(ICON[v.weather] ?? 0, 28), 3); case "WEATHER_LOW": return n(v.tempMin, 0, 3); case "WEATHER_HIGH": return n(v.tempMax, 0, 3);
    case "UVI": return n(v.uv, frac(v.uv, 11), 2); case "AQI": return n(v.aqi, frac(v.aqi, 300), 3); case "HUMIDITY": return n(v.humidity, v.humidity / 100, 3);
    case "ACTIVITY": case "FAT_BURNING": return n(24, 0.8, 3); case "ACTIVITY_TARGET": case "FAT_BURNING_TARGET": return n(30, 1, 3);
    case "SUN_RISE": return n(clock(v.sunrise), 0, 5); case "SUN_SET": return n(clock(v.sunset), 0, 5);
    case "SUN_CURRENT": { const m = d.getHours() * 60 + d.getMinutes(), up = m < v.sunrise || m >= v.sunset; return n(clock(up ? v.sunrise : v.sunset), frac(m - v.sunrise, v.sunset - v.sunrise), 5); }
    case "WIND": return n(v.wind, frac(v.wind, 12), 2); case "WIND_DIRECTION": return n(2, 0.25, 1);
    case "STRESS": return n(v.stress, v.stress / 100, 3); case "SPO2": return n(v.spo2, frac(v.spo2 - 80, 20), 3); case "BODY_TEMP": return n(36.5, 0.5, 4); case "ALTIMETER": return n(v.pressure, frac(v.pressure - 950, 100), 4);
    case "MOON": { const a = (((d.getTime() / 86400000 - 10961.76) % 29.53) + 29.53) % 29.53; return n(Math.floor(a), a / 29.53, 2); }
    case "ALARM_CLOCK": return n(clock(v.alarmH * 60 + v.alarmM), 0, 5); case "SLEEP": return n(clock(v.sleep * 5), v.sleep / 100, 5);
    case "FLOOR": return n(0, 0, 2); case "COUNT_DOWN": case "STOP_WATCH": return n("00:00", 0, 5);
    case "DISCONNECT": return n(!v.bt, v.bt ? 0 : 1, 1); case "DISTURB": return n(!!v.dnd, v.dnd, 1); case "LOCK": return n(!!v.lock, v.lock, 1); case "CLOCK": return n(true, 1, 1);
  }
  once("d" + type, `Unknown data type: ${type}`); return { s: "", p: 0, l: 0, b: false, v: 0 };
}
/** The simulator's weather numbers as Zepp's 29 icons. */
const ICON = { 0: 0, 1: 1, 2: 2, 3: 3, 4: 4, 5: 5, 6: 6, 7: 7, 8: 8, 9: 9, 10: 10, 11: 11, 12: 12, 13: 13, 14: 14, 15: 15, 16: 16, 17: 17, 18: 18 };

// ------------------------------------------------------------------ drawing
const canvas = new OffscreenCanvas(W, H), g = canvas.getContext("2d");
let count = 0, area = 0;
const col = (c, d = "#000") => (typeof c === "number" ? "#" + (c & 0xffffff).toString(16).padStart(6, "0") : typeof c === "string" ? (c.startsWith("0x") ? "#" + c.slice(2).padStart(6, "0") : c) : d);
const put = (p, x, y) => { if (p && p.c) { g.drawImage(p.c, Math.round(x), Math.round(y)); count++; area += p.w * p.h; } };
/** Turns a picture around a point; (px, py) is where its corner is before turning. */
function turned(p, cx, cy, px, py, deg, clip) {
  if (!p || !p.c) return;
  g.save(); if (clip) { g.beginPath(); g.rect(...clip); g.clip(); }
  if (deg) { g.translate(cx, cy); g.rotate((deg * Math.PI) / 180); g.drawImage(p.c, px - cx, py - cy); } else g.drawImage(p.c, px, py);
  g.restore(); count++; area += p.w * p.h * (deg ? 2 : 1);
}
const shift = (al, box, w) => (al === "center_h" ? (box - w) / 2 : al === "right" ? box - w : 0);

/** Digits made of pictures. Returns its box, or null when there is nothing to show. */
function digits(text, longest, c, x, y) {
  const f = c.font_array; if (!f || !f.length) return null;
  const first = pic(f[0]); if (!first) return null;
  const sp = c.h_space || 0, un = pic(c.unit_en), dot = pic(c.dot_image), neg = pic(c.negative_image), icon = pic(c.icon), bad = pic(c.invalid_image);
  text = String(text); const list = [];
  if (icon) list.push([icon, c.icon_space || 0]);
  for (const ch of text) { if (ch >= "0" && ch <= "9") list.push([pic(f[+ch]), sp, first.w]); else if (ch === "-") neg && list.push([neg, sp]); else if (dot) list.push([dot, sp]); }
  if (text === "") { if (!bad) return null; list.length = 0; list.push([bad, 0]); } else if (un) list.push([un, 0]);
  let w = 0; for (const [p, s, k] of list) w += (k || (p ? p.w : 0)) + s; if (list.length) w -= list[list.length - 1][1];
  const n = longest || text.length, box = c.w ?? Math.max(w, first.w * n + sp * (n - 1) + (icon ? icon.w + (c.icon_space || 0) : 0) + (un ? un.w : 0) + (dot ? dot.w + sp : 0)), h = c.h || first.h;
  let q = x + shift(c.align_h, box, w);
  for (const [p, s, k] of list) { put(p, q, y); q += (k || (p ? p.w : 0)) + s; }
  return [x, y, x + box, y + h, w];
}
/** Time and date: groups of digits, some following the one before. */
function groups(parts, c) {
  let at = null, box = null;
  for (const [k, text, len, arr, whole] of parts) {
    if (!arr) continue;
    const first = pic(arr[0]); if (!first) continue;
    const sp = c[k + "space"] || 0, un = pic(c[k + "unit_en"]), p = whole ? pic(arr[+text - 1]) : null, w = whole ? (p ? p.w : 0) : text.length * (first.w + sp) - sp + (un ? un.w + sp : 0), full = len * (first.w + sp) + (un ? un.w : 0);
    let x, y; if (c[k + "follow"] > 0 && at) { x = at[0]; y = at[1]; } else { x = (c[k + "startX"] || 0) + (whole ? 0 : Math.max(0, shift(c[k + "align"], full, w))); y = c[k + "startY"] || 0; }
    if (whole) put(p, x, y); else { let q = x; for (const ch of text) { put(pic(arr[+ch]), q, y); q += first.w + sp; } if (un) put(un, q, y); }
    at = [x + w + sp, y]; box = box ? [Math.min(box[0], x), Math.min(box[1], y), Math.max(box[2], x + w), Math.max(box[3], y + first.h)] : [x, y, x + w, y + first.h];
  }
  return box;
}
function words(c, measure) {
  const size = c.text_size || 18; g.font = `${size}px sans-serif`; const sp = c.char_space || 0, wide = (s) => g.measureText(s).width + sp * s.length;
  const lines = []; for (const raw of String(c.text ?? "").split("\n")) {
    if ((c.text_style || 0) !== 2 || !c.w || wide(raw) <= c.w) { lines.push(raw); continue; }
    let l = ""; for (const w of (raw.match(/[^ ]* |[^ ]+$/g) || [])) { if (l && wide(l + w.trimEnd()) > c.w) { lines.push(l.trimEnd()); l = w; } else l += w; while (wide(l) > c.w && l.length > 1) { let n = l.length - 1; while (n > 1 && wide(l.slice(0, n)) > c.w) n--; lines.push(l.slice(0, n)); l = l.slice(n); } } lines.push(l);
  }
  const lh = size * 1.32 + (c.line_space || 0), w = Math.max(0, ...lines.map(wide)); if (measure) return { width: Math.ceil(w), height: Math.ceil(lh * lines.length) };
  return { lines, lh, w, wide, sp };
}
function arc(c, level) {
  const len = (c.end_angle - c.start_angle) * level; if (!len) return;
  const w = c.line_width || 1, r = c.radius, cap = ((w / 2 / Math.max(1, r)) * 180) / Math.PI, s = Math.sign(len), round = (c.corner_flag || 0) !== 3 && Math.abs(len) < 360, rad = (a) => ((a - 90) * Math.PI) / 180;
  g.strokeStyle = col(c.color); g.lineWidth = w; g.lineCap = round ? "round" : "butt"; const a = c.start_angle + (round ? s * cap : 0), b = c.start_angle + len - (round ? s * cap : 0);
  g.beginPath(); g.arc(c.center_x, c.center_y, r, rad(a), rad(Math.abs(len) > cap * 2 || !round ? b : a + s * 0.01), s < 0); g.stroke(); count++; area += w * r * Math.abs(rad(len) - rad(0));
}
function rect(c, stroke) {
  const w = Math.round(c.w || 0), h = Math.round(c.h || 0), x = c.x || 0, y = c.y || 0; if (!w || !h) return null;
  g.save(); if (c.angle) { g.translate(x + w / 2, y + h / 2); g.rotate((c.angle * Math.PI) / 180); g.translate(-x - w / 2, -y - h / 2); }
  const lw = c.line_width || 1, i = stroke ? lw / 2 : 0; g.beginPath(); g.roundRect(x + i, y + i, w - 2 * i, h - 2 * i, Math.max(0, Math.min(c.radius || 0, w / 2, h / 2) - i));
  if (stroke) { g.strokeStyle = col(c.color); g.lineWidth = lw; g.stroke(); } else { g.fillStyle = col(c.color); g.fill(); }
  g.restore(); count++; area += stroke ? 2 * (w + h) * lw : w * h; return [x, y, x + w, y + h];
}

const DRAW = {
  IMG(c) {
    const p = pic(c.src); if (!p) return null;
    const x = c.x || 0, y = c.y || 0, w = c.w || p.w, h = c.h || p.h;
    if (c.angle && p.kind === "rlp") { once("r" + c.src, `The band can't turn packed pictures (${c.src}): save it as TGA-P.`); }
    if (!c.angle && !c.pos_x && !c.pos_y && w >= p.w && h >= p.h) put(p, x, y); else turned(p, x + (c.center_x || 0), y + (c.center_y || 0), x + (c.pos_x || 0), y + (c.pos_y || 0), p.kind === "rlp" ? 0 : c.angle || 0, [x, y, w, h]);
    return [x, y, x + w, y + h];
  },
  IMG_CLICK(c) { const p = pic(c.src), x = c.x || 0, y = c.y || 0; put(p, x, y); return [x, y, x + (c.w || (p ? p.w : 0)), y + (c.h || (p ? p.h : 0))]; },
  IMG_STATUS(c) { const p = pic(c.src), x = (c.x || 0) + (c.pos_x || 0), y = (c.y || 0) + (c.pos_y || 0); if (data(c.type).b) put(p, x, y); return p && [x, y, x + p.w, y + p.h]; },
  IMG_POINTER(c) { let a = c.angle || 0; if (c.type) a = data(c.type).p * 360; if (c.start_angle !== undefined && c.end_angle !== undefined) a = (a / 360) * (c.end_angle - c.start_angle) + c.start_angle; turned(pic(c.src), c.center_x || 0, c.center_y || 0, (c.center_x || 0) - (c.x || 0), (c.center_y || 0) - (c.y || 0), a); },
  TIME_POINTER(c) {
    const d = new RealDate(now()), s = d.getSeconds(), m = d.getMinutes() + s / 60, h = (d.getHours() % 12) + m / 60;
    for (const [k, a] of [["hour_", h * 30], ["minute_", m * 6], ["second_", s * 6]]) {
      const cx = c[k + "centerX"] || 0, cy = c[k + "centerY"] || 0; if (c[k + "path"]) turned(pic(c[k + "path"]), cx, cy, cx - (c[k + "posX"] || 0), cy - (c[k + "posY"] || 0), a);
      if (c[k + "cover_path"]) put(pic(c[k + "cover_path"]), c[k + "cover_x"] || 0, c[k + "cover_y"] || 0);
    }
  },
  DATE_POINTER(c) { const d = new RealDate(now()), p = c.type === "MONTH" ? d.getMonth() / 12 : c.type === "DAY" ? (d.getDate() - 1) / 31 : ((d.getDay() + 6) % 7) / 7; turned(pic(c.src), c.center_x, c.center_y, c.center_x - (c.posX || 0), c.center_y - (c.posY || 0), p * 360); if (c.cover_path) put(pic(c.cover_path), c.cover_x, c.cover_y); },
  TEXT_IMG(c) {
    let t = c.text, l = 0; if (t === undefined && c.type) { const d = data(c.type); t = d.s; l = d.l; if (c.padding) t = t.padStart(l, "0"); } if (t === undefined || t === null) return null;
    t = String(t); if (t.includes(".") && !c.dot_image) t = t.slice(0, t.lastIndexOf(".")); return digits(t, l, c, c.x || 0, c.y || 0);
  },
  IMG_TIME(c) {
    const d = new RealDate(now()), half = c.am_en_path || c.am_x !== undefined, H12 = half && V.h12 ? d.getHours() % 12 || 12 : d.getHours(), z = (k, v) => (c[k + "zero"] > 0 ? pad(v) : String(v));
    const b = groups([["hour_", z("hour_", H12), 2, c.hour_array], ["minute_", z("minute_", d.getMinutes()), 2, c.minute_array], ["second_", z("second_", d.getSeconds()), 2, c.second_array]], c);
    if (half && V.h12) { const k = d.getHours() < 12 ? "am_" : "pm_"; put(pic(c[k + "en_path"]), c[k + "x"] || 0, c[k + "y"] || 0); } return b;
  },
  IMG_DATE(c) {
    const d = new RealDate(now()), z = (k, v) => (c[k + "zero"] > 0 ? pad(v) : String(v)), y = d.getFullYear();
    return groups([["year_", c.year_zero ? String(y) : pad(y % 100), c.year_zero ? 4 : 2, c.year_en_array], ["month_", c.month_is_character ? String(d.getMonth() + 1) : z("month_", d.getMonth() + 1), 2, c.month_en_array, c.month_is_character], ["day_", c.day_is_character ? String(d.getDate()) : z("day_", d.getDate()), 2, c.day_en_array, c.day_is_character]], c);
  },
  IMG_WEEK(c) { const f = c.week_en, p = f && pic(f[(new RealDate(now()).getDay() + 6) % 7]); if (!p) return null; put(p, c.x || 0, c.y || 0); return [c.x || 0, c.y || 0, (c.x || 0) + p.w, (c.y || 0) + p.h]; },
  IMG_LEVEL(c) { const n = c.image_length || (c.image_array || []).length; let i = typeof c.level === "number" ? Math.max(0, c.level - 1) : c.type ? Math.floor(data(c.type).p * (n - 1) + 1e-6) : 0; if (i >= n) i = 0; const p = pic((c.image_array || [])[i]); if (!p) return null; put(p, c.x || 0, c.y || 0); return [c.x || 0, c.y || 0, (c.x || 0) + p.w, (c.y || 0) + p.h]; },
  IMG_PROGRESS(c) { const n = c.type ? Math.floor(data(c.type).p * c.image_length + 1e-6) : c.level || 0; for (let i = 0; i < n; i++) put(pic(c.image_array[i]), c.x[i], c.y[i]); },
  IMG_ANIM(c, w) {
    if (c.anim_status === 0) { if (w.frame === undefined) return null; } else { const f = Math.floor(((performance.now() - (w.t0 ??= performance.now())) / 1000) * (c.anim_fps || 10)); w.frame = c.repeat_count === 1 || c.repeat_count > 1 ? Math.min(f, c.anim_size * c.repeat_count - 1) % c.anim_size : f % c.anim_size; if (!(c.repeat_count > 0 && f >= c.anim_size * c.repeat_count)) run.moving = true; else if (!w.ended) { w.ended = true; if (c.anim_complete_call) run.call(c.anim_complete_call); } }
    const p = pic(`${c.anim_path}/${c.anim_prefix}_${w.frame}.${c.anim_ext || "png"}`); if (!p) return null; put(p, c.x || 0, c.y || 0); return [c.x || 0, c.y || 0, (c.x || 0) + p.w, (c.y || 0) + p.h];
  },
  ARC_PROGRESS(c) { if (c.color === undefined) return null; arc(c, c.type ? data(c.type).p : (c.level || 0) / 100); return [c.center_x - c.radius, c.center_y - c.radius, c.center_x + c.radius, c.center_y + c.radius]; },
  ARC(c) { const r = c.radius || (c.w || 0) / 2, w = c.line_width || 1; arc({ ...c, center_x: (c.x || 0) + r, center_y: (c.y || 0) + r, radius: r - w / 2, start_angle: 90 + (c.start_angle || 0), end_angle: 90 + (c.end_angle ?? 360) }, 1); },
  FILL_RECT: (c) => rect(c), STROKE_RECT: (c) => rect(c, true),
  CIRCLE(c) { g.fillStyle = col(c.color); g.beginPath(); g.arc(c.center_x, c.center_y, c.radius, 0, 7); g.fill(); count++; area += 3.1 * c.radius * c.radius; return [c.center_x - c.radius, c.center_y - c.radius, c.center_x + c.radius, c.center_y + c.radius]; },
  TEXT(c) {
    const x = c.x || 0, y = c.y || 0, t = words(c), w = c.w || t.w, h = c.h || t.lh * t.lines.length, all = t.lh * t.lines.length; let q = y + (c.align_v === "center_v" ? (h - all) / 2 : c.align_v === "bottom" ? h - all : 0);
    g.save(); g.beginPath(); g.rect(x, y, w, h); g.clip(); g.fillStyle = col(c.color); g.textBaseline = "middle"; g.textAlign = "left"; if ("letterSpacing" in g) g.letterSpacing = t.sp + "px";
    for (const l of t.lines) { let k = x + Math.max(0, shift(c.align_h, w, t.wide(l))); if (!c.text_style && t.wide(l) > w) { const s = ((performance.now() / 1000) % 6) / 6, far = t.wide(l) + w; k = x + w - s * far; run.moving = true; } g.fillText(l, k, q + (t.lh - (c.line_space || 0)) / 2); q += t.lh; }
    g.restore(); if ("letterSpacing" in g) g.letterSpacing = "0px"; count++; area += w * h * 0.4; return [x, y, x + w, y + h];
  },
  BUTTON(c, w) { const p = pic(w.down ? c.press_src : c.normal_src), x = c.x || 0, y = c.y || 0; if (p) put(p, x, y); else if (c.normal_color !== undefined) rect({ ...c, color: w.down ? c.press_color ?? c.normal_color : c.normal_color }); if (c.text) DRAW.TEXT({ ...c, align_h: "center_h", align_v: "center_v" }); return [x, y, x + (c.w || (p ? p.w : 0)), y + (c.h || (p ? p.h : 0))]; },
  WATCHFACE_EDIT_BG(c, w) { const o = (c.bg_config || []).find((k) => k.id === w.pick) || (c.bg_config || [])[0], p = o && pic(o.path); if (p) put(p, c.x || 0, c.y || 0); },
  WATCHFACE_EDIT_GROUP() { }, WATCHFACE_EDIT_POINTER() { }, WATCHFACE_EDIT_MASK() { }, WATCHFACE_EDIT_FG_MASK() { }, WIDGET_DELEGATE() { }, GROUP() { },
};
const KNOWN = [...Object.keys(DRAW), "GRADKIENT_POLYLINE", "HISTOGRAM", "SCROLL_LIST", "RADIO_GROUP", "STATE_BUTTON", "CHECKBOX_GROUP", "SLIDE_SWITCH", "DIALOG"];

// ------------------------------------------------------------------ one run of the script: the lit screen, or the always-on one
const PROPS = { VISIBLE: "visible", ANIM_STATUS: "anim_status", ANIM_IS_PAUSE: "@paused", ANIM_IS_RUNNING: "@running", ANIM_IS_STOP: "@stopped", CURRENT_TYPE: "@type", CURRENT_CONFIG: "@config", CURRENT_SELECT: "@type", MORE: "@more", ANIM: "@more", UPDATE_DATA: "@more", DATASET: "dataset", CHECKED: "checked", INIT: "checked", CORNER_RADIUS: "radius" };
for (const k of ["ANGLE", "SRC", "X", "Y", "W", "H", "POS_X", "POS_Y", "CENTER_X", "CENTER_Y", "TEXT", "TEXT_SIZE", "COLOR", "LEVEL", "RADIUS", "START_ANGLE", "END_ANGLE", "LINE_WIDTH", "WORD_WRAP", "ALPHA", "TYPE", "ALIGN_H", "ALIGN_V"]) PROPS[k] = k.toLowerCase();
const same = (l) => Object.fromEntries(l.map((k) => [k, k]));
const TYPES = same(["BATTERY", "STEP", "STEP_TARGET", "CAL", "CAL_TARGET", "HEART", "PAI_DAILY", "PAI_WEEKLY", "DISTANCE", "STAND", "STAND_TARGET", "WEATHER_CURRENT", "WEATHER_LOW", "WEATHER_HIGH", "UVI", "AQI", "HUMIDITY", "ACTIVITY", "ACTIVITY_TARGET", "FAT_BURNING", "FAT_BURNING_TARGET", "SUN_CURRENT", "SUN_RISE", "SUN_SET", "WIND", "WIND_DIRECTION", "STRESS", "SPO2", "BODY_TEMP", "ALTIMETER", "MOON", "FLOOR", "ALARM_CLOCK", "COUNT_DOWN", "STOP_WATCH", "SLEEP"]);
TYPES.WEATHER = "WEATHER_CURRENT"; TYPES.FAT_BURN = "FAT_BURNING";
const OPENS = { BATTERY: "Settings", STEP: "Activity", CAL: "Activity", HEART: "Heart Rate", PAI_WEEKLY: "PAI", PAI_DAILY: "PAI", DISTANCE: "Activity", STAND: "Activity", WEATHER_CURRENT: "Weather", ALARM_CLOCK: "Alarm", SLEEP: "Sleep", SPO2: "Blood Oxygen", STRESS: "Stress", SUN_CURRENT: "Weather", STOP_WATCH: "Stopwatch", COUNT_DOWN: "Timer" };

class Run {
  constructor(level) { this.level = level; this.widgets = []; this.live = true; this.paused = false; this.timers = new Map(); this.nextTimer = 1; this.events = []; this.moving = false; this.last = null; this.edits = []; this.failed = 0; }
  call(f, ...a) { try { return f(...a); } catch (e) { if (this.failed++ < 5) log("error", e); } }
  // ---- timers stand still while another screen shows
  timer(delay, period, f, arg) {
    const id = this.nextTimer++, t = { period, f, arg, h: 0 }; this.timers.set(id, t);
    const go = (ms) => { t.h = later(() => { if (!this.live || !this.timers.has(id)) return; if (this.paused) { go(100); return; } if (!period) this.timers.delete(id); this.call(f, arg); if (period) go(Math.max(16, period)); }, Math.max(0, ms)); }; go(delay || 0); return id;
  }
  stop(id) { const t = this.timers.get(id); if (t) { stopLater(t.h); this.timers.delete(id); } }
  widget(type, cfg, home) {
    const run = this, c = { ...(cfg || {}) }, w = { type, c, on: {}, kids: type === "GROUP" ? [] : null, box: null };
    if (!KNOWN.includes(type)) { once("w" + type, `Unknown element: ${type}`); } else if (!DRAW[type]) once("w" + type, `Facet doesn't draw this element yet: ${type}`);
    if (type.startsWith("WATCHFACE_EDIT_") && c.edit_id !== undefined) { const st = fs["edit:" + c.edit_id]; w.pick = st !== undefined ? st : c.default_type ?? c.default_id; w.edit = c; if (type !== "WATCHFACE_EDIT_MASK") this.edits.push(w); }
    const api = {
      setProperty(k, v) { dirty = true; if (k === "@more" || (k && typeof k === "object")) { Object.assign(c, v || k); if (v && v.anim_status !== undefined) { w.t0 = undefined; w.ended = false; } return; } if (k === "anim_status") { if (v === 1) { w.t0 = undefined; w.ended = false; } } if (k !== undefined) c[k] = v; },
      getProperty(k, more) {
        if (k === "@more") return { ...c, ...(more || {}) }; if (k === "@type") return w.pick; if (k === "@paused" || k === "@stopped") return c.anim_status === 0; if (k === "@running") return c.anim_status !== 0;
        if (k === "@config") { const o = (c.config || []).find((q) => q.id === w.pick) || (c.config || [])[0] || {}, r = {}; for (const h of ["hour", "minute", "second"]) for (const q in o[h] || {}) r[`${h}_${q}`] = o[h][q]; return r; }
        if (k === "visible") return c.visible !== false; const v = c[k]; if (v === undefined && (k === "w" || k === "h") && w.box) return k === "w" ? w.box[2] - w.box[0] : w.box[3] - w.box[1]; return v;
      },
      addEventListener(e, f) { (w.on[e] ||= []).push(f); }, removeEventListener(e, f) { w.on[e] = (w.on[e] || []).filter((q) => q !== f); },
      getType: () => type, getId: () => w.id, setAlpha(a) { c.alpha = a; dirty = true; }, setEnable() { },
      createWidget: (t, q) => run.widget(t, q, w), deleteWidget: (q) => run.remove(q),
    };
    w.api = api; api.$w = w; w.id = this.widgets.length; (home && home.kids ? home.kids : this.widgets).push(w); dirty = true; return api;
  }
  remove(api) { const w = api && api.$w; if (!w) return; const cut = (l) => { const i = l.indexOf(w); if (i >= 0) { l.splice(i, 1); return true; } return l.some((k) => k.kids && cut(k.kids)); }; cut(this.widgets); dirty = true; }
  start() {
    const env = environment(this), names = Object.keys(env), go = (src, name) => new Function(...names, src + `\n//# sourceURL=${name}`)(...Object.values(env));
    try { if (appCode) go(appCode, "app.js"); } catch (e) { log("warn", "app.js:", e); }
    const app = env.__$$hmAppManager$$__.currentApp; app.app ||= {}; app.app.__globals__ ||= { px: (v) => +v, lang: "en-US", gettext: (k) => k };
    // the real band runs the script again and again in one place, so a name defined outside its block can't be defined a second time and the screen stays black
    try { new Function(code + "\n;\n" + code); } catch (e) { const n = /'([^']+)' has already been declared/.exec(e.message); if (n) { log("error", `This face stays black on a real Smart Band 7: "${n[1]}" is defined outside of the script's own block.`); return; } }
    try { go(code, "watchface/index.js"); } catch (e) { log("error", e); }
    const m = app.current.module; if (!m) { once("nomod", "The face's script didn't start a watch face."); return; }
    this.module = m; if (m.onInit) this.call(() => m.onInit()); if (m.build) this.call(() => m.build()); this.delegates("resume_call");
  }
  delegates(k) { const all = (l) => l.forEach((w) => { if (w.type === "WIDGET_DELEGATE" && w.c[k]) this.call(w.c[k]); if (w.kids) all(w.kids); }); all(this.widgets); }
  end() { this.live = false; if (this.module && (this.module.onDestroy || this.module.onDestory)) this.call(() => (this.module.onDestroy || this.module.onDestory).call(this.module)); for (const t of this.timers.values()) stopLater(t.h); this.timers.clear(); }
  /** Tells the script's sensors what changed since the last frame. */
  tell() {
    const d = new RealDate(now()), s = { min: d.getHours() * 60 + d.getMinutes(), day: d.toDateString(), sec: d.getSeconds(), rev: vRev, v: { ...V } }, o = this.last; this.last = s; if (!o) return true;
    if (o.min !== s.min) this.fire("TIME", "MINUTEEND"); if (o.day !== s.day) this.fire("TIME", "DAYCHANGE");
    if (o.rev !== s.rev) for (const [id, k] of [["BATTERY", "battery"], ["STEP", "steps"], ["CALORIE", "calories"], ["HEART", "heart"], ["DISTANCE", "distance"], ["STAND", "stand"], ["SPO2", "spo2"], ["STRESS", "stress"]]) if (o.v[k] !== s.v[k]) { this.fire(id, "CHANGE"); this.fire(id, "LAST"); this.fire(id, "CURRENT"); }
    return o.sec !== s.sec || o.rev !== s.rev || o.min !== s.min;
  }
  fire(id, ev) { for (const e of this.events) if (e.id === id && e.ev === ev) this.call(e.f); }
  draw() {
    g.setTransform(1, 0, 0, 1, 0, 0); g.globalAlpha = 1; g.fillStyle = "#000"; g.fillRect(0, 0, W, H); count = 0; area = 0; this.moving = false; this.hits = [];
    const each = (l, ox, oy) => {
      for (const w of l) {
        const c = w.c; w.box = null; if (c.visible === false || (c.show_level && !(c.show_level & this.level))) continue;
        if (w.kids) { g.save(); g.translate(c.x || 0, c.y || 0); each(w.kids, ox + (c.x || 0), oy + (c.y || 0)); g.restore(); continue; }
        const f = DRAW[w.type]; if (!f) continue; g.globalAlpha = c.alpha !== undefined && w.type !== "FILL_RECT" && w.type !== "TEXT" ? Math.max(0, Math.min(1, c.alpha / 255)) : 1;
        try { const b = f(c, w); if (b) { w.box = [b[0] + ox, b[1] + oy, b[2] + ox, b[3] + oy]; this.hits.push(w); } } catch (e) { once("x" + w.type, `${w.type}: ${e.message}`); } g.globalAlpha = 1;
      }
    }; each(this.widgets, 0, 0);
    if (marks) for (const w of this.hits) if (w.type === "IMG_CLICK" || w.type === "BUTTON" || w.on.click_down || w.on.click_up) { const [a, b, c, d] = w.box; g.strokeStyle = "rgba(255,196,0,.95)"; g.lineWidth = 1; g.strokeRect(a - 1.5, b - 1.5, c - a + 3, d - b + 3); }
  }
  pointer(kind, x, y) {
    const hit = () => [...(this.hits || [])].reverse().find((w) => (w.type === "IMG_CLICK" || w.type === "BUTTON" || Object.keys(w.on).length) && w.box && x >= w.box[0] && x <= w.box[2] && y >= w.box[1] && y <= w.box[3]), ev = { x, y }, fire = (w, k) => (w.on[k] || []).forEach((f) => this.call(f, ev));
    if (kind === "down") { const w = (this.held = hit()); if (w) { w.down = true; dirty = true; fire(w, "click_down"); } return; }
    const w = this.held; if (!w) return;
    if (kind === "move") { fire(w, "move"); return; }
    w.down = false; dirty = true; this.held = null; if (kind !== "up") return; fire(w, "click_up"); fire(w, "select");
    if (hit() === w) { if (w.type === "BUTTON" && w.c.click_func) this.call(w.c.click_func, w.api); if (w.type === "IMG_CLICK") say({ t: "opens", name: OPENS[w.c.type] || "" }); }
  }
  size() { let n = 0; const all = (l) => l.forEach((w) => { n++; if (w.kids) all(w.kids); }); all(this.widgets); return n; }
}

function environment(run) {
  const T = () => new RealDate(now()), sensor = (id, o) => Object.assign(o, { addEventListener(ev, f) { run.events.push({ id, ev: typeof ev === "string" ? ev : "CHANGE", f }); }, removeEventListener(ev, f) { run.events = run.events.filter((e) => !(e.id === id && e.f === f)); } });
  const live = (id, get) => { const o = sensor(id, {}); for (const k in get) Object.defineProperty(o, k, { get: get[k], enumerable: true }); return o; };
  const make = {
    TIME: () => Object.assign(live("TIME", { utc: () => Math.floor(now()), year: () => T().getFullYear(), month: () => T().getMonth() + 1, day: () => T().getDate(), hour: () => T().getHours(), minute: () => T().getMinutes(), second: () => T().getSeconds(), week: () => T().getDay() || 7, format_hour: () => (V.h12 ? T().getHours() % 12 || 12 : T().getHours()),
      lunar_year: () => T().getFullYear(), lunar_month: () => T().getMonth() + 1, lunar_day: () => T().getDate(), lunar_festival: () => "INVALID", lunar_solar_term: () => "INVALID", solar_festival: () => "INVALID" }), { event: { MINUTEEND: "MINUTEEND", DAYCHANGE: "DAYCHANGE" }, getLunarMonthCalendar: () => ({ lunar_days_array: [], day_count: 0 }), getShowFestival: () => "" }),
    BATTERY: () => live("BATTERY", { current: () => V.battery }), STEP: () => live("STEP", { current: () => V.steps, target: () => V.stepGoal }), CALORIE: () => live("CALORIE", { current: () => V.calories, target: () => V.calGoal }),
    HEART: () => Object.assign(live("HEART", { current: () => V.heart, last: () => V.heart, today: () => Array.from({ length: T().getHours() * 60 + T().getMinutes() }, (_, i) => Math.round(V.heart + 14 * Math.sin(i / 37) + 6 * Math.sin(i / 7))) }), { event: { CURRENT: "CURRENT", LAST: "LAST" } }),
    PAI: () => live("PAI", { totalpai: () => 76, dailypai: () => 18, prepai0: () => 8, prepai1: () => 12, prepai2: () => 5, prepai3: () => 14, prepai4: () => 9, prepai5: () => 10, prepai6: () => 18 }), DISTANCE: () => live("DISTANCE", { current: () => V.distance }), STAND: () => live("STAND", { current: () => V.stand, target: () => V.standGoal }),
    WEATHER: () => sensor("WEATHER", { curAirIconIndex: ICON[V.weather] ?? 0, getForecastWeather: () => { const s = { sunrise: { hour: (V.sunrise / 60) | 0, minute: V.sunrise % 60 }, sunset: { hour: (V.sunset / 60) | 0, minute: V.sunset % 60 } }; return { cityName: "Istanbul", forecastData: { data: [0, 1, 2, 3, 4, 5, 6].map((i) => ({ high: V.tempMax - i, low: V.tempMin - i, index: ICON[V.weather] ?? 0 })), count: 7 }, tideData: { data: Array(7).fill(s), count: 7 } }; } }),
    FAT_BURRING: () => live("FAT", { current: () => 24, target: () => 30 }), SPO2: () => Object.assign(live("SPO2", { current: () => V.spo2, time: () => 0, hourAvgofDay: () => Array(24).fill(V.spo2) }), { start() { }, stop() { } }), BODY_TEMP: () => live("TEMP", { current: () => 36.5, timeinterval: () => 5 }), STRESS: () => live("STRESS", { current: () => V.stress, time: () => Math.floor(now()) }),
    VIBRATE: () => ({ motortype: 0, motorenable: 0, crowneffecton: 0, scene: 0, start() { say({ t: "vibrate" }); }, stop() { } }), WEAR: () => live("WEAR", { current: () => 1 }), WORLD_CLOCK: () => ({ init() { }, uninit() { }, getWorldClockCount: () => 0, getWorldClockInfo: () => null }),
    SLEEP: () => sensor("SLEEP", { updateInfo() { }, getBasicInfo: () => ({ score: V.sleep, deepMin: 90, startTime: 1380, endTime: 420 }), getTotalTime: () => V.sleep * 5, getSleepStageData: () => [], getSleepStageModel: () => ({ WAKE_STAGE: 7, REM_STAGE: 8, LIGHT_STAGE: 4, DEEP_STAGE: 5 }), getSleepHrData: () => [] }), MUSIC: () => sensor("MUSIC", { isPlaying: false, title: "", artist: "", audInit() { }, audPlay() { }, audPause() { }, audPrev() { }, audNext() { } }), ACTIVITY: () => sensor("ACTIVITY", { getActivityInfo: () => ({}) }),
  };
  const hmUI = {
    widget: same(KNOWN), prop: PROPS, data_type: TYPES, edit_type: TYPES, createWidget: (t, c) => run.widget(t, c), deleteWidget: (w) => run.remove(w), getTextLayout: (t, o) => words({ text: t, text_size: o.text_size, w: o.text_width, text_style: 2 }, true), showToast: (o) => log("print", "toast:", o && o.text), setLayerScrolling() { }, setStatusBarVisible() { }, updateStatusBarTitle() { }, setScrollView() { }, getRtlLayout: () => false, redraw() { dirty = true; },
    show_level: { ONLY_NORMAL: 1, ONLY_AOD: 2, ONAL_AOD: 2, ONLY_EDIT: 4, ALL: 7 }, align: { LEFT: "left", RIGHT: "right", CENTER_H: "center_h", CENTER_V: "center_v", TOP: "top", BOTTOM: "bottom" }, text_style: { NONE: 0, CHAR_WRAP: 2, WRAP: 2, ELLIPSIS: 3 }, system_status: { CLOCK: "CLOCK", DISCONNECT: "DISCONNECT", DISTURB: "DISTURB", LOCK: "LOCK" }, anim_status: { START: 1, PAUSE: 0, RESUME: 1, STOP: 0 }, date: { MONTH: "MONTH", DAY: "DAY", YEAR: "YEAR", WEEK: "WEEK" }, event: { CLICK_DOWN: "click_down", CLICK_UP: "click_up", MOVE: "move", MOVE_IN: "move_in", MOVE_OUT: "move_out", SELECT: "select" }, time_type: {},
  };
  const keep = () => say({ t: "store", data: JSON.stringify(fs) }), enc = new TextEncoder(), dec = new TextDecoder(), open = new Map(); let fd = 1;
  const file = (n) => { const s = fs["file:" + n]; if (s !== undefined) return Uint8Array.from(atob(s), (c) => c.charCodeAt(0)); return null; }, write = (n, b) => { let s = ""; for (const x of b) s += String.fromCharCode(x); fs["file:" + n] = btoa(s); keep(); };
  const hmFS = { O_RDONLY: 0, O_WRONLY: 1, O_RDWR: 2, O_APPEND: 8, O_CREAT: 16, O_EXCL: 64, O_TRUNC: 32, SEEK_SET: 0, SEEK_CUR: 1, SEEK_END: 2,
    open(n, fl) { let b = file(n); if (!b || fl & 32) { if (!(fl & 16) && !b) return -1; b = new Uint8Array(0); } open.set(fd, { n, b, p: fl & 8 ? b.length : 0 }); return fd++; }, open_asset(n) { const b = files.get("assets/" + n); if (!b) return -1; open.set(fd, { n, b, p: 0, ro: true }); return fd++; }, close(f) { return open.delete(f) ? 0 : -1; }, seek(f, p, w) { const o = open.get(f); if (o) o.p = w === 1 ? o.p + p : w === 2 ? o.b.length + p : p; return 0; },
    read(f, buf, at, n) { const o = open.get(f); if (!o) return -1; const s = o.b.subarray(o.p, o.p + n); new Uint8Array(buf).set(s, at); o.p += s.length; return 0; }, write(f, buf, at, n) { const o = open.get(f); if (!o || o.ro) return -1; const s = new Uint8Array(buf, at, n); if (o.p + n > 1e6) return -1; if (o.p + n > o.b.length) { const q = new Uint8Array(o.p + n); q.set(o.b); o.b = q; } o.b.set(s, o.p); o.p += n; write(o.n, o.b); return 0; },
    stat(n) { const b = file(n); return b ? [{ size: b.length, mode: 0, mtime: 0 }, 0] : [null, 1]; }, stat_asset(n) { const b = files.get("assets/" + n); return b ? [{ size: b.length }, 0] : [null, 1]; }, remove(n) { delete fs["file:" + n]; keep(); return 0; }, rename(a, b) { const s = file(a); if (!s) return 1; write(b, s); delete fs["file:" + a]; keep(); return 0; }, mkdir: () => 0, readdir: () => [Object.keys(fs).filter((k) => k.startsWith("file:")).map((k) => k.slice(5)), 0] };
  for (const [k, d, f] of [["Bool", false, Boolean], ["Int", 0, (v) => v | 0], ["Int64", 0, Number], ["Double", 0, Number], ["Chars", "", String]]) { hmFS["SysProSet" + k] = (n, v) => { fs["pro:" + n] = f(v); keep(); return 0; }; hmFS["SysProGet" + k] = (n) => (fs["pro:" + n] !== undefined ? fs["pro:" + n] : k === "Chars" ? undefined : d); }
  const nop = () => 0, hmSetting = { getTimeFormat: () => (V.h12 ? 0 : 1), getScreenType: () => (run.level === 2 ? 3 : 1), screen_type: { WATCHFACE: 1, SETTINGS: 2, AOD: 3, APP: 4 }, getDeviceInfo: () => ({ width: W, height: H, screenShape: 0, deviceName: "Xiaomi Smart Band 7", keyNumber: 0, deviceSource: 262 }), getLanguage: () => 2, getUserData: () => ({ age: 30, height: 175, weight: 70, gender: 2, nickName: "", region: "tr" }), getDiskInfo: () => ({ total: 1e8, free: 3e7, app: 1e6, watchface: 4e6, music: 0, system: 6e7 }), getMileageUnit: nop, getDateFormat: () => 1, getWeightTarget: () => 70, getSleepTarget: () => 480, getWeightUnit: nop, getBrightness: () => 60, setBrightness: nop, getScreenAutoBright: () => true, setScreenAutoBright: nop, setBrightScreen: nop, setBrightScreenCancel: nop, setScreenOff: nop, setScreenOff_: nop, getSystemInfo: () => ({ osVersion: "1.0", firmwareVersion: "2.1.0.1", minAPI: "1.0.0" }), getSystemMode: nop };
  const hmApp = { startApp: (o) => { say({ t: "opens", name: (o && (OPENS[o.url] || String(o.url || "").replace(/(Screen|HomeScreen)$/, ""))) || "an app" }); }, gotoPage: nop, reloadPage: nop, goBack: nop, gotoHome: nop, exit: nop, registerGestureEvent: nop, unregisterGestureEvent: nop, registerKeyEvent: nop, unregisterKeyEvent: nop, registerSpinEvent: nop, unregisterSpinEvent: nop, getPackageInfo: () => ({ type: "watchface", appId: 0, name: "", version: { name: "1.0", code: 1 } }), packageInfo: () => ({ type: "watchface", name: "" }), alarmNew: nop, alarmCancel: nop, setLayerX: nop, setLayerY: nop, getLayerX: nop, getLayerY: nop, setScreenKeep: nop, gesture: { UP: 1, DOWN: 2, LEFT: 3, RIGHT: 4 }, key: {}, action: {} };
  const con = { log: (...a) => log("print", ...a), info: (...a) => log("print", ...a), debug: (...a) => log("print", ...a), warn: (...a) => log("warn", ...a), error: (...a) => log("error", ...a) };
  const logger = { getLogger: (n) => { const f = (...a) => log("print", `[${n}]`, ...a); return { log: f, info: f, debug: f, warn: f, error: f }; } }, app = { app: null, current: { module: null }, pid: 1, getApp: () => app.app };
  class Blank { constructor() { } }
  const set = (c) => (app.current.module = c), DeviceRuntimeCore = { version: "1.0.1", App: (c) => ({ __globals__: { px: (v) => +v, lang: "en-US", gettext: (k) => k }, _options: c, ...c }), WatchFace: set, Page: set, AppWidget: set, WidgetFactory: Blank, HmDomApi: Blank, HmLogger: logger, HmUtils: { gettextFactory: (t, l, d) => { const q = (t && (t[l] || t[d])) || {}; return (k) => q[k]; }, Lang: Blank, getLanguage: () => "en-US", getPx: () => (v) => +v, measureTextWidth: (t, s) => words({ text: t, text_size: s }, true).width }, Buffer: Uint8Array };
  const setI = (f, ms, ...a) => run.timer(ms, Math.max(16, ms || 16), () => f(...a)), setT = (f, ms, ...a) => run.timer(ms, 0, () => f(...a)), clear = (i) => run.stop(i);
  return { hmUI, hmFS, hmSetting, hmApp, hmBle: { connectStatus: () => !!V.bt, addListener() { }, removeListener() { }, createConnect() { }, disConnect() { }, send() { } }, hmSensor: { id: same(Object.keys(make)), event: { CHANGE: "CHANGE", CURRENT: "CURRENT", LAST: "LAST" }, createSensor: (id) => { const f = make[id]; if (!f) { once("s" + id, `Unknown sensor: ${id}`); return sensor(String(id), {}); } return f(); } },
    timer: { createTimer: (d, p, f, a) => run.timer(d, p, f, a), stopTimer: (i) => run.stop(i) }, DeviceRuntimeCore, Logger: logger, __$$hmAppManager$$__: { currentApp: app }, console: con, Date: FaceDate, setTimeout: setT, clearTimeout: clear, setInterval: setI, clearInterval: clear, px: (v) => +v, globalNS: {} };
}

// ------------------------------------------------------------------ talking to the page
const slots = () => (base ? base.edits.filter((w) => w.type !== "WATCHFACE_EDIT_FG_MASK").map((w) => { const c = w.edit, o = c.optional_types || c.bg_config || c.config || []; return { ref: c.edit_id, sel: Math.max(0, o.findIndex((k) => (k.type ?? k.id) === w.pick)), options: o.map((k, i) => ({ v: k.type ?? k.id, name: k.title_en || (typeof k.type === "string" ? k.type : `Option ${i + 1}`) })) }; }) : []);
function begin() { if (base) base.end(); if (run && run !== base) run.end(); run = base = new Run(1); base.start(); dirty = true; say({ t: "slots", slots: slots() }); }
function screen(s) {
  if (s === "ON") { if (run !== base) { run.end(); run = base; base.paused = false; base.last = null; base.delegates("resume_call"); } }
  else if (run === base) { base.delegates("pause_call"); base.paused = true; run = new Run(2); if (s === "AOD") run.start(); }
  else if (s === "AOD" && !run.module) run.start();
  dirty = true;
}
self.onmessage = (m) => {
  const d = m.data; if (d.now !== undefined) { realAt = RealDate.now(); offset = d.now - realAt; speed = d.speed; }
  switch (d.t) {
    case "open": files = d.files; V = d.values; code = d.code; appCode = d.app; try { fs = JSON.parse(d.store || "{}"); } catch { fs = {}; } begin(); say({ t: "ready" }); break;
    case "values": V = d.values; vRev++; dirty = true; break;
    case "screen": screen(d.s); break;
    case "pointer": run.pointer(d.k, d.x, d.y); break;
    case "slot": { const s = slots().find((q) => q.ref === d.ref), o = s && s.options[d.i]; if (o) { fs["edit:" + d.ref] = o.v; say({ t: "store", data: JSON.stringify(fs) }); begin(); } break; }
    case "frame": {
      if (d.marks !== marks) { marks = d.marks; dirty = true; }
      if (run.tell() || run.moving) dirty = true;
      if (!dirty && !d.force) { say({ t: "frame" }); break; }
      dirty = false; const a = performance.now(); run.draw(); const b = canvas.transferToImageBitmap();
      say({ t: "frame", b, ms: performance.now() - a, pics: count, px: area, objects: run.size(), timers: run.timers.size }, [b]);
    }
  }
};
