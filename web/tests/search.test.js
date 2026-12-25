import assert from "node:assert/strict";
import { test } from "node:test";
import { KEY, sitemapUrls, submission } from "../indexnow.js";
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
  const urls = sitemapUrls(await response.text());
  for (const path of ["/", "/daily", "/practice", "/countries-visited-map", ...GAMES.map(dailyLink)]) assert.ok(urls.includes(SITE_URL + path), path);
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
    const description = html.match(/<meta name="description" content="([^"]+)/)[1];
    assert.ok(description.length >= 25 && description.length <= 160, `${url}: Bing wants 25 to 160 characters, not ${description.length}`);
    descriptions.add(description);
    const visible = visibleHeadings(html);
    assert.equal(visible.length, 1, `${url}: ${visible}`);
    headings.add(visible[0]);
  }
  for (const values of [titles, descriptions, headings]) assert.equal(values.size, urls.length);
});

test("the countries visited map lists every place before scripts run", async () => {
  const html = await (await get("/countries-visited-map")).text();
  const places = [...html.matchAll(/<input type="checkbox" value="([A-Z]{2})"/g)].map(([, code]) => code);
  assert.equal(new Set(places).size, 207);
  assert.equal(places.length, 207);
  assert.equal(html.match(/Not in the count/g).length, 12);
  assert.match(await (await get("/")).text(), /href="\/countries-visited-map"/);
});

test("missing pages stay out of search", async () => {
  assert.equal((await get("/daily/chess")).status, 404);
  const page = await get("/nope");
  assert.equal(page.status, 404);
  const html = await page.text();
  assert.match(html, /<meta name="robots" content="noindex">/);
  assert.doesNotMatch(html, /rel="canonical"/);
});

test("the home page describes the free app for search engines", async () => {
  const html = await (await get("/")).text();
  const { "@graph": items } = JSON.parse(html.match(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/)[1]);
  assert.deepEqual(items.map((item) => item["@type"]), ["WebSite", "MobileApplication"]);
  assert.equal(items[1].offers.price, 0);
});

test("the site serves the key that IndexNow checks", async () => {
  const { keyLocation, host, urlList } = submission([`${SITE_URL}/`]);
  assert.equal(host, new URL(SITE_URL).host);
  assert.deepEqual(urlList, [`${SITE_URL}/`]);
  assert.equal((await (await get(new URL(keyLocation).pathname)).text()).trim(), KEY);
});
