// Smart Band 7 faces: a zip with app.json, a script and pictures (Zepp OS 1.0).
import { decodeTga, pictureInfo } from "./tga.js";

const MAX = 96 * 1024 * 1024;
async function inflate(b) {
  if (globalThis.facetInflate) return globalThis.facetInflate(b, MAX);          // the iPhone app brings its own for old systems
  if (typeof DecompressionStream !== "function") throw new Error("This phone's WebView is too old for Band 7 faces.");
  const s = new Blob([b]).stream().pipeThrough(new DecompressionStream("deflate-raw")), out = [], r = s.getReader(); let n = 0;
  for (;;) { const { done, value } = await r.read(); if (done) break; n += value.length; if (n > MAX) throw new Error("The face is too big."); out.push(value); }
  const o = new Uint8Array(n); n = 0; for (const p of out) { o.set(p, n); n += p.length; } return o;
}
export const isZip = (buf) => { const b = new Uint8Array(buf, 0, Math.min(4, buf.byteLength)); return b[0] === 0x50 && b[1] === 0x4b && b[2] === 3 && b[3] === 4; };

export async function unzip(buf) {
  const b = new Uint8Array(buf), v = new DataView(buf), files = new Map();
  let e = b.length - 22; while (e >= 0 && v.getUint32(e, true) !== 0x06054b50) e--;
  if (e < 0) throw new Error("The face file is damaged.");
  let p = v.getUint32(e + 16, true), total = 0; const n = v.getUint16(e + 10, true), jobs = [];
  if (n > 3000) throw new Error("The face has too many files.");
  for (let i = 0; i < n && v.getUint32(p, true) === 0x02014b50; i++) {
    const how = v.getUint16(p + 10, true), size = v.getUint32(p + 20, true), real = v.getUint32(p + 24, true), ln = v.getUint16(p + 28, true), at = v.getUint32(p + 42, true);
    const name = new TextDecoder().decode(b.subarray(p + 46, p + 46 + ln)); p += 46 + ln + v.getUint16(p + 30, true) + v.getUint16(p + 32, true);
    if (name.endsWith("/") || name.includes("..")) continue;
    total += real; if (total > MAX) throw new Error("The face is too big.");
    const s = at + 30 + v.getUint16(at + 26, true) + v.getUint16(at + 28, true), d = b.subarray(s, s + size);
    files.set(name, d); if (how === 8) jobs.push(inflate(d).then((x) => files.set(name, x))); else if (how !== 0) throw new Error("The face is packed in a way Facet doesn't know.");
  }
  await Promise.all(jobs);
  return files;
}

/** The same shape as parseFace() gives, as far as the rest of the app looks at it. */
export async function readZepp(buf) {
  const files = await unzip(buf), text = (n) => { const b = files.get(n); return b ? new TextDecoder().decode(b).replace(/^\uFEFF/, "") : null; };
  let app; try { app = JSON.parse(text("app.json")); } catch { throw new Error("This zip isn't a watch face."); }
  const a = app.app || {}, m = (app.module && app.module.watchface) || {}, path = (m.path || "watchface/index").replace(/\.js$/, "");
  if (a.appType && a.appType !== "watchface") throw new Error("This is an app for the band, not a watch face.");
  const main = text(path + ".js"), warnings = [], assets = [...files.keys()].filter((k) => k.startsWith("assets/"));
  if (main === null) warnings.push(files.has(path + ".bin") ? "The script of this face is compiled for the band, so Facet can only show its picture. It still works on a real band." : "The face has no script.");
  const icon = files.get("assets/" + (a.icon || "preview.png")); let pic = null;
  if (icon) try {
    if (pictureInfo(icon).kind !== "png") pic = decodeTga(icon);
    else { const i = await createImageBitmap(new Blob([icon])), c = document.createElement("canvas"); c.width = i.width; c.height = i.height; const g = c.getContext("2d"); g.drawImage(i, 0, 0); pic = { w: c.width, h: c.height, rgba: g.getImageData(0, 0, c.width, c.height).data }; }
  } catch { warnings.push("The preview picture can't be read."); }
  return { zepp: true, id: String(a.appId || ""), title: String(a.appName || "Band 7 face"), size: buf.byteLength, files, main: null, script: main, appScript: text("app.js"), scriptName: path + ".js",
    device: { name: "Smart Band 7", w: 192, h: 490, r: 96, exact: true }, hasAod: /ON(LY|AL)_AOD|screen_type\.AOD|show_level\.ALL/.test(main || ""), slots: new Map(), actions: new Map(), names: new Map(), images: new Map(assets.map((k) => [k, 1])), lists: new Map(),
    screens: [], warnings, preview: () => pic };
}
