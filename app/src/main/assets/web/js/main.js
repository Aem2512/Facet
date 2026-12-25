// Ties the page together. The app calls window.Facet.*; answers go back through FacetHost.post().
import * as THREE from "three";
import { Sim, readFace, previewCanvas } from "./sim.js";
import { decodeTga, pictureInfo } from "./zepp/tga.js";
import { unzip } from "./zepp/face.js";
import { Stage } from "./scene.js";
import { Maker } from "./maker/maker.js";

const host = window.FacetHost;
const post = (m) => { try { host ? host.post(JSON.stringify(m)) : window.onFacet && window.onFacet(m); } catch (e) { console.error(e); } };
const canvas = document.getElementById("c"), root = document.documentElement;
const follow = (s) => window.Facet && window.Facet._state(s);
const sim = new Sim((m) => { if (m.type === "state") follow(m.state); if (m.type === "topic") { startMotion(); topics.add(m.name); return; } post(m); });
const stage = new Stage(canvas), topics = new Set();

const maker = new Maker({ post, sim, el: document.getElementById("m"), base: new URL("../", import.meta.url).href });

// the screen's texture: the face, enlarged smoothly
const screen = document.createElement("canvas"), sg = screen.getContext("2d");
let tex = null, scale = 3, raw = false;
function newScreen() {
  const d = sim.face.device;
  scale = Math.max(1, Math.min(4, Math.round(720 / d.w)));
  screen.width = d.w * scale; screen.height = d.h * scale;
  if (tex) tex.dispose();
  tex = new THREE.CanvasTexture(screen);
  tex.colorSpace = THREE.SRGBColorSpace; tex.generateMipmaps = true; tex.minFilter = THREE.LinearMipmapLinearFilter; tex.anisotropy = 8;
  stage.device(d, tex);
}
function compose(t) {
  sg.imageSmoothingEnabled = !raw; sg.imageSmoothingQuality = "high"; sg.globalAlpha = 1;
  sg.drawImage(sim.canvas, 0, 0, screen.width, screen.height);
  tex.needsUpdate = true; stage.dirty = true;
}
const tiny = document.createElement("canvas"); tiny.width = 8; tiny.height = 16;
const tg = tiny.getContext("2d", { willReadFrequently: true });
let lastTint = 0;
function measureTint(t) {
  if (t - lastTint < 400) return;
  lastTint = t;
  tg.drawImage(sim.canvas, 0, 0, 8, 16);
  const p = tg.getImageData(0, 0, 8, 16).data;
  let r = 0, g = 0, b = 0, w = 0, l = 0;
  for (let i = 0; i < p.length; i += 4) { const hi = Math.max(p[i], p[i + 1], p[i + 2]), k = 0.02 + ((hi - Math.min(p[i], p[i + 1], p[i + 2])) / 255) * 2 + hi / 900; r += p[i] * k; g += p[i + 1] * k; b += p[i + 2] * k; w += k; l += hi; }
  const m = Math.max(1, r / w, g / w, b / w), q = 235 / m, lum = l / (p.length / 4) / 255;
  stage.tint(((r / w) * q) / 255, ((g / w) * q) / 255, ((b / w) * q) / 255, sim.state === "ON" ? lum : lum * 0.3);
}

// ------------------------------------------------------------------ loop
let visible = true, statT = 0;
function loop(t) {
  requestAnimationFrame(loop);
  if (!visible) return;
  if (maker.active) { maker.frame(t); return; }
  stage.resize();
  if (sim.face) {
    if (sim.frame(t)) { compose(t); measureTint(t); }
    if (t - statT > 1000) { statT = t; if (wantStats) post({ type: "stats", ...sim.takeStats(), state: sim.state }); else sim.takeStats(); }
  }
  stage.frame(t);
}
requestAnimationFrame(loop);
let wantStats = false;

// like the band: the screen goes to always-on after a while without touches
let sleepAfter = 0, touched = performance.now();
setInterval(() => { if (sleepAfter && visible && sim.face && sim.state === "ON" && !sim.edit && !fingers.size && performance.now() - touched > sleepAfter * 1000) window.Facet.state("AOD"); }, 500);

// ------------------------------------------------------------------ fingers
const fingers = new Map();
let mode = null, vx = 0, pinch = 0, movedFar = 0;
const at = (e) => { const r = canvas.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; };
canvas.addEventListener("pointerdown", (e) => {
  canvas.setPointerCapture(e.pointerId); touched = performance.now();
  const [x, y] = at(e);
  fingers.set(e.pointerId, { x, y });
  if (fingers.size === 2) {
    if (mode === "face") sim.pointer("cancel", 0, 0);
    mode = "pinch"; const [a, b] = [...fingers.values()]; pinch = Math.hypot(a.x - b.x, a.y - b.y) / stage.zoom.to;
    return;
  }
  movedFar = 0; vx = 0;
  const p = sim.face && !stage.spin && stage.pick(x, y);
  if (p) { mode = "face"; sim.pointer("down", p.x, p.y); } else mode = "turn";
});
canvas.addEventListener("pointermove", (e) => {
  const f = fingers.get(e.pointerId);
  if (!f) return;
  const [x, y] = at(e), dx = x - f.x, dy = y - f.y;
  f.x = x; f.y = y; movedFar += Math.abs(dx) + Math.abs(dy);
  if (mode === "pinch" && fingers.size === 2) { const [a, b] = [...fingers.values()]; stage.zoom.to = Math.max(0.6, Math.min(3.2, Math.hypot(a.x - b.x, a.y - b.y) / pinch)); return; }
  if (mode === "face") {
    // native faces have nothing to drag, so a drag turns the band there too
    if (!sim.lua && !sim.zepp && movedFar > 14 && sim.state === "ON" && !sim.edit) { sim.pointer("cancel", 0, 0); mode = "turn"; return; }
    const p = stage.pick(x, y, true); if (p) sim.pointer("move", p.x, p.y);
  } else if (mode === "turn" && !flat) { stage.drag(dx, dy); vx = vx * 0.6 + dx * 0.4; }
});
const up = (kind) => (e) => {
  if (!fingers.delete(e.pointerId)) return;
  touched = performance.now();
  const [x, y] = at(e);
  if (mode === "face") { const p = stage.pick(x, y, true) || { x: -1, y: -1 }; sim.pointer(kind, p.x, p.y); }
  else if (mode === "turn") {
    stage.release(vx);
    if (movedFar < 8) stage.reset();                                    // a tap beside the screen turns the band back to you
  }
  if (!fingers.size) mode = null; else if (mode === "pinch") mode = "none";
};
canvas.addEventListener("pointerup", up("up")); canvas.addEventListener("pointercancel", up("cancel"));
canvas.addEventListener("contextmenu", (e) => e.preventDefault());

// ------------------------------------------------------------------ phone movement: the band leans, its reflections slide
let motion = true, rest = null, flat = false, listening = false;
function startMotion() { if (!listening) { listening = true; addEventListener("deviceorientation", onTilt); addEventListener("devicemotion", onAccel); } }
function onTilt(e) {
  if (e.beta === null || e.gamma === null) return;
  if (topics.has("sensor_orientation") && sim.lua) sim.lua.topic("sensor_orientation", e.alpha || 0, e.beta, e.gamma);
  if (!motion || !visible) return;
  if (!rest) rest = { b: e.beta, g: e.gamma };
  let db = e.beta - rest.b, dg = e.gamma - rest.g;
  if (Math.abs(db) > 90 || Math.abs(dg) > 90) { rest = { b: e.beta, g: e.gamma }; db = dg = 0; }
  rest.b += db * 0.006; rest.g += dg * 0.006;                          // slowly takes how you hold it as level
  const lim = (v, m) => m * Math.tanh(v / m);
  stage.gx.to = lim((db * Math.PI) / 180, 0.3) * 0.75; stage.gy.to = lim((dg * Math.PI) / 180, 0.38) * 0.8;
}
function onAccel(e) { const a = e.accelerationIncludingGravity; if (a && maker.active && motion) maker.feel(a); if (a && topics.has("sensor_accel") && sim.lua && sim.state === "ON") sim.lua.topic("sensor_accel", a.x || 0, a.y || 0, a.z || 0); }
startMotion();

// ------------------------------------------------------------------ for the app
const b64 = (c) => c.toDataURL("image/png").split(",")[1];
function info(face, key) {
  const p = previewCanvas(face);
  let pv = null;
  if (p) { const w = Math.min(p.width, 336), c = document.createElement("canvas"); c.width = w; c.height = Math.round((p.height * w) / p.width); c.getContext("2d").drawImage(p, 0, 0, c.width, c.height); pv = b64(c); }
  return { id: key, faceId: face.id, title: face.title, device: face.device.name, w: face.device.w, h: face.device.h, r: face.device.r, lua: !!face.main || !!face.zepp,
    aod: face.hasAod, slots: face.slots.size, files: face.files.size, pics: face.images.size + face.lists.size, bytes: face.size, preview: pv };
}
const get = async (url) => { const r = await fetch(url); if (!r.ok) throw new Error("The face file could not be read."); return r.arrayBuffer(); };
let opening = 0;

const b64bytes = (b) => { let s = ""; for (let i = 0; i < b.length; i += 32768) s += String.fromCharCode.apply(null, b.subarray(i, i + 32768)); return btoa(s); };

window.Facet = {
  sim, stage, maker, unzip,
  // ---- the face maker (js/maker)
  mkOpen(json, top, bottom, draft) { maker.ins = { t: top, b: bottom }; maker.open(json, draft).catch((e) => post({ type: "mkerror", msg: String(e.message || e) })); },
  mkNew(id, dev, name) { return maker.boot.then(() => maker.fresh(id, dev, name)).then((P) => post({ type: "mknew", id: P.id, name: P.name, json: JSON.stringify(P) })); },
  mkClose() { maker.close(); stage.last = performance.now(); stage.dirty = true; },
  mkInsets(t, b) { maker.ins = { t, b }; maker.dirty = true; },
  mkSet(k, v) { maker.set(k, v); }, mkAdd(w) { maker.add(w); }, mkAct(n, a) { maker.act(n, a); }, mkShow(s) { maker.show(s); }, mkFonts(l) { maker.setFonts(l); },
  mkStarters() { maker.prepareStarters().then((list) => post({ type: "mkstarters", list })); },
  mkCheck() { if (!maker.P) return; maker.build().then((r) => r.checks, () => maker.check()).then((list) => post({ type: "mkcheck", list })); },
  mkBuild() { if (!maker.P) return; const P = maker.P; maker.save(true); maker.build().then((r) => post({ type: "mkbuilt", id: P.id, name: P.name, face: P.face, checks: r.checks, data: b64bytes(r.bytes) })).catch((e) => post({ type: "mkerror", msg: String(e.message || e) })); },
  /** Reads a face without running it (for the library). */
  async inspect(url, key) { try { post({ type: "info", ok: true, ...info(await readFace(await get(url)), key) }); } catch (e) { post({ type: "info", ok: false, id: key, error: e.message }); } },
  async open(url, key, quick) {
    const n = ++opening;
    try {
      const swap = await sim.open(await get(url), key);
      if (n !== opening || !swap) return;
      const go = () => {
        if (!swap()) return;
        topics.clear(); newScreen(); stage.on.to = 1; lastTint = 0;
        sim.frame(performance.now()); compose(performance.now()); measureTint(performance.now());
        post({ type: "opened", id: key, slots: sim.slotsInfo(), aod: sim.face.hasAod, lua: !!sim.lua || !!sim.zepp, title: sim.face.title });
        setTimeout(() => n === opening && this.thumb(key), 1500);
      };
      if (quick || !stage.model) { go(); stage.ry.jump(quick ? 0 : -1.15); stage.rx.jump(quick ? 0 : 0.35); stage.ry.to = stage.rx.to = 0; stage.ry.w = stage.rx.w = 3.4; }
      else stage.turn(go);
    } catch (e) { if (n === opening) post({ type: "failed", id: key, error: String(e.message || e) }); }
  },
  thumb(key) { if (sim.face && sim.state === "ON" && sim.face.key === key) { const c = document.createElement("canvas"), w = Math.min(336, sim.canvas.width); c.width = w; c.height = Math.round((sim.canvas.height * w) / sim.canvas.width); c.getContext("2d").drawImage(sim.canvas, 0, 0, c.width, c.height); post({ type: "thumb", id: key, png: b64(c) }); } },
  sleep(sec) { sleepAfter = sec; touched = performance.now(); },
  spin() { if (sim.face && !stage.spin) stage.turn(null); },
  state(s) { touched = performance.now(); sim.setState(s); },
  _state(s) { stage.on.jump(s === "ON" ? 1 : s === "AOD" ? 0.28 : 0); lastTint = -1e9; stage.snap = true; },
  toggle() { this.state(sim.state === "ON" ? "AOD" : "ON"); },
  values(o) { sim.setValues(o); if (maker.active) maker.refresh(true); }, time(o) { sim.setTime(o); if (maker.active) maker.refresh(true); post({ type: "clock", ms: sim.now(), speed: sim.speed }); }, speed(x) { sim.setSpeed(x); post({ type: "clock", ms: sim.now(), speed: x }); },
  clock() { post({ type: "clock", ms: sim.now(), speed: sim.speed }); },
  finish(b, s) { stage.finish(b, s); }, layout(n, t, b) { stage.layout(n, { t, b }); if (n === "peek") stage.reset(); },
  flat(on) { flat = on; stage.flat.to = on ? 1 : 0; if (on) stage.reset(); }, raw(on) { raw = on; sim.force = true; },
  motion(on) { motion = on; if (!on) { stage.gx.to = stage.gy.to = 0; rest = null; } },
  theme(dark) { stage.dark = dark; root.dataset.theme = dark ? "dark" : "light"; stage.renderer.toneMappingExposure = dark ? 1.02 : 1.12; stage.dirty = true; },
  reset() { stage.reset(); }, late(on) { sim.late = on; }, marks(on) { sim.marks = on; sim.force = true; },
  edit(on) { sim.edit = on; sim.force = true; if (on) stage.reset(); },
  slot(ref, i) { sim.setSlot(ref, i); sim.force = true; post({ type: "slots", slots: sim.slotsInfo() }); },
  restart() { if (sim.face && this.lastOpen) this.open(...this.lastOpen); },
  clear(key) { sim.clearStorage(key); },
  stats(on) { wantStats = on; }, eval(src) { post({ type: "log", level: "print", msg: "> " + src }); if (sim.lua) { const r = sim.lua.eval(src); post({ type: "log", level: "result", msg: String(r) }); } else post({ type: "log", level: "warn", msg: sim.zepp ? "Only Lua faces take commands here." : "This face has no Lua script." }); },
  files() { const f = sim.face; if (!f) return; post({ type: "files", main: f.zepp ? f.scriptName : f.main, files: [...f.files].map(([name, b]) => ({ name, size: b.length }))
    .sort((a, b) => /\.(lua|js)$/.test(b.name) - /\.(lua|js)$/.test(a.name) || a.name.localeCompare(b.name, "en", { numeric: true })) }); },
  file(name) {
    const b = sim.face && sim.face.files.get(name);
    if (!b) return;
    if (/\.(lua|js|json|txt|md|xml|csv|cfg|ini)$/i.test(name)) { post({ type: "file", name, text: new TextDecoder().decode(b.subarray(0, 400000)) }); return; }
    if (sim.face.zepp) {
      const i = pictureInfo(b), show = (w, h, draw) => { const c = document.createElement("canvas"); c.width = w; c.height = h; draw(c.getContext("2d")); post({ type: "file", name, png: b64(c), w, h }); };
      if (i && i.kind === "png") { createImageBitmap(new Blob([b])).then((x) => show(x.width, x.height, (g) => g.drawImage(x, 0, 0)), () => post({ type: "file", name, text: `${b.length} bytes` })); return; }
      if (i) { const d = decodeTga(b); show(d.w, d.h, (g) => g.putImageData(new ImageData(d.rgba, d.w, d.h), 0, 0)); return; }
    }
    const a = sim.lua && sim.lua.assets, e = a && a.image(name);
    if (!e) { post({ type: "file", name, text: `${b.length} bytes` }); return; }
    Promise.resolve(a.decode(e)).then(() => { const c = document.createElement("canvas"); c.width = e.w; c.height = e.h; c.getContext("2d").drawImage(e.bmp, 0, 0); post({ type: "file", name, png: b64(c), w: e.w, h: e.h }); });
  },
  shot(kind) {
    if (!sim.face) return;
    if (kind === "face") { post({ type: "shot", kind, png: b64(sim.canvas) }); return; }
    const c = document.createElement("canvas"); stage.dirty = true; stage.renderer.render(stage.scene, stage.camera);
    c.width = canvas.width; c.height = canvas.height;
    const g = c.getContext("2d"), q = g.createRadialGradient(c.width / 2, c.height * 0.42, 0, c.width / 2, c.height * 0.42, c.height * 0.75), s = getComputedStyle(root);
    q.addColorStop(0, s.getPropertyValue("--mid").trim()); q.addColorStop(1, s.getPropertyValue("--bg").trim()); g.fillStyle = q; g.fillRect(0, 0, c.width, c.height); g.drawImage(canvas, 0, 0);
    post({ type: "shot", kind, png: b64(c) });
  },
  visible(on) { visible = on; stage.last = performance.now(); },
};
const open0 = window.Facet.open; window.Facet.open = function (...a) { this.lastOpen = a; return open0.apply(this, a); };
canvas.addEventListener("webglcontextlost", (e) => { e.preventDefault(); post({ type: "lost" }); });
post({ type: "ready" });
