from kit import *

WOOL, PATCH, NOSE = "#fff4e2", "#a9602c", "#c4746a"


def goat(xf):
    body = Matrix(xf) @ rot(0, -18, 0)
    s = Sculpt()
    s.within(body)
    s.egg((.02, 0, 0), (.52, .33, .34), WOOL, .1)
    s.egg((-.32, 0, .03), (.34, .33, .34), WOOL, .2)
    s.egg((.32, 0, .02), (.32, .32, .37), WOOL, .2)
    s.limb([(.36, 0, .1), (.5, -.03, .42), (.58, -.06, .78)], [.3, .235, .22], WOOL, .16)
    legs = [[(.4, -.19, -.14), (.74, -.23, -.36), (1.0, -.25, -.24)], [(.4, .19, -.1), (.78, .22, -.12), (1.08, .22, .05)],
            [(-.44, -.19, -.1), (-.66, -.23, -.42), (-.98, -.25, -.56)], [(-.44, .19, -.1), (-.78, .22, -.28), (-1.12, .22, -.34)]]
    for p in legs:
        s.limb(p, [.21, .125, .098], WOOL, .1)
    s.limb([(-.58, 0, .2), (-.72, 0, .36), (-.76, 0, .52)], [.1, .1, .05], WOOL, .06)
    s.tint((-.2, -.3, .27), (.34, .3, .24), PATCH, .05)
    s.tint((-.42, -.3, .15), (.22, .3, .2), PATCH, .05)
    s.tint((-.78, 0, .52), (.2, .3, .16), PATCH, .05)
    s.end()
    head = body @ at(.64, -.12, 1.06) @ rot(0, 18, 0) @ rot(5, 5, 17)
    s.within(head)
    s.egg((0, 0, .06), (.5, .47, .46), WOOL, .12)
    s.limb([(0, -.18, -.03), (0, -.46, -.12), (0, -.66, -.17)], [.4, .3, .245], WOOL, .16)
    for i in (-1, 1):
        s.tint((i * .52, .12, .16), (.3, .42, .42), PATCH, .07)
        s.limb([(i * .4, .06, .16), (i * .7, .02, .12), (i * .98, -.05, -.06)], [.08, .15, .045], PATCH, .06)
        s.tint((i * .74, -.17, .07), (.2, .1, .075), "#eab19c", .05, (0, i * 24, 0))
        s.tint((i * .38, -.4, -.1), (.07, .2, .05), "#ffc4b0", .14)
    s.egg((0, -.885, -.08), (.115, .055, .07), NOSE, .03, ck=.02)
    for i in (-1, 1):
        s.egg((i * .055, -.94, -.082), (.02, .035, .014), "#6b2f2a", .012, ck=.012, cut=True)
    s.end()
    c = np.array(xf.translation)
    s.build(c - (1.6, 1.3, 1.1), c + (1.7, 1.0, 2.2), .018, mat(attr="col", rough=.75, sss=.2, sheen=.4))

    eyes = [land(s, head, i * .29, .13) for i in (-1, 1)]
    smile = [land(s, head, x, z)[0] for x, z in [(math.sin(a) * .165, -.215 - .055 * math.cos(a * 1.05)) for a in np.linspace(-1.5, 1.5, 15)]]
    lip = [land(s, head, 0, z)[0] for z in np.linspace(-.145, -.268, 6)]
    line = mat("#7a3a30", .6)
    toward = np.array(head.to_3x3() @ Vector((0, -1, 0))) * .012
    tube(np.array(smile) + toward, [.006, .014, .015, .014, .006], line, 60, 12)
    tube(np.array(lip) + toward, [.011], line, 20, 10)
    for p, n in eyes:
        eye(p, n, .125)

    hi, bi = np.array(head.inverted()), np.array(body.inverted())
    loc = lambda p, m: p @ m[:3, :3].T + m[:3, 3]
    seam = np.array(smile + lip)

    def keep(p):
        q, b = loc(p, hi), loc(p, bi)
        ok = np.ones(len(p), bool)
        for e, _ in eyes:
            ok &= np.linalg.norm(p - e, axis=1) > .1
        ok &= np.hypot(q[:, 0] / .115, (q[:, 2] + .08) / .072) + (q[:, 1] > -.8) * 9 > 1
        ok &= np.linalg.norm(p[:, None] - seam[None], axis=2).min(1) > .012
        for l in legs:
            ok &= np.linalg.norm(b - np.array(l[-1]), axis=1) > .075
        return ok

    def comb(p):
        q = loc(p, hi)
        on_head = (np.linalg.norm(q - (0, -.2, 0), axis=1) < .8)[:, None]
        face = np.stack([q[:, 0] * 1.1, np.full(len(q), .8), q[:, 2] * .7 + .05], 1) @ hi[:3, :3]
        return np.where(on_head, face / np.linalg.norm(face, axis=1)[:, None], np.array([-.55, 0, -.8]))

    def longer(p):
        q, b = loc(p, hi), loc(p, bi)
        L = 1 + 1.2 * np.exp(-((q[:, 0] / .17) ** 2 + ((q[:, 2] - .5) / .14) ** 2 + ((q[:, 1] + .08) / .22) ** 2))
        L += .7 * np.exp(-(((b[:, 0] - .6) / .2) ** 2 + ((b[:, 2] - .1) / .25) ** 2))
        front = np.clip((-q[:, 1] - .22) / .3, 0, 1) * (np.abs(q[:, 2]) < .6)
        return L * (1 - .68 * front)
    fur(s, 460000, .04, .0029, comb, .74, keep, longer, jitter=.14)

    horn = mat("#d9bd90", .45, sss=.25, coat=.2, bump=.2, scale=26, stretch=(1, 1, 3), mottle=.4, tint="#a87c4e")
    for i in (-1, 1):
        tube([(i * .15, .0, .42), (i * .19, .04, .6), (i * .27, .15, .75), (i * .37, .32, .81)], [.088, .074, .05, .016], horn, 120, 32, head, ridge=(9, .06))
    n = 5200
    a, r = rng.uniform(0, 2 * PI, n), np.sqrt(rng.random(n))
    roots = np.stack([.085 * r * np.cos(a), -.63 + .1 * r * np.sin(a), np.full(n, -.385)], 1)
    dirs = np.stack([-roots[:, 0] * 3.2, np.full(n, .02), np.full(n, -1.)], 1) + rng.normal(size=(n, 3)) * .06
    strands(roots, dirs, (.27 - .13 * r) * rng.uniform(.75, 1.1, n), lin(WOOL) * rng.uniform(.86, 1, (n, 1)), .0042, xf=head, points=7, bend=np.tile([0, .22, .05], (n, 1)))

    hoof = mat("#4a3226", .35, coat=.4, bump=.15, scale=20)
    for l in legs:
        a, b = np.array(l[1]), np.array(l[2])
        d = Vector(b - a).normalized()
        q = Matrix.Translation(Vector(b) + d * .06).to_4x4() @ (-d).to_track_quat("Z", "Y").to_matrix().to_4x4() @ Matrix.Scale(.8, 4)
        h = Sculpt()
        for i in (-1, 1):
            h.limb([(i * .055, 0, .09), (i * .066, 0, -.07)], [.08, .098], "#4a3226", .02)
        h.block((0, 0, -.2), (.4, .4, .06), .02, "#4a3226", .03, cut=True)
        h.build((-.22, -.18, -.2), (.22, .18, .22), .012, hoof, body @ q)

    # Leather collar with a goatherd's bell
    neck = body @ at(.47, -.025, .4) @ rot(4, 16, 0)
    lathe([(.24, -.048), (.29, -.05), (.302, -.036), (.302, .036), (.29, .05), (.24, .048)], mat("#2f86a6", .5, coat=.3, bump=.2, scale=40), 160, neck)
    brass = mat("#f0b43a", .22, metal=.9, coat=.2)
    hang = neck @ rot(0, 0, -52) @ at(.335, 0, -.04)
    w = Matrix.Translation(hang.translation)
    lathe([(1e-4, 0), (.035, -.004), (.062, -.03), (.075, -.09), (.1, -.145), (.1, -.16), (.088, -.16), (.065, -.1), (1e-4, -.06)], brass, 96, w)
    orb((0, 0, -.155), .03, brass, xf=w, seg=48)
    t = np.linspace(0, 2 * PI, 40)
    tube(np.stack([.03 * np.cos(t), 0 * t, .012 + .03 * np.sin(t)], 1), [.009], brass, 40, 10, w, up=(0, 1, 0), closed_ends=False)
