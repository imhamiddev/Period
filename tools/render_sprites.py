#!/usr/bin/env python3
"""Renders the 3D pieces of the home from CC0 models (Kenney "Furniture Kit", glb) into isometric PNG sprites that the app
draws with its own projection (HouseSprites.kt).  Needs: pip install trimesh pyrender pillow numpy  (headless: PYOPENGL_PLATFORM=egl).

    PYOPENGL_PLATFORM=egl python3 tools/render_sprites.py /path/to/glb-dir

The camera is the app's view: azimuth 45 degrees, elevation 30 degrees (2:1 dimetric), one world cell = A_REF px across.
Models: https://github.com/shorepine/kenney (3d/furniture, mirror of kenney.nl Furniture Kit, license CC0).
"""
import json, os, sys, pathlib, math
os.environ.setdefault("PYOPENGL_PLATFORM", "egl")
import numpy as np, trimesh, pyrender
from PIL import Image

root = pathlib.Path(__file__).resolve().parent.parent
glb_dir = pathlib.Path(sys.argv[1])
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
MAP = {k: v for k, v in MAP.items() if v}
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


def render(model, h_cells, w, d, rot):
    sc = trimesh.load(str(glb_dir / f"{model}.glb"), force="scene")
    b = sc.bounds; c = (b[0] + b[1]) / 2
    sc.apply_transform(trimesh.transformations.translation_matrix([-c[0], -b[0][1], -c[2]]))
    sc.apply_transform(trimesh.transformations.rotation_matrix(math.radians(-rot), [0, 1, 0]))
    b = sc.bounds
    dw, dd = (d, w) if rot in (90, 270) else (w, d)
    ex, ey, ez = b[1] - b[0]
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


meta = {}
for base, (model, h, tint) in sorted(MAP.items()):
    w, d = dims[base]
    entry = {"model": model, "tint": tint, "r": {}}
    for rot in (0, 90, 180, 270):
        im = render(model, h, w, d, rot)
        if tint: im = gray(im)
        bb = im.getbbox()
        if not bb: continue
        crop = im.crop(bb)
        crop.save(out_dir / f"{base}_{rot}.png", optimize=True)
        entry["r"][str(rot)] = [SIZE // 2 - bb[0], SIZE // 2 - bb[1], crop.width, crop.height]   # anchor (ground centre) inside the png
    meta[base] = entry
    print(base, model, w, d, "tint" if tint else "")
(out_dir / "sprites.json").write_text(json.dumps({"aref": A_REF, "license": "CC0 1.0, Kenney Furniture Kit (kenney.nl)", "bases": meta}, separators=(",", ":")))
print(len(meta), "bases")
