# Medals

Each achievement has its own medal, struck in bronze, silver and gold. Each
tier is its own 3D model, made by an AI generator (or a sculpt, or anything
else that exports glTF). You add the model files; the build turns their front
into textures for the shared coin. This page is the spec. The `medal-design`
skill (`.claude/skills/medal-design/SKILL.md`) is the process for generating,
choosing and iterating.

```
shared/data/medals/
  medals.json                the catalog: per achievement its animal, status
                             (todo, draft, done), brief and prompt per tier,
                             the generator used, and fit settings
  src/<id>/bronze.glb        one model per tier: these are the medal
  src/<id>/silver.glb
  src/<id>/gold.glb
  src/_frame/frame.svg       the rim every medal shares (a height drawing)
  src/_back/art.svg          the back every medal shares (the app icon goes in its inlay)
  maps/<id>/…                generated: never edit by hand
scripts/generate_medals.py   the build, --check, --try, --review, --tidy and the preview
scripts/medal_bake.py        the Blender half of the build
scripts/medal_preview/       the preview page
```

## A medal model

- **Format:** glTF binary (`.glb`). Every AI 3D generator, Blender, ZBrush,
  Nomad Sculpt and most stores export it.
- **What counts:** only the front, as seen straight on. The model can be a
  whole coin, a medallion or a relief plaque, at any size. Nothing is
  needed on the back or the edge.
- **Detail:** the relief should carry the detail, in the geometry or in
  smooth shading normals. Fine wrinkles survive down to about 1/500 of the
  coin's width.
- **Paint:** the model's colour texture becomes patina. Darker paint in
  hollows reads as grime, and darker areas as tarnish. Its colours are
  ignored: the metal comes from `ColorPalette` (`medalBronze…`,
  `medalSilver…`, `medalGold…`), so every medal matches.
- **Size:** at most 25 MB a file, the GitHub browser-upload limit. Over 8 MB,
  `--check` suggests shrinking it:
  `python3 scripts/generate_medals.py --tidy raw.glb --out src/<id>/gold.glb`
  decimates to 400k faces, scales textures to 2048 px and compresses the
  mesh (Draco, in the Blender app). Keep your full-size originals yourself.
- **Content:** no lettering of any kind, including the fake inscriptions AI
  likes to add. No flags, logos, real people, or copies of real coins.
- **Tiers:** the three tiers are the same animal in the same pose, and
  bronze, silver and gold each get richer. Silver and gold may add setting,
  texture and ornament.

A tier without a model simply isn't built yet. Once the apps are wired up,
they should fall back to their current medal for it.

## How a model is placed

`medal_bake.py` runs in Blender, from the Blender app (found on `PATH`, in
`/Applications`, or set `MEDAL_BLENDER`) or from a Python with the `bpy`
module. For each model it:

1. **Finds the front.** A coin is a thin disc, so its thinnest axis is its
   normal. Of the two sides, the one facing glTF +Z wins, the side
   image-to-3D tools export as the view they were given. Otherwise the side
   with more relief wins. "Up" is glTF +Y.
2. **Centres and scales it** so its outline lands at r 184 of the 400-unit
   face. The coin's own rim, if it has one, then hides under the shared rim,
   which covers r 172–200.
3. **Renders from straight above:** heights, smooth shading normals, and its
   unlit paint.

Then `generate_medals.py`:

- takes the commonest height in the field as the field level;
- scales the relief so the tallest 0.5% lands 0.65 above it, and flattens the
  normals by the same factor;
- turns the paint into patina;
- puts everything inside the rim.

When a model comes out wrong, fix it in `medals.json` rather than editing the
model. These settings go under `"fit"`, per tier:

| setting | default | for |
| --- | --- | --- |
| `front` | `"auto"` | the model's front axis in Blender terms (`"+x"`, `"-y"`, …) when it was found wrongly |
| `spin` | `0` | degrees clockwise, when it came out tilted |
| `scale` | `1` | zoom: above 1 crops into the design, below 1 shrinks it |
| `depth` | `1` | relief depth relative to the automatic depth; lower it when the build reports clamping |
| `wear` | `1` | patina strength: 0 is clean metal |

```json
{ "id": "africa", "status": "draft", "fit": { "gold": { "spin": -4, "depth": 0.9 } } }
```

`maps/<id>/manifest.json` records how each tier was placed. It notes how the
front was found, the automatic depth and how much of the field clamped.

## Outputs

For each tier with a model, the build writes:

| file | what | used by |
| --- | --- | --- |
| `<tier>_normal.webp` | 1024 px tangent-space normals (lossless) | the lit 3D coin |
| `<tier>_orm.png` | 1024 px R occlusion and patina, G roughness, B metalness (glTF ORM) | the lit 3D coin |
| `<tier>_shade.png` | 320 px grey, 128 on the flat field | flat card coins |
| `manifest.json` | the source hash, tiers and placement | `--check` |

The finish:

- The field and rim are mirror-polished (roughness 0.20).
- The relief is frosted (0.42), like a proof coin.
- Patina darkens and roughens.
- The back's inlay is non-metal.

Each medal is about 1–2 MB of maps, bundled in both apps. A change to the
build's constants or maths, here or in `medal_bake.py`, must bump
`GENERATOR_VERSION`.

## Commands

```bash
python3 scripts/generate_medals.py                    # rebuild what changed
python3 scripts/generate_medals.py --serve            # preview at http://localhost:8642, rebuilding on change
python3 scripts/generate_medals.py --try a.glb b.glb c.glb --tier gold --out sheet.png   # compare candidates
python3 scripts/generate_medals.py --review africa --out sheet.png                       # a built medal's tiers
python3 scripts/generate_medals.py --check            # what CI runs
```

`--try` and `--review` sheets show each coin lit, plus the card coins at 88
and 43 dp. Building needs Blender 4.2+ and
`pip install numpy pillow resvg-py`. `--check` needs only the standard
library, and fails on:

- stale maps;
- files other than the three `.glb`s in a medal folder;
- a file over 25 MB;
- a medal folder not in the catalog;
- a `draft` without models, or a `done` without all three tiers;
- unknown fit settings.

The TestFlight and Play workflows run it before building.

## The shared coin

`src/_frame/frame.svg` (the rim) and `src/_back/art.svg` (the back) are height
drawings: grey is height, white high, black low, and `#404040` is the field.
Elements can be given a tier with ids such as `silver` or `ring@gold`.
Changing either one rebuilds every medal.

## In the apps

Not wired up yet. When it is, it lands on both platforms in one PR (the
two-platform rule), with matching tests:

- **Card coins** (the achievements list and dock): a disc with the
  palette's centre-to-edge gradient, then `<tier>_shade.png` over it in hard
  light. That is the same recipe as the terrain relief
  (`TerrainRelief.swift`, Android `GlobeMaterials.HARD_LIGHT`). Locked medals
  keep the "?".
- **The unlock overlay's 3D coin:** a physically based material using
  albedo from the palette, the normal map, and ORM for roughness, metalness and
  occlusion, with an environment to reflect. The back paints the app icon into
  the inlay. On iOS this replaces `MedalOverlayView`'s emoji textures. On
  Android it needs a **lit** Filament material and its own small scene,
  because the globe's materials are unlit by design (see CLAUDE.md).
- The celebration shows the tier change: the old tier's maps, then the new.
