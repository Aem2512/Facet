// The script container, byte for byte: takes a face made by facebin.py apart and builds it again. node tools/test_script.mjs face.bin…
import fs from "node:fs";
import { packScript } from "../app/src/main/assets/web/js/maker/deep.js";
let bad = 0;
for (const file of process.argv.slice(2)) {
  const b = new Uint8Array(fs.readFileSync(file)), v = new DataView(b.buffer), u = (o) => v.getUint32(o, true), T = new TextDecoder(), str = (o, n) => T.decode(b.subarray(o, o + n)).replace(/\0.*$/, "");
  const n = u(216), night = v.getUint16(28, true) === 2, idx = night ? 360 : 272, files = new Map(), recs = [];
  for (let i = 0; i < n; i++) { const o = u(idx + i * 16 + 8), size = u(idx + i * 16 + 12), l = b[o + 3]; files.set(T.decode(b.subarray(o + 20, o + 20 + l)).replace(/^lua\//, ""), b.subarray(o + 20 + l, o + size)); }
  for (let p = idx + n * 16; v.getUint16(p + 2, true) !== 0x500; p += 16) recs.push({ i: v.getUint16(p, true), tag: v.getUint16(p + 2, true), d: b.subarray(u(p + 8), u(p + 8) + u(p + 12)) });
  const e = u(32), w = v.getUint16(e + 4, true), h = v.getUint16(e + 6, true), px = b.slice(e + 12); for (let i = 0; i < px.length; i += 4) [px[i], px[i + 2]] = [px[i + 2], px[i]];
  const r = packScript({ id: str(40, 10), title: str(104, 16), files, recs, preview: { w, h, rgba: px } }); let at = r.length === b.length ? r.findIndex((x, i) => x !== b[i]) : -2;
  console.log(at === -1 ? "IDENTICAL" : `DIFFERENT at ${at} (${r.length} / ${b.length})`, file, n, "files", recs.length, "records"); if (at !== -1) bad++;
}
process.exit(bad ? 1 : 0);
