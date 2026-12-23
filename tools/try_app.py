"""Walks through the app on a connected emulator and saves screenshots in shots/."""
import os, re, subprocess, sys, time, zipfile
os.makedirs("shots", exist_ok=True)
def sh(*a, raw=False):
    try: r = subprocess.run(["adb", *a], capture_output=True, timeout=25)
    except subprocess.TimeoutExpired: print("slow:", *a[:4], flush=True); return b"" if raw else ""
    return r.stdout if raw else r.stdout.decode(errors="replace")
n = 0
def shot(name, wait=1.5):
    global n
    time.sleep(wait); n += 1
    open(f"shots/{sys.argv[1]}{n:02d}_{name}.png", "wb").write(sh("exec-out", "screencap", "-p", raw=True))
def find(text, last=False):
    for _ in range(2):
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
def at(x, y): sh("shell", "input", "tap", str(int(x * 720)), str(int(y * 1600)))
def tab(i): at((0.214, 0.405, 0.595, 0.786)[i], 0.902)
def button(hold=False): sh("shell", "input", "swipe", "360", "1338", "360", "1338", "900") if hold else at(0.5, 0.836)
def back(): sh("shell", "input", "keyevent", "BACK"); time.sleep(1.5)
part = sys.argv[1]
# a small screen (same layout), so the emulator's software graphics keep up
sh("shell", "wm", "size", "720x1600"); sh("shell", "wm", "density", "280"); time.sleep(3)
# its software graphics can't compile the ColorOS blur shaders; without blur the app uses solid surfaces (as in battery saver)
sh("shell", "settings", "put", "global", "disable_window_blurs", "1")
time.sleep(15)   # the system finishes its own first start
if part != "home": sh("shell", "cmd", "uimode", "night", "yes")
# the stock colour sliders closed the whole emulator with OpenGL, so the colour sheet is tried with both
if part == "maker3vk": sh("shell", "setprop", "debug.hwui.renderer", "skiavk")
print(sh("shell", "am", "start", "-W", "-n", "com.facet.band/.MainActivity"))
shot("start", 2); time.sleep(12)
if find("Wait"): tap("Wait"); time.sleep(8)
shot("home", 2)
if "com.facet.band" not in sh("shell", "dumpsys", "activity", "top"): print("APP IS NOT IN FRONT")
if part == "home":
    button(); shot("aod", 3); button(); shot("wake", 3)
    swipe(60, 900, 330, 930, 300); shot("turned", 0.2); time.sleep(4)
    button(hold=True); shot("choose", 7); tap("Next Face"); shot("chosen", 3); button(); shot("turning", 0.4); shot("next", 5)
elif part == "maker":
    tab(1); shot("faces", 3); tap("Make"); shot("make", 14); tap("Bold"); shot("editor", 8)
    swipe(360, 440, 420, 520, 500); shot("drag_does_nothing", 2); at(0.5, 0.28); shot("selected", 4); swipe(360, 440, 420, 470, 500); shot("dragged", 3)
    tap("Up", hold=True); shot("arrow_held", 1); tap("Turn Right"); tap("Turn Right"); shot("turned", 2)
    tap("Font"); shot("font_tab", 3); swipe(500, 1260, 560, 1260, 500); shot("slid", 2)
    # the finger moves away from the slider first: fine steps
    sh("shell", "input", "motionevent", "DOWN", "500", "1260"); sh("shell", "input", "motionevent", "MOVE", "530", "1262"); sh("shell", "input", "motionevent", "MOVE", "540", "1000")
    for x in range(545, 640, 12): sh("shell", "input", "motionevent", "MOVE", str(x), "1000")
    shot("fine", 0.05); sh("shell", "input", "motionevent", "UP", "640", "1000"); shot("fine_done", 1.5)
    tap("Place"); shot("place", 3); tap("Always-On", last=True); shot("night_tab", 3); tap("More"); shot("more", 3); back()
elif part == "digits":
    tab(1); time.sleep(3); tap("Make"); time.sleep(14); tap("Empty"); time.sleep(8); tap("Single Digits"); shot("digits", 5); tap("Layers"); shot("layers", 3); tap("Hour, 1st Digit"); shot("one", 4); tap("Left", hold=True); shot("moved", 2); tap("All Parts"); time.sleep(1); tap("Add"); time.sleep(1)
    swipe(360, 1400, 360, 700, 500); time.sleep(2); tap("Calorie Ring"); shot("ring", 5); tap("Save"); time.sleep(3); tap("Save", last=True); shot("built", 14)
elif part == "maker2":
    tab(1); time.sleep(3); tap("Make"); time.sleep(14); tap("Bold"); time.sleep(8)
    swipe(360, 1400, 360, 1000, 400); shot("add_scrolled", 2); tap("Text"); shot("text", 4); at(0.33, 0.615); shot("rename", 3); tap("Cancel"); time.sleep(2)
    tap("All Parts"); shot("add_same_place", 2); tap("Layers"); shot("layers", 3); tap("Face"); shot("face", 6); tap("Data"); shot("data", 3); tap("Back"); shot("asks_leaving", 3); tap("Keep Editing"); time.sleep(2)
    tap("Save"); shot("asks_saving", 3); tap("Save", last=True); shot("built", 14); button(); shot("built_aod", 4); tab(1); time.sleep(2); shot("still_make", 3); tap("Library"); shot("library", 4)
elif part.startswith("maker3"):
    tab(1); time.sleep(3); tap("Make"); time.sleep(14); tap("Bold"); time.sleep(8); at(0.5, 0.28); time.sleep(4)
    tap("Colour"); shot("colour_tab", 3); tap("Colour", last=True); shot("palette", 5); tap("Save This Colour"); shot("saved", 2); tap("Sliders"); shot("sliders", 3); tap("Circle"); shot("circle", 3); at(0.62, 0.62); shot("picked", 2); back(); time.sleep(2)
    tap("Colouring"); shot("ways", 3); tap("Straight"); shot("gradient", 3); tap("Colours"); shot("stops", 4); tap("Add a Colour"); shot("three", 3); back(); shot("done", 3)
elif part in ("group", "group2"):
    tab(1); time.sleep(3); tap("Make"); time.sleep(12)
    for _ in range(2): swipe(640, 640, 90, 640, 600); time.sleep(2)
    tap("Turning Dials"); shot("editor", 8); tap("Layers"); shot("layers", 2)
    if part == "group":
        tap("Group of 6"); shot("group", 3); swipe(330, 420, 390, 470, 500); shot("moved", 3); tap("Parts"); shot("parts", 4)
    else:
        tap("Group Parts"); shot("list", 4); tap("Date"); time.sleep(1); tap("Hours"); shot("ticked", 2); back(); shot("new_group", 4); tap("Back"); time.sleep(2); tap("Don't Save"); shot("left", 4)
elif part == "band":
    # against a pretend band on this computer (test/java/.../LinkTest serve)
    sh("shell", "pm", "grant", "com.facet.band", "android.permission.BLUETOOTH_CONNECT"); tab(3); time.sleep(3); tap("My Band"); shot("my_band", 4)
    tap("Enter the Key"); time.sleep(3); tap("32 digits and letters a to f"); time.sleep(1); sh("shell", "input", "text", "00112233445566778899aabbccddeeff"); time.sleep(2); tap("Save"); time.sleep(2)
    tap("Show Its Faces"); shot("faces_on_band", 7); back(); tab(1); time.sleep(3); tap("Zoom Dial", hold=True); time.sleep(3); tap("Install on Band"); shot("sending", 0.2); shot("sending2", 0.2); shot("installed", 14); tap("Done"); time.sleep(3); shot("mark", 1); tap("Zoom Dial", hold=True); time.sleep(3); tap("Duplicate"); shot("copy", 6); tab(2); shot("after", 3)
elif part == "band2":
    tab(1); time.sleep(3); tap("Zoom Dial", hold=True); time.sleep(3); tap("Install on Band"); shot("not_set_up", 4); tap("Allow Nearby Devices"); shot("asks", 4); tap("Allow"); shot("allowed", 3)
    tap("Enter the Key"); time.sleep(3); tap("32 digits and letters a to f"); time.sleep(1); sh("shell", "input", "text", "ff112233445566778899aabbccddeeff"); time.sleep(2); tap("Save"); shot("pending", 3)
    tap("Install Zoom Dial"); shot("wrong_key", 6); tap("My Band", last=True); time.sleep(3); tap("Sign In with Xiaomi"); shot("sign_in", 14)
elif part == "band7":
    sh("shell", "pm", "grant", "com.facet.band", "android.permission.BLUETOOTH_CONNECT"); tab(3); time.sleep(3); tap("My Band"); time.sleep(4)
    tap("Enter the Key"); time.sleep(3); tap("32 digits and letters a to f"); time.sleep(1); sh("shell", "input", "text", "00112233445566778899aabbccddeeff"); time.sleep(2); tap("Save"); time.sleep(2)
    tap("Show Its Faces"); shot("on_band7", 6); back(); tab(1); shot("library", 4); at(0.18, 0.4); shot("open", 8); button(); shot("aod", 4); button(); time.sleep(2)
    tab(1); time.sleep(3); at(0.5, 0.4); shot("open2", 8); tab(1); time.sleep(3); sh("shell", "input", "swipe", "130", "640", "130", "640", "900"); time.sleep(3); tap("Install on Band"); shot("sending", 0.2); shot("installed", 12); tap("Done")
elif part == "signin":
    tab(3); time.sleep(3); tap("My Band"); time.sleep(3); tap("Sign In with Xiaomi"); shot("s15", 15); shot("s30", 13); at(0.4, 0.408); time.sleep(3); sh("shell", "input", "text", "test"); shot("typing", 4); back(); back(); shot("back", 3)
elif part == "community":
    tab(1); time.sleep(3); tap("Store"); time.sleep(14); shot("chips", 2); tap("Community"); shot("community", 8); tap("Glacier Classic"); shot("detail", 8); tap("Get"); shot("got", 16); button(); shot("aod", 4); tab(1); time.sleep(3); shot("added", 4)
elif part == "astrobox":
    tab(1); time.sleep(3); tap("Store"); time.sleep(12); tap("AstroBox"); shot("astrobox", 12); swipe(360, 1200, 360, 700, 300); shot("tiles", 10); tap("Keycaps"); shot("detail", 10); swipe(600, 800, 100, 800, 300); shot("more", 8); tap("Get It on GitHub"); shot("github", 14)
    back(); time.sleep(2); shot("back", 2); back(); time.sleep(2); swipe(360, 1200, 360, 500, 300); shot("scrolled", 3); swipe(360, 500, 360, 1300, 300); swipe(360, 500, 360, 1300, 300); time.sleep(1); tap("Search the Store"); sh("shell", "input", "text", "anatomy"); time.sleep(3); back(); shot("search", 2); tap("X-Ray Wrist Anatomy"); shot("locked", 9)
elif part == "store7":
    tab(1); time.sleep(3); tap("Store"); time.sleep(12); tap("Your Band"); time.sleep(2); tap("Band 7"); shot("store7", 6); at(0.18, 0.52); shot("detail", 6); tap("Get"); shot("got", 14); button(); shot("aod", 4)
elif part == "store":
    tab(1); shot("faces", 3); tap("Store"); shot("store", 12); at(0.5, 0.78); shot("both", 6); tap("Close"); time.sleep(2); at(0.82, 0.78); shot("detail", 6); tap("Get"); shot("getting", 1); shot("got", 14); tab(1); time.sleep(3)
    for _ in range(3): swipe(360, 1250, 360, 450, 400); time.sleep(1)
    shot("wide", 6); at(0.5, 0.45); shot("wide_detail", 5); back()
    tab(1); shot("store_after", 4); swipe(360, 1250, 360, 350, 300); shot("store_scrolled", 5)
elif part == "faces":
    tab(1); shot("faces", 4)
    p = find("Zoom Dial")
    if p: swipe(p[0], p[1] - 150, p[0], p[1] - 150, 900); shot("menu", 3); back(); at(p[0] / 720, (p[1] - 150) / 1600); shot("opened", 7)
    # a zip with a face in it, opened from another app
    b = bytearray(open("app/src/main/assets/faces/ZoomDial.bin", "rb").read()); b[0x68:0x74] = b"Zipped Face\0"
    with zipfile.ZipFile("t.zip", "w") as z: z.writestr("x/watchface.bin", bytes(b)); z.writestr("notes.txt", "hi")
    sh("push", "t.zip", "/sdcard/Download/My Face.zip")
    sh("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary"); time.sleep(3)
    q = sh("shell", "content", "query", "--uri", "content://media/external/file", "--projection", "_id:_display_name"); m = re.search(r"_id=(\d+), _display_name=My Face\.zip", q)
    if m:
        print(sh("shell", "am", "start", "-a", "android.intent.action.VIEW", "-t", "application/zip", "-d", f"content://media/external/file/{m[1]}", "--grant-read-uri-permission", "-n", "com.facet.band/.MainActivity"))
        shot("zip", 3); shot("zip_later", 8); tab(1); shot("faces_after", 4)
    else: print("no media id", q[-300:])
elif part == "settings":
    tab(3); shot("settings", 4); tap("Own Accent Colour"); shot("accent", 4); at(0.78, 0.60); shot("accent_picked", 2); back(); shot("accent_on", 2); tap("Case and Strap"); shot("look", 4); tap("Orange"); tap("Silver"); back(); swipe(360, 1200, 360, 400, 400); shot("settings2", 3)
    tap("Updates"); shot("updates", 3); tap("Check Now"); shot("checked", 8); back(); tab(0); shot("home_silver", 6); tab(2); swipe(360, 1300, 360, 900, 500); shot("data", 5)
else:
    at(0.5, 0.093); shot("inspect", 6); at(0.5, 0.145); shot("console", 4); at(0.8, 0.145); shot("files", 4); at(0.3, 0.212); shot("file", 25); back(); at(0.3, 0.274); shot("picture", 7)
print("bad messages:", len(re.findall(r"E Facet ", sh("logcat", "-d"))))
print("crashes:", len(re.findall("FATAL EXCEPTION", sh("logcat", "-d"))))
