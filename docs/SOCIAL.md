# voyage social production

Claude reads .claude/skills and Codex reads the same directory through .agents/skills. Both use [.agents/product-marketing.md](../.agents/product-marketing.md). The skills are project-local. No hosted MCP, Instagram token, posting connection or analytics SDK is required.

## Working rhythm

- Instagram Agent Skill leads Reels. Run the [script and release checks](TRIVIA_VIDEO.md#instagram-editorial-review) before generation and handoff respectively.
- Use `$trivia-video for 2026-12-20` for an episode or request only hooks, a script or a posting kit. See [production guide](TRIVIA_VIDEO.md), [Japan V4 visual standard](../video/history/japan-v4/storyboard.jpg) and [Japan V6 sound and timing](../video/trivia/kit/SOUND.md).
- Use `$trivia-carousel` for a “Can you name this country?” carousel. The [first one](../video/trivia/carousel/name-this-country-1/overview.jpg) sets the standard.
- Use `$voyage-growth to review this week’s Instagram Insights and store reports` with available aggregate data. Compare the same snapshot ages. No automated schedule is enabled.
- For an app listing, consult aso and follow the project's store-listing workflow. Use customer-research for audience evidence, social for channel adaptations, cro for the landing page, and analytics for metric definitions. Test search demand with seo-audit before programmatic-seo.
- Keep credentials, creator profiles, reviews and screenshots private. Use the project brief for voyage's voice. Treat third-party tool scores as editing prompts. Do not infer account permissions, pricing approvals, hooks that guarantee reach or permission to publish from installed instructions.

## Skill sources

Git carries the voyage skills and four Instagram skills used in production (ig-reel, ig-human, ig-caption and ig-story), with the [Instagram license](skill-licenses/instagram-agent-skill.LICENSE). The other installations below are optional and local. The 3D kit runs independently of Remotion and Remocn.

| Repository and pinned revision | Scope |
| --- | --- |
| [Instagram Agent Skill](https://github.com/Jakeschincariol/instagram-agent-skill/tree/d03c56bb598be770c60b201f94237e5d1a4268a6) | 4 included, 9 optional |
| [Marketing Skills](https://github.com/coreyhaines31/marketingskills/tree/90606af73c0848bc7d86e011a2e305c83961e0b3) | product-marketing, social, aso, analytics, cro, customer-research, seo-audit, programmatic-seo |
| [Remotion skills](https://github.com/remotion-dev/skills/tree/5aa7ec5dea3e3f8dcb97345393b05a4f43648e1a) | 14 remotion-* skills including the best-practices router |
| [Remocn](https://github.com/remocn/remocn/tree/7a7e03f67858f1959d5d404eada792ccca212bd1/plugins/remocn/skills/remocn) | remocn component selector |

Keep upstream notices with optional installs. Check [Remotion's own terms](https://www.remotion.dev/license) for the video runtime. On upgrades review upstream changes and external calls before replacing installed files. Keep voyage's orchestration in its own skills.

## Posting text

Every video and carousel ships with `instagram.txt`, `tiktok.txt` and `youtube.txt`, created blank by the starter scripts. Videos also get `snapchat.txt`. Write each one for its platform. Never paste the same caption or comment into two of them. Check them with `python3 scripts/trivia_post.py <version folder>`.

| Section | Instagram | TikTok | YouTube |
| --- | --- | --- | --- |
| Title | None | Required, up to 90 characters, no hashtags. A hook people would search for, without the answer. If the video uploader has no title field, use it as the first line of the caption. | Required, up to 100 characters, no hashtags. The question people would type into search, with the subject in the first 40 characters and no answer. |
| Caption | Hook before the "more" cut, a little context, one invitation, up to five hashtags | Shorter and more casual, with searchable words in the first line, up to five hashtags | Goes in the description. Two or three plain sentences with the names, places and dates people search for, then one invitation and up to five hashtags |
| First comment | Starts the conversation or gives a nudge | A different nudge or question in TikTok's tone | A question worth answering at length, to pin |
| Soundtrack | From the Meta Sound Collection | From TikTok's Commercial Music Library | From the YouTube Audio Library |

- **Soundtrack:** fill in Pick, Backup, Start and Volume. Business accounts need music cleared for commercial use, and a licence on one platform does not cover another. Name a track only after finding it in that platform's library. Otherwise give search words with mood, instruments and tempo, and say that it has not been checked.
- **Reels** already carry a voice and sound mix. Keep the original audio, and add music only if it stays well under the voice. The Pick can be "Original audio, no added track", with a quiet track as the Backup.
- **Carousels** have no sound of their own, so always choose a track. It should suit the mood without hinting at the country.
- **YouTube videos** go up as Shorts from the same master. Upload `Cover.jpg` as the thumbnail where Studio offers it. Otherwise choose the frame closest to the cover. YouTube also asks whether the video is made for kids. The user decides that.
- **Snapchat** gets every video, from the same master, through [profile.snapchat.com](https://profile.snapchat.com). It has its own sections:
  - Caption goes in the Description field: one line and an invitation to guess, up to 160 characters including hashtags.
  - Headline shows over the profile thumbnail: up to 40 characters, no hashtags and no answer. Reuse the cover line, unless the uploaded cover already carries it.
  - Link sticker: drag it to just below the captions, clear of the bottom edge.
  - Tick Spotlight, Public Story and both Public Profile options. Pick the cover frame closest to `Cover.jpg`. Leave paid partnership off for voyage's own posts. There is no first comment or soundtrack to add.
- **YouTube carousels** go up as image posts of up to 10 images. Those have no title field, so start the text with the title.
- Leave the answer out of every section for a post that keeps it secret.
