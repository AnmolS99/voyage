from earth import *


FIT = (565, 1160)


def scene():
    studio("#1a2640", look=(0, 0, 1.75), dist=14, elev=8, lens=84, down=.115, key=1.0, rim=1.7)
    R = 1.16
    c = (0, 0, 1.83)
    g = at(*c)
    earth(g @ rot(25, 0, 0) @ rot(0, 4, 0), R, -42, 180, -89.9, .18, 0)
    question(g @ on(R + .08, 0, 4) @ rot(-90, 0, 0) @ rot(4, 0, 0), .82)
    brass = mat("#e9b33c", .22, metal=.85, coat=.3)
    wood = mat("#a5673a", .42, coat=.5, bump=.25, scale=5, stretch=(1, 1, 7), mottle=.6, tint="#6b3a1c")
    tilt = g @ rot(0, 23, 0)
    a = np.linspace(-PI / 2 - .5, PI / 2 + .12, 140)
    tube(np.stack([-(R + .17) * np.cos(a), 0 * a, (R + .17) * np.sin(a)], 1), [.05], brass, 120, 24, tilt, up=(0, 1, 0))
    for s in (-1, 1):
        lathe([(1e-4, 0), (.05, 0), (.05, .12), (.085, .14), (.085, .2), (.05, .24), (1e-4, .26)], brass, 64, tilt @ rot(0 if s > 0 else 180, 0, 0) @ at(0, 0, R - .02))
    lathe([(1e-4, 0), (.78, 0), (.83, .03), (.83, .08), (.78, .12), (.6, .15), (.55, .2), (.3, .24), (.16, .3), (.12, .38), (.17, .43), (.12, .48), (.1, .53), (1e-4, .53)], wood, 160)
    lathe(rounded(.565, .035, .015, .17), brass, 160)
    cloud((-1.62, -.5, 1.12), .4, seed=1)
    cloud((1.6, .2, 2.75), .33, seed=2)
    plane(at(1.45, -.9, 1.35) @ rot(12, -24, 24) @ Matrix.Scale(.36, 4))
    star = mat("#ffd91f", .3, coat=.8, emit=.25)
    for x, z, s in ((-1.75, 2.75, .1), (1.95, 2.0, .07), (-1.95, 1.9, .06)):
        k = Sculpt()
        for i in range(5):
            q = i * 2 * PI / 5
            k.limb([(0, 0, 0), (math.sin(q) * .8, 0, math.cos(q) * .8)], [.42, .16], "#ffd91f", .2)
        k.build((-1.1, -.6, -1.1), (1.1, .6, 1.1), .05, star, at(x, -.3, z) @ rot(0, 14, 12) @ Matrix.Scale(s, 4))
