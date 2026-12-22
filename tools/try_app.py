"""Walks through the app on a connected emulator and saves screenshots in shots/."""
import os, re, subprocess, time, zipfile
os.makedirs("shots", exist_ok=True)
def sh(*a, raw=False):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=60)
    return r.stdout if raw else r.stdout.decode(errors="replace")
n = 0
def shot(name, wait=1.5):
    global n
    time.sleep(wait); n += 1
    open(f"shots/{n:02d}_{name}.png", "wb").write(sh("exec-out", "screencap", "-p", raw=True))
def find(text, last=False):
    for _ in range(3):
        sh("shell", "rm", "-f", "/sdcard/u.xml"); sh("shell", "uiautomator", "dump", "/sdcard/u.xml"); x = sh("shell", "cat", "/sdcard/u.xml")
        m = re.findall(r'(?:text|content-desc)="' + re.escape(text) + r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
        if m:
            a = list(map(int, m[-1 if last else 0])); return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2
        time.sleep(1)
    print("not found:", text)
def tap(text, last=False, hold=False):
    p = find(text, last)
    if p: sh("shell", "input", "swipe", *map(str, (*p, *p, 900))) if hold else sh("shell", "input", "tap", *map(str, p))
    return p
def swipe(*a): sh("shell", "input", "swipe", *map(str, a))
print(sh("shell", "am", "start", "-W", "-n", "com.facet.band/.MainActivity"))
shot("start", 4); shot("home", 14)
tap("Always-On"); shot("aod", 2)
tap("Wake"); shot("wake", 2)
swipe(100, 1300, 420, 1350, 300); shot("turned", 0.3)
b = tap("Always-On", hold=True); shot("choose", 2)
tap("Time-Lapse"); shot("chosen", 2)
tap("Faces", last=True); shot("faces", 2)
p = find("Zoom Dial")
if p: swipe(p[0], p[1] - 150, p[0], p[1] - 150, 900); shot("menu", 2); sh("shell", "input", "keyevent", "BACK"); time.sleep(1)
if p: sh("shell", "input", "tap", str(p[0]), str(p[1] - 150)); shot("other_face", 4)
tap("Data", last=True); shot("data", 3); swipe(540, 2000, 540, 1300, 400); shot("data2", 2)
tap("Settings", last=True); shot("settings", 2); swipe(540, 1900, 540, 700, 400); shot("settings2", 2)
tap("Inspect Face"); shot("inspect", 3); tap("Console"); shot("console", 2); tap("Files"); shot("files", 2); tap("main.lua"); shot("script", 3)
for _ in range(2): sh("shell", "input", "keyevent", "BACK"); time.sleep(1)
swipe(540, 700, 540, 1900, 300); tap("Case and Strap"); shot("look", 2); tap("Orange"); tap("Silver"); sh("shell", "input", "keyevent", "BACK"); time.sleep(1)
sh("shell", "cmd", "uimode", "night", "yes"); tap("Band", last=True); shot("dark_home", 4)
# a zip with a face in it, opened from another app
b = bytearray(open("app/src/main/assets/faces/ZoomDial.bin", "rb").read()); b[0x68:0x74] = b"Zipped Face\0"
with zipfile.ZipFile("t.zip", "w") as z: z.writestr("x/watchface.bin", bytes(b)); z.writestr("notes.txt", "hi")
sh("push", "t.zip", "/sdcard/Download/My Face.zip")
sh("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary"); time.sleep(2)
q = sh("shell", "content", "query", "--uri", "content://media/external/file", "--projection", "_id:_display_name"); m = re.search(r"_id=(\d+), _display_name=My Face\.zip", q)
if m: print(sh("shell", "am", "start", "-a", "android.intent.action.VIEW", "-t", "application/zip", "-d", f"content://media/external/file/{m[1]}", "--grant-read-uri-permission", "-n", "com.facet.band/.MainActivity")); shot("opened_zip", 3); shot("opened_zip_later", 3)
else: print("no media id", q[-300:])
print("crashes:", len(re.findall("FATAL EXCEPTION", sh("logcat", "-d"))))
