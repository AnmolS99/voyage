# Medals

Each achievement has its own medal: an animal's head in raised relief, struck
in bronze, silver or gold. A medal is drawn once, as heights, and the build
turns that into everything the apps need. This page is the spec. The
`medal-design` skill (`.claude/skills/medal-design/SKILL.md`) is the process
for designing one.

```
shared/data/medals/
  medals.json          the catalog: one entry per achievement, with its animal,
                       status and per-tier brief
  src/_frame/frame.svg the rim, beads, reeding, star and laurel every medal shares
  src/_back/art.svg    the shared back (the app icon goes in its inlay)
  src/<id>/art.svg     a medal drawn as vectors, all tiers in one file, or
  src/<id>/{bronze,silver,gold}.png   one 16-bit height render per tier (Blender)
  maps/<id>/…          generated: never edit by hand
scripts/generate_medals.py   the build, --check and the preview server
scripts/medal_blender.py     the Blender template scene and tier renderer
scripts/medal_preview/       the preview page
```

## The face

Every source draws the same 400 × 400 square, centre (200, 200) in an SVG, or
the origin in Blender, with +Y up the coin.

| radius | what |
| --- | --- |
| 0–150 | **the field**: the medal's own art, and only here |
| 150–200 | the frame, from `_frame/frame.svg` (the build crops art outside r 150) |
| 0–84 | on the back only, the inlay the apps paint the app icon into |

Keep the subject inside about r 140, so a ring of polished field shows
before the frame. Backgrounds (skies, horizons) may run to r 150.

## Heights

Grey is height: white is the highest relief, black the deepest cut. The flat
field is **0.25** (`#404040`). An SVG's transparent parts are field.

In Blender the scene is in the same units, and heights come straight from
world Z: the field is z = 0, white is z = +4.39 and black is z = −1.46.
Those spans make the slopes in Blender's viewport the slopes the apps show,
with no exaggeration. Anything beyond them is clamped flat.

- Relief reads by its slopes, not its absolute height. A gentle dome with a
  crisp edge reads better than a tall flat plateau.
- Detail finer than about 1 unit (2 px of the 1024 map) disappears. On a card
  coin (88 dp) only shapes of 6 units or more survive, and at 43 dp, 12.
- Cut detail (grooves, engraving) goes down to about 0.15 below its surface,
  not to black.

## Tiers

Bronze, silver and gold are one design that gains detail; **each tier is
the one below plus more**, never a different picture.

An element's tier comes from its own name, or else from its nearest
ancestor's:

- In an SVG, that name is the `id` of the element or of an enclosing `<g>`.
- In Blender, it is the object's name, then its parent object's, then its
  collection's.

A name gives a tier when it is a tier name (`silver`), or when it ends in one
after `@` or `__` (`acacias@silver`, `head__gold`). Untagged parts are bronze.

A tier shows everything up to itself. Within a *family* (`head`,
`head@silver`, `head@gold`) it shows only the highest member it reaches, so a
richer version of a part replaces the plain one instead of stacking on it.
Blender's `.001` suffixes are ignored.

The shared frame follows the same rules:

- **bronze**: the rim and the field-edge groove.
- **silver**: adds a bead ring.
- **gold**: adds reeding, finer beads, a crown star and a laurel.

## Sources

Use one of two sources for a medal. If both are present, `art.svg` wins.

- **Blender (recommended for unique, sculpted heads).** Run
  `blender --background --python scripts/medal_blender.py -- setup --medal <id> --blend ~/medals/<id>.blend`.
  Then sculpt on the `field` object (it has Multires) or add objects to the
  `bronze`, `silver` and `gold` collections. Then run
  `blender ~/medals/<id>.blend --background --python scripts/medal_blender.py -- render --medal <id>`,
  which writes `src/<id>/{bronze,silver,gold}.png` (2048 px, 16-bit grey,
  linear).
  Keep the `.blend` out of git (`*.blend` is ignored) and back it up
  yourself. The PNGs are the committed source.
- **SVG (Figma, Inkscape, Illustrator or by hand).** Fill with greys for
  heights. Use blur filters for soft domes (see `src/africa/art.svg`), and
  tier ids on groups. resvg renders it, so filters and gradients work. Text
  and external images don't belong here.

## Outputs

`python3 scripts/generate_medals.py` rebuilds every medal whose sources
changed (`--medal <id>` forces one, `--all` everything). For each tier it
writes:

| file | what | used by |
| --- | --- | --- |
| `<tier>_normal.webp` | 1024 px tangent-space normals (lossless) | the lit 3D coin |
| `<tier>_orm.png` | 1024 px R occlusion, G roughness, B metalness (glTF ORM) | the lit 3D coin |
| `<tier>_shade.png` | 320 px grey, 128 on the flat field | flat card coins |
| `manifest.json` | the hash of the sources and generator | `--check` |

The finish is the same on every medal:

- The field and rim are mirror-polished (roughness 0.20).
- The relief is frosted (0.42), like a proof coin.
- Occlusion darkens hollows.
- The back's inlay is non-metal.

The metal colour is **not** in the maps: it comes from
`ColorPalette` (`medalBronze…`, `medalSilver…`, `medalGold…`) so the medals
follow the palette.

Each medal is about 2 MB. A change to the build's constants or maths must
bump `GENERATOR_VERSION`.

`--check` (standard library only) fails when any medal's maps are stale, a
source folder isn't in the catalog, or a catalog entry past `todo` has no
sources. The TestFlight and Play workflows run it before building.

## Preview

Run `python3 scripts/generate_medals.py --serve` and open
<http://localhost:8642>. The page shows:

- the lit coin, which you can drag to spin and flip to the back;
- the tier switch;
- the card coins at 88 and 43 dp;
- each medal's brief.

It rebuilds and reloads on every save. Dropping an `art.svg` or tier PNGs on
the coin previews them without saving. That path is built in the page with
the same constants, so the page is marked "keep in step" with the script.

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
  because the globe's materials are unlit by design (see CLAUDE.md). Load
  only the tier being shown.
- The celebration shows the tier change: the old tier's maps, then the new.
