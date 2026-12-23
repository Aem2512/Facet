-- Facet: the band's Lua world (lvgl, dataman, activity, topic, vibrator, io, os) for watch
-- faces. Based on lvgl_shim.lua from hassan-xsf/band-face-viewer (MIT, (c) Hassan Shakil),
-- reworked: numeric flags, dirty tracking with a draw list, scrolling, gestures, gradients,
-- flex rows/columns, animengine, sensors, and the vendor widgets (AnalogTime, Pointer,
-- ImageBar, CurvedLabel). Anything unknown is reported once instead of crashing.
local host = {}
for _, n in ipairs { "log", "measure", "imgw", "imgh", "hasimg", "data", "load", "store", "now", "longpress", "vibrate", "file", "topic", "finish" } do
  host[n] = _G["__h_" .. n]; _G["__h_" .. n] = nil
end
local floor, ceil, max, min, abs = math.floor, math.ceil, math.max, math.min, math.abs
local concat, tostring, type, ipairs, pairs = table.concat, tostring, type, ipairs, pairs
local SW, SH = __screen_w, __screen_h
local dirty = true
local roots, timers, anims, subs = {}, {}, {}, {}
local frame_no = 0

local warned = {}
local function warn(msg) if not warned[msg] then warned[msg] = true; host.log("warn", msg) end end
local errs = {}
local function report(err)
  err = tostring(err)
  errs[err] = (errs[err] or 0) + 1
  if errs[err] == 1 then host.log("error", err) end
end
local trace = debug.traceback
local function safe(fn, ...)
  local ok, err = xpcall(fn, trace, ...)
  if not ok then report(err) end
  return ok, err
end
print = function(...)
  local t = table.pack(...)
  for i = 1, t.n do t[i] = tostring(t[i]) end
  host.log("print", concat(t, "\t"))
end

-- ------------------------------------------------------------------ constants
local ALIGN = { DEFAULT = 0, TOP_LEFT = 1, TOP_MID = 2, TOP_RIGHT = 3, BOTTOM_LEFT = 4, BOTTOM_MID = 5,
  BOTTOM_RIGHT = 6, LEFT_MID = 7, RIGHT_MID = 8, CENTER = 9, OUT_TOP_LEFT = 10, OUT_TOP_MID = 11, OUT_TOP_RIGHT = 12,
  OUT_BOTTOM_LEFT = 13, OUT_BOTTOM_MID = 14, OUT_BOTTOM_RIGHT = 15, OUT_LEFT_TOP = 16, OUT_LEFT_MID = 17,
  OUT_LEFT_BOTTOM = 18, OUT_RIGHT_TOP = 19, OUT_RIGHT_MID = 20, OUT_RIGHT_BOTTOM = 21 }
local EV = { ALL = 0, PRESSED = 1, PRESSING = 2, PRESS_LOST = 3, SHORT_CLICKED = 4, LONG_PRESSED = 5,
  LONG_PRESSED_REPEAT = 6, CLICKED = 7, RELEASED = 8, SCROLL_BEGIN = 9, SCROLL_END = 11, SCROLL = 12, GESTURE = 13,
  KEY = 14, ROTARY = 15, FOCUSED = 16, DEFOCUSED = 17, LEAVE = 18, HIT_TEST = 19, VALUE_CHANGED = 30, INSERT = 31,
  REFRESH = 32, READY = 33, CANCEL = 34, DELETE = 36, CHILD_CHANGED = 37, CHILD_CREATED = 38, CHILD_DELETED = 39,
  SIZE_CHANGED = 44, STYLE_CHANGED = 45, LAYOUT_CHANGED = 46 }
local F = { HIDDEN = 1, CLICKABLE = 2, CLICK_FOCUSABLE = 4, CHECKABLE = 8, SCROLLABLE = 16, SCROLL_ELASTIC = 32,
  SCROLL_MOMENTUM = 64, SCROLL_ONE = 128, SCROLL_CHAIN_HOR = 256, SCROLL_CHAIN_VER = 512, SCROLL_CHAIN = 768,
  SCROLL_ON_FOCUS = 1024, SCROLL_WITH_ARROW = 2048, SNAPPABLE = 4096, PRESS_LOCK = 8192, EVENT_BUBBLE = 16384,
  GESTURE_BUBBLE = 32768, ADV_HITTEST = 65536, IGNORE_LAYOUT = 131072, FLOATING = 262144, SEND_DRAW_TASK_EVENTS = 524288,
  OVERFLOW_VISIBLE = 1048576, FLEX_IN_NEW_TRACK = 2097152, LAYOUT_1 = 8388608, LAYOUT_2 = 16777216,
  WIDGET_1 = 33554432, WIDGET_2 = 67108864, USER_1 = 134217728, USER_2 = 268435456, USER_3 = 536870912, USER_4 = 1073741824 }
local HIDDEN, CLICKABLE, SCROLLABLE, BUBBLE, OVERFLOW = F.HIDDEN, F.CLICKABLE, F.SCROLLABLE, F.EVENT_BUBBLE, F.OVERFLOW_VISIBLE
local function lenient(t, what) return setmetatable(t, { __index = function(_, k) warn("lvgl." .. what .. "." .. tostring(k) .. " is not known here"); return 0 end }) end

local function color(c)
  local t = type(c)
  if t == "number" then return floor(c) & 0xFFFFFF end
  if t == "string" then
    local s = c:gsub("^#", ""):gsub("^0[xX]", "")
    if #s == 3 then s = s:gsub(".", "%0%0") end
    return (tonumber(s, 16) or 0) & 0xFFFFFF
  end
  if t == "table" then return color(c.hex or c[1] or 0) end
  return 0
end
local function opa(v, d) if v == nil then return d end; return max(0, min(255, tonumber(v) or d)) end
local function resolve(v, parent)
  if type(v) == "number" then return v end
  if type(v) == "table" and v.pct then return parent * v.pct / 100 end
end

-- ------------------------------------------------------------------ objects
local M = {}
local O = { __name = "lv_obj" }
O.__index = function(_, k)
  local m = M[k]
  if m then return m end
  if type(k) == "string" and not k:find("^_") then
    warn("object:" .. k .. "() is not simulated")
    return function() end
  end
end
local alias = { width = "w", height = "h", size = "wh", opa = "opa", image_opa = "img_opa", image_recolor = "img_recolor",
  image_recolor_opa = "img_recolor_opa", rotation = "angle", rotate = "angle", scale = "zoom", transform_rotation = "angle",
  transform_scale = "zoom", transform_zoom = "zoom", transform_angle = "angle", bg_image_src = "bg_img_src", font = "text_font" }
local next_id = 0
local clocks = {}

local function new(kind, parent, props)
  if parent ~= nil and getmetatable(parent) ~= O then parent, props = nil, parent end
  next_id = next_id + 1
  local o = setmetatable({ id = next_id, kind = kind, p = { x = 0, y = 0 }, kids = {}, parent = parent or false,
    flags = (kind == "obj" and (CLICKABLE | SCROLLABLE) or 0), ev = {}, rect = false, dead = false, sx = 0, sy = 0, state = 0,
    lines = false, fx = 0, fy = 0, held = false, at = 0, paused = false }, O)   -- every field exists, so __index only sees methods
  local list = parent and parent.kids or roots
  list[#list + 1] = o
  if kind == "clock" then clocks[#clocks + 1] = o end
  dirty = true
  if props then o:set(props) end
  return o
end

function M:set(q)
  if type(q) ~= "table" then return self end
  local p = self.p
  for k, v in pairs(q) do
    k = alias[k] or k
    if k == "align" then
      if type(v) == "table" then p.align, p.x, p.y = v.type or 0, v.x_ofs or 0, v.y_ofs or 0; p.align_to = v.base
      else p.align = v end
    elseif k == "wh" then p.w, p.h = v, v
    elseif k == "src" then
      if v ~= p.src then
        p.src = v
        if type(v) == "string" and v ~= "" and not host.hasimg(v) then warn("picture not found in the face: " .. v) end
      end
    elseif k == "pad_hor" then p.pad_left, p.pad_right = v, v
    elseif k == "pad_ver" then p.pad_top, p.pad_bottom = v, v
    elseif k == "text" then p.text = tostring(v); self.lines = false
    else p[k] = v end
  end
  dirty = true
  return self
end
M.set_style = M.set
function M:add_style(s) if type(s) == "table" and s.props then self:set(s.props) end; return self end
function M:remove_style() return self end
function M:remove_style_all() self.p = { x = self.p.x, y = self.p.y, w = self.p.w, h = self.p.h, src = self.p.src, text = self.p.text }; dirty = true; return self end
function M:add_flag(f) self.flags = self.flags | floor(f or 0); dirty = true; return self end
function M:clear_flag(f) self.flags = self.flags & ~floor(f or 0); dirty = true; return self end
M.remove_flag = M.clear_flag
function M:has_flag(f) return self.flags & f == f end
function M:has_flag_any(f) return self.flags & f ~= 0 end
function M:add_state(s) self.state = self.state | s; return self end
function M:clear_state(s) self.state = self.state & ~s; return self end
function M:has_state(s) return self.state & s ~= 0 end
function M:get_state() return self.state end
function M:onevent(code, fn) self.ev[#self.ev + 1] = { code = code, fn = fn }; return self end
M.on_event = M.onevent
function M:onClicked(fn) return self:onevent(EV.CLICKED, fn) end
function M:onPressed(fn) return self:onevent(EV.PRESSED, fn) end
function M:onShortClicked(fn) return self:onevent(EV.SHORT_CLICKED, fn) end
function M:onLongPressed(fn) return self:onevent(EV.LONG_PRESSED, fn) end
function M:Object(p) return new("obj", self, p) end
function M:Label(p) return new("label", self, p) end
function M:Image(p) return new("img", self, p) end
function M:get_parent() return self.parent or nil end
function M:get_child_cnt() return #self.kids end
M.get_child_count = M.get_child_cnt
function M:get_child(i) i = i or 0; return self.kids[i < 0 and #self.kids + i + 1 or i + 1] end
function M:get_screen() local o = self; while o.parent do o = o.parent end; return o end
function M:invalidate() dirty = true end
function M:update_layout() end
function M:mark_layout_as_dirty() end
function M:is_visible() local o = self; while o do if o.flags & HIDDEN ~= 0 then return false end; o = o.parent end; return true end
function M:is_editable() return false end
local function detach(o)
  local list = o.parent and o.parent.kids or roots
  for i = 1, #list do if list[i] == o then table.remove(list, i); break end end
  dirty = true
end
local function kill(o) o.dead = true; for _, k in ipairs(o.kids) do kill(k) end end
function M:delete() if not self.dead then detach(self); kill(self) end end
M.delete_async = M.delete
function M:delete_delayed(ms) local o = self; __timer { period = ms or 0, repeat_count = 1, cb = function() o:delete() end } end
function M:clean() for _, k in ipairs(self.kids) do kill(k) end; self.kids = {}; dirty = true end
function M:set_parent(par) detach(self); self.parent = par or false; local l = par and par.kids or roots; l[#l + 1] = self end
function M:move_foreground() detach(self); local l = self.parent and self.parent.kids or roots; l[#l + 1] = self end
function M:move_background() detach(self); table.insert(self.parent and self.parent.kids or roots, 1, self) end
function M:move_to_index(i) detach(self); local l = self.parent and self.parent.kids or roots; table.insert(l, max(1, min(#l + 1, i + 1)), self) end
function M:get_index() for i, k in ipairs(self.parent and self.parent.kids or roots) do if k == self then return i - 1 end end; return -1 end
function M:swap(o)
  local a, b = self.parent and self.parent.kids or roots, o.parent and o.parent.kids or roots
  local i, j = self:get_index() + 1, o:get_index() + 1
  a[i], b[j] = o, self; self.parent, o.parent = o.parent, self.parent; dirty = true
end
local place
local function rect_of(o)
  if o.rect then return o.rect end
  local pr = o.parent and rect_of(o.parent) or { 0, 0, SW, SH }
  local x, y, w, h = place(o, pr[1], pr[2], pr[3], pr[4])
  return { x, y, w, h }
end
function M:get_coords() local r = rect_of(self); return { x1 = r[1], y1 = r[2], x2 = r[1] + r[3] - 1, y2 = r[2] + r[4] - 1 } end
function M:get_pos()
  local r, q = rect_of(self), self.parent and rect_of(self.parent) or { 0, 0 }
  return { x1 = r[1] - q[1], y1 = r[2] - q[2], x2 = r[1] - q[1] + r[3] - 1, y2 = r[2] - q[2] + r[4] - 1 }
end
function M:get_width() return rect_of(self)[3] end
function M:get_height() return rect_of(self)[4] end
function M:get_size() local r = rect_of(self); return r[3], r[4] end
function M:set_src(s) return self:set { src = s } end
function M:set_text(s) return self:set { text = s } end
function M:get_text() return self.p.text or "" end
function M:set_pivot(t) return self:set { pivot = t } end
function M:set_offset(t) return self:set { offset_x = t.x or t[1] or 0, offset_y = t.y or t[2] or 0 } end
function M:get_img_size(s) s = s or self.p.src or ""; return host.imgw(s), host.imgh(s) end
M.get_image_size = M.get_img_size
function M:align_to(t) return self:set { align = t } end
function M:center() return self:set { align = ALIGN.CENTER } end
function M:scroll_to(t) self.sx, self.sy = t.x or self.sx, t.y or self.sy; dirty = true end
function M:scroll_to_x(x) self.sx = x; dirty = true end
function M:scroll_to_y(y) self.sy = y; dirty = true end
function M:scroll_by(x, y) self.sx, self.sy = self.sx - (x or 0), self.sy - (y or 0); dirty = true end
function M:scroll_to_view() end
function M:get_scroll_x() return self.sx end
function M:get_scroll_y() return self.sy end
function M:is_scrolling() return false end
function M:pause() self.paused = true; return self end
function M:resume() self.paused = false; dirty = true; return self end
function M:set_flex_flow(f) return self:set { flex_flow = f } end
function M:set_flex_align(a, b, c) return self:set { flex_main_place = a, flex_cross_place = b, flex_track_place = c } end
function M:set_flex_grow(g) return self:set { flex_grow = g } end

-- ------------------------------------------------------------------ text
local mcache, mcount = {}, 0
local function measure(s, size, weight)
  local key = s .. "\0" .. size .. ":" .. weight
  local w = mcache[key]
  if not w then
    if mcount > 3000 then mcache, mcount = {}, 0 end
    w = host.measure(s, size, weight); mcache[key] = w; mcount = mcount + 1
  end
  return w
end
local function font_of(o)
  local q = o
  while q do
    local f = q.p.text_font
    if type(f) == "table" then return f.size or 16, f.weight or 400 end
    q = q.parent
  end
  return 16, 400
end
local function text_color(o)
  local q = o
  while q do if q.p.text_color ~= nil then return color(q.p.text_color) end; q = q.parent end
  return 0xFFFFFF
end
local function lines_of(o, wrap_w)
  local size, weight = font_of(o)
  local c = o.lines
  if c and c.w == wrap_w and c.size == size and c.weight == weight then return c, size, weight end
  local out, ls = { w = wrap_w, size = size, weight = weight, tw = 0 }, o.p.letter_space or o.p.text_letter_space or 0
  local function put(l) out[#out + 1] = l; out.tw = max(out.tw, measure(l, size, weight) + ls * max(0, (utf8.len(l) or #l) - 1)) end
  for line in ((o.p.text or "") .. "\n"):gmatch("(.-)\r?\n") do
    if wrap_w and measure(line, size, weight) > wrap_w then
      local cur = ""
      for word in line:gmatch("%S+") do
        local try = cur == "" and word or cur .. " " .. word
        if cur ~= "" and measure(try, size, weight) > wrap_w then put(cur); cur = word else cur = try end
      end
      put(cur)
    else put(line) end
  end
  o.lines = out
  return out, size, weight
end

-- ------------------------------------------------------------------ layout
local CONTENT = 2000000001
local measure_content
local function size_of(o, pw, ph)
  local p = o.p
  local w, h = p.w, p.h
  local cw, ch = w == CONTENT, h == CONTENT
  w, h = not cw and resolve(w, pw) or nil, not ch and resolve(h, ph) or nil
  if o.kind == "img" then
    if not (w and h) and type(p.src) == "string" then w, h = w or host.imgw(p.src), h or host.imgh(p.src) end
    return w or 0, h or 0
  elseif o.kind == "label" then
    if not (w and h) then
      local lines, size = lines_of(o, w)
      w, h = w or ceil(lines.tw), h or floor(#lines * size * 1.25 + (o.p.text_line_space or 0) * (#lines - 1) + 0.5)
      local pad = p.pad_all or 0
      if not resolve(p.w, pw) then w = w + (p.pad_left or pad) + (p.pad_right or pad) end
      if not resolve(p.h, ph) then h = h + (p.pad_top or pad) + (p.pad_bottom or pad) end
    end
    return w, h
  end
  if (cw or ch) then
    local a, b = measure_content(o)
    if cw then w = a end
    if ch then h = b end
  end
  return w or 100, h or 50
end

place = function(o, px, py, pw, ph)
  local w, h = size_of(o, pw, ph)
  local p = o.p
  local a = p.align or 0
  local x, y = resolve(p.x, pw) or 0, resolve(p.y, ph) or 0
  if p.translate_x then x = x + (resolve(p.translate_x, w) or 0) end
  if p.translate_y then y = y + (resolve(p.translate_y, h) or 0) end
  if a >= 10 and p.align_to and p.align_to.rect then
    local r = p.align_to.rect
    local bx, by, bw, bh = r[1], r[2], r[3], r[4]
    if a <= 12 then by = by - h elseif a <= 15 then by = by + bh elseif a <= 18 then bx = bx - w else bx = bx + bw end
    if a == 11 or a == 14 then bx = bx + (bw - w) / 2 elseif a == 12 or a == 15 then bx = bx + bw - w end
    if a == 17 or a == 20 then by = by + (bh - h) / 2 elseif a == 18 or a == 21 then by = by + bh - h end
    return floor(bx + x), floor(by + y), w, h
  end
  if p.align_to and p.align_to.rect then px, py, pw, ph = table.unpack(p.align_to.rect) end
  local ax, ay = 0, 0
  if a == 2 or a == 5 or a == 9 then ax = (pw - w) / 2 elseif a == 3 or a == 6 or a == 8 then ax = pw - w end
  if a == 7 or a == 8 or a == 9 then ay = (ph - h) / 2 elseif a == 4 or a == 5 or a == 6 then ay = ph - h end
  return floor(px + ax + x), floor(py + ay + y), w, h
end

local function pads(p)
  local a, b = p.pad_all or 0, p.border_width or 0
  return (p.pad_left or a) + b, (p.pad_top or a) + b, (p.pad_right or a) + b, (p.pad_bottom or a) + b
end

-- flex rows and columns: positions are computed once per draw into k.fx, k.fy
local function flex(o, cw, ch)
  local p = o.p
  local flow = p.flex_flow
  if not flow then return false end
  flow = tostring(flow)
  local col = flow:find("col") ~= nil or flow == "1" or flow == "5"
  local wrap = flow:find("wrap") ~= nil
  local gap = (col and p.pad_row or p.pad_column) or p.pad_gap or 0
  local gap2 = (col and p.pad_column or p.pad_row) or p.pad_gap or 0
  local tracks, cur = {}, { n = 0, len = 0, cross = 0 }
  local limit = col and ch or cw
  for _, k in ipairs(o.kids) do
    if k.flags & (HIDDEN | F.IGNORE_LAYOUT | F.FLOATING) == 0 then
      local w, h = size_of(k, cw, ch)
      local main, cross = col and h or w, col and w or h
      if wrap and cur.n > 0 and cur.len + gap + main > limit then tracks[#tracks + 1] = cur; cur = { n = 0, len = 0, cross = 0 } end
      cur.n = cur.n + 1; cur[cur.n] = { k, main, cross }
      cur.len = cur.len + main + (cur.n > 1 and gap or 0); cur.cross = max(cur.cross, cross)
    end
  end
  tracks[#tracks + 1] = cur
  local mp, cp = tostring(p.flex_main_place or "start"):lower(), tostring(p.flex_cross_place or "start"):lower()
  local cy = 0
  for _, t in ipairs(tracks) do
    local free = limit - t.len
    local at, step = 0, gap
    if mp:find("center") or mp == "2" then at = free / 2
    elseif mp:find("between") or mp == "5" then step = gap + (t.n > 1 and free / (t.n - 1) or 0)
    elseif mp:find("evenly") or mp == "3" then at = free / (t.n + 1); step = gap + at
    elseif mp:find("around") or mp == "4" then at = free / t.n / 2; step = gap + free / t.n
    elseif mp:find("end") or mp == "1" then at = free end
    local cross = #tracks == 1 and (col and cw or ch) or t.cross
    for i = 1, t.n do
      local k, main, c = t[i][1], t[i][2], t[i][3]
      local off = (cp:find("center") or cp == "2") and (cross - c) / 2 or (cp:find("end") or cp == "1") and cross - c or 0
      if col then k.fx, k.fy = cy + off, at else k.fx, k.fy = at, cy + off end
      at = at + main + step
    end
    cy = cy + t.cross + gap2
  end
  return true
end

measure_content = function(o)
  local l, t, r, b = pads(o.p)
  local mw, mh = 0, 0
  local fx = flex(o, 1e5, 1e5)
  for _, k in ipairs(o.kids) do
    if k.flags & HIDDEN == 0 then
      local w, h = size_of(k, 0, 0)
      mw = max(mw, (fx and k.fx or resolve(k.p.x, 0) or 0) + w); mh = max(mh, (fx and k.fy or resolve(k.p.y, 0) or 0) + h)
    end
  end
  return mw + l + r, mh + t + b
end

-- ------------------------------------------------------------------ draw list
-- One line per operation, fields split by tabs; js/draw.js paints it.
local out, on = {}, 0
local function emit(s) on = on + 1; out[on] = s end
local marks_on = false
local function clean(s) return (s:gsub("[\t\r]", " "):gsub("\n", "\1")) end

local function draw_img(o, src, x, y, w, h, alpha, angle, pivot)
  local p = o.p
  local iw, ih = host.imgw(src), host.imgh(src)
  if iw <= 0 then return end
  local pv = pivot or p.pivot
  local px, py = iw / 2, ih / 2
  if type(pv) == "table" then px, py = pv.x or pv[1] or px, pv.y or pv[2] or py end
  emit(concat({ "I", o.id, src, x, y, w, h, angle or p.angle or 0, p.zoom or 256, px, py,
    opa(p.img_opa, 255) / 255 * alpha, color(p.img_recolor), opa(p.img_recolor_opa, 0) / 255, p.offset_x or 0, p.offset_y or 0 }, "\t"))
end

local count = 0
local function draw(o, px, py, pw, ph, ia, fx)
  if o.flags & HIDDEN ~= 0 then o.rect = false; return end
  local x, y, w, h = place(o, px, py, pw, ph)
  if fx and o.flags & (F.IGNORE_LAYOUT | F.FLOATING) == 0 then x, y = floor(px + (o.fx or 0)), floor(py + (o.fy or 0)) end
  o.rect = { x, y, w, h }
  count = count + 1
  local p, kind = o.p, o.kind
  local alpha = opa(p.opa, 255) / 255 * ia
  if alpha <= 0 then return end
  local bg, bw, sh = opa(p.bg_opa, kind == "obj" and p.bg_color ~= nil and 255 or 0), p.border_width or 0, p.shadow_width or 0
  if bg > 0 or bw > 0 or sh > 0 or (p.outline_width or 0) > 0 then
    local gd = p.bg_grad_dir or 0
    emit(concat({ "R", x, y, w, h, color(p.bg_color == nil and 0xFFFFFF or p.bg_color), bg / 255 * alpha, p.radius or 0, bw,
      color(p.border_color), opa(p.border_opa, 255) / 255 * alpha, gd, color(p.bg_grad_color), sh, color(p.shadow_color),
      opa(p.shadow_opa, 255) / 255 * alpha, p.shadow_offset_x or p.shadow_ofs_x or 0, p.shadow_offset_y or p.shadow_ofs_y or 0,
      p.outline_width or 0, color(p.outline_color), opa(p.outline_opa, 255) / 255 * alpha, p.outline_pad or 0 }, "\t"))
  end
  if type(p.bg_img_src) == "string" then draw_img(o, p.bg_img_src, x + floor((w - host.imgw(p.bg_img_src)) / 2), y + floor((h - host.imgh(p.bg_img_src)) / 2), host.imgw(p.bg_img_src), host.imgh(p.bg_img_src), alpha) end
  if kind == "img" then
    if type(p.src) == "string" and p.src ~= "" then draw_img(o, p.src, x, y, w, h, alpha) end
  elseif kind == "label" then
    local l, t, r = pads(p)
    local fixed = p.w ~= nil and p.w ~= CONTENT
    local lines, size, weight = lines_of(o, fixed and w - l - r or nil)
    local ta = p.text_align or 0
    if ta == 0 and o.parent and o.parent.p.text_align then ta = o.parent.p.text_align end
    emit(concat({ "T", x + l, y + t, w - l - r, h, size, weight, ta, text_color(o), opa(p.text_opa, 255) / 255 * alpha,
      p.text_line_space or 0, p.letter_space or p.text_letter_space or 0, fixed and 1 or 0, clean(concat(lines, "\1")) }, "\t"))
  elseif kind == "curved" then
    local size, weight = font_of(o)
    local r = p.radius or 100
    emit(concat({ "C", x + w / 2, y + h / 2, r, p.angle_start or 270, p.angle_range or 360, size, weight, text_color(o), alpha, clean(p.text or "") }, "\t"))
  elseif kind == "bar" then
    local a = p.para or {}
    local src = p.src or p.src_fg
    if type(p.src_bg) == "string" then draw_img(o, p.src_bg, x, y, host.imgw(p.src_bg), host.imgh(p.src_bg), alpha) end
    if type(src) == "string" then
      emit(concat({ "B", o.id, src, x, y, a.center_x or w / 2, a.center_y or h / 2, a.radius or w / 2, a.width or w / 2,
        p.start_angle or a.start_angle or 0, p.end_angle or a.end_angle or 360, alpha, a.linecap or 0,
        p.direction or "", p.value or 100 }, "\t"))
    end
  elseif kind == "pointer" then
    local v0, vr = p.valueStart or 0, p.valueRange or 100
    local v = ((p.value or 0) - v0) / (vr == 0 and 1 or vr)
    if type(p.src) == "string" then draw_img(o, p.src, x, y, host.imgw(p.src), host.imgh(p.src), alpha, (p.angleStart or 0) + v * (p.angleRange or 3600)) end
  elseif kind == "clock" then
    local hd, pv, ft = p.hands or {}, p.pivot or {}, p.fake_time or {}
    local s = o.paused and o.held or host.now()
    o.held = s
    local d = os.date("*t", floor(s))
    local frac = s - floor(s)
    local sec = ft.second or (d.sec + ((p.period or 1000) < 1000 and frac or 0))
    local mi = ft.minute or d.min + sec / 60
    local ho = ft.hour or d.hour + mi / 60
    for _, q in ipairs { { "hour", ho * 300 }, { "minute", mi * 60 }, { "second", sec * 60 } } do
      local src = hd[q[1]]
      if type(src) == "string" then
        local c = pv[q[1]] or { host.imgw(src) / 2, host.imgh(src) / 2 }
        local cx, cy = c.x or c[1], c.y or c[2]
        draw_img(o, src, x + w / 2 - cx, y + h / 2 - cy, host.imgw(src), host.imgh(src), alpha, q[2] % 3600, { cx, cy })
      end
    end
  end
  if marks_on and o.flags & CLICKABLE ~= 0 and o.parent then emit(concat({ "K", x, y, w, h }, "\t")) end
  if #o.kids > 0 then
    local l, t, r, b = pads(p)
    local cw, ch = w - l - r, h - t - b
    local clip = o.flags & OVERFLOW == 0
    if clip then emit(concat({ "P", x, y, w, h, p.radius or 0 }, "\t")) end
    local f = flex(o, cw, ch)
    local kx, ky = x + l - o.sx, y + t - o.sy
    for i = 1, #o.kids do local k = o.kids[i]; if k then draw(k, kx, ky, cw, ch, alpha, f) end end
    if clip then emit("U") end
  end
end

-- ------------------------------------------------------------------ touch
local function hit(list, px, py)
  for i = #list, 1, -1 do
    local o = list[i]
    local r = o.rect
    if r and o.flags & HIDDEN == 0 then
      local ext = o.p.ext_click_area or 0
      local inside = px >= r[1] - ext and py >= r[2] - ext and px < r[1] + r[3] + ext and py < r[2] + r[4] + ext
      if inside or o.flags & OVERFLOW ~= 0 then
        local t = hit(o.kids, px, py)
        if t then return t end
      end
      if inside and o.flags & CLICKABLE ~= 0 then return o end
    end
  end
end
local function handles(o, code)
  while o do
    for _, h in ipairs(o.ev) do if h.code == EV.ALL or h.code == code then return true end end
    if o.flags & BUBBLE == 0 then return false end
    o = o.parent
  end
  return false
end
local function fire(o, code)
  local target = o
  while o do
    for _, h in ipairs({ table.unpack(o.ev) }) do
      if h.code == EV.ALL or h.code == code then safe(h.fn, o, code, target) end
    end
    if o.flags & BUBBLE == 0 then return end
    o = o.parent
  end
end
local point, vect, gesture = { x = 0, y = 0 }, { x = 0, y = 0 }, 0
local press, press_obj

local function scroller(o, dx, dy)
  while o do
    if o.flags & SCROLLABLE ~= 0 and o.rect and #o.kids > 0 then
      local mw, mh = 0, 0
      for _, k in ipairs(o.kids) do
        if k.rect then mw = max(mw, k.rect[1] + k.rect[3] - o.rect[1] + o.sx); mh = max(mh, k.rect[2] + k.rect[4] - o.rect[2] + o.sy) end
      end
      local ox, oy = max(0, mw - o.rect[3]), max(0, mh - o.rect[4])
      if (abs(dy) >= abs(dx) and oy > 1) or (abs(dx) > abs(dy) and ox > 1) then return o, ox, oy end
    end
    o = o.parent
  end
end

function __pointer(kind, x, y, now)
  x, y = floor(x), floor(y)
  vect.x, vect.y = x - point.x, y - point.y
  point.x, point.y = x, y
  if kind == "down" then
    vect.x, vect.y, gesture = 0, 0, 0
    local t = hit(roots, x, y)
    press = { target = t, t0 = now, x = x, y = y, rep = now + 500 }
    press_obj = t
    if t then t.state = t.state | 32; fire(t, EV.PRESSED) end
  elseif kind == "move" and press then
    local dx, dy = x - press.x, y - press.y
    if not press.moved and abs(dx) + abs(dy) > 10 then
      press.moved = true
      if press.target then
        press.scroll, press.ox, press.oy = scroller(press.target, dx, dy)
        if press.scroll then fire(press.target, EV.PRESS_LOST); press.lost = true; fire(press.scroll, EV.SCROLL_BEGIN) end
      end
    end
    if press.scroll then
      local s = press.scroll
      s.sx, s.sy = max(0, min(press.ox, s.sx - vect.x)), max(0, min(press.oy, s.sy - vect.y))
      dirty = true; fire(s, EV.SCROLL)
    elseif press.target then
      if gesture == 0 and abs(dx) + abs(dy) > 50 then
        gesture = abs(dx) > abs(dy) and (dx < 0 and 1 or 2) or (dy < 0 and 4 or 8)
        fire(press.target, EV.GESTURE)
      end
      fire(press.target, EV.PRESSING)
    end
  elseif (kind == "up" or kind == "cancel") and press then
    local t = press.target
    if t then
      t.state = t.state & ~32
      if press.scroll then fire(press.scroll, EV.SCROLL_END)
      elseif kind == "cancel" then fire(t, EV.PRESS_LOST)
      else
        fire(t, EV.RELEASED)
        local r = t.rect
        if not press.long then fire(t, EV.SHORT_CLICKED) end
        if r and x >= r[1] - 20 and y >= r[2] - 20 and x < r[1] + r[3] + 20 and y < r[2] + r[4] + 20 then fire(t, EV.CLICKED) end
      end
    end
    press, press_obj = nil, nil
  end
end
local function check_long(now)
  if not press or press.moved then return end
  if not press.long and now - press.t0 >= 400 then
    press.long = true
    local t = press.target
    if t and (handles(t, EV.LONG_PRESSED)) then fire(t, EV.LONG_PRESSED) end
    host.longpress(t ~= nil and t.parent ~= false and #t.ev > 0)
  elseif press.long and press.target and now >= press.rep then press.rep = now + 100; fire(press.target, EV.LONG_PRESSED_REPEAT) end
end

-- ------------------------------------------------------------------ timers and animations
local function timer_new(p)
  local t = { period = p.period or 500, cb = p.cb, paused = p.paused == true, repeat_count = p.repeat_count or -1 }
  function t:pause() self.paused = true; return self end
  function t:resume() self.paused = false; self.last = nil; return self end
  function t:delete() self.dead = true end
  function t:ready() self.last = -1e9; return self end
  function t:reset() self.last = nil; return self end
  function t:set(q) for k, v in pairs(q) do if k == "paused" then self.paused = v else self[k] = v end end; return self end
  timers[#timers + 1] = t
  return t
end
__timer = timer_new
local function bez(t, a, b) local u = 1 - t; return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t end
local PATHS = {
  linear = function(t) return t end,
  ease_in = function(t) return bez(t, 0.05, 0.42) end,
  ease_out = function(t) return bez(t, 0.58, 0.95) end,
  ease_in_out = function(t) return bez(t, 0.08, 0.92) end,
  overshoot = function(t) return bez(t, 0.98, 1.27) end,
  bounce = function(t)
    if t < 1 / 2.75 then return 7.5625 * t * t end
    if t < 2 / 2.75 then t = t - 1.5 / 2.75; return 7.5625 * t * t + 0.75 end
    if t < 2.5 / 2.75 then t = t - 2.25 / 2.75; return 7.5625 * t * t + 0.9375 end
    t = t - 2.625 / 2.75; return 7.5625 * t * t + 0.984375
  end,
  step = function(t) return t >= 1 and 1 or 0 end,
  spring = function(t) return 1 - math.exp(-7 * t) * math.cos(9 * t) end,
}
local function anim_new(obj, p)
  local a = { obj = obj, p = {}, running = false }
  function a:set(q) for k, v in pairs(q) do self.p[k] = v end; if q.run then self.t0 = nil; self.running = true elseif q.run == false then self.running = false end; return self end
  function a:start() self.t0, self.running = nil, true; return self end
  function a:stop() self.running = false; return self end
  function a:pause() self.running = false; return self end
  function a:resume() self.running = true; return self end
  function a:delete() self.running, self.dead = false, true end
  a.remove = a.delete
  function a:modify(cfg) return self end
  a:set(p or {})
  if a.p.early_apply and a.p.exec_cb and a.p.start_value then safe(a.p.exec_cb, obj, a.p.start_value) end
  anims[#anims + 1] = a
  return a
end
function M:Anim(p) return anim_new(self, p) end
function M:remove_all_anim() for _, a in ipairs(anims) do if a.obj == self then a.running, a.dead = false, true end end end

local function run_anim(a, now)
  local p = a.p
  if not a.running or a.dead or a.obj.dead or not p.exec_cb then return end
  a.t0 = a.t0 or now + (p.delay or 0)
  if now < a.t0 then return end
  local dur = max(1, p.duration or p.time or 500)
  local back, pd = p.playback_time or 0, p.playback_delay or 0
  local cycle = dur + (back > 0 and pd + back or 0) + (p.repeat_delay or 0)
  local el, reps = now - a.t0, p.repeat_count or 1
  local s, e = p.start_value or 0, p.end_value or 0
  if reps >= 0 and reps < 0xFFFF and el >= cycle * max(1, reps) - (p.repeat_delay or 0) then
    a.running = false
    safe(p.exec_cb, a.obj, floor(back > 0 and s or e))
    if p.done_cb then safe(p.done_cb, a, a.obj) end
    return
  end
  local t = el % cycle
  local f = 1
  if t < dur then f = t / dur elseif back > 0 and t >= dur + pd then f = 1 - min(1, (t - dur - pd) / back) end
  safe(p.exec_cb, a.obj, floor(s + (e - s) * (PATHS[p.path or "linear"] or PATHS.linear)(f) + 0.5))
end

-- ------------------------------------------------------------------ dataman
local INVALID = 2147483647
local last_ver
local function poll(ver, force)
  for i = 1, #subs do
    local s = subs[i]
    if not s.dead and not s.paused and (force or ver ~= last_ver or s.fast) and not (s.obj and s.obj.dead) then
      local v = host.data(s.name)
      if v == nil then
        warn("dataman '" .. s.name .. "' has no simulated value; the face gets \"invalid\"")
        v = INVALID
      elseif type(v) == "number" then v = floor(v * 256) end
      if v ~= s.last or force then s.last = v; safe(s.cb, s.obj, v) end
    end
  end
  last_ver = ver
end
local function dm_sub(name, obj, cb)
  if type(obj) == "function" then obj, cb = nil, obj end
  local s = { name = tostring(name), obj = obj, cb = cb, fast = tostring(name):find("Centi") ~= nil }
  function s:unsubscribe() self.dead = true end
  subs[#subs + 1] = s
  return s
end
package.preload.dataman = function()
  return setmetatable({ subscribe = dm_sub,
    unsubscribe = function(s) if type(s) == "table" then s.dead = true end end,
    pause = function(s) if type(s) == "table" then s.paused = true end end,
    resume = function(s) if type(s) == "table" then s.paused = false; s.last = nil end end,
    get = function(n) local v = host.data(n); return type(v) == "number" and floor(v * 256) or v end },
    { __index = function(_, k) warn("dataman." .. tostring(k) .. " is not simulated"); return function() end end })
end

-- ------------------------------------------------------------------ modules
local W = { Object = function(par, p) return new("obj", par, p) end, Label = function(par, p) return new("label", par, p) end,
  Image = function(par, p) return new("img", par, p) end, AnalogTime = function(par, p) return new("clock", par, p) end,
  Pointer = function(par, p) return new("pointer", par, p) end, ImageBar = function(par, p) return new("bar", par, p) end,
  CurvedLabel = function(par, p) return new("curved", par, p) end,
  ImageLabel = function(par, p) return new(type(p) == "table" and p.src and "img" or "label", par, p) end }
for k, f in pairs(W) do M[k] = M[k] or function(self, p) return f(self, p) end end
debug.getregistry()["widgets"] = { __index = W }
miwear_apps_available = true

local indev = { get_type = function() return 1 end,
  get_point = function() return point.x, point.y end, get_vect = function() return vect.x, vect.y end,
  get_gesture_dir = function() return gesture end, get_scroll_dir = function() return 0 end, get_key = function() return 0 end,
  get_scroll_obj = function() return press and press.scroll or nil end, reset = function() press = nil end,
  reset_long_press = function() if press then press.t0 = 1e18 end end, wait_release = function() if press then press.target = nil end end,
  set_group = function() end, set_cursor = function() end, on_event = function() end, get_obj_act = function() return press_obj end }

local lv
package.preload.lvgl = function()
  lv = lv or setmetatable({
    HOR_RES = function() return SW end, VER_RES = function() return SH end,
    OPA = function(v) return floor((tonumber(v) or 0) * 255 / 100 + 0.5) end, PCT = function(v) return { pct = v } end,
    SIZE_CONTENT = CONTENT, COORD_MAX = 536870911, RADIUS_CIRCLE = 32767,
    ALIGN = lenient(ALIGN, "ALIGN"), EVENT = lenient(EV, "EVENT"), FLAG = lenient(F, "FLAG"),
    TEXT_ALIGN = { AUTO = 0, LEFT = 1, CENTER = 2, RIGHT = 3 }, DIR = { NONE = 0, LEFT = 1, RIGHT = 2, TOP = 4, BOTTOM = 8, HOR = 3, VER = 12, ALL = 15 },
    LABEL = { LONG_WRAP = 0, LONG_DOT = 1, LONG_SCROLL = 2, LONG_SCROLL_CIRCULAR = 3, LONG_CLIP = 4 },
    GRAD_DIR = { NONE = 0, VER = 1, HOR = 2 }, SCROLLBAR_MODE = { OFF = 0, ON = 1, ACTIVE = 2, AUTO = 3 }, PART = { MAIN = 0, SCROLLBAR = 65536 },
    FLEX_FLOW = { ROW = "row", COLUMN = "column", ROW_WRAP = "row_wrap", COLUMN_WRAP = "column_wrap", ROW_REVERSE = "row", COLUMN_REVERSE = "column" },
    FLEX_ALIGN = { START = "start", END = "end", CENTER = "center", SPACE_EVENLY = "evenly", SPACE_AROUND = "around", SPACE_BETWEEN = "between" },
    BLEND_MODE = { NORMAL = 0, ADDITIVE = 1, SUBTRACTIVE = 2, MULTIPLY = 3 }, BORDER_SIDE = { NONE = 0, BOTTOM = 1, TOP = 2, LEFT = 4, RIGHT = 8, FULL = 15 },
    ANIM_REPEAT_INFINITE = 0xFFFF, ANIM_PLAYTIME_INFINITE = 0xFFFFFFFF, STATE = { DEFAULT = 0, CHECKED = 1, FOCUSED = 2, PRESSED = 32, DISABLED = 128, ANY = 65535 },
    color_hex = function(c) return c end, Color = function(c) return c end,
    Timer = timer_new, Anim = function(o, p) return anim_new(o, p) end,
    Style = function(p) local s = { props = p or {} }; function s:set(q) for k, v in pairs(q) do self.props[k] = v end end; function s:remove_prop(k) self.props[k] = nil end; function s:delete() end; return s end,
    Font = function(name, size, weight)
      local w, n = 400, (tostring(name) .. " " .. tostring(weight)):lower()
      if n:find("semi") or n:find("demi") then w = 600 elseif n:find("bold") then w = 700 elseif n:find("medium") then w = 500 elseif n:find("light") then w = 300 end
      return { name = name, size = tonumber(size) or 16, weight = w }
    end,
    BUILTIN_FONT = setmetatable({}, { __index = function(_, k) return { size = tonumber(tostring(k):match("%d+")) or 14, weight = 400 } end }),
    indev = { get_act = function() return indev end, get_next = function(i) if i == nil then return indev end end, get_obj_act = function() return press_obj end },
    disp = setmetatable({ get_default = function() return setmetatable({ get_res = function() return SW, SH end }, { __index = function() return function() end end }) end, get_scr_act = function() return roots[1] end },
      { __index = function(_, k) return function() end end }),
    group = setmetatable({}, { __index = function() return function() return {} end end }),
    fs = { open_file = function(p, m) return io.open(p, m) end, open_dir = function() return nil end },
  }, { __index = function(_, k)
    if W[k] then return W[k] end
    warn("lvgl." .. tostring(k) .. " is not simulated"); return nil
  end })
  return lv
end
lvgl = require("lvgl")                                                 -- on the band it is there without asking
package.preload.activity = function()
  return { APPID = { WATCHFACE = 2, LUA = 56 }, isShown = function() return false end, start = function() end, finish = function() host.finish() end }
end
package.preload.navigator = function() return setmetatable({ finish = function() host.finish() end }, { __index = function() return function() end end }) end
package.preload.vibrator = function()
  return { start = function(k) host.vibrate(tonumber(k) or 0) end, cancel = function() end,
    type = { NONE = 0, CROWN = 1, KEY_BOARD = 2, WATCH_FACE = 3, SUCCESS = 4, FAILED = 5, SYSTEM_OPRATION = 6, HEALTH_ALERT = 7, SYSTEM_EVENT = 8,
      NOTIFICATION = 9, TARGET_DONE = 10, BREATHING_TRAINING = 11, INCOMING_CALL = 12, CLOCK_ALARM = 13, SLEEP_ALARM = 14 } }
end
local topics = {}
package.preload.topic = function()
  return { subscribe = function(name, a, b)
    local cb = type(a) == "function" and a or b
    local s = { name = name, cb = cb, plain = type(a) == "function" }
    function s:unsubscribe() self.dead = true end
    function s:frequency() return self end
    topics[#topics + 1] = s
    host.topic(tostring(name))
    if not (name == "sensor_accel" or name == "sensor_orientation" or name == "sensor_light") then warn("topic '" .. tostring(name) .. "' has no simulated data") end
    return s
  end }
end
function __topic(name, x, y, z)
  for _, s in ipairs(topics) do
    if not s.dead and s.name == name and s.cb then
      local v = { timestamp = floor(host.now() * 1e6), x = x, y = y, z = z, light = x }
      v[1] = v                                                               -- the band hands over a list of readings; some scripts read the first, some the table itself
      if s.plain then safe(s.cb, v) else safe(s.cb, name, 0, v) end
    end
  end
end

-- a small JSON reader, for animengine
local function json(s)
  local i = 1
  local value
  local function ws() i = s:find("%S", i) or #s + 1 end
  local function str() local a = i + 1; local b = a; while true do b = s:find('["\\]', b); if not b then error("json") end; if s:sub(b, b) == "\\" then b = b + 2 else break end end; i = b + 1; return (s:sub(a, b - 1):gsub("\\(.)", "%1")) end
  value = function()
    ws(); local c = s:sub(i, i)
    if c == "{" then
      local t = {}; i = i + 1; ws()
      if s:sub(i, i) == "}" then i = i + 1; return t end
      while true do ws(); local k = str(); ws(); i = i + 1; t[k] = value(); ws(); local d = s:sub(i, i); i = i + 1; if d ~= "," then return t end end
    elseif c == "[" then
      local t = {}; i = i + 1; ws()
      if s:sub(i, i) == "]" then i = i + 1; return t end
      while true do t[#t + 1] = value(); ws(); local d = s:sub(i, i); i = i + 1; if d ~= "," then return t end end
    elseif c == '"' then return str()
    elseif s:find("^true", i) then i = i + 4; return true elseif s:find("^false", i) then i = i + 5; return false elseif s:find("^null", i) then i = i + 4; return nil end
    local a, b = s:find("^[-+%d.eE]+", i); if not a then error("json at " .. i) end; i = b + 1; return tonumber(s:sub(a, b))
  end
  return value()
end
package.preload.animengine = function()
  local names = { x = "x", y = "y", rotate = "angle", opacity = "opa", scale = "zoom" }
  return { create = function(obj, cfg)
    local ok, c = pcall(json, cfg)
    if not ok then report("animengine: the animation config is not valid JSON"); c = {} end
    local set = {}
    local g = c.config or {}
    for k, prop in pairs(names) do
      local a, b = (c.fromState or {})[k], (c.toState or {})[k]
      if a ~= nil and b ~= nil then
        local av, bv = type(a) == "table" and a.value or a, type(b) == "table" and b.value or b
        local d = type(b) == "table" and b.duration or (g.duration or 0.5) * 1000
        local ease = g.easing or (type(b) == "table" and type(b.ease) == "table" and b.ease[1]) or "linear"
        local it = tostring(g.iterations or "1")
        local reps = (it == "-1" or it == "loop" or it == "infinite") and -1 or max(1, tonumber(it) or 1)
        local mul = k == "opacity" and 255 or k == "scale" and (max(av, bv) <= 8 and 256 or 1) or 1
        set[#set + 1] = anim_new(obj, { start_value = floor(av * mul), end_value = floor(bv * mul), duration = floor(d), delay = floor((g.delay or 0) * 1000),
          repeat_count = reps, path = ease, exec_cb = function(o, v) o:set { [prop] = v } end })
      end
    end
    local h = {}
    function h:start() for _, a in ipairs(set) do a:start() end; return h end
    function h:stop() for _, a in ipairs(set) do a:stop() end; return h end
    function h:remove() for _, a in ipairs(set) do a:delete() end end
    h.delete = h.remove
    function h:modify() return h end
    return h
  end }
end

-- packaged modules, then harmless stubs
table.insert(package.searchers, 2, function(name)
  local path = name:gsub("%.", "/")
  for _, p in ipairs { path .. ".lua", path .. "/init.lua", name } do
    local s = host.file(p)
    if s then
      local fn, err = load(s, "=" .. p)
      if not fn then error(err, 0) end
      return fn, p
    end
  end
  return "no packaged file '" .. path .. ".lua'"
end)
package.searchers[#package.searchers + 1] = function(name)
  return function()
    warn("module '" .. name .. "' is not simulated")
    return setmetatable({}, { __index = function(_, k) return function() end end })
  end
end

-- ------------------------------------------------------------------ files and time
local function make_file(content, path, mode)
  local pos, buf, closed = 1, {}, false
  local f = {}
  local function one(fmt)
    if type(fmt) == "number" then
      if pos > #content then return nil end
      local s = content:sub(pos, pos + fmt - 1); pos = pos + fmt; return s
    end
    fmt = tostring(fmt or "l"):gsub("^%*", ""):sub(1, 1)
    if fmt == "a" then local s = content:sub(pos); pos = #content + 1; return s end
    if pos > #content then return nil end
    if fmt == "n" then
      local s, e = content:find("^%s*[-+]?%d*%.?%d+", pos)
      if not s then return nil end
      pos = e + 1; return tonumber(content:sub(s, e))
    end
    local e = content:find("\n", pos, true) or #content + 1
    local s = content:sub(pos, e - (fmt == "L" and 0 or 1)); pos = e + 1
    return s
  end
  function f:read(...)
    local a = { ... }
    if #a == 0 then return one("l") end
    for i = 1, #a do a[i] = one(a[i]) end
    return table.unpack(a)
  end
  function f:lines(fmt) return function() return one(fmt or "l") end end
  function f:write(...) for _, v in ipairs { ... } do buf[#buf + 1] = tostring(v) end; return self end
  function f:seek(w, o)
    o = o or 0
    if w == "set" then pos = o + 1 elseif w == "end" then pos = #content + 1 + o else pos = pos + o end
    return pos - 1
  end
  local function save() if mode ~= "r" then host.store(path, (mode:sub(1, 1) == "a" and content or "") .. concat(buf)) end end
  function f:flush() save(); return self end
  function f:setvbuf() end
  function f:close() if not closed then closed = true; save() end; return true end
  return f
end
local function io_open(path, mode)
  path = tostring(path)
  mode = (mode or "r"):gsub("b", "")
  if mode:sub(1, 1) == "r" then
    local s = host.load(path)
    if s == nil then return nil, path .. ": No such file or directory", 2 end
    return make_file(s, path, mode == "r" and "r" or "a")
  end
  return make_file(mode:sub(1, 1) == "a" and (host.load(path) or "") or "", path, mode)
end
io = { open = io_open, lines = function(p, f) return assert(io_open(p)):lines(f) end, close = function(f) if f then f:close() end end,
  write = function(...) print(...) end, read = function() return nil end, popen = function() warn("io.popen is not simulated"); return nil end,
  type = function(f) return type(f) == "table" and f.read and "file" or nil end }
package.loaded.io = io
loadfile = function(p) local s = host.load(p) or host.file(p); if not s then return nil, "cannot open " .. tostring(p) end; return load(s, "=" .. p) end
dofile = function(p) return assert(loadfile(p))() end
local real_time, real_date = os.time, os.date
os.time = function(t) if t then return real_time(t) end; return floor(host.now()) end
os.date = function(f, t) return real_date(f or "%c", floor(t or host.now())) end
os.clock = function() return (__clock or 0) / 1000 end
os.execute = function(c) warn("os.execute(\"" .. tostring(c) .. "\") does nothing here"); return nil end
os.remove = function(p) host.store(tostring(p), nil); return true end
os.rename = function(a, b) local s = host.load(tostring(a)); if s then host.store(tostring(b), s); host.store(tostring(a), nil); return true end; return nil end
os.exit = function() error("os.exit() ends the face", 0) end
os.getenv = function() return nil end
os.tmpname = function() return "/data/tmp_facet" end
package.loadlib, debug.sethook = nil, nil
utf8, _VERSION = utf8, _VERSION

-- ------------------------------------------------------------------ driven by js/lua.js
local on_screen = true
function __tick(now, ver)
  __clock = now
  if not on_screen then return end
  check_long(now)
  poll(ver, false)
  for i = #timers, 1, -1 do
    local t = timers[i]
    if t.dead or t.repeat_count == 0 then table.remove(timers, i)
    elseif not t.paused and t.cb then
      if not t.last then t.last = now
      elseif now - t.last >= t.period - 2 then
        t.last = (now - t.last > t.period * 3) and now or t.last + t.period
        if t.repeat_count > 0 then t.repeat_count = t.repeat_count - 1 end
        safe(t.cb, t)
      end
    end
  end
  for i = #anims, 1, -1 do if anims[i].dead or anims[i].obj.dead then table.remove(anims, i) end end
  for i = 1, #anims do if anims[i] then run_anim(anims[i], now) end end
  for i = 1, #clocks do
    local c = clocks[i]
    if not c.dead and not c.paused and now - (c.at or 0) >= max(15, c.p.period or 1000) - 2 then c.at = now; dirty = true end
  end
end
function __render(force, marks, now)
  if marks ~= marks_on then marks_on = marks; dirty = true end
  if not dirty and not force then return nil end
  dirty = false
  frame_no = frame_no + 1
  on, count, out = 0, 0, {}
  for i = 1, #roots do draw(roots[i], 0, 0, SW, SH, 1) end
  return concat(out, "\n", 1, on)
end
function __stats() return count, #timers, #anims, #subs, collectgarbage("count") end
function __screen(prev, cur)
  local was = on_screen
  on_screen = cur == "ON"
  if on_screen and not was then dirty = true end
  if type(ScreenStateChangedCB) == "function" then safe(ScreenStateChangedCB, prev, cur, "WRIST") end
  if on_screen and not was and type(pageOnResume) == "function" then safe(pageOnResume) end
  if was and not on_screen and type(pageOnPause) == "function" then safe(pageOnPause) end
end
function __poll(ver) poll(ver, true) end
function __dirty() dirty = true end
function __main(src, name)
  local fn, err = load(src, "=" .. name)
  if not fn then report(err); return false end
  return (safe(fn))
end
function __eval(src)
  local fn, err = load("return " .. src, "=console")
  if not fn then fn, err = load(src, "=console") end
  if not fn then return tostring(err) end
  local r = table.pack(xpcall(fn, trace))
  for i = 2, r.n do r[i] = tostring(r[i]) end
  dirty = true
  return concat(r, "\t", 2, r.n)
end
