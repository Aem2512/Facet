// node tools/test_light.mjs : animations made light must still show the same pictures
import { lighten, rle1, thin, indexed } from "../app/src/main/assets/web/js/maker/light.js";
import { packFace } from "../app/src/main/assets/web/js/maker/pack.js";
import { parseFace, unrle } from "../app/src/main/assets/web/js/face.js";
let bad = 0; const ok = (c, m) => { if (!c) { bad++; console.log("FAIL", m); } };
let seed = 7; const rnd = () => ((seed = (Math.imul(seed, 1103515245) + 12345) >>> 0) / 2 ** 32);
for (let k = 0; k < 4000; k++) { const n = 1 + Math.floor(rnd() * 700), v = 1 + Math.floor(rnd() * 5), a = Uint8Array.from({ length: n }, () => (rnd() < 0.7 ? 0 : Math.floor(rnd() * v))), b = unrle(rle1(a), n, 1); ok(b.every((x, i) => x === a[i]), "rle1 " + n); }
{ // few colours stay exactly as they are; too many are refused
  const fr = Array.from({ length: 5 }, (_, f) => { const rgba = new Uint8Array(60 * 41 * 4); for (let p = 0; p < rgba.length; p += 4) { const v = Math.floor(rnd() * 40); if (v > 9) { rgba[p] = v * 6; rgba[p + 1] = 9; rgba[p + 2] = f * 20; rgba[p + 3] = v * 5; } } return { w: 60, h: 41, rgba }; }), z = indexed(fr); z.key = "t";
  const f = parseFace(packFace({ id: "1", title: "t", preview: { w: 2, h: 2, rgba: new Uint8Array(16) }, screens: [[{ t: "list", src: "0841", values: [0, 1, 2, 3, 4], frames: z, x: 0, y: 0 }]] })), L = [...f.lists.values()][0];
  ok(L.n === 5 && fr.every((k, i) => { const g = L.frames[i](); return k.rgba.every((v, j) => g[j] === v); }), "indexed is exact"); const g = { w: 300, h: 1, rgba: Uint8Array.from({ length: 1200 }, (_, i) => (i % 4 === 3 ? 255 : i % 4 ? i >> 4 : i >> 2)) }; ok(indexed([g])[0].z.length < 1300, "more colours"); ok(indexed([{ w: 200, h: 200, rgba: Uint8Array.from({ length: 160000 }, (_, i) => (i % 4 === 3 ? 255 : Math.floor(rnd() * 256))) }]) === null, "too many colours");
}
const S = (v) => Math.max(0, Math.min(255, v | 0));
// kinds of animation (film has every colour there is, the hardest case for 256): a small moving ball on a photo-like ground, a film where all moves, noise, see-through, scenes that change
const kinds = {
  ball: (x, y, t) => { const d = Math.hypot(x - 106 - 60 * Math.cos(t * 6.283), y - 260 - 60 * Math.sin(t * 6.283)); return d < 22 ? [255, 140, 40, 255] : [40 + 50 * Math.sin(x / 17) + y / 8, 60 + 40 * Math.cos(y / 23), 90 + x / 4, 255]; },
  film: (x, y, t) => [128 + 120 * Math.sin(x / 40 + t * 6.283), 128 + 120 * Math.sin(y / 60 - t * 6.283), 128 + 120 * Math.cos((x + y) / 70 + t * 12.566), 255],
  noise: (x, y, t) => { const v = 40 + 170 * Math.abs(Math.sin((x * 12.9898 + y * 78.233 + Math.round(t * 50) * 3.7) * 43.5453)); return [v, v * 0.8, 255 - v, 255]; },
  clear: (x, y, t) => { const d = Math.hypot(x - 106, y - 200 - 40 * Math.sin(t * 6.283)); return [90, 220, 120, S((50 - d) * 40)]; },
  scenes: (x, y, t) => { const s = Math.floor(t * 4); return [S(x * [1, 0.1, 0.8, 0.3][s] + 20), S((y / 2) * [0.2, 1, 0.5, 0.1][s]), S((x + y) * [0.1, 0.2, 0.05, 0.35][s]), 255]; },
  still: (x, y) => [x, y / 3, 80, 255],
};
const W = 212, H = 520, R = 106;
for (const [name, fn] of Object.entries(kinds)) for (const [w, h, N, ms] of [[212, 520, 48, 40], [120, 121, 30, 66], [260, 560, 20, 50]]) {
  const all = Array.from({ length: N }, (_, f) => { const rgba = new Uint8ClampedArray(w * h * 4); for (let y = 0, p = 0; y < h; y++) for (let x = 0; x < w; x++, p += 4) { const c = fn((x * 212) / w, (y * 520) / h, f / N); rgba[p] = c[0]; rgba[p + 1] = c[1]; rgba[p + 2] = c[2]; rgba[p + 3] = c[3]; } return { w, h, rgba }; });
  const k = thin(N, ms, Math.min(w, W) * Math.min(h, H)), frames = k.at.map((i) => all[i]), at = [Math.round((W - w) / 2), Math.round((H - h) / 2)], t0 = performance.now();
  const r = await lighten({ frames, ms: k.ms, x: at[0], y: at[1] }, { W, H, R }), took = Math.round(performance.now() - t0), parts = [];
  if (r.still) parts.push({ t: "img", im: r.still, x: r.still.x, y: r.still.y });
  if (r.frames.length) parts.push({ t: "anim", frames: r.frames, ms: r.ms, x: r.x, y: r.y });
  const f = parseFace(packFace({ id: "1", title: "t", preview: { w: W, h: H, rgba: new Uint8Array(W * H * 4) }, screens: [parts] })); ok(!f.warnings.length && f.screens[0].elements.length === parts.length, name + " parse");
  const els = f.screens[0].elements, pic = els.find((e) => e.kind === 2), an = els.find((e) => e.kind === 4), A = an && f.anims.get(an.ref), L = A && f.lists.get(A.list), sp = pic && f.images.get(pic.ref), spx = sp && sp.get();
  // what the band shows against what was wanted, on black
  let sum = 0, cnt = 0, top = 0; const M = L ? L.n : 1;
  for (let i = 0; i < M; i++) {
    const src = frames[Math.floor((i * frames.length) / M)], fr = L && L.frames[i](); if (L) ok(fr.length === L.w * L.h * 4, "size");
    for (let y = 0; y < h; y += 3) for (let x = 0; x < w; x += 3) {
      const X = x + at[0], Y = y + at[1], cx = Math.min(Math.max(X + 0.5, R), W - R), cy = Math.min(Math.max(Y + 0.5, R), H - R); if (X < 0 || Y < 0 || X >= W || Y >= H || Math.hypot(X + 0.5 - cx, Y + 0.5 - cy) > R) continue;
      const c = [0, 0, 0], over = (d, o) => { const a = d[o + 3] / 255; for (let j = 0; j < 3; j++) c[j] = c[j] * (1 - a) + d[o + j] * a; };
      if (spx) { const u = X - pic.x, v = Y - pic.y; if (u >= 0 && v >= 0 && u < sp.w && v < sp.h) over(spx, (v * sp.w + u) * 4); }
      if (fr) { const u = X - an.x, v = Y - an.y; if (u >= 0 && v >= 0 && u < L.w && v < L.h) over(fr, (v * L.w + u) * 4); }
      const p = (y * w + x) * 4, a = src.rgba[p + 3] / 255; let e = 0; for (let j = 0; j < 3; j++) e = Math.max(e, Math.abs(c[j] - src.rgba[p + j] * a)); sum += e; cnt++; if (e > top) top = e;
    }
  }
  const old = frames.length * w * h * 4, limit = name === "film" ? 16 : 6; ok(sum / cnt < limit, `${name} looks different: ${(sum / cnt).toFixed(1)}`);
  console.log(`${name.padEnd(7)} ${w}x${h} | ${N}x${ms}ms -> ${r.frames.length}x${r.ms}ms ${L ? L.w + "x" + L.h : "still"}${r.still ? " + still" : ""} | ${Math.round(r.bytes / 1024)} KB (full colour ${Math.round(old / 1024)}) | ${Math.round((r.flow || 0) / 1024)} KB/s | off by ${(sum / cnt).toFixed(1)}, most ${Math.round(top)} | ${took} ms`);
}
console.log(bad ? bad + " problems" : "all good"); process.exit(bad ? 1 : 0);
