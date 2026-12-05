#!/usr/bin/env python3
"""Renders the 3D pieces of the home from CC0 models (Kenney "Furniture Kit", glb) into isometric PNG sprites that the app
draws with its own projection (HouseSprites.kt).  Needs: pip install trimesh pyrender pillow numpy  (headless: PYOPENGL_PLATFORM=egl).

    PYOPENGL_PLATFORM=egl python3 tools/render_sprites.py /path/to/glb-dir

The camera is the app's view: azimuth 45 degrees, elevation 30 degrees (2:1 dimetric), one world cell = A_REF px across.
Models: https://github.com/shorepine/kenney (3d/<kit>/*.glb, a mirror of kenney.nl, license CC0). glb-dir holds one folder per kit
(furniture, nature, food, holiday, cube-pets, ...) with each kit's Textures/colormap.png beside the models.

Which model draws which base: the first shop below (MAP, furniture kit) and supabase/house_models.py (UPGRADE + NEW).
Resumable: bases that already have a sprite are skipped (--all renders everything again); --part i/n renders every n-th base,
--merge writes sprites.json from the pictures that exist.
"""
import json, os, sys, pathlib, math, argparse
os.environ.setdefault("PYOPENGL_PLATFORM", "egl")
import numpy as np, trimesh, pyrender
from PIL import Image

root = pathlib.Path(__file__).resolve().parent.parent
ap = argparse.ArgumentParser()
ap.add_argument("glb_dir")
ap.add_argument("--all", action="store_true")
ap.add_argument("--part", default="0/1")
ap.add_argument("--merge", action="store_true")
args = ap.parse_args()
glb_dir = pathlib.Path(args.glb_dir)
sys.path.insert(0, str(root / "supabase"))
import house_models
out_dir = root / "app/src/main/assets/house/sprites"
out_dir.mkdir(parents=True, exist_ok=True)
A_REF = 96                       # px per cell along the screen x axis (same as the app's Proj.a)
SS = 2                           # supersampling
SIZE = 640                       # final canvas
cat = json.load(open(root / "app/src/main/assets/house/catalog.json"))

# app base -> (kenney model, height in cells, tintable)
MAP = {
    "sofa": ("loungeSofa", 0.95, True), "bed": ("bedDouble", 0.8, True), "armchair": ("loungeChair", 0.95, True),
    "desk_chair": ("chairDesk", 1.05, True), "beanbag": None,
    "bookshelf": ("bookcaseClosed", 1.9, False), "desk": ("desk", 0.95, False), "dining_table": ("table", 0.95, False),
    "chair_wood": ("chair", 1.0, False), "coffee_table": ("tableCoffee", 0.55, False), "tv_stand": ("cabinetTelevision", 0.8, False),
    "fridge": ("kitchenFridge", 2.0, False), "nightstand": ("sideTableDrawers", 0.8, False), "floor_lamp": ("lampRoundFloor", 1.9, False),
    "plant_big": ("pottedPlant", 1.5, False), "plant_small": ("plantSmall1", 0.7, False), "counter": ("kitchenCabinet", 1.0, False),
    "wardrobe": ("bookcaseClosedDoors", 2.1, False),
    "r_toilet": ("toilet", 0.85, False), "r_bathtub": ("bathtub", 0.7, False), "r_sink": ("kitchenSink", 1.0, False),
    "r_pedestal_sink": ("bathroomSink", 1.0, False), "r_shower": ("shower", 2.1, False), "r_stove": ("kitchenStove", 1.0, False),
    "r_washer": ("washer", 1.0, False), "r_fridge_double": ("kitchenFridgeLarge", 2.1, False), "r_side_table": ("sideTable", 0.7, False),
    "r_table_lamp": ("lampRoundTable", 0.8, False), "r_bar_stool": ("stoolBar", 1.0, False), "r_table_round": ("tableRound", 0.95, False),
    "r_coffee_round": ("tableCoffeeGlass", 0.55, False), "r_tv_floor": ("televisionModern", 0.9, False), "r_speaker": ("speaker", 1.1, False),
    "r_bench": ("bench", 0.7, False), "r_dresser": ("cabinetBedDrawer", 0.9, False), "r_island": ("kitchenBar", 1.0, False),
    "r_coat_stand": ("coatRackStanding", 2.0, False), "r_computer_desk": ("desk", 0.95, False), "r_ottoman": ("loungeSofaOttoman", 0.55, True),
    "r_cabinet_tall": ("bookcaseClosedDoors", 2.0, False), "r_hutch": ("bookcaseClosedWide", 1.7, False), "r_gaming_desk": ("deskCorner", 0.95, False),
    "r_bath_vanity": ("bathroomCabinetDrawer", 0.9, False), "r_vanity": ("bathroomCabinet", 0.9, False), "r_kitchen_cart": ("kitchenCabinetDrawer", 0.9, False),
    "r_fan": ("ceilingFan", 1.0, False), "r_basket": ("cardboardBoxOpen", 0.5, True), "r_toy_box": ("cardboardBoxClosed", 0.6, True),
    "r_table_long": ("tableCloth", 0.95, False), "r_kids_table": ("tableCross", 0.7, True), "r_chair_cushion": ("chairCushion", 1.0, True),
    "rug_round": ("rugRound", 0.05, True), "rug_rect": ("rugRectangle", 0.05, True), "r_rug_oval": ("rugRounded", 0.05, True),
    "r_doormat": ("rugDoormat", 0.05, True), "r_mat_bath": ("rugDoormat", 0.05, True),
}
MAP = {k: ("furniture/" + v[0], v[1], "nt" if v[2] else "n") for k, v in MAP.items() if v}
for k, (mod, h, fl) in house_models.UPGRADE.items(): MAP[k] = (mod, h, fl)
for (id_, mod, _n, _c, _s, _w, _d, h, _p, fl) in house_models.NEW: MAP[id_] = (mod, h, fl)
dims = {}
for it in cat["items"]:
    if it["kind"] in ("floor", "rug") and it["b"] in MAP: dims.setdefault(it["b"], (it["w"], it["d"]))
MAP = {k: v for k, v in MAP.items() if k in dims}


def view_pose():
    az, el = math.radians(45), math.radians(30)
    eye = np.array([math.cos(el) * math.sin(az), math.sin(el), math.cos(el) * math.cos(az)]) * 20.0   # +x, +z, up
    f = -eye / np.linalg.norm(eye)
    up = np.array([0, 1, 0.0]); s = np.cross(f, up); s /= np.linalg.norm(s); u = np.cross(s, f)
    m = np.eye(4); m[:3, 0] = s; m[:3, 1] = u; m[:3, 2] = -f; m[:3, 3] = eye
    return m


POSE = view_pose()
PXU = A_REF * math.sqrt(2)          # px per world unit in the view plane
r = pyrender.OffscreenRenderer(SIZE * SS, SIZE * SS)


def render(model, h_cells, w, d, rot, uniform=False):
    sc = trimesh.load(str(glb_dir / f"{model}.glb"), force="scene")
    for g in sc.geometry.values():      # bake the colormap texture into vertex colours (Kenney pieces are flat colours; avoids GL texture uploads)
        if getattr(g.visual, "kind", "") == "texture":
            g.visual = g.visual.to_color()
    b = sc.bounds; c = (b[0] + b[1]) / 2
    sc.apply_transform(trimesh.transformations.translation_matrix([-c[0], -b[0][1], -c[2]]))
    sc.apply_transform(trimesh.transformations.rotation_matrix(math.radians(-rot), [0, 1, 0]))
    b = sc.bounds
    dw, dd = (d, w) if rot in (90, 270) else (w, d)
    ex, ey, ez = b[1] - b[0]
    if uniform:     # organic pieces (trees, animals, food): keep the proportions, fit inside the footprint and the height
        k = min(dw * 0.94 / ex, h_cells * 1.1 / ey, dd * 0.94 / ez)
        S = np.diag([k, k, k, 1.0])
    else:
        S = np.diag([dw * 0.94 / ex, h_cells * 1.1 / ey, dd * 0.94 / ez, 1.0])
    sc.apply_transform(S)
    b = sc.bounds; c = (b[0] + b[1]) / 2
    sc.apply_transform(trimesh.transformations.translation_matrix([-c[0], -b[0][1], -c[2]]))
    scene = pyrender.Scene.from_trimesh_scene(sc, bg_color=[0, 0, 0, 0], ambient_light=[0.42, 0.40, 0.44])
    half = SIZE / 2 / PXU
    scene.add(pyrender.OrthographicCamera(xmag=half, ymag=half, znear=0.1, zfar=60), pose=POSE)
    for dirv, inten in (((-0.55, -1.0, -0.25), 1.5), ((0.9, -0.3, -0.5), 0.5)):
        z = -np.array(dirv); z /= np.linalg.norm(z)
        x = np.cross([0, 1, 0], z); x /= np.linalg.norm(x); y = np.cross(z, x)
        m = np.eye(4); m[:3, 0] = x; m[:3, 1] = y; m[:3, 2] = z
        scene.add(pyrender.DirectionalLight(color=[1, 0.97, 0.93], intensity=inten), pose=m)
    col, _ = r.render(scene, flags=pyrender.RenderFlags.RGBA)
    im = Image.fromarray(col, "RGBA").resize((SIZE, SIZE), Image.LANCZOS)
    return im       # the footprint centre on the ground is at the image centre


def gray(im):
    a = np.asarray(im).astype(np.float32)
    lum = (0.299 * a[..., 0] + 0.587 * a[..., 1] + 0.114 * a[..., 2])
    op = a[..., 3] > 200
    ref = np.percentile(lum[op], 99) if op.any() else 255
    v = np.clip(lum / max(ref, 1) * 255 * 0.98, 0, 255)
    a[..., 0] = a[..., 1] = a[..., 2] = v
    return Image.fromarray(a.astype(np.uint8), "RGBA")


meta_dir = root / "tools" / ".sprite_meta"
meta_dir.mkdir(exist_ok=True)
sprites_json = out_dir / "sprites.json"
old = json.loads(sprites_json.read_text()) if sprites_json.exists() else {"bases": {}}

if not args.merge:
    i, n = (int(x) for x in args.part.split("/"))
    todo = [b for b in sorted(MAP) if args.all or b not in old["bases"]]
    todo = [b for k, b in enumerate(todo) if k % n == i]
    for base in todo:
        if (meta_dir / f"{base}.json").exists() and not args.all: continue
        model, h, flags = MAP[base]
        tint = "t" in flags; uniform = "n" not in flags
        w, d = dims[base]
        entry = {"model": model, "tint": tint, "h": h, "r": {}}
        for rot in (0, 90, 180, 270):
            im = render(model, h, w, d, rot, uniform)
            if tint: im = gray(im)
            bb = im.getbbox()
            if not bb: continue
            crop = im.crop(bb)
            crop.save(out_dir / f"{base}_{rot}.png", optimize=True)
            entry["r"][str(rot)] = [SIZE // 2 - bb[0], SIZE // 2 - bb[1], crop.width, crop.height]   # anchor (ground centre) inside the png
        (meta_dir / f"{base}.json").write_text(json.dumps(entry, separators=(",", ":")))
        print(base, model, w, d, "tint" if tint else "", flush=True)

# sprites.json = what was there + every freshly rendered base (pieces that left the shop are dropped)
meta = {}
for base in sorted(MAP):
    f = meta_dir / f"{base}.json"
    if f.exists(): meta[base] = json.loads(f.read_text())
    elif base in old["bases"]:
        e = dict(old["bases"][base]); e.setdefault("h", MAP[base][1]); meta[base] = e
sprites_json.write_text(json.dumps({"aref": A_REF, "license": "CC0 1.0, Kenney game assets (kenney.nl): Furniture, Nature, Food, Holiday, Cube Pets, Mini Arcade, Mini Market, Fantasy Town, Graveyard, Survival kits", "bases": meta}, separators=(",", ":")))
print(len(meta), "bases")
