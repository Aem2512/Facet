// node tools/parse_all.mjs <face>... : parses faces and decodes every picture; prints problems
import fs from "node:fs";
import { parseFace, decodeLvgl, sniffSize } from "../app/src/main/assets/web/js/face.js";
let bad = 0;
for (const p of process.argv.slice(2)) {
  try {
    const f = parseFace(fs.readFileSync(p));
    let n = 0, odd = 0;
    for (const im of f.images.values()) { im.get(); n++; }
    for (const l of f.lists.values()) { l.frames[0]?.(); l.frames.at(-1)?.(); n++; }
    for (const [k, b] of f.files) if (!/\.(lua|json|txt|ttf|woff|bin)$/i.test(k)) { if (!sniffSize(b) && !decodeLvgl(b)) { odd++; if (odd < 3) console.log("   ? ", k, b.length, Buffer.from(b.subarray(0, 12)).toString("hex")); } }
    const pv = f.preview && f.preview();
    if (f.warnings.length || odd || !pv || (!f.main && !f.screens[0].elements.length)) bad++;
    if (process.argv.length < 30 || f.warnings.length || odd) console.log(p.split(/[\\/]/).pop(), "|", f.title, "|", f.id, "|", f.device.name, "| scr", f.screens.map((s) => s.elements.length).join("+"), f.main ? "lua " + f.main : "native", "files", f.files.size, "pics", n, "slots", f.slots.size, f.warnings.slice(0, 3));
  } catch (e) { bad++; console.log("FAIL", p, e.message); }
}
console.log("done, problems:", bad);
