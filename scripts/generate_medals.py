#!/usr/bin/env python3
"""Build the medal relief maps both apps use, from the sources in
shared/data/medals/src. docs/MEDALS.md is the spec: the height encoding, the
tier rules and what each output is for. The medal-design skill is the process
around it.

A medal is one height drawing per achievement ("grey is height": white high,
black low, FIELD_LEVEL the coin's field), either

  src/<id>/art.svg                 vector, every tier in one file, or
  src/<id>/{bronze,silver,gold}.png  16-bit heights, one per tier (Blender)

composited inside the shared frame (src/_frame/frame.svg). The back is
src/_back/art.svg in the same frame. For every tier this writes, to
maps/<id>/:

  <tier>_normal.webp   tangent-space normals for the lit 3D coin
  <tier>_orm.png       R occlusion, G roughness, B metalness (glTF's ORM)
  <tier>_shade.png     small grey light-and-shadow map for flat card coins,
                       neutral 128 on the flat field, applied as hard light
                       over the ColorPalette metal (like textures/relief.png)
  manifest.json        the hash of the sources it was built from

Usage:
  python3 scripts/generate_medals.py                 # rebuild medals whose sources changed
  python3 scripts/generate_medals.py --medal africa  # rebuild one medal, changed or not
  python3 scripts/generate_medals.py --all           # rebuild everything
  python3 scripts/generate_medals.py --check         # fail if any maps are stale (CI)
  python3 scripts/generate_medals.py --serve         # build, then preview on localhost,
                                                     # rebuilding whenever a source is saved

Building needs numpy, Pillow and resvg-py (pip install numpy pillow resvg-py);
--check needs only the standard library.
"""

from __future__ import annotations

import argparse
import hashlib
import http.server
import io
import json
import re
import sys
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
PALETTE_SWIFT = ROOT / "ios" / "voyage" / "ColorPalette.swift"
APP_ICON = ROOT / "ios" / "voyage" / "Assets.xcassets" / "AppIcon.appiconset" / "voyage_icon.png"

TIERS = ("bronze", "silver", "gold")
FRAME, BACK = "_frame", "_back"

# The coin face, in source units: a 400 x 400 square, centre (200, 200). Art
# lives inside the field; the frame owns the band outside it.
FACE = 400.0
COIN_R = 200.0
FIELD_R = 150.0
INLAY_R = 84.0          # the back's logo disc; the apps paint the app icon into it
FIELD_LEVEL = 0.25      # height of the flat field (#404040 in an SVG)

SIZE = 1024             # normal and ORM maps
SUPERSAMPLE = 2         # SVGs render at SIZE * SUPERSAMPLE, then average down
SHADE_SIZE = 320        # card coins: 88dp at 3x, with a little to spare
NORMAL_STRENGTH = 7.5   # slope gain: how steep a unit of height reads
ROUGH_FIELD = 0.20      # mirror-polished field and rim
ROUGH_RELIEF = 0.42     # frosted relief, like a proof coin
LIGHT = (-1.0, 1.0, 1.4)  # card shading: from the top left, as the 3D key light

# Bump when anything above, or the maths below, changes the output: every
# medal then rebuilds and --check fails until they have.
GENERATOR_VERSION = 2

TIER_ID = re.compile(r"^(?:(?P<base>.+?)(?:@|__))?(?P<tier>bronze|silver|gold)$", re.IGNORECASE)


# ---------------------------------------------------------------- sources

def catalog() -> list[dict]:
    return json.loads(CATALOG.read_text())["medals"]


def medal_ids() -> list[str]:
    """Every medal with sources, plus the back."""
    return sorted(p.name for p in SRC.iterdir() if p.is_dir() and p.name != FRAME)


def _is_source(p: Path) -> bool:
    # .blend files are git-ignored, so they must not count towards the hash CI checks
    return p.is_file() and not p.name.startswith(".") and not re.search(r"\.blend\d*$", p.name)


def source_files(medal: str) -> list[Path]:
    return [p for d in (SRC / medal, SRC / FRAME) for p in sorted(d.rglob("*")) if _is_source(p)]


def source_hash(medal: str) -> str:
    h = hashlib.sha256(f"generator {GENERATOR_VERSION}\n".encode())
    for p in source_files(medal):
        h.update(str(p.relative_to(SRC)).encode() + b"\0")
        h.update(p.read_bytes())
    return h.hexdigest()


def built_hash(medal: str) -> str | None:
    manifest = MAPS / medal / "manifest.json"
    if not manifest.exists():
        return None
    return json.loads(manifest.read_text()).get("source_hash")


def kind_of(medal: str) -> str:
    d = SRC / medal
    if (d / "art.svg").exists():
        return "svg"
    if all((d / f"{t}.png").exists() for t in TIERS):
        return "png"
    have = ", ".join(sorted(p.name for p in d.iterdir())) or "nothing"
    raise SystemExit(f"{d}: needs art.svg or bronze.png, silver.png and gold.png (has {have})")


# ---------------------------------------------------------------- tiers in an SVG

def svg_for_tier(svg_text: str, tier: str) -> str:
    """The SVG as tier `tier` shows it.

    An element's tier is set by its own id or its nearest ancestor's: an id
    that is a tier name ("silver"), or ends in one after @ or __
    ("head@gold", "head__gold"). Untagged elements are bronze. A tier shows
    everything up to itself, and within a family ("head", "head@silver",
    "head@gold") only the highest member it reaches.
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


# ---------------------------------------------------------------- rendering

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
    a = rgba[..., 3]
    grey = rgba[..., :3].mean(axis=2)
    return dequantize(grey), a


def load_height_png(path: Path):
    """A 16-bit (or 8-bit) grey height PNG, resized to SIZE; full coverage
    unless it has an alpha channel."""
    np, Image = _np()
    im = Image.open(path)
    alpha = None
    if im.mode in ("LA", "RGBA"):
        alpha = np.asarray(im.getchannel("A").resize((SIZE, SIZE), Image.LANCZOS), dtype=np.float32) / 255.0
    if im.mode in ("I;16", "I;16B", "I"):
        h = np.asarray(im, dtype=np.float32) / 65535.0
    else:
        h = dequantize(np.asarray(im.convert("L"), dtype=np.float32) / 255.0)
    if im.width != im.height:
        raise SystemExit(f"{path}: must be square, is {im.width} x {im.height}")
    h = np.asarray(Image.fromarray(h, mode="F").resize((SIZE, SIZE), Image.LANCZOS), dtype=np.float32)
    return np.clip(h, 0, 1), (alpha if alpha is not None else np.ones_like(h))


DEQUANTIZE_PASSES = 32


def dequantize(h):
    """Smooth 8-bit heights without moving them: every pixel stays within half a
    grey level of what was drawn. A slow gradient stored in 8 bits is a flight
    of one-level terraces, and the normal map draws every step as a line; this
    turns them back into the ramp they came from, while edges, which jump many
    levels, stay put."""
    np, _ = _np()
    lo, hi = h - 0.5 / 255, h + 0.5 / 255
    x = h
    for _ in range(DEQUANTIZE_PASSES):
        x = np.clip(box_blur(x, 2), lo, hi)
    return x.astype(np.float32)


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


def maps(h, back=False):
    """Normal, ORM and shade images from one face's heights."""
    np, Image = _np()
    p = np.pad(h, 1, mode="edge")
    nx = -(p[1:-1, 2:] - p[1:-1, :-2]) * NORMAL_STRENGTH
    ny = (p[2:, 1:-1] - p[:-2, 1:-1]) * NORMAL_STRENGTH   # image rows run down, texture v up
    nz = np.ones_like(h)
    length = np.sqrt(nx * nx + ny * ny + nz * nz)
    n = np.stack([nx, ny, nz], axis=-1) / length[..., None]
    normal = Image.fromarray(((n * 0.5 + 0.5) * 255 + 0.5).astype(np.uint8), "RGB")

    r = radius_map()
    occlusion = np.clip(1 + (h - box_blur(h, 7)) * 3.2, 0.5, 1.0)
    relief = (np.abs(h - FIELD_LEVEL) > 0.035) & (r < 181)
    rough = np.where(relief, ROUGH_RELIEF, ROUGH_FIELD).astype(np.float32)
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


def render_tier(svg_text: str, tier: str):
    return render_svg(svg_for_tier(svg_text, tier))


def frame_tiers(frame_svg: str, pool) -> dict:
    """The frame rendered at each tier, kept across medals in one run."""
    key = hashlib.sha256(frame_svg.encode()).hexdigest()
    todo = [t for t in TIERS if (key, t) not in _frame_cache]
    for t, r in zip(todo, pool.map(render_tier, [frame_svg] * len(todo), todo)):
        _frame_cache[(key, t)] = r
    return {t: _frame_cache[(key, t)] for t in TIERS}


def build(medal: str) -> None:
    from concurrent.futures import ProcessPoolExecutor

    frame_svg = (SRC / FRAME / "frame.svg").read_text()
    kind = kind_of(medal)
    out = MAPS / medal
    out.mkdir(parents=True, exist_ok=True)
    with ProcessPoolExecutor(max_workers=3) as pool:   # one process per tier
        frames = frame_tiers(frame_svg, pool)
        if kind == "svg":
            art_svg = (SRC / medal / "art.svg").read_text()
            arts = list(pool.map(render_tier, [art_svg] * len(TIERS), TIERS))
        else:
            arts = [load_height_png(SRC / medal / f"{t}.png") for t in TIERS]
    for tier, art in zip(TIERS, arts):
        normal, orm, shade = maps(compose(art, frames[tier]), back=medal == BACK)
        normal.save(out / f"{tier}_normal.webp", lossless=True, method=6)
        orm.save(out / f"{tier}_orm.png", optimize=True)
        shade.save(out / f"{tier}_shade.png", optimize=True)
    (out / "manifest.json").write_text(json.dumps({
        "source_hash": source_hash(medal),
        "source": kind,
        "generator": GENERATOR_VERSION,
        "tiers": list(TIERS),
    }, indent=2) + "\n")
    print(f"built {medal} ({kind})")


def stale() -> list[str]:
    return [m for m in medal_ids() if built_hash(m) != source_hash(m)]


def check() -> int:
    """Stale or missing maps, and catalog entries out of step with src/."""
    problems = [f"maps/{m} is out of date with src/{m}" for m in stale()]
    listed = {m["id"] for m in catalog()}
    for m in medal_ids():
        if m != BACK and m not in listed:
            problems.append(f"src/{m} has no entry in medals.json")
    for m in catalog():
        has_src = (SRC / m["id"]).is_dir()
        if m["status"] != "todo" and not has_src:
            problems.append(f"{m['id']} is {m['status']} but has no src/{m['id']}")
    for p in problems:
        print(p, file=sys.stderr)
    if problems:
        print("Run: python3 scripts/generate_medals.py", file=sys.stderr)
    return 1 if problems else 0


# ---------------------------------------------------------------- preview server

def palette() -> dict:
    """The medal metals from ColorPalette.swift, so the preview never restates them."""
    text = PALETTE_SWIFT.read_text()
    out: dict = {}
    pat = r"static let medal(Bronze|Silver|Gold)(Center|Edge|Rim)UI = UIColor\(red: ([\d.]+), green: ([\d.]+), blue: ([\d.]+)"
    for tier, part, r, g, b in re.findall(pat, text):
        out.setdefault(tier.lower(), {})[part.lower()] = "#" + "".join(f"{round(float(v) * 255):02x}" for v in (r, g, b))
    return out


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
                     ".webp": "image/webp", ".svg": "image/svg+xml", ".json": "application/json"}
            self.send_bytes(path.read_bytes(), types.get(path.suffix, "application/octet-stream"))

        def do_GET(self):
            route = self.path.split("?")[0]
            if route == "/":
                self.send_file(PREVIEW, "index.html")
            elif route == "/api/state":
                state = {
                    "medals": catalog(),
                    "built": {m: built_hash(m) for m in medal_ids()},
                    "palette": palette(),
                    "constants": {"size": SIZE, "fieldLevel": FIELD_LEVEL, "face": FACE, "fieldRadius": FIELD_R,
                                  "coinRadius": COIN_R, "inlayRadius": INLAY_R, "normalStrength": NORMAL_STRENGTH,
                                  "roughField": ROUGH_FIELD, "roughRelief": ROUGH_RELIEF, "light": LIGHT},
                }
                self.send_bytes(json.dumps(state).encode(), "application/json")
            elif route == "/icon.png":
                self.send_bytes(APP_ICON.read_bytes(), "image/png")
            elif route.startswith("/maps/"):
                self.send_file(MAPS, route[len("/maps/"):])
            elif route.startswith("/src/"):
                self.send_file(SRC, route[len("/src/"):])
            else:
                self.send_file(PREVIEW, route.lstrip("/"))

    threading.Thread(target=rebuild_loop, daemon=True).start()
    server = http.server.ThreadingHTTPServer(("127.0.0.1", port), Handler)
    print(f"Medal preview: http://localhost:{port}  (rebuilds on save; Ctrl-C to stop)")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--medal", action="append", help="rebuild this medal (repeatable)")
    ap.add_argument("--all", action="store_true", help="rebuild every medal")
    ap.add_argument("--check", action="store_true", help="fail if any maps are stale")
    ap.add_argument("--serve", action="store_true", help="preview on localhost, rebuilding on save")
    ap.add_argument("--port", type=int, default=8642)
    args = ap.parse_args()
    if args.check:
        return check()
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
