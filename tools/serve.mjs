// Dev server: node tools/serve.mjs <faces folder> [port]. Serves the app's web part, /faces/ and the test pages.
import http from "node:http"; import fs from "node:fs"; import path from "node:path";
const root = path.resolve(import.meta.dirname, "../app/src/main/assets/web"), test = path.resolve(import.meta.dirname, "../test"), faces = path.resolve(process.argv[2] || "."), port = +(process.argv[3] || 8790);
const T = { ".html": "text/html", ".js": "text/javascript", ".wasm": "application/wasm", ".lua": "text/plain", ".png": "image/png" };
const walk = (d, b = "") => fs.readdirSync(d, { withFileTypes: true }).flatMap((e) => e.isDirectory() ? walk(path.join(d, e.name), b + e.name + "/") : /\.(face|bin|zip)$/.test(e.name) ? [b + e.name] : []);
http.createServer((q, r) => {
  const u = new URL(q.url, "http://x"), p = decodeURIComponent(u.pathname);
  if (p === "/list") { r.setHeader("content-type", "application/json"); const d = path.join(faces, u.search.slice(1) || "."); return r.end(JSON.stringify((u.search.slice(1) === "." || !u.search ? fs.readdirSync(d).filter((f) => /\.(face|bin|zip)$/.test(f)) : walk(d, u.search.slice(1) + "/")))); }
  let f = p.startsWith("/faces/") ? path.join(faces, p.slice(7)) : p.startsWith("/maker/a/") ? path.join(faces, "mk", p.slice(9)) : p.startsWith("/test/") ? path.join(test, p.slice(6)) : path.join(root, p === "/" ? "index.html" : p);
  if (p === "/engine.html") f = path.join(test, "engine.html");
  if (![root, test, faces].some((b) => f.startsWith(b)) || !fs.existsSync(f) || fs.statSync(f).isDirectory()) { r.statusCode = 404; return r.end("not found"); }
  r.setHeader("content-type", T[path.extname(f)] || "application/octet-stream"); r.setHeader("cache-control", "no-store"); fs.createReadStream(f).pipe(r);
}).listen(port, "127.0.0.1", () => console.log("http://127.0.0.1:" + port));
