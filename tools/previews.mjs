// node tools/previews.mjs <out folder> <face>... : writes each face's own preview as raw RGBA (for build_store.py)
import fs from "node:fs";
import path from "node:path";
import { parseFace } from "../app/src/main/assets/web/js/face.js";
const [out, ...faces] = process.argv.slice(2);
fs.mkdirSync(out, { recursive: true });
for (const p of faces) {
  const pv = parseFace(fs.readFileSync(p)).preview();
  fs.writeFileSync(path.join(out, `${path.basename(p).replace(/\.\w+$/, "")}.${pv.w}x${pv.h}.rgba`), Buffer.from(pv.rgba));
}
