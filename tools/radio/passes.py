# Runs inside scene.py once everything is built: renders each layer the apps put together.
import json
from bpy_extras.object_utils import world_to_camera_view

bpy.context.view_layer.update()
def px(o):
    v = world_to_camera_view(scene, scene.camera, o.matrix_world.translation)
    return [round(v.x * W_, 1), round((1 - v.y) * H_, 1)]
def alive(objects):
    for o in objects:
        try: o.name; yield o
        except ReferenceError: pass

POINTS = {n: px(next(alive([e]))) for n, e in ANCHORS.items() if list(alive([e]))}
def box(name):
    return [int(POINTS[name + "_l"][0]), int(POINTS[name + "_t"][1]), int(POINTS[name + "_r"][0] + 1), int(POINTS[name + "_b"][1] + 1)]

def show(*names, on=True):
    for n in names:
        for o in TAGS.get(n, []):
            try: o.hide_render = not on
            except ReferenceError: pass
# the cutters stay hidden whatever a tag says
CUTTERS = [o for o in scene.collection.objects if o.hide_render]
def cutters():
    for o in CUTTERS: o.hide_render = True

def render(name, crop=None):
    cutters()
    if ONLY and name.split("_")[0] not in ONLY: return
    scene.render.use_border = scene.render.use_crop_to_border = bool(crop)
    if crop:
        scene.render.border_min_x, scene.render.border_max_x = crop[0] / W_, crop[2] / W_
        scene.render.border_min_y, scene.render.border_max_y = 1 - crop[3] / H_, 1 - crop[1] / H_
    scene.render.filepath = os.path.join(OUT, name + ".png")
    bpy.ops.render.render(write_still=True)

BOXES = {"dial": box("dial"), "tube": box("tube")}
for i in range(3): BOXES["key%d" % i] = box("key%d" % i)
if PHONE:
    for i in range(2): BOXES["tab%d" % i] = box("tab%d" % i)
    BOXES["panel"] = box("panel")
os.makedirs(OUT, exist_ok=True)
json.dump({"size": [W_, H_], "points": POINTS, "boxes": BOXES}, open(os.path.join(OUT, "layout.json"), "w"), indent=1)

face_images = {n: bpy.data.images.load(os.path.join(HERE, "out", "face_%s.png" % n), check_existing=True) for n in ["none", "0", "1", "2", "3", "4"]}
caps = ["cap%d" % i for i in range(8)]
show("needle", "hub", "down", *caps, on=False)
if PHONE: show("bankB_all", on=False)
render("plate")

show("up", on=False); show("down")
for n in BOXES:
    if n.startswith(("key", "tab")): render("down_" + n, BOXES[n])
show("down", on=False); show("up")

for i in range(5):
    tx.image = face_images[str(i)]
    render("face_%d" % i, BOXES["dial"])
tx.image = face_images["none"]

# the valve with its heater off
emit = [(m.node_tree.nodes["Principled BSDF"].inputs["Emission Strength"], m.node_tree.nodes["Principled BSDF"].inputs["Emission Strength"].default_value) for m in (EMBER, HOT)]
warm = [o for o in alive(TAGS["valve"]) if o.type == "LIGHT" and o.data.color.g < 0.5]
lit = [o.data.energy for o in warm]
for socket, _ in emit: socket.default_value = 0.0
for o in warm: o.data.energy *= 0.03
render("cold", BOXES["tube"])
for socket, v in emit: socket.default_value = v
for o, v in zip(warm, lit): o.data.energy = v

if PHONE:
    show("bankA_all", on=False); show("bankB_all"); show(*caps, on=False)
    render("room", BOXES["panel"])
    show("bankA_all"); show("bankB_all", on=False)

# the moving parts, each alone on a clear ground (the rest still lights and mirrors them)
scene.render.film_transparent = True
scene.render.image_settings.color_mode = "RGBA"
everything = [o for o in scene.collection.objects if o.type in ("MESH", "CURVE", "FONT")]
def alone(tag_name, file):
    mine = set(alive(TAGS.get(tag_name, [])))
    for o in everything: o.visible_camera = o in mine
    render(file)
show("needle", "hub")
alone("needle", "needle")
alone("hub", "hub")
show(*caps, on=False)
for bank in ([range(4), range(4, 8)] if PHONE else [range(7)]):
    show(*["cap%d" % i for i in bank])
    if PHONE and bank[0] == 4: show("bankB_all"); show("bankA_all", on=False); show(*["cap%d" % i for i in bank])
    for i in bank:
        alone("cap%d" % i, "cap_%d" % i)
    show(*["cap%d" % i for i in bank], on=False)
