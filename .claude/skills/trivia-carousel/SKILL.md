---
name: trivia-carousel
description: Create, revise or review a voyage "Can you name this country?" Instagram carousel. Five clues get easier over eight slides with detailed 3D toy-like models, and the last slide asks viewers to comment their guess without giving the answer away. Use for a country-guessing carousel, a swipeable trivia post or another post like the 13 months, barefoot gold and goat one. For Reels use trivia-video.
---
Read .agents/product-marketing.md and [the design guide](../../../docs/DESIGN.md). The approved standard is [name this country 1](../../../video/trivia/carousel/name-this-country-1/overview.jpg), with its [slides](../../../video/trivia/carousel/name-this-country-1/episode.js) and [goat](../../../video/trivia/carousel/name-this-country-1/goat.py) beside it. Use new models and clues for each country. Needs Blender 5.3 or later on a Mac, Chrome and Node.

## Workflow

1. **Agree the clues first.** Pick a country not used before. Verify each clue with a primary or authoritative source and keep the links in `sources.md` in the version folder. Show the slide text with each model idea and get a yes before building, unless the user already asked for the finished post.
2. **Start a version** with `python3 scripts/trivia_carousel.py name-this-country-2`. Run it again for a revision: it copies the latest version, art included, and leaves the old one intact. In the new folder run `npm ci`, then fill in `episode.js`.
3. **Prove one hard model**, ideally a character, before building the rest. `node render.mjs <scene>` drafts one scene and `node render.mjs` drafts them all. Look at `review/strip.jpg` and zoom in on faces, joins and edges. Fix, then repeat.
4. **Render** with `node render.mjs --final`, naming only the scenes that changed. Allow about two minutes for all eight and run it in the background.
5. **Export** with `node shoot.mjs`. It writes `slides/` and checks margins, contrast and spoilers, including in the posting text. Look at `review/sheet.jpg`, `review/crops.jpg` and every changed slide at full size. Set each clue's `crop` (centre x, centre y, size) so its recap tile is readable.
6. **Write** `alt-text.txt`, `instagram.txt`, `tiktok.txt` and `youtube.txt` following [posting text](../../../docs/SOCIAL.md#posting-text): a separate caption, first comment and soundtrack for each platform, plus a TikTok and a YouTube title. In each caption ask for the country and the clue that gave it away, then invite a follow. Run every caption and comment through ig-human, then `python3 scripts/trivia_post.py <version folder>` from the repo root and `node shoot.mjs` again.
7. **Hand over** the slides in order, the alt text, and the Instagram, TikTok and YouTube text under separate headings, ready to copy. `node shoot.mjs --reveal` makes the answer Story in `reveal-later/` for a day or two later. Say what was not checked, such as the preview inside Instagram. Never post or publish.

## Slides

| Slide | Content |
| --- | --- |
| 1 | "Can you name this country?" over the Earth, with a big question mark, a small plane and a boat |
| 2–6 | One clue each, hardest first. Title up to about 35 characters, then one or two short lines |
| 7 | "Got it yet?" with a picture and a few words for each clue |
| 8 | "What's your guess?", the comment request and the follow banner |

- Never reveal the answer on slides, in file names, posting text, alt text or location tag. List the country, its people, places and languages in `answer.avoid` so the check can find them. Keep its flag colours and outline out of the art.
- Clues should surprise and still make sense to someone who can't name the country. The fifth should let many people get it.
- Newsreader is for titles only. Schibsted Grotesk is for everything else, including numbers on props.
- Keep the flight path and the plane that crosses slide edges. They invite the swipe. The path is drawn for five clues.

## Models

The look is a glossy, soft, Animal Crossing-like toy set: rounded shapes, real materials, warm light and small props that reward a second look.

- Each scene is a Python file with `scene()` that calls `studio(slide colour, ...)`. Objects are framed automatically below the text. Set `FIT = (top, bottom, left, right)` in pixels to change that, or `None` to use the camera as placed.
- `Sculpt` melts shapes together: `egg`, `limb`, `block` and `slab` add form, `cut=True` carves, and `tint` paints a patch without changing the form. `fur`, `strands`, `island`, `flower`, `lathe`, `tube`, `sheet`, `label` and `leaf_mesh` cover the rest. `world.py` has the plane, clouds, boat and question mark.
- **Keep the cover calm.** `horizon.py` is the standard: the question mark is the one big thing, with a small plane, one boat and two clouds. An earlier cover with a rabbit pilot, balloon, whale and dense forests was rejected as too busy. Never use a clue on the cover.
- `earth.py` builds voyage's Earth from `shared/data`: nearly flat land with snow, deserts, borders and a few trees and peaks. Keep the land low: raised coasts were rejected. Small globes use `props=0`, because trees on their edge look like hair. `FACING` in `horizon.py` is the longitude under the question mark. Keep it over open ocean, so no country looks singled out, and turn it if the answer ends up in clear view.
- Stand each model on a small base such as grass, wood or rock. Two or three supporting props are enough.
- **Animals need their real anatomy.** Give them a proper snout, eyes set on the sides of the head, thin legs with joints and a beard or tail that grows from the body. Use dark glossy eyes with two highlights. Whites, lashes, eyebrows, strong blush and bald rings around the eyes made the first goat look like a doll. See `goat.py`, where `land` places features on the finished surface.
- Colours render lighter than their hex value. Go darker and more saturated, then compare on the slide.
- Check that props don't cover text, float by accident or cut through each other.
