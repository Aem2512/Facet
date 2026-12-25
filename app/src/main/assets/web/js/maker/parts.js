// The elements of the maker: what each one draws, which of the band's own parts it becomes, and
// which settings it has. A part's x and y are relative to the element's place.
import { shape, finish, trim, inked, canvas, rgb, mix } from "./raster.js";
import { thin, pace } from "./light.js";

// ------------------------------------------------------------------ what the band can tell a face
export const SRC = {
  steps: { n: "Steps", src: "0821", d: 5, icon: "steps" }, stepsPct: { n: "Step Goal", src: "1021", d: 3, u: "%", icon: "target", pct: 1 },
  heart: { n: "Heart Rate", src: "0822", d: 3, icon: "heart", min: 40, max: 200 },
  calories: { n: "Calories", src: "0823", d: 4, icon: "calories" }, calPct: { n: "Calorie Goal", src: "1023", d: 3, u: "%", icon: "calories", pct: 1 },
  stand: { n: "Standing", src: "0824", d: 2, icon: "stand" }, standPct: { n: "Standing Goal", src: "1024", d: 3, u: "%", icon: "stand", pct: 1 },
  spo2: { n: "Blood Oxygen", src: "0825", d: 3, u: "%", icon: "spo2", min: 80, max: 100 }, stress: { n: "Stress", src: "0826", d: 3, icon: "stress", pct: 1 },
  sleep: { n: "Sleep Score", src: "0828", d: 3, icon: "sleep", pct: 1 },
  battery: { n: "Battery", src: "0841", d: 3, u: "%", icon: "battery", pct: 1 }, temp: { n: "Temperature", src: "2031", d: 3, u: "°", icon: "temp", min: -10, max: 40 },
  hour: { n: "Hour", src: "0811", d: 2, icon: "clock", min: 0, max: 24 }, minute: { n: "Minute", src: "1011", d: 2, icon: "clock", min: 0, max: 60 },
  second: { n: "Second", src: "1811", d: 2, icon: "timer", min: 0, max: 60, sec: 1 }, day: { n: "Day", src: "1812", d: 2, icon: "calendar", min: 0, max: 31 },
  month: { n: "Month", src: "1012", d: 2, icon: "calendar", min: 0, max: 12 },
};
const PROGRESS = ["stepsPct", "battery", "calPct", "standPct", "heart", "spo2", "stress", "sleep", "temp", "hour", "minute", "second", "day", "month"];

const LANG = {
  en: { n: "English", d: "Sunday Monday Tuesday Wednesday Thursday Friday Saturday", m: "January February March April May June July August September October November December", ds: 3, ms: 3 },
  tr: { n: "Türkçe", d: "Pazar Pazartesi Salı Çarşamba Perşembe Cuma Cumartesi", m: "Ocak Şubat Mart Nisan Mayıs Haziran Temmuz Ağustos Eylül Ekim Kasım Aralık", dl: "Paz Pzt Sal Çar Per Cum Cmt", ms: 3 },
  de: { n: "Deutsch", d: "Sonntag Montag Dienstag Mittwoch Donnerstag Freitag Samstag", m: "Januar Februar März April Mai Juni Juli August September Oktober November Dezember", ds: 2, ms: 3 },
  fr: { n: "Français", d: "Dimanche Lundi Mardi Mercredi Jeudi Vendredi Samedi", m: "Janvier Février Mars Avril Mai Juin Juillet Août Septembre Octobre Novembre Décembre", ds: 3, ml: "Janv Févr Mars Avr Mai Juin Juil Août Sept Oct Nov Déc" },
  es: { n: "Español", d: "Domingo Lunes Martes Miércoles Jueves Viernes Sábado", m: "Enero Febrero Marzo Abril Mayo Junio Julio Agosto Septiembre Octubre Noviembre Diciembre", ds: 3, ms: 3 },
  it: { n: "Italiano", d: "Domenica Lunedì Martedì Mercoledì Giovedì Venerdì Sabato", m: "Gennaio Febbraio Marzo Aprile Maggio Giugno Luglio Agosto Settembre Ottobre Novembre Dicembre", ds: 3, ms: 3 },
};
function words(e, what) {
  const own = (what === "d" ? e.ownD : e.ownM) || "", l = LANG[e.lang] || LANG.en, n = what === "d" ? 7 : 12;
  let a = l[what].split(" ");
  if (!e.long) a = l[what + "l"] ? l[what + "l"].split(" ") : a.map((w) => w.slice(0, l[what + "s"]));
  if (e.lang === "own") { const o = own.split(",").map((s) => s.trim()); a = Array.from({ length: n }, (_, i) => o[i] || a[i]); }
  const loc = LANG[e.lang] ? e.lang : "en";
  return a.map((w) => (e.caps === "lower" ? w.toLocaleLowerCase(loc) : e.caps === "title" ? w : w.toLocaleUpperCase(loc)));
}

/** Weather codes and their icons; a code without one shows the last one before it. */
const SKY = [[0, "sun", "#ffc93c"], [1, "partly", "#ffd873"], [2, "cloud", "#c9d3df"], [3, "showers", "#6db7ff"], [4, "storm", "#b493ff"], [6, "sleet", "#a9d8ff"], [7, "rain", "#5aa9ff"], [9, "rain_heavy", "#3f8dff"],
  [13, "snow", "#e6f3ff"], [16, "snow_heavy", "#ffffff"], [18, "fog", "#aeb7c2"], [19, "sleet", "#a9d8ff"], [20, "haze", "#d9b98a"], [21, "rain", "#5aa9ff"], [26, "snow", "#e6f3ff"], [29, "haze", "#d9b98a"], [99, null], [301, "rain", "#5aa9ff"], [302, "snow", "#e6f3ff"]];

/** What a tap or an editable part can open on the band. */
export const OPEN = [
  ["Steps", 0x01370001, "steps", "steps", "stepsPct"], ["Heartrate", 0x00570001, "heart", "heart", "heart", "Heart Rate"], ["Battery", 0x00040001, "battery", "battery", "battery"],
  ["Weather", 0x02170001, "partly", "temp", "temp"], ["Calorie", 0x01370001, "calories", "calories", "calPct", "Calories"], ["Calendar", 0x04570001, "calendar", "day", "day"],
  ["Sleep", 0x00c70001, "sleep", "sleep", "sleep"], ["Stress", 0x00370001, "stress", "stress", "stress"], ["SpO2", 0x00e70001, "spo2", "spo2", "spo2", "Blood Oxygen"], ["StandUp", 0x01370001, "stand", "stand", "standPct", "Standing"],
  ["Alarm", 0x02870001, "alarm"], ["Timer", 0x02670001, "timer"], ["Stopwatch", 0x02070001, "stopwatch"], ["World clock", 0x03b70001, "earth"], ["Music", 0x01570001, "music"], ["Flashlight", 0x01a70001, "flashlight"],
  ["Sport", 0x00f70001, "run", null, null, "Workout"], ["Vitality", 0x03670001, "spark"], ["Breath", 0x00470001, "lungs", null, null, "Breathing"], ["Women", 0x01f70001, "flower", null, null, "Cycle"], ["Tomato", 0x03a70001, "hourglass", null, null, "Focus"],
  ["Camera", 0x01c70001, "camera"], ["Find phone", 0x02770001, "phone", null, null, "Find Phone"], ["Scheduler", 0x01b70001, "calendar", null, null, "Schedule"], ["Todo", 0x03c70001, "check", null, null, "To-Do"],
].map(([id, code, icon, val, arc, n]) => ({ id, code, icon, val, arc, n: n || id }));

// ------------------------------------------------------------------ helpers
const P2 = Math.PI * 2, rad = (d) => (d * Math.PI) / 180;
const fine = (w, h, q) => { const a = w * h, m = a > 70000 ? 2 : a > 24000 ? 3 : 4; return Math.min(m, q); };
const reach = (e) => Math.ceil((e.glow || 0) * 1.6) + 2;                // room for the glow around a shape
let ruler = null;
const measure = (css, track = 0) => { ruler = ruler || canvas(4, 4).getContext("2d"); ruler.font = css; ruler.letterSpacing = track + "px"; return ruler; };

function text(g, css, s, x, y, track = 0) { g.font = css; g.letterSpacing = track + "px"; g.textAlign = "left"; g.textBaseline = "alphabetic"; g.fillText(s, x, y); }

/** Half the height of the digits: texts stand centred on their element's place. */
function caps(css) { const m = measure(css).measureText("0"); return { up: m.actualBoundingBoxAscent, dn: m.actualBoundingBoxDescent, mid: (m.actualBoundingBoxAscent - m.actualBoundingBoxDescent) / 2, h: m.actualBoundingBoxAscent + m.actualBoundingBoxDescent }; }

/**
 * A line of text that may lie on an arc, turned, with moving parts in it. Tokens:
 * { lit } fixed text, { dig, src } one digit, { dig, src, values, chars } a digit picked by a
 * value, { pick, src, values, al } a word picked by a value. bend: 0, or the radius of the arc
 * (over it if positive, under it if negative).
 */
function line(e, env, toks, o = {}) {
  const size = o.size || e.size, css = env.fonts.css(e, size), tr = ((e.track || 0) * size) / 100, C = caps(css), R = e.bend || 0, dy = o.dy || 0, pad = reach(e);
  const wide = (s) => measure(css, tr).measureText(s).width;
  const D = Math.max(...[..."0123456789"].map(wide));
  for (const t of toks) t.w = t.lit !== undefined ? wide(t.lit) : t.dig ? D : Math.max(...t.pick.map(wide));
  const total = toks.reduce((n, t) => n + t.w, 0) - tr;
  let s = -total / 2;
  const turn = rad(e.rot || 0), cos = Math.cos(turn), sin = Math.sin(turn);
  const at = (q) => {                                                   // the point and direction at length q along the line
    let x, y, a = 0;
    if (!R) { x = q; y = dy; } else if (R > 0) { a = q / R; x = R * Math.sin(a); y = R - R * Math.cos(a) + dy; } else { const r = -R; a = -q / r; x = r * Math.sin(-a); y = -r + r * Math.cos(-a) + dy; }
    return [x * cos - y * sin, x * sin + y * cos, a + turn];
  };
  const gb = o.gb || [-total / 2, -C.h / 2 + dy, total, C.h];
  const out = [], pool = new Map();
  for (const t of toks) {
    const flat = !R && !e.rot, same = flat && t.dig && upright(e), mid = same ? Math.round(s + t.w / 2) : s + t.w / 2, [px, py] = at(mid);
    const A = t.w / 2 + size * 0.15, B = size * 0.68, half = Math.ceil(flat ? A : Math.hypot(A, B)) + pad, high = flat ? Math.ceil(B) + pad : half;
    const ox = Math.floor(px) - half, oy = Math.floor(py) - high, w = 2 * half, h = 2 * high, q = fine(w, h, env.q);
    const draw = (str, al) => {
      const m = shape(w, h, q, (g) => {
        if (!str) return;
        g.translate(-ox, -oy);
        const sw = wide(str) - tr, from = t.dig ? mid - tr / 2 - sw / 2 : al === "r" ? s + t.w - tr - sw : al === "l" ? s : mid - tr / 2 - sw / 2;
        if (!R) { const [x, y, a] = at(from); g.translate(x, y); g.rotate(a); text(g, css, str, 0, C.mid, tr); return; }
        let p = from;
        for (const ch of str) { const cw = wide(ch) - tr, [x, y, a] = at(p + cw / 2); g.save(); g.translate(x, y); g.rotate(a); text(g, css, ch, -cw / 2, C.mid); g.restore(); p += cw + tr; }
      });
      return finish(m, t.c ? plain(e, t.c) : e, [gb[0] - ox, gb[1] - oy, gb[2], gb[3]]);
    };
    // digits on whole pixels share their pictures
    const digit = (c) => { if (!same) return draw(c); const k = `${c}|${t.c || ""}|${dy}`; if (!pool.has(k)) pool.set(k, draw(c)); return pool.get(k); };
    const add = (p, frames) => { const k = trim(frames); out.push({ ...p, frames: k.frames, x: ox + k.x, y: oy + k.y }); };
    if (t.lit !== undefined) {
      if (t.lit.trim()) { const c = draw(t.lit, "l"), k = trim([c]); if (t.blink && !env.aod) out.push({ t: "anim", frames: [k.frames[0], canvas(k.frames[0].width, k.frames[0].height)], ms: 1000, x: ox + k.x, y: oy + k.y }); else out.push({ t: "img", c: k.frames[0], x: ox + k.x, y: oy + k.y }); }
    } else if (t.dig && !t.values) add({ t: "num", src: t.src, digits: 1, align: 1, pad: true, gap: 0 }, [..."0123456789", ""].map(digit));
    else add({ t: "list", src: t.src, values: t.values }, t.dig ? t.chars.map(digit) : t.pick.map((c) => draw(c, t.al)));
    s += t.w;
  }
  const hw = total / 2 + 2, hh = C.h / 2 + 3;
  let bx = [1e9, 1e9, -1e9, -1e9];
  for (let i = 0; i <= 12; i++) { const [x, y, a] = at(-hw + (2 * hw * i) / 12); for (const k of [-hh, hh]) { const X = x - Math.sin(a) * k, Y = y + Math.cos(a) * k; bx = [Math.min(bx[0], X), Math.min(bx[1], Y), Math.max(bx[2], X), Math.max(bx[3], Y)]; } }
  return { parts: out, box: bx, total, cap: C.h };
}

const T2 = (src10, src1, all, zero, tens, from) => [zero ? { dig: 1, src: src10 } : { dig: 1, src: all, values: from, chars: tens }, { dig: 1, src: src1 }];
function hourToks(e) {
  if (!e.h12) return T2("0A11", "0911", "0811", e.zero !== false, ["", "1", "2"], [0, 10, 20]);
  const z = e.zero ? "0" : "", h = (i) => String(i % 12 || 12);
  return [{ dig: 1, src: "0811", values: [0, 1, 10, 13, 22], chars: ["1", z, "1", z, "1"] }, { dig: 1, src: "0811", values: Array.from({ length: 24 }, (_, i) => i), chars: Array.from({ length: 24 }, (_, i) => h(i).slice(-1)) }];
}
const MIN = () => [{ dig: 1, src: "1211" }, { dig: 1, src: "1111" }], SEC = () => [{ dig: 1, src: "1A11" }, { dig: 1, src: "1911" }];
const paintAll = (l, c) => (c ? l.map((t) => ({ ...t, c })) : l);
const join = (...r) => { const b = r.map((x) => x.box); return { parts: r.flatMap((x) => x.parts), box: [Math.min(...b.map((x) => x[0])), Math.min(...b.map((x) => x[1])), Math.max(...b.map((x) => x[2])), Math.max(...b.map((x) => x[3]))] }; };

/** One fixed picture from a drawing around the element's place. */
function still(e, env, w, h, fn, gb) {
  const p = reach(e), t = rad(e.rot || 0), W = Math.abs(w * Math.cos(t)) + Math.abs(h * Math.sin(t)), H = Math.abs(w * Math.sin(t)) + Math.abs(h * Math.cos(t));
  const hw = Math.ceil(W / 2) + p, hh = Math.ceil(H / 2) + p, q = fine(2 * hw, 2 * hh, env.q);
  const c = finish(shape(2 * hw, 2 * hh, q, (g) => { g.translate(hw, hh); g.rotate(t); fn(g); }), e, gb ? [gb[0] + hw, gb[1] + hh, gb[2], gb[3]] : [p, p, 2 * hw - 2 * p, 2 * hh - 2 * p]);
  return moving(e, env, c, -hw, -hh, [-W / 2, -H / 2, W / 2, H / 2]);
}
/** Small endless movements for fixed pictures. */
function moving(e, env, c, x, y, box) {
  const fx = env.aod ? "none" : e.fx || "none";
  if (fx === "none") return { parts: [{ t: "img", c, x, y }], box };
  const n = fx === "blink" ? 2 : Math.max(8, Math.min(fx === "spin" ? 24 : 16, Math.round(((e.fxMs || 1200) / 1000) * pace(c.width * c.height)))), amp = fx === "pulse" ? 0.12 : 0, k = fx === "spin" ? Math.hypot(c.width, c.height) / Math.max(c.width, c.height) : 1 + amp, lift = fx === "float" ? 6 : 0;
  const side = fx === "spin" ? Math.ceil(Math.max(c.width, c.height) * k) : 0, w = side || Math.ceil(c.width * k), h = side || Math.ceil(c.height * k) + 2 * lift, frames = [];
  for (let i = 0; i < n; i++) {
    const f = canvas(w, h), g = f.getContext("2d", { willReadFrequently: true }), t = i / n, s = Math.sin(t * P2); g.imageSmoothingQuality = "high";
    if (fx === "blink" && i) { frames.push(f); continue; }
    g.translate(w / 2, h / 2 + (fx === "float" ? s * lift : 0)); if (fx === "spin") g.rotate(t * P2);
    if (fx === "pulse") { const z = 1 + amp * Math.max(0, s); g.scale(z, z); } if (fx === "fade") g.globalAlpha = 0.6 + 0.4 * Math.cos(t * P2);
    g.drawImage(c, -c.width / 2, -c.height / 2); frames.push(f);
  }
  const tr = trim(frames), cx = x + c.width / 2, cy = y + c.height / 2;
  return { parts: [{ t: "anim", frames: tr.frames, ms: Math.max(20, Math.round((e.fxMs || 1200) / n)), x: Math.round(cx - w / 2) + tr.x, y: Math.round(cy - h / 2) + tr.y }], box };
}

const ICON = new Map();
export function setIcons(l) { for (const i of l) ICON.set(i.id, { ...i, path: new Path2D(i.d) }); }
export const icons = () => [...ICON.values()];
function glyph(g, id, x, y, size) { const i = ICON.get(id); if (!i) return; g.save(); g.translate(x - size / 2, y - size / 2); g.scale(size / 960, size / 960); g.translate(0, 960); g.fill(i.path); g.restore(); }

export function outline(g, kind, w, h, r) {
  const a = w / 2, b = h / 2;
  g.beginPath();
  if (kind === "circle") g.ellipse(0, 0, a, b, 0, 0, P2);
  else if (kind === "ring") { g.ellipse(0, 0, a, b, 0, 0, P2); g.ellipse(0, 0, Math.max(0.1, a - r), Math.max(0.1, b - r), 0, 0, P2, true); } else if (kind === "triangle") { g.moveTo(0, -b); g.lineTo(a, b); g.lineTo(-a, b); g.closePath(); } else if (kind === "diamond") { g.moveTo(0, -b); g.lineTo(a, 0); g.lineTo(0, b); g.lineTo(-a, 0); g.closePath(); } else if (kind === "star") for (let i = 0; i < 10; i++) { const t = (i * Math.PI) / 5, k = i % 2 ? 0.45 : 1; g[i ? "lineTo" : "moveTo"](Math.sin(t) * a * k, -Math.cos(t) * b * k); } else if (kind === "hexagon") for (let i = 0; i < 6; i++) { const t = (i * Math.PI) / 3; g[i ? "lineTo" : "moveTo"](Math.sin(t) * a, -Math.cos(t) * b); } else if (kind === "heart") { g.moveTo(0, b); g.bezierCurveTo(-a * 0.4, b * 0.55, -a, b * 0.1, -a, -b * 0.4); g.bezierCurveTo(-a, -b * 1.05, -a * 0.25, -b * 1.2, 0, -b * 0.55); g.bezierCurveTo(a * 0.25, -b * 1.2, a, -b * 1.05, a, -b * 0.4); g.bezierCurveTo(a, b * 0.1, a * 0.4, b * 0.55, 0, b); } else g.roundRect(-a, -b, w, h, Math.min(kind === "pill" ? 1e4 : r, a, b));
  if (["star", "hexagon", "heart"].includes(kind)) g.closePath();
  g.fill();
}

/** A stretch of a ring with round ends, from angle a over s degrees (0 = up, clockwise). */
function band(g, r, w, a, s, round = true) {
  w = Math.min(w, r);
  const k = round ? Math.min(w / 2, (Math.abs(rad(s)) * (r - w / 2)) / 2) : 0, off = (k / Math.max(1, r - w / 2)) * Math.sign(s || 1), A = rad(a - 90) + off, B = rad(a + s - 90) - off;
  if (Math.abs(s) >= 360) { g.beginPath(); g.arc(0, 0, r, 0, P2); g.arc(0, 0, Math.max(0, r - w), 0, P2, true); g.fill(); return; }
  g.beginPath(); g.lineWidth = w; g.lineCap = round ? "round" : "butt"; g.arc(0, 0, r - w / 2, A, B, s < 0); g.stroke();
}

/** How many pictures a ring of this many pixels gets for a value from lo to hi, and the value each one starts at. */
/** most: pictures behind a script face's always-on screen lie unpacked in the file, so large ones get fewer. */
const few = (env, area) => (env.raw ? Math.max(8, Math.floor(7e5 / (area * 4))) : 1e9);
function steps(px, lo, hi, most = 1e9) {
  const n = Math.min(most, hi - lo <= 60 ? Math.max(1, Math.round(hi - lo)) : Math.max(12, Math.min(50, Math.round(px / 5))));
  return Array.from({ length: n + 1 }, (_, i) => (i === 0 ? Math.min(0, lo) : Math.ceil(lo + ((hi - lo) * i) / n - 1e-6)));
}
/** A ring as one picture for each step. The editor only draws the one it shows. */
function ringList(env, src, values, draw, at) {
  let now = 0; const V = Math.floor(env.sample(src)); values.forEach((v, i) => { if (v <= V) now = i; });
  const t = trim(env.full ? values.map((_, i) => draw(i / (values.length - 1))) : [draw(now / (values.length - 1))]);
  return { t: "list", src, values, frames: env.full ? t.frames : values.map(() => t.frames[0]), x: at + t.x, y: at + t.y };
}

// ------------------------------------------------------------------ the elements
const TEXTY = { font: "google", size: 40, weight: 600, track: 0, italic: false, rot: 0, bend: 0 };
const INKY = { c1: "#ffffff", grad: null, look: "fill", line: 2, lineC: null, inside: 0, glow: 0, glowC: null, op: 100 };

/** The band's own colours for activity, calories red, steps green, standing blue: a straight gradient from a brighter tone. */
const ACTIVITY = { calPct: ["#ff7a92", "#ff1f47"], stepsPct: ["#d4ff66", "#4dff1a"], standPct: ["#7df3ff", "#0ab4ff"] };
export const activity = (src) => { const c = ACTIVITY[src]; return c ? { c1: c[0], grad: { t: "line", a: 180, x: 50, y: 50, s: [[c[0], 0], [c[1], 100]] } } : null; };
/** What a setting (a row's k) with a new value changes in an element. */
export function changed(e, k, v) {
  const G = e.grad;
  if (k === "curve") return { bend: v ? Math.round(50000 / v) / 10 : 0 };
  if (k === "paint" && v === "none") return { grad: null, ...(G ? { c1: G.s[0][0] } : {}) };
  if (k === "paint") return { grad: { x: 50, y: 50, a: 180, ...(G || { s: [[e.c1, 0], [rgb(e.c1).reduce((a, b) => a + b) > 380 ? "#2f8dff" : "#ffffff", 100]] }), t: v } };
  if (k === "grad") { const l = v.map(([c, p]) => [c, Math.max(0, Math.min(100, Math.round(p)))]).sort((a, b) => a[1] - b[1]); return l.length < 2 ? {} : { grad: { ...G, s: l }, c1: l[0][0] }; }
  if (k.startsWith("grad.")) return { grad: { ...G, [k.slice(5)]: v } };
  if (k === "kind" && v === "gradient" && e.type === "bg" && !G) return { kind: v, grad: structuredClone(TYPES.bg.d.grad) };
  return { [k]: v };
}
/** The same style in one plain colour. */
const plain = (e, c) => ({ ...e, c1: c, grad: null });
const upright = (e) => !e.grad || (e.grad.t === "line" && e.grad.a % 180 === 0);
/** Designs of older versions had two colours and four directions. w: the wake part a linked one takes its looks from. */
export function modern(e, w = {}) {
  if ("c2" in e || "gdir" in e) {
    const c2 = e.c2 ?? null, d = e.gdir || (w.grad ? null : "down"), c1 = e.c1 || w.c1 || "#ffffff";
    if (c2) e.grad = { t: { center: "round", along: "along" }[d] || "line", a: { across: 90, diagonal: 135 }[d] || 180, s: [[c1, 0], [c2, 100]] }; else if ("c2" in e) e.grad = null;
    else if (e.gdir && w.grad) e.grad = { ...w.grad, t: { center: "round", along: "along" }[d] || "line", a: { across: 90, diagonal: 135 }[d] || 180 };
    delete e.c2; delete e.gdir;
  }
  if (e.once !== undefined) { if (e.once) e.rest = 10; delete e.once; }
  return e;
}

export const TYPES = {
  time: { n: "Time", icon: "clock", d: { ...TEXTY, ...INKY, size: 72, layout: "line", h12: false, zero: true, sec: false, sep: ":", blink: false, gap: 8, cm: null },
    make(e, env) {
      const sep = (b) => ({ lit: e.sep === "none" ? " " : e.sep || ":", blink: b && e.blink }), sec = e.sec && !env.aod;
      const H = () => hourToks(e), M = () => paintAll(MIN(), e.cm), S = () => paintAll(SEC(), e.cm);
      if (e.layout === "h") return line(e, env, H());
      if (e.layout === "m") return line(e, env, M());
      if (e.layout === "s") return env.aod ? null : line(e, env, S());
      const one = { h1: [H, 0], h2: [H, 1], m1: [M, 0], m2: [M, 1], s1: [S, 0], s2: [S, 1] }[e.layout];
      if (one) return one[0] === S && env.aod ? null : line(e, env, [one[0]()[one[1]]]);
      if (e.layout === "stack") {
        const css = env.fonts.css(e, e.size), h = caps(css).h, step = h * (1 + (e.gap ?? 8) / 100), n = sec ? 3 : 2, w = measure(css).measureText("00").width, o = (i) => ({ dy: (i - (n - 1) / 2) * step, gb: [-w / 2, -((n - 1) / 2) * step - h / 2, w, (n - 1) * step + h] });
        return join(line(e, env, H(), o(0)), line(e, env, M(), o(1)), ...(sec ? [line(e, env, S(), o(2))] : []));
      }
      return line(e, env, [...H(), sep(true), ...M(), ...(sec ? [sep(false), ...S()] : [])]);
    } },
  date: { n: "Date", icon: "calendar", d: { ...TEXTY, ...INKY, size: 24, fmt: "W D M", lang: "en", long: false, caps: "upper", zero: false, ownD: "", ownM: "" },
    make(e, env) {
      const D = () => T2("1A12", "1912", "1812", e.zero, ["", "1", "2", "3"], [1, 10, 20, 30]), N = () => T2("1212", "1112", "1012", e.zero, ["", "1"], [1, 10]);
      const W = (al) => ({ pick: words(e, "d"), src: "2012", values: [0, 1, 2, 3, 4, 5, 6], al }), M = (al) => ({ pick: words(e, "m"), src: "1012", values: Array.from({ length: 12 }, (_, i) => i + 1), al });
      const Y = () => ({ pick: Array.from({ length: 20 }, (_, i) => String(2025 + i)), src: "0812", values: Array.from({ length: 20 }, (_, i) => 2025 + i), al: "l" }), s = (t) => ({ lit: t });
      const F = { "W D M": () => [W("r"), s(" "), ...D(), s(" "), M("l")], "W D": () => [W("r"), s(" "), ...D()], "D M": () => [...D(), s(" "), M("l")], "M D": () => [M("r"), s(" "), ...D()], W: () => [W("c")], M: () => [M("c")], D: () => D(), "D.N": () => [...D(), s("."), ...N()], "N/D": () => [...N(), s("/"), ...D()], "D.N.Y": () => [...D(), s("."), ...N(), s("."), Y()], Y: () => [Y()] };
      return line(e, env, (F[e.fmt] || F["W D M"])());
    } },
  ampm: { n: "AM/PM", icon: "sun", d: { ...TEXTY, ...INKY, size: 22, am: "AM", pm: "PM" }, make: (e, env) => line(e, env, [{ pick: [e.am || " ", e.pm || " "], src: "0813", values: [0, 1], al: "c" }]) },
  text: { n: "Text", icon: "message", d: { ...TEXTY, ...INKY, size: 28, text: "Facet", fx: "none", fxMs: 1200 },
    make(e, env) {
      const rows = String(e.text || " ").split("\n").slice(0, 8), css = env.fonts.css(e, e.size), step = e.size * 1.18, h = caps(css).h;
      const l = rows.map((t, i) => line(e, env, [{ lit: t || " " }], { dy: (i - (rows.length - 1) / 2) * step, gb: [-100, -((rows.length - 1) / 2) * step - h / 2, 200, (rows.length - 1) * step + h] })), r = l.length > 1 ? join(...l) : l[0];
      if (!e.fx || e.fx === "none" || env.aod || r.parts.length !== 1) return r;
      const p = r.parts[0]; return moving(e, env, p.c, p.x, p.y, r.box);
    } },
  value: { n: "Value", icon: "steps", d: { ...TEXTY, ...INKY, size: 34, src: "steps", align: "center", unit: "", unitSize: 60, unitC: null, digits: 0, pad: false },
    make(e, env) {
      const k = SRC[e.src] || SRC.steps;
      if (k.sec && env.aod) return null;
      const css = env.fonts.css(e, e.size), C = caps(css), P = reach(e), tr = (e.track * e.size) / 100, wide = (c) => measure(css).measureText(c).width;
      const D = Math.max(...[..."0123456789"].map(wide)) + tr, X = e.unit ? Math.min(P, 5) : P, w = Math.ceil(D) + 2 * X, base = Math.ceil(C.up) + P, h = base + Math.ceil(C.dn) + P, q = fine(w, h, env.q);
      const cell = (ch) => finish(shape(w, h, q, (g) => { if (ch) text(g, css, ch, (w - wide(ch)) / 2, base); }), e, [0, P, w, h - 2 * P]);
      const frames = [..."0123456789", "-"].map(cell), gap = Math.round(D - w), digits = e.digits || k.d, y = Math.round(-C.h / 2) - P, parts = [];
      const show = String(Math.abs(env.sample(k.src))), n = e.pad ? digits : Math.min(digits, show.length), tw = n * w + (n - 1) * gap - 2 * X;
      let unit = null, uw = 0;
      if (e.unit) {
        const uc = env.fonts.css(e, (e.size * e.unitSize) / 100); uw = Math.ceil(measure(uc).measureText(e.unit).width);
        const top = /^[°'"*]+$/.test(e.unit), uy = top ? base - C.up + caps(uc).up : base;
        unit = finish(shape(uw + X + 3, h, q, (g) => text(g, uc, e.unit, 1, uy)), e.unitC ? plain(e, e.unitC) : e, [0, P, uw, h - 2 * P]);
      }
      const al = { left: 1, center: 2, right: 0 }[e.align] ?? 2, num = { t: "num", src: k.src, digits, align: al, pad: !!e.pad, gap, frames, y, x: al === 1 ? -X : al === 0 ? X : 0 };
      const full = tw + (unit ? uw + 1 : 0), x0 = al === 1 ? 0 : al === 0 ? -tw : -full / 2;
      if (unit && al === 0) parts.push({ t: "img", c: unit, x: 1, y }); else if (unit) num.unit = unit;
      return { parts: [num, ...parts], box: [x0 - 2, -C.h / 2 - 3, (al === 0 ? (unit ? uw + 2 : 0) : x0 + full) + 2, C.h / 2 + 3] };
    } },
  ring: { n: "Ring", icon: "target", d: { ...INKY, src: "stepsPct", size: 120, thick: 12, start: 0, sweep: 360, seg: 0, gap: 6, track: 18, round: true, c1: "#ff8d28" },
    make(e, env) {
      const k = SRC[e.src] || SRC.battery;
      if (k.sec && env.aod) return null;
      const P = reach(e), r = e.size / 2, S = 2 * (Math.ceil(r) + P), m = S / 2, sw = Math.max(-360, Math.min(360, e.sweep || 360)), n = Math.round(e.seg || 0), q = fine(S, S, env.q), tipA = e.round ? (Math.asin(Math.min(1, e.thick / 2 / Math.max(1, r - e.thick / 2))) * 180) / Math.PI + 1 : 0;
      const along = (x, y) => { let a = (Math.atan2(x - m, m - y) * 180) / Math.PI - e.start; a = sw > 0 ? ((a % 360) + 360) % 360 : ((-a % 360) + 360) % 360; const t = a / Math.abs(sw); if (Math.abs(sw) >= 360 && a > 360 - tipA) return 0; return t > 1 ? (t - 1 > (360 / Math.abs(sw) - 1) / 2 ? 0 : 1) : t; };
      // a part of the ring, 0 to 1, in whole pieces if it has pieces
      const cut = (v) => shape(S, S, q, (g) => { g.translate(m, m); if (n > 1) { const f = Math.abs(sw) >= 360 ? n : n - 1, one = (Math.abs(sw) - f * e.gap) / n; for (let i = 0; i < Math.round(v * n); i++) band(g, r, e.thick, e.start + Math.sign(sw) * i * (one + e.gap), Math.sign(sw) * one, e.round && one * r > 60); } else if (v > 0) band(g, r, e.thick, e.start, sw * v, e.round); });
      const sh = cut(1), parts = [], lo = k.pct ? 0 : k.min ?? 0, hi = k.pct ? 100 : k.max ?? 100;
      if (e.track > 0) parts.push({ t: "img", c: finish(sh, { ...e, along, op: ((e.op ?? 100) * e.track) / 100, glow: 0 }), x: -m, y: -m });
      if (e.round || (e.look && e.look !== "fill") || env.script) {
        // the band cuts its own rings off straight; round ends and outlines need a picture for every step
        const values = n > 1 ? Array.from({ length: n + 1 }, (_, i) => (i === 0 ? Math.min(0, lo) : Math.ceil(lo + ((hi - lo) * i) / n - 1e-6))) : steps(Math.abs(rad(sw)) * r, lo, hi, few(env, S * S));
        parts.push(ringList(env, k.src, values, (v) => finish(cut(v), { ...e, along }), -m)); return { parts, box: [-r, -r, r, r] };
      }
      const c = finish(sh, { ...e, along });
      const g = Math.sign(sw);
      parts.push({ t: "arc", src: k.src, c, min: lo, max: hi, px: m, py: m, from: Math.round((((e.start % 360) + 360) % 360) * 10), sweep: Math.round(g * Math.abs(sw) * 10), r: Math.round(r - e.thick / 2), w: Math.ceil(e.thick) + 2, x: -m, y: -m });
      return { parts, box: [-r, -r, r, r] };
    } },
  bar: { n: "Bar", icon: "battery_h", d: { ...INKY, src: "battery", w: 140, h: 12, corner: 6, dir: "right", seg: 0, gap: 3, track: 18, rot: 0, c1: "#ff8d28" },
    make(e, env) {
      const k = SRC[e.src] || SRC.battery;
      if (k.sec && env.aod) return null;
      const P = reach(e), v = e.dir === "up" || e.dir === "down", L = v ? e.h : e.w, B = v ? e.w : e.h, seg = Math.round(e.seg || 0), N = seg > 1 ? seg + 1 : Math.max(2, Math.min(51, Math.ceil(L / 2) + 1, few(env, e.w * e.h) + 1)), min = k.pct ? 0 : k.min ?? 0, max = k.pct ? 100 : k.max ?? 100;
      const t = rad(e.rot || 0), W = Math.abs(e.w * Math.cos(t)) + Math.abs(e.h * Math.sin(t)), H = Math.abs(e.w * Math.sin(t)) + Math.abs(e.h * Math.cos(t)), hw = Math.ceil(W / 2) + P, hh = Math.ceil(H / 2) + P, q = Math.min(3, fine(2 * hw, 2 * hh, env.q));
      const cut = (f) => shape(2 * hw, 2 * hh, q, (g) => {
        if (f <= 0) return;
        g.translate(hw, hh); g.rotate(t + { right: 0, left: Math.PI, up: -Math.PI / 2, down: Math.PI / 2 }[e.dir || "right"]);
        const box = (a, l) => { g.beginPath(); g.roundRect(a - L / 2, -B / 2, l, B, Math.min(e.corner, B / 2, l / 2)); g.fill(); };
        if (seg > 1) { const gap = Math.min(e.gap, (L / seg) * 0.6), one = (L - (seg - 1) * gap) / seg; for (let i = 0; i < Math.round(f * seg); i++) box(i * (one + gap), one); } else box(0, Math.max(Math.min(L, 2 * Math.min(e.corner, B / 2)), f * L));
      });
      const gb = [hw - e.w / 2, hh - e.h / 2, e.w, e.h], frames = [], values = [];
      for (let i = 0; i < N; i++) { frames.push(finish(cut(i / (N - 1)), e, gb)); values.push(i === 0 ? Math.min(0, min) : Math.ceil(min + ((max - min) * i) / (N - 1) - 1e-6)); }
      const parts = [], tr = trim(frames);
      if (e.track > 0) parts.push({ t: "img", c: finish(cut(1), { ...e, op: ((e.op ?? 100) * e.track) / 100, glow: 0 }, gb), x: -hw, y: -hh });
      parts.push({ t: "list", src: k.src, values, frames: tr.frames, x: -hw + tr.x, y: -hh + tr.y });
      return { parts, box: [-W / 2, -H / 2, W / 2, H / 2] };
    } },
  hand: { n: "Hand", icon: "clock", d: { ...INKY, src: "minute", kind: "bar", len: 86, wid: 8, tail: 14, hub: 0, smooth: true, asset: null },
    make(e, env) {
      if (e.src === "second" && env.aod) return null;
      const P = reach(e), a = e.kind === "image" && env.asset(e.asset), wmax = Math.max(e.kind === "image" ? 4 : e.wid, e.hub, 2);
      let c, px, py;
      if (e.kind === "image") {
        if (!a) return null;
        const h = e.len + e.tail, w = Math.max(1, Math.round((h * a.width) / a.height)); px = Math.ceil(w / 2) + 1; py = Math.round(e.len) + 1;
        c = canvas(2 * px, h + 2); const g = c.getContext("2d", { willReadFrequently: true }); g.imageSmoothingQuality = "high"; g.globalAlpha = (e.op ?? 100) / 100; g.drawImage(a, px - w / 2, 1, w, h);
      } else {
        const hw = Math.ceil(wmax / 2) + P, up = Math.ceil(e.len) + P, dn = Math.ceil(Math.max(e.tail, e.hub / 2)) + P, q = fine(2 * hw, up + dn, env.q);
        px = hw; py = up;
        c = finish(shape(2 * hw, up + dn, q, (g) => {
          g.translate(hw, up); const w = e.wid, L = e.len, T = e.tail; g.beginPath();
          if (e.kind === "taper") { g.moveTo(-w / 2, T); g.lineTo(-w * 0.16, -L); g.lineTo(w * 0.16, -L); g.lineTo(w / 2, T); g.closePath(); } else if (e.kind === "leaf") { g.moveTo(0, T); g.quadraticCurveTo(-w, -L * 0.45, 0, -L); g.quadraticCurveTo(w, -L * 0.45, 0, T); } else if (e.kind === "dot") g.arc(0, -L + w / 2, w / 2, 0, P2); else if (e.kind === "lolly") { g.roundRect(-w * 0.17, -L + w * 0.9, w * 0.34, L + T - w * 0.9, w * 0.17); g.moveTo(w / 2, -L + w / 2); g.arc(0, -L + w / 2, w / 2, 0, P2); } else if (e.kind === "arrow") { g.roundRect(-w * 0.15, -L + w, w * 0.3, L + T - w, w * 0.15); g.moveTo(0, -L); g.lineTo(w / 2, -L + w * 1.2); g.lineTo(-w / 2, -L + w * 1.2); g.closePath(); } else g.roundRect(-w / 2, -L, w, L + T, e.kind === "square" ? 0 : w / 2);
          g.fill(); if (e.hub > 0) { g.beginPath(); g.arc(0, 0, e.hub / 2, 0, P2); g.fill(); }
        }), e);
      }
      const M = { hour: ["0811", 24, 7200, 1000], minute: ["1011", 60, 3600, 1000], second: ["1811", 60, 3600, e.smooth === false ? 1000 : 30] }[e.src] || ["1011", 60, 3600, 1000];
      const r = Math.max(e.len, e.tail);
      return { parts: [{ t: "hand", src: M[0], c, px, py, max: M[1], to: M[2], ms: M[3], x: -px, y: -py }], box: [-r, -r, r, r], pivot: true };
    } },
  dial: { n: "Dial", icon: "compass", d: { ...TEXTY, ...INKY, size: 20, dia: 200, mark: "line", n1: 12, l1: 14, w1: 4, n2: 60, l2: 6, w2: 2, op2: 50, nums: "none", numIn: 26, upright: true, spin: "none", at: 90 },
    make(e, env) {
      const P = reach(e), R = e.dia / 2, spin = e.spin !== "none" && !(e.spin === "second" && env.aod) ? e.spin : null, out = Math.max(0, -e.numIn + e.size * 0.8), hw = Math.ceil(R + (e.nums !== "none" ? out : 0)) + P, S = 2 * hw, q = fine(S, S, env.q), css = env.fonts.css(e, e.size), C = caps(css);
      const total = spin === "hour" ? 12 : 60, list = { 12: Array.from({ length: 12 }, (_, i) => String(i || 12)), quarters: ["12", "3", "6", "9"], roman: ["XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI"], 60: Array.from({ length: 12 }, (_, i) => String(i * 5).padStart(2, "0")), 24: Array.from({ length: 12 }, (_, i) => String(i * 2 || 24)) }[e.nums] || [];
      const base = spin ? e.at : 0, sg = spin ? -1 : 1;
      const marks = (g, n, l, w, skip) => { for (let i = 0; i < n; i++) { if (skip && (i * skip) % n === 0) continue; g.save(); g.rotate(rad(base + (sg * i * 360) / n)); g.beginPath(); if (e.mark === "dot") g.arc(0, -R + l / 2, w / 2 + 0.5, 0, P2); else g.roundRect(-w / 2, -R, w, l, e.mark === "square" ? 0 : w / 2); g.fill(); g.restore(); } };
      const big = shape(S, S, q, (g) => {
        g.translate(hw, hw); if (e.n1 > 0) marks(g, e.n1, e.l1, e.w1);
        list.forEach((t, i) => { const a = base + (sg * i * 360) / list.length, r = R - e.numIn; g.save(); g.rotate(rad(a)); g.translate(0, -r); g.rotate(rad(spin ? -base : e.upright ? -a : a > 90 && a < 270 ? 180 : 0)); text(g, css, t, -measure(css).measureText(t).width / 2, C.mid); g.restore(); });
      });
      const c = finish(big, e), n2 = e.n2 > 0 && e.op2 > 0;
      if (n2) { const g = c.getContext("2d"); g.globalCompositeOperation = "destination-over"; g.drawImage(finish(shape(S, S, q, (k) => { k.translate(hw, hw); marks(k, e.n2, e.l2, e.w2, e.n1); }), { ...e, op: ((e.op ?? 100) * e.op2) / 100, glow: 0 }), 0, 0); }
      const M = { hour: ["0811", 24, 7200, 1000], minute: ["1011", 60, 3600, 1000], second: ["1811", 60, 3600, 30] }[spin];
      const parts = M ? [{ t: "hand", src: M[0], c, px: hw, py: hw, max: M[1], to: M[2], ms: M[3], x: -hw, y: -hw }] : [{ t: "img", c, x: -hw, y: -hw }];
      return { parts, box: [-R, -R, R, R], total };
    } },
  icon: { n: "Icon", icon: "star", d: { ...INKY, icon: "heart", size: 36, rot: 0, fx: "none", fxMs: 1200 }, make: (e, env) => still(e, env, e.size, e.size, (g) => glyph(g, e.icon, 0, 0, e.size), [-e.size / 2, -e.size / 2, e.size, e.size]) },
  weather: { n: "Weather", icon: "partly", d: { ...INKY, size: 44, tint: false },
    make(e, env) {
      const P = reach(e), S = Math.ceil(e.size) + 2 * P, q = fine(S, S, env.q);
      const frames = SKY.map(([, id, c]) => finish(shape(S, S, q, (g) => { if (id) glyph(g, id, S / 2, S / 2, e.size); }), e.tint || !c ? e : plain(e, c))), t = trim(frames), h = S / 2;
      return { parts: [{ t: "list", src: "3031", values: SKY.map((k) => k[0]), frames: t.frames, x: Math.round(-h) + t.x, y: Math.round(-h) + t.y }], box: [-e.size / 2, -e.size / 2, e.size / 2, e.size / 2] };
    } },
  status: { n: "Status Icon", icon: "bluetooth", d: { ...INKY, size: 26, what: "bt", when: "off", icon: "bluetooth_off" },
    make(e, env) {
      const P = reach(e), S = Math.ceil(e.size) + 2 * P, h = S / 2, on = finish(shape(S, S, fine(S, S, env.q), (g) => glyph(g, e.icon, h, h, e.size)), e), no = canvas(S, S);
      return { parts: [{ t: "list", src: { bt: "2041", lock: "3041", sleep: "1841" }[e.what] || "2041", values: [0, 1], frames: e.when === "off" ? [on, no] : [no, on], x: Math.round(-h), y: Math.round(-h) }], box: [-e.size / 2, -e.size / 2, e.size / 2, e.size / 2], ghost: on };
    } },
  shape: { n: "Shape", icon: "diamond", d: { ...INKY, kind: "rect", w: 80, h: 40, corner: 12, rot: 0, c1: "#2a2d33", fx: "none", fxMs: 1200 }, make: (e, env) => still(e, env, e.w, e.h, (g) => outline(g, e.kind, e.w, e.h, e.corner), [-e.w / 2, -e.h / 2, e.w, e.h]) },
  image: { n: "Picture", icon: "camera", d: { ...INKY, asset: null, w: 120, h: 120, kind: "rect", corner: 0, rot: 0, zoom: 100, fx: "none", fxMs: 1200 },
    make(e, env) {
      const a = env.asset(e.asset), mask = (g) => outline(g, e.kind === "ring" ? "circle" : e.kind, e.w, e.h, e.corner);
      if (!a) return still({ ...e, look: "hollow", line: 1.5, op: 50 }, env, e.w, e.h, mask);
      const t = rad(e.rot || 0), W = Math.abs(e.w * Math.cos(t)) + Math.abs(e.h * Math.sin(t)), H = Math.abs(e.w * Math.sin(t)) + Math.abs(e.h * Math.cos(t)), hw = Math.ceil(W / 2) + reach(e), hh = Math.ceil(H / 2) + reach(e), k = (Math.max(e.w / a.width, e.h / a.height) * (e.zoom || 100)) / 100;
      const pic = (s) => { const c = canvas(2 * hw * s, 2 * hh * s), g = c.getContext("2d", { willReadFrequently: true }); g.scale(s, s); g.imageSmoothingQuality = "high"; g.translate(hw, hh); g.rotate(t); g.drawImage(a, (-a.width * k) / 2, (-a.height * k) / 2, a.width * k, a.height * k); g.setTransform(1, 0, 0, 1, 0, 0); return c; };
      const m = shape(2 * hw, 2 * hh, fine(2 * hw, 2 * hh, env.q), (g) => { g.save(); g.translate(hw, hh); g.rotate(t); mask(g); g.restore(); g.globalCompositeOperation = "source-in"; g.drawImage(pic(1), 0, 0); });
      if (e.look === "hollow") return moving(e, env, finish(m, e), -hw, -hh, [-W / 2, -H / 2, W / 2, H / 2]);
      const c = pic(1), g = c.getContext("2d"); g.globalCompositeOperation = "destination-in"; g.drawImage(finish(m, { c1: "#fff", op: e.op }), 0, 0); g.globalCompositeOperation = "source-over";
      if (e.look === "both") g.drawImage(finish(m, { ...e, look: "hollow", c1: e.lineC || "#ffffff", lineC: null }), 0, 0);
      return moving(e, env, c, -hw, -hh, [-W / 2, -H / 2, W / 2, H / 2]);
    } },
  film: { n: "GIF", icon: "game", d: { assets: [], w: 100, h: 100, ms: 80, fps: "auto", rest: 0, op: 100 },
    make(e, env) {
      const l = (e.assets || []).map((i) => env.asset(i)).filter(Boolean);
      if (!l.length) return still({ ...INKY, ...e, look: "hollow", line: 1.5, op: 50 }, env, e.w, e.h, (g) => outline(g, "rect", e.w, e.h, 8));
      const w = Math.round(e.w), h = Math.round(e.h), put = (a) => { const c = canvas(w, h), g = c.getContext("2d", { willReadFrequently: true }), k = Math.max(w / a.width, h / a.height); g.imageSmoothingQuality = "high"; g.globalAlpha = (e.op ?? 100) / 100; g.drawImage(a, (w - a.width * k) / 2, (h - a.height * k) / 2, a.width * k, a.height * k); return c; };
      const x = -Math.round(w / 2), y = -Math.round(h / 2), box = [x, y, x + w, y + h];
      if (env.aod || l.length < 2 || env.q < 4) return { parts: [{ t: "img", c: put(l[0]), x, y }], box };
      const k = thin(l.length, e.ms, Math.min(w, env.W) * Math.min(h, env.H), +e.fps || (e.fps === "all" ? 1000 : 0)), once = new Map(), pic = (a) => once.get(a) || once.set(a, put(a)).get(a);
      // after its last picture it can stand still for a while: that picture again and again (light.js makes that nearly free)
      const frames = k.at.map((i) => pic(l[i])), tail = Math.min(250 - frames.length, Math.round(((e.rest || 0) * 1000) / k.ms)), last = frames[frames.length - 1]; for (let i = 0; i < tail; i++) frames.push(last);
      return { parts: [{ t: "anim", frames, tail: Math.max(0, tail), ms: k.ms, repeat: 0, free: e.fps !== "auto", x, y }], box };
    } },
  bg: { n: "Background", icon: "mountain", d: { ...INKY, kind: "gradient", c1: "#101a33", grad: { t: "line", a: 180, s: [["#101a33", 0], ["#000000", 100]] }, asset: null, dim: 0, blur: 0, zoom: 100 },
    make(e, env) {
      const { W, H } = env, c = canvas(W, H), g = c.getContext("2d", { willReadFrequently: true }), a = e.kind === "image" && env.asset(e.asset);
      if (a) {
        const k = (Math.max(W / a.width, H / a.height) * (e.zoom || 100)) / 100; g.imageSmoothingQuality = "high"; if (e.blur > 0) g.filter = `blur(${e.blur}px)`;
        g.drawImage(a, (W - a.width * k) / 2, (H - a.height * k) / 2, a.width * k, a.height * k); g.filter = "none";
      } else g.drawImage(finish({ w: W, h: H, s: 1, a: new Uint8Array(W * H).fill(255) }, { c1: e.c1, grad: e.kind === "color" ? null : e.grad }), 0, 0);
      if (e.dim > 0) { g.fillStyle = `rgba(0,0,0,${e.dim / 100})`; g.fillRect(0, 0, W, H); }
      return { parts: [{ t: "img", c, x: -W / 2, y: -H / 2, abs: true }], box: [-W / 2, -H / 2, W / 2, H / 2], fixed: true };
    } },
  spot: { n: "Editable Part", icon: "heart", d: { ...TEXTY, ...INKY, size: 72, opts: ["Steps", "Heartrate", "Battery", "Weather", "Calorie", "Alarm"], style: "ring", thick: 5, c2nd: "#ff8d28", plate: 14, track: 22 },
    make(e, env) {
      if (env.aod) return null;
      const S = Math.round(e.size / 2) * 2, m = S / 2, P = 1, q = 4, plate = e.style !== "plain", col = e.c2nd || e.c1, st = { ...INKY, op: e.op };
      const pic = (fn, s) => finish(shape(S, S, Math.min(q, env.q), (g) => { g.translate(m, m); fn(g); }), { ...st, ...s });
      const under = plate && e.plate > 0 ? pic((g) => outline(g, "circle", S - 2, S - 2, 0), { c1: e.c1, op: e.plate }) : null, ringC = pic((g) => outline(g, "circle", S - 1, S - 1, 0), { look: "hollow", line: 2.5, c1: "#2f8dff" });
      const fs = Math.round(S * 0.27), fe = { ...TEXTY, font: e.font, weight: e.weight, size: fs, c1: e.c1 }, options = (e.opts && e.opts.length ? e.opts : ["Steps"]).map((id) => OPEN.find((o) => o.id === id)).filter(Boolean).map((o) => {
        const parts = [], v = o.val && SRC[o.val], a = o.arc && SRC[o.arc], ringy = e.style === "ring" && a;
        const face = canvas(S, S), fg = face.getContext("2d", { willReadFrequently: true });
        if (under) fg.drawImage(under, 0, 0);
        fg.drawImage(pic((g) => glyph(g, o.icon, 0, v ? -S * 0.19 : 0, S * (v ? 0.3 : 0.46)), { c1: v ? col : e.c1 }), 0, 0);
        if (ringy) fg.drawImage(pic((g) => band(g, m - 2, e.thick, 0, 360), { c1: col, op: e.track }), 0, 0);
        parts.push({ t: "img", c: face, x: 0, y: 0 });
        if (ringy) { const lo = a.pct ? 0 : a.min ?? 0, hi = a.pct ? 100 : a.max ?? 100; parts.push(ringList(env, a.src, steps(P2 * m, lo, hi), (v) => pic((g) => v > 0 && band(g, m - 2, e.thick, 0, 360 * v), { c1: col }), 0)); }
        if (v) { const n = TYPES.value.make({ ...TYPES.value.d, ...fe, src: o.val, unit: v.u === "°" ? "°" : "", unitSize: 90, align: "center" }, env); for (const p of n.parts) parts.push({ ...p, x: p.x + m, y: p.y + Math.round(S * 0.7) }); }
        return { key: `${e.id}:${o.id}`, name: o.id, code: o.code, icon: face, ring: ringC, parts };
      });
      return { parts: [{ t: "slot", options, x: -m, y: -m, w: S, h: S }], box: [-m - P, -m - P, m + P, m + P] };
    } },
  tap: { n: "Shortcut", icon: "check", d: { w: 80, h: 80, opts: ["Heartrate"] },
    make(e, env) {
      if (env.aod) return null;
      const w = Math.max(8, Math.round(e.w / 2) * 2), h = Math.max(8, Math.round(e.h / 2) * 2), clear = canvas(w, h), S = 52, st = { ...INKY };
      const ring = finish(shape(w, h, 2, (g) => { g.translate(w / 2, h / 2); outline(g, "rect", w - 1, h - 1, 16); }), { ...st, look: "hollow", line: 2.5, c1: "#2f8dff" });
      const options = (e.opts && e.opts.length ? e.opts : ["Heartrate"]).map((id) => OPEN.find((o) => o.id === id)).filter(Boolean).map((o) => ({ key: `${e.id}:${o.id}`, name: o.id, code: o.code, ring, parts: [{ t: "img", c: clear, x: 0, y: 0 }], icon: finish(shape(S, S, 4, (g) => glyph(g, o.icon, S / 2, S / 2, 34)), st) }));
      return { parts: [{ t: "slot", options, x: -w / 2, y: -h / 2, w, h, clear: true }], box: [-w / 2, -h / 2, w / 2, h / 2], area: true };
    } },
};

/** Elements that make sense on the always-on screen by themselves. */
export const onAod = (e) => !["bg", "image", "film", "spot", "tap"].includes(e.type) && !(e.type === "hand" && e.src === "second") && !(e.type === "time" && ["s", "s1", "s2"].includes(e.layout)) && !(SRC[e.src] || {}).sec && !(e.type === "dial" && e.spin === "second");
/** Depth: how far in front (or behind) a part is, how thick its sides are, how strong a shadow it casts. */
const DEEPER = { deep: 0, solid: 0, solidC: null, cast: 0 };
for (const k in TYPES) if (k !== "tap") Object.assign(TYPES[k].d, k === "bg" ? { deep: 0 } : ["film", "spot"].includes(k) ? { deep: 0 } : DEEPER);
export const canHollow = (t) => !["bg", "film", "spot", "tap"].includes(t);

/** The name an element has in the list of layers. */
export function title(e) {
  if (e.name) return e.name;
  const s = SRC[e.src];
  switch (e.type) {
    case "time": return { h: "Hours", m: "Minutes", s: "Seconds", h1: "Hour, 1st Digit", h2: "Hour, 2nd Digit", m1: "Minute, 1st Digit", m2: "Minute, 2nd Digit", s1: "Second, 1st Digit", s2: "Second, 2nd Digit" }[e.layout] || "Time";
    case "text": return `“${String(e.text || "").split("\n")[0].slice(0, 18)}”`;
    case "value": return s ? s.n : "Value";
    case "ring": case "bar": return `${s ? s.n : ""} ${TYPES[e.type].n}`.trim();
    case "hand": return { hour: "Hour Hand", minute: "Minute Hand", second: "Second Hand" }[e.src] || "Hand";
    case "dial": return e.spin === "none" ? "Dial" : `Turning ${e.spin[0].toUpperCase() + e.spin.slice(1)} Dial`;
    case "icon": return `${(ICON.get(e.icon) || {}).name || ""} Icon`.trim();
    case "tap": { const o = OPEN.find((k) => k.id === (e.opts || [])[0]); return `Shortcut: ${o ? o.n : ""}`; }
    default: return TYPES[e.type] ? TYPES[e.type].n : e.type;
  }
}
export const iconOf = (e) => (e.type === "icon" || e.type === "status" ? e.icon : ["value", "ring", "bar"].includes(e.type) && SRC[e.src] ? SRC[e.src].icon : TYPES[e.type] ? TYPES[e.type].icon : "star");

// ------------------------------------------------------------------ settings, as rows for the app
const sl = (k, l, min, max, step = 1, u = "") => ({ k, t: "slider", l, min, max, step, u }), pk = (k, l, o) => ({ k, t: "pick", l, o }), sw = (k, l, s) => ({ k, t: "switch", l, s }), co = (k, l, none) => ({ k, t: "color", l, none: !!none });
/** How something is coloured: plain, or a gradient with its direction, middle and colours. */
function colouring(e, k, l, along) {
  const G = e.grad, o = [["none", "One Colour"], ["line", "Straight"], ["round", "From the Middle"], ["sweep", "Around"], ...(along ? [["along", "Along the Ring"]] : [])];
  return [pk("paint", "Colouring", o), !G && co("c1", l), G && [{ k: "grad", t: "stops", l: "Colours", s: "Add, move or change them" }, G.t !== "round" && G.t !== "along" && sl("grad.a", "Direction", 0, 359, 1, "°"), (G.t === "round" || G.t === "sweep") && [sl("grad.x", "Middle Across", 0, 100, 1, "%"), sl("grad.y", "Middle Down", 0, 100, 1, "%")], sw("grad.m", "There and Back"), sw("grad.h", "Stripes", "Hard edges between the colours")]];
}
const HANDS = [["hour", "Hours"], ["minute", "Minutes"], ["second", "Seconds"]];

/** The rows of an element: [{ name, rows }]. Values are filled in by the editor. */
export function settings(e, env) {
  const f = env.fonts.get(e.font), out = [], ty = e.type, S = (name, ...rows) => { const r = rows.flat(9).filter(Boolean); if (r.length) out.push({ name, rows: r }); };
  const bend = ["time", "date", "ampm", "text"].includes(ty) && !(ty === "time" && e.layout === "stack");
  const font = [{ k: "font", t: "font", l: "Font" }, sl("size", "Size", 8, ty === "time" ? 240 : 160), f && f.w ? sl("weight", "Thickness", Math.round(f.w[0]), Math.round(f.w[1]), 10) : null, sl("track", "Letter Spacing", -20, 60, 1, "%"), sw("italic", "Slanted")];
  const srcs = (l) => pk("src", "Shows", l.map((k) => [k, SRC[k].n]));
  const c = [];
  if (ty === "time") c.push(pk("layout", "Layout", [["line", "In a Row"], ["stack", "Stacked"], ["h", "Only Hours"], ["m", "Only Minutes"], ["s", "Only Seconds"], ["h1", "Hour, 1st Digit"], ["h2", "Hour, 2nd Digit"], ["m1", "Minute, 1st Digit"], ["m2", "Minute, 2nd Digit"], ["s1", "Second, 1st Digit"], ["s2", "Second, 2nd Digit"]]), ["line", "stack", "h", "h1", "h2"].includes(e.layout) && [sw("h12", "12-Hour Clock"), sw("zero", "Zero in Front", "07 instead of 7")], ["line", "stack"].includes(e.layout) && sw("sec", "Seconds"), e.layout === "line" && [pk("sep", "Between", [[":", "Colon"], [".", "Dot"], ["·", "Middle Dot"], ["-", "Dash"], ["|", "Line"], [" ", "Space"]]), sw("blink", "Blinking")], e.layout === "stack" && sl("gap", "Space Between", -40, 100, 1, "%"));
  if (ty === "date") c.push(pk("fmt", "Format", [["W D M", "Tue 22 Dec"], ["W D", "Tue 22"], ["D M", "22 Dec"], ["M D", "Dec 22"], ["W", "Tue"], ["M", "Dec"], ["D", "22"], ["D.N", "22.12"], ["N/D", "12/22"], ["D.N.Y", "22.12.2026"], ["Y", "2026"]]), pk("lang", "Language", [...Object.entries(LANG).map(([k, v]) => [k, v.n]), ["own", "Your Words"]]), e.lang === "own" && [{ k: "ownD", t: "text", l: "Days, from Sunday, with commas" }, { k: "ownM", t: "text", l: "Months, with commas" }], sw("long", "Full Names"), pk("caps", "Letters", [["upper", "ALL CAPS"], ["title", "Normal"], ["lower", "small"]]), sw("zero", "Zero in Front"));
  if (ty === "ampm") c.push({ k: "am", t: "text", l: "Before noon" }, { k: "pm", t: "text", l: "After noon" });
  if (ty === "text") c.push({ k: "text", t: "text", l: "Text", many: true });
  if (ty === "value") c.push(srcs(Object.keys(SRC)), pk("align", "Grows", [["center", "From the Middle"], ["left", "To the Right"], ["right", "To the Left"]]), { k: "unit", t: "text", l: "Unit, like %, ° or km" }, e.unit && [sl("unitSize", "Unit Size", 20, 100, 1, "%"), co("unitC", "Unit Colour", true)], sw("pad", "Zeros in Front"));
  if (ty === "ring") c.push(srcs(PROGRESS), sl("size", "Size", 20, 300), sl("thick", "Thickness", 1, 60), sl("start", "Starts At", 0, 359, 1, "°"), sl("sweep", "Length", -360, 360, 5, "°"), sl("seg", "Pieces", 0, 60), e.seg > 1 && sl("gap", "Gap", 1, 20, 1, "°"), sw("round", "Round Ends"), sl("track", "Empty Part", 0, 100, 1, "%"));
  if (ty === "bar") c.push(srcs(PROGRESS), sl("w", "Width", 2, 212), sl("h", "Height", 2, 400), sl("corner", "Round Corners", 0, 60), pk("dir", "Fills To", [["right", "Right"], ["left", "Left"], ["up", "Top"], ["down", "Bottom"]]), sl("seg", "Pieces", 0, 40), e.seg > 1 && sl("gap", "Gap", 1, 20), sl("track", "Empty Part", 0, 100, 1, "%"));
  if (ty === "hand") c.push(pk("src", "Shows", HANDS), pk("kind", "Shape", [["bar", "Round Bar"], ["square", "Square Bar"], ["taper", "Pointed"], ["leaf", "Leaf"], ["arrow", "Arrow"], ["lolly", "Lollipop"], ["dot", "Dot on a Path"], ["image", "Your Picture"]]), e.kind === "image" && { k: "asset", t: "image", l: "Picture, pointing up" }, sl("len", "Length", 5, 300), e.kind !== "image" && sl("wid", "Width", 1, 60), sl("tail", "Length Behind", 0, 150), e.kind !== "image" && sl("hub", "Centre Dot", 0, 60), e.src === "second" && sw("smooth", "Smooth", "Glides instead of ticking"));
  if (ty === "dial") c.push(sl("dia", "Size", 40, 420), pk("spin", "Turns With", [["none", "Nothing"], ...HANDS]), e.spin !== "none" && sl("at", "Current Value At", 0, 359, 15, "°"), pk("mark", "Marks", [["line", "Round Lines"], ["square", "Square Lines"], ["dot", "Dots"]]), sl("n1", "Big Marks", 0, 60), e.n1 > 0 && [sl("l1", "Big Length", 1, 80), sl("w1", "Big Width", 1, 30)], sl("n2", "Small Marks", 0, 120), e.n2 > 0 && [sl("l2", "Small Length", 1, 60), sl("w2", "Small Width", 1, 20), sl("op2", "Small Marks Visible", 0, 100, 1, "%")]);
  if (ty === "icon") c.push({ k: "icon", t: "icon", l: "Icon" }, sl("size", "Size", 8, 212));
  if (ty === "weather") c.push(sl("size", "Size", 12, 200), sw("tint", "One Colour"));
  if (ty === "status") c.push(pk("what", "Watches", [["bt", "Phone Connection"], ["lock", "Lock"], ["sleep", "Sleep Mode"]]), pk("when", "Shows When", [["on", "It Is On"], ["off", "It Is Off"]]), { k: "icon", t: "icon", l: "Icon" }, sl("size", "Size", 8, 120));
  if (ty === "shape") c.push(pk("kind", "Shape", [["rect", "Rectangle"], ["pill", "Pill"], ["circle", "Circle"], ["ring", "Ring"], ["triangle", "Triangle"], ["diamond", "Diamond"], ["hexagon", "Hexagon"], ["star", "Star"], ["heart", "Heart"]]), sl("w", "Width", 1, 300), sl("h", "Height", 1, 560), ["rect", "ring"].includes(e.kind) && sl("corner", e.kind === "ring" ? "Thickness" : "Round Corners", 0, 110));
  if (ty === "image") c.push({ k: "asset", t: "image", l: "Picture" }, pk("kind", "Cut Out", [["rect", "Rectangle"], ["circle", "Circle"], ["pill", "Pill"], ["hexagon", "Hexagon"], ["star", "Star"], ["heart", "Heart"]]), sl("w", "Width", 4, 300), sl("h", "Height", 4, 560), e.kind === "rect" && sl("corner", "Round Corners", 0, 110), sl("zoom", "Zoom", 100, 400, 5, "%"));
  if (ty === "film") c.push({ k: "assets", t: "images", l: "Pictures or a GIF" }, sl("w", "Width", 4, 212), sl("h", "Height", 4, 520), sl("ms", "Time per Picture", 16, 1000, 4, " ms"), pk("fps", "Pictures a Second", [["auto", "Best for the Band"], ["6", "Up to 6"], ["10", "Up to 10"], ["15", "Up to 15"], ["20", "Up to 20"], ["all", "All"]]), sl("rest", "Rest After Each Round", 0, 15, 1, " s"));
  if (ty === "bg") c.push(pk("kind", "Fill", [["color", "Colour"], ["gradient", "Gradient"], ["image", "Picture"]]), e.kind === "image" ? [{ k: "asset", t: "image", l: "Picture" }, sl("zoom", "Zoom", 100, 400, 5, "%"), sl("blur", "Blur", 0, 30)] : e.kind === "gradient" ? [pk("paint", "Colouring", [["line", "Straight"], ["round", "From the Middle"], ["sweep", "Around"]]), colouring(e).slice(1)] : co("c1", "Colour"), sl("dim", "Darker", 0, 95, 1, "%"));
  if (ty === "spot") c.push({ k: "opts", t: "multi", l: "Choices on the Band", o: OPEN.map((o) => [o.id, o.n]), s: "The first one shows at the start" }, pk("style", "Style", [["ring", "Ring"], ["round", "Round"], ["plain", "Plain"]]), sl("size", "Size", 44, 120), e.style === "ring" && [sl("thick", "Ring Width", 2, 14), sl("track", "Empty Part", 0, 100, 1, "%")], e.style !== "plain" && sl("plate", "Background", 0, 100, 1, "%"));
  if (ty === "tap") c.push({ k: "opts", t: "multi", l: "Opens", o: OPEN.map((o) => [o.id, o.n]), s: "Pick several to choose on the band" }, sl("w", "Width", 20, 212), sl("h", "Height", 20, 300));
  S("Content", c);
  if (["time", "date", "ampm", "text", "value"].includes(ty)) S("Font", font);
  if (ty === "dial") S("Numbers", pk("nums", "Numbers", [["none", "None"], ["12", "1 to 12"], ["quarters", "12, 3, 6, 9"], ["roman", "Roman"], ["60", "00 to 55"], ["24", "2 to 24"]]), e.nums !== "none" && [sl("numIn", "Distance from Edge", -40, 120), e.spin === "none" && sw("upright", "Upright"), ...font]);
  if (ty === "spot") S("Style", [{ k: "font", t: "font", l: "Font" }, f && f.w ? sl("weight", "Thickness", Math.round(f.w[0]), Math.round(f.w[1]), 10) : null, co("c1", "Text"), co("c2nd", "Accent"), sl("op", "Visible", 5, 100, 1, "%")]);
  else if (!["bg", "tap"].includes(ty)) {
    const pic = ty === "image" || ty === "film" || (ty === "hand" && e.kind === "image"), own = ty === "weather" && !e.tint;
    S("Colour", !pic && !own && [colouring(e, null, "Colour", ty === "ring"), ty === "time" && ["line", "stack"].includes(e.layout) && co("cm", "Minutes", true)], sl("op", "Visible", 5, 100, 1, "%"));
    if (ty !== "film" && !(ty === "hand" && e.kind === "image")) S("Outline", pk("look", "Look", [["fill", "Filled"], ["hollow", "Hollow"], ["both", "Filled with Outline"]]), e.look !== "fill" && [sl("line", "Line", 0.5, 12, 0.5), (e.look === "both" || pic) && co("lineC", "Line Colour", true)], e.look === "hollow" && !pic && sl("inside", "Inside", 0, 100, 1, "%"), !pic && [sl("glow", "Glow", 0, 30), e.glow > 0 && co("glowC", "Glow Colour", true)]);
  }
  const fx = "fx" in TYPES[ty].d;
  if (fx && !env.aod) S("Motion", pk("fx", "Motion", [["none", "None"], ["pulse", "Pulse"], ["blink", "Blink"], ["fade", "Breathe"], ["spin", "Spin"], ["float", "Float"]]), e.fx !== "none" && sl("fxMs", "One Round", 300, 5000, 100, " ms"));
  if (!env.aod && ty !== "tap") S("Depth", { ...sl("deep", "Distance", -100, 100, 5), s: "Below 0 is behind, above 0 is in front" }, "solid" in TYPES[ty].d && [sl("solid", "Thick Sides", 0, 100, 5, "%"), e.solid > 0 && co("solidC", "Side Colour", true), sl("cast", "Shadow", 0, 100, 5, "%")]);
  if (ty !== "bg") S("Place", sl("x", "Across", -60, env.W + 60), sl("y", "Down", -60, env.H + 60), "rot" in TYPES[ty].d && ty !== "value" && ty !== "dial" && ty !== "spot" && sl("rot", "Turn", -180, 180, 1, "°"), bend && sl("curve", "Curve", -100, 100, 1), { k: "@align", t: "acts", l: "Line Up", o: [["centerX", "Middle Across"], ["centerY", "Middle Down"], ...(bend ? [["edgeTop", "Round Top"], ["edgeBottom", "Round Bottom"]] : [])] });
  return out;
}

export const make = (type, over) => modern({ id: Math.random().toString(36).slice(2, 9), type, x: 106, y: 260, ...structuredClone(TYPES[type].d), ...over });
export { inked, mix, rgb };
