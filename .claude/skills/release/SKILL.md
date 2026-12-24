---
name: release
description: Plan, prepare, resume or ship a voyage mobile release across iOS and Android. Use for “release 1.17.0”, “ship the next version” or coordinating builds with store listings. For a single build, artwork or listing request use its dedicated skill.
---

# Release voyage

Work from the repository root. Use the sibling skills in this directory for their
respective steps. A request for a plan, preview or preparation ends at that stage.
Never sign, archive or upload locally. Never submit the Apple version for review.

## 1. Establish the release

Read the working tree, branch, open work and
`python3 .claude/skills/store-screenshots/scripts/version.py status`.
Check the previous shipped version per store against available release history.
A version bump or internal build alone does not establish what shipped. Read
`git log --oneline <shipped-ref>..HEAD` and relevant diffs, including visual
changes and platform-specific fixes. Flag an uncertain baseline. Resolve a
version mismatch before changing either app.

Keep a local checklist at `$(git rev-parse --git-path voyage-release-X.Y.Z.md)`
using the actual version. Read it first on resume. Record the baseline, branch,
targets, track, choices, reviewed commit, approvals and run URLs/status as work
progresses. No secrets. Reconcile it with Git, Figma and Actions before continuing.
A checklist is not authorization. Don't repeat approved choices, completed uploads
or a running dispatch. If state is ambiguous, check the remote before retrying.

## 2. Decide once

Summarize visible changes. Bundle unresolved choices into one short interaction
with independent defaults. Respect explicit instructions. If needed, include a
version proposal (minor for features, patch for fixes) and target stores.

- **In-app What’s new** — create for meaningful changes or keep the previous
  announcement untouched. Recommend keeping for maintenance releases.
- **Screenshots** — create a new set when store visuals would be outdated or
  a feature merits a showcase, otherwise keep live screenshots. Re-export an
  earlier set only on request. Keeping needs no Figma access.
- **Store copy** — draft fresh store release notes for each target even when
  skipping the sheet. Recommend changes to promotional text and description
  only when useful. Identify unchanged metadata that the lane will re-send.

Explain before approval that Play sends listing edits for review automatically
while managed publishing is off. Screenshots are app-wide there.

## 3. Prepare and review

1. For a coordinated version change run
   `python3 .claude/skills/store-screenshots/scripts/version.py set X.Y.Z` once.
   That edits both apps. Don't use it to change an unrequested platform.
2. For a new announcement follow `whats-new/SKILL.md` before builds. For keep,
   leave the entire folder untouched. Run `python3 scripts/check_whats_new.py`
   with `--new` only for create. An older announcement is expected on a patch.
3. For new screenshots use `store-screenshots/SKILL.md` with the settled version.
   Review previews and verify complete sets. If Figma is unavailable, continue
   independent work and flag the missing deliverable. Never silently change the choice.
4. Follow `store-listing/SKILL.md` through drafting with the settled choices.
   Use the same release facts, excluding older retained highlights. Show the sheet,
   screenshots, text and changes together. Include branch, version, track and
   targets. Obtain outstanding approvals for the actual changes, commit, push,
   builds and listing. Do not assume publishing permission from a planning choice.
5. Run the relevant native tests and validator. Commit only reviewed release files
   using conventional commits and push the authorized branch. Verify remote HEAD
   with `git ls-remote --heads origin <branch>`. Record its SHA.

## 4. Build and list

For each requested build use `testflight-build/SKILL.md` or
`play-internal-build/SKILL.md`. Verify the branch still points at the reviewed SHA
before each dispatch. Match runs by workflow, branch, SHA, event and time.
Record and report links, then monitor to completion. On failure diagnose the
failed job and preserve successes. Never blindly repeat a dispatch.

Before listing, verify the reviewed SHA still matches the branch and each
selected build. Check the target Play track's newest release is the intended
version and build code. An internal upload says nothing about production.
If uncertain, stop the affected upload. Resume `store-listing` at preconditions,
carrying forward approved choices. Dispatch only the authorized targets.
Use `screenshots=false` for keep. Monitor the listing jobs. If a partial run
fails, retry only the outstanding store after verifying console state.

Report version, builds, links, uploaded and retained items, plus remaining
manual review or creative asset steps. A successful upload is not publication.
