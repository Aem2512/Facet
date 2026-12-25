// The page's side of a running Smart Band 7 face (js/zepp/worker.js).
export class ZeppFace {
  static create(face, io) {
    const z = new ZeppFace(face, io);
    return new Promise((ok) => { z.onReady = () => ok(z); setTimeout(() => z.onReady && z.onReady(), 5000); });
  }
  constructor(face, io) {
    this.face = face; this.io = io; this.list = []; this.info = { objects: 0, timers: 0, pics: 0, px: 0 }; this.waiting = 0; this.bitmap = null; this.dead = false;
    const w = (this.w = (globalThis.facetWorker || ((u) => new Worker(u, { type: "module" })))(new URL("./worker.js", import.meta.url)));
    w.onmessage = (m) => this.got(m.data);
    w.onerror = (e) => { io.log("error", e.message || "The face's script couldn't be started."); this.ready(); };
    if (face.script !== null) this.send({ t: "open", files: face.files, values: { ...io.values() }, code: face.script, app: face.appScript, store: io.load("zepp") }); else this.ready();
  }
  send(m) { if (!this.dead && this.face.script !== null) this.w.postMessage({ ...m, now: this.io.now(), speed: this.io.speed() }); }
  ready() { const f = this.onReady; this.onReady = null; if (f) f(); }
  got(m) {
    switch (m.t) {
      case "ready": this.wantFirst = true; this.ask(true); break;
      case "frame": this.waiting = 0; if (m.b) { if (this.bitmap) this.bitmap.close(); this.bitmap = m.b; this.fresh = true; this.info = m; } if (this.wantFirst) { this.wantFirst = false; this.ready(); } break;
      case "log": this.io.log(m.level, m.msg); break;
      case "store": this.io.store("zepp", m.data); break;
      case "slots": this.list = m.slots; for (const s of m.slots) this.face.slots.set(s.ref, s); if (this.onSlots) this.onSlots(); break;
      case "opens": this.io.opens(m.name); break;
      case "vibrate": this.io.vibrate("zepp"); break;
    }
  }
  ask(force) { this.waiting = performance.now(); this.send({ t: "frame", force: !!force, marks: !!this.marks }); }
  frame(g, force, marks) {
    if (this.dead) return null;
    if (this.face.script === null) { if (!force) return null; const p = this.face.preview(); g.setTransform(1, 0, 0, 1, 0, 0); g.fillStyle = "#000"; g.fillRect(0, 0, 192, 490); if (p) { const c = document.createElement("canvas"); c.width = p.w; c.height = p.h; c.getContext("2d").putImageData(new ImageData(new Uint8ClampedArray(p.rgba), p.w, p.h), 0, 0); const k = Math.min(192 / p.w, 490 / p.h); g.drawImage(c, (192 - p.w * k) / 2, (490 - p.h * k) / 2, p.w * k, p.h * k); } return { pics: 1, px: 192 * 490 }; }
    if (this.waiting && performance.now() - this.waiting > 6000) { this.io.log("error", "The face's script doesn't answer any more. It was stopped."); this.close(); return null; }
    this.marks = marks;
    let r = null;
    if (this.bitmap && (this.fresh || force)) { this.fresh = false; g.setTransform(1, 0, 0, 1, 0, 0); g.globalAlpha = 1; g.drawImage(this.bitmap, 0, 0); r = this.info; }
    if (!this.waiting) this.ask(force);
    return r;
  }
  screen(s) { this.send({ t: "screen", s }); }
  values() { this.send({ t: "values", values: { ...this.io.values() } }); }
  pointer(k, x, y) { this.send({ t: "pointer", k, x, y }); }
  slot(ref, i) { this.send({ t: "slot", ref, i }); }
  slotsInfo() { const nice = (n) => n.charAt(0) + n.slice(1).toLowerCase().replace(/_/g, " "); return this.list.map((s) => ({ ref: s.ref, sel: s.sel, options: s.options.map((o) => (/^[A-Z_]+$/.test(o.name) ? nice(o.name) : o.name)) })); }
  close() { this.dead = true; this.w.terminate(); if (this.bitmap) this.bitmap.close(); this.bitmap = null; }
}
