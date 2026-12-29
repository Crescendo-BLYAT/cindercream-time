# Phone-only parts, in phone pixels (1080 x 2400). Runs inside scene.py.
def X(x): return (x - 540) / 100
def Y(y): return (1200 - y) / 100
def P(x, y, z=0.0): return (X(x), Y(y), z)

CX, CY = X(540), Y(628)
RAYS = 26
edges = [2 * math.pi * (i + 0.5) / RAYS for i in range(RAYS + 1)]
for i in range(RAYS):
    a0, a1 = edges[i], edges[i + 1]; mid = (a0 + a1) / 2
    o = poly([(CX, CY)] + [(CX + 24 * math.cos(a), CY + 24 * math.sin(a)) for a in (a0, mid, a1)], -0.4, 0.0, WALNUT_A if i % 2 else WALNUT_B, 0, "ray")
    set_uv(o, mid, 0.085, (random.random(), random.random()))
    for w_ in WCUT:
        if w_.type == "MESH" and math.sin(mid) < 0.3: cut(o, w_)
    sn = poly([(CX + rr * math.cos(a0) - w * math.sin(a0), CY + rr * math.sin(a0) + w * math.cos(a0)) for rr, w in ((0.05, -0.005), (24, -0.012), (24, 0.012), (0.05, 0.005))], -0.05, 0.003, OLD, 0, "string")
    for w_ in WCUT:
        if w_.type == "MESH" and math.sin(a0) < 0.3: cut(sn, w_)
# rim: from under the status bar to above the gesture bar
for (x, y, w, h, ang) in ((540, 88, 1120, 46, 0), (540, 2338, 1120, 46, 0), (8, 1213, 46, 2290, math.pi / 2), (1072, 1213, 46, 2290, math.pi / 2)):
    o = rrect(x, y, w, h, 20, -0.3, 0.40, EDGE, 0)
    m = o.modifiers.new("b", "BEVEL"); m.width, m.segments = 0.2, 8
    for p in o.data.polygons: p.use_smooth = True
    set_uv(o, ang, 0.12, (random.random(), random.random()))
rrect(540, 30, 1120, 76, 2, -0.3, 0.3, BLACK, 0)
rrect(540, 2384, 1120, 50, 2, -0.3, 0.3, BLACK, 0)
for inset, rad in ((30, 3.6), (44, 1.7)):
    ring(540, 1213, 1080 - 2 * inset, 2250 - 2 * inset, 22, 0.03, rad, POLISH, 8)
for cx_, cy_, sx, sy in ((8, 90, 1, 1), (1072, 90, -1, 1), (8, 2336, 1, -1), (1072, 2336, -1, -1)):
    corner_mount(cx_, cy_, sx, sy, 0.37)

# tabs, then four levers on their own panel
panel_ = rrect(540, 2015, 964, 510, 26, -0.05, 0.12, WALNUT_P, 0.03); set_uv(panel_, 0.0, 0.085, (0.13, 0.41))
ring(540, 2015, 966, 512, 26, 0.16, 7, BRASS); ring(540, 2015, 938, 484, 14, 0.13, 2.2, POLISH)
for i_, x in enumerate((307, 773)):
    ring(x, 1822, 444, 86, 18, 0.22, 6.5, POLISH)
    for down, name in ((False, "up"), (True, "down")):
        m_ = mark(); z = 0.40 if down else 0.66
        rrect(x, 1822, 424, 70, 12, 0.14, z - 0.12, IVORY_DOWN, 0.03)
        cap_ = rrect(x, 1822, 418, 64, 12, z - 0.19, z, IVORY_DOWN if down else IVORY, 0.11)
        cap_.modifiers["bevel"].segments = 2
        cap_.data.materials[0] = thumbed(cap_.data.materials[0], X(x), Y(1822), 2.09, 0.32)
        tag(name, m_)
        anchor("tab%d_%s" % (i_, name), x, 1822, z + 0.008)
    anchor("tab%d_l" % i_, x - 228, 1822, 0.22); anchor("tab%d_r" % i_, x + 228, 1822, 0.22)
    anchor("tab%d_t" % i_, x, 1822 - 49, 0.22); anchor("tab%d_b" % i_, x, 1822 + 49, 0.22)
LPL = aged(curved(material("lplatep", (0.80, 0.57, 0.24), 0.32, 1.0), 2.4, 0.08, 6.0, 0.05, 0.3), 0.55)
CAP = bakelite((0.018, 0.009, 0.006))
def levers(bank, labels, first):
  for n_, (x, label, y) in enumerate(zip((186, 422, 658, 894), labels, (1959, 1994, 2030, 1987))):
    b_ = mark()
    pl = rrect(x, 2016, 124, 268, 14, 0.10, 0.46, plate_metal(int(x), 1.3 - 0.8 * WORN[label]), 0.05)
    slot = rrect(x, 2016, 20, 204, 9, 0.02, 1.0, DARK, 0); hide(slot); cut(pl, slot)
    rrect(x, 2016, 20, 204, 9, 0.11, 0.13, DARK, 0)
    liner(x, 2016, 20, 204, 0.46)
    scuff(x, y, 124, 236, 0.4615, WORN[label], int(x))
    if label == "Bass": slip(x, 2136, 0.474, -0.5)
    for i in range(11):
        yy = 1932 + i * 16.8; long = 27 if i % 5 == 0 else 17
        for s_ in (-1, 1): rrect(x + s_ * (19 + long / 2), yy, long, 3, 0.5, 0.46, 0.463, ENGRAVE, 0)
    sink(x, 1897, 0.47, 9); sink(x, 2136, 0.47, 9)
    m_ = mark()
    rrect(x, y, 26, 24, 4, 0.1, 0.57, DARK, 0.01)
    rrect(x, y, 92, 62, 16, 0.56, 0.80, CAP, 0.08)
    for dy in (-19, -9, 9, 19):
        tube_path([P(x - 37, y + dy, 0.80), P(x + 37, y + dy, 0.80)], 0.037, CAP, cyclic=False)
    rrect(x, y, 76, 8, 2, 0.795, 0.83, material("linep%d" % x, (0.82, 0.70, 0.46), 0.25, coat=0.6), 0.008)
    tag("cap%d" % (first + n_), m_)
    anchor("cap%d" % (first + n_), x, y, 0.83)
    if bank == "bankA":
        anchor("full%d" % n_, x, 1932, 0.83); anchor("none%d" % n_, x, 2100, 0.83)
        anchor("slot%d_t" % n_, x, 1915, 0.46); anchor("slot%d_b" % n_, x, 2117, 0.46)
    rrect(x, 2207, 176, 62, 13, 0.10, 0.30, lit(plate_metal(int(x) + 1)), 0.08)
    words(label, x, 2206, 56, 0.304, ENGRAVE, extrude=0.002, round_=0.0015, width=115)
    sink(x - 74, 2207, 0.30, 6.5); sink(x + 74, 2207, 0.30, 6.5)
    TAGS.setdefault(bank, []).extend(o for o in scene.collection.objects if o not in b_ and o not in TAGS["cap%d" % (first + n_)])
    TAGS.setdefault(bank + "_all", []).extend(o for o in scene.collection.objects if o not in b_)
levers("bankA", ("Volume", "Bass", "Treble", "Warmth"), 0)
levers("bankB", ("Volume", "Rain", "Crackle", "Caf\u00e9"), 4)
anchor("panel_l", 58, 2015); anchor("panel_r", 1022, 2015); anchor("panel_t", 540, 1885); anchor("panel_b", 540, 2270)
