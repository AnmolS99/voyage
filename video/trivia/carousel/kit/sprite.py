from world import *


FIT = None


def scene():
    studio("#d9c9b8", look=(0, 0, 0), dist=14, elev=6, lens=215, floor=False)
    plane(rot(16, -20, 22) @ Matrix.Scale(.72, 4))
