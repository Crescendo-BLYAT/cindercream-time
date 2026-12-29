"""Renders the radio's parts in Blender: real materials, one camera and one set of lamps.

    blender -b --python render_radio.py -- <texture folder> <font folder> <output folder> [part ...]

Textures are CC0 from polyhaven.com (rosewood_veneer1, hessian_230, dark_wood; *_2k.jpg).
One Blender unit is 100 px of the finished picture.
"""
import math
import os
import random
import sys

import bmesh
import bpy
from mathutils import Vector

argv = sys.argv[sys.argv.index("--") + 1:]
TEX, FONTS, OUT = argv[0], argv[1], argv[2]
WANTED = set(argv[3:])
os.makedirs(OUT, exist_ok=True)


# ---------- scene ----------

def reset(w, h, samples=96, transparent=True):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    s = bpy.context.scene
    s.render.engine = "CYCLES"
    prefs = bpy.context.preferences.addons["cycles"].preferences
    try:
        prefs.compute_device_type = "HIP"
        prefs.get_devices()
        for d in prefs.devices:
            d.use = True
        s.cycles.device = "GPU"
    except Exception as e:
        print("no GPU", e)
    s.cycles.samples = samples
    s.cycles.use_denoising = True
    s.render.resolution_x, s.render.resolution_y = w, h
    s.render.film_transparent = transparent
    s.render.image_settings.file_format = "PNG"
    s.render.image_settings.color_mode = "RGBA" if transparent else "RGB"
    s.view_settings.view_transform = "AgX"
    s.view_settings.look = "AgX - Medium High Contrast"
    cam = bpy.data.cameras.new("cam")
    cam.type = "ORTHO"
    cam.ortho_scale = max(w, h) / 100
    o = bpy.data.objects.new("cam", cam)
    o.location = (0, 0, 40)
    s.collection.objects.link(o)
    s.camera = o
    world = bpy.data.worlds.new("w")
    s.world = world
    world.use_nodes = True
    bg = world.node_tree.nodes["Background"]
    bg.inputs["Color"].default_value = (0.55, 0.42, 0.30, 1)
    bg.inputs["Strength"].default_value = 0.45


def sun(strength=2.6, angle=(-38, -32, 0), color=(1, 0.93, 0.82), soft=25):
    light = bpy.data.lights.new("sun", "SUN")
    light.energy, light.color, light.angle = strength, color, math.radians(soft)
    o = bpy.data.objects.new("sun", light)
    o.rotation_euler = [math.radians(a) for a in angle]
    bpy.context.scene.collection.objects.link(o)


def area(loc, power, size, color=(1, 0.9, 0.75)):
    light = bpy.data.lights.new("area", "AREA")
    light.energy, light.color, light.size = power, color, size
    o = bpy.data.objects.new("area", light)
    o.location = loc
    o.rotation_euler = Vector(loc).to_track_quat("Z", "Y").to_euler()
    bpy.context.scene.collection.objects.link(o)


def point(loc, power, color, radius=0.1):
    light = bpy.data.lights.new("p", "POINT")
    light.energy, light.color, light.shadow_soft_size = power, color, radius
    o = bpy.data.objects.new("p", light)
    o.location = loc
    # seen only by what it lights, never as a ball of its own
    o.visible_camera = o.visible_transmission = o.visible_glossy = False
    bpy.context.scene.collection.objects.link(o)


def curved(m, fy, ay, fx=0.0, ax=0.0, phase=0.0):
    """Lets a flat polished face mirror like a gently rolled one, so light slides across it."""
    n, link = m.node_tree.nodes, m.node_tree.links.new
    geo = n.new("ShaderNodeNewGeometry")
    xyz = n.new("ShaderNodeSeparateXYZ")
    link(geo.outputs["Position"], xyz.inputs[0])

    def wave(axis, f, a, shift):
        arg = n.new("ShaderNodeMath")
        arg.operation = "MULTIPLY_ADD"
        arg.inputs[1].default_value, arg.inputs[2].default_value = f, shift
        link(xyz.outputs[axis], arg.inputs[0])
        sine = n.new("ShaderNodeMath")
        sine.operation = "SINE"
        link(arg.outputs[0], sine.inputs[0])
        amp = n.new("ShaderNodeMath")
        amp.operation = "MULTIPLY"
        amp.inputs[1].default_value = a
        link(sine.outputs[0], amp.inputs[0])
        return amp.outputs[0]

    tilt = n.new("ShaderNodeCombineXYZ")
    link(wave("X", fx, ax, 0.6), tilt.inputs["X"])
    link(wave("Y", fy, ay, phase), tilt.inputs["Y"])
    add_ = n.new("ShaderNodeVectorMath")
    link(geo.outputs["Normal"], add_.inputs[0])
    link(tilt.outputs[0], add_.inputs[1])
    unit = n.new("ShaderNodeVectorMath")
    unit.operation = "NORMALIZE"
    link(add_.outputs[0], unit.inputs[0])
    link(unit.outputs[0], n["Principled BSDF"].inputs["Normal"])
    return m


def studio(strength=1.0):
    """Something for polished metal to mirror: bright softboxes and dark floor, seen only in reflections."""
    bpy.context.scene.view_settings.view_transform = "Khronos PBR Neutral"
    bpy.context.scene.view_settings.look = "None"
    w = bpy.context.scene.world
    n, link = w.node_tree.nodes, w.node_tree.links.new
    flat = n["Background"]
    coord = n.new("ShaderNodeTexCoord")

    def blob(direction, tight, color, power):
        dot = n.new("ShaderNodeVectorMath")
        dot.operation = "DOT_PRODUCT"
        dot.inputs[1].default_value = Vector(direction).normalized()
        link(coord.outputs["Generated"], dot.inputs[0])
        lo = n.new("ShaderNodeMapRange")
        lo.interpolation_type = "SMOOTHSTEP"
        lo.inputs["From Min"].default_value, lo.inputs["From Max"].default_value = tight - 0.06, tight + 0.04
        lo.inputs["To Max"].default_value = power
        link(dot.outputs["Value"], lo.inputs["Value"])
        e = n.new("ShaderNodeBackground")
        e.inputs["Color"].default_value = (*color, 1)
        link(lo.outputs["Result"], e.inputs["Strength"])
        return e.outputs["Background"]

    def plus(a, b):
        m = n.new("ShaderNodeAddShader")
        link(a, m.inputs[0])
        link(b, m.inputs[1])
        return m.outputs["Shader"]

    base = n.new("ShaderNodeBackground")
    base.inputs["Color"].default_value = (0.30, 0.19, 0.11, 1)
    base.inputs["Strength"].default_value = 0.5
    env = base.outputs["Background"]
    for d, tight, color, power in (
            ((-0.45, 0.62, 0.64), 0.90, (1.0, 0.90, 0.68), 4.0),   # key softbox, upper left
            ((0.05, 0.28, 0.96), 0.965, (1.0, 0.86, 0.55), 2.6),   # overhead glint
            ((0.85, -0.15, 0.50), 0.93, (1.0, 0.75, 0.45), 2.5),   # warm strip, right
            ((-0.2, -0.85, 0.48), 0.90, (1.0, 0.70, 0.40), 2.0),   # table bounce
            ((-0.95, 0.05, 0.30), 0.95, (0.85, 0.90, 1.0), 3.0)):  # cool rim, left
        env = plus(env, blob(d, tight, color, power * strength))
    path = n.new("ShaderNodeLightPath")
    mix = n.new("ShaderNodeMixShader")
    link(path.outputs["Is Glossy Ray"], mix.inputs["Fac"])
    link(flat.outputs["Background"], mix.inputs[1])
    link(env, mix.inputs[2])
    link(mix.outputs["Shader"], n["World Output"].inputs["Surface"])


def render(name):
    bpy.context.scene.render.filepath = os.path.join(OUT, name + ".png")
    bpy.ops.render.render(write_still=True)
    print("RENDERED", name)


# ---------- materials ----------

def material(name, color=(0.5, 0.5, 0.5), rough=0.4, metal=0.0, coat=0.0, emit=None, strength=0.0, transmission=0.0, ior=1.45):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    b = m.node_tree.nodes["Principled BSDF"]
    b.inputs["Base Color"].default_value = (*color, 1)
    b.inputs["Roughness"].default_value = rough
    b.inputs["Metallic"].default_value = metal
    b.inputs["Coat Weight"].default_value = coat
    b.inputs["Coat Roughness"].default_value = 0.08
    b.inputs["Transmission Weight"].default_value = transmission
    b.inputs["IOR"].default_value = ior
    if emit:
        b.inputs["Emission Color"].default_value = (*emit, 1)
        b.inputs["Emission Strength"].default_value = strength
    return m


def bumpy(m, scale, strength, detail=4.0):
    n = m.node_tree.nodes
    noise = n.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = scale
    noise.inputs["Detail"].default_value = detail
    coord = n.new("ShaderNodeNewGeometry")
    bump = n.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = strength
    bump.inputs["Distance"].default_value = 0.05
    m.node_tree.links.new(coord.outputs["Position"], noise.inputs["Vector"])
    m.node_tree.links.new(noise.outputs["Fac"], bump.inputs["Height"])
    m.node_tree.links.new(bump.outputs["Normal"], n["Principled BSDF"].inputs["Normal"])
    return m


def textured(name, asset, scale, rough=None, coat=0.0, tint=(1, 1, 1), relief=0.6, turn=0.0):
    """A photographed surface laid flat on the XY plane, [scale] tiles per Blender unit."""
    m = material(name, coat=coat)
    n, link = m.node_tree.nodes, m.node_tree.links.new
    b = n["Principled BSDF"]
    geo = n.new("ShaderNodeNewGeometry")
    mapping = n.new("ShaderNodeMapping")
    mapping.inputs["Scale"].default_value = (scale, scale, scale)
    mapping.inputs["Rotation"].default_value = (0, 0, turn)
    link(geo.outputs["Position"], mapping.inputs["Vector"])

    def image(kind, data):
        t = n.new("ShaderNodeTexImage")
        t.image = bpy.data.images.load(os.path.join(TEX, f"{asset}_{kind}_2k.jpg"))
        if data:
            t.image.colorspace_settings.name = "Non-Color"
        link(mapping.outputs["Vector"], t.inputs["Vector"])
        return t

    mix = n.new("ShaderNodeMix")
    mix.data_type, mix.blend_type = "RGBA", "MULTIPLY"
    mix.inputs["Factor"].default_value = 1.0
    link(image("diff" if os.path.exists(os.path.join(TEX, asset + "_diff_2k.jpg")) else "albedo", False).outputs["Color"], mix.inputs["A"])
    mix.inputs["B"].default_value = (*tint, 1)
    link(mix.outputs["Result"], b.inputs["Base Color"])
    if rough is None:
        link(image("rough", True).outputs["Color"], b.inputs["Roughness"])
    else:
        b.inputs["Roughness"].default_value = rough
    normal = n.new("ShaderNodeNormalMap")
    normal.inputs["Strength"].default_value = relief
    link(image("nor_gl", True).outputs["Color"], normal.inputs["Color"])
    link(normal.outputs["Normal"], b.inputs["Normal"])
    return m


def aged(m, wear=1.0):
    """Decades on a shelf: tarnish gathers in the hollows and in blotches, the high points stay bright."""
    n, link = m.node_tree.nodes, m.node_tree.links.new
    b = n["Principled BSDF"]
    base = tuple(b.inputs["Base Color"].default_value)
    geo = n.new("ShaderNodeNewGeometry")

    def noise(scale, detail):
        t = n.new("ShaderNodeTexNoise")
        t.inputs["Scale"].default_value, t.inputs["Detail"].default_value = scale, detail
        link(geo.outputs["Position"], t.inputs["Vector"])
        return t.outputs["Fac"]

    def remap(source, lo, hi, a, z):
        r = n.new("ShaderNodeMapRange")
        r.inputs["From Min"].default_value, r.inputs["From Max"].default_value = lo, hi
        r.inputs["To Min"].default_value, r.inputs["To Max"].default_value = a, z
        link(source, r.inputs["Value"])
        return r.outputs["Result"]

    def math_(op, x, y):
        k = n.new("ShaderNodeMath")
        k.operation, k.use_clamp = op, True
        link(x, k.inputs[0])
        link(y, k.inputs[1])
        return k.outputs[0]

    ao = n.new("ShaderNodeAmbientOcclusion")
    ao.inputs["Distance"].default_value = 0.22
    hollows = remap(ao.outputs["AO"], 0.45, 0.95, 0.9 * wear, 0.0)
    blotch = remap(noise(1.7, 8.0), 0.48, 0.66, 0.0, 0.7 * wear)
    speck = remap(noise(11.0, 3.0), 0.62, 0.72, 0.0, 0.6 * wear)
    grime = math_("ADD", hollows, math_("ADD", blotch, speck))
    mix = n.new("ShaderNodeMix")
    mix.data_type = "RGBA"
    link(grime, mix.inputs["Factor"])
    mix.inputs["A"].default_value = base
    mix.inputs["B"].default_value = (0.10, 0.055, 0.022, 1)
    link(mix.outputs["Result"], b.inputs["Base Color"])
    rough = b.inputs["Roughness"].default_value
    link(remap(grime, 0.0, 1.0, rough, min(rough + 0.35, 0.8)), b.inputs["Roughness"])
    return m


def brass(rough=0.16):
    return aged(bumpy(material("brass", (0.70, 0.47, 0.19), rough, 1.0), 60, 0.03))


def bakelite(color=(0.045, 0.016, 0.008)):
    return bumpy(material("bakelite", color, 0.22, 0.0, coat=0.6), 25, 0.025)


# ---------- shapes ----------

def add(obj, mat=None, smooth=True):
    bpy.context.scene.collection.objects.link(obj)
    if mat:
        obj.data.materials.append(mat)
    if smooth and obj.type == "MESH":
        for p in obj.data.polygons:
            p.use_smooth = True
    return obj


def rounded_outline(w, h, r, steps=24):
    pts = []
    for cx, cy, a0 in ((w / 2 - r, h / 2 - r, 0), (-w / 2 + r, h / 2 - r, 90), (-w / 2 + r, -h / 2 + r, 180), (w / 2 - r, -h / 2 + r, 270)):
        for i in range(steps + 1):
            a = math.radians(a0 + 90 * i / steps)
            pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts


def slab(w, h, r, z0, z1, mat, bevel=0.1, name="slab", loc=(0, 0)):
    bm = bmesh.new()
    verts = [bm.verts.new((x, y, z0)) for x, y in rounded_outline(w, h, max(r, 0.001))]
    face = bm.faces.new(verts)
    res = bmesh.ops.extrude_face_region(bm, geom=[face])
    bmesh.ops.translate(bm, verts=[v for v in res["geom"] if isinstance(v, bmesh.types.BMVert)], vec=(0, 0, z1 - z0))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    o = add(bpy.data.objects.new(name, me), mat, smooth=False)
    o.location = (loc[0], loc[1], 0)
    if bevel:
        mod = o.modifiers.new("bevel", "BEVEL")
        mod.width, mod.segments, mod.limit_method, mod.angle_limit = bevel, 6, "ANGLE", math.radians(40)
        mod.harden_normals = False
        for p in me.polygons:
            p.use_smooth = True
    return o


def tube_path(points, radius, mat, cyclic=True, name="tube", res=8):
    cu = bpy.data.curves.new(name, "CURVE")
    cu.dimensions, cu.bevel_depth, cu.bevel_resolution, cu.use_fill_caps = "3D", radius, res, True
    sp = cu.splines.new("POLY")
    sp.points.add(len(points) - 1)
    for p, q in zip(sp.points, points):
        p.co = (*q, 1)
    sp.use_cyclic_u = cyclic
    return add(bpy.data.objects.new(name, cu), mat)


def lathe(profile, mat, segments=128, name="lathe", loc=(0, 0, 0), ripple=None):
    """Turns a (radius, height) outline about the Z axis."""
    bm = bmesh.new()
    rings = []
    for k in range(segments):
        a = 2 * math.pi * k / segments
        ring = []
        for i, (r, z) in enumerate(profile):
            rr = r + (ripple(i, k) if ripple else 0)
            ring.append(bm.verts.new((rr * math.cos(a), rr * math.sin(a), z)))
        rings.append(ring)
    for k in range(segments):
        a, b = rings[k], rings[(k + 1) % segments]
        for i in range(len(profile) - 1):
            bm.faces.new((a[i], b[i], b[i + 1], a[i + 1]))
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    o = add(bpy.data.objects.new(name, me), mat)
    o.location = loc
    mod = o.modifiers.new("split", "EDGE_SPLIT")
    mod.split_angle = math.radians(42)
    return o


def cylinder(r, depth, loc, mat, rot=(0, 0, 0), verts=48, bevel=0.02):
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=True, segments=verts, radius1=r, radius2=r, depth=depth)
    me = bpy.data.meshes.new("cyl")
    bm.to_mesh(me)
    bm.free()
    o = add(bpy.data.objects.new("cyl", me), mat)
    o.location, o.rotation_euler = loc, rot
    if bevel:
        mod = o.modifiers.new("bevel", "BEVEL")
        mod.width, mod.segments = bevel, 3
    return o


def sphere(r, loc, mat, scale=(1, 1, 1)):
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=48, v_segments=24, radius=r)
    me = bpy.data.meshes.new("s")
    bm.to_mesh(me)
    bm.free()
    o = add(bpy.data.objects.new("s", me), mat)
    o.location, o.scale = loc, scale
    return o


# ---------- parts ----------

def wood():
    """The cabinet's veneer under lacquer, big enough to crop for any screen."""
    reset(2048, 2048, 64, transparent=False)
    sun(2.2, (-32, -28, 0), soft=40)
    slab(21, 21, 0.01, -1, 0, textured("wood", "rosewood_veneer1", 0.075, rough=0.24, coat=0.7, tint=(0.95, 0.72, 0.6), relief=0.35), bevel=0)
    render("wood")


def cloth():
    """Speaker cloth: coarse weave, gold-brown, tiles of 512 px."""
    reset(1024, 1024, 64, transparent=False)
    sun(3.2, (-45, -35, 0))
    slab(11, 11, 0.01, -1, 0, textured("cloth", "hessian_230", 0.42, rough=0.85, tint=(0.72, 0.5, 0.27), relief=1.6), bevel=0)
    render("cloth")


def frame():
    """A brass bezel with nothing inside it; the app stretches its straight runs."""
    reset(480, 480)
    sun()
    area((-3, 4, 5), 120, 2)
    studio()
    m = brass(0.17)
    size, radius = 4.36, 0.72
    ring = [(x, y, 0.0) for x, y in rounded_outline(size, size, radius, 48)]
    tube_path(ring, 0.15, m)
    inner = [(x, y, -0.02) for x, y in rounded_outline(size - 0.42, size - 0.42, radius - 0.2, 48)]
    tube_path(inner, 0.055, m)
    render("frame")


def plate():
    """A brushed brass name plate with a screw at each end."""
    reset(960, 200)
    sun()
    area((-4, 3, 5), 150, 3)
    studio(0.8)
    m = material("brushed", (0.85, 0.60, 0.25), 0.24, 1.0)
    curved(m, 2.0, 0.09, 0.9, 0.05, 1.1)
    aged(m, 0.55)
    slab(9.3, 1.7, 0.3, -0.2, 0.0, m, bevel=0.09)
    for x, a in ((-4.25, 0.5), (4.25, -0.9)):
        cylinder(0.17, 0.08, (x, 0, 0.03), brass(0.08))
        slot = slab(0.27, 0.045, 0.01, 0.07, 0.085, material("slot", (0.05, 0.03, 0.01), 0.6), bevel=0, loc=(x, 0))
        slot.rotation_euler = (0, 0, a)
    render("plate")


def lever():
    """The handle of a slide lever: an old ivory knob on a brass collar, seen from above."""
    reset(320, 320, 128)
    sun(2.4)
    area((-3, 3, 5), 110, 2)
    studio(0.8)
    lathe([(1.52, -0.3), (1.55, 0.0), (1.46, 0.2), (1.25, 0.24), (1.2, 0.1)], brass(0.16))
    ivory = aged(bumpy(material("ivory", (0.80, 0.62, 0.35), 0.2, coat=0.6), 14, 0.03), 0.35)
    lathe([(1.22, 0.0), (1.2, 0.5), (1.05, 0.82), (0.72, 1.02), (0.36, 1.1), (0.0, 1.12)], ivory)
    render("lever")


def arc(cx, cy, r, a0, a1, n=64, z=0.0):
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / n)), cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / n)), z) for i in range(n + 1)]


def dialframe():
    """The bronze surround of the frequency window, a long oval with a hinge on top."""
    reset(1000, 720, 128)
    sun()
    area((-5, 4, 5), 260, 3)
    studio()
    m = brass(0.17)

    def oval(w, h, z, rad, mat):
        tube_path([(x, y - 0.12, z) for x, y in rounded_outline(w, h, h * 0.47, 48)], rad, mat)

    oval(9.5, 6.55, 0.0, 0.2, m)
    oval(9.06, 6.11, -0.04, 0.07, m)
    oval(9.82, 6.87, -0.14, 0.05, m)
    for x in (-0.55, 0.55):
        cylinder(0.2, 0.75, (x, 3.2, 0.12), m, (0, math.radians(90), 0), 32)
    slab(1.7, 0.42, 0.12, -0.1, 0.16, m, bevel=0.08, loc=(0, 3.16))
    cylinder(0.11, 0.1, (0, 3.16, 0.2), brass(0.1))
    for a in (35, 145, 215, 325):
        sphere(0.13, (4.5 * math.cos(math.radians(a)), 2.95 * math.sin(math.radians(a)) - 0.12, 0.17), m, (1, 1, 0.7))
    render("dialframe")


def grille():
    """Carved bronze fretwork for the speaker: a fan rising between two stems."""
    reset(720, 720, 128)
    bpy.context.scene.camera.data.ortho_scale = 6.6
    sun(2.8)
    area((-4, 4, 5), 220, 3)
    studio(0.8)
    m = brass(0.24)

    def line(pts, r=0.1, cyclic=False):
        tube_path(pts, r, m, cyclic=cyclic)

    base = -3.2
    for a in (30, 50, 70, 90, 110, 130, 150):
        c, sn = math.cos(math.radians(a)), math.sin(math.radians(a))
        reach = min(6.35 / sn, 3.25 / abs(c) if abs(c) > 1e-6 else 99)
        line([(0.9 * c, base + 0.9 * sn, 0.02), (reach * c, base + reach * sn, 0.02)], 0.075)
    for r in (0.9, 2.3, 4.2):
        pts = [p for p in arc(0, base, r, 0, 180) if abs(p[0]) <= 3.35]
        line(pts, 0.09)
    for side in (-1, 1):
        stem = [(side * (0.34 + 0.5 * math.sin(t / 40 * math.pi) ** 2 * (t / 40)), base + 6.4 * t / 40, 0.1) for t in range(41)]
        line(stem, 0.085)
        # curls where the stems open out, and a flower head on each side
        curl = [(side * (1.75 + (0.62 - 0.5 * t / 60) * math.cos(t / 60 * 9.0)), 1.55 + (0.62 - 0.5 * t / 60) * math.sin(t / 60 * 9.0), 0.14) for t in range(61)]
        line(curl, 0.08)
        for k in range(5):
            a = math.radians(k * 72 + 90)
            sphere(0.17, (side * 2.3 + 0.24 * math.cos(a), -1.25 + 0.24 * math.sin(a), 0.12), m, (1, 1, 0.55))
        sphere(0.13, (side * 2.3, -1.25, 0.2), m)
    lathe([(0.75, 0.0), (0.72, 0.18), (0.5, 0.28), (0.0, 0.3)], m, loc=(0, base + 0.05, 0))
    render("grille")


def ivorywork(down):
    """Old piano ivory: cream with fine lengthwise grain, yellowed where the light never reached."""
    m = material("ivory", (0.84, 0.72, 0.49) if not down else (0.72, 0.55, 0.31), 0.13, coat=1.0)
    n, link = m.node_tree.nodes, m.node_tree.links.new
    b = n["Principled BSDF"]
    base = tuple(b.inputs["Base Color"].default_value)
    geo = n.new("ShaderNodeNewGeometry")
    stretch = n.new("ShaderNodeMapping")
    stretch.inputs["Scale"].default_value = (0.5, 9.0, 1.0)
    link(geo.outputs["Position"], stretch.inputs["Vector"])
    grain = n.new("ShaderNodeTexNoise")
    grain.inputs["Scale"].default_value, grain.inputs["Detail"].default_value = 1.6, 4.0
    link(stretch.outputs["Vector"], grain.inputs["Vector"])
    ramp = n.new("ShaderNodeMapRange")
    ramp.inputs["From Min"].default_value, ramp.inputs["From Max"].default_value = 0.42, 0.62
    link(grain.outputs["Fac"], ramp.inputs["Value"])
    mix = n.new("ShaderNodeMix")
    mix.data_type = "RGBA"
    link(ramp.outputs["Result"], mix.inputs["Factor"])
    mix.inputs["A"].default_value = base
    mix.inputs["B"].default_value = (base[0] * 0.93, base[1] * 0.90, base[2] * 0.83, 1)
    link(mix.outputs["Result"], b.inputs["Base Color"])
    return m


def key(down):
    """An ivory piano key in a moulded gilt surround."""
    reset(360, 260, 128)
    sun(2.4, (-34, -26, 0))
    area((-3, 3, 5), 90, 2)
    studio(0.6)
    z = -0.12 if down else 0.14

    def ring(w, h, r, height, rad, mat):
        tube_path([(x, y, height) for x, y in rounded_outline(w, h, r, 24)], rad, mat)

    studio(0.4)
    slab(3.4, 2.4, 0.5, -0.6, -0.25, bakelite(), bevel=0.08)
    ring(3.26, 2.26, 0.48, -0.16, 0.12, brass(0.14))
    slab(2.9, 1.92, 0.38, -0.3, z + 0.3, curved(ivorywork(down), 2.6, 0.16, 0.9, 0.05, 0.6), bevel=0.3)
    ring(2.34, 1.36, 0.22, z + 0.3, 0.022, brass(0.12))
    render("key_down" if down else "key")


def wings():
    """The fluted mint band of a 1950s set: ribs drawn in at the middle, flaring to the sides."""
    reset(1000, 180, 128)
    sun(2.6)
    area((-5, 4, 5), 240, 3)
    studio(0.7)
    mint = aged(material("mint", (0.33, 0.62, 0.45), 0.18, coat=0.6), 0.3)
    gilt = brass(0.14)

    def run(y0, rad, mat, z=0.0):
        pts = [(-5.2 + 10.4 * t / 80, y0 * (0.30 + 0.70 * min(abs(-5.2 + 10.4 * t / 80) / 5, 1) ** 1.6), z) for t in range(81)]
        tube_path(pts, rad, mat, cyclic=False)

    bed = aged(material("bed", (0.20, 0.44, 0.31), 0.22, coat=0.6), 0.5)
    for i in range(23):
        run(-0.66 + 0.06 * i, 0.07, bed, -0.1)
    for i in range(6):
        run(-0.56 + 0.224 * i, 0.105 - 0.008 * abs(i - 2.5), mint, 0.04)
    for y in (-0.78, 0.78):
        run(y, 0.075, gilt, 0.05)
    render("wings")


def badge():
    """The maker's badge that pins the ribs together."""
    reset(300, 180, 160)
    sun(2.6)
    area((-3, 3, 5), 100, 2)
    studio()

    def ring(w, h, r, z, rad, mat):
        tube_path([(x, y, z) for x, y in rounded_outline(w, h, r, 32)], rad, mat)

    slab(2.7, 1.5, 0.6, -0.3, 0.05, bakelite((0.09, 0.015, 0.008)), bevel=0.08)
    ring(2.7, 1.5, 0.6, 0.08, 0.11, brass(0.14))
    ring(2.34, 1.16, 0.45, 0.08, 0.03, brass(0.12))
    cu = bpy.data.curves.new("mark", "FONT")
    cu.body = "C&C"
    cu.font = bpy.data.fonts.load(os.path.join(FONTS, "yellowtail.ttf"))
    cu.size, cu.align_x, cu.align_y = 1.05, "CENTER", "CENTER"
    cu.extrude, cu.offset, cu.bevel_depth = 0.05, 0.008, 0.012
    o = add(bpy.data.objects.new("mark", cu), brass(0.1))
    o.location = (0, 0.02, 0.12)
    render("badge")


def sprig():
    """A coffee branch inlaid in gilt wire: pointed leaves, veins and ripe beans."""
    reset(320, 720, 128)
    sun(2.6)
    area((-3, 3, 5), 140, 3)
    studio(0.8)
    gilt = brass(0.18)
    cherry = aged(material("cherry", (0.42, 0.07, 0.035), 0.16, coat=1.0), 0.25)

    def line(pts, r):
        tube_path([(x, y, z) for x, y, z in pts], r, gilt, cyclic=False)

    def stem(t):
        return Vector((0.35 * math.sin(t * 3.6) - 0.1 + 0.25 * t, -3.4 + 6.7 * t, 0.0))

    line([stem(i / 60) for i in range(61)], 0.055)

    def leaf(at, angle, long):
        d = Vector((math.cos(angle), math.sin(angle), 0))
        n = Vector((-d.y, d.x, 0))
        for side in (-1, 1):
            line([at + d * long * u / 24 + n * side * long * 0.27 * math.sin(math.pi * (u / 24) ** 0.8) for u in range(25)], 0.04)
        line([at + d * long * u / 24 for u in range(23)], 0.028)
        for u in (0.25, 0.45, 0.64):
            for side in (-1, 1):
                root = at + d * long * u
                line([root, root + d * long * 0.17 + n * side * long * 0.19], 0.018)

    for k, t in enumerate((0.08, 0.24, 0.42, 0.6, 0.76)):
        side = 1 if k % 2 else -1
        leaf(stem(t), math.pi / 2 - side * 0.82, 1.35 - 0.07 * k)
        for j, (dx, dy) in enumerate(((0.2, -0.05), (0.42, 0.12), (0.22, 0.26))):
            p = stem(t + 0.05)
            sphere(0.13, (p.x - side * dx, p.y + dy, 0.08), cherry)
    leaf(stem(1.0) + Vector((0, -0.05, 0)), math.pi / 2 - 0.15, 0.55)
    render("sprig")


def crest():
    """A half sunburst in gilt, for the head and foot of the cabinet."""
    reset(720, 250, 128)
    sun(2.6)
    area((-4, 3, 5), 180, 3)
    studio(0.8)
    gilt = brass(0.18)
    base = -1.1
    for k in range(13):
        a = math.radians(9 + k * 13.5)
        reach = 3.4 if k % 2 == 0 else 2.6
        c, sn = math.cos(a), math.sin(a)
        end = min(reach, 2.15 / sn)
        tube_path([(0.75 * c, base + 0.75 * sn, 0), (end * c, base + end * sn, 0)], 0.05 if k % 2 == 0 else 0.03, gilt, cyclic=False)
    for r in (0.5, 0.75):
        tube_path(arc(0, base, r, 0, 180), 0.055, gilt, cyclic=False)
    sphere(0.3, (0, base, 0.05), gilt, (1, 1, 0.6))
    tube_path([(-3.5, base, 0), (3.5, base, 0)], 0.045, gilt, cyclic=False)
    render("crest")


def taper(points, radii, mat, name="taper"):
    """A rod that swells and thins along its length, its ends closed."""
    cu = bpy.data.curves.new(name, "CURVE")
    cu.dimensions, cu.bevel_depth, cu.bevel_resolution, cu.use_fill_caps = "3D", 1.0, 6, True
    sp = cu.splines.new("POLY")
    sp.points.add(len(points) - 1)
    for p, q, r in zip(sp.points, points, radii):
        p.co, p.radius = (*q, 1), r
    return add(bpy.data.objects.new(name, cu), mat)


def corner():
    """A cast corner mount of scrolls, acanthus leaves and a shell, rounded to sit in the corner of the cabinet."""
    for name, sx, sy in (("corner_tl", 1, 1), ("corner_tr", -1, 1), ("corner_bl", 1, -1), ("corner_br", -1, -1)):
        reset(600, 600, 128)
        sun(2.4)
        area((-3, 3, 5), 130, 3)
        studio(0.8)
        gold = aged(bumpy(material("cast", (0.55, 0.36, 0.13), 0.27, 1.0), 26, 0.12), 1.15)

        # u runs along the edge, v down the side, both from the corner of the picture
        def at(u, v, z=0.0):
            return Vector((sx * (u - 3.0), sy * (3.0 - v), z))

        def flip(u, v):
            return (v, u)

        def same(u, v):
            return (u, v)

        def spline(pts, steps=20):
            """A smooth line through [pts] (Catmull-Rom)."""
            p = [pts[0]] + list(pts) + [pts[-1]]
            out = []
            for i in range(1, len(p) - 2):
                a_, b_, c_, d_ = (Vector(q) for q in p[i - 1:i + 3])
                for k in range(steps):
                    t = k / steps
                    out.append(0.5 * (2 * b_ + (c_ - a_) * t + (2 * a_ - 5 * b_ + 4 * c_ - d_) * t * t + (3 * b_ - a_ - 3 * c_ + d_) * t ** 3))
            out.append(Vector(pts[-1]))
            return out

        def rod(line, r0, r1, m, z=0.0):
            n = len(line) - 1
            taper([at(*m(q.x, q.y), z) for q in line], [r0 + (r1 - r0) * i / n for i in range(n + 1)], gold)

        def surface(rows, name):
            """A skin over a grid of points, given a little thickness downwards."""
            w = len(rows[0])
            verts = [p for row in rows for p in row]
            faces = []
            for i in range(len(rows) - 1):
                for j in range(w - 1):
                    k = i * w + j
                    faces.append((k, k + 1, k + w + 1, k + w))
            me = bpy.data.meshes.new(name)
            me.from_pydata(verts, [], faces)
            o = add(bpy.data.objects.new(name, me), gold)
            mod = o.modifiers.new("thick", "SOLIDIFY")
            mod.thickness, mod.offset = 0.06, 0.0

        def blade(pts, width, m, z=0.06, teeth=4, lift=0.2):
            """An acanthus leaf along a curving stalk: toothed edges, a midrib, veins, a tip that curls up."""
            line = spline([Vector(p) for p in pts], 24)
            n = len(line) - 1
            rows = []
            for i, q in enumerate(line):
                t = i / n
                d = line[min(i + 1, n)] - line[max(i - 1, 0)]
                side = Vector((-d.y, d.x)).normalized()
                scallop = 0.62 + 0.38 * abs(math.sin(math.pi * (t * teeth + 0.15))) ** 0.6
                w = width * math.sin(math.pi * min(t * 0.86 + 0.1, 1.0)) ** 0.7 * scallop * (1 - t ** 6)
                row = []
                for j in range(17):
                    c = j / 8 - 1
                    p = q + side * w * c - d.normalized() * 0.16 * c * c * (1 - t)
                    h = z + 0.13 * (1 - c * c) * math.sin(math.pi * min(t + 0.1, 1.0)) - 0.045 * math.cos(c * math.pi * 3) * abs(c) + 0.05 * (abs(c) < 0.06) + lift * t ** 4
                    row.append(at(*m(p.x, p.y), h))
                rows.append(row)
            surface(rows, "leaf")
            rod(line[:int(n * 0.85)], 0.045, 0.008, m, z + 0.14)

        def scroll(cu, cv, radius, start, turns, way, r, m, z, lead=()):
            """A C-scroll: a run of rod that winds in on itself to a button."""
            first = list(lead)
            for i in range(1, 40):
                t = i / 39
                a_ = start + way * turns * 2 * math.pi * t
                q = radius * (1 - 0.8 * t)
                first.append((cu + q * math.cos(a_), cv + q * math.sin(a_)))
            line = [Vector(p) for p in first]
            rod(line, r, r * 0.55, m, z)
            # a fine raised bead line along its back, as cast mounts have
            rod(line, r * 0.35, r * 0.2, m, z + r * 0.85)
            sphere(r * 1.25, at(*m(cu, cv), z + 0.04), gold, (1, 1, 0.8))

        def beads(line, m, count, size, z):
            for i in range(count):
                q = line[int(i / (count - 1) * (len(line) - 1))]
                sphere(size * (1 - 0.45 * i / count), at(*m(q.x, q.y), z), gold)

        for m in (same, flip):
            # the outer moulding: a heavy rail, a fine one inside it, beads between
            rail = spline([(1.1, 0.2), (2.4, 0.2), (3.6, 0.22), (4.7, 0.26), (5.55, 0.23)])
            rod(rail, 0.12, 0.04, m, 0.0)
            inner = spline([(1.5, 0.48), (2.6, 0.47), (3.6, 0.5), (4.3, 0.55)])
            rod(inner, 0.055, 0.03, m, 0.0)
            beads(spline([(1.55, 0.345), (2.8, 0.34), (4.2, 0.38)]), m, 17, 0.07, 0.04)
            # the great sweep that carries the arm, curling under at its end
            lead = [tuple(p) for p in spline([(0.85, 1.35), (1.35, 0.85), (2.1, 0.68), (2.85, 0.75)])]
            scroll(2.82, 1.18, 0.44, -math.pi / 2, 1.2, 1, 0.14, m, 0.13, lead)
            beads(spline([(1.2, 1.2), (1.6, 0.95), (2.2, 0.9), (2.55, 0.98)]), m, 11, 0.06, 0.16)
            # leaves springing off it, along the edge
            blade([(2.55, 0.72), (3.3, 0.52), (4.05, 0.62), (4.35, 1.05)], 0.4, m, 0.05)
            blade([(3.05, 1.0), (3.55, 1.18), (3.85, 1.5), (3.62, 1.75)], 0.25, m, 0.02, 3)
            blade([(3.75, 0.42), (4.55, 0.38), (5.2, 0.55), (5.3, 0.95)], 0.27, m, 0.08, 4, 0.14)
            blade([(4.85, 0.3), (5.4, 0.22), (5.88, 0.4)], 0.14, m, 0.1, 2, 0.05)
            scroll(4.72, 0.98, 0.25, -math.pi / 2, 1.15, 1, 0.06, m, 0.08, [(3.95, 0.55), (4.3, 0.68)])
            # leaves turning inwards beneath the shell
            blade([(1.3, 1.25), (1.85, 1.3), (2.25, 1.6), (2.2, 2.05)], 0.34, m, 0.08, 3)
            scroll(1.78, 1.72, 0.27, -math.pi / 2, 1.2, 1, 0.075, m, 0.14, [(1.1, 1.3), (1.45, 1.38)])

        # the rounded elbow of the moulding
        for r0, c, z in ((0.12, 1.1, 0.0), (0.05, 1.5, 0.0)):
            inset = 0.2 if r0 > 0.1 else 0.48
            rad = c - inset
            rod([Vector((c + rad * math.cos(a_), c + rad * math.sin(a_))) for a_ in (math.radians(180 + i * 3) for i in range(31))], r0, r0, same, z)

        # the shell: a ribbed fan opening towards the middle, its lip scalloped
        hinge = Vector((0.55, 0.55))
        rows = []
        for i in range(33):
            t = i / 32
            row = []
            for j in range(121):
                c = j / 60 - 1
                a_ = math.radians(45 + c * 88)
                rib = abs(math.sin(math.pi * (c * 5.5)))
                lip = 1.22 * (1 - 0.1 * c * c) * (1 + 0.075 * rib)
                q = hinge + Vector((math.cos(a_), math.sin(a_))) * (0.08 + (lip - 0.08) * t)
                h = 0.12 + 0.3 * math.sin(math.pi * (0.25 + 0.7 * t)) + 0.11 * rib * t ** 0.5 - 0.06 * t
                row.append(at(q.x, q.y, h))
            rows.append(row)
        surface(rows, "shell")
        sphere(0.27, at(0.57, 0.57, 0.36), gold, (1, 1, 0.75))
        sphere(0.11, at(0.57, 0.57, 0.6), gold)
        # a bud and a run of pearls down the diagonal
        blade([(1.45, 1.45), (1.9, 1.9), (2.35, 2.35)], 0.22, same, 0.05, 3, 0.1)
        render(name)


def valve(hot):
    """One valve standing in its alcove, cold or alight."""
    reset(480, 800, 160, transparent=False)
    sun(0.9, (-40, -30, 0))
    area((-4, 3, 6), 90, 2)
    area((4, -1, 3), 25, 2, (0.8, 0.85, 1.0))
    slab(6, 9, 0.01, -3.2, -2.8, textured("back", "dark_wood", 0.2, rough=0.35, coat=0.3, tint=(0.5, 0.3, 0.2)), bevel=0)

    # the camera looks straight down, so "up" for the valve is +Y
    upright = (math.radians(-90), 0, 0)

    def turned(profile, mat, y0=0.0, segs=96):
        o = lathe(profile, mat, segs, loc=(0, y0, 0))
        o.rotation_euler = upright
        return o

    studio(0.7)
    # socket and base
    turned([(0.0, 0.0), (2.0, 0.0), (2.05, 0.18), (1.95, 0.34), (1.62, 0.4), (0.0, 0.42)], brass(0.12), -3.75)
    turned([(0.0, 0.0), (1.42, 0.0), (1.48, 0.12), (1.45, 0.95), (1.34, 1.05), (0.0, 1.05)], bakelite((0.02, 0.012, 0.01)), -3.35)
    turned([(1.46, 0.0), (1.5, 0.06), (1.46, 0.12)], brass(0.08), -2.62)
    nickel = material("nickel", (0.42, 0.40, 0.37), 0.38, 1.0)
    dark = bumpy(material("plate", (0.13, 0.115, 0.105), 0.5, 0.9), 30, 0.05)
    mica = material("mica", (0.75, 0.68, 0.55), 0.3, 0.2)
    # support rods, mica spacers, anode plates
    for x in (-0.82, 0.82, -0.38, 0.38):
        cylinder(0.045, 4.9, (x, 0.05, -0.15), nickel, upright, 12)
    for y in (-1.6, 1.75):
        cylinder(1.12, 0.07, (0, y, 0), mica, upright, 8)
    for x in (-0.55, 0.55):
        o = slab(0.56, 2.9, 0.1, -0.35, 0.28, dark, bevel=0.1, loc=(x, 0.07))
        o.name = "anode"
    for i in range(9):
        slab(1.66, 0.028, 0.005, 0.3, 0.33, nickel, bevel=0, loc=(0, -1.18 + i * 0.31))
    # heater filament, visible between the plates
    heat = (1.0, 0.33, 0.045)
    wire = material("filament", (0.3, 0.12, 0.05), 0.4, 0.5, emit=heat if hot else None, strength=14 if hot else 0)
    # a coiled heater around its cathode sleeve
    pts = [(-0.19, -2.3, 0.45)]
    for i in range(14 * 24 + 1):
        t = i / 24
        pts.append((-0.19 * math.cos(2 * math.pi * t), -1.45 + t * 0.2, 0.45 + 0.19 * math.sin(2 * math.pi * t)))
    pts += [(-0.19, 1.55, 0.45), (0.0, 1.75, 0.45)]
    tube_path(pts, 0.024, wire, cyclic=False, res=4)
    tube_path([(0.0, 1.75, 0.45), (0.19, 1.55, 0.2), (0.19, -2.3, 0.2)], 0.024, wire, cyclic=False, res=4)
    cylinder(0.085, 3.0, (0, -0.05, 0.45), material("cathode", (0.25, 0.2, 0.16), 0.6, emit=(1.0, 0.22, 0.02) if hot else None, strength=3.5 if hot else 0), upright, 24)
    for y in (-1.62, 1.77):
        sphere(0.09, (0, y, 0.55), material("tip", (0.3, 0.1, 0.03), 0.4, emit=heat if hot else None, strength=4 if hot else 0))
    # silvered getter flash at the top
    cylinder(0.6, 0.05, (0, 2.3, 0), nickel, upright, 40)
    tube_path([(0.55 * math.cos(t / 48 * 6.283), 2.55, 0.55 * math.sin(t / 48 * 6.283)) for t in range(48)], 0.05, nickel)
    if hot:
        for y in (-1.0, 0.0, 1.0):
            point((0, y, 0.75), 9, (1.0, 0.45, 0.12), 0.25)
        point((0, -0.2, -1.8), 120, (1.0, 0.4, 0.1), 0.6)
        point((0, -2.0, 1.4), 25, (1.0, 0.45, 0.15), 0.3)
    # the envelope
    glass = material("glass", (1.0, 0.96, 0.9), 0.015, transmission=1.0, ior=1.45)
    prof = [(1.36, 0.0), (1.4, 0.4), (1.52, 1.2), (1.55, 3.6), (1.45, 4.55), (1.14, 5.25), (0.66, 5.65), (0.22, 5.82), (0.14, 6.05), (0.0, 6.12)]
    inner = [(max(r - 0.04, 0), z - 0.03) for r, z in reversed(prof)]
    turned(prof + inner, glass, -2.55, 128)
    render("valve_hot" if hot else "valve_cold")


def bean():
    reset(160, 200, 96)
    sun(3.2)
    area((-2, 2, 3), 50, 1)
    roast = bumpy(material("roast", (0.075, 0.028, 0.009), 0.3, coat=0.3), 9, 0.12)
    sphere(1.0, (0, 0, 0), roast, (0.68, 0.9, 0.45))
    crease = [(0.13 * math.sin(t / 30 * 6.283), -0.82 + 1.64 * t / 30, 0.45 * math.sqrt(max(1 - ((-0.82 + 1.64 * t / 30) / 0.9) ** 2, 0)) - 0.02) for t in range(31)]
    tube_path(crease, 0.045, material("crease", (0.008, 0.003, 0.001), 0.7), cyclic=False)
    render("bean")


def words(name, text, font, size, w, h, extrude):
    reset(w, h, 96)
    sun(3.0, (-40, -30, 0))
    area((-6, 3, 5), 420, 4)
    area((5, 2, 3), 160, 3)
    area((0, -5, 4), 120, 6, (1, 0.7, 0.4))
    studio()
    cu = bpy.data.curves.new(name, "FONT")
    cu.body = text
    cu.font = bpy.data.fonts.load(os.path.join(FONTS, font))
    cu.size, cu.align_x, cu.align_y = size, "CENTER", "CENTER"
    cu.extrude, cu.offset = extrude, size * 0.004
    o = add(bpy.data.objects.new(name, cu), None)
    bpy.context.view_layer.update()
    # one solid piece of brass: overlapping letters are welded, then rounded off
    me = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    bpy.data.objects.remove(o)
    o = add(bpy.data.objects.new(name, me), aged(curved(material("letters", (0.95, 0.66, 0.24), 0.16, 1.0), 4.2, 0.22, 2.3, 0.10), 0.5))
    weld = o.modifiers.new("weld", "REMESH")
    weld.mode, weld.voxel_size, weld.use_smooth_shade = "VOXEL", 0.012, True
    soft = o.modifiers.new("soft", "SMOOTH")
    soft.factor, soft.iterations = 0.6, 14
    bpy.context.view_layer.update()
    # fit the letters to the picture
    fit = min((w / 100 - 0.3) / o.dimensions.x, (h / 100 - 0.3) / o.dimensions.y)
    o.scale = (fit, fit, fit)
    bpy.context.view_layer.update()
    corners = [o.matrix_world @ Vector(c) for c in o.bound_box]
    o.location.x -= (max(c.x for c in corners) + min(c.x for c in corners)) / 2
    o.location.y -= (max(c.y for c in corners) + min(c.y for c in corners)) / 2
    render(name)


PARTS = {
    "corner": corner,
    "wood": wood, "cloth": cloth, "frame": frame, "plate": plate, "lever": lever, "sprig": sprig, "crest": crest, "wings": wings, "badge": badge, "dialframe": dialframe, "grille": grille,
    "key": lambda: key(False), "key_down": lambda: key(True),
    "valve_cold": lambda: valve(False), "valve_hot": lambda: valve(True), "bean": bean,
    "script": lambda: words("script", "Cinder&Cream", "yellowtail.ttf", 2.0, 1200, 330, 0.09),
    "time": lambda: words("time", "TIME", "limelight.ttf", 2.0, 520, 260, 0.11),
}
for part, make in PARTS.items():
    if not WANTED or part in WANTED:
        make()
