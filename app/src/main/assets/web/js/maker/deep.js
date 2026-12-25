// Depth: parts at different distances slide against each other when the wrist tilts. The band's own
// widgets can't read the motion sensor, so a design with depth becomes a script face: the same parts
// as pictures (.rle) and a small Lua player that moves them. Its always-on screen stays native.
import { Bytes } from "./pack.js";
import { indexed, closest } from "./light.js";

export const DEEP = { power: 14, swing: true };                           // how far the furthest part slides (px); a little swing on waking
export const UPDOWN = 0.6;                                               // up and down less than sideways: the screen is narrow, not short
/** Whether a design needs the script player. */
export const isDeep = (P) => P.wake.some((e) => !e.hidden && e.type !== "tap" && (e.deep || e.solid || e.cast));
/** Where a part of distance dz (-1 far .. 1 near) goes at this tilt (-1..1 each): what is behind moves with the tilt, what is in front against it. */
export const slide = (dz, tilt, power) => (dz && tilt ? [Math.round(-dz * power * tilt[0]), Math.round(-dz * power * UPDOWN * tilt[1])] : [0, 0]);
/** The swing on waking, t 0..1: starts and ends at rest, so it meets the always-on screen without a jump. */
export const swing = (t) => (t <= 0 || t >= 1 ? [0, 0] : [0.95 * Math.sin(2 * Math.PI * t) * (1 - t) ** 1.5, 0.5 * Math.sin(Math.PI * t) * (1 - t)]);

const cv = (w, h) => { const c = document.createElement("canvas"); c.width = Math.max(1, w); c.height = Math.max(1, h); return c; }, at = (c) => c.getContext("2d", { willReadFrequently: true });
const made = new WeakMap();
function once(c, key, make) { let m = made.get(c); if (!m) made.set(c, (m = new Map())); if (!m.has(key)) m.set(key, make()); return m.get(key); }
/** The side of a thick part: its own picture in one colour, or its own colours k (0..1) darker. */
const side = (c, color, k) => once(c, `s${color}${k}`, () => { const o = cv(c.width, c.height), g = at(o); g.drawImage(c, 0, 0); g.globalCompositeOperation = "source-atop"; if (color) { g.fillStyle = color; g.fillRect(0, 0, o.width, o.height); } g.fillStyle = `rgba(0,0,0,${k})`; g.fillRect(0, 0, o.width, o.height); return o; });
/** A soft dark copy with p px more room on every side. */
const shade = (c, soft, op, p) => once(c, `c${soft}${op}${p}`, () => {
  const o = cv(c.width + 2 * p, c.height + 2 * p), g = at(o), away = o.width + 50;
  g.shadowColor = `rgba(0,0,0,${op})`; g.shadowBlur = soft * 2; g.shadowOffsetX = away; g.drawImage(c, p - away, p); return o;        // the shadow alone; canvas filters don't exist everywhere
});
function redraw(p, fn, pad = 0) {
  const q = { ...p };
  if (p.c) q.c = fn(p.c, pad); if (p.frames) { const m = new Map(); q.frames = p.frames.map((c) => m.get(c) || m.set(c, fn(c, pad)).get(c)); } if (p.unit) q.unit = fn(p.unit, 0);
  if (pad) { q.x -= pad; q.y -= pad; if (p.t === "num") { q.gap = (p.gap || 0) - 2 * pad; if (p.align === 0) q.x += 2 * pad; else if (p.align === 2) q.x += pad; } if (p.t === "hand") { q.px += pad; q.py += pad; } }
  return q;
}
/** The parts of an element with its shadow and its sides behind them, each with its distance (dz). */
export function deepen(e, parts, power) {
  const dz = Math.max(-1, Math.min(1, (e.deep || 0) / 100)), out = [], can = (p) => ["img", "num", "list", "hand"].includes(p.t);
  if (e.cast) { const op = Math.min(0.85, e.cast / 100), low = Math.max(2, Math.round(power * 0.45)); for (const p of parts) if (can(p)) { const pad = p.t === "num" && p.unit ? 0 : 10, q = redraw(p, (c, d) => shade(c, 5, op, d), pad); q.y += low; out.push({ ...q, dz: Math.max(-1.2, dz - 0.45) }); } }
  if (e.solid) { const heavy = parts.reduce((k, p) => k + (p.frames ? p.frames.length * p.frames[0].width * p.frames[0].height : p.c ? p.c.width * p.c.height : 0), 0), n = heavy > 3e5 ? 2 : 4, far = (e.solid / 100) * 0.9, down = (e.solid / 100) * 7; for (let k = n; k > 0; k--) for (const p of parts) if (can(p)) { const q = redraw(p, (c) => side(c, e.solidC || null, 0.3 + 0.14 * k)); q.y += Math.round((down * k) / n); out.push({ ...q, dz: dz - (far * k) / n }); } }
  for (const p of parts) out.push({ ...p, dz });
  return out;
}

/** One picture file of a script face: 256 colours at most, packed. */
function rle(f) { return new Bytes(f.z.length + 4).u32((10 | (f.w << 10) | (f.h << 21)) >>> 0).raw(f.z).done(); }

// what the native sources are called in scripts
const KEYS = { "0811": "H", "1011": "M", "1811": "S", "0911": "H%10", "0A11": "H//10", "1111": "M%10", "1211": "M//10", "1911": "S%10", "1A11": "S//10", "0813": "H//12",
  "0812": "dateYear", "0912": "dateYear%10", "0A12": "dateYear%100//10", "1012": "dateMonth", "1112": "dateMonth%10", "1212": "dateMonth//10", "1812": "dateDay", "1912": "dateDay%10", "1A12": "dateDay//10", "2012": "dateWeek%7",
  "0821": "healthStepCount", "1021": "healthStepProgress", "0822": "healthHeartRate", "0823": "healthCalorie", "1023": "healthCalorieProgress", "0824": "healthStandCount", "1024": "healthStandProgress", "0825": "healthOxygenSpO2",
  "0826": "healthStress", "0828": "healthSleepScore", "0841": "systemStatusBattery", "2031": "weatherCurrentTemperature", "3031": "weatherCurrentWeather", "2041": "systemStatusBluetooth", "3041": "systemStatusLock", "1841": "systemStatusSleep" };

/** The script and pictures of a face. parts: as finish() makes them, pictures as { w, h, rgba }, animations packed already. */
export function script(parts, { W, H, power, swing: sw }) {
  const files = new Map(), seen = new Map(), need = new Set(), lost = new Set(), lua = [];
  const add = (f) => { const n = `p${files.size + 1}`; files.set(`${n}.rle`, rle(f)); return n; };
  const pics = (l) => {
    if (l[0].z) return l.map(add);
    const key = (im) => im.sig || (im.sig = (() => { let h = 2166136261, h2 = 5381; const p = im.rgba; for (let i = 0; i < p.length; i++) { h = Math.imul(h ^ p[i], 16777619); h2 = (Math.imul(h2, 33) + p[i]) | 0; } return `${im.w}x${im.h}:${h >>> 0}:${h2 >>> 0}`; })());
    return l.map((im) => { const k = key(im); if (!seen.has(k)) seen.set(k, add((indexed([im]) || closest([im]))[0])); return seen.get(k); });
  };
  const src = (s) => { const k = KEYS[s]; if (!k) { lost.add(s); return '"H"'; } const m = /^(\w+)/.exec(k)[1]; if (m.length > 1) need.add(m); return `function(D) return ${k.replace(/^\w+/, `(D.${m} or 0)`)} end`; };
  const q = (l) => `{${l.map((n) => `"${n}"`).join(",")}}`, z = (p) => Math.round((p.dz || 0) * 1000) / 1000, pos = (p) => `x=${Math.round(p.x)},y=${Math.round(p.y)},z=${z(p)}`;
  const put = (p) => {
    switch (p.t) {
      case "img": lua.push(`{k="img",${pos(p)},f="${pics([p.im])[0]}"}`); break;
      case "anim": lua.push(`{k="anim",${pos(p)},ms=${p.ms},rep=${p.repeat || 0},f=${q(pics(p.frames))}}`); break;
      case "num": lua.push(`{k="num",${pos(p)},v=${src(p.src)},n=${p.digits},al=${p.align},pad=${!!p.pad},w=${p.frames[0].w},gap=${Math.round(p.gap || 0)},f=${q(pics(p.frames))}${p.unit ? `,u="${pics([p.unit])[0]}",uw=${p.unit.w}` : ""}}`); break;
      case "list": lua.push(`{k="list",${pos(p)},v=${src(p.src)},at={${p.values.join(",")}},f=${q(pics(p.frames))}}`); break;
      case "hand": lua.push(`{k="hand",${pos(p)},s="${{ "0811": "H", "1011": "M", "1811": "S" }[p.src] || "M"}",ms=${p.ms},lo=${p.min || 0},hi=${p.max},a0=${p.from || 0},a1=${p.to},px=${Math.round(p.px)},py=${Math.round(p.py)},f="${pics([p.im])[0]}"}`); break;
      case "slot": for (const c of p.options[0].parts) put({ ...c, x: p.x + c.x, y: p.y + c.y, dz: p.dz }); break;
      default: throw new Error("Unknown part " + p.t);
    }
  };
  parts.forEach(put);
  const head = `-- Made with Facet: parts at different distances slide when the wrist tilts.\nlocal F = {W=${W},H=${H},power=${power},updown=${UPDOWN},swing=${!!sw},need=${q([...need])},parts={\n${lua.join(",\n")}\n}}\n`;
  files.set("main.lua", new TextEncoder().encode(head + PLAYER));
  return { files, lost: [...lost] };
}
const PLAYER = String.raw`
local lvgl = require("lvgl")
local dataman = require("dataman")
local okTopic, topic = pcall(require, "topic")
local floor, sin, pi, exp = math.floor, math.sin, math.pi, math.exp
local function round(v) return floor(v + 0.5) end
local function file(n) return SCRIPT_PATH .. n .. ".rle" end

local root = lvgl.Object(nil, { x = 0, y = 0, w = F.W, h = F.H, bg_color = "#000000", bg_opa = lvgl.OPA(100), border_width = 0, pad_all = 0, radius = 0 })
root:clear_flag(lvgl.FLAG.SCROLLABLE)
root:add_flag(lvgl.FLAG.EVENT_BUBBLE)

-- a picture that remembers its state, so nothing is drawn again without need
local function pic(name, x, y)
    local s = { o = lvgl.Image(root, { x = x, y = y, src = file(name) }), n = name, x = x, y = y, on = true }
    function s.src(v) if v ~= s.n then s.n = v; s.o:set { src = file(v) } end end
    function s.at(a, b) if a ~= s.x or b ~= s.y then s.x, s.y = a, b; s.o:set { x = a, y = b } end end
    function s.show(on) if on ~= s.on then s.on = on; if on then s.o:clear_flag(lvgl.FLAG.HIDDEN) else s.o:add_flag(lvgl.FLAG.HIDDEN) end end end
    return s
end

local D = { H = 0, M = 0, S = 0 }
local tx, ty, vx, vy = 0, 0, 0, 0             -- tilt and the swing on waking, each -1..1
local clock, tick = 0, 0                      -- ms since the screen came on; ms since the second changed
local anims, hands = {}, {}

for _, p in ipairs(F.parts) do
    p.dx, p.dy = 0, 0
    if p.k == "num" then
        p.o = {}
        for i = 1, p.n + 1 do p.o[i] = pic(p.f[1], p.x, p.y); p.o[i].show(false) end
        if p.u then p.uo = pic(p.u, p.x, p.y) end
        p.count = 0
    elseif p.k == "img" then p.o = pic(p.f, p.x, p.y)
    else p.o = pic(type(p.f) == "table" and p.f[1] or p.f, p.x, p.y) end
    if p.k == "hand" then p.o.o:set { pivot = { x = p.px, y = p.py } }; hands[#hands + 1] = p end
    if p.k == "anim" then anims[#anims + 1] = p end
end

local function put(p)
    if p.k == "num" then
        local step = p.w + p.gap
        for i = 1, p.count do p.o[i].at(p.sx + (i - 1) * step + p.dx, p.y + p.dy) end
        if p.uo then p.uo.at(p.sx + p.count * step - p.gap + p.dx, p.y + p.dy) end
    else p.o.at(p.x + p.dx, p.y + p.dy) end
end
local function place()
    local a, b = tx + vx, ty + vy
    if a > 1 then a = 1 elseif a < -1 then a = -1 end
    if b > 1 then b = 1 elseif b < -1 then b = -1 end
    for _, p in ipairs(F.parts) do
        if p.z ~= 0 then
            local x, y = round(-p.z * F.power * a), round(-p.z * F.power * F.updown * b)
            if x ~= p.dx or y ~= p.dy then p.dx, p.dy = x, y; put(p) end
        end
    end
end

local function number(p)
    local v = p.v(D)
    if v == p.was then return end
    p.was = v
    local s = tostring(math.abs(v))
    if #s > p.n then s = s:sub(-p.n) end
    if p.pad then s = ("0"):rep(p.n - #s) .. s end
    local d = {}
    if v < 0 and #p.f > 10 then d[1] = 11 end
    for i = 1, #s do d[#d + 1] = s:byte(i) - 47 end
    p.count = #d
    local tw = #d * (p.w + p.gap) - p.gap + (p.uw or 0)
    p.sx = round(p.al == 1 and p.x or p.al == 0 and p.x - tw or p.x - tw / 2)
    for i, o in ipairs(p.o) do
        if d[i] then o.src(p.f[math.min(d[i], #p.f)]) end
        o.show(d[i] ~= nil)
    end
    put(p)
end
local function list(p)
    local v, i = p.v(D), 1
    for k = 1, #p.at do if p.at[k] <= v then i = k end end
    p.o.src(p.f[math.min(i, #p.f)])
end
local function turn(p)
    local s = D.S + (p.ms < 1000 and math.min(tick, 999) / 1000 or 0)
    local v = p.s == "S" and s or p.s == "M" and D.M + s / 60 or nil
    if not v then v = D.H + D.M / 60 + s / 3600; if p.hi - p.lo <= 12 then v = v % 12 end end
    local a = round(p.a0 + (v - p.lo) / (p.hi - p.lo) * (p.a1 - p.a0)) % 3600
    if a ~= p.a then p.a = a; p.o.o:set { angle = a } end
end
local function refresh()
    for _, p in ipairs(F.parts) do if p.k == "num" then number(p) elseif p.k == "list" then list(p) elseif p.k == "hand" then turn(p) end end
end

-- ---------------------------------------------------------------- data
local screenOn, dirty = true, true
local function watch(key, name)
    pcall(dataman.subscribe, key, root, function(_, value)
        if type(value) ~= "number" then return end
        local v = value // 256
        if D[name] ~= v then
            D[name] = v
            if name == "S" then tick = 0 end
            dirty = true
        end
    end)
end
watch("timeHour", "H"); watch("timeMinute", "M"); watch("timeSecond", "S")
for _, k in ipairs(F.need) do watch(k, k) end

-- ---------------------------------------------------------------- tilt
-- "rest" follows slowly how the wrist is held, so the parts settle again and only movement counts
local gx, gy, rx, ry = 0, 0, nil, nil
local function onAccel(a, _, c)
    local v = type(a) == "table" and a or c
    if type(v) ~= "table" then return end
    v = v[1] or v
    local x, y, z = tonumber(v.x), tonumber(v.y), tonumber(v.z)
    if not (x and y and z) then return end
    local g = math.sqrt(x * x + y * y + z * z)
    if g < 0.001 then return end
    gx, gy = x / g, y / g
    if not rx then rx, ry = gx, gy end
end
local sub = nil
local function listen(on)
    if on and not sub and okTopic then
        rx = nil
        local ok, s = pcall(topic.subscribe, "sensor_accel", 0, onAccel)
        if ok and s then sub = s; pcall(function() s:frequency(50) end) end
    elseif not on and sub then
        pcall(function() sub:unsubscribe() end)
        sub = nil
    end
end

local LOOP, SWING, last = 1000, 1300, 0
local waking = false
local loop = root:Anim {
    run = false, start_value = 0, end_value = LOOP, duration = LOOP, repeat_count = lvgl.ANIM_REPEAT_INFINITE, path = "linear",
    exec_cb = function(_, v)
        local dt = v - last
        if dt < 0 then dt = dt + LOOP end
        if dt <= 0 then dt = 1 end
        last, clock, tick = v, clock + dt, tick + dt
        if dirty then dirty = false; refresh() else for _, p in ipairs(hands) do if p.ms < 1000 then turn(p) end end end
        for _, p in ipairs(anims) do
            local n, k = clock // p.ms, #p.f
            p.o.src(p.f[(p.rep > 0 and n >= k * p.rep) and k or n % k + 1])
        end
        if rx then
            local kr, kt = 1 - exp(-dt / 2600), 1 - exp(-dt / 80)
            rx, ry = rx + (gx - rx) * kr, ry + (gy - ry) * kr
            local wx, wy = 1.9 * (gx - rx), -1.9 * (gy - ry)
            if wx > 1 then wx = 1 elseif wx < -1 then wx = -1 end
            if wy > 1 then wy = 1 elseif wy < -1 then wy = -1 end
            tx, ty = tx + (wx - tx) * kt, ty + (wy - ty) * kt
        end
        if waking then
            local t = clock / SWING
            if t >= 1 then vx, vy, waking = 0, 0, false
            else vx, vy = 0.95 * sin(2 * pi * t) * (1 - t) ^ 1.5, 0.5 * sin(pi * t) * (1 - t) end
        end
        place()
    end,
}
local function run(on)
    last, clock = 0, 0
    if on then loop:set { start_value = 0, end_value = LOOP, duration = LOOP, path = "linear", run = true }
    else pcall(function() loop:stop() end) end
    listen(on)
end

function ScreenStateChangedCB(previous, current, reason)
    if current ~= "ON" then
        if screenOn then screenOn = false; run(false) end
    elseif not screenOn or previous ~= "ON" then
        screenOn, waking = true, F.swing
        tx, ty, vx, vy = 0, 0, 0, 0
        refresh(); place()
        run(true)
    end
end

refresh()
run(true)
`;

// ---------------------------------------------------------------- the container
// Layout after facebin.py of AIR-pixel/miband11-watchface-maker (MIT, (c) 2026 air), which is known to
// run on a Smart Band 11 together with an always-on screen of unpacked pictures.
const REF = (kind, n) => ((kind << 24) | n) >>> 0;
function bgra(im) { const s = im.rgba, d = new Uint8Array(s.length); for (let i = 0; i < d.length; i += 4) { d[i] = s[i + 2]; d[i + 1] = s[i + 1]; d[i + 2] = s[i]; d[i + 3] = s[i + 3]; } return d; }
/** The always-on parts as records with unpacked pictures: packed ones stay black behind a script. */
export function nightRecords(parts) {
  const images = [], lists = [], widgets = [], anchors = [], seen = new Map();
  const sig = (im) => im.sig || (im.sig = `${im.w}x${im.h}:${im.rgba.reduce((h, v) => (Math.imul(h, 31) + v) | 0, 7)}`), key = (l) => l.map(sig).join();
  const image = (im) => { const k = "i" + sig(im); if (!seen.has(k)) { const b = bgra(im); seen.set(k, REF(2, images.push(new Bytes(b.length + 12).u32(0).u16(im.w).u16(im.h).u32(b.length).raw(b).done()) - 1)); } return seen.get(k); };
  const list = (l) => { const k = "l" + key(l); if (!seen.has(k)) { const { w, h } = l[0], o = new Bytes(w * h * 4 * l.length + 12).u8(0).u8(l.length).u16(0).u16(w).u16(h).u32(w * h * 4 * l.length); for (const im of l) o.raw(bgra(im)); seen.set(k, REF(3, lists.push(o.done()) - 1)); } return seen.get(k); };
  const src = (s) => new Bytes(64).u8(parseInt(s.slice(0, 2), 16)).u8(parseInt(s.slice(2, 4), 16)), widget = (o) => REF(7, widgets.push(o.done()) - 1);
  const add = (p) => {
    let r = 0;
    if (p.t === "img") r = image(p.im);
    else if (p.t === "num") r = widget(src(p.src).u8(p.digits).u8(0x10 | (p.pad ? 4 : 0) | p.align).u32(0).u32(list(p.frames)).u8(0).u8(Math.max(-128, Math.min(127, Math.round(p.gap || 0))) & 255).u16(0).u32(p.unit ? image(p.unit) : 0));
    else if (p.t === "list") { const o = src(p.src).u8(0).u8(0x20).u32(0).u32(list(p.frames)).u32(0x200); for (const v of p.values) o.i32(v); r = widget(o); }
    else if (p.t === "hand") r = widget(src(p.src).u8(0).u8(0x30).u16(0).u16(p.ms).u32(image(p.im)).i32((p.min || 0) * 256).i32(p.max * 256).i16(p.px).i16(p.py).i16(p.from || 0).i16(p.to).u32(0));
    else if (p.t === "arc") r = widget(src(p.src).u8(0).u8(0x40).u32(0).u32(image(p.im)).u32(0).u32(0).i32(p.min * 256).i32(p.max * 256).i16(p.px).i16(p.py).i16(p.from).i16(p.sweep).u16(p.r).u16(p.w));
    else return;
    anchors.push(new Bytes(16).u32(r).i16(Math.round(p.x)).i16(Math.round(p.y)).u32(0).u32(0).done());
  };
  parts.forEach(add);
  return [...anchors.map((d, i) => ({ i, tag: 0, d })), ...images.map((d, i) => ({ i, tag: 0x200, d })), ...lists.map((d, i) => ({ i, tag: 0x300, d })), ...widgets.map((d, i) => ({ i, tag: 0x700, d }))];
}
/** files: Map name -> bytes (lua/main.lua and the pictures). recs: nightRecords() or []. preview: { w, h, rgba }. */
export function packScript({ id, title, files, recs = [], preview }) {
  const night = recs.length > 0, T = new TextEncoder(), list = [...files].map(([n, b]) => ["lua/" + n, b]).sort((a, b) => (a[0] < b[0] ? -1 : 1)), n = list.length, al = (x) => (x + 3) & ~3;
  const idx = night ? 360 : 272, d0 = idx + n * 16, dn = recs.length + 1; let at = d0 + dn * 16;
  const rows = list.map(([name, b]) => { const nb = T.encode(name), off = at, size = 20 + nb.length + b.length; at = al(at + size); return { nb, b, off, size }; });
  const order = [0, 0x700, 0x200, 0x300].flatMap((t) => recs.map((r, k) => [r, k]).filter(([r]) => r.tag === t)), off = new Map(); for (const [r, k] of order) { off.set(k, at); at += r.d.length; }
  const end = at, sentinel = d0 + (dn - 1) * 16, first = (t) => { const k = recs.findIndex((r) => r.tag === t); return k < 0 ? -1 : d0 + k * 16; }, cnt = (t) => recs.filter((r) => r.tag === t).length;
  const other = recs.findIndex((r) => r.tag !== 0); let A = first(0x200), B = first(0x300), D = first(0x700); if (A < 0) A = other < 0 ? sentinel : d0 + other * 16; if (B < 0) B = sentinel; if (D < 0) D = sentinel;
  const pv = bgra(preview), o = new Bytes(end + pv.length + 16), fixed = (s, len) => { let b = T.encode(s); while (b.length > len) { s = s.slice(0, -1); b = T.encode(s); } o.raw(b).zero(len - b.length); };
  o.u32(0x1234a55a).u8(0).u8(10).zero(10).u32(0x800).zero(8).u16(night ? 2 : 1).u16(night ? 4 : 0).u32(end).u32(0); fixed(String(id), 10); o.zero(14).zero(40); fixed(title, 16); o.zero(52);
  for (const v of [end, 1, idx - 16, 0, idx, 0, idx, 0, idx, 0, idx, n, idx, 0, d0, 0, d0, 0, d0, 0, d0, 0]) o.u32(v);
  if (night) for (const v of [0xffffffff, cnt(0), d0, 0, A, cnt(0x200), A, cnt(0x300), B, 0, D, 0, D, 0, D, cnt(0x700), D, 0, sentinel, 0, sentinel, 0, 0, sentinel, 16]) o.u32(v); else o.u32(0).u32(d0).u32(16);
  rows.forEach((r, i) => o.u16(i).u16(0x500).u32(0).u32(r.off).u32(r.size));
  recs.forEach((r, k) => o.u16(r.i).u16(r.tag).u32(0).u32(off.get(k)).u32(r.d.length));
  o.u16(list.findIndex(([x]) => x === "lua/main.lua")).u16(0x500).u32(0).u32(0).u32(0);
  for (const r of rows) { if (o.n !== r.off) throw new Error("layout"); o.u8(r.b.length & 255).u8((r.b.length >> 8) & 255).u8((r.b.length >> 16) & 255).u8(r.nb.length).zero(16).raw(r.nb).raw(r.b).zero(al(o.n) - o.n); }
  for (const [r] of order) o.raw(r.d);
  return o.u32(0).u16(preview.w).u16(preview.h).u32(pv.length).raw(pv).done();
}
