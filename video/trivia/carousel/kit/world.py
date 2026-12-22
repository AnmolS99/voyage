from kit import *


def plane(xf, red="#d02c1c", cream="#fff3e0"):
    s = Sculpt()
    s.limb([(-1.0, 0, .12), (-.45, 0, .04), (.25, 0, 0), (.72, 0, -.02)], [.1, .23, .31, .25], cream, .05, n=44)
    s.egg((.74, 0, -.02), (.2, .255, .255), cream, .06)
    s.tint((1.04, 0, -.02), (.36, .5, .5), red, .01)
    s.tint((-.1, 0, -.42), (1.3, .6, .3), red, .012)
    s.egg((.12, 0, .27), (.33, .2, .2), "#24496b", .015, ck=.008)
    s.tint((.12, 0, .27), (.03, .4, .4), cream, .008)
    s.slab((-.98, 0, .36), (.17, .3, .04), .16, red, .06, (90, 0, 0), ck=.02)
    s.slab((-.95, 0, .15), (.15, .48, .04), .15, red, .05, ck=.02)
    s.slab((.14, 0, -.08), (.27, 1.24, .06), .26, red, .05, ck=.02)
    for i in (-1, 1):
        s.tint((.14, i * .86, -.08), (.9, .07, .3), cream, .01)
        s.limb([(.1, i * .28, -.2), (.12, i * .32, -.4)], [.04, .035], cream, .03)
        s.limb([(-.38, i * .32, -.47), (.1, i * .32, -.49), (.52, i * .32, -.42)], [.05, .1, .055], cream, .04)
        for k in range(3):
            s.tint((-.28 - k * .2, i * .24, .08), (.055, .2, .055), "#24496b", .006)
    s.build((-1.3, -1.35, -.7), (1.05, 1.35, .8), .0135, mat(attr="col", rough=.32, coat=.6, coat_rough=.12, sss=.08), xf)
    gold = mat("#ffc93f", .3, coat=.6)
    orb((.98, 0, -.02), (.12, .085, .085), gold, xf=xf)
    for a in (25, 145, 265):
        orb((0, 0, .25), (.022, .06, .24), gold, xf=xf @ at(.99, 0, -.02) @ rot(a, 0, 0) @ rot(0, 0, 25), seg=48)


def cloud(c, s=1, xf=None, seed=0):
    k = Sculpt()
    r = np.random.default_rng(seed)
    for x, y, z, q in ((0, 0, 0, .5), (.52, -.04, -.1, .36), (-.52, .03, -.12, .35), (.22, .02, .24, .37), (-.24, -.05, .16, .34), (.9, 0, -.2, .2), (-.88, 0, -.21, .19)):
        k.egg((x, y, z), (q, q * .85, q * .88), "#ffffff", .09)
    base = (xf or Matrix()) @ at(*c) @ Matrix.Scale(s, 4)
    k.build((-1.2, -.6, -.6), (1.25, .6, .75), .03, mat("#ffffff", .9, sss=.4, sheen=.5, emit=.12), base)
    p, t, w = scatter(k.v, k.q, 90000)
    n = (k.n[t] * w).sum(1)
    d = n * .55 + rng.normal(size=p.shape) * .5
    d /= np.linalg.norm(d, axis=1)[:, None]
    strands(p - n * .01, d, rng.uniform(.015, .034, len(p)), np.ones((len(p), 3)) * .97, .0035, xf=base, curl=.3, points=6, material=mat("#ffffff", .9, sheen=.4, emit=.12))


def question(xf, s=1):
    """A thick enamel sign: bright domed face and amber sides."""
    a = np.radians(np.linspace(188, -38, 40))
    arc = np.stack([.33 * np.cos(a), .32 + .33 * np.sin(a)], 1)
    path = np.vstack([arc, smooth_path([(*arc[-1], 0), (.122, -.06, 0), (.016, -.21, 0), (0, -.33, 0)], 24)[1:, :2]])
    half, depth, bevel = .138, .15, .112

    def solid(flat):
        q = np.stack([flat + bevel, 0 * flat], 1)

        def at_depth(y):
            q[:, 1] = np.abs(y) - depth + bevel
            return np.linalg.norm(np.maximum(q, 0), axis=1) + np.minimum(q.max(1), 0) - bevel
        return at_depth

    def hook(p):
        d = np.full(len(p), 9, "f")
        for u, v in zip(path[:-1], path[1:]):
            e, r = v - u, p[:, (0, 2)] - u
            d = np.minimum(d, np.linalg.norm(r - np.clip(r @ e / (e @ e), 0, 1)[:, None] * e, axis=1))
        return solid(d - half)(p[:, 1])

    def dot(p):
        return solid(np.hypot(p[:, 0], p[:, 2] + .66) - .16)(p[:, 1])

    k = Sculpt()
    k._add(hook, "#f29a05", .001, None, False)
    k._add(dot, "#f29a05", .001, None, False)
    k.tint((0, -9.04, 0), (9, 9, 9), "#ffd60f", .03)
    k.build((-.56, -.2, -.88), (.56, .2, .84), .0065, mat(attr="col", rough=.16, sss=.05, coat=1, coat_rough=.03), xf @ Matrix.Scale(s, 4))


def boat(xf):
    s = Sculpt()
    s.egg((0, 0, 0), (.36, .17, .17), "#d9693f", .02)
    s.block((0, 0, .17), (.6, .4, .12), .01, "#8a5a36", .02, cut=True)
    s.build((-.42, -.22, -.22), (.42, .22, .12), .012, mat(attr="col", rough=.4, coat=.5), xf)
    tube([(0, 0, -.02), (0, 0, .62)], [.018, .014], mat("#8a5a36", .6), 20, 12, xf)
    sail = mat("#fff6e8", .8, sheen=.4, sss=.2)
    for sg, w, h in ((1, .3, .5), (-1, .22, .4)):
        sheet(lambda u, v: np.stack([sg * (.03 + w * u * (1 - v)), -.1 * np.sin(PI * u) * (1 - v), .08 + h * v], 1), 20, 24, sail, .01, xf)


def on(R, lon, lat, spin=0):
    """Frame standing on a globe: local z points away from the centre. lon 0 faces the camera."""
    return rot(0, 0, lon) @ rot(90 - lat, 0, 0) @ at(0, 0, R) @ rot(0, 0, spin)


def foam(xf, r, squash=.6):
    a = np.linspace(0, 2 * PI, 61)
    for k, o in ((1, .016), (1.35, .009)):
        tube(np.stack([r * k * np.cos(a), r * k * squash * np.sin(a), 0 * a], 1), [o], mat("#eafcff", .5, sss=.3), 61, 10, xf, closed_ends=False)
