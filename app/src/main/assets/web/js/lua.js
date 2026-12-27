// Runs a face's own main.lua on real Lua 5.4 (WebAssembly). The script only reaches the
// functions given here: no network, no files of the phone, and it is stopped if it hangs.
import { Assets, measure, paint } from "./draw.js";

const latin = (b) => { let s = ""; for (let i = 0; i < b.length; i += 8192) s += String.fromCharCode.apply(null, b.subarray(i, i + 8192)); return s; };
const text = (b) => new TextDecoder("utf-8").decode(b);
let factory, shim;

export class LuaFace {
  static async create(face, io) {
    const f = new LuaFace();
    f.face = face; f.io = io; f.assets = new Assets(face); f.last = new Map();
    factory = factory || new wasmoon.LuaFactory(new URL("../vendor/glue.wasm", import.meta.url).href);
    shim = shim || (await (await fetch(new URL("./shim.lua", import.meta.url))).text());
    await f.assets.preload();
    f.assets.onready = () => { f.force = true; };
    const engine = await factory.createEngine({ traceAllocations: true, enableProxy: false });
    f.engine = engine; f.L = engine.global; f.api = engine.cmodule;
    f.L.setMemoryMax(192e6);
    const g = (k, v) => f.L.set(k, v), A = f.assets;
    const bytesOf = (p) => { const k = A.find(p); return k ? face.files.get(k) : null; };
    g("__screen_w", face.device.w); g("__screen_h", face.device.h);
    g("__h_log", (lv, m) => io.log(lv, m));
    g("__h_measure", (s, size, w) => measure(s, size, w));
    g("__h_imgw", (p) => { const e = A.image(p); return e ? e.w : 0; });
    g("__h_imgh", (p) => { const e = A.image(p); return e ? e.h : 0; });
    g("__h_hasimg", (p) => !!A.find(p));
    g("__h_data", (n) => { const v = io.data(n); return v === undefined || v === null ? undefined : v; });
    g("__h_load", (p) => { const s = io.load(p); if (s !== undefined && s !== null) return s; const b = bytesOf(p); return b ? text(b) : io.config && (face.slots.size || face.screens.length > 2) && /(^|\/)config\.json$/.test(p) ? io.config() : undefined; });
    g("__h_store", (p, s) => io.store(p, s === undefined ? null : s));
    g("__h_file", (p) => { const k = [A.dir + p, p, "lua/" + p].find((x) => face.files.has(x)); return k ? text(face.files.get(k)) : undefined; });
    g("__h_now", () => io.now() / 1000);
    g("__h_longpress", (used) => io.longpress(used));
    g("__h_vibrate", (k) => io.vibrate(k));
    g("__h_topic", (n) => io.topic(n));
    g("__h_finish", () => io.finish && io.finish());
    engine.doStringSync(shim);
    g("SCRIPT_PATH", A.base);
    return f;
  }
  /** Calls a Lua function with a time limit; returns its first result. */
  call(ms, name, ...args) {
    const L = this.L, api = this.api, top = L.getTop();
    L.setTimeout(Date.now() + ms);
    try {
      api.lua_getglobal(L.address, name);
      for (const a of args) L.pushValue(a === undefined ? null : a);
      const rc = api.lua_pcallk(L.address, args.length, 1, 0, 0, null);
      const r = L.getValue(-1);
      if (rc !== 0) { this.fail(r); return undefined; }
      return r;
    } catch (e) { this.fail(e); return undefined; } finally { L.setTopOk ? 0 : api.lua_settop(L.address, top); }
  }
  fail(e) {
    const m = String((e && e.message) || e);
    this.io.log("error", /timeout/.test(m) ? "The script ran too long in one go and was stopped." : m);
    if (/timeout|memory/.test(m) && ++this.fails > 5) { this.dead = true; this.io.log("error", "The face was stopped after repeated failures. Restart it to try again."); }
  }
  fails = 0;
  start(ver) {
    const src = text(this.face.files.get(this.face.main)).replace(/^\ufeff/, "").replace(/^#[^\n]*/, "");
    const ok = this.call(8000, "__main", src, this.face.main.split("/").pop());
    this.call(2000, "__poll", ver);
    return ok;
  }
  tick(now, ver) { if (!this.dead) this.call(1500, "__tick", now, ver); }
  pointer(kind, x, y, now) { if (!this.dead) this.call(1500, "__pointer", kind, x, y, now); }
  screen(prev, cur) { if (!this.dead) this.call(1500, "__screen", prev, cur); }
  topic(name, x, y, z) { if (!this.dead) this.call(500, "__topic", name, x, y, z); }
  poll(ver) { if (!this.dead) this.call(1500, "__poll", ver); }
  eval(src) { return this.call(1500, "__eval", src); }
  /** Paints if something changed. Returns the cost, or null when nothing was drawn. */
  /** `under` draws what lies below the script's own objects. */
  render(g, now, force, marks, under) {
    if (this.dead) return null;
    const f = force || this.force; this.force = false;
    const list = this.call(1500, "__render", !!f, !!marks, now);
    if (typeof list !== "string") return null;
    g.setTransform(1, 0, 0, 1, 0, 0); g.globalAlpha = 1;
    g.fillStyle = "#000"; g.fillRect(0, 0, this.face.device.w, this.face.device.h);
    const u = under && under();
    g.save();
    let r;
    try { r = paint(g, list, this.assets, this.last); } catch (e) { this.io.log("error", "Drawing: " + e.message); r = { pics: 0, px: 0 }; }
    while (g.getTransform().e || 0) { g.setTransform(1, 0, 0, 1, 0, 0); break; }
    g.restore();
    if (u) r = { ...r, pics: r.pics + u.pics, px: r.px + u.px };
    return r;
  }
  stats() {
    const L = this.L, api = this.api, top = L.getTop();
    api.lua_getglobal(L.address, "__stats");
    if (api.lua_pcallk(L.address, 0, 5, 0, 0, null) !== 0) { api.lua_settop(L.address, top); return null; }
    const r = [1, 2, 3, 4, 5].map((i) => L.getValue(top + i));
    api.lua_settop(L.address, top);
    return { objects: r[0], timers: r[1], anims: r[2], subs: r[3], kb: r[4] };
  }
  close() { this.dead = true; try { this.L.close(); } catch { /* already closed */ } this.assets.close(); this.last.clear(); }
}
