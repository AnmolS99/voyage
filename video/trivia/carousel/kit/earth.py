"""Voyage's Earth as a detailed toy: raised land, mountains, snow, forests and borders from shared/data."""
import json

from world import *

W, H = 4096, 2048
_maps = {}


def _pixels(name):
    i = bpy.data.images.load(f"{__import__('os').getcwd()}/data/textures/{name}")
    i.scale(W, H)
    a = np.empty(W * H * 4, "f")
    i.pixels.foreach_get(a)
    bpy.data.images.remove(i)
    return a.reshape(H, W, 4)[..., :3]


def _blur(a, sigma):
    fy, fx = np.fft.fftfreq(H)[:, None], np.fft.rfftfreq(W)[None]
    return np.fft.irfft2(np.fft.rfft2(a) * np.exp(-2 * (PI * sigma) ** 2 * (fx ** 2 + fy ** 2)), s=(H, W)).astype("f")


def maps():
    if not _maps:
        flat, photo, relief = _pixels("stylized_earth_texture.jpg"), _pixels("natural_earth_texture.jpg"), _pixels("relief.png")[..., 0]
        land = (flat[..., 1] > flat[..., 2]).astype("f")
        rough = np.abs(relief - np.median(relief))
        peak = _blur(rough, 7)
        light = photo.mean(-1)
        _maps.update(
            land=_blur(land, 1.7), shelf=_blur(land, 16),
            peak=np.clip(peak / np.quantile(peak[land > 0], .985), 0, 1.15),
            detail=np.clip(_blur(rough, 1) / .22, 0, 1),
            snow=_blur(((light > .62) & (np.ptp(photo, axis=-1) < .14) & (np.abs(np.linspace(-90, 90, H))[:, None] > 52)).astype("f") * land, 3),
            dry=_blur(np.clip((photo[..., 0] - photo[..., 1]) * 9 + (light - .4) * 1.6, 0, 1) * land, 3) / np.maximum(_blur(land, 3), .05),
        )
    return _maps


def look(name, lon, lat):
    a = maps()[name]
    x, y = (np.asarray(lon) + 180) / 360 * W - .5, np.clip((np.asarray(lat) + 90) / 180 * H - .5, 0, H - 1.001)
    x0, y0 = np.floor(x).astype(int), y.astype(int)
    u, v = x - x0, y - y0
    g = lambda i, j: a[y0 + j, (x0 + i) % W]
    return (g(0, 0) * (1 - u) + g(1, 0) * u) * (1 - v) + (g(0, 1) * (1 - u) + g(1, 1) * u) * v


def height(lon, lat):
    t = np.clip((look("land", lon, lat) - .5) / .42, 0, 1)
    p = look("peak", lon, lat)
    return t * t * (3 - 2 * t) * .0045 + t * .004 * p - .004 * (t <= 0)


def unit(lon, lat, lon0):
    a, b = np.radians(np.asarray(lon) - lon0), np.radians(lat)
    return np.stack([np.cos(b) * np.sin(a), -np.cos(b) * np.cos(a), np.sin(b)], -1)


def _grid(name, lons, lats, lon0, radius, colors, material, xf):
    nu, nv = len(lons), len(lats)
    i = (np.arange(nv - 1)[:, None] * nu + np.arange(nu - 1)[None]).ravel()
    q = np.stack([i, i + 1, i + nu + 1, i + nu], 1)
    lon, lat = (a.ravel() for a in np.meshgrid(lons, lats))
    me = bpy.data.meshes.new(name)
    me.vertices.add(len(lon))
    me.vertices.foreach_set("co", (unit(lon, lat, lon0) * radius(lon, lat)[:, None]).astype("f").ravel())
    me.loops.add(q.size)
    me.loops.foreach_set("vertex_index", q.astype("i").ravel())
    me.polygons.add(len(q))
    me.polygons.foreach_set("loop_start", np.arange(0, q.size, 4, dtype="i"))
    me.attributes.new("col", "FLOAT_COLOR", "POINT").data.foreach_set("color", np.c_[colors(lon, lat), np.ones(len(lon))].astype("f").ravel())
    me.update()
    me.validate()
    return put(name, me, material, xf)


def _mix(a, b, t):
    return a * (1 - np.asarray(t)[:, None]) + b * np.asarray(t)[:, None]


def _land_color(lon, lat):
    fade = lambda x, a, b: np.clip((x - a) / (b - a), 0, 1)
    dry, peak, edge = look("dry", lon, lat), look("peak", lon, lat), look("land", lon, lat)
    wave = .5 + .5 * np.sin(lon * .16 + 1.5 * np.sin(lat * .11)) * np.sin(lat * .19 + 1)
    c = _mix(lin("#3aa04a"), lin("#66b944"), wave * .8)
    c = _mix(c, lin("#e6b765"), fade(dry, .42, .8))
    c = _mix(c, lin("#8d7350"), fade(peak, .5, .95) * .75)
    c = _mix(c, lin("#f0d08c"), 1 - fade(edge, .66, .86))
    c = _mix(c, lin("#e9f1f6"), np.maximum(fade(look("snow", lon, lat), .3, .6), fade(peak * (.7 + .5 * look("detail", lon, lat)), .82, .98)))
    return c * (.95 + .1 * look("detail", lon, lat))[:, None]


def _sea_color(lon, lat):
    shelf, edge = look("shelf", lon, lat), look("land", lon, lat)
    c = _mix(lin("#1570a3"), lin("#3cc0c9"), np.clip(shelf * 2.1, 0, 1) ** 1.15)
    return _mix(c, lin("#f2ffff"), np.clip(1 - np.abs(edge - .24) / .16, 0, 1) * .8)


def _borders(R, lon0, span, south, xf):
    """Lines where two countries meet. Coasts belong to one country, so they are left out."""
    rings, owners = [], {}
    for i, f in enumerate(json.load(open("data/world.geojson"))["features"]):
        g = f["geometry"]
        if "Polygon" not in g["type"]:
            continue
        for poly in [g["coordinates"]] if g["type"] == "Polygon" else g["coordinates"]:
            for ring in poly:
                rings.append([(round(x, 5), round(y, 5)) for x, y, *_ in ring])
                for p in rings[-1]:
                    owners.setdefault(p, set()).add(i)
    lines = []
    for ring in rings:
        p = np.array(ring)
        shared = np.array([len(owners[q]) > 1 for q in ring]) & (np.abs((p[:, 0] - lon0 + 180) % 360 - 180) < span) & (p[:, 1] > south)
        for run in np.split(np.arange(len(p)), np.where(np.diff(shared.astype(int)) != 0)[0] + 1):
            if len(run) > 1 and shared[run[0]]:
                q = p[run]
                k = np.r_[0, np.cumsum(np.hypot(*np.diff(q, axis=0).T))]
                along = np.linspace(0, k[-1], max(2, int(k[-1] / .12)))
                lines.append(np.stack([np.interp(along, k, q[:, 0]), np.interp(along, k, q[:, 1])], 1))
    cu = bpy.data.hair_curves.new("borders")
    cu.add_curves([len(l) for l in lines])
    p = np.vstack(lines)
    cu.position_data.foreach_set("vector", (unit(p[:, 0], p[:, 1], lon0) * (R * (1 + height(p[:, 0], p[:, 1])) + .0015 * R)[:, None]).astype("f").ravel())
    a = cu.attributes.get("radius") or cu.attributes.new("radius", "FLOAT", "POINT")
    a.data.foreach_set("value", np.full(len(p), .0013 * R, "f"))
    put("borders", cu, mat("#fff8e6", .6, emit=.15), xf)


def _copies(source, frames):
    for f in frames:
        o = bpy.data.objects.new("copy", source.data)
        o.matrix_world = f
        bpy.context.scene.collection.objects.link(o)
    bpy.data.objects.remove(source)


def _pick(n, lon0, span, south, weight, gap, count):
    """Random spots on land, weighted and kept apart."""
    r = np.random.default_rng(11)
    lon, lat = lon0 + r.uniform(-span, span, n), np.degrees(np.arcsin(r.uniform(math.sin(math.radians(south)), .985, n)))
    w = weight(lon, lat).astype("f")
    order = np.argsort(-w * r.uniform(.6, 1, n))
    order = order[w[order] > .2]
    p, kept = unit(lon, lat, lon0), []
    for i in order:
        if len(kept) == count:
            break
        if not kept or np.min(np.linalg.norm(p[kept] - p[i], axis=1)) > gap:
            kept.append(i)
    return lon[kept], lat[kept], w[kept]


def earth(xf, R, lon0=-38, span=112, south=-24, step=.1, props=1.0):
    """lon0 faces the camera. props scales the mountains and trees, or 0 leaves them out."""
    lons, lats = np.arange(lon0 - span, lon0 + span + step, step), np.arange(south, 90, step)
    _grid("land", lons, lats, lon0, lambda a, b: R * (1 + height(a, b)), _land_color, mat(attr="col", rough=.7, sheen=.25, bump=.5, scale=60 / R, detail=6), xf)
    _grid("sea", lons[::2], lats[::2], lon0, lambda a, b: np.full(len(a), R, float), _sea_color, mat(attr="col", rough=.42, coat=.22, coat_rough=.22, bump=.5, scale=26 / R, detail=3, sss=.08), xf)
    _borders(R, lon0, span, south, xf)
    if not props:
        return
    frame = lambda a, b, size, spin=0: xf @ on(R * (1 + height(a, b)), a - lon0, b, spin) @ Matrix.Scale(size * R, 4)
    snowy = lambda a, b: look("snow", a, b) > .35

    a, b, w = _pick(60000, lon0, span, south, lambda a, b: look("peak", a, b) * (look("land", a, b) > .95), .085, 30)
    n = 48
    t, k = np.meshgrid(np.linspace(0, 2 * PI, n, endpoint=False), np.linspace(0, 1, 26))
    t, k = t.ravel(), k.ravel()
    rad = (1 - k) ** .85 * (1 + .16 * np.sin(5 * t + 4 * k) * (1 - k * .5) + .09 * np.sin(11 * t + 2)) + .015
    i = np.arange(25 * n).reshape(-1, n)
    q = np.stack([i, np.roll(i, -1, 1), np.roll(i, -1, 1) + n, i + n], -1).reshape(-1, 4)
    snow = np.clip((k - .52 - .1 * np.sin(5 * t + 1) - .05 * np.sin(9 * t)) / .05, 0, 1)
    c = _mix(_mix(lin("#6f5440"), lin("#a58a6c"), k), lin("#e9f1f6"), snow)
    c = _mix(lin("#5da544"), c, np.clip(k / .16, 0, 1))
    peak = put("peak", raw(np.stack([rad * np.cos(t), rad * np.sin(t), k * 1.5 - .1], 1), q, c), mat(attr="col", rough=.75, bump=.4, scale=9))
    _copies(peak, [frame(x, y, props * (.007 + .012 * z), random.uniform(0, 360)) for x, y, z in zip(a, b, w)])

    a, b, w = _pick(60000, lon0, span, south, lambda a, b: (look("dry", a, b) < .45) * (look("land", a, b) > .98) * (look("peak", a, b) < .5) * ~snowy(a, b), .052, 150)
    cone = np.random.default_rng(3).random(len(a)) < np.clip((b - 38) / 16, 0, 1)
    pine = lathe([(1e-4, 0), (.16, 0), (.16, .35), (.75, .35), (.72, .45), (.4, 1.0), (.58, 1.0), (.55, 1.1), (.28, 1.6), (.4, 1.6), (.36, 1.7), (.05, 2.3), (1e-4, 2.32)], mat("#1f8044", .75, sheen=.4, mottle=.4, scale=3, tint="#8fe07a"), 20)
    s = Sculpt()
    for p, r in (((0, 0, 1.05), .62), ((.4, .1, .85), .42), ((-.38, -.15, .88), .44), ((.05, -.38, .92), .4), ((0, .35, .95), .4)):
        s.egg(p, r, "#ffffff", .1)
    s.limb([(0, 0, -.1), (0, 0, .5)], [.13], "#ffffff", .05)
    leafy = s.build((-1, -1, -.3), (1, 1, 1.8), .09, mat("#3a9f45", .75, sheen=.4, bump=.6, scale=8, mottle=.45, tint="#b6ec7c"))
    for tree, m in ((pine, cone), (leafy, ~cone)):
        _copies(tree, [frame(x, y, props * random.uniform(.0062, .0098), random.uniform(0, 360)) for x, y in zip(a[m], b[m])])
