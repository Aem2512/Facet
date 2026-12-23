// The band in 3D: metal body, glass, strap, studio lights, and the face as its lit screen.
import * as THREE from "three";
import { buildBody, buildStrap, screenGeometry, weave, backPrint, chips } from "./band.js";

export const BODIES = {
  black: { c: 0x1b1c1f, m: 0.55, r: 0.46 },
  graphite: { c: 0x5b5e66, m: 1, r: 0.32 }, silver: { c: 0xd2d5da, m: 1, r: 0.24 }, gold: { c: 0xd8b98c, m: 1, r: 0.26 },
  rose: { c: 0xd9a79b, m: 1, r: 0.27 }, ceramic: { c: 0xf4f3f0, m: 0.05, r: 0.16 }, midnight: { c: 0x1c2740, m: 0.9, r: 0.3 },
};
export const FABRICS = { loop: 0x6e7076, loopgrey: 0xb9bcc2, loopnavy: 0x5c74ad, loopgreen: 0x7f9a78, looporange: 0xf08a4b, loopsand: 0xd8c6a2 };
export const STRAPS = {
  black: 0x17181b, white: 0xe9e8e4, orange: 0xf2682a, navy: 0x24365f, green: 0x5d7a5c, pink: 0xe7a9b4, sand: 0xcdb892, purple: 0x7a68b8, none: null,
};

class Spring {                                                          // critically damped: settles, never bounces
  constructor(v, w = 9) { this.v = v; this.to = v; this.d = 0; this.w = w; }
  step(dt) {
    const x = this.v - this.to;
    if (Math.abs(x) < 1e-4 && Math.abs(this.d) < 1e-4) { this.v = this.to; this.d = 0; return false; }
    const w = this.w, e = Math.exp(-w * dt), t = (this.d + w * x) * dt;
    this.d = (this.d - w * t) * e; this.v = this.to + (x + t) * e;
    return true;
  }
  jump(v) { this.v = this.to = v; this.d = 0; }
}

function studio(renderer) {                                             // soft boxes, for long clean reflections
  const s = new THREE.Scene(), box = (w, h, x, y, z, i, c = 0xffffff) => {
    const m = new THREE.Mesh(new THREE.PlaneGeometry(w, h), new THREE.MeshBasicMaterial({ color: new THREE.Color(c).multiplyScalar(i), side: THREE.DoubleSide }));
    m.position.set(x, y, z); m.lookAt(0, 0, 0); s.add(m);
  };
  s.add(new THREE.Mesh(new THREE.SphereGeometry(30, 24, 16), new THREE.MeshBasicMaterial({ color: 0x15161a, side: THREE.BackSide })));
  box(3, 16, -11, 3, 7, 9); box(2, 14, 12, -1, 5, 6, 0xeaf1ff); box(14, 4, 0, 13, 3, 7); box(10, 2, 2, -13, 5, 2.4, 0xffe9d6); box(5, 5, 6, 8, 12, 2.2); box(12, 8, 0, 2, -14, 1.2, 0xbfd2ff);
  box(2, 18, 13, 0, -4, 11, 0xf2f6ff); box(2, 18, -13, 0, -4, 11, 0xfff4ea);   // edges stay lit on a dark page
  const p = new THREE.PMREMGenerator(renderer), t = p.fromScene(s, 0.02).texture;
  p.dispose();
  return t;
}
function glowTexture() {
  const c = document.createElement("canvas"); c.width = c.height = 256;
  const g = c.getContext("2d"), q = g.createRadialGradient(128, 128, 0, 128, 128, 128);
  q.addColorStop(0, "rgba(255,255,255,1)"); q.addColorStop(0.35, "rgba(255,255,255,.42)"); q.addColorStop(0.7, "rgba(255,255,255,.09)"); q.addColorStop(1, "rgba(255,255,255,0)");
  g.fillStyle = q; g.fillRect(0, 0, 256, 256);
  return new THREE.CanvasTexture(c);
}

export class Stage {
  constructor(canvas) {
    const r = this.renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true, powerPreference: "high-performance" });
    r.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2.5));
    r.toneMapping = THREE.ACESFilmicToneMapping; r.toneMappingExposure = 1.02;
    this.scene = new THREE.Scene(); this.scene.environment = studio(r);
    this.camera = new THREE.PerspectiveCamera(26, 1, 0.1, 60);
    this.camera.position.set(0, 0, 11);
    this.key = new THREE.DirectionalLight(0xffffff, 1.5); this.key.position.set(-4, 6, 8); this.scene.add(this.key);
    this.rim = new THREE.PointLight(0xffffff, 0, 14, 1.6); this.rim.position.set(0, 0, -1.5);
    this.pivot = new THREE.Group(); this.scene.add(this.pivot);
    this.pivot.add(this.rim);
    this.glow = new THREE.Mesh(new THREE.PlaneGeometry(1, 1), new THREE.MeshBasicMaterial({ map: glowTexture(), transparent: true, depthWrite: false, opacity: 0, blending: THREE.AdditiveBlending, toneMapped: false }));
    this.glow.position.z = -2.4; this.scene.add(this.glow);
    this.shade = new THREE.Mesh(new THREE.PlaneGeometry(1, 1), new THREE.MeshBasicMaterial({ map: glowTexture(), color: 0x000000, transparent: true, depthWrite: false, opacity: 0 }));
    this.shade.position.z = -2.3; this.scene.add(this.shade);
    this.rx = new Spring(0, 7); this.ry = new Spring(0, 7); this.gx = new Spring(0, 12); this.gy = new Spring(0, 12);
    this.px = new Spring(0, 8); this.py = new Spring(0, 8); this.sc = new Spring(0.72, 8); this.zoom = new Spring(1, 9); this.on = new Spring(0, 6); this.flat = new Spring(0, 7);
    this.spin = null; this.avg = new THREE.Color(0, 0, 0); this.glowTo = new THREE.Color(0, 0, 0);
    this.body = "black"; this.strap = "loop"; this.layoutName = "home"; this.dark = true; this.dirty = true; this.last = performance.now();
    this.mats = {
      body: new THREE.MeshPhysicalMaterial({ color: 0x3a3c41, metalness: 0.95, roughness: 0.34, envMapIntensity: 1.15, clearcoat: 0.25, clearcoatRoughness: 0.4 }),
      black: new THREE.MeshPhysicalMaterial({ color: 0x030304, metalness: 0, roughness: 0.12, envMapIntensity: 0.42, clearcoat: 1, clearcoatRoughness: 0.05 }),
      glass: new THREE.MeshPhysicalMaterial({ color: 0x000000, metalness: 0, roughness: 0.07, envMapIntensity: 0.1, transparent: true, blending: THREE.AdditiveBlending, depthWrite: false, clearcoat: 1, clearcoatRoughness: 0.02 }),
      strap: new THREE.MeshPhysicalMaterial({ color: 0x17181b, metalness: 0, roughness: 0.62, envMapIntensity: 0.55, sheen: 0.35, sheenRoughness: 0.6, sheenColor: 0x888888 }),
      sensor: new THREE.MeshPhysicalMaterial({ color: 0x060607, metalness: 0, roughness: 0.3, envMapIntensity: 0.18, clearcoat: 0.4, clearcoatRoughness: 0.2 }),
      edge: new THREE.MeshPhysicalMaterial({ color: 0x55575c, metalness: 1, roughness: 0.22, envMapIntensity: 1.2 }),
      lug: new THREE.MeshPhysicalMaterial({ color: 0xb9b6b0, metalness: 1, roughness: 0.36, envMapIntensity: 1.15 }),
      under: new THREE.MeshBasicMaterial({ color: 0x000000 }),
      groove: new THREE.MeshBasicMaterial({ color: 0x030303 }),
      contact: new THREE.MeshPhysicalMaterial({ color: 0x9a9a9c, metalness: 1, roughness: 0.42 }),
      window: new THREE.MeshPhysicalMaterial({ color: 0x000000, metalness: 0, roughness: 0.05, envMapIntensity: 0.35, transparent: true, blending: THREE.AdditiveBlending, depthWrite: false }),
      tab: new THREE.MeshPhysicalMaterial({ color: 0x1a1b1d, metalness: 0, roughness: 0.8, envMapIntensity: 0.5, sheen: 0.4, sheenRoughness: 0.7 }),
    };
    const W = weave(), P = backPrint(), plate = { color: 0x232427, metalness: 0, roughness: 0.62, envMapIntensity: 0.55 };
    this.mats.fabric = new THREE.MeshPhysicalMaterial({ color: 0xffffff, map: W.map, bumpMap: W.bump, bumpScale: 5, metalness: 0, roughness: 0.92, envMapIntensity: 0.6, sheen: 0.35, sheenRoughness: 0.5, sheenColor: 0x9a9da6 });
    this.mats.back = new THREE.MeshPhysicalMaterial(plate);
    this.mats.backFlat = new THREE.MeshPhysicalMaterial({ ...plate, color: 0x3e4045, map: P.map, bumpMap: P.bump, bumpScale: 1.4 });
    this.mats.chips = new THREE.MeshBasicMaterial({ map: chips(), color: 0xbfbfbf });
    // seen from behind, the far side of the strap fades away so the back stays in view
    this.open = { value: 0 };
    for (const m of [this.mats.fabric, this.mats.tab, this.mats.strap]) {
      m.side = THREE.DoubleSide;
      m.onBeforeCompile = (sh) => {
        sh.uniforms.uOpen = this.open;
        sh.vertexShader = sh.vertexShader.replace("#include <common>", "#include <common>\nvarying float vDeep;").replace("#include <begin_vertex>", "#include <begin_vertex>\nvDeep = -position.z;");
        sh.fragmentShader = sh.fragmentShader.replace("#include <common>", "#include <common>\nvarying float vDeep;\nuniform float uOpen;")
          .replace("#include <opaque_fragment>", "diffuseColor.a *= 1.0 - uOpen * smoothstep(0.95, 1.75, vDeep);\nif (diffuseColor.a < 0.02) discard;\n#include <opaque_fragment>");
      };
    }
    // how strongly the studio shows in a material only counts for one that names it as its own
    for (const m of [this.mats.glass, this.mats.black, this.mats.window]) m.envMap = this.scene.environment;
    this.screenMat = new THREE.MeshBasicMaterial({ toneMapped: false });
    this.ray = new THREE.Raycaster();
  }

  /** Builds the watch for a screen of w x h pixels with corner radius r. */
  device(d, tex) {
    if (this.model) { this.pivot.remove(this.model); this.model.traverse((o) => o.geometry && o.geometry.dispose()); }
    const u = d.h / d.w > 1.7 ? 3.3 / d.h : 2.75 / Math.max(d.h, d.w * 1.06);   // world units per pixel
    const m = this.model = new THREE.Group(), M = this.mats, body = buildBody(d, u, M), B = (this.build = body.userData); m.add(body);
    this.dim = { w: B.W, h: B.H, u, d };
    // the face bends with the glass at its edge; over it lies the glass with its reflections
    this.screenMat.map = tex; this.screenMat.needsUpdate = true;
    this.screen = new THREE.Group(); for (const g of screenGeometry(d, u, 0.0012)) this.screen.add(new THREE.Mesh(g, this.screenMat)); m.add(this.screen);
    for (const g of screenGeometry(d, u, 0.0024, 12)) { const o = new THREE.Mesh(g, M.glass); o.renderOrder = 3; m.add(o); }
    this.strapKind = null;
    this.pivot.add(m);
    this.finish(this.body, this.strap); this.resize(true);
  }
  finish(body, strap) {
    this.body = BODIES[body] ? body : "black"; this.strap = strap in STRAPS || strap in FABRICS ? strap : "loop";
    const b = BODIES[this.body], M = this.mats;
    M.body.color.setHex(b.c); M.body.metalness = b.m; M.body.roughness = b.r; M.body.clearcoat = b.m < 0.5 ? 1 : 0.25; M.body.clearcoatRoughness = b.m < 0.5 ? 0.08 : 0.4;
    M.edge.color.setHex(b.c).lerp(new THREE.Color(0xffffff), 0.28);
    const dark = this.body === "black" || this.body === "graphite" || this.body === "midnight";
    M.back.color.setHex(dark ? 0x232427 : 0xb8babd); M.backFlat.color.setHex(dark ? 0x3e4045 : 0xffffff);
    M.lug.color.setHex(this.body === "gold" ? 0xd8b98c : this.body === "rose" ? 0xd9a79b : 0xb9b6b0);
    const fab = FABRICS[this.strap], s = fab === undefined ? STRAPS[this.strap] : null, kind = fab !== undefined ? "fabric" : s === null ? "none" : "rubber";
    if (this.model && this.strapKind !== kind) {
      if (this.straps) { this.model.remove(this.straps); this.straps.traverse((o) => o.geometry && o.geometry.dispose()); this.straps = null; }
      if (kind !== "none") { this.straps = buildStrap(kind, this.build, M); this.model.add(this.straps); }
      this.strapKind = kind;
    }
    if (kind === "fabric") { M.fabric.color.setHex(fab); M.fabric.sheenColor.setHex(fab); M.tab.color.setHex(fab).multiplyScalar(0.12); }
    else if (kind === "rubber") { M.strap.color.setHex(s); M.strap.sheenColor.setHex(s).lerp(new THREE.Color(0xffffff), 0.12); }
    this.dirty = true;
  }

  // ------------------------------------------------------------------ framing
  resize(force) {
    const c = this.renderer.domElement, w = c.clientWidth, h = c.clientHeight;
    if (!w || !h || (!force && w === this.cw && h === this.ch)) return;
    this.cw = w; this.ch = h;
    this.renderer.setSize(w, h, false); this.camera.aspect = w / h; this.camera.updateProjectionMatrix();
    this.layout(this.layoutName, this.insets, true);
  }
  /** Where the band sits: "home" fills the space between the insets, "peek" is small at the top. */
  layout(name, insets, now) {
    this.layoutName = name; this.insets = insets || this.insets || { t: 0, b: 0 };
    if (!this.dim || !this.ch) return;
    const vh = 2 * Math.tan((this.camera.fov * Math.PI) / 360) * this.camera.position.z, vw = vh * this.camera.aspect;
    const top = this.insets.t / this.ch, bot = this.insets.b / this.ch;
    const room = 1 - top - bot, mid = (bot - top) / 2;                  // centre of the free area
    const fill = name === "peek" ? 0.86 : this.dim.d.h / this.dim.d.w > 1.7 ? 0.8 : 0.56;
    const s = Math.min((vh * room * fill) / this.dim.h, (vw * (name === "peek" ? 0.7 : 0.8)) / this.dim.w);
    // the strap fades out before it reaches the text above and the button below
    const c = this.renderer.domElement, t = this.insets.t, b = this.insets.b;
    const mask = name === "peek" ? "none" : `linear-gradient(transparent ${t - 26}px,#000 ${t + 40}px,#000 calc(100% - ${b + 40}px),transparent calc(100% - ${b - 26}px))`;
    c.style.webkitMaskImage = c.style.maskImage = mask;
    this.sc.to = s; this.py.to = mid * vh; this.px.to = 0; this.fit = s;
    if (now) { this.sc.jump(s); this.py.jump(this.py.to); }
    this.dirty = true;
  }

  // ------------------------------------------------------------------ touch
  /** Screen pixel under a point of the page, or null when it misses the screen. */
  pick(x, y, loose) {
    if (!this.screen) return null;
    const n = new THREE.Vector2((x / this.cw) * 2 - 1, -(y / this.ch) * 2 + 1);
    this.ray.setFromCamera(n, this.camera);
    const h = this.ray.intersectObject(this.screen, true)[0], d = this.dim.d;
    if (h && h.face && this.ray.ray.direction.dot(new THREE.Vector3(0, 0, 1).transformDirection(this.screen.matrixWorld)) < 0) return { x: h.uv.x * d.w, y: (1 - h.uv.y) * d.h };
    if (!loose) return null;
    const pl = new THREE.Plane().setFromNormalAndCoplanarPoint(new THREE.Vector3(0, 0, 1).transformDirection(this.screen.matrixWorld), this.screen.getWorldPosition(new THREE.Vector3()));
    const q = this.ray.ray.intersectPlane(pl, new THREE.Vector3());
    if (!q) return null;
    this.screen.worldToLocal(q);
    return { x: (q.x / (d.w * this.dim.u) + 0.5) * d.w, y: (0.5 - q.y / (d.h * this.dim.u)) * d.h };
  }
  drag(dx, dy) { this.ry.to += dx * 0.0095; this.rx.to = Math.max(-1.25, Math.min(1.25, this.rx.to + dy * 0.0075)); this.ry.w = this.rx.w = 16; }
  release(vx) { this.ry.w = this.rx.w = 7; this.ry.to += Math.max(-1.6, Math.min(1.6, vx * 0.06)); }
  reset() { this.ry.v = Math.atan2(Math.sin(this.ry.v), Math.cos(this.ry.v)); this.ry.to = 0; this.rx.to = 0; this.zoom.to = 1; this.ry.w = this.rx.w = 6; }
  /** Turns the band once; swap() runs while its back faces you. */
  turn(swap) { this.spin = { t: 0, swap, done: false }; this.ry.v = Math.atan2(Math.sin(this.ry.v), Math.cos(this.ry.v)); this.ry.to = 0; this.rx.to = 0; }

  /** The light the screen throws; after a screen switch it changes at once too. */
  tint(r, g, b, lum) { this.glowTo.setRGB(r, g, b, THREE.SRGBColorSpace); this.lum = lum; if (this.snap) { this.snap = false; this.avg.copy(this.glowTo); this.dirty = true; } }

  frame(t) {
    const dt = Math.min(0.05, (t - this.last) / 1000); this.last = t;
    let move = false;
    for (const s of [this.rx, this.ry, this.gx, this.gy, this.px, this.py, this.sc, this.zoom, this.on, this.flat]) move = s.step(dt) || move;
    let extra = 0;
    if (this.spin) {
      const s = this.spin; s.t = Math.min(1, s.t + dt / 0.95);
      const e = s.t < 0.5 ? 4 * s.t ** 3 : 1 - (-2 * s.t + 2) ** 3 / 2;
      extra = e * Math.PI * 2;
      if (!s.done && s.t >= 0.5) { s.done = true; s.swap && s.swap(); }
      if (s.t >= 1) this.spin = null;
      move = true;
    }
    const k = 1 - Math.exp(-dt * 5), d = Math.abs(this.avg.r - this.glowTo.r) + Math.abs(this.avg.g - this.glowTo.g) + Math.abs(this.avg.b - this.glowTo.b);
    if (d > 0.004) { this.avg.lerp(this.glowTo, k); move = true; }
    if (!move && !this.dirty) return false;
    this.dirty = false;
    const f = 1 - this.flat.v, on = this.on.v, sc = this.sc.v * this.zoom.v;
    this.pivot.rotation.set((this.rx.v + this.gx.v) * f, (this.ry.v + this.gy.v) * f + extra, 0);
    this.pivot.position.set(this.px.v, this.py.v, 0); this.pivot.scale.setScalar(sc);
    const away = -Math.cos(this.pivot.rotation.x) * Math.cos(this.pivot.rotation.y), op = Math.max(0, Math.min(1, (away + 0.05) / 0.5));
    this.open.value = op * op * (3 - 2 * op);
    for (const m of [this.mats.fabric, this.mats.tab, this.mats.strap]) if (m.transparent !== op > 0) { m.transparent = op > 0; m.needsUpdate = true; }
    this.rim.color.copy(this.avg); this.rim.intensity = Math.max(0, Math.cos(this.pivot.rotation.y)) * on * 9 * (0.25 + (this.lum || 0) * 2);
    const gs = this.dim ? Math.max(this.dim.w, this.dim.h) * sc : 1, wide = this.dim ? Math.max(this.dim.w * 2.9, this.dim.h * 1.12) * sc : 1;
    this.glow.scale.set(wide * 1.5, gs * 2.1, 1); this.glow.position.set(this.px.v, this.py.v, -2.4); this.glow.material.color.copy(this.avg);
    this.glow.visible = this.shade.visible = !!this.dim;
    this.glow.material.opacity = on * (this.dark ? 0.55 : 0.2) * Math.min(1, 0.35 + (this.lum || 0) * 2.4);
    this.shade.scale.set(wide * 0.86, gs * 1.32, 1); this.shade.position.set(this.px.v, this.py.v - 0.18 * sc, -2.3); this.shade.material.opacity = this.dark ? 0.5 : 0.3;
    this.renderer.render(this.scene, this.camera);
    return true;
  }
}
