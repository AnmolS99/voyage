---
name: whats-new
description: Create or revise the native Voyage What’s new sheet, release copy and bundled illustration or clip shared by iOS and Android. Use store-listing for store-only release notes.
---

# In-app What’s new

Use the agreed marketing version and shipped baseline from the release plan.
For standalone work check both versions with
`python3 .claude/skills/store-screenshots/scripts/version.py status`.
Read the commits and relevant diffs since the last shipped version. Separate
mobile changes from web-only work. Reuse release decisions already made.

If skipping, keep `shared/data/whats-new/` byte-for-byte intact, including
the version. A patch can carry an older sheet. Never relabel it or copy its
old highlights into the new store changelog.

For create, edit `shared/data/whats-new/release.json` before building.
Use short, positive, specific language in the Voyage voice. Aim for 60–100 words.
Lead with what someone can do, then one or two smaller improvements and brief
fixes. Omit implementation details, decorative emoji and generic praise.

- `version` is the announcement's numeric marketing version, never a build code.
- `features` and `fixes` are ordered arrays. Each item has `body` and optional
  `platforms` (an array containing `ios`, `android` or both, default both).
  Features also need `title`. Secondary icons are `route`, `reveal` or `sparkles`.
  Prefer a shared lead. Only the first feature owns the illustration.
  A fixes-only sheet uses an empty features array and no media.
- Optional `media` has `poster` (PNG, WebP or JPG filename), descriptive `alt`
  and optional `video` (MP4 filename). Use simple filenames in the same folder.
  Create one 16:9 illustration using Voyage art or a clean capture with sample
  data. When motion explains a feature better, capture a short silent H.264
  demonstration with a matching poster for reduced motion. No personal data,
  spoilers, remote URLs or previous unused media. Check both themes.
- For a single-platform change scope individual items. Check both platforms
  still have meaningful content. The announcement version is shared, so never
  advance it for an unchanged platform just to trigger an old sheet.

Run `python3 scripts/check_whats_new.py --new` and both WhatsNew tests.
Preview on a simulator with launch argument `-lastSeenWhatsNewVersion 0.0.0`
on iOS, or reopen in Settings. Verify text fit, dismissal, replay from Settings,
reduced motion and correct platform filtering. Show the copy and media for
review. The release skill handles commit, build and distribution.
