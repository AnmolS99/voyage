"""The Blender half of the medal build: turns a medal model into flat renders.
generate_medals.py runs it; you don't need to (see docs/MEDALS.md).

  bake --glb IN --out DIR [--front auto|+x|-x|+y|-y|+z|-z] [--spin DEG] [--fit-radius R]
      Imports a model, turns its front to face the camera, centres it and
      scales its outline to R face units (the face is 400 across), then renders
      from straight above:
        DIR/height.png   16-bit grey: Z mapped from bake.json's z_min..z_max
        DIR/normal.png   8-bit RGB: the smooth shading normals, as n * 0.5 + 0.5
        DIR/colour.png   8-bit RGBA: the model's own base colour, unlit; alpha
                         is where the model is
        DIR/bake.json    how it was placed

  tidy --glb IN --out OUT [--max-faces N] [--texture PX]
      A smaller copy to commit: geometry decimated to N faces and textures
      scaled to at most PX, stored as WebP inside the .glb.

Runs in Blender (`blender --background --factory-startup --python medal_bake.py -- ...`)
or in a Python with the `bpy` module (`python medal_bake.py -- ...`).

Finding the front: a coin is a thin disc, so its thinnest axis is its
normal. Of the two sides, the one facing glTF's +Z (Blender's -Y) wins, the
way image-to-3D tools export the view they were given; failing that, the side
with more relief. "up" is glTF's +Y where it can be. --front and --spin
override either.
"""

from __future__ import annotations

import argparse
import json
import math
import sys
from pathlib import Path

import bpy
import numpy as np
from mathutils import Matrix

FACE = 400.0
AXES = {"+x": (1, 0, 0), "-x": (-1, 0, 0), "+y": (0, 1, 0), "-y": (0, -1, 0), "+z": (0, 0, 1), "-z": (0, 0, -1)}


def args() -> argparse.Namespace:
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
    p = argparse.ArgumentParser(prog="medal_bake.py")
    sub = p.add_subparsers(dest="command", required=True)
    b = sub.add_parser("bake")
    b.add_argument("--glb", required=True, type=Path)
    b.add_argument("--out", required=True, type=Path)
    b.add_argument("--front", default="auto", choices=["auto", *AXES])
    b.add_argument("--spin", type=float, default=0.0, help="degrees, clockwise as seen from the front")
    b.add_argument("--fit-radius", type=float, default=184.0)
    b.add_argument("--size", type=int, default=2048)
    b.add_argument("--samples", type=int, default=8)
    t = sub.add_parser("tidy")
    t.add_argument("--glb", required=True, type=Path)
    t.add_argument("--out", required=True, type=Path)
    t.add_argument("--max-faces", type=int, default=400_000)
    t.add_argument("--texture", type=int, default=2048)
    return p.parse_args(argv)


def load(path: Path) -> list:
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=str(path.expanduser().resolve()))
    meshes = [o for o in bpy.context.scene.objects if o.type == "MESH"]
    if not meshes:
        raise SystemExit(f"{path}: no meshes in it")
    return meshes


def world_points(meshes) -> np.ndarray:
    deps = bpy.context.evaluated_depsgraph_get()
    pts = []
    for o in meshes:
        me = o.evaluated_get(deps).data
        co = np.empty(len(me.vertices) * 3, dtype=np.float64)
        me.vertices.foreach_get("co", co)
        co = co.reshape(-1, 3)
        m = np.array(o.matrix_world, dtype=np.float64)
        pts.append(co @ m[:3, :3].T + m[:3, 3])
    return np.concatenate(pts)


def find_front(pts: np.ndarray, choice: str):
    c = pts.mean(axis=0)
    if choice != "auto":
        return np.array(AXES[choice], dtype=np.float64), "given"
    w, v = np.linalg.eigh(np.cov((pts - c).T))   # ascending
    thin = math.sqrt(max(w[0], 0)) < 0.45 * math.sqrt(w[1])
    if not thin:
        return np.array([0, -1.0, 0]), "not disc-shaped; assumed the glTF front (+Z)"
    n = v[:, 0]
    if abs(n[1]) > 0.5:                      # roughly along glTF Z: the generator's view side
        return (n if n[1] < 0 else -n), "disc facing glTF +Z"
    d = (pts - c) @ n                         # otherwise the side with more relief
    hi, lo = d[d > np.median(d)], d[d <= np.median(d)]
    return (n if hi.std() >= lo.std() else -n), "disc; the side with more relief"


def placement(pts, front, spin):
    """Rotation taking front to +Z and an up to +Y, then the spin."""
    up = np.array([0, 0, 1.0])                # glTF +Y
    if abs(front @ up) > 0.9:
        up = np.array([0, 1.0, 0])
    up = up - (up @ front) * front
    up /= np.linalg.norm(up)
    right = np.cross(up, front)
    rot = np.array([right, up, front])        # rows: new x, y, z
    a = math.radians(-spin)
    spin_m = np.array([[math.cos(a), -math.sin(a), 0], [math.sin(a), math.cos(a), 0], [0, 0, 1]])
    return spin_m @ rot


def bake(a) -> None:
    meshes = load(a.glb)
    pts = world_points(meshes)
    front, how = find_front(pts, a.front)
    rot = placement(pts, front, a.spin)
    p = pts @ rot.T
    lo, hi = p.min(axis=0), p.max(axis=0)
    centre = (lo + hi) / 2
    radius = max(hi[0] - lo[0], hi[1] - lo[1]) / 2
    scale = a.fit_radius / radius
    m = np.eye(4)
    m[:3, :3] = rot * scale
    m[:3, 3] = -centre * scale
    T = Matrix(m.tolist())
    for o in [o for o in bpy.context.scene.objects if o.parent is None]:
        o.matrix_world = T @ o.matrix_world
    p = (p - centre) * scale
    z_min, z_max = float(p[:, 2].min()) - 0.01, float(p[:, 2].max()) + 0.01

    scene = bpy.context.scene
    cam = bpy.data.objects.new("top", bpy.data.cameras.new("top"))
    cam.data.type, cam.data.ortho_scale = "ORTHO", FACE
    cam.data.clip_start, cam.data.clip_end = 0.1, (z_max - z_min) + 20
    cam.location = (0, 0, z_max + 10)
    scene.collection.objects.link(cam)
    scene.camera = cam
    r = scene.render
    r.engine = "CYCLES"
    scene.cycles.device, scene.cycles.samples = "CPU", a.samples
    scene.cycles.use_adaptive_sampling = scene.cycles.use_denoising = False
    scene.cycles.max_bounces = 0
    r.resolution_x = r.resolution_y = a.size
    r.resolution_percentage = 100
    world = bpy.data.worlds.new("black")
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs["Color"].default_value = (0, 0, 0, 1)
    scene.world = world
    out = a.out.expanduser().resolve()
    out.mkdir(parents=True, exist_ok=True)

    # height: world Z as emission, every material replaced
    hm = bpy.data.materials.new("height")
    hm.use_nodes = True
    nt = hm.node_tree
    nt.nodes.clear()
    geo, xyz, rng = nt.nodes.new("ShaderNodeNewGeometry"), nt.nodes.new("ShaderNodeSeparateXYZ"), nt.nodes.new("ShaderNodeMapRange")
    emit, mo = nt.nodes.new("ShaderNodeEmission"), nt.nodes.new("ShaderNodeOutputMaterial")
    rng.inputs["From Min"].default_value, rng.inputs["From Max"].default_value = z_min, z_max
    nt.links.new(geo.outputs["Position"], xyz.inputs["Vector"])
    nt.links.new(xyz.outputs["Z"], rng.inputs["Value"])
    nt.links.new(rng.outputs["Result"], emit.inputs["Color"])
    nt.links.new(emit.outputs["Emission"], mo.inputs["Surface"])
    layer = bpy.context.view_layer
    layer.material_override = hm
    scene.view_settings.view_transform = "Raw"
    r.film_transparent = False
    r.image_settings.file_format, r.image_settings.color_mode, r.image_settings.color_depth = "PNG", "BW", "16"
    r.filepath = str(out / "height.png")
    bpy.ops.render.render(write_still=True)

    # normals: the model's smooth shading normals, so its triangles don't show
    nm = bpy.data.materials.new("normal")
    nm.use_nodes = True
    nt = nm.node_tree
    nt.nodes.clear()
    geo, half, emit, mo = (nt.nodes.new(t) for t in ("ShaderNodeNewGeometry", "ShaderNodeVectorMath",
                                                     "ShaderNodeEmission", "ShaderNodeOutputMaterial"))
    half.operation = "MULTIPLY_ADD"
    half.inputs[1].default_value = half.inputs[2].default_value = (0.5, 0.5, 0.5)
    nt.links.new(geo.outputs["Normal"], half.inputs[0])
    nt.links.new(half.outputs["Vector"], emit.inputs["Color"])
    nt.links.new(emit.outputs["Emission"], mo.inputs["Surface"])
    layer.material_override = nm
    world.node_tree.nodes["Background"].inputs["Color"].default_value = (0.5, 0.5, 1.0, 1)
    r.image_settings.color_mode, r.image_settings.color_depth = "RGB", "8"
    r.filepath = str(out / "normal.png")
    bpy.ops.render.render(write_still=True)
    world.node_tree.nodes["Background"].inputs["Color"].default_value = (0, 0, 0, 1)
    layer.material_override = None

    # colour: each material's base colour, unlit
    for mat in {s.material for o in meshes for s in o.material_slots if s.material}:
        unlit(mat)
    for o in meshes:
        if not o.material_slots:
            o.data.materials.append(unlit(bpy.data.materials.new("plain")))
    scene.view_settings.view_transform = "Standard"
    r.film_transparent = True
    r.image_settings.color_mode, r.image_settings.color_depth = "RGBA", "8"
    r.filepath = str(out / "colour.png")
    bpy.ops.render.render(write_still=True)

    (out / "bake.json").write_text(json.dumps({
        "z_min": z_min, "z_max": z_max, "scale": scale, "model_radius": radius,
        "front": [round(float(v), 4) for v in front], "front_found": how, "spin": a.spin,
    }, indent=2))
    print(f"baked {a.glb.name}: front {how}, scaled x{scale:.3g}")


def unlit(mat):
    mat.use_nodes = True
    nt = mat.node_tree
    out = next((n for n in nt.nodes if n.type == "OUTPUT_MATERIAL" and n.is_active_output), None) \
        or nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = next((n for n in nt.nodes if n.type == "BSDF_PRINCIPLED"), None)
    emit = nt.nodes.new("ShaderNodeEmission")
    if bsdf is not None:
        base = bsdf.inputs["Base Color"]
        if base.is_linked:
            nt.links.new(base.links[0].from_socket, emit.inputs["Color"])
        else:
            emit.inputs["Color"].default_value = base.default_value
    else:
        emit.inputs["Color"].default_value = (0.5, 0.5, 0.5, 1)
    nt.links.new(emit.outputs["Emission"], out.inputs["Surface"])
    return mat


def tidy(a) -> None:
    meshes = load(a.glb)
    faces = sum(len(o.data.polygons) for o in meshes)
    if faces > a.max_faces:
        for o in meshes:
            d = o.modifiers.new("tidy", "DECIMATE")
            d.ratio = a.max_faces / faces
            bpy.context.view_layer.objects.active = o
            bpy.ops.object.modifier_apply(modifier=d.name)
    for img in bpy.data.images:
        w, h = img.size
        if max(w, h) > a.texture:
            k = a.texture / max(w, h)
            img.scale(max(1, round(w * k)), max(1, round(h * k)))
    out = a.out.expanduser().resolve()
    out.parent.mkdir(parents=True, exist_ok=True)
    bpy.ops.export_scene.gltf(filepath=str(out), export_format="GLB", export_image_format="WEBP",
                              export_apply=True, export_draco_mesh_compression_enable=True,
                              export_draco_mesh_compression_level=7, export_draco_position_quantization=16)
    after = sum(len(o.data.polygons) for o in meshes)
    print(f"tidied {a.glb.name}: {faces} -> {after} faces, textures <= {a.texture}px -> {out}")


a = args()
bake(a) if a.command == "bake" else tidy(a)
