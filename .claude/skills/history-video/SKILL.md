---
name: history-video
description: Create, revise or review a voyage history video, a 45 to 70 second animated 3D short that tells one true story about a country, border or place with real dates and numbers. Use whenever the user wants a history video, a history Reel or Short, or an animated story such as how the US bought Alaska, even if they only bring a rough script. For a past Daily Trivia question use trivia-video.
---
Read [the history guide](../../../docs/HISTORY_VIDEO.md) and `.agents/product-marketing.md`. The look, tools and quality bar come from [the trivia guide](../../../docs/TRIVIA_VIDEO.md). Use the [Japan V4 reference](../../../video/history/japan-v4/storyboard.jpg) and shared Cycles pipeline. Apply the requested scope and keep to it.

1. **Script first.** Refine the user's draft with them before building anything. Check every date, number and quote against primary sources, and say plainly what you changed and why. Read ig-reel and ig-human and run both checks. Stop until the user locks the script.
2. **Set up.** `python3 scripts/history_video_brief.py alaska --title "How America bought Alaska" --init` creates the next version with the shared 3D kit and the [character kit](../../../video/history/kit/). Put the locked script, sources and shot plan in the episode.
3. **Prove the hardest scene.** Build the scene with the most acting, usually where two characters meet. Render it at final quality, fix the defects and show the user before building the rest.
4. **Record.** Ask before the first paid voice take. Apply [Japan V6 sound and timing](../../../video/trivia/kit/SOUND.md). Time shots, captions and effects to the actual read. Check musical transitions solo and the encoded loop with sound.
5. **Build, check and hand over** as in the trivia guide: duplicate text, cover with its year seal, wordmark, loop, encoded master, source archive, and [posting text](../../../docs/SOCIAL.md#posting-text) in `instagram.txt`, `tiktok.txt`, `youtube.txt` and `snapchat.txt`. Show each platform's text under its own heading, ready to copy. Never publish without an explicit request.
