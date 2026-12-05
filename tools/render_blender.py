#!/usr/bin/env python3
"""Cycles renderer for the shop's high quality pieces (Blender as a Python module, `bpy`).

  python render_blender.py model.glb out_prefix w d h [n] [rot,rot,...]

Writes <out_prefix>_<rot>.png (640 x 640, transparent, the footprint centre on the image centre, same camera as render_sprites.py:
azimuth 45, elevation 30, 96 px per cell).  n = non-uniform fit to the footprint, otherwise the proportions are kept.
"""
import sys, math, bpy, mathutils

SIZE, A_REF, SS, SAMPLES = 640, 96, 2, 64
PXU = A_REF * math.sqrt(2)

def build(glb, w, d, h, rot, nonuniform):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=glb)
    objs = [o for o in bpy.context.scene.objects if o.type == "MESH"]
    root = bpy.data.objects.new("root", None); bpy.context.scene.collection.objects.link(root)
    for o in bpy.context.scene.objects:
        if o.parent is None and o is not root: o.parent = root
    bpy.context.view_layer.update()
    def bounds():
        mn = mathutils.Vector((1e9,) * 3); mx = mathutils.Vector((-1e9,) * 3)
        for o in objs:
            for c in o.bound_box:
                v = o.matrix_world @ mathutils.Vector(c)
                mn = mathutils.Vector(map(min, mn, v)); mx = mathutils.Vector(map(max, mx, v))
        return mn, mx
    mn, mx = bounds(); ex, ey, ez = mx - mn          # blender axes: x, y (depth), z (up)
    dw, dd = (d, w) if rot in (90, 270) else (w, d)   # footprint after the rotation
    # fit is computed on the unrotated model: its x/y extents map onto the rotated footprint
    fx, fy = (dd, dw) if rot in (90, 270) else (dw, dd)
    fx, fy = (w, d)
    if nonuniform: s = (w * 0.94 / ex, d * 0.94 / ey, h * 1.1 / ez)
    else:
        k = min(w * 0.94 / ex, d * 0.94 / ey, h * 1.1 / ez); s = (k, k, k)
    root.scale = s
    bpy.context.view_layer.update()
    mn, mx = bounds(); c = (mn + mx) / 2
    root.location = (-c.x, -c.y, -mn.z)
    bpy.context.view_layer.update()
    # spin the whole piece around the footprint centre
    pivot = bpy.data.objects.new("pivot", None); bpy.context.scene.collection.objects.link(pivot)
    root.parent = pivot; pivot.rotation_euler = (0, 0, math.radians(rot))
    return pivot

def scene_setup():
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    sc.cycles.samples = SAMPLES; sc.cycles.use_denoising = True; sc.cycles.device = "CPU"
    sc.render.film_transparent = True
    sc.render.resolution_x = sc.render.resolution_y = SIZE * SS
    sc.render.image_settings.file_format = "PNG"; sc.render.image_settings.color_mode = "RGBA"
    sc.view_settings.view_transform = "AgX" if "AgX" in [i.identifier for i in sc.view_settings.bl_rna.properties["view_transform"].enum_items] else "Filmic"
    w = bpy.data.worlds.new("w"); w.use_nodes = True; sc.world = w
    bg = w.node_tree.nodes["Background"]; bg.inputs[0].default_value = (0.92, 0.95, 1.0, 1); bg.inputs[1].default_value = 0.9   # soft sky
    sun = bpy.data.lights.new("sun", "SUN"); sun.energy = 3.5; sun.angle = math.radians(8); sun.color = (1.0, 0.96, 0.9)
    so = bpy.data.objects.new("sun", sun); bpy.context.scene.collection.objects.link(so)
    so.rotation_euler = (math.radians(50), math.radians(8), math.radians(-35))
    cam = bpy.data.cameras.new("cam"); cam.type = "ORTHO"; cam.ortho_scale = SIZE / PXU
    co = bpy.data.objects.new("cam", cam); bpy.context.scene.collection.objects.link(co)
    az, el = math.radians(45), math.radians(30)
    eye = mathutils.Vector((math.cos(el) * math.sin(az), -math.cos(el) * math.cos(az), math.sin(el))) * 30
    co.location = eye
    co.rotation_euler = (-eye).to_track_quat("-Z", "Y").to_euler()
    sc.camera = co

def main():
    glb, prefix = sys.argv[1], sys.argv[2]
    w, d, h = float(sys.argv[3]), float(sys.argv[4]), float(sys.argv[5])
    nonuniform = len(sys.argv) > 6 and sys.argv[6] == "n"
    rots = [int(x) for x in sys.argv[7].split(",")] if len(sys.argv) > 7 else [0, 90, 180, 270]
    for rot in rots:
        build(glb, w, d, h, rot, nonuniform)
        scene_setup()
        bpy.context.scene.render.filepath = f"{prefix}_{rot}_big.png"
        bpy.ops.render.render(write_still=True)
        from PIL import Image
        Image.open(f"{prefix}_{rot}_big.png").resize((SIZE, SIZE), Image.LANCZOS).save(f"{prefix}_{rot}.png")

main()
