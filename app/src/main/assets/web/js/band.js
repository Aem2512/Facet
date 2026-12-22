// The band's body and straps, built from measurements of a real Smart Band 11:
// 22.5 x 46.6 x 9 mm around a 16.5 x 40.5 mm screen, soft matte sides, a separate back,
// metal lugs and a woven hook-and-loop strap. Units: u = world size of one screen pixel.
import * as THREE from "three";

export const BEZEL = 30, RIM = 8;                                       // screen edge to glass edge to body edge (px)

export function pill(w, h, r) {
  const s = new THREE.Shape(), x = -w / 2, y = -h / 2;
  r = Math.max(1e-4, Math.min(r, w / 2 - 1e-4, h / 2 - 1e-4));
  s.moveTo(x + r, y); s.lineTo(x + w - r, y); s.absarc(x + w - r, y + r, r, -Math.PI / 2, 0, false);
  s.lineTo(x + w, y + h - r); s.absarc(x + w - r, y + h - r, r, 0, Math.PI / 2, false);
  s.lineTo(x + r, y + h); s.absarc(x + r, y + h - r, r, Math.PI / 2, Math.PI, false);
  s.lineTo(x, y + r); s.absarc(x + r, y + r, r, Math.PI, Math.PI * 1.5, false);
  return s;
}

/** Sweeps a profile [[z, inset]...] (front to back) around a rounded outline; smooth normals. */
export function loft(w, h, r, profile, seg = 28) {
  const P = [], q = [[w / 2 - r, h / 2 - r, 0], [-w / 2 + r, h / 2 - r, 1], [-w / 2 + r, -h / 2 + r, 2], [w / 2 - r, -h / 2 + r, 3]];
  for (const [cx, cy, k] of q) for (let i = 0; i <= seg; i++) { const a = (k + i / seg) * Math.PI / 2; P.push([cx + r * Math.cos(a), cy + r * Math.sin(a), Math.cos(a), Math.sin(a)]); }
  const pos = [], nor = [], idx = [], n = P.length, m = profile.length;
  profile.forEach(([z, inset], j) => {
    const a = profile[Math.max(0, j - 1)], b = profile[Math.min(m - 1, j + 1)];
    let dn = a[0] - b[0], dz = a[1] - b[1];                            // outward normal of the profile
    const l = Math.hypot(dn, dz) || 1; dn /= l; dz /= l;
    for (const [x, y, nx, ny] of P) { pos.push(x - nx * inset, y - ny * inset, z); nor.push(nx * dn, ny * dn, dz); }
  });
  for (let j = 0; j < m - 1; j++) for (let i = 0; i < n; i++) { const A = j * n + i, B = j * n + ((i + 1) % n), C = A + n, D = B + n; idx.push(A, C, B, B, C, D); }
  const g = new THREE.BufferGeometry();
  g.setAttribute("position", new THREE.Float32BufferAttribute(pos, 3)); g.setAttribute("normal", new THREE.Float32BufferAttribute(nor, 3)); g.setIndex(idx);
  return g;
}
/** The flat end of a loft, with 0..1 texture coordinates over w x h. */
export function cap(w, h, r, inset, z, back, W = w, H = h) {
  const g = new THREE.ShapeGeometry(pill(w - 2 * inset, h - 2 * inset, r - inset), 40), p = g.attributes.position, uv = g.attributes.uv, n = g.attributes.normal;
  for (let i = 0; i < p.count; i++) { p.setZ(i, z); uv.setXY(i, (back ? -1 : 1) * p.getX(i) / W + 0.5, p.getY(i) / H + 0.5); if (back) n.setXYZ(i, 0, 0, -1); }
  if (back) { const x = g.index.array; for (let i = 0; i < x.length; i += 3) { const t = x[i]; x[i] = x[i + 1]; x[i + 1] = t; } }
  return g;
}
const curve = (z0, i0, z1, i1, bulge, n = 10) => Array.from({ length: n + 1 }, (_, k) => {   // quarter round from one profile point to another
  const a = (k / n) * Math.PI / 2, s = bulge ? Math.sin(a) : 1 - Math.cos(a), c = bulge ? 1 - Math.cos(a) : Math.sin(a);
  return [z0 + (z1 - z0) * c, i0 + (i1 - i0) * s];
});

/** A strip with rounded edges along points [y, z], with weave coordinates (u across, v along). */
export function ribbon(points, width, thick, vScale = 1, closedEnds = true) {
  const cs = [], e = 5, r = thick * 0.48;
  const corner = (x, y, a0) => { for (let i = 0; i <= e; i++) { const a = a0 + (Math.PI / 2) * (i / e); cs.push([x, y, r * Math.cos(a), r * Math.sin(a)]); } };
  corner(1, 1, 0);
  for (let k = 1; k < 8; k++) cs.push([1 - k / 4, 1, 0, r]);
  corner(-1, 1, Math.PI / 2); corner(-1, -1, Math.PI);
  for (let k = 1; k < 8; k++) cs.push([-1 + k / 4, -1, 0, -r]);
  corner(1, -1, Math.PI * 1.5);
  const pos = [], uv = [], idx = [], m = cs.length + 1;
  let len = 0;
  points.forEach((p, i) => {
    const a = points[Math.max(0, i - 1)], b = points[Math.min(points.length - 1, i + 1)], ty = b[0] - a[0], tz = b[1] - a[1], l = Math.hypot(ty, tz) || 1, ny = -tz / l, nz = ty / l;
    if (i) len += Math.hypot(p[0] - points[i - 1][0], p[1] - points[i - 1][1]);
    const f = i / (points.length - 1), w = typeof width === "function" ? width(f) : width, t = typeof thick === "function" ? thick(f) : 1;
    for (let k = 0; k < m; k++) {
      const [sx, sy, ox, oy] = cs[k % cs.length], x = sx * (w / 2 - r) + ox, v = (sy * (thick / 2 - r) + oy) * t;
      pos.push(x, p[0] + ny * v, p[1] + nz * v); uv.push(x / w + 0.5, len * vScale);
    }
    if (i) for (let k = 0; k < m - 1; k++) { const A = (i - 1) * m + k, C = i * m + k; idx.push(A, C, A + 1, A + 1, C, C + 1); }
  });
  if (closedEnds) for (const row of [0, points.length - 1]) for (let k = 1; k < m - 2; k++) { const b = row * m; row ? idx.push(b, b + k + 1, b + k) : idx.push(b, b + k, b + k + 1); }
  const g = new THREE.BufferGeometry();
  g.setAttribute("position", new THREE.Float32BufferAttribute(pos, 3)); g.setAttribute("uv", new THREE.Float32BufferAttribute(uv, 2)); g.setIndex(idx); g.computeVertexNormals();
  return g;
}

// ------------------------------------------------------------------ textures
const canvas = (w, h) => { const c = document.createElement("canvas"); c.width = w; c.height = h; return [c, c.getContext("2d")]; };
let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;

/** The woven strap: wavy ribs along it, light and dark threads by turns, darker stretches between. */
let weaveTex = null;
export function weave() {
  if (weaveTex) return weaveTex;
  const W = 512, H = 1024, cols = 20, rows = 40, [c, g] = canvas(W, H), [b, q] = canvas(W, H), im = g.createImageData(W, H), bm = q.createImageData(W, H);
  seed = 7;
  const grain = new Float32Array(W * H); for (let i = 0; i < grain.length; i++) grain[i] = rnd();
  for (let y = 0; y < H; y++) {
    const band = 0.5 + 0.5 * Math.tanh(5 * Math.sin((y / H) * Math.PI * 4 + 0.6));      // zebra stretches and plain dark ones
    for (let x = 0; x < W; x++) {
      const i = (y * W + x) * 4, edge = Math.min(x, W - 1 - x) / W, stitch = (y / H) * rows;
      const f = (x / W) * cols + 0.2 * Math.sin(stitch * Math.PI * 2), k = Math.floor(f), t = f - k;
      const round = Math.sin(t * Math.PI), knot = 0.72 + 0.28 * Math.abs(Math.sin((stitch + (k % 2) * 0.5) * Math.PI));
      const hem = edge < 0.045, fibre = 0.8 + 0.4 * grain[y * W + ((x + ((y * 3) % 7)) % W)];
      const light = hem ? 0.55 : k % 2 ? 0.2 + 0.8 * band : 0.16;
      const v = 255 * Math.min(1, light * (0.35 + 0.65 * round) * knot * fibre);
      im.data[i] = im.data[i + 1] = im.data[i + 2] = v; im.data[i + 3] = 255;
      bm.data[i] = bm.data[i + 1] = bm.data[i + 2] = 255 * (hem ? 0.55 + 0.35 * Math.abs(Math.sin(stitch * Math.PI * 2)) : round * knot) * (0.88 + 0.12 * grain[y * W + x]); bm.data[i + 3] = 255;
    }
  }
  g.putImageData(im, 0, 0); q.putImageData(bm, 0, 0);
  const T = (k, s) => { const t = new THREE.CanvasTexture(k); t.wrapS = THREE.ClampToEdgeWrapping; t.wrapT = THREE.RepeatWrapping; t.anisotropy = 8; if (s) t.colorSpace = THREE.SRGBColorSpace; return t; };
  return (weaveTex = { map: T(c, true), bump: T(b, false) });
}

/** The back plate's print. Everything a real one says, with a made-up serial number. */
const RING = ["Made in China", "5.0V⎓500mA Max", "Xiaomi Smart Band 11", "Xiaomi Communications Co.,Ltd.", "M2616B1 202609", "12345/ABCDEF123456"];
let backTex = null;
export function backPrint() {
  if (backTex) return backTex;
  const W = 1024, H = 2092, k = W / 610, [c, g] = canvas(W, H), [b, q] = canvas(W, H);
  const X = (x) => (x - 545) * k + W / 2, Y = (y) => (y - 745) * k + H / 2;   // positions measured on a photo of the back
  seed = 11;
  g.fillStyle = "#fff"; g.fillRect(0, 0, W, H); q.fillStyle = "#808080"; q.fillRect(0, 0, W, H);
  const im = q.getImageData(0, 0, W, H); for (let i = 0; i < im.data.length; i += 4) { const v = 128 + (rnd() - 0.5) * 34; im.data[i] = im.data[i + 1] = im.data[i + 2] = v; } q.putImageData(im, 0, 0);
  const both = (f) => { g.save(); f(g, true); g.restore(); q.save(); f(q, false); q.restore(); };
  const ink = "#ffffff";
  g.fillStyle = "#8c8c8c"; g.fillRect(0, 0, W, H);                     // the print is lighter than the plate
  // logo, pressed in: geometric letters drawn as strokes
  both((t, col) => {
    t.translate(X(545), Y(333)); t.lineWidth = 9.4 * k / 1.68; t.strokeStyle = col ? "#4a4a4a" : "#202020"; t.lineCap = "butt"; t.lineJoin = "round";
    const h = 17 * k, a = 17 * k; let x = -121 * k;
    const p = (f) => { t.beginPath(); f(); t.stroke(); };
    p(() => { t.moveTo(x, -h); t.lineTo(x + 36 * k, h); t.moveTo(x + 36 * k, -h); t.lineTo(x, h); }); x += 47 * k;
    p(() => { t.moveTo(x, -h); t.lineTo(x, h); }); x += 12 * k;
    p(() => { t.moveTo(x + 2 * k, -h); t.lineTo(x + 20 * k, -h); t.quadraticCurveTo(x + 31 * k, -h, x + 31 * k, -h + 11 * k); t.lineTo(x + 31 * k, h); t.lineTo(x + 11 * k, h); t.quadraticCurveTo(x, h, x, h * 0.42); t.quadraticCurveTo(x, -h * 0.12, x + 11 * k, -h * 0.12); t.lineTo(x + 31 * k, -h * 0.12); }); x += 44 * k;
    p(() => { t.roundRect(x, -h, 36 * k, 2 * h, 12 * k); }); x += 49 * k;
    p(() => { t.moveTo(x, h); t.lineTo(x, -h); t.lineTo(x + 38 * k, -h); t.quadraticCurveTo(x + 50 * k, -h, x + 50 * k, -h + a * 0.7); t.lineTo(x + 50 * k, h); t.moveTo(x + 25 * k, -h); t.lineTo(x + 25 * k, h); }); x += 62 * k;
    p(() => { t.moveTo(x, -h); t.lineTo(x, h); });
  });
  // the ring of small print, letter by letter clockwise around the sensor island
  const rx = 181 * k + 9 * k, half = (269 - 181) * k, straight = 2 * half, arc = Math.PI * rx, total = 2 * straight + 2 * arc, cx = X(554), cy = Y(744);
  const at = (s) => {                                                    // from the left side's lowest point, going up
    s = ((s % total) + total) % total;
    if (s < straight) return [cx - rx, cy + half - s, -Math.PI / 2];
    if ((s -= straight) < arc) { const t = s / rx; return [cx - rx * Math.cos(t), cy - half - rx * Math.sin(t), -Math.PI / 2 + t]; }
    if ((s -= arc) < straight) return [cx + rx, cy - half + s, Math.PI / 2];
    s -= straight; const t = s / rx; return [cx + rx * Math.cos(t), cy + half + rx * Math.sin(t), Math.PI / 2 + t];
  };
  both((t, col) => {
    t.font = `400 ${15.5 * k}px "Google Sans","Roboto","Segoe UI",sans-serif`; t.fillStyle = col ? ink : "#8d8d8d"; t.textAlign = "center"; t.textBaseline = "alphabetic";
    const lens = RING.map((s) => [...s].reduce((n, ch) => n + t.measureText(ch).width, 0)), gap = (total - lens.reduce((a, v) => a + v, 0)) / RING.length;
    let s = -12 * k + (gap > 0 ? 0 : 0);
    RING.forEach((str, j) => { for (const ch of str) { const w = t.measureText(ch).width, [x, y, a] = at(s + w / 2); t.save(); t.translate(x, y); t.rotate(a); t.fillText(ch, 0, 0); t.restore(); s += w; } s += gap; });
  });
  // bin and CE marks, thin outlines
  both((t, col) => {
    t.strokeStyle = col ? "#b4b4b4" : "#909090"; t.lineWidth = 1.5 * k;
    t.save(); t.translate(X(432), Y(1108)); t.beginPath();
    t.moveTo(-30 * k, -32 * k); t.lineTo(28 * k, -32 * k); t.moveTo(-24 * k, -32 * k); t.lineTo(-18 * k, 34 * k); t.lineTo(17 * k, 34 * k); t.lineTo(23 * k, -32 * k); t.moveTo(-8 * k, -32 * k); t.lineTo(-8 * k, -40 * k); t.lineTo(8 * k, -40 * k); t.lineTo(8 * k, -32 * k);
    t.moveTo(20 * k, 42 * k); t.arc(13 * k, 42 * k, 7 * k, 0, 7); t.moveTo(-46 * k, -48 * k); t.lineTo(46 * k, 52 * k); t.moveTo(46 * k, -48 * k); t.lineTo(-46 * k, 52 * k); t.stroke(); t.restore();
    for (const [y, e] of [[1086, 1], [1148, 0]]) {                       // C and E, turned as on the band
      t.save(); t.translate(X(699), Y(y - 26)); t.beginPath();
      t.arc(0, 0, 47 * k, 0, Math.PI); t.lineTo(-33 * k, 0); t.arc(0, 0, 33 * k, Math.PI, 0, true); t.closePath();
      if (e) { t.moveTo(-7 * k, 32 * k); t.lineTo(-7 * k, 9 * k); t.lineTo(7 * k, 9 * k); t.lineTo(7 * k, 32 * k); } t.stroke(); t.restore();
    }
  });
  const T = (x, s) => { const t = new THREE.CanvasTexture(x); t.anisotropy = 8; if (s) t.colorSpace = THREE.SRGBColorSpace; return t; };
  return (backTex = { map: T(c, true), bump: T(b, false) });
}

/** What sits behind the three sensor windows. */
let chipTex = null;
export function chips() {
  if (chipTex) return chipTex;
  const [c, g] = canvas(256, 960);
  g.fillStyle = "#050506"; g.fillRect(0, 0, 256, 960);
  const led = (y, up) => {
    const s = up ? 1 : -1;
    g.fillStyle = "#cfd3cc"; g.fillRect(62, y - 40 + 26 * s, 132, 104); g.fillStyle = "#eef0ea"; g.fillRect(72, y - 30 + 26 * s, 112, 84); g.fillStyle = "#a9c3a0"; g.fillRect(112, y - 4 + 26 * s, 32, 30);
    g.fillStyle = "#b9b4a8"; g.fillRect(68, y - 62 * s - 18, 120, 40); g.fillStyle = "#2a100a"; g.fillRect(80, y - 62 * s - 10, 96, 24); g.fillStyle = "#7d3414"; g.fillRect(98, y - 62 * s - 6, 18, 16); g.fillRect(136, y - 62 * s - 6, 18, 16);
  };
  led(160, true); led(800, false);
  g.fillStyle = "#0b0c0e"; g.fillRect(60, 366, 136, 104); g.fillRect(60, 490, 136, 104); g.strokeStyle = "#23262b"; g.lineWidth = 3; g.strokeRect(62, 368, 132, 100); g.strokeRect(62, 492, 132, 100);
  g.fillStyle = "#c9a24a"; for (const y of [440, 508, 570]) g.fillRect(196, y, 12, 8);
  chipTex = new THREE.CanvasTexture(c); chipTex.colorSpace = THREE.SRGBColorSpace;
  return chipTex;
}

// ------------------------------------------------------------------ the parts
/** Body, glass and back for a screen of d pixels. Front glass is at z = GLASS. */
export const GLASS = 0.055;
export function buildBody(d, u, M) {
  const g = new THREE.Group(), w = (d.w + 2 * BEZEL) * u, h = (d.h + 2 * BEZEL) * u, r = (d.r + BEZEL) * u, W = w + 2 * RIM * u, H = h + 2 * RIM * u, R = r + RIM * u;
  const D = Math.min(0.72, W * 0.4), add = (geo, mat, o) => { const m = new THREE.Mesh(geo, mat); if (o) m.renderOrder = o; g.add(m); return m; };
  // glass: rounded over its edge; the black area around the screen is its underside
  add(loft(w, h, r, [...curve(GLASS, 0.075, 0.018, 0.004, false).reverse().reverse(), [0.002, 0], [-0.03, 0.004]]), M.black);
  add(cap(w, h, r, 0.075, GLASS), M.under);
  // metal: a fine bright edge beside the glass, a big soft shoulder, slightly bulging sides
  add(loft(W, H, R, [[-0.02, 0.05], [0.002, 0.047], [0.008, 0.04], [0.004, 0.033]]), M.edge);
  const side = [...curve(0.004, 0.033, -D * 0.27, 0.002, true, 14), [-D * 0.36, 0], [-D * 0.5, 0.001], ...curve(-D * 0.62, 0.004, -D * 0.8, 0.022, false, 8).map(([z, i]) => [z, i])];
  add(loft(W, H, R, side), M.body);
  // back plate: matte plastic with a wide soft edge
  const inset = 0.15;
  add(loft(W, H, R, [[-D * 0.79, 0.03], [-D * 0.805, 0.026], ...curve(-D * 0.81, 0.026, -D, inset, true, 14)]), M.back);
  add(cap(W, H, R, inset, -D, true), M.backFlat);
  g.userData = { W, H, R, D, w, h };
  const tall = d.h / d.w > 1.7, k = W / 610, px = (x) => -(x - 545) * k, py = (y) => -(y - 745) * (H / 1240);   // photo pixels to world
  const back = -D, island = (iw, ih, ir, top, m1, m2, x, y) => {
    const e = 0.03, a = add(loft(iw, ih, ir, [[0.004, 0], [-top + e, 0], ...curve(-top + e, 0, -top, e, true, 8)]), m1), b = add(cap(iw, ih, ir, e, -top, true), m2);
    a.position.set(x, y, back); b.position.set(x, y, back); return b;
  };
  const flat = (w0, h0, r0, x, y, z, m) => { const q = add(cap(w0, h0, r0, 0, 0, true), m); q.position.set(x, y, z); return q; };
  const s = tall ? 1 : 0.8, iw = 362 * k * s, ih = 538 * (H / 1240) * s, cx = tall ? px(554) : 0, cy = tall ? py(744) : 0;
  island(iw, ih, Math.min(iw / 2 * 0.97, ih / 2), 0.075, M.back, M.back, cx, cy);
  const step = 137.5 * k * s;
  [[-1, 92], [0, 130], [1, 92]].forEach(([i, hh]) => {
    const q = flat(110 * k * s, hh * k * s, 34 * k * s, cx, cy - i * step, back - 0.0762, M.chips), uv = q.geometry.attributes.uv, y0 = i < 0 ? 160 : i ? 800 : 480, half = hh * 1.22;
    for (let n = 0; n < uv.count; n++) uv.setY(n, 1 - (y0 + (0.5 - uv.getY(n)) * 2 * half) / 960);
    flat(110 * k * s, hh * k * s, 34 * k * s, cx, cy - i * step, back - 0.0772, M.window).renderOrder = 2;
  });
  if (tall) {
    for (const [y, hh] of [[207, 52], [1281, 50]]) {                      // strap release buttons in their grooves
      flat(206 * k, (hh + 6) * k, 27 * k, 0, py(y), back - 0.0012, M.groove);
      island(198 * k, (hh - 2) * k, 24 * k, 0.012, M.back, M.back, 0, py(y));
    }
    flat(166 * k, 76 * k, 38 * k, px(555), py(1125), back - 0.0012, M.groove); flat(154 * k, 64 * k, 32 * k, px(555), py(1125), back - 0.002, M.back);
    for (const x of [506, 599]) flat(46 * k, 46 * k, 23 * k, px(x), py(1125), back - 0.0032, M.contact);
  }
  return g;
}

/** Lugs and strap. kind "fabric": metal lugs and the woven loop; "rubber": the band's own silicone strap. */
export function buildStrap(kind, B, M) {
  const g = new THREE.Group(), { W, H, R, D } = B, add = (geo, mat) => { const m = new THREE.Mesh(geo, mat); g.add(m); return m; };
  const zc = -D * 0.45, x0 = W * 0.362, drop = R - Math.sqrt(Math.max(0, R * R - x0 * x0)), y0 = H / 2 - drop - 0.05;   // where the sides meet the round end
  const tip = [H / 2 + 0.22, -D * 1.1];
  if (kind === "fabric") {
    for (const dir of [1, -1]) {
      for (const sx of [1, -1]) {                                       // the four horns: thick at the body, thin round tips, curving to the wrist
        const pts = [], n = 22;
        for (let i = 0; i <= n; i++) { const t = i / n, e = t * t * (1.7 - 0.7 * t); pts.push([dir * (y0 + (tip[0] - y0 + 0.07) * (t * 1.15 - 0.15 * t * t)), zc + (tip[1] - zc - 0.03) * e]); }
        const horn = ribbon(dir < 0 ? pts.reverse() : pts, 0.115, 0.28, 1, true), p = horn.attributes.position;
        // taper around the centre line
        const m = p.count / (n + 1);
        for (let i = 0; i <= n; i++) { const t = dir < 0 ? 1 - i / n : i / n, c = pts[i], f = (1 - 0.5 * t) * (t > 0.86 ? Math.sqrt(Math.max(0.02, 1 - ((t - 0.86) / 0.14) ** 2)) : 1); for (let k = 0; k < m; k++) { const j = i * m + k; p.setY(j, c[0] + (p.getY(j) - c[0]) * f); p.setZ(j, c[1] + (p.getZ(j) - c[1]) * f); } }
        horn.computeVertexNormals(); add(horn, M.lug).position.x = sx * x0;
      }
      const bar = new THREE.CylinderGeometry(0.036, 0.036, 2 * x0, 16); bar.rotateZ(Math.PI / 2); add(bar, M.lug).position.set(0, dir * (tip[0] - 0.02), tip[1]);
      // the metal bridge that clicks into the body
      const arc = []; for (let i = 0; i <= 24; i++) { const a = -0.62 + 1.24 * (i / 24); arc.push(new THREE.Vector3(R * 0.995 * Math.sin(a), dir * (H / 2 - R + R * 0.995 * Math.cos(a)), zc)); }
      add(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(arc), 24, 0.045, 10), M.lug);
    }
    const wide = 2 * x0 - 0.13, thick = 0.1, V = 0.42;
    // each end goes around its bar and lies back on the strap
    const turn = (dir) => Array.from({ length: 13 }, (_, i) => { const a = -0.5 + (Math.PI * 1.15) * (i / 12); return [dir * (tip[0] - 0.02 + 0.09 * Math.sin(a)), tip[1] + 0.09 * Math.cos(a)]; });
    const oval = (g0, from, to, n) => { const cz = tip[1] - 1.5, ry = 2.12 + g0, rz = 1.62 + g0, s0 = Math.acos(Math.min(1, 1.5 / 1.62 * 0.62)); return Array.from({ length: n + 1 }, (_, i) => { const a = s0 + (2 * Math.PI - 2 * s0) * (from + (to - from) * (i / n)); return [ry * Math.sin(a), cz + rz * Math.cos(a)]; }); };
    const soft = (pts) => { const c = new THREE.CatmullRomCurve3(pts.map(([y, z]) => new THREE.Vector3(0, y, z)), false, "centripetal"); return c.getSpacedPoints(Math.round(pts.length * 2.2)).map((p) => [p.y, p.z]); };
    add(ribbon(soft([[tip[0] + 0.07, tip[1] + 0.02], [tip[0] + 0.03, tip[1] - 0.12], ...oval(0, 0.05, 0.95, 40), [-(tip[0] + 0.03), tip[1] - 0.12], [-(tip[0] + 0.07), tip[1] + 0.02]]), wide, thick, V), M.fabric);
    add(ribbon(soft([[tip[0] - 0.09, tip[1] + 0.0], [tip[0] - 0.02, tip[1] + 0.09], [tip[0] + 0.09, tip[1] + 0.05], [tip[0] + 0.15, tip[1] - 0.1], ...oval(0.115, 0.05, 0.36, 16)]), wide, thick, V), M.fabric);
    add(ribbon(soft([[-(tip[0] - 0.09), tip[1]], [-(tip[0] - 0.02), tip[1] + 0.09], [-(tip[0] + 0.09), tip[1] + 0.05], [-(tip[0] + 0.15), tip[1] - 0.1], ...oval(0.115, 0.95, 0.52, 22)]), wide, thick, V), M.fabric);
    // the pull tab that ends the hook-and-loop side
    add(ribbon(soft(oval(0.13, 0.535, 0.495, 6)), wide * 0.92, 0.075, V), M.tab);
    return g;
  }
  const sw = 2 * x0 + 0.02, y1 = H / 2 - Math.min(R, H * 0.3), ry = 1.25, rz = 1.75;
  for (const dir of [1, -1]) {
    const pts = [];
    for (let i = 0; i <= 44; i++) { const t = i / 44, a = Math.max(0, t * 2.75 - 0.55), run = Math.min(1, t * 5) * (H / 2 - y1 + 0.02); pts.push([dir * (y1 + run + ry * Math.sin(a) * 0.82), zc - rz * (1 - Math.cos(a))]); }
    if (dir < 0) pts.reverse();
    add(ribbon(pts, (t) => { const q = dir > 0 ? t : 1 - t; return sw * (1 - 0.1 * Math.min(1, Math.max(0, q - 0.12) * 1.6)); }, 0.2), M.strap);
  }
  return g;
}
