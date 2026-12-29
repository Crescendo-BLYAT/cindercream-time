"""The radio's face, rendered in layers for the apps. 1 unit = 100 px of the 2000x1440 (desktop and tablet)
or, with PHONE=1, 1080x2400 (phone) picture.
    python dial.py && blender -b --factory-startup --python-exit-code 1 --python scene.py -- <scale percent> <samples> <out folder> [pass ...]
then  python pack.py  turns the out folders into the apps' pictures and RadioPlates.kt."""
import math, os, random, sys
HERE = os.path.dirname(os.path.abspath(__file__))
import bpy, bmesh
from mathutils import Vector, Matrix

ARGS = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
PCT, SAMPLES, OUT = int(ARGS[0]), int(ARGS[1]), os.path.abspath(ARGS[2])
ONLY = ARGS[3:]
TEX, FONTS = os.path.join(HERE, "tex"), os.path.join(HERE, "fonts")
SERIF = os.path.join(FONTS, "LiberationSerif-Bold.ttf")
random.seed(11)

# the parts library of the repo's render script (materials, shapes); its part list is not run
src = open(os.path.join(HERE, "parts.py"), encoding="utf-8").read()
lib = src[src.index("# ---------- materials"):src.index("# ---------- parts")]
lib += src[src.index("def arc(cx"):src.index("def dialframe")]
lib += src[src.index("def taper(points"):src.index("def corner()")]
lib += src[src.index("def ivorywork"):src.index("def key(down)")]
def curved_of(): return src[src.index("def curved("):src.index("def studio(")]
exec(curved_of() + lib)

def X(x): return (x - 1000) / 100
def Y(y): return (720 - y) / 100
def P(x, y, z=0.0): return (X(x), Y(y), z)

bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.engine = "CYCLES"
try:
    if os.environ.get("RT_CPU"): raise RuntimeError("asked to stay on the processor")
    prefs = bpy.context.preferences.addons["cycles"].preferences
    prefs.compute_device_type = "HIP"; prefs.get_devices()
    for d_ in prefs.devices: d_.use = d_.type == "HIP"
    if any(d_.use for d_ in prefs.devices): scene.cycles.device = "GPU"
    print("RENDER DEVICE", scene.cycles.device, [d_.name for d_ in prefs.devices if d_.use])
except Exception as e:
    print("RENDER DEVICE CPU", e)
scene.cycles.samples = SAMPLES
scene.cycles.use_adaptive_sampling = True
scene.cycles.adaptive_threshold = 0.02
scene.cycles.use_denoising = True
scene.cycles.max_bounces = 8
scene.cycles.sample_clamp_indirect = 6
W_, H_ = (1080, 2400) if os.environ.get("PHONE") else (2000, 1440)
scene.render.resolution_x, scene.render.resolution_y = W_, H_
scene.render.resolution_percentage = PCT
scene.view_settings.view_transform = "Khronos PBR Neutral"
scene.view_settings.exposure = -0.3

# a long lens, so the sides of things show a little and the layout stays where the app taps it
cam = bpy.data.cameras.new("cam"); cam.lens = 3600 / 24.0 if os.environ.get("PHONE") else 180; cam.sensor_width = 36
co = bpy.data.objects.new("cam", cam); co.location = (0, 0, 100); scene.collection.objects.link(co); scene.camera = co

# ---------- light: one warm lamp, upper left, in a dim room ----------
world = bpy.data.worlds.new("w"); scene.world = world; world.use_nodes = True
n, link = world.node_tree.nodes, world.node_tree.links.new
flat = n["Background"]
flat.inputs["Color"].default_value = (0.20, 0.15, 0.12, 1); flat.inputs["Strength"].default_value = 0.27
coord = n.new("ShaderNodeTexCoord")
def blob(d, tight, color, power):
    dot = n.new("ShaderNodeVectorMath"); dot.operation = "DOT_PRODUCT"; dot.inputs[1].default_value = Vector(d).normalized()
    link(coord.outputs["Generated"], dot.inputs[0])
    lo = n.new("ShaderNodeMapRange"); lo.interpolation_type = "SMOOTHSTEP"
    lo.inputs["From Min"].default_value, lo.inputs["From Max"].default_value = tight - 0.12, tight + 0.06
    lo.inputs["To Max"].default_value = power
    link(dot.outputs["Value"], lo.inputs["Value"])
    e = n.new("ShaderNodeBackground"); e.inputs["Color"].default_value = (*color, 1)
    link(lo.outputs["Result"], e.inputs["Strength"])
    return e.outputs["Background"]
env = n.new("ShaderNodeBackground"); env.inputs["Color"].default_value = (0.16, 0.10, 0.06, 1); env = env.outputs["Background"]
for d, tight, color, power in (((-0.50, 0.55, 0.66), 0.90, (1.0, 0.92, 0.76), 6.0),   # the lamp
                               ((-0.15, 0.20, 0.97), 0.95, (1.0, 0.88, 0.66), 1.4),
                               ((0.80, -0.10, 0.55), 0.92, (1.0, 0.72, 0.45), 1.0),
                               ((0.10, -0.85, 0.50), 0.88, (0.9, 0.55, 0.30), 0.9)):
    s = n.new("ShaderNodeAddShader"); link(env, s.inputs[0]); link(blob(d, tight, color, power), s.inputs[1]); env = s.outputs["Shader"]
path = n.new("ShaderNodeLightPath"); mix = n.new("ShaderNodeMixShader")
link(path.outputs["Is Glossy Ray"], mix.inputs["Fac"]); link(flat.outputs["Background"], mix.inputs[1]); link(env, mix.inputs[2])
link(mix.outputs["Shader"], n["World Output"].inputs["Surface"])

sl = bpy.data.lights.new("sun", "SUN"); sl.energy, sl.color, sl.angle = 2.15, (1.0, 0.92, 0.82), math.radians(6)
so = bpy.data.objects.new("sun", sl); so.rotation_euler = (math.radians(-40), math.radians(-35), 0); scene.collection.objects.link(so)
def area(loc, power, size, color, look=(0, 0, 0)):
    l = bpy.data.lights.new("a", "AREA"); l.energy, l.color, l.size = power, color, size
    o = bpy.data.objects.new("a", l); o.location = loc
    o.rotation_euler = (Vector(loc) - Vector(look)).to_track_quat("Z", "Y").to_euler()
    scene.collection.objects.link(o); return o
area((-5.5, 11, 7) if os.environ.get("PHONE") else (-9, 8, 7), 800, 3.5, (1.0, 0.87, 0.70), (-3, 2, 0))
def point(x, y, z, power, color, radius=0.15):
    l = bpy.data.lights.new("p", "POINT"); l.energy, l.color, l.shadow_soft_size = power, color, radius
    o = bpy.data.objects.new("p", l); o.location = P(x, y, z)
    o.visible_camera = o.visible_glossy = o.visible_transmission = False
    scene.collection.objects.link(o); return o

# the parts the apps move or swap, by name, and the points they need to find
TAGS, ANCHORS = {}, {}
def mark(): return set(scene.collection.objects)
def tag(name, since): TAGS.setdefault(name, []).extend(o for o in scene.collection.objects if o not in since)
def anchor(name, x, y, z=0.0):
    e = bpy.data.objects.new("anchor", None); e.location = P(x, y, z); scene.collection.objects.link(e); ANCHORS[name] = e

PHONE = bool(os.environ.get("PHONE"))
_seen = set()
def group(old=None, new=None, s=1.0, sy=None):
    """Move everything built since the last call from [old] (desktop px) to [new] (phone px)."""
    global _seen
    made = [o for o in scene.collection.objects if o not in _seen]
    _seen = set(scene.collection.objects)
    if not PHONE: return made
    if new is None:
        for o in made: bpy.data.objects.remove(o)
        _seen = set(scene.collection.objects); return []
    bpy.context.view_layer.update()
    to = Vector(((new[0] - 540) / 100, (1200 - new[1]) / 100, 0))
    M = Matrix.Translation(to) @ Matrix.Diagonal((s, sy or s, s, 1)) @ Matrix.Translation(-Vector(P(*old)))
    for o in made:
        o.matrix_world = M @ o.matrix_world
        if o.type == "LIGHT": o.data.energy *= s * s
    return made

# ---------- fifty years of use: wear worked into each material, where it would really gather ----------
class N:
    """Shorthand for wiring shader maths."""
    def __init__(self, m):
        self.nt = m.node_tree; self.n = m.node_tree.nodes; self.link = m.node_tree.links.new
        self.b = self.n["Principled BSDF"]
    def math(self, op, a, b=None, c=None):
        k = self.n.new("ShaderNodeMath"); k.operation = op
        for i, v in enumerate((a, b, c)):
            if v is None: continue
            if isinstance(v, (int, float)): k.inputs[i].default_value = v
            else: self.link(v, k.inputs[i])
        return k.outputs[0]
    def ramp(self, src, lo, hi, a=0.0, z=1.0):
        k = self.n.new("ShaderNodeMapRange"); k.interpolation_type = "SMOOTHSTEP"
        for name, v in (("From Min", lo), ("From Max", hi), ("To Min", a), ("To Max", z)): k.inputs[name].default_value = v
        self.link(src, k.inputs["Value"]); return k.outputs["Result"]
    def coords(self):
        return self.n.new("ShaderNodeTexCoord").outputs["Object"]
    def xyz(self, vec):
        k = self.n.new("ShaderNodeSeparateXYZ"); self.link(vec, k.inputs[0]); return k.outputs
    def noise(self, scale, detail=4.0, stretch=(1, 1, 1)):
        mp = self.n.new("ShaderNodeMapping"); mp.inputs["Scale"].default_value = stretch; self.link(self.coords(), mp.inputs["Vector"])
        t = self.n.new("ShaderNodeTexNoise"); t.inputs["Scale"].default_value, t.inputs["Detail"].default_value = scale, detail
        self.link(mp.outputs["Vector"], t.inputs["Vector"]); return t.outputs["Fac"]
    def ao(self, dist):
        a = self.n.new("ShaderNodeAmbientOcclusion"); a.inputs["Distance"].default_value = dist; a.samples = 8
        return a.outputs["AO"]
    def now(self, name):
        """Whatever already feeds an input of the surface, as a socket."""
        inp = self.b.inputs[name]
        if inp.is_linked: return inp.links[0].from_socket
        if name == "Base Color":
            k = self.n.new("ShaderNodeRGB"); k.outputs[0].default_value = tuple(inp.default_value); return k.outputs[0]
        k = self.n.new("ShaderNodeValue"); k.outputs[0].default_value = inp.default_value; return k.outputs[0]
    def mix(self, fac, a, color):
        k = self.n.new("ShaderNodeMix"); k.data_type = "RGBA"
        self.link(fac, k.inputs["Factor"]); self.link(a, k.inputs["A"])
        if isinstance(color, tuple): k.inputs["B"].default_value = (*color, 1)
        else: self.link(color, k.inputs["B"])
        return k.outputs["Result"]
    def set(self, name, sock): self.link(sock, self.b.inputs[name])

def aged(m, wear=1.0):
    """Olive-bronze patina (greening where deepest) in the hollows; edges and high points buffed bright."""
    w = N(m)
    base = w.now("Base Color")
    rough = w.b.inputs["Roughness"].default_value
    ao = w.ao(0.20)
    hollow = w.ramp(ao, 0.42, 0.93, 1.0, 0.0)
    deep = w.ramp(ao, 0.45, 0.92, 1.0, 0.0)
    blot = w.ramp(w.noise(1.9, 8), 0.50, 0.70)
    fleck = w.ramp(w.noise(14, 3), 0.62, 0.74)
    grime = w.math("MINIMUM", w.math("ADD", w.math("MULTIPLY", hollow, 1.3 * min(wear + 0.35, 1.3)),
                   w.math("ADD", w.math("MULTIPLY", blot, 0.68 * wear), w.math("MULTIPLY", fleck, 0.72 * wear))), 1.0)
    point = w.n.new("ShaderNodeNewGeometry").outputs["Pointiness"]
    high = w.ramp(point, 0.505, 0.56)
    open_ = w.ramp(ao, 0.85, 1.0)
    handled = w.math("MULTIPLY", w.ramp(w.noise(0.8, 2), 0.46, 0.66), open_)
    buff = w.math("MINIMUM", w.math("ADD", w.math("MULTIPLY", high, 0.9), w.math("MULTIPLY", handled, 0.45)), 1.0)
    col = w.mix(w.math("MULTIPLY", buff, 0.6), base, (0.95, 0.72, 0.34))
    col = w.mix(grime, col, (0.075, 0.058, 0.018))
    green = w.math("MULTIPLY", deep, w.ramp(w.noise(2.6, 6), 0.40, 0.55, 0.0, min(1.6 * wear, 1.0)))
    col = w.mix(green, col, (0.070, 0.230, 0.160))
    w.set("Base Color", col)
    r_ = w.math("ADD", w.math("ADD", rough, w.math("MULTIPLY", grime, 0.36)), w.math("MULTIPLY", w.ramp(w.noise(3.5, 5), 0.4, 0.66), 0.09))
    w.set("Roughness", w.math("MAXIMUM", w.math("SUBTRACT", r_, w.math("MULTIPLY", buff, 0.12)), 0.08))
    if "Metallic" in w.b.inputs:
        w.set("Metallic", w.math("SUBTRACT", w.b.inputs["Metallic"].default_value, w.math("MAXIMUM", w.math("MULTIPLY", w.ramp(grime, 0.6, 1.0), 0.45), w.math("MULTIPLY", green, 0.8))))
    return m

def dusted(m, below=None, amount=1.0):
    """A thin warm dust that only lies on faces turned upwards, broken up by noise."""
    m = m.copy(); w = N(m)
    ny = w.xyz(w.n.new("ShaderNodeNewGeometry").outputs["Normal"])[1]
    fac = w.math("MULTIPLY", w.ramp(ny, 0.45, 0.92), w.ramp(w.noise(5, 6), 0.34, 0.66, 0.25, 1.0))
    if below is not None:
        fac = w.math("MULTIPLY", fac, w.ramp(w.xyz(w.coords())[1], below - 0.3, below + 0.3, 1.0, 0.0))
    fac = w.math("MINIMUM", w.math("MULTIPLY", fac, 1.45 * amount), 0.95)
    fac = w.math("MINIMUM", w.math("ADD", fac, w.math("MULTIPLY", w.math("MULTIPLY", w.ramp(w.noise(38, 2), 0.66, 0.74), w.ramp(ny, 0.3, 0.8)), 0.5 * amount)), 1.0)
    w.set("Base Color", w.mix(fac, w.now("Base Color"), (0.36, 0.29, 0.19)))
    w.set("Roughness", w.math("ADD", w.math("MULTIPLY", w.now("Roughness"), w.math("SUBTRACT", 1.0, fac)), w.math("MULTIPLY", fac, 0.95)))
    if w.b.inputs["Metallic"].default_value or w.b.inputs["Metallic"].is_linked:
        w.set("Metallic", w.math("MULTIPLY", w.now("Metallic"), w.math("SUBTRACT", 1.0, fac)))
    return m

def thumbed(m, cx, cy, hw, hh):
    """A key: yellowed round its edges and crevices, worn smooth and pale where the thumb lands."""
    m = m.copy(); w = N(m)
    xyz = w.xyz(w.coords())
    u = w.math("DIVIDE", w.math("SUBTRACT", xyz[0], cx), hw)
    v = w.math("DIVIDE", w.math("SUBTRACT", xyz[1], cy), hh)
    edge = w.math("MAXIMUM", w.math("ABSOLUTE", u), w.math("ABSOLUTE", v))
    yellow = w.math("MULTIPLY", w.ramp(edge, 0.45, 1.0), w.ramp(w.noise(3.2, 6), 0.3, 0.62, 0.75, 1.0))
    yellow = w.math("MAXIMUM", yellow, w.ramp(w.ao(0.14), 0.5, 0.95, 0.9, 0.0))
    d = w.math("SQRT", w.math("ADD", w.math("POWER", w.math("MULTIPLY", u, 1.7), 2), w.math("POWER", w.math("ADD", v, 0.18), 2)))
    worn = w.math("MULTIPLY", w.ramp(d, 0.35, 1.25, 1.0, 0.0), w.ramp(w.noise(2.5, 4), 0.3, 0.7, 0.7, 1.0))
    col = w.mix(w.math("MINIMUM", w.math("MULTIPLY", yellow, 0.95), 1.0), w.now("Base Color"), (0.38, 0.19, 0.035))
    col = w.mix(w.math("MULTIPLY", worn, 0.7), col, (0.93, 0.87, 0.72))
    w.set("Base Color", col)
    w.set("Roughness", w.math("ADD", w.math("SUBTRACT", 0.36, w.math("MULTIPLY", worn, 0.27)), w.math("MULTIPLY", yellow, 0.12)))
    w.b.inputs["Emission Strength"].default_value = 0.05
    w.set("Emission Color", col)
    return m

# ---------- materials ----------

# ---- mock: softer, older ageing. The dials to turn while matching the reference: ----
DULL = 0.96                          # how far every brass is pulled to old brown brass
OLD_BRASS = (0.235, 0.195, 0.112)
RUBBED = (0.740, 0.625, 0.400)       # edges and handled places: paler, never gold
DIRT = (0.030, 0.019, 0.009)
SCRATCH = 0.92                       # strength of the fine scuffs in the wood

def hairlines(w, turn, along=0.55, across=34.0, lo=0.66, hi=0.72):
    """Very fine scuffs lying one way, broken into patches."""
    mp = w.n.new("ShaderNodeMapping"); mp.inputs["Rotation"].default_value = (0, 0, turn); w.link(w.n.new("ShaderNodeNewGeometry").outputs["Position"], mp.inputs["Vector"])
    st = w.n.new("ShaderNodeMapping"); st.inputs["Scale"].default_value = (along, across, 1.0); w.link(mp.outputs["Vector"], st.inputs["Vector"])
    t = w.n.new("ShaderNodeTexNoise"); t.inputs["Scale"].default_value, t.inputs["Detail"].default_value = 1.0, 2.0
    w.link(st.outputs["Vector"], t.inputs["Vector"])
    return w.math("MULTIPLY", w.ramp(t.outputs["Fac"], lo, hi), w.ramp(w.noise(0.9 + abs(turn), 4), 0.48, 0.66))

def aged(m, wear=1.0):
    """Brown, dull brass: dirt settled in every recess, a soft paler rub on edges and open places."""
    w = N(m)
    base = w.now("Base Color"); rough = w.b.inputs["Roughness"].default_value
    wide = w.ramp(w.ao(0.26), 0.40, 0.98, 1.0, 0.0)
    tight = w.ramp(w.ao(0.09), 0.45, 0.95, 1.0, 0.0)
    cloud = w.noise(1.3, 9); mott = w.noise(5.5, 7)
    dull = w.mix(w.math("MULTIPLY", w.ramp(cloud, 0.25, 0.70, 1.0, 0.82), DULL), base, OLD_BRASS)
    # broad, quiet tarnish: brown clouds, no spots
    tarnish = w.math("MULTIPLY", w.math("ADD", w.math("MULTIPLY", w.ramp(cloud, 0.42, 0.72), 0.38), w.math("MULTIPLY", w.ramp(mott, 0.42, 0.72), 0.26)), min(0.55 + 0.6 * wear, 1.15))
    col = w.mix(tarnish, dull, (0.105, 0.068, 0.030))
    point = w.n.new("ShaderNodeNewGeometry").outputs["Pointiness"]
    rub = w.math("MULTIPLY", w.ramp(point, 0.502, 0.57), w.ramp(w.noise(2.2, 5), 0.32, 0.62, 0.35, 1.0))
    rub = w.math("MULTIPLY", rub, w.math("SUBTRACT", 1.0, tight))
    bv = w.n.new("ShaderNodeBevel"); bv.samples = 6; bv.inputs["Radius"].default_value = 0.10
    turn_ = w.n.new("ShaderNodeVectorMath"); turn_.operation = "DOT_PRODUCT"
    w.link(bv.outputs["Normal"], turn_.inputs[0]); w.link(w.n.new("ShaderNodeNewGeometry").outputs["Normal"], turn_.inputs[1])
    edge = w.math("MULTIPLY", w.ramp(w.math("SUBTRACT", 1.0, turn_.outputs["Value"]), 0.004, 0.05), w.ramp(w.noise(2.6, 4), 0.30, 0.62, 0.55, 1.0))
    rub = w.math("MAXIMUM", rub, w.math("MULTIPLY", edge, w.math("SUBTRACT", 1.0, tight)))
    col = w.mix(w.math("MINIMUM", w.math("MULTIPLY", rub, 1.0), 1.0), col, RUBBED)
    col = w.mix(w.math("MULTIPLY", w.math("MULTIPLY", edge, w.math("SUBTRACT", 1.0, tight)), 0.75), col, (0.90, 0.78, 0.52))
    # where hands have been: broad soft patches of paler satin brass, no edges drawn
    soft = w.math("MULTIPLY", w.ramp(w.noise(0.85, 1), 0.34, 0.64), w.ramp(w.ao(0.14), 0.70, 0.99))
    col = w.mix(w.math("MULTIPLY", soft, 0.72), col, RUBBED)
    rub = w.math("MAXIMUM", rub, soft)
    dirt = w.math("MINIMUM", w.math("ADD", w.math("MULTIPLY", tight, 0.80), w.math("MULTIPLY", w.math("MULTIPLY", wide, w.ramp(mott, 0.28, 0.62, 0.55, 1.0)), 0.72)), 0.96)
    col = w.mix(dirt, col, DIRT)
    # a trace of verdigris, only in the very deepest corners
    col = w.mix(w.math("MULTIPLY", w.math("MULTIPLY", tight, w.ramp(w.noise(2.6, 6), 0.56, 0.68)), 0.22), col, (0.050, 0.085, 0.055))
    w.set("Base Color", col)
    r_ = w.math("ADD", max(rough, 0.24) + 0.13, w.math("ADD", w.math("MULTIPLY", tarnish, 0.22), w.math("MULTIPLY", dirt, 0.34)))
    w.set("Roughness", w.math("MINIMUM", w.math("SUBTRACT", r_, w.math("MULTIPLY", rub, 0.10)), 0.92))
    w.set("Metallic", w.math("SUBTRACT", w.b.inputs["Metallic"].default_value, w.math("MULTIPLY", dirt, 0.75)))
    return m

def soiled(m, amount=1.0):
    """Handling dirt on something that is not metal: a brown film in its hollows and in faint clouds."""
    w = N(m)
    f = w.math("ADD", w.math("MULTIPLY", w.ramp(w.ao(0.12), 0.40, 0.97, 1.0, 0.0), 0.65), w.math("MULTIPLY", w.ramp(w.noise(1.7, 8), 0.45, 0.72), 0.32))
    w.set("Base Color", w.mix(w.math("MINIMUM", w.math("MULTIPLY", f, amount), 0.9), w.now("Base Color"), (0.075, 0.050, 0.026)))
    w.set("Roughness", w.math("ADD", w.b.inputs["Roughness"].default_value + 0.10, w.math("MULTIPLY", f, 0.30)))
    return m

def brass_m(rough=0.22, color=(0.66, 0.43, 0.15), wear=0.55, name="brass"):
    return aged(bumpy(material(name, color, rough, 1.0), 45, 0.025), wear)
BRASS = brass_m(0.22)
POLISH = brass_m(0.15, (0.82, 0.56, 0.21), 0.35, "polish")
OLD = brass_m(0.3, (0.42, 0.27, 0.09), 0.9, "oldbrass")
DARK = material("shadow", (0.012, 0.007, 0.004), 0.7)
BLACK = bakelite((0.012, 0.007, 0.005))
CHERRY = [material("cherry%d" % i, c, 0.1, coat=1.0) for i, c in enumerate(((0.42, 0.012, 0.008), (0.30, 0.008, 0.01), (0.55, 0.035, 0.008)))]
def enamel(name, color, rough=0.12): return bumpy(material(name, color, rough, coat=1.0), 9, 0.03)
IVORY = ivorywork(False); IVORY_DOWN = ivorywork(True)
for m_, c_ in ((IVORY, (0.90, 0.84, 0.68)), (IVORY_DOWN, (0.82, 0.72, 0.52))):
    mx_ = [x for x in m_.node_tree.nodes if x.type == "MIX"][0]
    mx_.inputs["A"].default_value = (*c_, 1); mx_.inputs["B"].default_value = (c_[0] * 0.93, c_[1] * 0.90, c_[2] * 0.83, 1)
    bs_ = m_.node_tree.nodes["Principled BSDF"]; bs_.inputs["Roughness"].default_value = 0.3; bs_.inputs["Coat Weight"].default_value = 0.4
    bs_.inputs["Emission Color"].default_value = (*c_, 1); bs_.inputs["Emission Strength"].default_value = 0.10

def poly(pts, z0, z1, mat, bevel=0.05, name="poly", seg=4):
    """A flat piece cut to the outline [pts] (BU) and extruded."""
    bm = bmesh.new()
    vs = [bm.verts.new((x, y, z0)) for x, y in pts]
    f = bm.faces.new(vs)
    res = bmesh.ops.extrude_face_region(bm, geom=[f])
    bmesh.ops.translate(bm, verts=[v for v in res["geom"] if isinstance(v, bmesh.types.BMVert)], vec=(0, 0, z1 - z0))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    me = bpy.data.meshes.new(name); bm.to_mesh(me); bm.free()
    o = add(bpy.data.objects.new(name, me), mat, smooth=False)
    if bevel:
        m = o.modifiers.new("bevel", "BEVEL"); m.width, m.segments, m.limit_method, m.angle_limit = bevel, seg, "ANGLE", math.radians(40)
        for p in me.polygons: p.use_smooth = True
    return o

def cut(obj, cutter):
    m = obj.modifiers.new("cut", "BOOLEAN"); m.operation, m.object, m.solver = "DIFFERENCE", cutter, "EXACT"
    # cut first, round the edges after
    obj.modifiers.move(len(obj.modifiers) - 1, 0)
def hide(o): o.hide_render = True; o.hide_viewport = True

def rrect(x, y, w, h, r, z0, z1, mat, bevel=0.05):
    return poly([(a + X(x), b + Y(y)) for a, b in rounded_outline(w / 100, h / 100, max(r / 100, 0.002), 12)], z0, z1, mat, bevel)

def ring(x, y, w, h, r, z, rad, mat, steps=32):
    return tube_path([(a + X(x), b + Y(y), z) for a, b in rounded_outline(w / 100, h / 100, r / 100, steps)], rad / 100, mat)

def liner(x, y, w, h, z):
    ring(x, y, w + 5, h + 5, (w + 5) / 2.1, z, 3.0, POLISH, 16)
    ring(x, y, w - 1, h - 1, (w - 1) / 2.1, z - 0.14, 1.7, OLD, 16)

def sink(x, y, z, r):
    """A flathead screw let into a dark countersink."""
    ring(x, y, r * 2.5, r * 2.5, r * 1.24, z + 0.004, r * 0.34, DARK, 8)
    screw(x, y, z - r * 0.001, r)

def scuff(x, y, w_, h, z, amount, seed):
    """Fine bright scratches beside the slot, and little dark nail marks."""
    r_ = random.Random(seed)
    light = material("scratch%d" % seed, (0.80, 0.66, 0.40), 0.2, 1.0)
    nail = material("nail%d" % seed, (0.035, 0.018, 0.005), 0.55, 0.3)
    for i in range(int(150 * amount)):
        px = x + r_.choice((-1, 1)) * r_.triangular(w_ * 0.11, w_ * 0.46, w_ * 0.14)
        py = y + r_.gauss(0, h * 0.2); ang = r_.gauss(math.pi / 2, 0.45); ln = r_.uniform(3, 14)
        tube_path([P(px, py, z), P(px + ln * math.cos(ang), py + ln * math.sin(ang), z)], r_.uniform(0.003, 0.0052), light, cyclic=False, res=2)
    for i in range(int(32 * amount)):
        px = x + r_.choice((-1, 1)) * r_.uniform(w_ * 0.13, w_ * 0.3); py = y + r_.gauss(0, h * 0.18); a0 = r_.uniform(0, 6.28); rad = r_.uniform(4, 8)
        tube_path([P(px + rad * math.cos(a0 + t * 0.16), py + rad * math.sin(a0 + t * 0.16), z - 0.001) for t in range(8)], r_.uniform(0.010, 0.016), nail, cyclic=False, res=2)

def slip(x, y, z, ang):
    """Where a screwdriver once jumped out of the slot: a bright gouge with its dark furrow beside it."""
    m_ = material("slip", (0.82, 0.70, 0.46), 0.18, 1.0)
    d_ = material("slipdark", (0.05, 0.025, 0.006), 0.5, 0.3)
    for off, ln in ((0, 38), (8, 25), (-7, 17)):
        x0, y0 = x + 8 * math.cos(ang) - off * math.sin(ang), y + 8 * math.sin(ang) + off * math.cos(ang)
        for mat_, side, r_ in ((d_, 2.6, 0.018), (m_, 0.0, 0.014)):
            xa, ya = x0 - side * math.sin(ang), y0 + side * math.cos(ang)
            taper([P(xa, ya, z - 0.005), P(xa + ln * 0.5 * math.cos(ang + 0.10), ya + ln * 0.5 * math.sin(ang + 0.10), z - 0.006), P(xa + ln * math.cos(ang + 0.13), ya + ln * math.sin(ang + 0.13), z - 0.006)], [r_, r_ * 0.75, r_ * 0.2], mat_)


_drawn = scuff
PLATES = []
def scuff(x, y, w_, h, z, amount, seed):
    """No drawn scratches: the plate itself is rubbed paler and smoother round the cap, where fingers slide."""
    _drawn(x, y, w_, h, z, amount, seed)
    m = PLATES[-1]; w = N(m); xyz = w.xyz(w.coords())
    u = w.math("DIVIDE", w.math("SUBTRACT", xyz[0], X(x)), w_ * 0.60 / 100); v = w.math("DIVIDE", w.math("SUBTRACT", xyz[1], Y(y)), h * 0.46 / 100)
    d = w.math("SQRT", w.math("ADD", w.math("POWER", u, 2), w.math("POWER", v, 2)))
    f = w.math("MULTIPLY", w.ramp(d, 0.25, 1.15, 1.0, 0.0), w.ramp(w.noise(3.0, 6), 0.28, 0.62, 0.45, 1.0))
    f = w.math("MULTIPLY", w.math("MULTIPLY", f, w.ramp(w.ao(0.09), 0.6, 0.97)), 0.75 + 0.35 * amount)
    fine = w.math("MULTIPLY", hairlines(w, 1.45, 1.2, 46.0, 0.60, 0.70), 0.30 + 0.35 * amount)
    f = w.math("MINIMUM", w.math("ADD", f, w.math("MULTIPLY", fine, 0.5)), 0.95)
    w.set("Base Color", w.mix(f, w.now("Base Color"), (0.72, 0.62, 0.41)))
    w.set("Roughness", w.math("SUBTRACT", w.now("Roughness"), w.math("MULTIPLY", f, 0.12)))

def lit(m):
    """A name plate: the same dull brass, wiped paler so its lettering stands out."""
    w = N(m); f = w.math("MULTIPLY", w.ramp(w.ao(0.09), 0.45, 0.95), 0.80)
    w.set("Base Color", w.mix(f, w.now("Base Color"), (0.66, 0.55, 0.33)))
    return m

WORN = {"Volume": 1.0, "Warmth": 0.9, "Bass": 0.45, "Treble": 0.35, "Rain": 0.25, "Crackle": 0.0, "Café": 0.0}
def plate_metal(i, wear=None):
    """Each plate has its own shade, polish and patina."""
    tone = random.uniform(0.86, 1.08)
    m = material("plate_%d" % i, (0.80 * tone, 0.57 * tone * random.uniform(0.95, 1.04), 0.24 * tone), random.uniform(0.27, 0.40), 1.0)
    curved(m, random.uniform(1.8, 3.0), 0.09, random.uniform(4.0, 7.0), 0.06, random.uniform(0, 6))
    PLATES.append(aged(m, wear if wear is not None else random.uniform(0.4, 0.95)))
    return PLATES[-1]

def screw(x, y, z, r=9, turn=None):
    sphere(r / 100, P(x, y, z), POLISH, (1, 1, 0.45))
    a = random.uniform(0, 3.14) if turn is None else turn
    o = rrect(x, y, r * 1.6, r * 0.28, 1, z + r * 0.0040, z + r * 0.0052, DARK, 0)
    o.location = (0, 0, 0)
    for v in o.data.vertices:
        dx, dy = v.co.x - X(x), v.co.y - Y(y)
        v.co.x = X(x) + dx * math.cos(a) - dy * math.sin(a); v.co.y = Y(y) + dx * math.sin(a) + dy * math.cos(a)

def words(text, x, y, height, z, mat, font=FONTS + "/yellowtail.ttf", extrude=0.012, round_=0.006, width=None, spacing=1.0):
    cu = bpy.data.curves.new("t", "FONT"); cu.body = text; cu.font = bpy.data.fonts.load(font, check_existing=True)
    cu.size = height / 100; cu.align_x, cu.align_y = "CENTER", "CENTER"; cu.extrude = extrude; cu.bevel_depth = round_; cu.space_character = spacing
    o = add(bpy.data.objects.new("t", cu), mat); o.location = P(x, y, z)
    if width:
        bpy.context.view_layer.update()
        if o.dimensions.x > width / 100: o.scale.x = width / 100 / o.dimensions.x
    return o

def solid_word(text, font, x0, x1, y0, y1, z, depth, mat):
    """One cast piece: overlapping letters welded, edges rounded, fitted to the box."""
    cu = bpy.data.curves.new("w", "FONT"); cu.body = text; cu.font = bpy.data.fonts.load(FONTS + "/" + font, check_existing=True)
    cu.size, cu.align_x, cu.align_y, cu.extrude, cu.offset = 2.0, "CENTER", "CENTER", depth, 0.012
    o = add(bpy.data.objects.new("w", cu), None)
    bpy.context.view_layer.update()
    me = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    bpy.data.objects.remove(o)
    xs = [v.co.x for v in me.vertices]; ys = [v.co.y for v in me.vertices]
    k = min((x1 - x0) / 100 / (max(xs) - min(xs)), (y1 - y0) / 100 / (max(ys) - min(ys)))
    mx, my = (max(xs) + min(xs)) / 2, (max(ys) + min(ys)) / 2
    for v in me.vertices:
        v.co.x = (v.co.x - mx) * k + X((x0 + x1) / 2); v.co.y = (v.co.y - my) * k + Y((y0 + y1) / 2); v.co.z += z
    o = add(bpy.data.objects.new("w", me), mat)
    w = o.modifiers.new("weld", "REMESH"); w.mode, w.voxel_size, w.use_smooth_shade = "VOXEL", 0.011, True
    s = o.modifiers.new("soft", "SMOOTH"); s.factor, s.iterations = 0.6, 10
    return o

def posts(o, count, z_top):
    """Small brass standoffs, set wholly behind a stroke of the raised word."""
    bpy.context.view_layer.update()
    ev = o.evaluated_get(bpy.context.evaluated_depsgraph_get())
    vs = [v.co for v in o.data.vertices]
    lo, hi = min(v.x for v in vs), max(v.x for v in vs)
    ylo, yhi = min(v.y for v in vs), max(v.y for v in vs)
    def solid(x, y): return all(ev.ray_cast((x + dx, y + dy, 5), (0, 0, -1))[0] for dx, dy in ((0, 0), (0.08, 0), (-0.08, 0), (0, 0.08), (0, -0.08)))
    for i in range(count):
        x = lo + (hi - lo) * (i + 0.5) / count
        for k in range(60):
            y = ylo + (yhi - ylo) * k / 60
            if solid(x, y):
                cylinder(0.045, z_top, (x, y, z_top / 2), BRASS, verts=20, bevel=0.01)
                break

_seen = set(scene.collection.objects)
# ---------- wood: a sunburst of separate veneer pieces ----------
def veneer(name, asset, tint, rough=0.2, coat=0.55, relief=0.25):
    m = material(name, coat=coat)
    n, link = m.node_tree.nodes, m.node_tree.links.new
    b = n["Principled BSDF"]
    b.inputs["Coat Roughness"].default_value = 0.38; coat *= 0.40; relief *= 2.4; rough += 0.12
    uv = n.new("ShaderNodeUVMap")
    def image(kind, data):
        t = n.new("ShaderNodeTexImage"); t.image = bpy.data.images.load(f"{TEX}/{asset}_{kind}_2k.jpg", check_existing=True)
        if data: t.image.colorspace_settings.name = "Non-Color"
        link(uv.outputs["UV"], t.inputs["Vector"]); return t
    mx = n.new("ShaderNodeMix"); mx.data_type, mx.blend_type = "RGBA", "MULTIPLY"; mx.inputs["Factor"].default_value = 1
    g = n.new("ShaderNodeGamma"); g.inputs["Gamma"].default_value = 1.7
    link(image("diff", False).outputs["Color"], g.inputs["Color"])
    link(g.outputs["Color"], mx.inputs["A"]); mx.inputs["B"].default_value = (*tint, 1)
    ao = n.new("ShaderNodeAmbientOcclusion"); ao.inputs["Distance"].default_value = 0.6; ao.samples = 8
    shade = n.new("ShaderNodeMapRange"); shade.inputs["From Min"].default_value, shade.inputs["From Max"].default_value = 0.35, 1.0
    shade.inputs["To Min"].default_value = 0.22
    link(ao.outputs["AO"], shade.inputs["Value"])
    dk = n.new("ShaderNodeVectorMath"); dk.operation = "SCALE"; link(mx.outputs["Result"], dk.inputs[0]); link(shade.outputs["Result"], dk.inputs["Scale"])
    link(dk.outputs["Vector"], b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = rough + 0.15
    nm = n.new("ShaderNodeNormalMap"); nm.inputs["Strength"].default_value = relief
    link(image("nor_gl", True).outputs["Color"], nm.inputs["Color"]); link(nm.outputs["Normal"], b.inputs["Normal"])
    if asset == "smoked_walnut_veneer" and name != "edge":
        w = N(m)
        xyz = w.xyz(w.n.new("ShaderNodeNewGeometry").outputs["Position"])
        hw, hh = (5.4, 12.0) if os.environ.get("PHONE") else (10.0, 7.2)
        far = w.math("MAXIMUM", w.math("DIVIDE", w.math("ABSOLUTE", xyz[0]), hw), w.math("DIVIDE", w.math("ABSOLUTE", xyz[1]), hh))
        dry = w.math("MULTIPLY", w.ramp(far, 0.72, 0.98), w.ramp(w.noise(1.4, 6), 0.3, 0.65, 0.5, 1.0))
        oil = w.math("MULTIPLY", w.ramp(w.ao(0.22), 0.45, 0.97, 1.0, 0.0), w.ramp(w.noise(4, 5), 0.3, 0.6, 0.7, 1.0))
        col = w.mix(w.math("MULTIPLY", dry, 0.85), w.now("Base Color"), (0.20, 0.135, 0.085))
        col = w.mix(w.math("MINIMUM", w.math("MULTIPLY", oil, 1.6), 1.0), col, (0.018, 0.007, 0.002))
        w.set("Base Color", col)
        streak = w.ramp(w.noise(1.0, 3, (30, 2.2, 8)), 0.45, 0.62)
        ro = w.math("ADD", rough + 0.10, w.math("MULTIPLY", w.ramp(w.noise(0.6, 3), 0.4, 0.65), 0.08))
        ro = w.math("ADD", ro, w.math("MULTIPLY", dry, w.math("ADD", 0.22, w.math("MULTIPLY", streak, 0.2))))
        w.set("Roughness", w.math("SUBTRACT", ro, w.math("MULTIPLY", oil, 0.14)))
        b.inputs["Coat Weight"].default_value = coat
        w.link(w.math("MULTIPLY", w.math("SUBTRACT", 1.0, dry), coat), b.inputs["Coat Weight"])
        vor = w.n.new("ShaderNodeTexVoronoi"); vor.inputs["Scale"].default_value = 2.1
        w.link(w.n.new("ShaderNodeNewGeometry").outputs["Position"], vor.inputs["Vector"])
        pick = w.math("GREATER_THAN", w.xyz(vor.outputs["Color"])[0], 0.94)
        pit = w.math("MULTIPLY", w.ramp(vor.outputs["Distance"], 0.03, 0.13, 1.0, 0.0), pick)
        bump = w.n.new("ShaderNodeBump"); bump.invert = True; bump.inputs["Strength"].default_value = 0.9; bump.inputs["Distance"].default_value = 0.05
        w.link(pit, bump.inputs["Height"]); w.link(nm.outputs["Normal"], bump.inputs["Normal"])
        w.link(bump.outputs["Normal"], b.inputs["Normal"]); w.link(bump.outputs["Normal"], b.inputs["Coat Normal"])
        # fine scuffs all over, three ways, and a satin that has gone dull with handling
        fine = w.math("MAXIMUM", hairlines(w, 0.35, lo=0.638, hi=0.705), w.math("MAXIMUM", hairlines(w, -0.8, lo=0.638, hi=0.705), hairlines(w, 1.9, lo=0.638, hi=0.705)))
        w.set("Base Color", w.mix(w.math("MULTIPLY", fine, SCRATCH), w.now("Base Color"), (0.50, 0.355, 0.225)))
        w.set("Roughness", w.math("MINIMUM", w.math("ADD", w.now("Roughness"), w.math("MULTIPLY", fine, 0.18)), 0.9))
        # heat darkening: smoky brown rising from the top of the tube surround, no outline
        hx, hy, hw_ = (2.70, 1.65, 1.71) if PHONE else (7.50, 3.43, 2.06)
        pos = w.xyz(w.n.new("ShaderNodeNewGeometry").outputs["Position"])
        du = w.math("DIVIDE", w.math("SUBTRACT", pos[0], hx), hw_ * 2.00); dv = w.math("DIVIDE", w.math("SUBTRACT", pos[1], hy - 0.45), 2.75)
        dh = w.math("SQRT", w.math("ADD", w.math("POWER", du, 2), w.math("POWER", dv, 2)))
        smoke = w.math("MULTIPLY", w.ramp(dh, 0.70, 1.10, 1.0, 0.0), w.ramp(w.noise(2.3, 6), 0.30, 0.66, 0.75, 1.0))
        w.set("Base Color", w.mix(w.math("MINIMUM", w.math("MULTIPLY", smoke, 1.15), 0.96), w.now("Base Color"), (0.012, 0.006, 0.003)))
        w.set("Roughness", w.math("MINIMUM", w.math("ADD", w.now("Roughness"), w.math("MULTIPLY", smoke, 0.25)), 0.92))
    return m

def set_uv(o, angle, scale, off):
    me = o.data
    layer = me.uv_layers.new(name="UVMap")
    c, s = math.cos(-angle), math.sin(-angle)
    for p in me.polygons:
        for li in p.loop_indices:
            v = me.vertices[me.loops[li].vertex_index].co
            layer.data[li].uv = ((v.x * c - v.y * s) * scale + off[0], (v.x * s + v.y * c) * scale + off[1])

WALNUT_A = veneer("walnutA", "smoked_walnut_veneer", (0.52, 0.385, 0.48))
WALNUT_B = veneer("walnutB", "smoked_walnut_veneer", (0.34, 0.24, 0.295))
WALNUT_P = veneer("walnutP", "smoked_walnut_veneer", (0.42, 0.30, 0.41))

def scorched(m):
    """Brass above the valve, browned by its heat."""
    w = N(m); hx, hy, hw_ = (2.70, 1.65, 1.71) if PHONE else (7.50, 3.43, 2.06)
    pos = w.xyz(w.n.new("ShaderNodeNewGeometry").outputs["Position"])
    du = w.math("DIVIDE", w.math("SUBTRACT", pos[0], hx), hw_ * 2.00); dv = w.math("DIVIDE", w.math("SUBTRACT", pos[1], hy - 0.45), 2.75)
    dh = w.math("SQRT", w.math("ADD", w.math("POWER", du, 2), w.math("POWER", dv, 2)))
    f = w.math("MULTIPLY", w.ramp(dh, 0.60, 1.10, 1.0, 0.0), w.ramp(w.noise(3.0, 5), 0.30, 0.66, 0.70, 1.0))
    w.set("Base Color", w.mix(f, w.now("Base Color"), (0.050, 0.022, 0.006)))
    w.set("Roughness", w.math("MINIMUM", w.math("ADD", w.now("Roughness"), w.math("MULTIPLY", f, 0.45)), 0.92))
scorched(OLD)

# the valve opening: cut through the panel
def oblong(w, h, n=14, cx=1750, cy=690):
    return [(p + X(cx), q + Y(cy)) for p, q in rounded_outline(w / 100, h / 100, w * 0.42 / 100, n)]
window_cut = poly(oblong(336, 560), -6, 2, DARK, 0, "windowcut"); hide(window_cut)
WCUT = group((1750, 690), (810, 1295), 0.83)
CX, CY = X(1075), Y(611)
RAYS = 28
edges = [2 * math.pi * (i + 0.5) / RAYS for i in range(RAYS + 1)]
for i in range(RAYS):
    a0, a1 = edges[i], edges[i + 1]; mid = (a0 + a1) / 2
    pts = [(CX, CY)] + [(CX + 17 * math.cos(a), CY + 17 * math.sin(a)) for a in (a0, mid, a1)]
    o = poly(pts, -0.4, 0.0, WALNUT_A if i % 2 else WALNUT_B, 0, "ray")
    set_uv(o, mid, 0.085, (random.random(), random.random()))
    if 2 <= i: pass
    if math.cos(mid) > 0.6: cut(o, window_cut)
    # the brass stringing between two pieces, set flush
    s = poly([(CX + rr * math.cos(a0) - w * math.sin(a0), CY + rr * math.sin(a0) + w * math.cos(a0)) for rr, w in ((0.05, -0.005), (17, -0.013), (17, 0.013), (0.05, 0.005))], -0.05, 0.003, OLD, 0, "string")
    if math.cos(a0) > 0.6: cut(s, window_cut)

# the cabinet edge: a heavy rounded moulding of darker wood, with a brass line inside it
EDGE = veneer("edge", "smoked_walnut_veneer", (0.31, 0.225, 0.28), 0.16, 0.7)
for (x, y, w, h, ang) in ((1000, 0, 2060, 62, 0), (1000, 1440, 2060, 62, 0), (0, 720, 62, 1470, math.pi / 2), (2000, 720, 62, 1470, math.pi / 2)):
    o = rrect(x, y, w, h, 28, -0.3, 0.42, EDGE, 0)
    m = o.modifiers.new("b", "BEVEL"); m.width, m.segments = 0.27, 8
    for p in o.data.polygons: p.use_smooth = True
    set_uv(o, ang, 0.12, (random.random(), random.random()))
for inset, rad in ((40, 5.0), (58, 2.2)):
    ring(1000, 720, 2000 - 2 * inset, 1440 - 2 * inset, 26, 0.03, rad, POLISH, 8)

# ---------- corner mounts: deep carved relief that wraps over the edge ----------
def corner_mount(cornx, corny, sx, sy, k=0.46):
    before = set(scene.collection.objects)
    gold = aged(bumpy(material("cast", (0.66, 0.43, 0.15), 0.25, 1.0), 26, 0.1), 1.25)
    g = {"gold": gold, "at": lambda u, v, z=0.0: Vector((sx * (u - 3.0), sy * (3.0 - v), z))}
    ns = dict(globals()); ns.update(g); ns.update(sx=sx, sy=sy, name="c")
    body = src[src.index("        def flip(u, v):"):src.index("        render(name)\n\n\ndef valve")]
    head = "def build():\n    def at(u, v, z=0.0): return Vector((sx * (u - 3.0), sy * (3.0 - v), z))\n    if True:\n"
    exec(head + body, ns); ns["build"]()
    for o in set(scene.collection.objects) - before:
        base = o.location.copy()
        o.scale = (o.scale.x * k, o.scale.y * k, o.scale.z * k * 2.1)
        o.location = (X(cornx) + sx * 3.0 * k + base.x * k, Y(corny) - sy * 3.0 * k + base.y * k, base.z * k * 2.1 + 0.40)
for cx_, cy_, sx, sy in ((6, 6, 1, 1), (1994, 6, -1, 1), (6, 1434, 1, -1), (1994, 1434, -1, -1)):
    corner_mount(cx_, cy_, sx, sy)

group()   # desktop wood, rim and corners are not used on the phone
# ---------- the half sunburst at the head ----------
for k in range(13):
    a = math.radians(188 + k * 13.67)
    reach = 118 if k % 2 == 0 else 84
    c, s = math.cos(a), math.sin(a)
    end = min(reach, 52 / max(-s, 0.05))
    taper([P(1000 + 22 * c, 22 - 22 * s, 0.12), P(1000 + end * c, 22 - end * s, 0.08)], [0.052, 0.014], POLISH)
sphere(0.2, P(1000, 26, 0.12), POLISH, (1, 1, 0.6))
ring(1000, 26, 62, 50, 24.9, 0.1, 3.5, POLISH)

group((1000, 20), (540, 135), 0.8)
# ---------- the title: cast brass, on posts ----------
TITLE = aged(curved(material("letters", (0.95, 0.68, 0.27), 0.14, 1.0), 4.2, 0.20, 2.3, 0.10), 0.6)
if not PHONE:
    t1 = solid_word("Cinder&Cream", "yellowtail.ttf", 195, 1243, 66, 232, 0.55, 0.14, TITLE)
    posts(t1, 6, 0.55)
    t2 = solid_word("TIME", "limelight.ttf", 1424, 1808, 84, 196, 0.55, 0.14, TITLE)
    posts(t2, 4, 0.55)
else:
    # phone: "Cinder {flask} Cream", both words at one letter size on one baseline, the flask between
    def cast(text):
        cu = bpy.data.curves.new("w", "FONT"); cu.body = text; cu.font = bpy.data.fonts.load(FONTS + "/yellowtail.ttf", check_existing=True)
        cu.size, cu.align_x, cu.align_y, cu.extrude, cu.offset = 2.0, "CENTER", "CENTER", 0.14, 0.012
        o = add(bpy.data.objects.new("w", cu), None)
        bpy.context.view_layer.update()
        me = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
        bpy.data.objects.remove(o)
        return me
    meshes = [cast("Cinder"), cast("Cream")]
    ref = cast("Cinder&Cream")                       # the desktop word sets the letter size
    k = min(10.48 / (max(v.co.x for v in ref.vertices) - min(v.co.x for v in ref.vertices)),
            1.66 / (max(v.co.y for v in ref.vertices) - min(v.co.y for v in ref.vertices)))
    base = min(v.co.y for v in meshes[0].vertices)    # one baseline offset for both words
    for me, edge, side in ((meshes[0], 1325 - 52 - 24, -1), (meshes[1], 1325 + 52 + 28, 1)):
        xs = [v.co.x for v in me.vertices]
        inner = max(xs) if side < 0 else min(xs)
        for v in me.vertices:
            v.co.x = (v.co.x - inner) * k + X(edge); v.co.y = (v.co.y - base) * k + Y(226); v.co.z += 0.55
        o = add(bpy.data.objects.new("w", me), TITLE)
        w_ = o.modifiers.new("weld", "REMESH"); w_.mode, w_.voxel_size, w_.use_smooth_shade = "VOXEL", 0.011, True
        sm = o.modifiers.new("soft", "SMOOTH"); sm.factor, sm.iterations = 0.6, 10
        posts(o, 3, 0.55)

# ---------- the flask: a stamped brass emblem, hand-painted enamel ----------
def spline2(pts, per=10):
    p = [pts[0]] + pts + [pts[-1]]; out = []
    for i in range(1, len(p) - 2):
        a, b, c, d = (Vector(q) for q in p[i - 1:i + 3])
        for k in range(per):
            t = k / per
            out.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    out.append(Vector(pts[-1])); return out
FX = 1325
def mirrored(half):
    right = [(FX + q.x, q.y) for q in half]
    left = [(FX - q.x, q.y) for q in reversed(half)]
    return [(X(a), Y(b)) for a, b in right + left]
def body(grow=0.0):
    half = [(34, 98), (30, 108), (20, 126), (15, 146), (19, 160), (33, 182), (43, 204), (41, 219), (30, 229)]
    return mirrored(spline2([(a + grow, b + (grow if b > 200 else -grow if b < 110 else 0)) for a, b in half], 8))
poly(body(9), 0.30, 0.52, BRASS, 0.07, "back")
CREAM = enamel("cream", (0.92, 0.83, 0.62), 0.1)
_b = CREAM.node_tree.nodes["Principled BSDF"]; _b.inputs["Emission Color"].default_value = (0.92, 0.80, 0.56, 1); _b.inputs["Emission Strength"].default_value = 0.16
COFFEE = enamel("coffee", (0.085, 0.028, 0.009), 0.06)
poly(body(0), 0.50, 0.62, CREAM, 0.055, "glass")
coffee_half = spline2([(31, 185), (41, 204), (39, 217), (28, 226)], 8)
poly(mirrored(coffee_half), 0.60, 0.645, COFFEE, 0.02, "coffee")
def wire(pts, z, r=1.9, mat=POLISH, cyc=True):
    tube_path([(a, b, z) for a, b in pts], r / 100, mat, cyclic=cyc)
wire(body(0), 0.625, 2.6)
wire(mirrored(coffee_half), 0.648, 1.5)
# a highlight stroke painted on the glaze, and the poured surface
tube_path([P(FX - 25, 104, 0.63), P(FX - 18, 118, 0.635), P(FX - 12, 134, 0.63)], 0.02, enamel("white", (0.95, 0.9, 0.78)), cyclic=False)
tube_path([P(FX - 29, 186, 0.652), P(FX, 190, 0.655), P(FX + 29, 186, 0.652)], 0.022, enamel("crema", (0.45, 0.22, 0.07)), cyclic=False)
rrect(FX, 96, 86, 11, 5, 0.46, 0.72, POLISH, 0.045)
# the wooden collar and its red tie
collar = enamel("collar", (0.34, 0.12, 0.028), 0.2)
poly(mirrored(spline2([(24, 126), (19, 146), (23, 162)], 8)), 0.56, 0.70, collar, 0.05, "collar")
for yy in (127, 161): wire([(X(FX - 24), Y(yy)), (X(FX + 24), Y(yy))], 0.69, 2.2, cyc=False)
RED = enamel("tie", (0.36, 0.012, 0.008), 0.14)
tube_path([P(FX - 17, 144, 0.71), P(FX, 147, 0.75), P(FX + 17, 144, 0.71)], 0.04, RED, cyclic=False)
for s in (-1, 1):
    tube_path([P(FX + s * 3, 146, 0.76), P(FX + s * 16, 136, 0.79), P(FX + s * 27, 140, 0.76), P(FX + s * 24, 151, 0.74), P(FX + s * 4, 148, 0.77)], 0.033, RED, cyclic=False)
    taper([P(FX + s * 2, 149, 0.76), P(FX + s * 9, 166, 0.74), P(FX + s * 16, 179, 0.68)], [0.038, 0.034, 0.018], RED)
sphere(0.075, P(FX, 146, 0.78), RED, (1.1, 1, 0.7))
# raised brass steam
for dx, lift, sc in ((-21, 0, 0.85), (1, -10, 1.0), (22, 2, 0.8)):
    pts, rad = [], []
    for i in range(25):
        t = i / 24
        pts.append(P(FX + dx + 9 * sc * math.sin(t * 2.0 * math.pi), 84 + lift - 40 * sc * t, 0.50))
        rad.append(0.012 + 0.04 * sc * math.sin(math.pi * (0.12 + 0.8 * t)))
    taper(pts, rad, POLISH)
# chips at the rim of the glaze, where the brass shows
for q in random.sample(body(-1.5), 9):
    sphere(random.uniform(0.025, 0.045), (q[0], q[1], 0.622), OLD, (1.0, random.uniform(0.5, 1.0), 0.28))
screw(FX, 222, 0.66, 5)

if PHONE:    # centre the lockup by its own measured edges
    bpy.context.view_layer.update()
    pts = [o.matrix_world @ Vector(c) for o in scene.collection.objects if o not in _seen and o.type in ("MESH", "CURVE") for c in o.bound_box]
    x0, x1 = min(p.x for p in pts) * 100 + 1000, max(p.x for p in pts) * 100 + 1000
    y0, y1 = 720 - max(p.y for p in pts) * 100, 720 - min(p.y for p in pts) * 100
    s_ = min(820 / (x1 - x0), 132 / (y1 - y0))
    print("TITLE phone", round(x1 - x0), round(y1 - y0), round(s_, 3), "->", round((x1 - x0) * s_), "x", round((y1 - y0) * s_))
    anchor("flask", FX, 150, 0.6)
    group(((x0 + x1) / 2, (y0 + y1) / 2), (540, 264), s_)
else:
    group()
# ---------- the mint bar in its brass channel, badge bolted over ----------
MINT = soiled(material("mint", (0.20, 0.47, 0.34), 0.12, coat=0.5, transmission=0.15, ior=1.5), 0.8)
def flare(x, off):   # ribs drawn in at the middle, flaring to the sides
    return 310 + off * (0.34 + 0.66 * min(abs(x - 1000) / 955, 1) ** 1.5)
def rib(off, rad, mat, z):
    tube_path([P(45 + 1910 * i / 80, flare(45 + 1910 * i / 80, off), z) for i in range(81)], rad / 100, mat, cyclic=False)
bed = [(X(45 + 1910 * i / 80), Y(flare(45 + 1910 * i / 80, -31))) for i in range(81)]
bed += [(X(45 + 1910 * i / 80), Y(flare(45 + 1910 * i / 80, 31))) for i in range(80, -1, -1)]
poly(bed, -0.02, 0.04, material("mintbed", (0.30, 0.55, 0.40), 0.35), 0, "mintbed")
for i in range(6): rib(-25 + 10 * i, 5.3, MINT, 0.09)
for off in (-35, 35): rib(off, 4.6, POLISH, 0.14)
for x in (45, 1955): rrect(x, 310, 16, 96, 6, 0.0, 0.28, POLISH, 0.05); screw(x, 278, 0.28, 5); screw(x, 342, 0.28, 5)
group((1000, 310), (540, 968), 0.515, 0.95)
rrect(1000, 310, 150, 72, 30, 0.02, 0.30, BRASS, 0.07)
rrect(1000, 310, 116, 54, 24, 0.28, 0.35, enamel("maroon", (0.10, 0.008, 0.006), 0.1), 0.02)
ring(1000, 310, 116, 54, 24, 0.35, 2.6, POLISH)
words("C&C", 1000, 310, 44, 0.37, POLISH, extrude=0.03, round_=0.009)
for x in (934, 1066): screw(x, 310, 0.31, 7)

group((1000, 310), (540, 968), 0.95)
# ---------- the speaker: woven cloth, thick bars standing clear of it ----------
# mock: fine burlap, open weave, a few snags and thick spots
def straw(i, color):
    m = material("straw%d" % i, color, 0.85); w = N(m); xyz = w.xyz(w.coords())
    ax = w.math("ABSOLUTE", w.math("DIVIDE", w.math("SUBTRACT", xyz[0], X(330)), 2.55))
    ay = w.math("ABSOLUTE", w.math("DIVIDE", w.math("SUBTRACT", xyz[1], Y(692)), 2.80))
    # fibre to fibre variation, quiet clouds, and a light browning at the edges only
    col = w.mix(w.ramp(w.noise(30, 3), 0.35, 0.65, 0.0, 0.55), w.now("Base Color"), tuple(c * 0.55 for c in color))
    col = w.mix(w.ramp(w.noise(0.9, 5), 0.40, 0.72, 0.0, 0.30), col, (0.150, 0.088, 0.040))
    col = w.mix(w.math("MULTIPLY", w.ramp(w.math("MAXIMUM", ax, ay), 0.72, 1.0), 0.45), col, (0.085, 0.045, 0.018))
    w.set("Base Color", col)
    w.b.inputs["Specular IOR Level"].default_value = 0.15
    return m
STRAWS = [straw(i, c) for i, c in enumerate(((0.47, 0.315, 0.175), (0.53, 0.365, 0.210), (0.40, 0.260, 0.140), (0.50, 0.335, 0.185), (0.58, 0.410, 0.245)))]
rrect(330, 692, 540, 590, 30, -0.1, 0.03, material("behind", (0.020, 0.012, 0.006), 0.95), 0)
PITCH_C, AMP = 6.25, 0.013
SNAGS = ((250, 505, 15, 1), (439, 456, 17, 1), (402, 497, 6, 0), (323, 679, 17, 0), (133, 681, 12, 0), (537, 681, 13, 1))   # x, y, size, torn
def weave(x0, x1, y0, y1):
    r_ = random.Random(77)
    def thread(pts, rad):
        """One spun thread: a wandering thickness, with a slub here and there; pushed aside round a tear."""
        phase, slub = r_.uniform(0, 6.28), {r_.randrange(len(pts)) for _ in range(r_.choice((0, 0, 1, 2)))}
        out, radii = [], []
        for k, (x, y, z) in enumerate(pts):
            for sx_, sy_, size, torn in SNAGS:
                d = math.hypot(x - sx_, y - sy_)
                if d < size * 1.6:
                    f = (1 - d / (size * 1.6)) ** 2
                    if torn: x += (x - sx_) / max(d, 1) * 3.4 * f; y += (y - sy_) / max(d, 1) * 3.4 * f; z -= 0.02 * f
                    else: z += 0.035 * f
                    x += r_.uniform(-1.4, 1.4) * f; y += r_.uniform(-1.4, 1.4) * f
            near = min(abs(k - q) for q in slub) if slub else 99
            out.append(P(x, y, z)); radii.append((1 + 0.13 * math.sin(k * 0.21 + phase) + r_.uniform(-0.09, 0.09)) * (1 + 0.55 * math.exp(-(near / 3.0) ** 2)))
        o = tube_path(out, rad, r_.choice(STRAWS), cyclic=False, res=1)
        for q, k in zip(o.data.splines[0].points, radii): q.radius = k
    nx, ny = int((x1 - x0) / PITCH_C), int((y1 - y0) / PITCH_C)
    for i in range(nx):       # warp, each thread drifting a little
        x, drift, ph = x0 + (i + 0.5) * PITCH_C + r_.uniform(-0.5, 0.5), r_.uniform(0.2, 0.8), r_.uniform(0, 6.28)
        thread([(x + drift * math.sin(j * 0.03 + ph) + r_.uniform(-0.22, 0.22), y0 + j * PITCH_C / 2, 0.10 + AMP * math.cos(math.pi * (j / 2 - 0.5) + math.pi * i)) for j in range(ny * 2 + 1)], r_.uniform(0.0185, 0.0235))
    for j in range(ny):       # weft, a touch thicker
        y, drift, ph = y0 + (j + 0.5) * PITCH_C + r_.uniform(-0.5, 0.5), r_.uniform(0.2, 0.9), r_.uniform(0, 6.28)
        thread([(x0 + i * PITCH_C / 2, y + drift * math.sin(i * 0.03 + ph) + r_.uniform(-0.22, 0.22), 0.10 - AMP * math.cos(math.pi * (i / 2 - 0.5) + math.pi * j)) for i in range(nx * 2 + 1)], r_.uniform(0.0195, 0.0255))
    # frayed ends and little burrs at the snags, and loose fuzz all over
    def fibre(x, y, ln, rad, z):
        a_, bend = r_.uniform(0, 6.28), r_.uniform(-1.6, 1.6)
        tube_path([P(x + ln * t / 5 * math.cos(a_ + bend * t / 5), y + ln * t / 5 * math.sin(a_ + bend * t / 5), z + 0.03 * math.sin(math.pi * t / 5)) for t in range(6)], rad, r_.choice(STRAWS), cyclic=False, res=1)
    for sx_, sy_, size, torn in SNAGS:
        for _ in range(int(size * (1.1 if torn else 1.8))):
            q, a_ = size * (r_.uniform(0.45, 1.0) if torn else r_.uniform(0, 0.75)), r_.uniform(0, 6.28)
            fibre(sx_ + q * math.cos(a_), sy_ + 0.7 * q * math.sin(a_), r_.uniform(4, 11), r_.uniform(0.007, 0.015), 0.125)
    for _ in range(420): fibre(r_.uniform(x0, x1), r_.uniform(y0, y1), r_.uniform(4, 13), r_.uniform(0.0025, 0.0045), 0.118)
# the old cloth's throws of the dice, so leaves, berries and screws after it stay where they were
for n_, m_ in ((34, 37), (37, 34)):
    for _ in range(n_):
        for _ in range(m_ * 4 + 3): random.uniform(0, 1)
        random.choice(STRAWS)
weave(75, 585, 412, 972)
ring(330, 692, 548, 598, 44, 0.3, 22, BRASS)
ring(330, 692, 496, 546, 22, 0.16, 7, POLISH)
ring(330, 692, 582, 632, 58, 0.08, 7, BRASS)
for x, y in ((70, 432), (590, 432), (70, 952), (590, 952)): screw(x, y, 0.50, 10)
BARS = dusted(BRASS)
def bar(pts, r=10.5, z=0.55):
    tube_path([P(a, b, z) for a, b in pts], r / 100, BARS, cyclic=False)
L, R_, T, B = 84, 576, 420, 964
base = (330, 1000)
def clip(a):
    c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
    reach = min((base[1] - T) / s, 246 / abs(c) if abs(c) > 1e-6 else 1e9)
    return (base[0] + reach * c, base[1] - reach * s)
for a in (28, 48, 70, 110, 132, 152):
    c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
    bar([(base[0] + 100 * c, base[1] - 100 * s), clip(a)], 7.5, 0.50)
for r in (240, 420):
    pts = [(base[0] + r * math.cos(math.radians(a)), base[1] - r * math.sin(math.radians(a))) for a in range(0, 181, 3)]
    bar([p for p in pts if L <= p[0] <= R_ and p[1] <= B], 9, 0.56)
for side in (-1, 1):
    bar([(330 + side * (16 + 40 * math.sin(t / 40 * math.pi) ** 2), 850 - 430 * t / 40) for t in range(41)], 9, 0.62)
    curl = [(330 + side * (158 + (52 - 38 * t / 60) * math.cos(t / 60 * 9.0 + 0.0)), 545 - (52 - 38 * t / 60) * math.sin(t / 60 * 9.0)) for t in range(61)]
    bar([(330 + side * 96, 850), (330 + side * 150, 700)] + curl, 8.5, 0.66)
    fx, fy = 330 + side * 180, 800
    for k in range(6):
        a = math.radians(k * 60 + 90)
        o = sphere(1.0, P(fx + 25 * math.cos(a), fy - 25 * math.sin(a), 0.66), BRASS, (0.19, 0.11, 0.07)); o.rotation_euler = (0, 0, a)
    cylinder(0.12, 0.1, P(fx, fy, 0.71), OLD, bevel=0.03)
    sphere(0.085, P(fx, fy, 0.76), POLISH)
# now playing plate, on two screws
PLATE = lit(aged(curved(material("brushed", (0.82, 0.58, 0.24), 0.3, 1.0), 2.0, 0.07, 0.9, 0.05, 1.1), 0.5))
rrect(330, 893, 452, 118, 16, 0.58, 0.80, PLATE, 0.05)
ENGRAVE = material("engrave", (0.022, 0.010, 0.003), 0.55)
words("NOW PLAYING", 330, 862, 34, 0.805, ENGRAVE, SERIF, extrude=0.002, round_=0.0, spacing=1.18)
anchor("title", 330, 915, 0.805); anchor("title_top", 330, 886, 0.805); anchor("title_left", 127, 915, 0.805); anchor("title_right", 533, 915, 0.805)
screw(127, 893, 0.80, 11); screw(533, 893, 0.80, 11)

group((330, 692), (343, 1295), 0.83)
# ---------- coffee branches: cast stems and leaves, glossy cherries ----------
def leaf(root, ang, length, width, z0, curl, mat):
    d = Vector((math.cos(ang), math.sin(ang))); nr = Vector((-d.y, d.x))
    N, M = 26, 16
    verts, faces = [], []
    for i in range(N + 1):
        t = i / N
        w = width * (math.sin(math.pi * min(t * 0.94 + 0.03, 1)) ** 0.8) * (1 - 0.35 * t ** 3)
        for j in range(M + 1):
            c = j / (M / 2) - 1
            q = root + d * (length * t) + nr * (w * c + 6 * math.sin(t * 3.0) * (1 if curl > 0 else -1))
            vein = 0.022 * math.cos((t * 7 - abs(c) * 2.2) * math.pi * 2) * (abs(c) > 0.1) * (1 - abs(c))
            h = z0 + 0.20 * c * c + curl * t * t - 0.035 * (abs(c) < 0.07) + vein * 0.7
            verts.append(P(q.x, q.y, h))
    for i in range(N):
        for j in range(M):
            k = i * (M + 1) + j
            faces.append((k, k + 1, k + M + 2, k + M + 1))
    me = bpy.data.meshes.new("leaf"); me.from_pydata(verts, [], faces)
    o = add(bpy.data.objects.new("leaf", me), mat)
    s = o.modifiers.new("thick", "SOLIDIFY"); s.thickness, s.offset = 0.045, 0
    mid = [P(*(root + d * (length * i / 18) + nr * (6 * math.sin(i / 18 * 3.0) * (1 if curl > 0 else -1))), z0 + curl * (i / 18) ** 2 + 0.012) for i in range(18)]
    taper(mid, [0.034 * (1 - i / 20) for i in range(18)], POLISH)
LEAF = aged(bumpy(material("leafbrass", (0.72, 0.50, 0.17), 0.24, 1.0), 30, 0.05), 1.05)
def branch(x, side):   # side: which way the cherries lead, towards the dial
    y0, run = (858, 480) if PHONE else (824, 446)      # desktop: the lowest leaf stops short of the keys
    def stem(t): return Vector((x - side * 10 + side * 15 * math.sin(t * 3.4), y0 - run * t))
    taper([P(*stem(i / 40), 0.16 + 0.10 * math.sin(math.pi * i / 40)) for i in range(41)], [0.095 - 0.05 * i / 40 for i in range(41)], BRASS)
    for k, t in enumerate((0.07, 0.25, 0.43, 0.61, 0.79)):
        s = -side if k % 2 == 0 else -side
        r = stem(t)
        lean, long = random.uniform(34, 44), 90 - 4 * k
        if k == 0 and side > 0 and not PHONE: lean, long = 21, 82
        leaf(r, math.radians(90 + side * lean), long, 26 - k, 0.20, random.uniform(0.18, 0.46), LEAF)
        c = stem(t + 0.075) + Vector((side * (24 if PHONE else 9), 0))      # desktop: berries clear of the dial rim
        taper([P(*stem(t + 0.05), 0.22), P(c.x - side * 8, c.y + 4, 0.38)], [0.028, 0.022], BRASS)
        for dx, dy, dz in ((-8, -10, 0.40), (14, -2, 0.36), (-2, 13, 0.44), (16, 19, 0.32)):
            rr = random.uniform(0.125, 0.15)
            q = (c.x + side * dx + random.uniform(-2, 2), c.y + dy + random.uniform(-2, 2))
            sphere(rr, P(q[0], q[1], dz), random.choice(CHERRY), (1, 1.08, 1))
            sphere(0.022, P(q[0] + side * 3, q[1] + 4, dz + rr * 0.95), DARK)
    leaf(stem(1.0), math.radians(90 + side * 8), 52, 17, 0.22, 0.2, LEAF)
branch(690, 1)
group((692, 620), (106, 628), 0.94)
branch(1458, -1)
group((1456, 620), (974, 628), 0.94)

# ---------- the dial: approved face, under domed glass, in a heavy bezel ----------
def dial_outline(w, h): return [(a + X(1075), b + Y(611)) for a, b in rounded_outline(w / 100, h / 100, h * 0.47 / 100, 40)]
K = 626 / 1027
def D(x, y, z=0.0): return P(1075 + (x - 718) * K, 611 + (y - 690) * K, z)
poly(dial_outline(632, 446), -0.1, 0.10, BRASS, 0.04, "dialback")
face = material("face", rough=0.55)
n, link = face.node_tree.nodes, face.node_tree.links.new
b = n["Principled BSDF"]
tx = n.new("ShaderNodeTexImage"); tx.image = bpy.data.images.load(os.path.join(HERE, "out", "face_none.png")); tx.extension = "EXTEND"
hs = n.new("ShaderNodeMix"); hs.data_type, hs.blend_type = "RGBA", "MULTIPLY"; hs.inputs["Factor"].default_value = 1; hs.inputs["B"].default_value = (0.42, 0.42, 0.42, 1)
link(tx.outputs["Color"], hs.inputs["A"]); link(hs.outputs["Result"], b.inputs["Base Color"])
link(tx.outputs["Color"], b.inputs["Emission Color"]); b.inputs["Emission Strength"].default_value = 0.64
b.inputs["Specular IOR Level"].default_value = 0.1
fo = poly(dial_outline(600, 414), 0.08, 0.12, face, 0, "face")
uvl = fo.data.uv_layers.new(name="UVMap")
ox, oy, ow, oh = X(1075) - 313 / 100, Y(611) - 219.5 / 100, 626 / 100, 439 / 100
for p in fo.data.polygons:
    for li in p.loop_indices:
        v = fo.data.vertices[fo.data.loops[li].vertex_index].co
        uvl.data[li].uv = ((v.x - ox) / ow, (v.y - oy) / oh)
def oval(w, h, z, rad, mat): tube_path([(a, b_, z) for a, b_ in dial_outline(w, h)], rad / 100, mat)
oval(630, 443, 0.30, 17, dusted(BRASS, Y(640), 0.9)); oval(596, 409, 0.27, 6, dusted(POLISH, Y(640), 1.0)); oval(660, 473, 0.08, 7, OLD)
for dx in (-34, 34): cylinder(0.11, 0.46, P(1075 + dx, 392, 0.50), BRASS, (0, math.radians(90), 0), 32)
rrect(1075, 395, 122, 26, 6, 0.3, 0.52, BRASS, 0.04); screw(1075, 395, 0.53, 7)
for x, y in ((352, 462), (1086, 462), (339, 868), (1100, 868)): screw(*D(x, y)[:1] and ((D(x, y)[0] * 100 + 1000), (720 - D(x, y)[1] * 100)), 0.14, 8)
DIAL_PARTS = mark()
anchor("dial_l", 1075 - 316, 611, 0.3); anchor("dial_r", 1075 + 316, 611, 0.3); anchor("dial_t", 1075, 611 - 223, 0.3); anchor("dial_b", 1075, 611 + 223, 0.3)
for i_, (nx, ny) in enumerate(((978, 777), (595, 637), (862, 628), (506, 779), (740, 649))):   # rain bossa keys trio sax
    e_ = D(nx, ny, 0.12); anchor("name%d" % i_, e_[0] * 100 + 1000, 720 - e_[1] * 100, 0.12)
for i_, (nx, ny) in enumerate(((1061, 747), (468, 596), (908, 549), (392, 699), (658, 501))):
    e_ = D(nx, ny, 0.42); anchor("dot%d" % i_, e_[0] * 100 + 1000, 720 - e_[1] * 100, 0.42)
e_ = D(720, 833, 0.42); anchor("hub", e_[0] * 100 + 1000, 720 - e_[1] * 100, 0.42)
# the needle and its hub
m_ = mark()
NEEDLE = material("needle", (0.50, 0.008, 0.004), 0.05, 0.25, coat=1.0)
import sys as _sys; _sys.path.insert(0, HERE); import needle as nd
TIP = (400, 700)
if os.environ.get("DIAL"):          # DIAL=big or clear: the wider scale and its longer needle
    TIP, nd.LEN = (373, 687), 385
def A(along, across=0.0, z=0.42): return D(*nd.at(TIP, along, across), z)
taper([A(-nd.TAIL + 8), A(0), A(nd.RING_AT - nd.RING_R)], [0.022, 0.033, 0.024], NEEDLE)
taper([A(nd.RING_AT + nd.RING_R), A(nd.RING_AT + 70), A(nd.LEN)], [0.022, 0.017, 0.004], NEEDLE)
tube_path([A(nd.RING_AT + nd.RING_R * math.cos(i / 40 * 6.283), nd.RING_R * math.sin(i / 40 * 6.283)) for i in range(40)], 0.022, NEEDLE)
poly([D(*q)[:2] for q in nd.crescent(TIP)], 0.405, 0.438, NEEDLE, 0.012, "moon")
tag('needle', m_); m_ = mark()
cylinder(0.22, 0.26, D(720, 833, 0.28), POLISH, verts=48, bevel=0.04)
sphere(0.14, D(720, 833, 0.45), OLD, (1, 1, 0.6)); sphere(0.05, D(720, 833, 0.535), DARK)
tag('hub', m_); m_ = mark()
# domed glass: nearly clear, catching the lamp
glass = bpy.data.materials.new("cover"); glass.use_nodes = True
n, link = glass.node_tree.nodes, glass.node_tree.links.new
n.remove(n["Principled BSDF"])
tr = n.new("ShaderNodeBsdfTransparent"); gl = n.new("ShaderNodeBsdfGlossy"); gl.inputs["Roughness"].default_value = 0.03
lw = n.new("ShaderNodeLayerWeight"); lw.inputs["Blend"].default_value = 0.25
mr = n.new("ShaderNodeMapRange"); mr.inputs["To Min"].default_value, mr.inputs["To Max"].default_value = 0.003, 0.035
link(lw.outputs["Facing"], mr.inputs["Value"])
ms = n.new("ShaderNodeMixShader"); link(mr.outputs["Result"], ms.inputs["Fac"]); link(tr.outputs[0], ms.inputs[1]); link(gl.outputs[0], ms.inputs[2])
link(ms.outputs[0], n["Material Output"].inputs["Surface"])
def dome(outline, z0, hgt, mat, centre, rings=24):
    cx_, cy_ = centre; m = len(outline); verts, faces = [], []
    for i in range(rings):
        t = i / rings; s = math.cos(t * math.pi / 2)
        h = z0 + hgt * math.sin(t * math.pi / 2)
        verts += [(cx_ + (a - cx_) * s, cy_ + (b_ - cy_) * s, h) for a, b_ in outline]
    verts.append((cx_, cy_, z0 + hgt)); top = len(verts) - 1
    for i in range(rings - 1):
        for j in range(m):
            a = i * m + j; b_ = i * m + (j + 1) % m
            faces.append((a, b_, b_ + m, a + m))
    for j in range(m):
        faces.append(((rings - 1) * m + j, (rings - 1) * m + (j + 1) % m, top))
    me = bpy.data.meshes.new("dome"); me.from_pydata(verts, [], faces)
    return add(bpy.data.objects.new("dome", me), mat)
g_ = dome(dial_outline(590, 403), 0.30, 0.5, glass, (X(1075), Y(611)))
g_.visible_shadow = False
def glint(a0, a1, f0, f1, peak, name):
    """A soft crescent of reflected lamp lying on the dome."""
    mt = bpy.data.materials.new(name); mt.use_nodes = True
    n, link = mt.node_tree.nodes, mt.node_tree.links.new
    n.remove(n["Principled BSDF"])
    uv = n.new("ShaderNodeUVMap"); sep = n.new("ShaderNodeSeparateXYZ"); link(uv.outputs["UV"], sep.inputs[0])
    def hump(sock):
        m1 = n.new("ShaderNodeMath"); m1.operation = "MULTIPLY"; m1.inputs[1].default_value = math.pi; link(sock, m1.inputs[0])
        m2 = n.new("ShaderNodeMath"); m2.operation = "SINE"; link(m1.outputs[0], m2.inputs[0])
        m3 = n.new("ShaderNodeMath"); m3.operation = "POWER"; m3.inputs[1].default_value = 1.6; link(m2.outputs[0], m3.inputs[0])
        return m3.outputs[0]
    k = n.new("ShaderNodeMath"); k.operation = "MULTIPLY"; link(hump(sep.outputs["X"]), k.inputs[0]); link(hump(sep.outputs["Y"]), k.inputs[1])
    k2 = n.new("ShaderNodeMath"); k2.operation = "MULTIPLY"; k2.inputs[1].default_value = peak; link(k.outputs[0], k2.inputs[0])
    tr_ = n.new("ShaderNodeBsdfTransparent"); em = n.new("ShaderNodeEmission"); em.inputs["Color"].default_value = (1.0, 0.95, 0.85, 1)
    mixg = n.new("ShaderNodeMixShader"); link(k2.outputs[0], mixg.inputs["Fac"]); link(tr_.outputs[0], mixg.inputs[1]); link(em.outputs[0], mixg.inputs[2])
    link(mixg.outputs[0], n["Material Output"].inputs["Surface"])
    N, M = 60, 10; verts, faces, uvs = [], [], []
    for j in range(M + 1):
        f = f0 + (f1 - f0) * j / M
        for i in range(N + 1):
            a = math.radians(a0 + (a1 - a0) * i / N)
            cs, sn_ = math.cos(a), math.sin(a)
            verts.append((X(1075) + 2.95 * f * math.copysign(abs(cs) ** 0.62, cs), Y(611) + 2.01 * f * math.copysign(abs(sn_) ** 0.75, sn_), 0.86))
            uvs.append((i / N, j / M))
    for j in range(M):
        for i in range(N):
            q = j * (N + 1) + i; faces.append((q, q + 1, q + N + 2, q + N + 1))
    me = bpy.data.meshes.new(name); me.from_pydata(verts, [], faces)
    lay = me.uv_layers.new(name="UVMap")
    for p in me.polygons:
        for li in p.loop_indices: lay.data[li].uv = uvs[me.loops[li].vertex_index]
    o = add(bpy.data.objects.new(name, me), mt); o.visible_shadow = o.visible_diffuse = o.visible_glossy = False
glint(94, 134, 0.91, 0.99, 0.16, "glint")
tag('glass', m_)
for dx, dy in ((-150, -90), (0, 0), (150, -60)):
    point(1075 + dx, 611 + dy + 60, 0.75, 0.55, (1.0, 0.62, 0.28), 0.3)

group((1075, 611), (540, 628), 1.13)
m_valve = mark()
# ---------- the valve window: one thick ivory moulding, its lip rolling in to a deep opening ----------
def moulding_mat():
    m = material("moulding", (0.8, 0.7, 0.5), 0.2, coat=0.6)
    n, link = m.node_tree.nodes, m.node_tree.links.new
    bs = n["Principled BSDF"]; bs.inputs["Coat Roughness"].default_value = 0.1
    geo = n.new("ShaderNodeNewGeometry")
    sep = n.new("ShaderNodeSeparateXYZ"); link(geo.outputs["Position"], sep.inputs[0])
    nz = n.new("ShaderNodeTexNoise"); nz.inputs["Scale"].default_value = 1.1; nz.inputs["Detail"].default_value = 3
    link(geo.outputs["Position"], nz.inputs["Vector"])
    age = n.new("ShaderNodeValToRGB"); els = age.color_ramp.elements
    els[0].position, els[0].color = 0.35, (0.84, 0.72, 0.50, 1); els[1].position, els[1].color = 0.68, (0.92, 0.82, 0.62, 1)
    link(nz.outputs["Fac"], age.inputs["Fac"])
    deep = n.new("ShaderNodeMapRange"); deep.interpolation_type = "SMOOTHSTEP"
    deep.inputs["From Min"].default_value, deep.inputs["From Max"].default_value = -2.1, 0.1
    link(sep.outputs["Z"], deep.inputs["Value"])
    mx = n.new("ShaderNodeMix"); mx.data_type = "RGBA"
    link(deep.outputs["Result"], mx.inputs["Factor"])
    mx.inputs["A"].default_value = (0.035, 0.018, 0.008, 1)
    link(age.outputs["Color"], mx.inputs["B"])
    link(mx.outputs["Result"], bs.inputs["Base Color"])
    w = N(m)
    xyz = w.xyz(w.coords())
    du = w.math("DIVIDE", w.math("SUBTRACT", xyz[0], X(1750)), 2.1)
    dv = w.math("DIVIDE", w.math("SUBTRACT", xyz[1], Y(392)), 1.35)
    d = w.math("SQRT", w.math("ADD", w.math("POWER", du, 2), w.math("POWER", dv, 2)))
    heat = w.math("MULTIPLY", w.ramp(d, 0.55, 1.15, 1.0, 0.0), w.ramp(w.noise(2.6, 7), 0.3, 0.65, 0.75, 1.0))
    heat = w.math("MULTIPLY", heat, w.ramp(xyz[2], 0.2, 0.56, 1.0, 0.9))
    col = w.mix(w.math("MINIMUM", w.math("MULTIPLY", heat, 1.5), 1.0), w.now("Base Color"), (0.30, 0.085, 0.002))
    col = w.mix(w.math("MULTIPLY", w.math("MULTIPLY", heat, w.ramp(w.noise(5, 6), 0.42, 0.6)), 0.8), col, (0.11, 0.028, 0.002))
    col = w.mix(w.math("MULTIPLY", w.ramp(d, 0.05, 0.6, 1.0, 0.0), 0.45), col, (0.10, 0.035, 0.008))
    col = w.mix(w.math("MULTIPLY", w.ramp(w.ao(0.3), 0.5, 0.97, 0.7, 0.0), w.ramp(w.noise(3, 5), 0.3, 0.6, 0.6, 1.0)), col, (0.22, 0.12, 0.035))
    top = w.math("MULTIPLY", w.ramp(xyz[1], Y(545), Y(385)), w.ramp(w.noise(2.2, 7), 0.30, 0.66, 0.55, 1.0))
    col = w.mix(w.math("MULTIPLY", top, 0.88), col, (0.060, 0.022, 0.005))
    w.set("Base Color", col)
    return m
def loft(sections, mat, name, cx=1750, cy=690, n=24):
    rings = [[(x, y, z) for x, y in oblong(w, h, n, cx, cy)] for w, h, z in sections]
    m = len(rings[0]); verts = [v for r_ in rings for v in r_]; faces = []
    for i in range(len(rings) - 1):
        for j in range(m):
            a = i * m + j; c = i * m + (j + 1) % m
            faces.append((a, c, c + m, a + m))
    faces.append(tuple((len(rings) - 1) * m + j for j in range(m)))
    me = bpy.data.meshes.new(name); me.from_pydata(verts, [], faces)
    return add(bpy.data.objects.new(name, me), mat)
loft([(412, 626, 0.0), (411, 625, 0.22), (405, 619, 0.40), (394, 608, 0.51), (380, 594, 0.56), (366, 580, 0.54),
      (352, 566, 0.45), (336, 551, 0.29), (322, 538, 0.10), (312, 529, -0.10), (306, 523, -0.34), (302, 519, -0.8),
      (294, 511, -1.5), (282, 499, -2.05), (262, 480, -2.35), (230, 450, -2.45)], moulding_mat(), "moulding")
ring(1750, 690, 424, 638, 178, 0.05, 6, BRASS)

# ---------- the valve itself, whole, standing well back ----------
VZ = -1.0
UP = (math.radians(-90), 0, 0)
def V(dx, y, dz=0.0): return (X(1750) + dx, Y(y), VZ + dz)
def turned(profile, mat, y, segs=96):
    o = lathe(profile, mat, segs, loc=(X(1750), Y(y), VZ)); o.rotation_euler = UP; return o
def wirep(pts, r, mat, res=3, cyc=False): return tube_path(pts, r, mat, cyclic=cyc, res=res)
NICKEL = material("nickel", (0.55, 0.52, 0.47), 0.24, 1.0)
CERAMIC = material("ceramic", (0.80, 0.74, 0.60), 0.12, coat=1.0)
# a nine-pin miniature, after the photograph: pins, glass button, punched anode, micas, silvered crown
NICKEL = material("nickel", (0.62, 0.60, 0.56), 0.22, 1.0)
PINM = aged(material("pin", (0.42, 0.40, 0.36), 0.3, 1.0), 0.7)
COPPER = material("copper", (0.62, 0.24, 0.10), 0.3, 1.0)
CERAMIC = material("ceramic", (0.80, 0.74, 0.60), 0.12, coat=1.0)
turned([(0.0, 0.0), (1.02, 0.0), (1.06, 0.07), (1.00, 0.15), (0.90, 0.17), (0.0, 0.18)], BRASS, 940)
for y_, r in ((923, 0.93), (906, 0.89)):
    turned([(0.0, 0.0), (r - 0.07, 0.0), (r, 0.06), (r, 0.12), (r - 0.07, 0.18), (0.0, 0.19)], CERAMIC, y_)
PINS = [math.radians(90 + 36 * (k + 1)) for k in range(9)]   # nine on a circle, with the gap at the front
for a in PINS:
    c, sn = math.cos(a), math.sin(a)
    taper([V(0.47 * c, y_, 0.47 * sn) for y_ in (836, 880, 886, 893)], [0.043, 0.043, 0.032, 0.012], PINM)
    ring_ = [V(0.47 * c + 0.075 * math.cos(t / 16 * 6.283), 887, 0.47 * sn + 0.075 * math.sin(t / 16 * 6.283)) for t in range(16)]
    tube_path(ring_, 0.02, BRASS)
# envelope with its flat pressed button and the pinched-off tip
glassv = material("glassv", (0.985, 0.98, 0.975), 0.0, transmission=1.0, ior=1.45)
prof = [(0.60, 0.0), (0.71, 0.05), (0.76, 0.18), (0.76, 2.92), (0.73, 3.11), (0.62, 3.29), (0.42, 3.40), (0.18, 3.45), (0.11, 3.49), (0.09, 3.62), (0.11, 3.70), (0.08, 3.78), (0.0, 3.80)]
env_o = turned(prof + [(max(r - 0.016, 0), h - 0.014) for r, h in reversed(prof)], glassv, 840, 128)
env_o.visible_shadow = False
button = turned([(0.0, 0.0), (0.66, 0.0), (0.72, 0.07), (0.70, 0.17), (0.62, 0.20), (0.0, 0.20)], material("button", (0.95, 0.96, 0.95), 0.12, transmission=1.0, ior=1.45), 837)
button.visible_shadow = False
# copper and nickel leads climbing from the pins
for k, a in enumerate(PINS):
    c, sn = math.cos(a), math.sin(a)
    mat_ = COPPER if k % 2 == 0 else NICKEL
    tx_, tz_ = (0.36 * c, 0.30 * sn)
    wirep([V(0.47 * c, 836, 0.47 * sn), V(0.47 * c, 806 - (k % 3) * 6, 0.47 * sn), V(tx_, 794 - (k % 3) * 8, tz_), V(tx_, 752, tz_)], 0.019 if k % 2 == 0 else 0.015, mat_, 6)
wirep([V(-0.36, 796, 0.2), V(-0.34, 776, 0.36), V(0.05, 778, 0.42), V(0.07, 752, 0.36)], 0.018, COPPER, 6)
wirep([V(0.40, 802, 0.15), V(0.20, 800, 0.34), V(0.20, 770, 0.36)], 0.018, COPPER, 6)
# mica discs that clamp the works
MICA = material("micad", (0.86, 0.80, 0.68), 0.1, 0.0, coat=1.0, transmission=0.75, ior=1.25)
for y_ in (750, 614):
    o_ = turned([(0.0, 0.0), (0.72, 0.0), (0.72, 0.028), (0.0, 0.028)], MICA, y_, 18); o_.visible_shadow = False
    wirep([V(0.72 * math.cos(t / 18 * 6.283), y_ - 2, 0.72 * math.sin(t / 18 * 6.283)) for t in range(19)], 0.008, NICKEL, 3)
    for k in range(6):
        a = k / 6 * 6.283 + 0.5
        cylinder(0.034, 0.075, V(0.60 * math.cos(a), y_ - 3, 0.60 * math.sin(a)), NICKEL, UP, 10, 0.006)
# the anode: a bright pressed can, punched all over with rows of small holes, a window in front
def punched(name, holes=True, window=True):
    m = material(name, (0.66, 0.64, 0.60), 0.24, 1.0)
    n, link = m.node_tree.nodes, m.node_tree.links.new
    bs = n["Principled BSDF"]
    uv = n.new("ShaderNodeUVMap")
    sep = n.new("ShaderNodeSeparateXYZ"); link(uv.outputs["UV"], sep.inputs[0])
    def op(kind, a_, b_=None):
        k = n.new("ShaderNodeMath"); k.operation = kind
        for i, val in enumerate((a_, b_)):
            if val is None: continue
            if isinstance(val, (int, float)): k.inputs[i].default_value = val
            else: link(val, k.inputs[i])
        return k.outputs[0]
    # u, v are measured in hole pitches; every other row is shifted by half
    row = op("FLOOR", sep.outputs["Y"])
    u2 = op("ADD", sep.outputs["X"], op("MULTIPLY", op("MODULO", row, 2.0), 0.5))
    du = op("SUBTRACT", op("FRACT", u2), 0.5); dv = op("SUBTRACT", op("FRACT", sep.outputs["Y"]), 0.5)
    d = op("SQRT", op("ADD", op("MULTIPLY", du, du), op("MULTIPLY", dv, dv)))
    hole = op("LESS_THAN", d, 0.23)
    # each hole has a raised pressed collar
    hgt = op("MAXIMUM", op("SUBTRACT", 1.0, op("MULTIPLY", op("ABSOLUTE", op("SUBTRACT", d, 0.31)), 6.0)), 0.0)
    bump = n.new("ShaderNodeBump"); bump.inputs["Strength"].default_value = 0.8; bump.inputs["Distance"].default_value = 0.035
    link(hgt, bump.inputs["Height"]); link(bump.outputs["Normal"], bs.inputs["Normal"])
    if holes:
        tr = n.new("ShaderNodeBsdfTransparent"); mix_ = n.new("ShaderNodeMixShader")
        link(hole, mix_.inputs["Fac"]); link(bs.outputs[0], mix_.inputs[1]); link(tr.outputs[0], mix_.inputs[2])
        link(mix_.outputs[0], n["Material Output"].inputs["Surface"])
    return m
PUNCH = punched("punch")
PITCH = 0.062
def anode_can(rad, y0, y1, hole_c=655):
    nA, nY = 144, 72
    verts, faces, uvs = [], [], []
    for j in range(nY + 1):
        y = y0 + (y1 - y0) * j / nY
        for i in range(nA + 1):
            a = 2 * math.pi * i / nA
            verts.append(V(rad * math.sin(a), y, rad * 0.86 * math.cos(a)))
            uvs.append((a * rad / PITCH, (y1 - y) / 100 / (PITCH * 0.9)))
    for j in range(nY):
        for i in range(nA):
            k = j * (nA + 1) + i
            q = (k, k + 1, k + nA + 2, k + nA + 1)
            cxq = sum(verts[v][0] for v in q) / 4 - X(1750); cyq = sum(verts[v][1] for v in q) / 4
            front = sum(verts[v][2] for v in q) / 4 > VZ
            if front and (cxq / 0.155) ** 2 + ((cyq - Y(690)) / 0.21) ** 2 < 1: continue
            faces.append(q)
    me = bpy.data.meshes.new("can"); me.from_pydata(verts, [], faces)
    layer = me.uv_layers.new(name="UVMap")
    for p in me.polygons:
        for li in p.loop_indices: layer.data[li].uv = uvs[me.loops[li].vertex_index]
    o = add(bpy.data.objects.new("can", me), PUNCH)
    for y in (y0, y1):
        wirep([V(rad * math.sin(t / 48 * 6.283), y, rad * 0.86 * math.cos(t / 48 * 6.283)) for t in range(49)], 0.024, NICKEL, 4)
anode_can(0.54, 628, 742)
wirep([V(0.157 * math.sin(t / 48 * 6.283), 690 - 21.3 * math.cos(t / 48 * 6.283), 0.54 * 0.86 * 0.955) for t in range(49)], 0.018, NICKEL, 4)
# the pressed seam strip down the front, punched too, split round the window
def strip(y0, y1, w0, w1):
    z = 0.54 * 0.86 + 0.045
    verts = [V(-w0, y0, z), V(w0, y0, z), V(w1, y1, z), V(-w1, y1, z)]
    me = bpy.data.meshes.new("strip"); me.from_pydata(verts, [], [(0, 1, 2, 3)])
    layer = me.uv_layers.new(name="UVMap")
    for li, v in enumerate((0, 1, 2, 3)): layer.data[li].uv = ((verts[v][0] - X(1750)) / PITCH, verts[v][1] / (PITCH * 0.9))
    o = add(bpy.data.objects.new("strip", me), PUNCH)
    so_ = o.modifiers.new("thick", "SOLIDIFY"); so_.thickness, so_.offset = 0.012, 0
    for a_, b_ in ((0, 3), (1, 2), (0, 1), (3, 2)): wirep([verts[a_], verts[b_]], 0.013, NICKEL, 4)
strip(574, 668, 0.11, 0.125); strip(712, 764, 0.125, 0.095)
# works standing proud above the top mica: folded shields and support rods
SHIELD = bumpy(material("shield", (0.40, 0.38, 0.35), 0.34, 1.0), 40, 0.05)
for x_, w_, y0, y1, z_ in ((1722, 40, 578, 612, 0.1), (1771, 26, 590, 612, -0.12), (1790, 12, 572, 612, 0.05)):
    rrect(x_, (y0 + y1) / 2, w_, y1 - y0, 3, VZ + z_ - 0.03, VZ + z_ + 0.03, SHIELD, 0.015)
for dx, dz, top in ((-0.50, 0.0, 586), (0.50, 0.0, 596), (-0.2, -0.3, 570), (0.26, 0.28, 596)):
    wirep([V(dx, 760, dz), V(dx, top, dz)], 0.019, NICKEL, 6)
cylinder(0.23, 0.022, V(-0.05, 566, -0.05), NICKEL, UP, 32, 0.004)
# the glow: deep orange cathode sleeve and heater, seen through the holes, the window and past the micas
EMBER = material("ember", (0.2, 0.05, 0.01), 0.6, emit=(1.0, 0.07, 0.0), strength=1.7)
HOT = material("hot", (0.2, 0.08, 0.02), 0.6, emit=(1.0, 0.27, 0.008), strength=9)
cylinder(0.085, 1.20, V(0, 686), EMBER, UP, 32, 0.01)
# the sleeve's bands, dark against the glow, so it reads as a round part
for y_ in range(636, 748, 9):
    wirep([V(0.09 * math.cos(t / 24 * 6.283), y_, 0.09 * math.sin(t / 24 * 6.283)) for t in range(25)], 0.007, material("band%d" % y_, (0.16, 0.08, 0.04), 0.4, 0.8), 3)
# the white-hot heater loops showing past both ends of the sleeve
for y0_, y1_ in ((627, 606), (746, 768)):
    for dx in (-0.045, 0.045):
        wirep([V(dx - 0.03, y0_, 0.06), V(dx - 0.02, y1_, 0.08), V(dx, y1_ + (-4 if y1_ < y0_ else 4), 0.08), V(dx + 0.02, y1_, 0.08), V(dx + 0.03, y0_, 0.06)], 0.009, HOT, 3)
for x_ in (-0.31, 0.31):
    cylinder(0.05, 1.02, V(x_, 686, -0.05), EMBER, UP, 16, 0.005)
# grid spiral round the sleeve, catching its light
for dx in (-0.22, 0.22): wirep([V(dx, 625, 0.05), V(dx, 748, 0.05)], 0.014, NICKEL, 6)
wirep([V(0.22 * math.cos(t / 20 * 6.283), 632 + t / 20 * 9.0, 0.05 + 0.2 * math.sin(t / 20 * 6.283)) for t in range(20 * 12 + 1)], 0.0055, material("gridw", (0.75, 0.55, 0.3), 0.25, 1.0), 2)
# the flashed getter mirror lining the crown, its edge a little uneven
getter = bumpy(material("getter", (0.42, 0.43, 0.44), 0.055, 1.0), 3, 0.05)
turned([(0.742, 0.0), (0.744, 0.20), (0.72, 0.37), (0.61, 0.54), (0.41, 0.645), (0.18, 0.69), (0.0, 0.70)], getter, 546, 128)
ring_ = [V(0.744 * math.cos(t / 64 * 6.283), 546 + 1.6 * math.sin(t / 64 * 6.283 * 3), 0.744 * math.sin(t / 64 * 6.283)) for t in range(65)]
wirep(ring_, 0.007, material("gedge", (0.14, 0.12, 0.10), 0.2, 1.0), 3)
EMB = (1.0, 0.17, 0.004)
point(1750, 690, VZ + 0.30, 3.5, EMB, 0.05)
point(1716, 690, VZ - 0.05, 5, EMB, 0.08)
point(1784, 690, VZ - 0.05, 5, EMB, 0.08)
point(1750, 601, VZ + 0.1, 8, EMB, 0.08)
point(1750, 768, VZ + 0.15, 10, EMB, 0.08)
point(1750, 826, VZ + 0.05, 2.5, EMB, 0.1)
point(1662, 690, VZ - 0.6, 22, (1.0, 0.24, 0.015), 0.3)
point(1838, 690, VZ - 0.6, 22, (1.0, 0.24, 0.015), 0.3)
area((X(1750) - 2.6, Y(420), 3.4), 55, 2.0, (1.0, 0.92, 0.78), (X(1750), Y(690), 0))
point(1750, 495, -0.9, 5, (1.0, 0.72, 0.42), 0.25)
# narrow softboxes that only the glass and metal see, for the long streaks on real glass
for x_, w_, p_ in ((-3.2, 0.35, 26), (3.6, 0.2, 10)):
    l_ = bpy.data.lights.new("streak", "AREA"); l_.shape = "RECTANGLE"; l_.size, l_.size_y, l_.energy, l_.color = w_, 5.0, p_, (1.0, 0.93, 0.82)
    o_ = bpy.data.objects.new("streak", l_); o_.location = (X(1750) + x_, Y(690), VZ + 3.2)
    o_.rotation_euler = (Vector((x_, 0, 3.2))).to_track_quat("Z", "Y").to_euler()
    o_.visible_camera = o_.visible_diffuse = False; scene.collection.objects.link(o_)

anchor("tube_l", 1750 - 215, 690); anchor("tube_r", 1750 + 215, 690); anchor("tube_t", 1750, 690 - 325); anchor("tube_b", 1750, 690 + 325)
tag('valve', m_valve)
group((1750, 690), (810, 1295), 0.83)
# ---------- keys: thick ivory, sunk when down ----------
rrect(1073, 931, 846, 128, 20, 0.0, 0.16, BLACK, 0.06)
for x in (643, 1503):
    screw(x + 14 if x < 1000 else x - 14, 931, 0.17, 7)
def key(i, x):
    well = rrect(x, 931, 262, 100, 18, 0.14, 0.19, dusted(DARK, Y(931), 1.3), 0.03)
    ring(x, 931, 250, 91, 16, 0.19, 2.6, dusted(DARK, Y(931), 1.2))
    ring(x, 931, 266, 104, 20, 0.24, 7.5, POLISH)
    for down, name in ((False, "up"), (True, "down")):
        m_ = mark(); z = 0.42 if down else 0.74
        rrect(x, 931, 240, 82, 14, 0.14, z - 0.13, IVORY_DOWN, 0.035)
        cap_ = rrect(x, 931, 234, 76, 14, z - 0.20, z, IVORY_DOWN if down else IVORY, 0.12)
        cap_.modifiers["bevel"].segments = 2
        cap_.data.materials[0] = thumbed(cap_.data.materials[0], X(x), Y(931), 1.17, 0.38)
        ring(x, 931, 204, 52, 8, z + 0.004, 1.3, BRASS)
        tag(name, m_)
        anchor("key%d_%s" % (i, name), x, 931, z + 0.008)
    anchor("key%d_l" % i, x - 140, 931, 0.24); anchor("key%d_r" % i, x + 140, 931, 0.24)
    anchor("key%d_t" % i, x, 931 - 60, 0.24); anchor("key%d_b" % i, x, 931 + 60, 0.24)
INK_RED = enamel("inkred", (0.27, 0.008, 0.004), 0.2); INK = enamel("ink", (0.012, 0.006, 0.003), 0.2)
for i_, x_ in enumerate((800, 1072, 1350)): key(i_, x_)

group((1073, 931), (540, 1655), 1.13)
# ---------- sliders: deep slots, ridged Bakelite caps, engraved plates ----------
panel = rrect(1000, 1204, 1906, 326, 22, -0.05, 0.12, WALNUT_P, 0.03); set_uv(panel, 0.0, 0.085, (0.13, 0.41))
ring(1000, 1204, 1908, 328, 22, 0.16, 7, BRASS); ring(1000, 1204, 1880, 300, 12, 0.13, 2.2, POLISH)
LPL = aged(curved(material("lplate", (0.80, 0.57, 0.24), 0.32, 1.0), 2.4, 0.08, 6.0, 0.05, 0.3), 0.55)
CAP = bakelite((0.018, 0.009, 0.006))
DIV = aged(curved(material("divider", (0.74, 0.52, 0.21), 0.38, 1.0), 0.4, 0.04, 26.0, 0.10, 0.2), 0.6)
rrect(1129, 1204, 20, 276, 9, 0.10, 0.36, DIV, 0.07)
for dy_ in (1080, 1328): sink(1129, dy_, 0.36, 6)
for x, label, y in zip((225, 484, 742, 1000, 1258, 1516, 1775), ("Volume", "Bass", "Treble", "Warmth", "Rain", "Crackle", "Café"), (1133, 1153, 1175, 1148, 1200, 1207, 1213)):
    n_ = (225, 484, 742, 1000, 1258, 1516, 1775).index(x)
    LPL = plate_metal(int(x), 1.3 - 0.8 * WORN[label])
    pl = rrect(x, 1163, 102, 218, 12, 0.10, 0.46, LPL, 0.05)
    slot = rrect(x, 1163, 17, 162, 8, 0.02, 1.0, DARK, 0); hide(slot); cut(pl, slot)
    rrect(x, 1163, 17, 162, 8, 0.11, 0.13, DARK, 0)
    liner(x, 1163, 17, 162, 0.46)
    scuff(x, y, 102, 190, 0.4615, WORN[label], int(x))
    if label == "Bass": slip(x, 1264, 0.474, -0.5)
    if label == "Rain": slip(x, 1066, 0.474, 2.5)
    if label == "Volume": slip(x, 1264, 0.474, -2.6)
    if label == "Treble": slip(x, 1066, 0.474, 0.6)
    for i in range(11):
        yy = 1096 + i * 13.4; long = 22 if i % 5 == 0 else 14
        for s in (-1, 1): rrect(x + s * (16 + long / 2), yy, long, 2.6, 0.5, 0.46, 0.463, ENGRAVE, 0)
    for sy_ in (1066, 1264): sink(x, sy_, 0.47, 8)
    m_ = mark()
    rrect(x, y, 22, 20, 4, 0.1, 0.57, DARK, 0.01)
    rrect(x, y, 72, 50, 13, 0.56, 0.78, CAP, 0.07)
    for dy in (-15, -7, 7, 15):
        tube_path([P(x - 29, y + dy, 0.78), P(x + 29, y + dy, 0.78)], 0.030, CAP, cyclic=False)
    rrect(x, y, 60, 7, 2, 0.775, 0.805, material("line%d" % x, (0.82, 0.70, 0.46), 0.25, coat=0.6), 0.008)
    tag("cap%d" % n_, m_)
    anchor("cap%d" % n_, x, y, 0.805); anchor("full%d" % n_, x, 1096, 0.805); anchor("none%d" % n_, x, 1230, 0.805)
    anchor("slot%d_t" % n_, x, 1082, 0.46); anchor("slot%d_b" % n_, x, 1244, 0.46)
    # the engraved name plate
    rrect(x, 1325, 176, 58, 12, 0.10, 0.30, lit(plate_metal(int(x) + 1)), 0.075)
    words(label, x, 1324, 50, 0.304, ENGRAVE, extrude=0.002, round_=0.0015, width=138)
    sink(x - 74, 1325, 0.30, 6.5); sink(x + 74, 1325, 0.30, 6.5)

if PHONE:
    group()
    exec(open(os.path.join(HERE, "phone.py"), encoding="utf-8").read())
else:
    anchor("flask", FX, 135, 0.6)

exec(open(os.path.join(HERE, "passes.py"), encoding="utf-8").read())
