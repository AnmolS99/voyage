# voyage history videos

Use [Japan V4](../video/history/japan-v4/storyboard.jpg) for visuals and [Japan V6 sound and timing](../video/trivia/kit/SOUND.md) for both series.

One true story, told in 45 to 70 seconds by small 3D characters. Rendering, voice, captions, covers, checks and posting follow [the trivia guide](TRIVIA_VIDEO.md). This page covers only what is different.

## Script

A trivia Reel is held together by a question. A history video needs a reason to stay every few seconds.

- **Hook:** open on the most surprising true number or act, in eight words or fewer. No "Did you know".
- **Question:** within ten seconds, ask what the hook makes people wonder. The story answers it.
- **Scene:** tell one moment as it happened, with a time, a place, people and a line of dialogue. This is the part people retell.
- **Payoff:** end on a second number that changes how the first one feels.
- **Follow invitation:** Use the [shared treatment](TRIVIA_VIDEO.md#follow-invitation) on a quiet beat after a reveal. Tie the line to the story and keep the narration moving.
- **Loop:** the last line runs into the hook.

Say each date once and only if the story needs it. Move background steps to the caption.

## Facts

Keep a table in brief.md with each claim, its source and any doubt. Use primary sources such as archives, treaties and government data, and check the arithmetic behind every comparison.

- Say "about" for converted prices and name the year in the brief.
- Quote only words that someone recorded. Note who recorded them.
- Check popular versions of the story. If historians dispute one, drop it or word the line so it stays true.
- Say in the brief which costumes, rooms and faces are invented.
- Draw maps with the borders of that year.

## Characters

[figure.js](../video/history/kit/figure.js) builds a character from a few options: skin, eyes, hair, nose, brows and coat. Give each real person a silhouette you can name with the sound off, based on photographs. Keep caricature friendly.

`pose()` takes the whole performance for one moment, including gaze, head, body, face and hands. Gaze moves first, the head follows and the body last. Characters speak with `talk` only on quoted lines, since the narrator is off camera.

Use `rightHand` and `leftHand` in `pose()` for the character’s own hands. Legacy `left` and `right` mean screen sides. Both kits share [hand placement and contact checks](TRIVIA_VIDEO.md#hands-and-props). Check the grip from both sides before rendering a scene.

[acting.js](../video/history/kit/acting.js) moves a hand between poses with `toward`, closes a fist round a shaft in the world with `fistOn` and puts a prop in a fist with `carry`.

[props.js](../video/history/kit/props.js) holds set pieces: skies with clouds or aurora, water, snow, mountains, flags, coins, clock dials, labels and piles. Use `heap` and `crowd` to show an amount at its true scale, with one object per unit.

## Detail

Viewers should find something new in every shot. [detail.js](../video/history/kit/detail.js) has fur (`pelt`), `forest`, mountain `range`, `rocks`, sparkling `snowSkin`, `vapour`, `birds`, `candle`, `motes` and shelf `goods`.

- Fill the foreground, middle and back of each set, and keep something small moving in each.
- Use `vapour` for smoke and steam. Solid balls look like beads.
- Mark every cut in the shutter timeline. Check motion blur on the fastest gesture and the last frame before each cut.
- Shots that run on after the loop point need the same clock as the first frame, or breathing and candles jump.
- Keep props clear of captions, faces and the object the line is about.

Use `sh export.sh OUT` for the Cycles master. If a heavy set stalls the graphics chip, render its frames with `DEVICE=CPU`. `sh sheet.sh OUT COLUMNS WIDTH SECONDS...` tiles chosen moments for review. An episode supplies its own mix.py.

## Cover

Every history cover carries a red wax seal pressed with the year of the story. Trivia covers never do. Draw it last with `yearSeal(1867)` from the kit's stage.js.

- Use the one year the story turns on, and make sure the film says it.
- Keep the seal at its default place, size and colour so the covers read as a series. It sits inside the 3:4 grid crop, away from the icons Instagram puts top right.
- Compose the cover so that no eye, mouth or key object is under it.

## Voice

Follow [Japan V6 sound and timing](../video/trivia/kit/SOUND.md) after the proof. Conform the proof and remaining scenes to the chosen read. Leave space for the decisive sound, then time the reaction to its decay.

Default to the Gemini voice Algieba. Record a few full reads and compare them blind with the last episode. Transcribe each phrase of the chosen take before timing shots. A voice can add or drop a word that changes a number, such as "2,600 dollars" for "2,600 barrels". Write units in full.

## Proof

Before building the full film, render the scene with the most acting and check it against the trivia guide's review table. Show the user the clip. A problem with a face or hand is cheaper to fix here than across a minute of film.
