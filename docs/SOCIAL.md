# Voyage social production

Claude reads .claude/skills and Codex reads the same directory through .agents/skills. Both use [.agents/product-marketing.md](../.agents/product-marketing.md). The skills are project-local. No hosted MCP, Instagram token, posting connection or analytics SDK is required.

## Working rhythm

- Instagram Agent Skill leads Reels. Run the [script and release checks](TRIVIA_VIDEO.md#instagram-editorial-review) before generation and handoff respectively.
- Use `$trivia-video for 2026-12-20` for an episode or request only hooks, a script or a posting kit. See [production guide](TRIVIA_VIDEO.md) and [Philippines V2 visual standard](../video/trivia/philippines-v2/storyboard.jpg).
- Use `$trivia-carousel` for a “Can you name this country?” carousel. The [first one](../video/trivia/carousel/name-this-country-1/overview.jpg) sets the standard.
- Use `$voyage-growth to review this week’s Instagram Insights and store reports` with available aggregate data. Compare the same snapshot ages. No automated schedule is enabled.
- For an app listing, consult aso and follow the project's store-listing workflow. Use customer-research for audience evidence, social for channel adaptations, cro for the landing page, and analytics for metric definitions. Test search demand with seo-audit before programmatic-seo.
- Keep credentials, creator profiles, reviews and screenshots private. Use the project brief for Voyage's voice. Treat third-party tool scores as editing prompts. Do not infer account permissions, pricing approvals, hooks that guarantee reach or permission to publish from installed instructions.

## Skill sources

Git carries the Voyage skills and four Instagram skills used in production (ig-reel, ig-human, ig-caption and ig-story), with the [Instagram license](skill-licenses/instagram-agent-skill.LICENSE). The other installations below are optional and local. The 3D kit runs independently of Remotion and Remocn.

| Repository and pinned revision | Scope |
| --- | --- |
| [Instagram Agent Skill](https://github.com/Jakeschincariol/instagram-agent-skill/tree/d03c56bb598be770c60b201f94237e5d1a4268a6) | 4 included, 9 optional |
| [Marketing Skills](https://github.com/coreyhaines31/marketingskills/tree/90606af73c0848bc7d86e011a2e305c83961e0b3) | product-marketing, social, aso, analytics, cro, customer-research, seo-audit, programmatic-seo |
| [Remotion skills](https://github.com/remotion-dev/skills/tree/5aa7ec5dea3e3f8dcb97345393b05a4f43648e1a) | 14 remotion-* skills including the best-practices router |
| [Remocn](https://github.com/remocn/remocn/tree/7a7e03f67858f1959d5d404eada792ccca212bd1/plugins/remocn/skills/remocn) | remocn component selector |

Keep upstream notices with optional installs. Check [Remotion's own terms](https://www.remotion.dev/license) for the video runtime. On upgrades review upstream changes and external calls before replacing installed files. Keep Voyage's orchestration in its own skills.
