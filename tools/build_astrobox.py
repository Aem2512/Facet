"""Builds store/astrobox.json: links to the free faces that makers share through AstroBox (github.com/AstralSightStudios/AstroBox-Repo).

Nothing of theirs is copied: the page names each face and its maker in English, links to the file in the maker's own repository and shows the maker's own preview pictures from there.
Left out: paid ones, tools and games, anime and other people's game characters (owner's choice, "-" in the list), and faces locked for AstroBox's own app, which nobody can install from GitHub. English names and descriptions: store/astrobox_en.tsv.
  python tools/build_astrobox.py      needs a signed-in gh; lists new free faces that have no English line yet
"""
import collections, csv, io, json, os, re, subprocess, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor
HERE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "store")
DEV = [("xmb11", "band10"), ("xmb11nfc", "band10"), ("xmb10", "band10"), ("xmb10nfc", "band10"), ("o66", "band10"), ("o66nfc", "band10"), ("xmb9", "band9"), ("n66", "band9"),
       ("n66nfc", "band9"), ("xmb10p", "band10pro"), ("xmb9p", "band9pro"), ("n67", "band9pro")]
KINDS = {"D": "Clocks and Designs", "M": "Moving", "P": "Photos and Pictures", "A": "Anime and Games"}


def gh(*a):
    return subprocess.run(["gh", "api", *a], capture_output=True, text=True, encoding="utf-8", check=True).stdout


def ask(rows, part):
    q = "{" + " ".join(f'r{j}:repository(owner:{json.dumps(x["repo_owner"])},name:{json.dumps(x["repo_name"])}){{{part(x)}}}' for j, x in enumerate(rows)) + "}"
    p = subprocess.run(["gh", "api", "graphql", "-f", "query=" + q], capture_output=True, text=True, encoding="utf-8")   # a repository that is gone is an error, the others still come
    if not p.stdout.startswith("{"):
        raise SystemExit("GitHub didn't answer: " + (p.stderr or p.stdout)[:300])
    return json.loads(p.stdout)["data"]


def batches(l, n=25):
    return [l[i:i + n] for i in range(0, len(l), n)]


def head(url):
    for _ in range(3):
        try:
            return urllib.request.urlopen(urllib.request.Request(url, headers={"Range": "bytes=0-3"}), timeout=20).read(4)
        except Exception:
            pass
    return b""


en = {}
for l in open(os.path.join(HERE, "astrobox_en.tsv"), encoding="utf-8"):
    f = l.rstrip("\n").split("\t")
    en[f[0]] = f[1:]
index = gh("-H", "Accept: application/vnd.github.raw", "repos/AstralSightStudios/AstroBox-Repo/contents/index_v2.csv")
rows = [x for x in csv.DictReader(io.StringIO(index)) if x["restype"] == "watchface" and not x["paid_type"] and any(v in dict(DEV) for v in x["devices"].split(";"))]


def manifests(b):
    d = ask(b, lambda x: f'a:object(expression:"{x["repo_commit_hash"]}:manifest_v2.json"){{... on Blob{{text}}}} b:object(expression:"{x["repo_commit_hash"]}:manifest.json"){{... on Blob{{text}}}} c:object(expression:"{x["repo_commit_hash"]}"){{oid}}')
    for j, x in enumerate(b):
        r = d.get(f"r{j}")
        x["m"] = json.loads((r["a"] or r["b"])["text"], strict=False) if r and (r["a"] or r["b"]) else None
        x["oid"] = r and r["c"] and r["c"]["oid"]


def sizes(b):
    d = ask(b, lambda x: " ".join(f'{k}:object(expression:{json.dumps(x["oid"] + ":" + f)}){{... on Blob{{byteSize}}}}' for k, f in x["f"].items()))
    for j, x in enumerate(b):
        x["f"] = {k: (f, (d[f"r{j}"][k] or {}).get("byteSize") or 0) for k, f in x["f"].items()}


known = [x for x in rows if x["id"] in en and en[x["id"]][0] != "-"]
new = [x for x in rows if x["id"] not in en]
with ThreadPoolExecutor(4) as ex:
    list(ex.map(manifests, batches(known)))
    for x in known:
        dl, x["f"] = (x["m"] or {}).get("downloads") or {}, {}
        for k, d in DEV:
            v = dl.get(k)
            if d not in x["f"] and isinstance(v, dict) and re.search(r"\.(bin|face)$", v.get("file_name") or "", re.I):
                x["f"][d] = re.sub(r"^\./", "", v["file_name"])
    known = [x for x in known if x["f"] and x["oid"]]
    list(ex.map(sizes, batches(known)))
    for x in known:                                                                           # the maker's pictures: the big one first, then up to five more
        i = x["m"]["item"]
        p = i.get("preview") or []
        l = [i.get("cover") or x["cover"], *([p] if isinstance(p, str) else p), i.get("icon") or x["icon"]]
        l = [re.sub(r"^\./", "", q) for q in l if isinstance(q, str) and re.search(r"\.(png|jpe?g|webp|gif)$", q, re.I) and "://" not in q]
        x["keep"], x["f"] = x["f"], {f"p{n}": q for n, q in enumerate(dict.fromkeys(l))}
    list(ex.map(sizes, batches(known, 6)))
    for x in known:
        l = [f for f, n in x["f"].values() if 0 < n < 3 * 2 ** 20]
        x["pics"], x["f"] = (l[:-1][:6] or l), x["keep"]                                      # the last one is the small icon: only if there is nothing else
todo = [(x, k) for x in known for k in x["f"]]
with ThreadPoolExecutor(10) as ex:
    heads = list(ex.map(lambda t: head(f'https://raw.githubusercontent.com/{t[0]["repo_owner"]}/{t[0]["repo_name"]}/{t[0]["oid"]}/{urllib.parse.quote(t[0]["f"][t[1]][0])}'), todo))
for x in known:
    x["locked"] = {}
for (x, k), h in zip(todo, heads):
    if h != b"\x5a\xa5\x34\x12" or x["f"][k][1] < 2000:
        f = x["f"].pop(k)
        if len(h) == 4 and f[1] > 2000 and h[:1] != b"<" and h[:2] != b"PK":
            x["locked"][k] = f

out = []
for x in reversed(known):                                                                     # the newest first
    if not x["f"]:                                                                            # locked for AstroBox's app: no use here
        continue
    kind, name, about, *flag = en[x["id"]]
    own = [a["name"].strip() for a in (x["m"]["item"].get("author") or []) if isinstance(a, dict) and a.get("name")]
    plain = [a for a in own if a.isascii() and not a.startswith("bandbbs_")]
    o = dict(id="ab-" + x["id"], name=name, original=x["name"], maker=", ".join(plain) if plain and len(plain) == len(own) else x["repo_owner"], kind=KINDS[kind], about=about,
             repo=x["repo_owner"] + "/" + x["repo_name"], commit=x["oid"], pics=x["pics"], files=[dict(dev=k, path=f, size=n) for k, (f, n) in x["f"].items()])
    if own and not (plain and len(plain) == len(own)):
        o["maker_own"] = ", ".join(a for a in own if not a.startswith("bandbbs_")) or None
        if not o["maker_own"]:
            del o["maker_own"]
    if "partial" in flag:
        o["partial"] = True
    out.append(o)
out.sort(key=lambda o: list(KINDS.values()).index(o["kind"]))
json.dump(dict(faces=out), open(os.path.join(HERE, "astrobox.json"), "w", encoding="utf-8", newline="\n"), ensure_ascii=False, separators=(",", ":"))
print(len(out), "faces,", sum("locked" in o for o in out), "locked,", dict(collections.Counter(f["dev"] for o in out for f in o["files"])), os.path.getsize(os.path.join(HERE, "astrobox.json")), "bytes")
for x in new:
    print("no English yet:", x["id"], x["name"], x["repo_owner"] + "/" + x["repo_name"])
