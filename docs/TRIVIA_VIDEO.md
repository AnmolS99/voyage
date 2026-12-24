# voyage Daily Trivia shorts

Both series use **Japan V4 for visuals** and **[Japan V6 sound and timing](../video/trivia/kit/SOUND.md)**. Start with an original 3D story, let the viewer solve a mystery, explain the answer and carry the action back into the opening. Instagram Agent Skill leads editorial work. Use the same standard for Reels, Shorts, TikTok and Snapchat Spotlight unless the user requests a different treatment.

Use [Tuvalu V3](../video/trivia/tuvalu-v3/film.js) for the timing of the stamp and coins in `licenseShot`. For character hands use the shared [hand rig](../video/trivia/kit/hand.js) shipped with both kits. The archived episodes have older, episode-specific hands.

## Hands and props

- Work in the character’s body space, facing +Z. The character’s right hand has side −1 and the left has side +1. In a trivia scene, call `makeHand` once per hand. Each frame pass the same pose to `placeHand` and the returned sculpt function. End the forearm at the returned wrist, with the cuff pointing from elbow to wrist.
- Aim the fingers and palm with `palmFrame(fingers, palm)`. At rest the palm faces the thigh and the thumb points forward. Lead a reach with the elbow and rotate the forearm before contact. Check that the wrist never folds back inside the cuff.
- For a handle, transform the contact point and rotation from the prop into body space. Align the hand’s local X with the shaft. Pass the point, rotation and shaft radius to `cylinderGrip`. Raise `prepare` to 1 as the thumb opens, then raise `grip` from 0 to 1 as the palm lands. Keep the contact attached to the prop until release. Use individual `curl` values in index-to-little order for gestures.
- Review the approach, contact, hold and release from two angles and in the final cut, including any rewind or loop. Check the thumb opposes the fingers, the nails face out, the wrist joins the cuff and the hand neither slides nor passes through the object. Inspect the rendered poses even when the rig tests pass.

Run `npm ci` in `video/trivia/kit` and `node --test video/trivia/*.test.mjs` from the repo root after editing the rig.

## Follow invitation

Use [follow.js](../video/trivia/kit/follow.js) once over moving footage after a reveal or moment of relief. Allow about two seconds while the action continues. Write the second line for the place or fact in this episode. For Japan’s driving story the two lines are “Follow voyage” and “for more stories from the road”. Keep this out of the narration and clear of the opening question, faces, subtitles and loop. Check readability in the phone preview. Skip a separate logo fade when the invitation is visible.

## Start an episode

Ask Claude or Codex to **use `$trivia-video` for yesterday’s question**. For a script or brief only, keep the work to that scope. From the repo root, with Python 3 and PyYAML installed, preview a past puzzle or create a fresh production directory.

```sh
python3 scripts/trivia_video_brief.py 2026-12-20
D="$(python3 scripts/trivia_video_brief.py --init)"
```

Both commands accept a date and default to yesterday locally. The [bank](../shared/data/trivia_questions.yaml) supplies the premise. Check that the puzzle ran and independently verify the backstory. Put URLs, disputed figures and the reason for any qualification in brief.md. Never expose today’s answer. Keep the original puzzle date even when posting later.

`--init` creates the next unused `trivia-videos/YYYY-MM-DD/vN/` with a shot plan, review log, the [3D kit](../video/trivia/kit/), font, wordmark and episode.json. It does not generate art, spend credits, publish or copy old story content. For revisions, preserve prior versions, carry forward the approved assets and port any episode-specific changes. Keep secrets out of scripts and archives.

## What to match

Compare the proof with [Japan V4](../video/history/japan-v4/storyboard.jpg) and the local `history-videos/japan/v4/Voyage-Japan-v4-Samurai.mp4` when available. Match the warm afternoon light, amber distance haze, soft reflections, short depth of field and restrained bloom. Keep irises bright with animated gaze, eyelids and dilation. Check fingers, thumb side and prop contact through each gesture. Use a 55% shutter on the camera and moving cast, clipped at cuts. Review the impact, reaction and rewind at phone size. Keep captions sharp above the grade. Use original characters and sets for each story.

![Japan V4](../video/history/japan-v4/storyboard.jpg)

For trivia pacing, the [Philippines scene](../video/trivia/philippines-v2/film.js) and [mix](../video/trivia/philippines-v2/mix.py) illustrate the clue and reveal.

| Philippines V2 | Transfer to the next story |
| --- | --- |
| 0–4 s | Give the lead a distinct silhouette. Shift focus from an object to the eyes. Lead with the gaze, follow with the torso, then let accessories settle. Check fingers against props. |
| 4–12 s | Follow the gesture to a clue. Fly past foreground detail into a geographic wide shot. Sample fast motion before drawing captions. |
| 12–22 s | Allow a quiet guess beat. Time the map highlight to the spoken answer. Animate a physical explanation. |
| 22–28 s | Return to the character. Let a lit object change the face lighting and use it to connect shots. |
| 28–32 s | Continue the camera path through the loop with an uninterrupted sentence. |

Change the setting, gestures, camera path, timing and reveal to fit the fact. A capital needs a city-level location. A story about a process may be better served by moving objects than a character. Use a Journey scene only when it supports the story and verify [its location](../shared/data/journey/places.json).

## Instagram editorial review

1. Read [voyage’s voice](../.agents/product-marketing.md), ig-reel and ig-human. Write three distinct hooks, one per line in hooks.txt. Choose the most accurate, visual, speakable one. Write script.txt and read the final line directly into the opening. Aim for about 30–35 seconds as a starting point.
2. Run the first command below before recording. Read the hook, pacing and voice reports. Record the selected line, rejected alternatives and any exceptions in brief.md. Hookscore returns 1 when no candidate reaches 70. V6 used a lower-scoring hook to qualify the navy estimate and complete the loop. Fix tool errors and review weak drafts. Scores cannot predict reach.
3. Use a conversational continuous voice take. Aoede is the series reference. Check place names, breaths and emphasis. Follow [Japan V6 sound and timing](../video/trivia/kit/SOUND.md). Lock the edit to the recorded phrases before final animation. Preserve a clean take. For paid work check current availability, pricing, authorisation and upload scope. Record settings, attempts, reported usage and cost. Stop duplicate retries on billing failures.
4. Before handoff read ig-caption and ig-human. Fill in instagram.txt, tiktok.txt, youtube.txt and snapchat.txt following [posting text](SOCIAL.md#posting-text), with one invitation and relevant tags in each caption. Use ig-story for a companion poll. Run the full check with the actual target and topic keywords. Verify the bio destination, spoiler-free cover and caption preview.

```sh
python3 scripts/trivia_video_review.py "$D" --script-only --target 32
python3 scripts/trivia_video_review.py "$D" --target 32 --keywords geography,landlocked > "$D/instagram-review.txt"
cat "$D/instagram-review.txt"
```

## Build a proof before rendering the short

Block the complete story against the read first. Then render the hardest two to four seconds at final quality, usually the closest reaction or most complicated physical interaction. Review that motion at phone size and at reduced speed next to Japan V4. Pick a frame from each planned shot. Record concrete defects and rerender the affected range before scaling up. The agent performs this review without a routine approval pause.

| Review | Pass when |
| --- | --- |
| Performance | Gaze leads the turn. Lids travel across the eyes. Brows, jaw, cheeks and lips support the same emotion. Hands grip props through the movement. Weight shifts, anticipation and settling are visible. Narration can stay off camera. |
| World | Foreground, middle distance and background have distinct depth. Materials, contact shadows, reflections and atmospheric light agree. Motion of ground, wake and scenery agrees with travel direction. Details help identify this place. |
| Camera | A close-up, change of scale or focus shift reveals a clue. Check the frames before and after cuts for jumps, intersections, obstructed faces, sudden focus changes and reversed motion. |
| Geography | Check map projection, boundaries, clue placement and dates against the brief. Differentiate current geography from historical claims. |
| Readability | Short spoken phrases in outlined Schibsted Grotesk, selective gold emphasis and a consistent lower caption area clear of faces and platform controls. Use Newsreader for separate editorial prompts and place names per [design guidance](DESIGN.md). |
| Branding | Use one quick, story-specific follow invitation over a quiet beat. Keep the puzzle date, URL and play invitation in the posting copy. |

## Avoid duplicate text

Assign one visible source to each fact in the shot plan. Compare the spoken cue with titles, map labels, props and the promo. When a graphic carries the words clearly, use an explicit silent caption cue such as `[21.7, null]` and resume at the next new thought. Merely deleting a cue leaves the preceding subtitle on screen. Keep the narration intact. If the graphic alone loses meaning when muted, adjust its timing or write a complementary subtitle.

In Bolivia V6, “Then came” leads into the title and large 1879. Those replace the lower subtitles until “Today,”. The Peru and Pacific labels appear after their spoken names leave the caption area.

Use the kit’s `text()` helper for visible copy. The [render check](../video/trivia/kit/text-review.mjs) compares simultaneous text calls on each rendered frame, including fades. A repeated number or a complete line contained in another line stops the render and reports the frame and both strings. Adjust the cue or label timing and rerender the affected range. This check cannot see baked-in artwork, 3D lettering or equivalent wording. Inspect those manually with sound off at each overlay’s entrance, hold and exit. Include the corrected history frame in any updated reference board.

## Choose a Reel cover

Use the [approved Bolivia V6 close-up](../video/trivia/bolivia-v6/Cover.jpg) as the default for voyage Reels. Frame 48 (1.60 s) catches the sailor's eyes wide and mouth open, with the wheel still visible below the question. Match that composition with the new episode’s character, setting and clue.

- **Reaction** — Fill most of the width with a single surprised face. Keep both eyes sharp in the upper middle, with raised brows and a readable mouth. Use warm cinematic light, a quieter background and one recognizable prop. For a genuinely character-free story, frame the surprising detail equally tightly.
- **Hook** — Write a short white setup and a gold question (`#ffda38`) just below the face. Use bold outlined Schibsted Grotesk and the kit’s `text()` helper. In the cover branch replace subtitles and promo. Keep the answer, flags and revealing labels out. Check that both lines and the expression survive the centered square crop.
- **Selection** — Plan three pre-reveal close-ups around the peak reaction. Vary timing, gaze or framing. If the film lacks a clean close-up, stage one in the cover branch without changing playback. Use the episode’s own scene and lighting.

After setting `frames` and installing the kit dependencies, run this in the episode directory. Replace the Bolivia examples with zero-based frame numbers from the shot plan. Candidate mode works before setting `coverFrame` and leaves Cover.jpg and the movie alone.

```sh
sh production.sh 43 53
node render.mjs --covers 43 48 53
```

Open `review/covers.html`. Compare each candidate against the reference row in new episodes. Check the full portrait, centered 3:4 and square crops at 180 px wide. Pick the shot whose subject and question read in one glance across all three. Reject awkward blinks, distracting backgrounds, clipped words, duplicate text and spoilers. Click through to check sharpness. If none pass, adjust the shot or wording and compare again.

Record the winning frame, hook and reason in brief.md. Set `coverFrame` in episode.json and run `node render.mjs --cover-only` to write the 1080 × 1920 Cover.jpg without encoding video. Full renders also regenerate it. Recheck the final JPEG after timing or artwork changes. Deliver it beside the MP4 and note a usable in-video timestamp if the uploader only accepts a frame.

## Build and check the master

From the episode directory use Node 22+, Chrome, Python 3.12 and the pinned npm lockfile. Set CHROME if the executable differs from the macOS default. Use the project’s existing Python environment or install NumPy, SciPy, SoundFile and imageio-ffmpeg in an isolated one.

- Write film.js and mix.py for this story. [stage.js](../video/history/kit/stage.js) provides the camera, lighting, geometry, deformable strips, depth pass, typography and promo. Import the helpers you use. The reference shows how to rig a character, light moving water, raise a map and time a globe reveal. Copy suitable components and adapt their dependencies. Never ship reference-specific coordinates, dates, effects or dialogue by accident.
- Set episode.json frames to the intended total and coverFrame to a spoiler-free zero-based index. Keep the generated date. Use a multiple of 16 frames when practical so the stereo mix aligns with AAC blocks. Each frame spans 1,600 audio samples per channel. Use the shared duration for the scene, music and export.
- Implement deterministic `window.draw(seconds, cover)` returning a 1080 × 1920 JPEG data URL. Evaluate the exact end time as the start state. Keep the last encoded frame one step earlier. Drive motion with scene time and seeded randomness. Mix to sound.wav at 48 kHz stereo with speech clear above effects.

```sh
cd "$D"
npm ci --ignore-scripts
sh production.sh 30 89
node present.mjs $(seq 30 89)
node render.mjs --check-loop
sh export.sh voyage-COUNTRY-vN.mp4
```

Use the [shared bridge](../video/history/kit/transfer.js) to transfer the Three.js rig to Cycles. Register `bridge(scene, shot, cuts)`, mark moving scene roots with `userData.layer = "cast"` and set focus through `expose`. Keep static meshes separate. The optional shops layer switches as a unit. The bridge transfers vertex colours, material classes and eye parameters. Check custom shaders, labels and lights in Cycles. Add support for them before relying on them in a shot.

Run Blender 5.3 with Metal. Choose valid indices for the two-second proof. Inspect the PNGs at 1080 × 1920. Implement `window.composite(url, seconds)` for the final captions and grade. The batch renderer resumes existing PNGs. Use a new version after a shot or caption change. Use render.mjs for blocking and the loop check. For final covers, return a JPEG from `window.composite(url, seconds, "cover")`. The cover commands use existing Cycles plates automatically. The export checks text, the sound mix and the encoded master.

For an existing video, run it separately with the intended frame count.

```sh
python3 check.py voyage-COUNTRY-vN.mp4 --frames 960 --out review
```

The checker verifies fast start, H.264 yuv420p, dimensions, frame rate, stereo AAC, complete decode and exact frame and sample counts. It creates review/storyboard.jpg and review/loop.mp4. These are inspection aids. A matching boundary alone cannot certify fluid motion or a good story.

## Release review

Listen to the music alone for abrupt stops, then check speech clarity, effect sync and the audible loop. Watch the full encoded cut with sound and muted at phone size. Inspect the join preview, answer timing, platform margins and the first and last frames. Record failures and fixes in brief.md. Correct defects and repeat the affected checks. If anything remains unverified, label it in the handoff.

Deliver the MP4, cover, instagram.txt, tiktok.txt, youtube.txt, snapchat.txt and editable source ZIP with scripts, lockfile, brief, citations, permissions, credits, takes, assets and reproduction instructions. Test extraction and a sample render in a fresh directory. Exclude secrets, caches, dependencies and frames. Keep the episode folder and archive locally. They are ignored by Git. The project carries the implementation and storyboard. Full playback and an exact rerender require the local master or archived inputs. To rehearse Philippines V2 or Tuvalu V3, copy the contents of the kit and the matching example into a scratch directory and restore read.wav, font.ttf, world.jpg and voyage-wordmark.png from that episode’s source archive. Run the commands above there.

Publish only on explicit request. Use [voyage-growth](../.claude/skills/voyage-growth/SKILL.md) at 24 hours and seven days with available Insights. Record one observation and change one thing in the next episode.

## Clean up each episode

**After each export** the current kit removes only the numbered Cycles and composited PNGs it rendered after the encoded master and review previews pass validation. A failed export leaves frames for diagnosis. Use `KEEP_FRAMES=1 sh export.sh voyage-COUNTRY-vN.mp4` when further work requires individual frames. Standalone proof renders and older local copies of the kit retain their frames. Use the current kit for new versions.

**During review** keep drafts and comparisons available. When the user identifies a published version, create an empty `PUBLISHED` file in that version directory. Use `KEEP` for any earlier cut the user wants preserved. Protect known published or requested cuts even if the marker is missing. A version number alone never indicates approval.

**After approval** run cleanup from the repo root. Identify the exact approved master and list only confirmed superseded, unpublished versions of that episode. Omit `--superseded` to clear just the approved version’s review clips. Skip uncertain versions and anything still needed for review. For example, after Tuvalu V3 approval, with V1 and V2 retired:

```sh
master=trivia-videos/2026-12-14/v3/Voyage-Tuvalu-v3.mp4
python3 scripts/trivia_video_cleanup.py "$master" --superseded v1 v2
# Inspect the list before applying the same selection.
python3 scripts/trivia_video_cleanup.py "$master" --superseded v1 v2 --apply
```

The script checks each source ZIP for integrity and the core 3D project files. Apply also decodes the retained master and checks its timing against episode.json before deleting anything. Legacy or incomplete archives require separate review. Cleanup targets standard comparison clips, loop previews, Changes.mp4 and the named superseded masters. Keep all archives, covers, captions, source media and shared dependencies. Leave unrecognized files alone. Record the retained master, protected versions, files removed and size in the local brief. Rerun the preview to verify the result.
