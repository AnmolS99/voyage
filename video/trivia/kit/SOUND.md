# Japan V6 sound and timing

Use this standard for voyage history and trivia. The local reference is `history-videos/japan/v6/Voyage-Japan-v6.mp4`. Its `timing.py` and `mix.py` show the edit. Choose each episode’s voice, music, effects and pace for its story.

## Cut to the read

1. Keep the clean recording. Check the words against the approved script, especially names, dates, numbers and units. Listen for stray effects in the read. Preserve the speaker’s natural pace and expressive pauses. Trim excess gaps before setting the final timings.
2. Mark phrase starts, breaths, physical contacts, reveals and the loop on one timeline. In the shot plan record the spoken cue, output time, action frame, caption or graphic, effect and music change. Time captions to the words actually heard. Move the camera and reaction around the delivery. Give trivia viewers a real guess beat and keep the answer out of the sound until the reveal.
3. For an existing animation, map the approved source frames to the new beats. Interpolate only within each shot. Keep contacts sharp and check for doubled edges, frozen frames and cut bleed. Recheck the cover frame and the quiet spot for the follow invitation after timing changes.

## Score the scene

- Edit narration, music and effects separately. Let a musical phrase carry across picture cuts. Overlap cues with shaped fades and let the previous note or room tail decay. Check the joins with music soloed. Give a deliberate quiet beat a reason and a clear point of return.
- Lower the bed gently under speech. Keep consonants clear and listen for pumping between words. Give a key sound room by easing the score down ahead of it. Place the transient on the actual contact frame, accounting for silence at the start of the clip. Keep repeated effects softer or vary their placement with the action.
- In Japan V6 the score recedes before the scabbard tap at 9.43 seconds, the replay is softer at 14.00 and the rewind follows “sword fight” at 23.60. The camera rises into the pause around “Neither” at 43.33. Use the same relationship between speech, action and silence with new timings.

## Mix and verify

Use `audio_edit.py` from the episode’s `mix.py`. Work in floating point at 48 kHz. Gemini reads are 24 kHz, so resample them first or they play at double speed. For a stereo music bus use `cue(music, phrase, start, gain, fade_in, fade_out)` with seconds. Overlap the next phrase before the tail ends. For a trimmed impact use `cue(effects, hit, frame / 30, fade_in=0, fade_out=0.06)`. Adjust fades for each sound. Use `duck_music(music, voice)` on equal-length buses. V6’s starting depth is 26% in amplitude. Balance by ear.

Keep the dry take, edited voice, source stems, cue timings and mix code reproducible. Export `sound.wav` in stereo with exactly `at_frame(frames)` samples per channel. The encoder targets −15 LUFS integrated and −1.5 dBTP. Avoid clipping in the mix before encoding.

Listen to the score alone, then the full encoded cut on headphones and at phone volume. Check contacts at reduced speed and captions muted. Play the ending into the opening twice with sound. The sentence, movement and music should all carry through. Record issues and fixes in the brief and repeat affected checks.
