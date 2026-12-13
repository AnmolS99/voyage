"""Sculpt a medal in Blender and render its tier height maps.

Run it inside Blender (any 4.2+; tested with 5.x), after a `--`:

  # once per medal: a template scene to sculpt in
  blender --background --python scripts/medal_blender.py -- setup --medal africa --blend ~/medals/africa.blend

  # after each sculpting session: write shared/data/medals/src/africa/{bronze,silver,gold}.png
  blender ~/medals/africa.blend --background --python scripts/medal_blender.py -- render --medal africa

Then `python3 scripts/generate_medals.py` (or `--serve`) turns the PNGs into
the app maps. docs/MEDALS.md is the spec; the medal-design skill is the
process.

The scene is the SVG's coordinate system in Blender units: the face is 400
across, centred on the origin, looking down -Z, with +Y up the coin. The field
is the plane z = 0, radius 150 (the guide circles show it and the coin's edge,
r 200). Relief rises out of it; heights are rendered straight from world Z:

  z = 0                         the field   (FIELD_LEVEL, #404040)
  z = +RELIEF_UP   (~4.4 units) the highest relief may go   (white)
  z = -RELIEF_DOWN (~1.5 units) the deepest cut   (black)

Those spans are chosen so the slopes you see in Blender's viewport are the
slopes the apps' normal maps show: no exaggeration either way. Anything above
or below is clamped flat, so keep inside them.

Tiers work as they do in an SVG, on object and collection names: an object's
tier comes from its own name, else its parent object's, else its collection's
(a collection named "silver", or "acacias@silver"). Untagged is bronze. Each
tier shows everything up to itself, and within a family ("head",
"head@silver", "head@gold") only the highest member it reaches, so a silver
or gold version of a part replaces the plainer one. Blender's ".001"
suffixes are ignored. The "guides" collection never renders.

Keep the .blend out of git (it is large and binary; shared/data/medals
ignores *.blend). The rendered PNGs are the committed source.
"""

from __future__ import annotations

import argparse
import math
import re
import sys
from pathlib import Path

import bpy

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_medals as gm  # noqa: E402  (constants and tier names: one source of truth)

# The height span (H 0..1) whose true slopes match the normal maps: the build
# takes a central difference over two pixels of FACE / SIZE units each and
# scales it by NORMAL_STRENGTH.
SPAN = gm.NORMAL_STRENGTH * 2 * gm.FACE / gm.SIZE
RELIEF_UP = SPAN * (1 - gm.FIELD_LEVEL)
RELIEF_DOWN = SPAN * gm.FIELD_LEVEL
RENDER_SIZE = 2048          # renders are averaged down to SIZE by the build
GUIDES = "guides"
HEIGHT_MATERIAL = "medal height"
SUFFIX = re.compile(r"\.\d{3,}$")


def args() -> argparse.Namespace:
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
    p = argparse.ArgumentParser(prog="medal_blender.py")
    sub = p.add_subparsers(dest="command", required=True)
    s = sub.add_parser("setup", help="write a template .blend to sculpt a medal in")
    s.add_argument("--medal", required=True)
    s.add_argument("--blend", required=True, type=Path, help="where to save it (outside the repo)")
    s.add_argument("--force", action="store_true", help="overwrite an existing file")
    r = sub.add_parser("render", help="render the open .blend's tiers to the medal's source PNGs")
    r.add_argument("--medal", required=True)
    r.add_argument("--out", type=Path, help="a folder instead of shared/data/medals/src/<medal>")
    r.add_argument("--blend", type=Path, help="open this .blend first (else the one Blender opened)")
    r.add_argument("--samples", type=int, default=16)
    return p.parse_args(argv)


# ---------------------------------------------------------------- setup

def guide_circle(name: str, radius: float, collection) -> None:
    curve = bpy.data.curves.new(name, "CURVE")
    curve.dimensions = "2D"
    spline = curve.splines.new("NURBS")
    pts = 64
    spline.points.add(pts - 1)
    for i, pt in enumerate(spline.points):
        a = 2 * math.pi * i / pts
        pt.co = (radius * math.cos(a), radius * math.sin(a), 0.0, 1.0)
    spline.use_cyclic_u = True
    spline.order_u = 3
    obj = bpy.data.objects.new(name, curve)
    collection.objects.link(obj)


def setup(medal: str, blend: Path, force: bool) -> None:
    blend = blend.expanduser().resolve()
    if blend.exists() and not force:
        raise SystemExit(f"{blend} exists; pass --force to replace it")
    if gm.ROOT in blend.parents:
        print(f"warning: {blend} is inside the repo; keep .blend files out of git", file=sys.stderr)

    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.name = medal
    scene["voyage_medal"] = medal
    scene.unit_settings.system = "NONE"

    root = scene.collection
    tiers = {}
    for t in gm.TIERS:
        tiers[t] = bpy.data.collections.new(t)
        root.children.link(tiers[t])
    guides = bpy.data.collections.new(GUIDES)
    root.children.link(guides)
    guides.hide_render = True
    guide_circle("field edge r150", gm.FIELD_R, guides)
    guide_circle("coin edge r200", gm.COIN_R, guides)
    # Markers at the relief limits, so the heights are visible while sculpting.
    for name, z in (("relief top", RELIEF_UP), ("deepest cut", -RELIEF_DOWN)):
        e = bpy.data.objects.new(name, None)
        e.empty_display_type = "CIRCLE"
        e.empty_display_size = 20
        e.location = (gm.FIELD_R + 30, 0, z)
        guides.objects.link(e)

    # The field: a quad grid to sculpt into (Multires), as one bronze object.
    # It is square for clean multires topology; only the part inside the
    # field-edge guide counts, the build crops the rest. Model other parts as
    # separate objects resting on it, in the tier collections.
    bpy.ops.mesh.primitive_grid_add(x_subdivisions=96, y_subdivisions=96, size=2 * gm.FIELD_R)
    field = bpy.context.active_object
    field.name = "field"
    for c in list(field.users_collection):
        c.objects.unlink(field)
    tiers["bronze"].objects.link(field)
    bpy.context.view_layer.objects.active = field
    multires = field.modifiers.new("Multires", "MULTIRES")
    for _ in range(3):                          # about two render pixels a face; subdivide more for finer work
        bpy.ops.object.multires_subdivide(modifier="Multires", mode="CATMULL_CLARK")
    multires.sculpt_levels = multires.total_levels
    multires.render_levels = multires.total_levels

    cam_data = bpy.data.cameras.new("top")
    cam_data.type = "ORTHO"
    cam_data.ortho_scale = gm.FACE
    cam_data.clip_start, cam_data.clip_end = 1, 1000
    cam = bpy.data.objects.new("top", cam_data)
    cam.location = (0, 0, 500)
    root.objects.link(cam)
    scene.camera = cam

    render_settings(scene, samples=16)

    # A clay material for the viewport, so the relief reads while sculpting.
    clay = bpy.data.materials.new("clay")
    clay.diffuse_color = (0.8, 0.62, 0.35, 1)
    clay.roughness = 0.35
    clay.metallic = 0.6
    field.data.materials.append(clay)

    blend.parent.mkdir(parents=True, exist_ok=True)
    bpy.ops.wm.save_as_mainfile(filepath=str(blend), compress=True)
    print(f"wrote {blend}\n"
          f"  sculpt on 'field' or add objects to the bronze/silver/gold collections;\n"
          f"  relief between z = {-RELIEF_DOWN:.2f} and z = +{RELIEF_UP:.2f}, inside r {gm.FIELD_R:g}")


def height_material():
    """Emission of world Z mapped to 0..1, the same for every object."""
    mat = bpy.data.materials.get(HEIGHT_MATERIAL) or bpy.data.materials.new(HEIGHT_MATERIAL)
    mat.use_nodes = True
    nodes, links = mat.node_tree.nodes, mat.node_tree.links
    nodes.clear()
    geo = nodes.new("ShaderNodeNewGeometry")
    xyz = nodes.new("ShaderNodeSeparateXYZ")
    rng = nodes.new("ShaderNodeMapRange")
    rng.clamp = True
    rng.inputs["From Min"].default_value = -RELIEF_DOWN
    rng.inputs["From Max"].default_value = RELIEF_UP
    rng.inputs["To Min"].default_value = 0.0
    rng.inputs["To Max"].default_value = 1.0
    emit = nodes.new("ShaderNodeEmission")
    out = nodes.new("ShaderNodeOutputMaterial")
    links.new(geo.outputs["Position"], xyz.inputs["Vector"])
    links.new(xyz.outputs["Z"], rng.inputs["Value"])
    links.new(rng.outputs["Result"], emit.inputs["Color"])
    links.new(emit.outputs["Emission"], out.inputs["Surface"])
    return mat


def render_settings(scene, samples: int) -> None:
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = samples
    scene.cycles.use_adaptive_sampling = False
    scene.cycles.use_denoising = False
    scene.cycles.max_bounces = 0
    scene.render.resolution_x = scene.render.resolution_y = RENDER_SIZE
    scene.render.resolution_percentage = 100
    scene.render.film_transparent = False
    scene.view_settings.view_transform = "Raw"
    scene.view_settings.look = "None"
    scene.view_settings.exposure = 0
    scene.view_settings.gamma = 1
    scene.sequencer_colorspace_settings.name = "Non-Color"
    img = scene.render.image_settings
    img.file_format = "PNG"
    img.color_mode = "BW"
    img.color_depth = "16"
    img.compression = 90
    # Empty pixels are the field, so a part need not sit on the disc.
    world = scene.world or bpy.data.worlds.new("field")
    scene.world = world
    world.use_nodes = True
    bg = world.node_tree.nodes.get("Background") or world.node_tree.nodes.new("ShaderNodeBackground")
    bg.inputs["Color"].default_value = (gm.FIELD_LEVEL,) * 3 + (1,)
    bg.inputs["Strength"].default_value = 1.0
    wout = next((n for n in world.node_tree.nodes if n.type == "OUTPUT_WORLD"), None) \
        or world.node_tree.nodes.new("ShaderNodeOutputWorld")
    world.node_tree.links.new(bg.outputs["Background"], wout.inputs["Surface"])


# ---------------------------------------------------------------- render

def declared(name: str):
    m = gm.TIER_ID.match(SUFFIX.sub("", name).strip())
    return (m.group("base"), gm.TIERS.index(m.group("tier").lower())) if m else (None, None)


def collection_parents(scene) -> dict:
    parents = {}

    def walk(c):
        for child in c.children:
            parents.setdefault(child.name, c)
            walk(child)
    walk(scene.collection)
    return parents


def is_guide(obj, parents) -> bool:
    for c in obj.users_collection:
        while c is not None:
            if c.name == GUIDES:
                return True
            c = parents.get(c.name)
    return False


def effective(obj, parents) -> int:
    o = obj
    while o is not None:
        _, t = declared(o.name)
        if t is not None:
            return t
        o = o.parent
    for c in obj.users_collection:
        while c is not None:
            _, t = declared(c.name)
            if t is not None:
                return t
            c = parents.get(c.name)
    return 0


def visible_at(objects, parents, limit: int) -> set:
    shown = {o for o in objects if effective(o, parents) <= limit}
    families: dict[str, list] = {}
    for o in shown:
        base, t = declared(o.name)
        key = base or SUFFIX.sub("", o.name)
        families.setdefault(key.lower(), []).append((effective(o, parents) if t is None else t, o))
    for members in families.values():
        best = max(t for t, _ in members)
        shown -= {o for t, o in members if t < best}
    return shown


def render(medal: str, out: Path | None, samples: int) -> None:
    scene = bpy.context.scene
    if scene.get("voyage_medal") not in (None, medal):
        raise SystemExit(f"this .blend is for {scene['voyage_medal']!r}, not {medal!r}")
    if not any(m["id"] == medal for m in gm.catalog()):
        raise SystemExit(f"{medal!r} is not in {gm.CATALOG.relative_to(gm.ROOT)}")
    out = (out or gm.SRC / medal).expanduser().resolve()
    out.mkdir(parents=True, exist_ok=True)
    render_settings(scene, samples)
    layer = bpy.context.view_layer
    layer.material_override = height_material()
    parents = collection_parents(scene)
    objects = [o for o in scene.objects if o.type in {"MESH", "CURVE", "SURFACE", "META", "FONT", "CURVES"}
               and not is_guide(o, parents)]
    saved = {o.name: o.hide_render for o in objects}
    try:
        for i, tier in enumerate(gm.TIERS):
            shown = visible_at([o for o in objects if not saved[o.name]], parents, i)
            for o in objects:
                o.hide_render = o not in shown
            scene.render.filepath = str(out / f"{tier}.png")
            bpy.ops.render.render(write_still=True)
            print(f"{tier}: {len(shown)} objects -> {out / f'{tier}.png'}")
    finally:
        for o in objects:
            o.hide_render = saved[o.name]
        layer.material_override = None
    svg = out / "art.svg"
    if svg.exists():
        print(f"warning: {svg} exists and wins over the PNGs; remove it to use these", file=sys.stderr)
    print("next: python3 scripts/generate_medals.py")


def main() -> None:
    a = args()
    if a.command == "setup":
        setup(a.medal, a.blend, a.force)
    else:
        if a.blend:
            bpy.ops.wm.open_mainfile(filepath=str(a.blend.expanduser().resolve()))
        render(a.medal, a.out, a.samples)


main()
