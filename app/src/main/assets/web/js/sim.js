// The simulated band: clock, health and weather data, screen states, touch, one face at a time.
import { parseFace, KIND } from "./face.js";
import { toCanvas, FONT } from "./draw.js";
import { NativeScreen } from "./native.js";
import { LuaFace } from "./lua.js";
import { isZip, readZepp } from "./zepp/face.js";
import { ZeppFace } from "./zepp/screen.js";

/** Any face this app knows: Band 8 to 11 files, or the zip of a Band 7 face. */
export const readFace = async (buf) => (isZip(buf) ? readZepp(buf) : parseFace(buf));

export const DEFAULTS = { battery: 82, charging: 0, steps: 6240, stepGoal: 8000, heart: 72, calories: 312, calGoal: 500, spo2: 98, stress: 28,
  sleep: 84, stand: 8, standGoal: 12, distance: 4200, weather: 0, temp: 19, tempMax: 23, tempMin: 12, humidity: 54, uv: 4, aqi: 38, wind: 3,
  sunrise: 398, sunset: 1167, bt: 1, dnd: 0, lock: 0, sleeping: 0, pressure: 1013, altitude: 40, alarmH: 7, alarmM: 0 };
const WD = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"], WL = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"];
const MO = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
const ML = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"];
const pct = (a, b) => Math.max(0, Math.min(100, Math.round((a / Math.max(1, b)) * 100)));

export class Sim {
  constructor(post) {
    this.post = post; this.values = { ...DEFAULTS }; this.rev = 0;
    this.simBase = Date.now(); this.realBase = performance.now(); this.speed = 1;
    this.state = "ON"; this.face = null; this.marks = false; this.edit = false; this.late = true;
    this.canvas = document.createElement("canvas"); this.g = this.canvas.getContext("2d", { willReadFrequently: true });
    this.stats = { frames: 0, draws: 0, ms: 0, px: 0, pics: 0 };
    this.logs = new Map(); this.holdUntil = 0; this.token = 0;
  }

  // ------------------------------------------------------------------ clock
  now() { return this.simBase + (performance.now() - this.realBase) * this.speed; }
  setNow(ms) { this.simBase = ms; this.realBase = performance.now(); this.rev++; }
  setSpeed(s) { this.setNow(this.now()); this.speed = s; }
  setTime(t) {
    if (t.live) { this.setSpeed(1); this.setNow(Date.now()); return; }
    const d = new Date(this.now());
    if (t.ms !== undefined) d.setTime(t.ms);
    if (t.y !== undefined) d.setFullYear(t.y, t.mo - 1, t.d);
    if (t.h !== undefined) d.setHours(t.h, t.m || 0, t.s || 0, 0);
    if (t.add) d.setTime(d.getTime() + t.add * 60000);
    this.setNow(d.getTime());
  }

  // ------------------------------------------------------------------ data
  /** Widget data sources of native faces: two hex bytes, as in the file. */
  source(src) {
    const d = new Date(this.now()), v = this.values, h = d.getHours(), m = d.getMinutes(), s = d.getSeconds(), day = d.getDate(), mo = d.getMonth() + 1;
    switch (src) {
      case "0811": case "2811": case "3011": return h; case "0911": return h % 10; case "0A11": return (h / 10) | 0;
      case "1011": return m; case "1111": return m % 10; case "1211": return (m / 10) | 0;
      case "1811": return s; case "1911": return s % 10; case "1A11": return (s / 10) | 0;
      case "0812": return d.getFullYear(); case "0912": return d.getFullYear() % 10; case "0A12": return ((d.getFullYear() % 100) / 10) | 0; case "3012": return lunar(d)[0]; case "3812": return lunar(d)[1]; case "1012": return mo; case "1112": return mo % 10; case "1212": return (mo / 10) | 0;
      case "1812": return day; case "1912": return day % 10; case "1A12": return (day / 10) | 0; case "2012": return d.getDay();
      case "0813": return h >= 12 ? 1 : 0;
      case "0821": return v.steps; case "1021": return pct(v.steps, v.stepGoal); case "1821": return v.stepGoal;
      case "0822": return v.heart; case "1022": return v.heart > 170 ? 1 : v.heart > 150 ? 2 : v.heart > 130 ? 3 : v.heart > 110 ? 4 : 5;
      case "0823": return v.calories; case "1023": return pct(v.calories, v.calGoal); case "1823": return v.calGoal;
      case "0824": return v.stand; case "1024": return pct(v.stand, v.standGoal); case "1824": return v.standGoal;
      case "0825": return v.spo2; case "0826": return v.stress; case "0827": return v.distance;
      case "0828": case "1828": return v.sleep;
      case "2031": return v.temp; case "3031": return v.weather; case "9031": case "4031": return Math.round(v.temp * 1.8 + 32);
      case "5031": case "1031": return v.humidity; case "0831": return v.aqi; case "1831": return v.tempMax; case "2831": return v.tempMin; case "6031": return v.uv;
      case "0841": return v.battery; case "1041": return v.charging; case "1841": return v.sleeping; case "2041": return v.bt; case "2841": return v.dnd; case "3041": return v.lock;
      case "0000": return 0;
    }
    return undefined;
  }
  /** Fraction-precise time for hands (undefined for other sources). */
  smooth(src, period, span) {
    const d = new Date(this.now()), s = d.getSeconds() + (period < 1000 ? d.getMilliseconds() / 1000 : 0);
    if (src === "1811") return s;
    if (src === "1011") return d.getMinutes() + s / 60;
    if (src === "0811") { const h = d.getHours() + d.getMinutes() / 60 + s / 3600; return span <= 12 ? h % 12 : h; }
    return undefined;
  }
  /** dataman keys of Lua faces. */
  data(name) {
    const d = new Date(this.now()), v = this.values, h = d.getHours(), m = d.getMinutes(), s = d.getSeconds(), k = name;
    const T = { timeHour: h, timeMinute: m, timeSecond: s, timeCentiSecond: (d.getMilliseconds() / 10) | 0, timeHour12: h % 12 || 12,
      timeHourHigh: (h / 10) | 0, timeHourLow: h % 10, timeMinuteHigh: (m / 10) | 0, timeMinuteLow: m % 10, timeSecondHigh: (s / 10) | 0, timeSecondLow: s % 10,
      dateYear: d.getFullYear(), dateMonth: d.getMonth() + 1, dateDay: d.getDate(), dateWeek: d.getDay(), miscIsAM: h < 12 ? 1 : 0, miscIsPM: h < 12 ? 0 : 1, miscIs24H: 1 };
    if (k in T) return T[k];
    const t = /^date(Week|Month)String(Short|Long|Full)?(Pascal|Upper|Lower)?(\w*)$/.exec(k);
    if (t) {
      const w = t[1] === "Week", i = w ? d.getDay() : d.getMonth(), full = t[2] === "Long" || t[2] === "Full";
      const x = (w ? (full ? WL : WD) : full ? ML : MO)[i];
      return t[3] === "Upper" ? x.toUpperCase() : t[3] === "Lower" ? x.toLowerCase() : x;
    }
    const D = { healthStepCount: v.steps, healthStepProgress: pct(v.steps, v.stepGoal), healthStepTarget: v.stepGoal, healthStepGoal: v.stepGoal, step: v.steps,
      healthHeartRate: v.heart, heartRate: v.heart, healthHeartRateZone: this.source("1022"), healthCalorie: v.calories, healthCalorieValue: v.calories, calorie: v.calories,
      healthCalorieProgress: pct(v.calories, v.calGoal), healthCalorieTarget: v.calGoal, healthOxygenSpO2: v.spo2, healthSpO2: v.spo2, healthSleepScore: v.sleep, healthSleepDuration: v.sleep * 5,
      healthStandCount: v.stand, healthStandProgress: pct(v.stand, v.standGoal), healthStandTarget: v.standGoal, healthStress: v.stress, healthPressureIndex: v.stress, healthDistance: v.distance,
      weatherCurrentTemperature: v.temp, weatherCurrentWeather: v.weather, weatherCondition: v.weather, weatherCurrentHumidity: v.humidity, weatherCurrentAirQualityIndex: v.aqi, weatherCurrentUVIndex: v.uv, weatherCurrentWindSpeed: v.wind,
      weatherTodayTemperatureMax: v.tempMax, weatherTodayTemperatureMin: v.tempMin, weatherCurrentPressure: v.pressure,
      weatherCurrentSunRiseHour: (v.sunrise / 60) | 0, weatherCurrentSunRiseMinute: v.sunrise % 60, weatherCurrentSunSetHour: (v.sunset / 60) | 0, weatherCurrentSunSetMinute: v.sunset % 60,
      systemStatusBattery: v.battery, batteryLevel: v.battery, systemStatusCharge: v.charging, systemStatusBluetooth: v.bt, systemStatusDisturb: v.dnd, systemStatusLock: v.lock, systemStatusSleep: v.sleeping,
      systemSensorFusionAltitude: v.altitude, systemAlarmHour: v.alarmH, systemAlarmMinute: v.alarmM };
    return D[k];
  }
  setValues(o) { Object.assign(this.values, o); this.rev++; if (this.zepp) this.zepp.values(); }
  ver() { return Math.floor(this.now() / 1000) + ":" + this.rev; }

  // ------------------------------------------------------------------ storage of the face (its /data files, slot choices)
  key(p) { return `f:${(this.face && this.face.key) || "x"}:${p}`; }
  load(p) { try { const s = localStorage.getItem(this.key(p)); return s === null ? undefined : s; } catch { return undefined; } }
  store(p, s) { try { if (s === null) localStorage.removeItem(this.key(p)); else if (s.length < 2e6) localStorage.setItem(this.key(p), s); } catch { this.log("warn", "The face's storage is full."); } }
  slot(ref) { const s = this.load("slot:" + ref); return s === undefined || s === null ? ((this.face && this.face.slots.get(ref)) || {}).first || 0 : +s || 0; }
  /** What the band writes into a face's config.json: its style and the choice of every editable part. Scripts read it. */
  config() { return JSON.stringify({ theme_id: "0", data_item_cfg: [...this.face.slots].map(([ref, s]) => ({ slot_uid: String(ref), ref_id: String(s.options[Math.min(this.slot(ref), s.options.length - 1)] || 0) })) }); }
  setSlot(ref, i) { if (this.zepp) { this.zepp.slot(ref, i); return; } this.store("slot:" + ref, String(i)); for (const n of [this.native, this.under, this.over, this.aod]) if (n) n.key = null;
    if (this.lua && this.state === "ON") { this.lua.screen("ON", "OFF"); this.lua.screen("OFF", "ON"); this.lua.poll(this.ver()); }      // like after the band's own menu: the script looks again
  }
  clearStorage(key) { try { for (const k of Object.keys(localStorage)) if (k.startsWith(`f:${key}:`)) localStorage.removeItem(k); } catch { /* nothing stored */ } }

  log(level, msg) {
    msg = String(msg).slice(0, 2000);
    const n = (this.logs.get(level + msg) || 0) + 1;
    this.logs.set(level + msg, n);
    if (n <= 3 || level === "print") if (level !== "print" || (this.prints = (this.prints || 0) + 1) < 400) this.post({ type: "log", level, msg });
  }

  // ------------------------------------------------------------------ faces
  async open(buf, key) {
    const token = ++this.token;
    const face = await readFace(buf);
    if (token !== this.token) return null;
    face.key = key;
    const next = { face, lua: null, native: null, under: null, over: null, aod: null, zepp: null };
    const io = { log: (l, m) => token === this.token && this.log(l, m), data: (n) => this.data(n), now: () => this.now(), source: (s) => this.source(s), smooth: (a, b, c) => this.smooth(a, b, c),
      load: (p) => this.load(p), store: (p, s) => this.store(p, s), slot: (r) => this.slot(r), config: () => this.config(), longpress: (used) => { if (!used) this.longPress(); this.usedLong = used; },
      values: () => this.values, speed: () => this.speed, opens: (name) => this.post({ type: "opens", name, code: 0 }),
      vibrate: (k) => this.post({ type: "vibrate", kind: k }), topic: (n) => this.post({ type: "topic", name: n }) };
    const prevFace = this.face, prevLua = this.lua, prevZepp = this.zepp;
    if (face.zepp) {
      // its storage is read under its own name, before it becomes the open face
      const at = (p) => `f:${key}:${p}`;
      next.zepp = await ZeppFace.create(face, { ...io, load: (p) => { try { return localStorage.getItem(at(p)) || undefined; } catch { return undefined; } }, store: (p, s) => { try { localStorage.setItem(at(p), s); } catch { /* full */ } }, log: (l, m) => (this.zepp === next.zepp || token === this.token) && this.log(l, m) });
      next.zepp.onSlots = () => this.zepp === next.zepp && this.post({ type: "slots", slots: this.slotsInfo() });
      if (token !== this.token) { next.zepp.close(); return null; }
    }
    if (face.main) {
      if (typeof WebAssembly !== "object") throw new Error("This phone's WebView can't run Lua faces.");
      next.lua = await LuaFace.create(face, io);
      if (token !== this.token) { next.lua.close(); return null; }
    }
    if (!face.zepp) next.native = new NativeScreen(face, 0, io);
    // the band's own parts around a script: what comes before the script file lies under its drawing, what comes after lies over it
    if (face.main && !face.zepp) for (const k of ["under", "over"]) { const n = new NativeScreen(face, 0, io, k); if (n.elements.length) next[k] = n; }
    if (face.hasAod && !face.zepp) next.aod = new NativeScreen(face, 1, io);
    return () => {                                                     // the scene calls this when the band is turned away
      if (token !== this.token) { if (next.lua) next.lua.close(); if (next.zepp) next.zepp.close(); return false; }
      if (prevLua) prevLua.close();
      if (prevZepp) prevZepp.close();
      if (prevFace) for (const n of [this.native, this.under, this.over]) if (n) n.close();
      if (!next.zepp) { this.logs.clear(); this.prints = 0; } this.lastOver = 0;
      Object.assign(this, next);
      this.canvas.width = face.device.w; this.canvas.height = face.device.h;
      this.g.fillStyle = "#000"; this.g.fillRect(0, 0, face.device.w, face.device.h);
      this.state = "ON"; this.usedLong = false; this.edit = false;
      for (const w of face.warnings.slice(0, 5)) this.log("warn", w);
      if (this.lua) this.lua.start(this.ver());
      this.force = true;
      return true;
    };
  }

  /** Like the band: the screen switches at once. Any animation is the face's own. */
  setState(s) {
    if (s === this.state || !this.face) return;
    const prev = this.state;
    this.state = s;
    if (this.zepp) this.zepp.screen(s);
    if (prev === "ON") this.sleptAt = performance.now();
    if (this.lua) {
      this.lua.screen(prev, s);
      if (s === "ON") {
        // like the band: after a long sleep the time arrives a moment after waking
        if (this.late && performance.now() - (this.sleptAt || 0) > 4000) this.holdUntil = performance.now() + 140;
        else this.lua.poll(this.ver());
      }
    }
    this.force = true;
    this.post({ type: "state", state: s });
  }

  // ------------------------------------------------------------------ touch, in the band's pixels
  pointer(kind, x, y) {
    if (!this.face) return;
    if (this.state !== "ON") { if (kind === "up") this.setState("ON"); return; }
    const now = performance.now();
    if (this.zepp && !this.edit) this.zepp.pointer(kind === "cancel" ? "cancel" : kind, x, y);
    if (this.lua && !this.edit) { this.lua.pointer(kind, x, y, now); if (kind === "down") { this.lpSent = false; } return; }
    if (kind === "down") { this.down = { x, y, t: now }; clearTimeout(this.lp); this.lp = setTimeout(() => { if (this.down) { this.down = null; this.longPress(); } }, 450); }
    else if (kind === "move") { if (this.down && Math.hypot(x - this.down.x, y - this.down.y) > 12) { this.down = null; clearTimeout(this.lp); } }
    else {
      clearTimeout(this.lp);
      if (kind === "up" && this.down) this.tap(x, y);
      this.down = null;
    }
  }
  longPress() { this.post({ type: "longpress", slots: this.face.slots.size }); }
  tap(x, y) {
    const taps = (this.lua ? [this.under, this.over] : [this.native]).flatMap((n) => (n && n.taps) || []);
    const hit = taps.reverse().find((t) => x >= t.box[0] - 4 && y >= t.box[1] - 4 && x <= t.box[2] + 4 && y <= t.box[3] + 4);
    if (!hit) return;
    if (this.edit && hit.slot) { this.post({ type: "slot", ref: hit.slot }); return; }
    const a = this.face.actions.get(hit.ref), nm = a && this.face.names.get(a.name);
    this.post({ type: "opens", name: nm ? nm[0] : "", code: a ? a.action : 0 });
  }
  slotsInfo() {
    if (!this.face) return [];
    if (this.zepp) return this.zepp.slotsInfo();
    return [...this.face.slots].map(([ref, s]) => ({ ref, sel: Math.min(this.slot(ref), s.options.length - 1),
      options: s.options.map((o) => { const a = this.face.actions.get(o), n = a && this.face.names.get(a.name); return n ? n[0] : "Option"; }) }));
  }

  // ------------------------------------------------------------------ one frame; true when the picture changed
  frame(t) {
    if (!this.face) return false;
    const a = performance.now(), g = this.g;
    let r = null;
    const force = this.force; this.force = false;
    if (this.state === "OFF") {
      if (force) { g.setTransform(1, 0, 0, 1, 0, 0); g.fillStyle = "#000"; g.fillRect(0, 0, this.canvas.width, this.canvas.height); r = { pics: 0, px: 0 }; }
    } else if (this.zepp && (this.state === "ON" || this.face.hasAod)) {
      r = this.zepp.frame(g, force, this.marks);
    } else if (this.state === "AOD") {
      if (this.aod) r = this.aod.render(g, t, force);
      else r = this.systemAod(g, force);
    } else if (this.lua) {
      if (this.holdUntil && a >= this.holdUntil) { this.holdUntil = 0; this.lua.poll(this.ver()); }
      if (!this.holdUntil) { this.lastVer = this.ver(); }
      this.lua.tick(t, this.holdUntil ? this.lastVer : this.lastVer);
      const lo = this.under, up = this.over, lay = this.edit !== this.wasEdit || (lo && lo.render(null, t)) || (up && up.render(null, t));
      r = this.lua.render(g, t, force || lay, this.marks, lo && (() => lo.render(g, t, true)));
      if (r && up) { const q = up.render(g, t, true); r = { ...r, pics: r.pics + q.pics, px: r.px + q.px }; }
      if (r && (this.edit || this.marks)) for (const n of [lo, up]) if (n) this.outline(g, n);
      this.wasEdit = this.edit;
    } else {
      r = this.native.render(g, t, force || (this.edit !== this.wasEdit));
      this.wasEdit = this.edit;
      if (r && (this.edit || this.marks)) this.outline(g);
    }
    const ms = performance.now() - a, s = this.stats;
    s.frames++; s.ms += ms; s.max = Math.max(s.max || 0, ms);
    if (r) { s.draws++; s.px += r.px; s.pics = r.pics; }
    return !!r;
  }
  outline(g, n = this.native) {
    for (const t of n.taps || []) {
      const [x0, y0, x1, y1] = t.box;
      g.strokeStyle = this.edit && t.slot ? "#2f8dff" : "rgba(255,196,0,.95)"; g.lineWidth = this.edit ? 2 : 1;
      g.beginPath(); g.roundRect(x0 - 3, y0 - 3, x1 - x0 + 6, y1 - y0 + 6, this.edit ? 14 : 2); g.stroke();
    }
  }
  /** Faces without an AOD of their own: the band shows its system clock. */
  systemAod(g, force) {
    const d = new Date(this.now()), k = `${d.getHours()}:${d.getMinutes()}:${this.values.battery}`;
    if (!force && k === this.aodKey) return null;
    this.aodKey = k;
    const { w, h } = this.face.device, p = (n) => String(n).padStart(2, "0"), tall = h > w * 1.6;
    g.setTransform(1, 0, 0, 1, 0, 0); g.fillStyle = "#000"; g.fillRect(0, 0, w, h);
    g.fillStyle = "#c9ccd1"; g.textAlign = "center"; g.textBaseline = "middle";
    const big = Math.round(w * (tall ? 0.5 : 0.27));
    g.font = `300 ${big}px ${FONT}`;
    if (tall) { g.fillText(p(d.getHours()), w / 2, h / 2 - big * 0.52); g.fillText(p(d.getMinutes()), w / 2, h / 2 + big * 0.52); }
    else g.fillText(`${p(d.getHours())}:${p(d.getMinutes())}`, w / 2, h / 2);
    g.fillStyle = "#7d828a"; g.font = `400 ${Math.round(w * (tall ? 0.105 : 0.055))}px ${FONT}`;
    g.fillText(`${WD[d.getDay()]} ${d.getDate()} ${MO[d.getMonth()]}`, w / 2, h / 2 + big * (tall ? 1.32 : 0.95));
    g.fillText(`${this.values.battery}%`, w / 2, h / 2 - big * (tall ? 1.32 : 0.95));
    return { pics: 0, px: 0 };
  }
  takeStats() {
    const s = this.stats, L = this.lua && !this.lua.dead ? this.lua.stats() : null, area = this.canvas.width * this.canvas.height || 1;
    if (s.draws) this.lastOver = +(s.px / s.draws / area).toFixed(2);          // a resting face keeps its last real value
    this.stats = { frames: 0, draws: 0, ms: 0, px: 0, pics: s.pics };
    return { fps: s.draws, ms: s.frames ? +(s.ms / s.frames).toFixed(2) : 0, peak: +(s.max || 0).toFixed(1), overdraw: this.lastOver || 0, pics: s.pics || 0,
      objects: this.zepp ? this.zepp.info.objects : L ? L.objects : this.native ? this.native.elements.length : 0, timers: this.zepp ? this.zepp.info.timers : L ? L.timers : 0, anims: L ? L.anims : 0, luaKb: L ? Math.round(L.kb) : 0 };
  }
}

/** A face's own preview as a picture, or null when it has none (or an empty one). */
export function previewCanvas(face) {
  try {
    const p = face.preview && face.preview();
    if (!p) return null;
    let lit = 0;
    for (let i = 0; i < p.rgba.length; i += 4 * 37) if (p.rgba[i + 3] > 16 && p.rgba[i] + p.rgba[i + 1] + p.rgba[i + 2] > 60) lit++;
    return lit > 6 ? toCanvas(p) : null;
  } catch { return null; }
}
export { parseFace, KIND };

/** Month and day of the Chinese calendar. */
function lunar(d) {
  try {
    const p = new Intl.DateTimeFormat("en-u-ca-chinese", { month: "numeric", day: "numeric" }).formatToParts(d), n = (t) => parseInt((p.find((x) => x.type === t) || {}).value, 10) || 1;
    return [n("month"), n("day")];
  } catch { return [1, 1]; }
}
