---
name: medal-design
description: >-
  Design, sculpt or change an achievement medal of the voyage app (the
  bronze/silver/gold relief coins with an animal's head, one per achievement):
  agree the brief with the user, make the height art in Blender
  (scripts/medal_blender.py) or as an SVG, build the app maps with
  scripts/generate_medals.py, review them in its --serve preview, then commit.
  Use whenever the user wants to design, draw, sculpt, redo, tweak or add a
  medal, medal art, a medal tier, the medal frame or back, or asks how medals
  are made — even if they only name an achievement or an animal.
---

# Medal design

Every achievement has one medal: an **animal's head in raised relief**, struck
in bronze, then silver, then gold, each tier the one below plus more detail.
`shared/data/medals/medals.json` lists the medals, each with its animal,
status (`todo`, `draft`, `done`) and a brief per tier. `docs/MEDALS.md` is the
spec: the coordinates, the height encoding, the tier naming, the outputs.
Read it before drawing anything. This skill is the loop around it.

The user may sculpt the medal themselves in Blender, or ask you to draw it as an SVG.
Either way you own the plumbing (the setup, renders, builds and checks) and the
review against the rules below.

## 1. Pick the medal

Read `medals.json` and agree which medal it is. If it is a new achievement,
add an entry to `medals.json`. Its `id` is the folder name in
`shared/data/medals/src/`.

## 2. Settle the brief, one question at a time

The user prefers one question per message. Settle, in order:

1. **The head and its angle.** Choose face-on, profile or three-quarter for
   each animal, by whichever angle reads best as a silhouette. An elephant
   reads face-on (ears), a wolf in profile (muzzle).
2. **Bronze: the head alone.** It has to read at 43 dp, so it needs a strong
   silhouette and two or three big planes.
3. **Silver: texture on the head**, plus a simple setting that says *this
   achievement* (a horizon, a plant, a landmark shape).
4. **Gold: the scene completed.** For example a sky, a sun, stars, a
   pattern behind the head. Gold is extravagant, but not busy.

Write the agreed brief back into `medals.json`. Offer references or an AI
concept image if the user wants one to work from. A concept is only a
reference: the medal is redrawn as heights, never traced from someone
else's artwork.

## 3. Make the heights

### Blender (the user sculpts; recommended for unique heads)

```bash
blender --background --python scripts/medal_blender.py -- setup --medal <id> --blend ~/medals/<id>.blend
```

Tell the user how the scene works:

- **Sculpt on `field`**, which has Multires (Sculpt mode, Draw / Clay Strips /
  Crease), or model separate parts in the `bronze`, `silver` and `gold`
  collections.
- **A richer version of a part replaces the plain one** when it is named
  `<part>@silver` or `<part>@gold`, for example `head` and then `head@gold`.
- **Heights:** relief stays between the two "relief top" and "deepest cut"
  markers (z +4.39 and −1.46). Anything inside the "field edge" circle
  counts; everything outside is cropped.
- **Viewport:** Solid shading with a metal MatCap and a light from the top
  left is close to how the apps light it.
- **Saving:** keep the `.blend` outside the repo and back it up.

After each session:

```bash
blender ~/medals/<id>.blend --background --python scripts/medal_blender.py -- render --medal <id>
```

That writes `src/<id>/{bronze,silver,gold}.png`. If an `art.svg` is also
there, it wins: delete it once the PNGs replace it.

### SVG (you draw it, or the user uses Figma, Inkscape or Illustrator)

Copy the structure of `src/africa/art.svg`:

- **Heights** are greys over transparent field.
- **Soft domes** come from the `dome` blur filter.
- **Grooves** are dark strokes at low opacity.
- **Tiers** are groups with ids `silver`, `gold`, `<part>@silver` or
  `<part>@gold`.

Draw anatomy with real structure, as tubes and planes: a nose bridge, brow,
cheek and jaw, not one blob with dots for eyes.

## 4. Build and preview

```bash
python3 scripts/generate_medals.py --serve      # http://localhost:8642
```

The preview server rebuilds on every save. The page shows the lit coin (drag
to spin, flip to the back), the tier switch and the card coins at 88 and
43 dp. Dropping a file on the coin previews it unsaved.

In a cloud session nobody can open localhost. There:

- run `python3 scripts/generate_medals.py --medal <id>`;
- screenshot the page headless with Playwright. Route
  `cdnjs.cloudflare.com` to a local `three@0.128.0` from npm when the CDN is
  blocked, and launch with `--use-angle=swiftshader` for WebGL;
- show the user the gold coin, a tier strip and the card coins.

For a shareable look, publish the screenshots or the coin as an artifact.

## 5. Review before showing the user

Check every build against these. Fix what fails before asking the user.

- [ ] **Tiers strictly add.** Silver is bronze plus more, and gold is silver
      plus more. Nothing changes pose or moves between tiers.
- [ ] **Reads at 43 dp.** The bronze silhouette alone says which animal it
      is.
- [ ] **Gold isn't mush.** At 88 dp, gold's extra detail doesn't blur the
      head into the background. The head stays the highest, brightest thing.
- [ ] **Stays inside the field.** The subject is within r 140 and nothing
      crosses r 150.
- [ ] **Heights in range.** No large areas are clamped flat at white or
      black, and slopes look like a struck coin, not a pillow.
- [ ] **No forbidden content.** No text, numbers, flags, logos or real
      people. Landmarks are generic shapes, and no third-party artwork is
      traced.
- [ ] **Unique.** The medal says its achievement, not just its continent.

## 6. Finish

1. Set the medal's `status` in `medals.json` to `draft` while iterating, and to
   `done` when the user approves it.
2. Run `python3 scripts/generate_medals.py --check`. The TestFlight and Play
   workflows run the same check.
3. Commit the sources and `maps/` together with a conventional message, for
   example `feat: sculpt the Explorer of Asia medal`. Push to the working
   branch.

Changing `_frame/frame.svg` or `_back/art.svg` rebuilds every medal. Say so
and review a few medals, not only the one being worked on. Changing the
build's constants or maths needs `GENERATOR_VERSION` bumped, and the preview
page's in-browser copy kept in step.

## 7. In the apps

The art is data, so a new or changed medal needs no app change once the apps
read `shared/data/medals/maps`. Wiring the apps (card coins with the shade
map, and the lit 3D coin in the unlock overlay) is a separate piece of work.
`docs/MEDALS.md` "In the apps" describes it. It follows the two-platform rule:
iOS and Android in the same PR, with matching tests.
