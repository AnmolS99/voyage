"""Blender kit: blended sculpts, fur, soft materials and a studio that renders each object with its shadow on a clear background."""
import bpy, math, random, sys
import numpy as np
import openvdb
from mathutils import Vector, Matrix, Euler

rng = np.random.default_rng(7)
random.seed(7)
PI = math.pi


def lin(h):
    if not isinstance(h, str):
        return np.array(h, float)[:3]
    c = np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)]) / 255
    return np.where(c <= .04045, c / 12.92, ((c + .055) / 1.055) ** 2.4)


def rot(x=0, y=0, z=0):
    return Euler([math.radians(a) for a in (x, y, z)]).to_matrix().to_4x4()


def at(*p):
    return Matrix.Translation(p)


# ---------- materials ----------
def mat(color="#ffffff", rough=.5, sss=0, sheen=0, coat=0, metal=0, bump=0, scale=8, detail=4, attr=None, mottle=0, trans=0, emit=0, image=None, coat_rough=.12, stretch=(1, 1, 1), tint=None):
    m = bpy.data.materials.new("m")
    t = m.node_tree
    n, l = t.nodes, t.links
    b = n["Principled BSDF"]
    set_ = lambda k, v: b.inputs[k].__setattr__("default_value", v)
    rgb = (*lin(color), 1)
    set_("Base Color", rgb)
    set_("Roughness", rough)
    set_("Metallic", metal)
    set_("Coat Weight", coat)
    set_("Coat Roughness", coat_rough)
    set_("Sheen Weight", sheen)
    set_("Sheen Roughness", .45)
    set_("Transmission Weight", trans)
    if sss:
        set_("Subsurface Weight", sss)
        set_("Subsurface Radius", (1, .45, .28))
        set_("Subsurface Scale", .06)
    out = None
    if attr:
        a = n.new("ShaderNodeAttribute")
        a.attribute_name = attr
        out = a.outputs["Color"]
    if image:
        i = n.new("ShaderNodeTexImage")
        i.image = image
        out = i.outputs["Color"]
    if bump or mottle:
        co = n.new("ShaderNodeTexCoord")
        mp = n.new("ShaderNodeMapping")
        mp.inputs["Scale"].default_value = stretch
        l.new(co.outputs["Object"], mp.inputs["Vector"])
        x = n.new("ShaderNodeTexNoise")
        x.inputs["Scale"].default_value = scale
        x.inputs["Detail"].default_value = detail
        l.new(mp.outputs["Vector"], x.inputs["Vector"])
        if bump:
            u = n.new("ShaderNodeBump")
            u.inputs["Strength"].default_value = bump
            u.inputs["Distance"].default_value = .02
            l.new(x.outputs["Fac"], u.inputs["Height"])
            l.new(u.outputs["Normal"], b.inputs["Normal"])
        if mottle:
            y = n.new("ShaderNodeMix")
            y.data_type, y.blend_type = "RGBA", "MULTIPLY"
            y.inputs["Factor"].default_value = mottle
            r = n.new("ShaderNodeValToRGB")
            r.color_ramp.elements[0].position, r.color_ramp.elements[1].position = .35, .65
            r.color_ramp.elements[0].color = (*(lin(tint) if tint else (.45, .45, .45)), 1)
            l.new(x.outputs["Fac"], r.inputs["Fac"])
            if out:
                l.new(out, y.inputs["A"])
            else:
                y.inputs["A"].default_value = rgb
            l.new(r.outputs["Color"], y.inputs["B"])
            out = y.outputs["Result"]
    if out:
        l.new(out, b.inputs["Base Color"])
    if emit:
        set_("Emission Strength", emit)
        set_("Emission Color", rgb)
        if out:
            l.new(out, b.inputs["Emission Color"])
    return m


def put(name, me, material=None, xf=None, smooth=True):
    o = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(o)
    if material:
        me.materials.append(material)
    if xf is not None:
        o.matrix_world = xf
    if smooth and hasattr(me, "shade_smooth"):
        me.shade_smooth()
    return o


def raw(points, faces, colors=None):
    me = bpy.data.meshes.new("g")
    me.from_pydata(np.asarray(points).tolist(), [], np.asarray(faces).tolist() if not isinstance(faces, list) else faces)
    if colors is not None:
        a = me.attributes.new("col", "FLOAT_COLOR", "POINT")
        a.data.foreach_set("color", np.c_[colors, np.ones(len(colors))].astype("f").ravel())
    me.update()
    return me


# ---------- blended sculpting ----------
class Sculpt:
    """Shapes melt into each other by k. Colours blend with them."""

    def __init__(self):
        self.ops, self.stack = [], [Matrix()]

    def within(self, m):
        self.stack.append(self.stack[-1] @ m)
        return self

    def end(self):
        self.stack.pop()
        return self

    def _add(self, fn, color, k, ck, cut, local=None):
        w = self.stack[-1] @ (local or Matrix())
        m, size = np.array(w.inverted(), "f"), w.to_scale()[0]
        self.ops.append((lambda p: fn(p @ m[:3, :3].T + m[:3, 3]) * size, lin(color), k, ck, cut))
        return self

    def egg(self, c, r, color="#ffffff", k=.1, r3=(0, 0, 0), ck=None, cut=False):
        r = np.array([r] * 3 if np.isscalar(r) else r, "f")

        def f(p):
            a, b = np.linalg.norm(p / r, axis=1), np.linalg.norm(p / r ** 2, axis=1)
            return a * (a - 1) / np.maximum(b, 1e-6)
        return self._add(f, color, k, ck, cut, at(*c) @ rot(*r3))

    def limb(self, pts, rs, color="#ffffff", k=.08, ck=None, cut=False, n=14):
        pts, rs = smooth_path(pts, n), np.interp(np.linspace(0, 1, n), np.linspace(0, 1, len(rs)), rs)

        def f(p):
            d = np.full(len(p), 9, "f")
            for a, b, ra, rb in zip(pts[:-1], pts[1:], rs[:-1], rs[1:]):
                ab = b - a
                h = np.clip((p - a) @ ab / max(ab @ ab, 1e-9), 0, 1)
                d = np.minimum(d, np.linalg.norm(p - a - h[:, None] * ab, axis=1) - (ra + (rb - ra) * h))
            return d
        return self._add(f, color, k, ck, cut)

    def block(self, c, half, r=.05, color="#ffffff", k=.05, r3=(0, 0, 0), ck=None, cut=False):
        half = np.array(half, "f") - r

        def f(p):
            q = np.abs(p) - half
            return np.linalg.norm(np.maximum(q, 0), axis=1) + np.minimum(q.max(1), 0) - r
        return self._add(f, color, k, ck, cut, at(*c) @ rot(*r3))

    def slab(self, c, half, corner, color="#ffffff", k=.05, r3=(0, 0, 0), ck=None):
        """A flat plate with a rounded outline and soft edges."""
        a, b, t = half

        def f(p):
            q = np.maximum(np.abs(p[:, 0]) - a + corner, 0), np.maximum(np.abs(p[:, 1]) - b + corner, 0)
            o = np.hypot(*q) + np.minimum(np.maximum(np.abs(p[:, 0]) - a, np.abs(p[:, 1]) - b) + corner, 0) - corner + t
            z = np.abs(p[:, 2])
            return np.hypot(np.maximum(o, 0), z) + np.minimum(np.maximum(o, -1), 0) * 0 - t
        return self._add(f, color, k, ck, False, at(*c) @ rot(*r3))

    def ring(self, c, R, r, color="#ffffff", k=.05, r3=(0, 0, 0), ck=None):
        return self._add(lambda p: np.hypot(np.hypot(p[:, 0], p[:, 1]) - R, p[:, 2]) - r, color, k, ck, False, at(*c) @ rot(*r3))

    def tint(self, c, r, color, ck=.03, r3=(0, 0, 0)):
        """Colour only: paints an egg-shaped patch without changing the form."""
        self.egg(c, r, color, 1, r3, ck, "tint")
        return self

    def field(self, p, want_color=False):
        p = p.astype("f")
        d = np.full(len(p), 9, "f")
        c = np.zeros((len(p), 3), "f") if want_color else None
        for fn, col, k, ck, cut in self.ops:
            if cut == "tint" and not want_color:
                continue
            e = fn(p)
            if cut == "tint":
                pass
            elif cut:
                h = np.clip(.5 - .5 * (d + e) / k, 0, 1)
                d = d + (-e - d) * h + k * h * (1 - h)
            else:
                h = np.clip(.5 + .5 * (d - e) / k, 0, 1)
                d = d + (e - d) * h - k * h * (1 - h)
            if want_color:
                if ck is not None:
                    h = np.clip(.5 - .5 * e / ck, 0, 1) if cut == "tint" else np.clip(1.15 - e / ck, 0, 1)
                c += (col - c) * h[:, None]
        return (d, c) if want_color else d

    def grad(self, p, e=.004):
        g = np.stack([self.field(p + v) - self.field(p - v) for v in np.eye(3) * e], 1)
        return g / np.maximum(np.linalg.norm(g, axis=1), 1e-6)[:, None]

    def build(self, lo, hi, voxel=.02, material=None, xf=None, name="sculpt"):
        lo = np.array(lo, float)
        n = np.ceil((np.array(hi) - lo) / voxel).astype(int)
        out = np.empty(n, "f")
        yy, zz = np.meshgrid(np.arange(n[1]), np.arange(n[2]), indexing="ij")
        for i0 in range(0, n[0], 24):
            xs = np.arange(i0, min(n[0], i0 + 24))
            g = np.stack([np.repeat(xs, yy.size), np.tile(yy.ravel(), len(xs)), np.tile(zz.ravel(), len(xs))], 1) * voxel + lo
            out[xs] = self.field(g).reshape(len(xs), n[1], n[2])
        band = 4 * voxel
        grid = openvdb.FloatGrid(band)
        grid.copyFromArray(np.clip(out, -band, band))
        grid.transform = openvdb.createLinearTransform(voxel)
        v, q = grid.convertToQuads(isovalue=0)
        v = v.astype(float) + lo
        for _ in range(3):
            v = v - (self.field(v) * .9)[:, None] * self.grad(v)
        _, c = self.field(v, True)
        self.v, self.q, self.c, self.n = v, q[:, ::-1], c, self.grad(v)
        o = put(name, raw(v, self.q, c), material or mat(attr="col", rough=.6), xf)
        self.obj = o
        return o


def smooth_path(pts, n):
    pts = np.array(pts, float)
    if len(pts) < 3:
        return pts[0] + (pts[-1] - pts[0]) * np.linspace(0, 1, n)[:, None]
    p = np.vstack([2 * pts[0] - pts[1], pts, 2 * pts[-1] - pts[-2]])
    u = np.linspace(0, len(pts) - 1 - 1e-6, n)
    i = u.astype(int)
    t = (u - i)[:, None]
    a, b, c, d = p[i], p[i + 1], p[i + 2], p[i + 3]
    return .5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t ** 2 + (3 * b - a - 3 * c + d) * t ** 3)


# ---------- strands: fur, felt, grass ----------
def strands(roots, dirs, lens, colors, radius=.004, bend=None, points=5, material=None, xf=None, tip=.25, curl=.0, tipmix=None):
    k = len(roots)
    u = np.linspace(0, 1, points)[None, :, None]
    bend = np.zeros((k, 3)) if bend is None else bend
    pos = roots[:, None] + dirs[:, None] * lens[:, None, None] * u + bend[:, None] * lens[:, None, None] * u ** 2
    if curl:
        pos = pos + rng.normal(size=(k, 1, 3)) * curl * lens[:, None, None] * np.sin(u * 4)
    cu = bpy.data.hair_curves.new("strands")
    cu.add_curves([points] * k)
    cu.position_data.foreach_set("vector", pos.astype("f").ravel())
    r = (np.broadcast_to(np.asarray(radius).reshape(-1, 1), (k, 1)) * (1 - (1 - tip) * u[0, :, 0] ** 1.4)[None]).astype("f")
    a = cu.attributes.get("radius") or cu.attributes.new("radius", "FLOAT", "POINT")
    a.data.foreach_set("value", r.ravel())
    col = np.repeat(colors[:, None], points, 1)
    if tipmix is not None:
        col = col * (1 - u * .55) + lin(tipmix) * u * .55
        col = col * (.55 + .45 * u)
    a = cu.attributes.new("col", "FLOAT_COLOR", "POINT")
    a.data.foreach_set("color", np.concatenate([col, np.ones((k, points, 1))], 2).astype("f").ravel())
    return put("strands", cu, material or mat(attr="col", rough=.75, sheen=.3), xf)


def scatter(v, q, count, n=None):
    t = np.vstack([q[:, [0, 1, 2]], q[:, [0, 2, 3]]])
    a, b, c = v[t[:, 0]], v[t[:, 1]], v[t[:, 2]]
    x = np.cross(b - a, c - a)
    area = np.linalg.norm(x, axis=1)
    i = rng.choice(len(t), count, p=area / area.sum())
    r1, r2 = np.sqrt(rng.random(count)), rng.random(count)
    w = np.stack([1 - r1, r1 * (1 - r2), r1 * r2], 1)[..., None]
    return (v[t[i]] * w).sum(1), t[i], w


def fur(s, count, length=.05, radius=.0035, comb=(0, 0, -1), lay=.7, keep=None, longer=None, xf=None, sheen=.35, jitter=.25):
    p, t, w = scatter(s.v, s.q, count)
    nrm, col = (s.n[t] * w).sum(1), (s.c[t] * w).sum(1)
    if keep is not None:
        m = keep(p)
        p, nrm, col = p[m], nrm[m], col[m]
    comb = comb(p) if callable(comb) else np.broadcast_to(np.array(comb, float), p.shape)
    flat = comb - (comb * nrm).sum(1)[:, None] * nrm
    clump = np.sin(p * 23 + 1.7) @ np.array([[.5, .2, .1], [.1, .5, .3], [.3, .1, .5]]) * jitter
    d = nrm * (1 - lay * .55) + flat * lay + clump * .6 + rng.normal(size=p.shape) * jitter * .55
    d /= np.linalg.norm(d, axis=1)[:, None]
    L = length * rng.uniform(.6, 1.15, len(p)) * (longer(p) if longer else 1)
    col = np.clip(col * rng.uniform(.86, 1.08, (len(p), 1)), 0, 1)
    return strands(p - nrm * .006, d, L, col, radius, bend=flat * .45, xf=xf, material=mat(attr="col", rough=.8, sheen=sheen))


# ---------- plain geometry ----------
def orb(c, r, material, paint=None, xf=None, seg=128):
    u, v = np.meshgrid(np.linspace(0, 2 * PI, seg, endpoint=False), np.linspace(0, PI, seg // 2 + 1))
    p = np.stack([np.sin(v) * np.cos(u), np.sin(v) * np.sin(u), np.cos(v)], -1).reshape(-1, 3)
    i = np.arange(seg // 2 * seg).reshape(seg // 2, seg)
    q = np.stack([i, i + seg, np.roll(i, -1, 1) + seg, np.roll(i, -1, 1)], -1).reshape(-1, 4)
    cols = paint(p) if paint else None
    r = np.array([r] * 3 if np.isscalar(r) else r)
    return put("orb", raw(p * r, q, cols), material, (xf or Matrix()) @ at(*c))


def tube(pts, rs, material, n=80, seg=20, xf=None, flat=1, ridge=None, closed_ends=True, up=(0, 0, 1)):
    c = smooth_path(pts, n)
    r = np.interp(np.linspace(0, 1, n), np.linspace(0, 1, len(np.atleast_1d(rs))), np.atleast_1d(rs))
    if ridge:
        r = r * (1 + ridge[1] * np.abs(np.sin(np.linspace(0, 1, n) * ridge[0] * PI)))
    tan = np.gradient(c, axis=0)
    tan /= np.linalg.norm(tan, axis=1)[:, None]
    ref = np.array(up, float) if abs(tan[0] @ np.array(up)) < .9 else np.array([1., 0, 0])
    rows = []
    for i in range(n):
        ref = ref - (ref @ tan[i]) * tan[i]
        ref /= np.linalg.norm(ref)
        s = np.cross(tan[i], ref)
        a = np.linspace(0, 2 * PI, seg, endpoint=False)[:, None]
        rows.append(c[i] + r[i] * (np.cos(a) * s + np.sin(a) * ref * flat))
    if closed_ends:
        for e, i, sg in ((0, 0, -1), (n - 1, -1, 1)):
            extra = []
            for k in (.38, .71, .92, .999):
                ring = c[e] + (rows[4 * 0 + e] if False else (np.array(rows[e if e == 0 or len(rows) == n else e]) - c[e])) * math.sqrt(1 - k * k) + tan[e] * sg * r[e] * k
                extra.append(ring)
            if e == 0:
                head = extra[::-1]
            else:
                tail = extra
        rows = head + rows + tail
    v = np.vstack(rows)
    m = len(rows)
    i = np.arange((m - 1) * seg).reshape(m - 1, seg)
    q = np.stack([i, np.roll(i, -1, 1), np.roll(i, -1, 1) + seg, i + seg], -1).reshape(-1, 4)
    return put("tube", raw(v, q), material, xf)


def sheet(fn, nu, nv, material, thick=0, xf=None, image_uv=False, sub=0):
    """A surface from fn(u, v) for u and v in 0..1."""
    u, v = np.meshgrid(np.linspace(0, 1, nu), np.linspace(0, 1, nv))
    p = fn(u.ravel(), v.ravel())
    i = (np.arange(nv - 1)[:, None] * nu + np.arange(nu - 1)[None]).ravel()
    q = np.stack([i, i + 1, i + nu + 1, i + nu], 1)
    me = raw(p, q)
    if image_uv:
        l = me.uv_layers.new(name="uv")
        idx = q.ravel()
        l.data.foreach_set("uv", np.stack([u.ravel()[idx], v.ravel()[idx]], 1).astype("f").ravel())
    o = put("sheet", me, material, xf)
    if thick:
        s = o.modifiers.new("s", "SOLIDIFY")
        s.thickness, s.offset = thick, 0
    if sub:
        o.modifiers.new("u", "SUBSURF").render_levels = sub
    return o


def bevelled(o, w=.03, seg=5):
    b = o.modifiers.new("b", "BEVEL")
    b.width, b.segments, b.limit_method, b.angle_limit = w, seg, "ANGLE", .6
    b.harden_normals = False
    return o


def box(c, size, material, r=.04, xf=None, seg=6):
    x, y, z = np.array(size) / 2
    v = [(i * x, j * y, k * z) for i in (-1, 1) for j in (-1, 1) for k in (-1, 1)]
    o = put("box", raw(v, [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)]), material, (xf or Matrix()) @ at(*c))
    return bevelled(o, min(r, min(size) * .49), seg)


def lathe(profile, material, seg=160, xf=None, smooth_n=0):
    """profile: (radius, z) pairs, bottom to top."""
    p = np.array(profile, float)
    a = np.linspace(0, 2 * PI, seg, endpoint=False)
    v = np.stack([np.outer(p[:, 0], np.cos(a)), np.outer(p[:, 0], np.sin(a)), np.repeat(p[:, 1:], seg, 1)], -1).reshape(-1, 3)
    i = np.arange((len(p) - 1) * seg).reshape(-1, seg)
    q = np.stack([i, np.roll(i, -1, 1), np.roll(i, -1, 1) + seg, i + seg], -1).reshape(-1, 4)
    return put("lathe", raw(v, q), material, xf)


def rounded(r, h, b=.05, z=0, n=8):
    """Profile of a disc with rounded edges, for lathe."""
    a = np.linspace(0, PI / 2, n)
    lo = [(r - b + b * math.sin(t), z + b - b * math.cos(t)) for t in a]
    hi = [(r - b + b * math.cos(t), z + h - b + b * math.sin(t)) for t in a]
    return [(1e-4, z)] + lo + hi + [(1e-4, z + h)]


def leaf_mesh(material, length=1, width=.36, droop=.35, fold=.12, ruffle=.02, xf=None, veins=7):
    def f(u, v):
        s = u * 2 - 1
        w = width * np.sin(PI * np.clip(v, 0, 1) ** .78) ** .8 * (1 - .12 * v)
        vein = -np.exp(-(s / .045) ** 2) * .012
        rib = np.cos((v * veins - np.abs(s) * 1.1) * 2 * PI)
        z = fold * np.abs(s) ** 1.3 * w * 2 - droop * v ** 2 + vein + ruffle * .55 * rib * np.abs(s) * (1 - np.abs(s) * .4) + ruffle * np.sin(v * 19 + s * 2) * np.abs(s) ** 3
        return np.stack([s * w, v * (1 - .16 * droop * v), z], 1) * length
    return sheet(f, 41, 81, material, thick=.012 * length, xf=xf)


FONTS = {}


def label(text, size, material, xf, font="SchibstedGrotesk-Bold", extrude=.006, bevel=.002):
    cu = bpy.data.curves.new("t", "FONT")
    cu.body, cu.size, cu.align_x, cu.align_y = text, size, "CENTER", "CENTER"
    if font not in FONTS or FONTS[font].name not in bpy.data.fonts:
        FONTS[font] = bpy.data.fonts.load(f"{__import__('os').getcwd()}/{font}.ttf")
    cu.font, cu.extrude, cu.bevel_depth, cu.bevel_resolution, cu.resolution_u = FONTS[font], extrude, bevel, 3, 24
    return put("t", cu, material, xf, False)


def land(s, m, x, z, y=-3):
    """Point and normal where a ray going into the face first meets the sculpt."""
    o, d = m @ Vector((x, y, z)), (m.to_3x3() @ Vector((0, 1, 0))).normalized()
    p = np.array([o])
    for _ in range(90):
        p = p + np.array(d) * (s.field(p) * .8)[:, None]
    return p[0], s.grad(p)[0]


def eye(p, n, r):
    m = Matrix.Translation(Vector(p) - Vector(n) * r * .12) @ (-Vector(n)).to_track_quat("Y", "Z").to_matrix().to_4x4()

    def paint(q):
        t = np.clip(.5 - q[:, 2] * .75, 0, 1)[:, None] ** 2.2
        return lin("#1d0e0a") * (1 - t) + lin("#7a3d1c") * t
    orb((0, 0, 0), (r * .8, r * .42, r * 1.08), mat(attr="col", rough=.08, coat=1, coat_rough=.02), paint, m, 192)
    shine = mat("#ffffff", .2, emit=.9)
    orb((-r * .24, -r * .345, r * .42), (r * .24, r * .06, r * .27), shine, xf=m, seg=48)
    orb((r * .26, -r * .35, -r * .42), (r * .11, r * .04, r * .12), shine, xf=m, seg=32)


# ---------- grassy base ----------
def island(r=1.9, h=.42, z=0, grass="#79c65a", tip="#c4ea86", soil="#9a6238", count=90000, blade=.1, squash=1, c=(0, 0), keep=None, wobble=.05, seedling=True):
    s = Sculpt()
    s._add(lambda p: _puck(p, r, h, .2, wobble, squash), grass, .05, None, False, at(c[0], c[1], z))
    s.build((c[0] - r * 1.15, c[1] - r * squash * 1.15, z - .1), (c[0] + r * 1.15, c[1] + r * squash * 1.15, z + h + .15), .035)
    s.c[:] = np.where((s.v[:, 2] > z + h * .56 + .035 * np.sin(np.arctan2(s.v[:, 1], s.v[:, 0]) * 15))[:, None], lin(grass) * .6, lin(soil))
    a = s.obj.data.attributes["col"]
    a.data.foreach_set("color", np.c_[s.c, np.ones(len(s.c))].astype("f").ravel())
    s.obj.data.materials[0] = mat(attr="col", rough=.9, bump=.8, scale=14, mottle=.45)
    p, t, w = scatter(s.v, s.q, count)
    nrm = (s.n[t] * w).sum(1)
    m = p[:, 2] > z + h * .6 + .035 * np.sin(np.arctan2(p[:, 1], p[:, 0]) * 15)
    if keep is not None:
        m &= keep(p)
    p, nrm = p[m], nrm[m]
    d = nrm * .55 + np.array([0, 0, .7]) + rng.normal(size=p.shape) * .3 + np.sin(p[:, [1, 0, 1]] * 5) * .14
    d /= np.linalg.norm(d, axis=1)[:, None]
    patch = (.5 + .5 * np.sin(p[:, 0] * 3.1 + 1) * np.sin(p[:, 1] * 3.7))[:, None]
    col = lin(grass) * (.8 + .25 * patch) * rng.uniform(.85, 1.12, (len(p), 1))
    strands(p - nrm * .01, d, blade * rng.uniform(.55, 1.2, len(p)), col, .0085, bend=np.c_[rng.normal(size=(len(p), 2)) * .35, -.1 * np.ones(len(p))], tip=.12, tipmix=tip)
    return s


def _puck(p, r, h, b, wob, squash):
    q = p / np.array([1, squash, 1], "f")
    a = np.arctan2(q[:, 1], q[:, 0])
    rr = r * (1 + wob * (.5 * np.sin(3 * a + .6) + .3 * np.sin(5 * a + 2)))
    dome = h + .05 * np.cos(np.clip(np.hypot(q[:, 0], q[:, 1]) / r, 0, 1) * PI)
    x = np.hypot(q[:, 0], q[:, 1]) - rr + b
    y = np.abs(p[:, 2] - dome / 2) - dome / 2 + b
    return (np.hypot(np.maximum(x, 0), np.maximum(y, 0)) + np.minimum(np.maximum(x, y), 0) - b) * min(squash, 1)


def flower(x, y, z, s=1, petal="#fff6e8", heart="#ffc93f", tilt=(0, 0)):
    pm, hm = mat(petal, .6, sss=.3, sheen=.2), mat(heart, .7, bump=.6, scale=60)
    base = at(x, y, z) @ rot(tilt[0], tilt[1], random.uniform(0, 90)) @ Matrix.Scale(s, 4)
    tube([(0, 0, -.16), (.01, 0, -.06), (0, 0, 0)], [.012, .012], mat("#5aa845", .7), 16, 10, base)
    for i in range(6):
        orb((0, 0, 0), (.062, .042, .014), pm, xf=base @ rot(0, 0, i * 60) @ rot(0, -16, 0) @ at(.065, 0, .008), seg=32)
    orb((0, 0, .018), (.037, .037, .024), hm, xf=base, seg=32)


# ---------- studio ----------
def studio(bg, look=(0, 0, 1.6), dist=13, elev=9, azim=0, lens=85, down=0, key=1.0, shadow=1.0, floor=True, focus=None, fstop=0, sun=(-38, 0, -32), warm="#ffe9cf", bounce=True, fill=1.0, rim=1.0):
    s = bpy.context.scene
    look = Vector(look)
    d = rot(-elev, 0, azim) @ Vector((0, -dist, 0))
    c = bpy.data.cameras.new("cam")
    c.lens, c.sensor_fit, c.sensor_height, c.sensor_width = lens, "VERTICAL", 36, 36 * 1080 / 1350
    c.shift_y = down
    o = put("cam", c)
    o.location = look + d
    o.rotation_euler = (look - o.location).to_track_quat("-Z", "Y").to_euler()
    if fstop:
        c.dof.use_dof, c.dof.aperture_fstop = True, fstop
        c.dof.focus_distance = (Vector(focus) - o.location).length if focus else dist
    s.camera = o

    def area(loc, size, watts, color, aim=look):
        l = bpy.data.lights.new("a", "AREA")
        l.shape, l.size, l.energy, l.color = "DISK", size, watts, lin(color)
        a = put("a", l)
        a.location = Vector(aim) + Vector(loc)
        a.rotation_euler = (Vector(aim) - a.location).to_track_quat("-Z", "Y").to_euler()
        return a
    area((-5.2, -5.0, 7.5), 4.6, 1500 * key, warm)
    area((6.5, -6.5, 2.6), 7.5, 620 * fill, "#e4ecff")
    area((3.8, 6.2, 5.2), 3.4, 900 * rim, "#fff4e6")
    area((-6.5, 3.5, 2.0), 3, 210 * rim, "#ffd9c0")
    w = s.world or bpy.data.worlds.new("w")
    s.world = w
    bgn = w.node_tree.nodes["Background"]
    bgn.inputs["Color"].default_value = (*(lin(bg) * .25 + .62), 1)
    bgn.inputs["Strength"].default_value = .62
    if floor:
        q = [(-40, -40, 0), (40, -40, 0), (40, 40, 0), (-40, 40, 0)]
        f = put("floor", raw(q, [(0, 1, 2, 3)]), mat("#ffffff", 1))
        f.is_shadow_catcher = True
        if bounce:
            g = put("bounce", raw([(x, y, -.02) for x, y, _ in q], [(0, 1, 2, 3)]), mat(bg, 1))
            g.visible_camera = g.visible_shadow = False


def fit(top=525, bottom=1224, left=80, right=1000):
    """Moves the camera so everything solid lands inside this pixel box."""
    s = bpy.context.scene
    cam = s.camera
    bpy.context.view_layer.update()
    pts = []
    for o in s.objects:
        if o.name.startswith(("floor", "bounce")) or o.type != "MESH":
            continue
        v = np.empty(len(o.data.vertices) * 3, "f")
        o.data.vertices.foreach_get("co", v)
        m = np.array(o.matrix_world)
        pts.append(v.reshape(-1, 3)[::3] @ m[:3, :3].T + m[:3, 3])
    pts = np.vstack(pts)
    c = cam.data
    c.shift_x = c.shift_y = 0
    k = c.lens / 36 * 1350
    for _ in range(12):
        bpy.context.view_layer.update()
        m = np.array(cam.matrix_world.inverted())
        q = pts @ m[:3, :3].T + m[:3, 3]
        x, y = k * q[:, 0] / -q[:, 2], -k * q[:, 1] / -q[:, 2]
        grow = max((x.max() - x.min()) / (right - left), (y.max() - y.min()) / (bottom - top))
        cam.location += cam.matrix_world.to_3x3() @ Vector((0, 0, 1)) * float(-np.median(q[:, 2])) * (grow - 1)
    c.shift_x = ((x.max() + x.min()) / 2 - ((left + right) / 2 - 540)) / 1350
    c.shift_y = (bottom - 675 - y.max()) / 1350
    print("FIT", round(grow, 3), np.round([x.min(), x.max(), y.min(), y.max()]))


def render(path, samples=64, scale=100):
    s = bpy.context.scene
    r = s.render
    r.engine = "CYCLES"
    p = bpy.context.preferences.addons["cycles"].preferences
    p.compute_device_type = "METAL"
    p.get_devices()
    for d in p.devices:
        d.use = d.type == "METAL"
    s.cycles.device = "GPU"
    s.cycles.samples = samples
    s.cycles.use_adaptive_sampling = True
    s.cycles.adaptive_threshold = .012
    s.cycles.use_denoising = True
    s.cycles.denoiser = "OPENIMAGEDENOISE"
    s.cycles.max_bounces = 8
    s.cycles.transparent_max_bounces = 16
    s.cycles.sample_clamp_indirect = 6
    s.cycles_curves.shape = "RIBBONS"
    r.film_transparent = True
    r.resolution_x, r.resolution_y, r.resolution_percentage = 1080, 1350, scale
    r.image_settings.file_format, r.image_settings.color_mode, r.image_settings.color_depth = "PNG", "RGBA", "8"
    s.view_settings.view_transform = "Khronos PBR Neutral"
    s.view_settings.exposure = -.22
    r.filepath = path
    bpy.ops.render.render(write_still=True)


def clear():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    if not bpy.context.scene.world:
        bpy.context.scene.world = bpy.data.worlds.new("w")
