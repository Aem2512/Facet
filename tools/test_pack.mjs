// node tools/test_pack.mjs <native face>... : takes real faces apart into raw records, writes them
// again with js/maker/pack.js and compares every byte. Also checks the picture compression.
import fs from "node:fs";
import { layout, rle4 } from "../app/src/main/assets/web/js/maker/pack.js";
import { unrle } from "../app/src/main/assets/web/js/face.js";
let bad = 0;
for (let k = 0; k < 400; k++) {
  const n = 1 + Math.floor(Math.random() * 900), a = new Uint32Array(n), few = 1 + Math.floor(Math.random() * 40);
  for (let i = 0; i < n; i++) a[i] = Math.random() < 0.7 && i ? a[i - 1] : Math.floor(Math.random() * few) * 0x01010101;
  const b = new Uint8Array(a.buffer), z = rle4(b), r = unrle(z, b.length, 4);
  if (Buffer.compare(Buffer.from(b), Buffer.from(r))) { bad++; console.log("rle differs", n); break; }
}
for (const p of process.argv.slice(2)) {
  const b = fs.readFileSync(p), v = new DataView(b.buffer, b.byteOffset, b.length), u = (o) => v.getUint32(o, true), u8 = new Uint8Array(b.buffer, b.byteOffset, b.length);
  const str = (o, n) => { let e = o; while (e < o + n && u8[e]) e++; return Buffer.from(u8.slice(o, e)).toString("utf8"); };
  if (v.getUint16(0x16, true) !== 1) { console.log("skipped (older container)", p); continue; }
  const cuts = [], screens = []; let o = 0xa8;
  for (let s = 0; s < v.getUint16(0x1c, true); s++, o += 160) {
    const tables = Array.from({ length: 10 }, (_, t) => Array.from({ length: u(o + 8 + 8 * t) }, (_, r) => { const q = u(o + 12 + 8 * t) + 16 * r, x = { id: u(q), at: u(q + 8), d: u8.slice(u(q + 8), u(q + 8) + u(q + 12)) }; cuts.push(x); return x; }));
    screens.push({ bg: u(o), name: str(o + 88, 60), tables });
  }
  const pv = u(0x20), end = Math.min(...cuts.map((c) => c.at).filter((a) => a > pv));
  const tail = cuts.filter((c) => c.id >>> 24 >= 4 && c.id >>> 24 !== 6).sort((a, c) => a.at - c.at);
  const out = layout({ id: str(0x28, 20), title: str(0x68, 60), screens, preview: u8.slice(pv, end), tail });
  let i = 0; while (i < out.length && out[i] === u8[i]) i++;
  const same = out.length === u8.length && i === out.length;
  if (!same) bad++;
  console.log(same ? "IDENTICAL" : `DIFFERS at 0x${i.toString(16)} (${out.length} / ${u8.length})`, p.split(/[\\/]/).pop(), out.length, "bytes");
}
console.log("problems:", bad); process.exit(bad ? 1 : 0);
