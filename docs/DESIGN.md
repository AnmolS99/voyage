# voyage design

Claude and Codex use the same [voyage design system](https://claude.ai/artifact/3jrQLK8zhLqB26NEFQUFYm).
The live artifact contains the design reference, components and tokens.
The project rules in [CLAUDE.md](../CLAUDE.md) take precedence for implementation.

## Changing the system together

1. Check the latest artifact and the relevant issue, open PRs and Git changes.
   In the artifact, start with Overview and Colors, or read `project/README.md`
   and `project/tokens.json` when file access is available.
2. Either assistant can propose changes in Git. Keep each change small and
   include the affected token or component, old and new values, and previews
   in both themes where relevant. Coordinate overlapping work on one issue.
3. Use one editor at a time for the live artifact. Identify the editor and scope
   in the shared issue or PR before editing. Re-read the affected section
   immediately before saving. If it changed, reconcile the edits first.
   Never replace the whole artifact from an earlier export.
4. Verify the saved values, update the affected code and this guide, and record
   the handoff in the issue or PR. If access is missing, leave the exact
   artifact change marked pending for the other editor. Git and the artifact
   do not sync automatically.

## Working reference

Keep geography prominent. Keep the original globe icon. Pair it with
the lowercase Fraunces Medium wordmark (weight 500, optical size 36, softness 55,
WONK 1). Use the static outline in `web/src/components/Wordmark.astro` and its
612 × 198 export in `shared/data/voyage-wordmark.png` for native postcards.

![Fraunces wordmark in daylight and night](voyage-wordmark.png)

The live Overview, wordmark type style and Logos assets use Fraunces.
The next cover editor should replace only the embedded `svg.name` in
`components/Cover/preview.html` with the new outline, keeping its
`text-primary` fill and the surrounding artwork.

Use Newsreader Medium for titles, country names and prompts, Schibsted Grotesk
for controls, body and standalone numbers. Write warmly and directly.
Reserve celebration for a newly earned result. Respect reduced motion.

Use the native palettes as implementation references. Keep visited yellow,
wishlist purple and land green for geography. Use the native Daily badge
colours for games. Labels on terracotta are white, in semibold.
Use words or symbols alongside result colours. Check warm daylight and slate
night surfaces, including text contrast and focus.

When changing shared tokens, check both native ColorPalette files,
`web/src/styles/global.css`, the Daily components and
`.claude/skills/store-screenshots/figma/build_set.js` for affected mirrors.
Reuse fonts and Journey scenes from `shared/data`.

## Daily win feedback

Pending live artifact update for the next editor of Daily results. Add one
850 ms burst of 14 small pieces in the three badge colors around the native
badge or above the web score line. Keep one success haptic where supported.
Skip confetti with reduced motion. Leave losses and reopened results quiet.

## Daily postcard

Pending live artifact update for the next Components editor. The postcard
preview is a stiff, matte card hovering above the page. It leans with the
phone or mouse and dips where it is tapped, but can't be dragged, so swiping
over it scrolls the page. With reduced motion it stays still.
Shared and saved images stay flat.

The card has a light look with the day painting and a dark look with the night
painting. It opens in the look of the current theme, a sun or moon button
switches it, and share and download use the look on show.

The motion and light are one model with three ports (`PostcardMotion`,
`postcard-motion.ts`). To retune it, edit the website's port, run
`node scripts/generate_postcard_fixture.js` and copy the values to the apps.

## Visits

The dock asks for a visit under the card's buttons, with a tinted + quieter than
the solid buttons. Dates are picked on one dial: the lens marks the date, and
Year, Month and Day zoom it for From and To alike. The form saves with an orange ✓ at the top right and closes with a ✕ at
the top left, also on the iOS sheet, where a ✕ is otherwise on the right.
In Explore each visit is a poster: every photo in one collage, with a Schibsted
Grotesk year and a Newsreader title, both small enough to leave the cover in
view. The poster grows into the full-screen visit, where the year shrinks into
the top left corner, and its cover tints the page around it. A visit without
photos shows the same terracotta globe for every country.
Before the first visit there is only a dotted box saying "Add visit".
Glass is for iOS only; Android uses solid surfaces.

## Globe rendering

Use the iOS globe as the visual reference across Home, challenges, games,
web embeds and previews. Reuse the Earth and relief assets in
`shared/data/textures`. Apply the camera-relative upper-right sun and ambient
fill from `GlobeScene.swift` before terrain relief. Rotation should move the
geography through the light. Keep outlines, markers and the visited/wishlist
gradient independent of the sun.

Android and WebGL share `shared/shaders/globe.glsl`. Canvas games and previews
approximate the same falloff with `web/src/scripts/globe-light.ts`. Preserve
game rules that hide geography or rely on exact answer colors. Compare the
same region at home zoom and up close, including the lower-left shadow, in
both themes whenever changing globe rendering or texture assets.

## What’s new

Pending live artifact handoff for the next Components editor. Add the native
What’s new sheet and the Settings row above Version. Use the shared release
in `shared/data/whats-new/` for a preview in both themes. The sheet has a
Newsreader title, Schibsted version, optional wide illustration or silent clip,
short feature rows and a quieter fixes section. Keep platform dismissal
conventions. No new tokens. See the `release` and `whats-new` skills.
