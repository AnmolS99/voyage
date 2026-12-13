#!/usr/bin/env python3
"""Build the medal textures both apps use from the medal models in
shared/data/medals/src. docs/MEDALS.md is the spec; the medal-design skill is
the process (generating models in Blender with AI, choosing, iterating).

A medal is one 3D model per tier, made however you like (an AI generator, a
sculpt, a download), exported as glTF binary:

  src/<id>/bronze.glb, silver.glb, gold.glb

Only the model's front is used. The build turns that front to face the camera,
fits its outline to the shared coin, renders its relief and its painted
colours from straight above (in Blender, scripts/medal_bake.py), and puts it
inside the shared rim (src/_frame/frame.svg). The paint becomes patina in the
crevices; the metal itself comes from ColorPalette. The back is shared:
src/_back/art.svg. For every tier it writes, to maps/<id>/:

  <tier>_normal.webp   tangent-space normals for the lit 3D coin
  <tier>_orm.png       R occlusion and patina, G roughness, B metalness (glTF ORM)
  <tier>_shade.png     small grey light-and-shadow map for flat card coins,
                       neutral 128 on the flat field, applied as hard light
                       over the ColorPalette metal (like textures/relief.png)
  manifest.json        the hash of the sources it was built from

Usage:
  python3 scripts/generate_medals.py                  # rebuild medals whose sources changed
  python3 scripts/generate_medals.py --medal africa   # rebuild one medal, changed or not
  python3 scripts/generate_medals.py --all            # rebuild everything
  python3 scripts/generate_medals.py --check          # fail if anything is stale or out of place (CI)
  python3 scripts/generate_medals.py --serve          # preview on localhost, rebuilding on save
  python3 scripts/generate_medals.py --review africa --out sheet.png
                                                      # a picture of a built medal's tiers
  python3 scripts/generate_medals.py --try a.glb b.glb c.glb --tier gold --out sheet.png
                                                      # compare candidates without adding them
  python3 scripts/generate_medals.py --tidy raw.glb --out src/africa/gold.glb
                                                      # shrink a raw export before committing it

Building needs Blender 4.2+ (on PATH, in /Applications, or set MEDAL_BLENDER
to it or to a Python with the bpy module) and numpy, Pillow and resvg-py
(pip install numpy pillow resvg-py). --check needs only the standard library.
"""

from __future__ import annotations

import argparse
import hashlib
import http.server
import io
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MEDALS = ROOT / "shared" / "data" / "medals"
SRC = MEDALS / "src"
MAPS = MEDALS / "maps"
CATALOG = MEDALS / "medals.json"
PREVIEW = ROOT / "scripts" / "medal_preview"
BAKE = ROOT / "scripts" / "medal_bake.py"
PALETTE_SWIFT = ROOT / "ios" / "voyage" / "ColorPalette.swift"
APP_ICON = ROOT / "ios" / "voyage" / "Assets.xcassets" / "AppIcon.appiconset" / "voyage_icon.png"

TIERS = ("bronze", "silver", "gold")
FRAME, BACK = "_frame", "_back"
STATUSES = ("todo", "draft", "done")
FIT_KEYS = {"front", "spin", "scale", "depth", "wear"}
MAX_SOURCE_MB = 25      # GitHub's limit for a file uploaded in the browser
LARGE_SOURCE_MB = 8     # past this, --check suggests --tidy

# The coin face, in face units: a 400 x 400 square, centre (200, 200). The
# medal's own design fills the field; the shared rim owns the band outside it.
FACE = 400.0
COIN_R = 200.0
FIELD_R = 172.0
FIT_R = 184.0           # a model's outline lands here, so its own rim hides under ours
INLAY_R = 84.0          # the back's logo disc; the apps paint the app icon into it
FIELD_LEVEL = 0.25      # height of the flat field (#404040 in an SVG)

SIZE = 1024             # normal and ORM maps
SUPERSAMPLE = 2         # renders are made at SIZE * SUPERSAMPLE, then averaged down
SHADE_SIZE = 320        # card coins: 88dp at 3x, with a little to spare
NORMAL_STRENGTH = 7.5   # slope gain: how steep a unit of height reads
SPAN = NORMAL_STRENGTH * 2 * FACE / SIZE   # face units of true relief per unit of height
RELIEF_FILL = 0.65      # a model's tallest relief (99.5th percentile) lands this far above the field
ROUGH_FIELD = 0.20      # mirror-polished field and rim
ROUGH_RELIEF = 0.42     # frosted relief, like a proof coin
LIGHT = (-1.0, 1.0, 1.4)  # card shading: from the top left, as the 3D key light

# Bump when anything above, or the maths below or in medal_bake.py, changes the
# output: every medal then rebuilds and --check fails until they have.
GENERATOR_VERSION = 3

TIER_ID = re.compile(r"^(?:(?P<base>.+?)(?:@|__))?(?P<tier>bronze|silver|gold)$", re.IGNORECASE)


# ---------------------------------------------------------------- sources

def catalog() -> list[dict]:
    return json.loads(CATALOG.read_text())["medals"]


def entry(medal: str) -> dict:
    return next((m for m in catalog() if m["id"] == medal), {})


def medal_ids() -> list[str]:
    """Every medal with sources, plus the back."""
    return sorted(p.name for p in SRC.iterdir() if p.is_dir() and p.name != FRAME)


def tiers_of(medal: str) -> list[str]:
    if medal == BACK:
        return list(TIERS)
    return [t for t in TIERS if (SRC / medal / f"{t}.glb").exists()]


def fit_of(medal: str, tier: str) -> dict:
    return (entry(medal).get("fit") or {}).get(tier) or {}


def source_files(medal: str) -> list[Path]:
    if medal == BACK:
        files = [SRC / BACK / "art.svg"]
    else:
        files = [SRC / medal / f"{t}.glb" for t in tiers_of(medal)]
    return files + [SRC / FRAME / "frame.svg"]


def source_hash(medal: str) -> str:
    h = hashlib.sha256(f"generator {GENERATOR_VERSION}\n".encode())
    for p in source_files(medal):
        h.update(str(p.relative_to(SRC)).encode() + b"\0")
        h.update(p.read_bytes())
    if medal != BACK:
        h.update(json.dumps(entry(medal).get("fit") or {}, sort_keys=True).encode())
    return h.hexdigest()


def built_hash(medal: str) -> str | None:
    manifest = MAPS / medal / "manifest.json"
    if not manifest.exists():
        return None
    return json.loads(manifest.read_text()).get("source_hash")


# ---------------------------------------------------------------- the shared frame and back (SVG)

def svg_for_tier(svg_text: str, tier: str) -> str:
    """The SVG as tier `tier` shows it.

    An element's tier is set by its own id or its nearest ancestor's: an id
    that is a tier name ("silver"), or ends in one after @ or __
    ("ring@gold", "ring__gold"). Untagged elements are bronze. A tier shows
    everything up to itself, and within a family ("ring", "ring@silver",
    "ring@gold") only the highest member it reaches.
    """
    ET.register_namespace("", "http://www.w3.org/2000/svg")
    ET.register_namespace("xlink", "http://www.w3.org/1999/xlink")
    root = ET.fromstring(svg_text)
    limit = TIERS.index(tier)
    parent = {c: p for p in root.iter() for c in p}

    def declared(el):
        m = TIER_ID.match((el.get("id") or "").strip())
        return (m.group("base"), TIERS.index(m.group("tier").lower())) if m else (None, None)

    def effective(el):
        while el is not None:
            _, t = declared(el)
            if t is not None:
                return t
            el = parent.get(el)
        return 0

    drop = [el for el in root.iter() if el is not root and effective(el) > limit]
    families: dict[str, list] = {}
    for el in root.iter():
        if el is root or el in drop:
            continue
        base, t = declared(el)
        ident = (el.get("id") or "").strip()
        key = base or (ident if ident and not TIER_ID.match(ident) else None)
        if key:
            families.setdefault(key.lower(), []).append((effective(el) if t is None else t, el))
    for members in families.values():
        if len(members) > 1:
            best = max(t for t, _ in members)
            drop += [el for t, el in members if t < best]
    for el in drop:
        p = parent.get(el)
        if p is not None and el in list(p):
            p.remove(el)
    return ET.tostring(root, encoding="unicode")


def _np():
    try:
        import numpy as np
        from PIL import Image
    except ImportError as e:
        raise SystemExit(f"{e}: pip install numpy pillow resvg-py") from e
    return np, Image


def render_svg(svg_text: str):
    """Height and coverage of an SVG at SIZE, both in 0..1."""
    np, Image = _np()
    try:
        import resvg_py
    except ImportError as e:
        raise SystemExit("resvg-py is missing: pip install resvg-py") from e
    n = SIZE * SUPERSAMPLE
    png = resvg_py.svg_to_bytes(svg_string=svg_text, width=n, height=n)
    rgba = np.asarray(Image.open(io.BytesIO(bytes(png))).convert("RGBA"), dtype=np.float32) / 255.0
    rgba = rgba.reshape(SIZE, SUPERSAMPLE, SIZE, SUPERSAMPLE, 4).mean(axis=(1, 3))
    return dequantize(rgba[..., :3].mean(axis=2)), rgba[..., 3]


def render_tier(svg_text: str, tier: str):
    return render_svg(svg_for_tier(svg_text, tier))


DEQUANTIZE_PASSES = 32


def dequantize(h):
    """Smooth 8-bit heights without moving them: every pixel stays within half a
    grey level of what was drawn. A slow gradient stored in 8 bits is a flight
    of one-level terraces, and the normal map draws every step as a line; this
    turns them back into the ramp they came from, while edges stay put."""
    np, _ = _np()
    lo, hi = h - 0.5 / 255, h + 0.5 / 255
    x = h
    for _ in range(DEQUANTIZE_PASSES):
        x = np.clip(box_blur(x, 2), lo, hi)
    return x.astype(np.float32)


# ---------------------------------------------------------------- models (glb)

def blender_command(args: list[str]) -> list[str]:
    exe = os.environ.get("MEDAL_BLENDER") or shutil.which("blender")
    mac = Path("/Applications/Blender.app/Contents/MacOS/Blender")
    if not exe and mac.exists():
        exe = str(mac)
    if not exe:
        raise SystemExit("Blender not found: install Blender 4.2 or later, or set MEDAL_BLENDER to "
                         "its executable (or to a Python that has the bpy module)")
    if "blender" in Path(exe).name.lower():
        return [exe, "--background", "--factory-startup", "--python", str(BAKE), "--", *args]
    return [exe, str(BAKE), "--", *args]


def run_blender(args: list[str]) -> str:
    done = subprocess.run(blender_command(args), capture_output=True, text=True)
    out = done.stdout + done.stderr
    if done.returncode != 0 or "Traceback" in out:
        tail = "\n".join(out.strip().splitlines()[-15:])
        raise SystemExit(f"Blender failed ({' '.join(args[:3])}):\n{tail}")
    return out


def bake_model(glb: Path, fit: dict):
    """A model's front as (heights 0..1, coverage, colour, info), all at SIZE."""
    np, Image = _np()
    unknown = set(fit) - FIT_KEYS
    if unknown:
        raise SystemExit(f"{glb}: unknown fit settings {sorted(unknown)} (known: {sorted(FIT_KEYS)})")
    with tempfile.TemporaryDirectory() as tmp:
        run_blender(["bake", "--glb", str(glb), "--out", tmp, "--front", fit.get("front", "auto"),
                     "--spin", str(float(fit.get("spin", 0))), "--fit-radius", str(FIT_R * float(fit.get("scale", 1))),
                     "--size", str(SIZE * SUPERSAMPLE)])
        info = json.loads((Path(tmp) / "bake.json").read_text())
        h16 = np.asarray(Image.open(Path(tmp) / "height.png"), dtype=np.float32) / 65535.0
        rgba = np.asarray(Image.open(Path(tmp) / "colour.png").convert("RGBA"), dtype=np.float32) / 255.0
        nrm = np.asarray(Image.open(Path(tmp) / "normal.png").convert("RGB"), dtype=np.float32) / 255.0 * 2 - 1
    down = lambda a: a.reshape(SIZE, SUPERSAMPLE, SIZE, SUPERSAMPLE, *a.shape[2:]).mean(axis=(1, 3))
    a = down(rgba[..., 3])
    z = info["z_min"] + h16 * (info["z_max"] - info["z_min"])
    z = down(z * rgba[..., 3]) / np.maximum(a, 1e-6)
    colour = down(rgba[..., :3] * rgba[..., 3:4]) / np.maximum(a, 1e-6)[..., None]
    h, relief = relief_heights(z, a, fit)
    info.update(relief)
    # the shading normals, flattened by the same depth as the heights: a slope
    # of dz/dx becomes depth * dz/dx
    n = down(nrm)
    nz = np.maximum(n[..., 2], 0.05)
    n = np.stack([n[..., 0] / nz * relief["depth"], n[..., 1] / nz * relief["depth"], np.ones_like(nz)], axis=-1)
    n /= np.linalg.norm(n, axis=-1, keepdims=True)
    return h, a, colour, n.astype(np.float32), info


def relief_heights(z, a, fit):
    """Model Z (face units) to heights: the commonest level in the field is the
    field, and the tallest relief lands RELIEF_FILL above it, times fit.depth."""
    np, _ = _np()
    r = radius_map()
    solid = a > 0.99
    ring = solid & (r > 0.3 * FIELD_R) & (r < 0.95 * FIELD_R)
    if ring.sum() < 1000:
        raise SystemExit("the model barely covers the coin's field; check its front with fit.front")
    zs = z[ring]
    counts, edges = np.histogram(zs, bins=max(10, int((zs.max() - zs.min()) / 0.1)))
    field_z = float(edges[counts.argmax()] + (edges[1] - edges[0]) / 2)
    rel = z - field_z
    tall = float(np.percentile(rel[solid & (r < FIELD_R)], 99.5))
    depth = float(np.clip(RELIEF_FILL * SPAN / max(tall, 1e-6), 0.1, 2.0)) * float(fit.get("depth", 1))
    h = np.clip(FIELD_LEVEL + rel / SPAN * depth, 0, 1)
    h = FIELD_LEVEL * (1 - a) + h * a
    inside = solid & (r < FIELD_R)
    clamped = float(((h <= 0.001) | (h >= 0.999))[inside].mean())
    return h.astype(np.float32), {"field_z": round(field_z, 3), "depth": round(depth, 4), "clamped": round(clamped, 4)}


def patina(colour, a, strength=1.0):
    """The model's paint as dirt: darker than its surroundings means grime in a
    crevice, and darker overall means tarnish. 1 is clean metal."""
    np, _ = _np()
    lum = colour @ np.array([0.2126, 0.7152, 0.0722], dtype=np.float32)
    lum = np.where(a > 0.5, lum, np.nan)
    med = float(np.nanmedian(lum)) if np.isfinite(lum).any() else 1.0
    lum = np.nan_to_num(lum, nan=med)
    local = box_blur(lum, 10)
    crevice = np.clip((local - lum) / (local + 0.02) * 2.2, 0, 1)
    tarnish = np.clip(lum / max(med, 1e-3), 0.55, 1.0)
    wear = (1 - 0.5 * crevice) * (0.7 + 0.3 * tarnish)
    wear = 1 - float(strength) * (1 - np.clip(wear, 0, 1))
    wear = np.where(a > 0.5, box_blur(wear, 1), 1.0)
    return np.clip(wear, 0.45, 1.0).astype(np.float32)


# ---------------------------------------------------------------- maps

def radius_map():
    np, _ = _np()
    c = (np.arange(SIZE, dtype=np.float32) + 0.5) * FACE / SIZE - FACE / 2
    return np.hypot(c[None, :], c[:, None])


def compose(art, frame):
    """The whole face: the art inside the field, the frame outside it."""
    np, _ = _np()
    r = radius_map()
    px = FACE / SIZE
    inside = np.clip((FIELD_R - r) / px + 0.5, 0, 1)
    (ah, aa), (fh, fa) = art, frame
    field = FIELD_LEVEL * (1 - aa) + ah * aa
    band = FIELD_LEVEL * (1 - fa) + fh * fa
    return field * inside + band * (1 - inside)


def box_blur(a, r):
    np, _ = _np()
    k = 2 * r + 1
    p = np.pad(a, r, mode="edge")
    c = p.cumsum(0).cumsum(1)
    c = np.pad(c, ((1, 0), (1, 0)))
    return (c[k:, k:] - c[:-k, k:] - c[k:, :-k] + c[:-k, :-k]) / (k * k)


def maps(h, back=False, wear=None, model_normals=None):
    """Normal, ORM and shade images from one face's heights, and for a model
    its own normals (inside the field) and patina."""
    np, Image = _np()
    p = np.pad(h, 1, mode="edge")
    nx = -(p[1:-1, 2:] - p[1:-1, :-2]) * NORMAL_STRENGTH
    ny = (p[2:, 1:-1] - p[:-2, 1:-1]) * NORMAL_STRENGTH   # image rows run down, texture v up
    nz = np.ones_like(h)
    length = np.sqrt(nx * nx + ny * ny + nz * nz)
    n = np.stack([nx, ny, nz], axis=-1) / length[..., None]
    r = radius_map()
    if model_normals is not None:
        inside = np.clip((FIELD_R - 1.5 - r) / (FACE / SIZE), 0, 1)[..., None]
        n = model_normals * inside + n * (1 - inside)
        n /= np.linalg.norm(n, axis=-1, keepdims=True)
    normal = Image.fromarray(((n * 0.5 + 0.5) * 255 + 0.5).astype(np.uint8), "RGB")

    occlusion = np.clip(1 + (h - box_blur(h, 7)) * 3.2, 0.5, 1.0)
    relief = (np.abs(h - FIELD_LEVEL) > 0.035) & (r < FIELD_R + 2)
    rough = np.where(relief, ROUGH_RELIEF, ROUGH_FIELD).astype(np.float32)
    if wear is not None:
        inside = r < FIELD_R
        occlusion = np.where(inside, occlusion * wear, occlusion)
        rough = np.where(inside, np.minimum(rough + (1 - wear) * 0.5, 0.85), rough)
    rough = box_blur(rough, 1)
    metal = np.ones_like(h)
    if back:
        inlay = r < INLAY_R
        rough[inlay], metal[inlay], occlusion[inlay] = 0.22, 0.0, 1.0
    orm = np.stack([occlusion, rough, metal], axis=-1)
    orm = Image.fromarray((orm * 255 + 0.5).astype(np.uint8), "RGB")

    lx, ly, lz = LIGHT
    ll = (lx * lx + ly * ly + lz * lz) ** 0.5
    lit = (n[..., 0] * lx + n[..., 1] * ly + n[..., 2] * lz) / ll
    shade = 0.5 + (lit - lz / ll) * 1.4 + (occlusion - 1) * 0.6
    shade = np.where(r < COIN_R, shade, 0.5)
    shade = Image.fromarray((np.clip(shade, 0, 1) * 255 + 0.5).astype(np.uint8), "L")
    shade = shade.resize((SHADE_SIZE, SHADE_SIZE), Image.LANCZOS)
    return normal, orm, shade


_frame_cache: dict[tuple[str, str], tuple] = {}


def frame_for(tier: str):
    svg = (SRC / FRAME / "frame.svg").read_text()
    key = (hashlib.sha256(svg.encode()).hexdigest(), tier)
    if key not in _frame_cache:
        _frame_cache[key] = render_tier(svg, tier)
    return _frame_cache[key]


def face_maps(medal: str | None, tier: str, glb: Path | None = None, fit: dict | None = None):
    """(normal, orm, shade, info) for one tier of a medal, or of a loose model."""
    if medal == BACK:
        art = render_tier((SRC / BACK / "art.svg").read_text(), tier)
        return (*maps(compose(art, frame_for(tier)), back=True), {})
    fit = fit_of(medal, tier) if fit is None else fit
    h, a, colour, normals, info = bake_model(glb or SRC / medal / f"{tier}.glb", fit)
    wear = patina(colour, a, fit.get("wear", 1.0))
    return (*maps(compose((h, a), frame_for(tier)), wear=wear, model_normals=normals), info)


def build(medal: str) -> None:
    out = MAPS / medal
    tiers = tiers_of(medal)
    if not tiers:
        raise SystemExit(f"src/{medal} has no bronze.glb, silver.glb or gold.glb")
    out.mkdir(parents=True, exist_ok=True)
    info = {}
    for tier in tiers:
        normal, orm, shade, info[tier] = face_maps(medal, tier)
        normal.save(out / f"{tier}_normal.webp", lossless=True, method=6)
        orm.save(out / f"{tier}_orm.png", optimize=True)
        shade.save(out / f"{tier}_shade.png", optimize=True)
        if info[tier].get("clamped", 0) > 0.02:
            print(f"  {medal} {tier}: {info[tier]['clamped']:.0%} of the field is clamped flat; "
                  f"lower fit.depth", file=sys.stderr)
    for tier in set(TIERS) - set(tiers):              # a tier whose model was removed
        for f in out.glob(f"{tier}_*"):
            f.unlink()
    (out / "manifest.json").write_text(json.dumps({
        "source_hash": source_hash(medal),
        "generator": GENERATOR_VERSION,
        "tiers": tiers,
        "placed": {t: {k: i[k] for k in ("front_found", "scale", "field_z", "depth", "clamped") if k in i}
                   for t, i in info.items() if i},
    }, indent=2) + "\n")
    print(f"built {medal}: {', '.join(tiers)}")


def stale() -> list[str]:
    return [m for m in medal_ids() if built_hash(m) != source_hash(m)]


def check() -> int:
    """Stale maps, misplaced sources and catalog entries out of step with src/."""
    problems = [f"maps/{m} is out of date with src/{m}" for m in stale()]
    medals = catalog()
    listed = {m["id"] for m in medals}
    allowed = {f"{t}.glb" for t in TIERS}
    for m in medal_ids():
        if m == BACK:
            continue
        if m not in listed:
            problems.append(f"src/{m} has no entry in medals.json")
        for f in (SRC / m).iterdir():
            if f.name.startswith("."):
                continue
            size = f.stat().st_size / 2**20
            if f.name not in allowed:
                problems.append(f"src/{m}/{f.name}: a medal's sources are bronze.glb, silver.glb and gold.glb only")
            elif size > MAX_SOURCE_MB:
                problems.append(f"src/{m}/{f.name} is {size:.0f} MB, over {MAX_SOURCE_MB} MB: shrink it with --tidy")
            elif size > LARGE_SOURCE_MB:
                print(f"note: src/{m}/{f.name} is {size:.0f} MB; --tidy would shrink it", file=sys.stderr)
    for m in medals:
        have = tiers_of(m["id"]) if (SRC / m["id"]).is_dir() else []
        if m.get("status") not in STATUSES:
            problems.append(f"{m['id']}: status must be one of {', '.join(STATUSES)}")
        elif m["status"] == "draft" and not have:
            problems.append(f"{m['id']} is a draft but has no models in src/{m['id']}")
        elif m["status"] == "done" and len(have) < len(TIERS):
            problems.append(f"{m['id']} is done but has only {', '.join(have) or 'no tiers'}")
        for tier, fit in (m.get("fit") or {}).items():
            if tier not in TIERS or set(fit) - FIT_KEYS:
                problems.append(f"{m['id']}: fit.{tier} has unknown settings (known: {', '.join(sorted(FIT_KEYS))})")
    for p in problems:
        print(p, file=sys.stderr)
    if problems:
        print("Run: python3 scripts/generate_medals.py", file=sys.stderr)
    return 1 if problems else 0


# ---------------------------------------------------------------- review pictures

def palette() -> dict:
    """The medal metals from ColorPalette.swift, so previews never restate them."""
    text = PALETTE_SWIFT.read_text()
    out: dict = {}
    pat = r"static let medal(Bronze|Silver|Gold)(Center|Edge|Rim)UI = UIColor\(red: ([\d.]+), green: ([\d.]+), blue: ([\d.]+)"
    for tier, part, r, g, b in re.findall(pat, text):
        out.setdefault(tier.lower(), {})[part.lower()] = "#" + "".join(f"{round(float(v) * 255):02x}" for v in (r, g, b))
    return out


def _hex(h: str):
    np, _ = _np()
    return np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)], np.float32) / 255


def lit_image(normal, orm, tier: str, size: int):
    """A quick lit picture of a face (key light top left, a soft specular)."""
    np, Image = _np()
    pal = palette()[tier]
    n = np.asarray(normal.convert("RGB"), np.float32) / 255 * 2 - 1
    o = np.asarray(orm.convert("RGB"), np.float32) / 255
    albedo = _hex(pal["center"]) * 0.65 + _hex(pal["edge"]) * 0.35
    light = np.array([-0.45, 0.55, 0.7])
    light /= np.linalg.norm(light)
    half = light + np.array([0, 0, 1.0])
    half /= np.linalg.norm(half)
    ndl = np.clip((n * light).sum(-1), 0, 1)
    ndh = np.clip((n * half).sum(-1), 0, 1)
    rough = np.maximum(o[..., 1], 0.05)
    spec = ndh ** (2 / rough ** 2) * (1 - rough)
    col = albedo * (0.28 + 0.85 * ndl[..., None]) * o[..., :1] + spec[..., None] * 0.6 * (albedo * 0.5 + 0.5)
    col = np.clip(col, 0, 1) ** (1 / 1.1)
    col[radius_map() > COIN_R] = [0.11, 0.11, 0.13]
    return Image.fromarray((col * 255).astype(np.uint8)).resize((size, size), Image.LANCZOS)


def card_image(shade, tier: str, px: int):
    """The flat card coin as the apps draw it: palette gradient, shade in hard light."""
    np, Image = _np()
    pal = palette()[tier]
    s = np.asarray(shade.convert("L").resize((px, px), Image.LANCZOS), np.float32)[..., None] / 255
    y, x = np.mgrid[0:px, 0:px]
    rr = (np.hypot(x + 0.5 - px / 2, y + 0.5 - px / 2) / (px / 2))[..., None]
    base = _hex(pal["center"]) * (1 - rr) + _hex(pal["edge"]) * rr
    out = np.where(s < 0.5, 2 * base * s, 1 - 2 * (1 - base) * (1 - s))
    out[rr[..., 0] > 1] = [0.11, 0.11, 0.13]
    return Image.fromarray((np.clip(out, 0, 1) * 255).astype(np.uint8))


def sheet(faces: list[tuple], out: Path, size: int = 560) -> None:
    """Columns of (normal, orm, shade, tier): the lit coin over its card coins at 88 and 43 dp (3x)."""
    _, Image = _np()
    img = Image.new("RGB", (len(faces) * (size + 10) + 10, size + 300), (28, 28, 33))
    for i, (normal, orm, shade, tier) in enumerate(faces):
        x = 10 + i * (size + 10)
        img.paste(lit_image(normal, orm, tier, size), (x, 10))
        img.paste(card_image(shade, tier, 264), (x, size + 20))
        img.paste(card_image(shade, tier, 129), (x + 280, size + 20))
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out)
    print(f"wrote {out}")


def review(medal: str, out: Path) -> None:
    _, Image = _np()
    faces = [(Image.open(MAPS / medal / f"{t}_normal.webp"), Image.open(MAPS / medal / f"{t}_orm.png"),
              Image.open(MAPS / medal / f"{t}_shade.png"), t) for t in tiers_of(medal)
             if (MAPS / medal / f"{t}_normal.webp").exists()]
    if not faces:
        raise SystemExit(f"{medal} has no built maps; run --medal {medal}")
    sheet(faces, out)


def try_models(glbs: list[Path], tier: str, fit: dict, out: Path) -> None:
    faces = []
    for i, glb in enumerate(glbs, 1):
        normal, orm, shade, info = face_maps(None, tier, glb=glb, fit=fit)
        print(f"{i}. {glb.name}: front {info['front_found']}, depth x{info['depth']}, "
              f"{info['clamped']:.0%} of the field clamped")
        faces.append((normal, orm, shade, tier))
    sheet(faces, out)


def tidy(glb: Path, out: Path, max_faces: int, texture: int) -> None:
    lines = run_blender(["tidy", "--glb", str(glb), "--out", str(out), "--max-faces", str(max_faces),
                         "--texture", str(texture)]).splitlines()
    print(next((ln for ln in lines if ln.startswith("tidied")), "tidied"))
    print(f"{glb.stat().st_size / 2**20:.1f} MB -> {out.stat().st_size / 2**20:.1f} MB")


# ---------------------------------------------------------------- preview server

def serve(port: int) -> None:
    lock = threading.Lock()

    def rebuild_loop():
        while True:
            for m in stale():
                with lock:
                    try:
                        build(m)
                    except SystemExit as e:
                        print(e, file=sys.stderr)
                    except Exception as e:  # keep serving through a bad save
                        print(f"{m}: {e}", file=sys.stderr)
            time.sleep(1.0)

    class Handler(http.server.SimpleHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def send_bytes(self, body: bytes, ctype: str):
            self.send_response(200)
            self.send_header("Content-Type", ctype)
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def send_file(self, base: Path, rel: str):
            path = (base / rel).resolve()
            if not path.is_relative_to(base.resolve()) or not path.is_file():
                self.send_error(404)
                return
            types = {".html": "text/html", ".js": "text/javascript", ".png": "image/png",
                     ".webp": "image/webp", ".json": "application/json"}
            self.send_bytes(path.read_bytes(), types.get(path.suffix, "application/octet-stream"))

        def do_GET(self):
            route = self.path.split("?")[0]
            if route == "/":
                self.send_file(PREVIEW, "index.html")
            elif route == "/api/state":
                state = {
                    "medals": catalog(),
                    "built": {m: built_hash(m) for m in medal_ids()},
                    "tiers": {m: tiers_of(m) for m in medal_ids()},
                    "palette": palette(),
                    "constants": {"coinRadius": COIN_R, "inlayRadius": INLAY_R},
                }
                self.send_bytes(json.dumps(state).encode(), "application/json")
            elif route == "/icon.png":
                self.send_bytes(APP_ICON.read_bytes(), "image/png")
            elif route.startswith("/maps/"):
                self.send_file(MAPS, route[len("/maps/"):])
            else:
                self.send_file(PREVIEW, route.lstrip("/"))

    threading.Thread(target=rebuild_loop, daemon=True).start()
    server = http.server.ThreadingHTTPServer(("127.0.0.1", port), Handler)
    print(f"Medal preview: http://localhost:{port}  (rebuilds when a model changes; Ctrl-C to stop)")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--medal", action="append", help="rebuild this medal (repeatable)")
    ap.add_argument("--all", action="store_true", help="rebuild every medal")
    ap.add_argument("--check", action="store_true", help="fail if anything is stale or out of place")
    ap.add_argument("--serve", action="store_true", help="preview on localhost, rebuilding when a model changes")
    ap.add_argument("--port", type=int, default=8642)
    ap.add_argument("--review", metavar="MEDAL", help="write a picture of a built medal's tiers to --out")
    ap.add_argument("--try", dest="try_", nargs="+", type=Path, metavar="GLB",
                    help="compare candidate models side by side in --out, as --tier")
    ap.add_argument("--tier", choices=TIERS, default="gold", help="the metal for --try")
    ap.add_argument("--fit", type=json.loads, default={}, help='fit settings for --try, as JSON: {"spin": 90}')
    ap.add_argument("--tidy", type=Path, metavar="GLB", help="write a smaller copy of a model to --out")
    ap.add_argument("--max-faces", type=int, default=400_000)
    ap.add_argument("--texture", type=int, default=2048)
    ap.add_argument("--out", type=Path)
    args = ap.parse_args()
    if args.check:
        return check()
    if args.review or args.try_ or args.tidy:
        if not args.out:
            raise SystemExit("--review, --try and --tidy need --out")
        if args.review:
            review(args.review, args.out)
        elif args.try_:
            try_models(args.try_, args.tier, args.fit, args.out)
        else:
            tidy(args.tidy, args.out, args.max_faces, args.texture)
        return 0
    todo = args.medal or (medal_ids() if args.all else stale())
    for m in todo:
        if not (SRC / m).is_dir():
            raise SystemExit(f"no sources in {SRC / m}")
        build(m)
    if not todo and not args.serve:
        print("all medal maps are up to date")
    if args.serve:
        serve(args.port)
    return 0


if __name__ == "__main__":
    sys.exit(main())
