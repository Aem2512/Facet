// Designs to start from.
import { make, activity } from "./parts.js";

const T = (id, name, about, fn) => ({ id, name, about, make: (P) => { P.name = name; fn(P, (type, o, night) => { const e = make(type, o); P.wake.push(e); if (night) P.aod.els.push({ id: e.id + "n", link: e.id, set: night }); return e; }); return P; } });

export const TEMPLATES = [
  T("blank", "Empty", "Start from nothing", () => {}),
  T("bold", "Bold", "Big stacked time, hollow at night", (P, a) => {
    a("time", { layout: "stack", size: 128, weight: 800, y: 232, gap: 12, cm: "#ff8d28" });
    a("date", { y: 76, size: 21, weight: 600, track: 4 });
    a("bar", { src: "stepsPct", y: 402, w: 150, h: 10, corner: 5 }); a("icon", { icon: "steps", x: 66, y: 432, size: 22, c1: "#ff8d28" }); a("value", { src: "steps", x: 120, y: 432, size: 22 });
  }),
  T("rings", "Rings", "Time between three rings", (P, a) => {
    // the colours the band uses itself: calories red, steps green, standing blue
    for (const [src, size] of [["calPct", 190], ["stepsPct", 156], ["standPct", 122]]) a("ring", { src, size, thick: 14, ...activity(src), y: 260, track: 20 });
    a("time", { size: 29, weight: 700, y: 260 }); a("date", { y: 98, size: 20, c1: "#c7ccd6" }); a("icon", { icon: "heart", x: 78, y: 424, size: 24, c1: "#ff375f" }); a("value", { src: "heart", x: 118, y: 424, size: 28 });
  }),
  T("round", "On the Edge", "Texts on the screen's own curve", (P, a) => {
    a("time", { size: 34, weight: 700, x: 106, y: 21, bend: 84.8 }); a("date", { fmt: "W D M", size: 22, y: 497, bend: -89, c1: "#ff8d28", track: 6 });
    a("dial", { dia: 196, y: 260, n1: 12, l1: 16, w1: 5, n2: 60, l2: 7, w2: 2 });
    a("hand", { src: "hour", len: 50, wid: 11, tail: 0, y: 260 }); a("hand", { src: "minute", len: 80, wid: 7, tail: 0, y: 260 }); a("hand", { src: "second", len: 88, wid: 2.5, tail: 22, hub: 12, c1: "#ff8d28", y: 260 });
    a("value", { src: "battery", unit: "%", y: 398, size: 22, c1: "#c7ccd6" });
  }),
  T("turn", "Turning Dials", "Rings of numbers that turn to the time", (P, a) => {
    // the numbers of the minute ring disappear behind a black shape in the capsule, and the exact
    // minute stands in their place; everything that must stay lined up is one group
    const g = "dials", mid = { x: 0, y: 260, g };
    a("dial", { ...mid, spin: "second", nums: "60", dia: 412, size: 17, numIn: 33, n1: 12, l1: 12, w1: 3, n2: 60, l2: 7, w2: 2, op2: 45, c1: "#8d93a0" });
    a("dial", { ...mid, spin: "minute", nums: "60", dia: 316, size: 22, numIn: 38, n1: 12, l1: 14, w1: 3, n2: 60, l2: 8, w2: 2, op2: 45 });
    a("shape", { g, name: "Cover", kind: "pill", w: 51, h: 44, x: 117, y: 260, c1: "#000000" });
    a("shape", { g, name: "Capsule", kind: "pill", w: 116, h: 46, x: 150, y: 260, look: "hollow", line: 2.5, c1: "#ff8d28" });
    a("time", { g, layout: "m", size: 30, weight: 700, x: 118, y: 260 });
    a("time", { g, layout: "h", size: 66, weight: 700, x: 44, y: 260 });
    a("date", { fmt: "W D", size: 17, x: 43, y: 313, c1: "#ff8d28" });
  }),
  T("neon", "Neon", "Glowing lines on black", (P, a) => {
    a("time", { layout: "stack", font: "unbounded", size: 74, weight: 500, y: 236, gap: 22, look: "hollow", line: 2.5, glow: 12, c1: "#38e8ff", cm: "#ff4fd8" }, { glow: 0 });
    a("shape", { kind: "rect", w: 168, h: 4, corner: 2, y: 388, c1: "#ff4fd8", c2: "#38e8ff", gdir: "across", glow: 8 }, { look: "fill", glow: 0, op: 40 }); a("date", { font: "unbounded", size: 15, weight: 400, y: 90, c1: "#ff4fd8", glow: 6 });
    a("icon", { icon: "bolt", x: 68, y: 426, size: 24, c1: "#38e8ff", glow: 6 }); a("value", { src: "battery", unit: "%", font: "unbounded", size: 18, weight: 400, x: 120, y: 426, c1: "#38e8ff", glow: 6 });
  }),
  T("info", "Everything", "Weather, health and parts to change", (P, a) => {
    a("weather", { x: 72, y: 62, size: 38 }); a("value", { src: "temp", unit: "°", x: 126, y: 63, size: 30 });
    a("time", { size: 66, weight: 700, y: 152 }); a("date", { y: 208, size: 19, c1: "#aeb4c0" });
    a("spot", { x: 58, y: 288, size: 84, opts: ["Steps", "Heartrate", "Calorie", "Sleep", "Stress", "SpO2"] }); a("spot", { x: 154, y: 288, size: 84, c2nd: "#ff375f", opts: ["Heartrate", "Steps", "Calorie", "Sleep", "Stress", "SpO2"] });
    a("spot", { x: 58, y: 384, size: 84, style: "round", opts: ["Alarm", "Timer", "Stopwatch", "Flashlight", "Music", "Weather"] }); a("spot", { x: 154, y: 384, size: 84, c2nd: "#34d759", opts: ["Battery", "Weather", "Calendar", "Music"] });
  }),
  T("pixel", "8-Bit", "Pixel letters and a beating heart", (P, a) => {
    a("time", { layout: "stack", font: "pressstart", size: 62, y: 210, gap: 28, c1: "#ffd84d", cm: "#ff5c5c" }, { line: 2 }); a("date", { font: "pressstart", size: 13, y: 72, c1: "#7ee787" });
    a("icon", { icon: "heart", size: 34, x: 66, y: 372, c1: "#ff5c5c", fx: "pulse", fxMs: 900 }); a("value", { src: "heart", font: "pressstart", size: 24, x: 128, y: 373 }); a("bar", { src: "battery", w: 130, h: 16, corner: 0, seg: 10, gap: 3, y: 428, c1: "#7ee787" });
  }),
];
