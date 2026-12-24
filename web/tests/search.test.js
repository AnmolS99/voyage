import assert from "node:assert/strict";
import { test } from "node:test";
import { SITE_URL } from "../src/links.js";
import { dailyLink, GAMES } from "../src/scripts/daily/strings.ts";

const origin = process.env.PREVIEW_ORIGIN ?? "http://127.0.0.1:4321";
const get = (path) => fetch(new URL(path, origin), { redirect: "manual" });

const visibleHeadings = (html) =>
  [...html.replace(/<div id="[^"]+" hidden(?:="")?>[\s\S]*?<\/div>\s*(?=<div|<p)/g, "").matchAll(/<h1[^>]*>([\s\S]*?)<\/h1>/g)]
    .map(([, text]) => text.trim());

test("robots.txt allows crawling and points to the sitemap", async () => {
  const robots = await (await get("/robots.txt")).text();
  assert.match(robots, /^Allow: \/$/m);
  assert.ok(robots.includes(`Sitemap: ${SITE_URL}/sitemap.xml`));
});

test("every sitemap address is a distinct canonical page", async () => {
  const response = await get("/sitemap.xml");
  assert.match(response.headers.get("content-type"), /xml/);
  const urls = [...(await response.text()).matchAll(/<loc>([^<]+)<\/loc>/g)].map(([, url]) => url);
  for (const path of ["/", "/daily", "/practice", ...GAMES.map(dailyLink)]) assert.ok(urls.includes(SITE_URL + path), path);
  assert.ok(!urls.includes(`${SITE_URL}/404`));

  const titles = new Set();
  const descriptions = new Set();
  const headings = new Set();
  for (const url of urls) {
    const page = await get(url.slice(SITE_URL.length));
    assert.equal(page.status, 200, url);
    const html = await page.text();
    assert.ok(html.includes(`<link rel="canonical" href="${url}">`), url);
    assert.doesNotMatch(html, /name="robots"/, url);
    titles.add(html.match(/<title>([^<]+)/)[1]);
    descriptions.add(html.match(/<meta name="description" content="([^"]+)/)[1]);
    const visible = visibleHeadings(html);
    assert.equal(visible.length, 1, `${url}: ${visible}`);
    headings.add(visible[0]);
  }
  for (const values of [titles, descriptions, headings]) assert.equal(values.size, urls.length);
});

test("missing pages stay out of search", async () => {
  assert.equal((await get("/daily/chess")).status, 404);
  const page = await get("/nope");
  assert.equal(page.status, 404);
  const html = await page.text();
  assert.match(html, /<meta name="robots" content="noindex">/);
  assert.doesNotMatch(html, /rel="canonical"/);
});
