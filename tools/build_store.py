"""Builds the Store's catalog: store/catalog.json, store/p/*.webp and the folder of files to
upload to the release that serves them. Only faces whose license allows sharing go in here.

python tools/build_store.py <watchfaces clone> <folder with b10 b9 b10pro b9pro> <own.json> <previews.mjs output> <upload folder> <release tag>
"""
import datetime, glob, hashlib, json, os, re, shutil, sys
from pathlib import Path
from PIL import Image

wf, faces, own, raw, up, tag = sys.argv[1:]
ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "store"
PIC = OUT / "p"
BASE = f"https://github.com/Aem2512/Facet/releases/download/{tag}/"
DEVICES = [dict(id="band10", name="Band 10 / 11", w=212, h=520, r=106), dict(id="band9", name="Band 9", w=192, h=490, r=96),
           dict(id="band7", name="Band 7", w=192, h=490, r=96),
           dict(id="band10pro", name="Band 10 Pro", w=336, h=480, r=48), dict(id="band9pro", name="Band 8 Pro / 9 Pro", w=336, h=480, r=48)]
# art inside belongs to others, or the maker only allows personal use
LEAVE_OUT = {"flappy-bird"}

def entry_file(path, dev, url, label=None):
    b = Path(path).read_bytes()
    assert b[:4] in (b"\x5a\xa5\x34\x12", b"PK\x03\x04"), path
    e = dict(dev=dev, url=url, size=len(b), sha256=hashlib.sha256(b).hexdigest())
    if label:
        e["label"] = label
    return e

def webp(im, name, w):
    im = im.convert("RGB")
    im.resize((w, round(im.height * w / im.width)), Image.LANCZOS).save(PIC / name, quality=84, method=6)
    return "p/" + name

shutil.rmtree(PIC, ignore_errors=True)
PIC.mkdir(parents=True)
shutil.rmtree(up, ignore_errors=True)
os.makedirs(up)
out = []
for o in json.load(open(own, encoding="utf-8")):
    out.append(dict(id=o["id"], name=o["name"], author=o.get("author", "Emre"), author_url=o.get("author_url", "https://github.com/Aem2512"), license=o.get("license", "GPL-3.0"),
                    source=o.get("source", "https://github.com/Aem2512/ZoomDial"), category=o["category"], description=o["description"],
                    pic=webp(Image.open(o["pic"]), o["id"] + ".webp", 212),
                    **({"pic_aod": webp(Image.open(o["pic_aod"]), o["id"] + "_aod.webp", 212)} if o.get("pic_aod") else {}),      # only for its own always-on screen
                    files=[entry_file(f["path"], f.get("dev", "band10"), f["url"], f.get("label")) for f in o["files"]]))
for o in json.load(open(own, encoding="utf-8")):
    for f in o["files"]:
        if f.get("upload"):
            shutil.copy(f["path"], Path(up, f["url"].rsplit("/", 1)[1]))
n = 0
for d in sorted(Path(wf, "faces").iterdir(), key=lambda p: json.loads((p / "face.json").read_text(encoding="utf-8")).get("order", 999)):
    if d.name in LEAVE_OUT:
        continue
    j = json.loads((d / "face.json").read_text(encoding="utf-8"))
    r = glob.glob(f"{raw}/{d.name}_band10.*.rgba")[0]
    w, h = map(int, re.search(r"\.(\d+)x(\d+)\.rgba$", r).groups())
    e = dict(id=d.name, name=j["name"], author=j["author"], author_url=j["author_url"], license="MIT",
             source="https://github.com/hassan-xsf/watchfaces", category=j["category"], description=j["description"], made_for="pro",      # its designs are for 336 x 480; narrow screens get them squeezed
             pic=webp(Image.frombytes("RGBA", (w, h), open(r, "rb").read()), d.name + ".webp", 212),
             pic_pro=webp(Image.open(d / "preview.png"), d.name + "_pro.webp", 260), files=[])
    for dev, folder in (("band10", "b10"), ("band9", "b9"), ("band10pro", "b10pro"), ("band9pro", "b9pro")):
        name = f"{d.name}_{dev}.face"
        src = Path(faces, folder, name)
        shutil.copy(src, Path(up, name))
        e["files"].append(entry_file(src, dev, BASE + name))
        n += 1
    out.append(e)
cat = dict(version=1, updated=datetime.date.today().isoformat(), devices=DEVICES, faces=out)
(OUT / "catalog.json").write_text(json.dumps(cat, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
print(len(out), "faces,", n, "files to upload,", round(sum(p.stat().st_size for p in PIC.iterdir()) / 1e6, 2), "MB of previews,", (OUT / "catalog.json").stat().st_size, "bytes of catalog")
