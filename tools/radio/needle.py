# The needle after a chosen gauge: a slim arm through the hub, an open ring partway, a fine tip,
# and a short tail ending in a crescent that opens outward. All in the dial picture's coordinates.
import math
HUB = (720, 833)
LEN, RING_AT, RING_R, TAIL, MOON_R = 357, 160, 20, 94, 22

def frame(tip):
    dx, dy = tip[0] - HUB[0], tip[1] - HUB[1]
    k = math.hypot(dx, dy)
    u = (dx / k, dy / k)
    return u, (-u[1], u[0])

def at(tip, along, across=0.0):
    u, n = frame(tip)
    return (HUB[0] + u[0] * along + n[0] * across, HUB[1] + u[1] * along + n[1] * across)

def crescent(tip, steps=48):
    """A disc at the end of the tail with a bite taken from its outer side."""
    R, r, off = MOON_R, MOON_R * 0.82, MOON_R * 0.52          # bite radius and its shift outward
    # the two circles cross at +-a from the outward direction
    x = (R * R - r * r + off * off) / (2 * off)
    a = math.acos(x / R)
    b = math.atan2(R * math.sin(a), x - off)
    pts = []
    for i in range(steps + 1):
        t = a + (2 * math.pi - 2 * a) * i / steps              # round the outer rim, the long way
        pts.append(at(tip, -TAIL - R * math.cos(t), R * math.sin(t)))
    for i in range(1, steps):
        t = (2 * math.pi - b) - (2 * math.pi - 2 * b) * i / steps   # back along the bite
        pts.append(at(tip, -TAIL - off - r * math.cos(t), r * math.sin(t)))
    return pts

def draw(g, P, S, tip, shift, color):
    m = lambda q: P(q[0] + shift[0], q[1] + shift[1])
    w = int(9 * S)
    g.line([m(at(tip, -TAIL + 6)), m(at(tip, RING_AT - RING_R))], fill=color, width=w)
    g.line([m(at(tip, RING_AT + RING_R)), m(at(tip, LEN))], fill=color, width=int(6 * S))
    g.line([m(at(tip, RING_AT + RING_R * math.cos(i / 40 * 6.283), RING_R * math.sin(i / 40 * 6.283))) for i in range(41)], fill=color, width=int(7 * S))
    g.polygon([m(q) for q in crescent(tip)], fill=color)
