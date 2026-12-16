import assert from "node:assert/strict";
import { test } from "node:test";
import sharp from "sharp";
import { SITE_URL } from "../src/links.js";
import { dailyLink, GAMES, S, selectedGame } from "../src/scripts/daily/strings.ts";

const origin = process.env.PREVIEW_ORIGIN ?? "http://127.0.0.1:4321";

async function crawl(path, agent = "Twitterbot") {
  const response = await fetch(new URL(path, origin), { headers: { "user-agent": agent }, redirect: "error" });
  assert.equal(response.status, 200);
  const html = await response.text();
  const tags = new Map();
  for (const [, key, value] of html.matchAll(/<meta (?:property|name)="([^"]+)" content="([^"]*)"/g)) {
    tags.set(key, value);
  }
  return { html, tags };
}

test("each shared result leads to its own illustrated preview before scripts run", async () => {
  const descriptions = new Set();
  for (const game of GAMES) {
    const path = dailyLink(game);
    const { html, tags } = await crawl(path + "&player=PRIVATE&answer=SPOILER");
    assert.doesNotMatch(html, /PRIVATE|SPOILER/);
    assert.ok(html.includes(`<link rel="canonical" href="${SITE_URL + path}">`));
    assert.equal(tags.get("og:url"), SITE_URL + path);
    assert.equal(selectedGame(new URL(tags.get("og:url")).search), game);
    assert.ok(tags.get("og:title").includes(S.name(game)));
    assert.ok(tags.get("og:image:alt").includes(S.name(game)));
    assert.equal(tags.get("og:image"), `${SITE_URL}/preview/${game}.jpg`);
    assert.equal(tags.get("og:image:width"), "1200");
    assert.equal(tags.get("og:image:height"), "630");
    assert.equal(tags.get("twitter:card"), "summary_large_image");
    for (const key of ["title", "description", "image", "image:alt"]) {
      assert.equal(tags.get("twitter:" + key), tags.get("og:" + key));
    }
    descriptions.add(tags.get("og:description"));
    const image = await fetch(new URL(new URL(tags.get("og:image")).pathname, origin));
    assert.equal(image.headers.get("content-type"), "image/jpeg");
    const meta = await sharp(await image.arrayBuffer()).metadata();
    assert.deepEqual([meta.width, meta.height], [1200, 630]);
    assert.equal(meta.exif, undefined);
  }
  assert.equal(descriptions.size, GAMES.length);
});

test("older shares keep the hub and unknown selectors match the game fallback", async () => {
  const hub = await crawl("/daily?source=chat", "WhatsApp");
  assert.equal(hub.tags.get("og:url"), SITE_URL + "/daily");
  assert.equal(hub.tags.get("og:image"), SITE_URL + "/preview.jpg");
  const fallback = await crawl("/daily?game=unknown", "Slackbot");
  assert.equal(fallback.tags.get("og:url"), SITE_URL + dailyLink("shortest_route"));
});
