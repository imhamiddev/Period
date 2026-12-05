#!/usr/bin/env python3
"""Downloads Poly Haven models (https://polyhaven.com, license CC0, scanned / modelled at film quality) as glTF with their textures.

Run it on your own computer (the build sandbox cannot reach polyhaven.com):

    python tools/fetch_polyhaven.py --out polyhaven_models                       # the default categories, 1k textures
    python tools/fetch_polyhaven.py --list                                       # only print the categories and how many models each has
    python tools/fetch_polyhaven.py --cats furniture,decor --res 2k --limit 40   # fewer models, sharper textures

Result: <out>/<id>/<id>.gltf (+ .bin and textures) and <out>/index.json (name, categories, tags, real size of every model).
Zip the folder and upload it to the chat, then tools/render_blender.py turns the models into the shop's sprites.
Already downloaded files are skipped, so it can be run again after an interruption.
"""
import argparse, json, pathlib, sys, time, urllib.request

API = "https://api.polyhaven.com"
HEAD = {"User-Agent": "period-asset-fetch/1.0"}
DEFAULT_CATS = "furniture,decor,plants,food,lighting,electronics,containers,appliances,kitchen,bathroom,toys,sports,musical,garden,outdoor"


def get(url):
    for k in range(4):
        try:
            return json.load(urllib.request.urlopen(urllib.request.Request(url, headers=HEAD), timeout=60))
        except Exception as e:
            if k == 3: raise
            time.sleep(2 * (k + 1))


def save(url, dest):
    if dest.exists() and dest.stat().st_size > 0: return
    dest.parent.mkdir(parents=True, exist_ok=True)
    for k in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=HEAD), timeout=120) as r, open(dest, "wb") as f:
                while chunk := r.read(1 << 16): f.write(chunk)
            return
        except Exception as e:
            if k == 3: raise
            time.sleep(2 * (k + 1))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="polyhaven_models")
    ap.add_argument("--cats", default=DEFAULT_CATS, help="comma separated Poly Haven model categories")
    ap.add_argument("--res", default="1k", help="texture resolution: 1k, 2k, 4k")
    ap.add_argument("--limit", type=int, default=0, help="at most this many models (0 = all)")
    ap.add_argument("--list", action="store_true")
    ap.add_argument("--links", metavar="FILE.md", help="do not download: write a markdown list with the page and the direct glTF link of every model")
    a = ap.parse_args()

    cats = get(f"{API}/categories/models")
    if a.list:
        for name, n in sorted(cats.items(), key=lambda kv: -kv[1]): print(f"{name:24s} {n}")
        return
    out = pathlib.Path(a.out)
    if not a.links: out.mkdir(parents=True, exist_ok=True)
    index = json.loads((out / "index.json").read_text()) if (out / "index.json").exists() else {}
    wanted = {}
    for c in a.cats.split(","):
        c = c.strip()
        if c not in cats:
            print(f"(no such category: {c} - run with --list)", file=sys.stderr); continue
        wanted.update(get(f"{API}/assets?t=models" + ("" if c == "all" else f"&c={c}")))   # "all" = no category filter
    ids = sorted(wanted)
    if a.limit: ids = ids[:a.limit]
    print(len(ids), "models")
    if a.links:
        lines = ["# Poly Haven models (CC0)", ""]
        for mid in ids:
            info = wanted[mid]
            try: g = get(f"{API}/files/{mid}")["gltf"][a.res]["gltf"]["url"]
            except Exception: g = ""
            lines.append(f"- [{info.get('name', mid)}](https://polyhaven.com/a/{mid})" + (f" - [glTF {a.res}]({g})" if g else ""))
        pathlib.Path(a.links).write_text("\n".join(lines) + "\n"); print("wrote", a.links); return
    for n, mid in enumerate(ids, 1):
        info = wanted[mid]
        try:
            files = get(f"{API}/files/{mid}")
            g = files["gltf"][a.res]["gltf"]
            save(g["url"], out / mid / f"{mid}.gltf")
            for rel, inc in g.get("include", {}).items(): save(inc["url"], out / mid / rel)
        except Exception as e:
            print(f"[{n}/{len(ids)}] {mid}: skipped ({e})", file=sys.stderr); continue
        index[mid] = {"name": info.get("name"), "categories": info.get("categories"), "tags": info.get("tags"), "dimensions_mm": info.get("dimensions")}
        (out / "index.json").write_text(json.dumps(index, ensure_ascii=False, indent=1))
        print(f"[{n}/{len(ids)}] {mid}", flush=True)


main()
