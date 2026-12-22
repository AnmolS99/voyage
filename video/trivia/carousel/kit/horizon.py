from earth import *

FIT = None
FACING = -38  # Longitude under the question mark. Open ocean, so no country is singled out.


def scene():
    studio("#d98c59", look=(0, 0, 1.75), dist=14, elev=10, lens=84, down=.115, floor=False, key=1.1, fill=1.3, rim=1.4)
    R = 3.05
    g = at(0, 0, -.72)
    earth(g, R, FACING)
    question(g @ on(R + .5, 0, 37) @ rot(-90, 0, 0) @ rot(10, 0, -24), 1.1)
    b = g @ on(R, -25, 36, 24)
    boat(b @ at(0, 0, .04) @ rot(-34, 0, 0) @ Matrix.Scale(.6, 4))
    foam(b, .2, .55)
    plane(at(1.38, -2.3, 1.86) @ rot(14, -20, -24) @ Matrix.Scale(.4, 4))
    cloud((-1.98, .3, 3.2), .31, seed=1)
    cloud((1.98, 1.2, 3.35), .3, seed=2)
