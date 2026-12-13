---
name: medal-design
description: >-
  Make, redo or change an achievement medal of the voyage app (bronze, silver
  and gold coins, one 3D model per tier): settle the brief with the user,
  generate three AI candidates in Blender through Blender MCP (Hyper3D Rodin
  or Hunyuan3D), compare them with generate_medals.py --try, let the user pick
  and iterate, add the chosen .glb to shared/data/medals/src, build, review and
  commit. Also for adding a .glb the user made or downloaded themselves. Use
  whenever the user wants to design, generate, pick, redo, tweak or add a
  medal or a medal tier, or asks how medals are made, even if they only name
  an achievement or an animal.
---

# Medal design

A medal is **three 3D models per achievement**, `src/<id>/bronze.glb`,
`silver.glb` and `gold.glb` in `shared/data/medals`. They show the same animal
in the same pose, each tier richer. AI generates them, the user chooses, and
the build does the rest:
- it uses only the model's front;
- it fits it onto the shared coin (rim, edge, back with the logo);
- the metal comes from ColorPalette;
- the model's paint becomes patina.

`docs/MEDALS.md` is the spec: the model rules, placement and fit settings, and
the outputs. Read it first. `shared/data/medals/medals.json` is the catalog:
status (`todo`, `draft`, `done`), a brief and a prompt per tier, and fit
settings.

The user curates and you do everything else. Show results as pictures and ask
for choices one question at a time.

## 0. Where this runs

Generating needs **Blender with the Blender MCP add-on**, which runs on the
user's computer. This session needs its tools (a scene-info, execute-code,
viewport-screenshot and Hyper3D/Hunyuan3D generate tool from the `blender`
MCP server).

**If those tools aren't there:**
- In a cloud session, say generating needs a Claude Code session on their
  computer. You can still build, check and review models they commit.
- Locally, walk them through the setup one step at a time:
  1. Install Blender 4.2 or later.
  2. Install the Blender MCP add-on from github.com/ahujasid/blender-mcp:
     Edit > Preferences > Add-ons > Install from Disk, then `addon.py`.
  3. Press N in the viewport, open the BlenderMCP tab, tick Hyper3D Rodin
     and/or Hunyuan3D, enter their keys, and press Connect. Rodin's trial key
     is rate-limited; their own keys come from hyper3d.ai, fal.ai or Tencent
     Cloud.
  4. Register the server: `claude mcp add blender -- uvx blender-mcp`. This
     needs `uv` and a restart of Claude Code.
  5. Install the build's dependencies: `pip install numpy pillow resvg-py`.

**The bake-off:** for the first medal made this way, generate the same tier
with both Rodin and Hunyuan3D. Compare them in one `--try` sheet, and record
the winner in the catalog's `"generator"` field. Use it from then on unless
the user says otherwise.

## 1. The brief, one question at a time

Read the medal's entry. Then settle, asking one question per message:

1. **The animal's angle**: face-on, profile or three-quarter, by whichever
   reads best as a silhouette.
2. **The personality**: calm, proud, playful or old and weathered.
3. **What makes it *this* achievement**: a setting, objects or motifs.
4. **How each tier gets richer.** Bronze is the animal plainly. Silver adds
   texture and setting. Gold is extravagant: a sky, sun, stars, ornament.

Write the briefs into `medals.json` and the prompt you'll use into
`"prompts"` (per tier).

## 2. Prompts that work

Ask for one coin seen straight on, and keep the lighting even:

> A {metal} commemorative coin, front view, straight on, centred on a plain
> background. High raised relief of {brief}, {personality}. Deep sculpted
> detail, crisp edges, subtle wear and patina in the recesses, a plain raised
> rim. No text, no letters, no numbers, no inscriptions.

Why each part is there:
- **Even lighting:** baked lighting in the AI's paint turns into fake patina.
- **"No text":** AI coins love pseudo-lettering. Reject any candidate that
  has it anyway.
- **"Plain raised rim":** it hides under the shared rim.

To keep the tiers consistent, make **gold first** (the richest), then derive
silver and bronze from the chosen gold, using its image or front render as a
reference with "the same {animal}, same pose, simpler". Image-to-3D from the
same reference keeps the pose better than text alone.

## 3. Three candidates, side by side

1. Generate three candidates in Blender with the chosen generator, from the
   prompt and any reference image.
2. Move them apart along X so they sit side by side in the scene, and take a
   viewport screenshot if it helps.
3. Export each to a scratch file outside the repo with execute-code:
   `bpy.ops.export_scene.gltf(filepath=…, export_format="GLB", use_selection=True)`.
4. Compare them as they'd look on the coin:
   ```bash
   python3 scripts/generate_medals.py --try c1.glb c2.glb c3.glb --tier gold --out /tmp/try.png
   ```
5. Show the user the sheet (numbered left to right) and what it printed for
   each: front found, depth, clamping. Ask which one to keep, or whether to
   regenerate all three with a changed prompt.

## 4. Iterate on the chosen one

Offer one change at a time:
- **Regenerate it** with a refined prompt or reference.
- **Hand work:** the user sculpts on it in Blender (Sculpt mode: Crease,
  Clay Strips, Draw) for imperfections, character and fixes.
- **Fit only:** change `spin`, `scale`, `depth` or `wear` for it (in
  `--fit '{"depth": 0.8}'` while trying, then in the catalog).

Re-run `--try` on the new version next to the previous one, so the user sees
the difference.

## 5. Add it

1. Export the chosen model to a scratch `.glb`.
2. Shrink it into place:
   ```bash
   python3 scripts/generate_medals.py --tidy /tmp/chosen.glb --out shared/data/medals/src/<id>/<tier>.glb
   ```
3. Put any fit settings it needed into `medals.json` under `"fit"`, and set
   `status` to `draft`.
4. Build and look:
   ```bash
   python3 scripts/generate_medals.py --medal <id>
   python3 scripts/generate_medals.py --review <id> --out /tmp/review.png
   ```
   Locally, `--serve` shows the spinning coin at http://localhost:8642.

If the user made or downloaded a `.glb` themselves, skip to here: tidy it into
place, then build and review.

## 6. Review before showing the user

Check every built tier:

- [ ] **Same animal, same pose** in all tiers; each tier visibly richer.
- [ ] **Reads at 43 dp:** the bronze card alone says which animal it is.
- [ ] **The animal leads:** gold's extra detail doesn't drown the head at
      88 dp.
- [ ] **Framed right:** nothing important is cut by the rim. If it is,
      lower `scale`.
- [ ] **Depth:** the build reported no clamping, and the relief looks struck,
      not pillowy or flat. Adjust `depth`.
- [ ] **No text** or pseudo-lettering, flags, logos, real people or copies of
      real coins.
- [ ] **Has character:** some imperfection and personality, not a smooth
      generic coin.

## 7. Finish

1. When the user approves all three tiers, set `status` to `done`.
2. Run `python3 scripts/generate_medals.py --check`. The TestFlight and Play
   workflows run the same check.
3. Commit the `.glb`s, `maps/` and `medals.json` together with a
   conventional message, for example `feat: add the Explorer of Asia medal`.
   Push to the working branch.

Changing `src/_frame/frame.svg` or `src/_back/art.svg` rebuilds every medal.
Say so, and review several medals. Changing the build's maths or constants
needs `GENERATOR_VERSION` bumped.

## 8. In the apps

The models are data, so a new medal needs no app change once the apps read
`shared/data/medals/maps`. Wiring that up (the card coins and the lit 3D coin
in the unlock overlay) is separate work, described in `docs/MEDALS.md` "In
the apps". It follows the two-platform rule: iOS and Android in the same PR,
with matching tests.
