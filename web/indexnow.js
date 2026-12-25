// Tells Bing and the other IndexNow search engines (https://www.indexnow.org) that the
// live site changed. .github/workflows/indexnow.yml runs it after a production deploy.
// Google doesn't take part: it reads /sitemap.xml.
import { pathToFileURL } from "node:url";
import { SITE_URL } from "./src/links.js";

/** Public by design: /<key>.txt (in public/) proves that whoever sends it runs the site. */
export const KEY = "2bf17740f48e59ccaca28703b2b12f76";

export const sitemapUrls = (xml) => [...xml.matchAll(/<loc>([^<]+)<\/loc>/g)].map(([, url]) => url);

export const submission = (urlList) => ({ host: new URL(SITE_URL).host, key: KEY, keyLocation: `${SITE_URL}/${KEY}.txt`, urlList });

async function notify() {
  const sitemap = await fetch(`${SITE_URL}/sitemap.xml`);
  if (!sitemap.ok) throw new Error(`sitemap.xml: ${sitemap.status}`);
  const urls = sitemapUrls(await sitemap.text());
  if (!urls.length) throw new Error("sitemap.xml lists no pages");
  const res = await fetch("https://api.indexnow.org/indexnow", {
    method: "POST",
    headers: { "Content-Type": "application/json; charset=utf-8" },
    body: JSON.stringify(submission(urls)),
  });
  // 200 is accepted, 202 is accepted while the key is being checked.
  if (!res.ok) throw new Error(`IndexNow: ${res.status} ${await res.text()}`);
  console.log(`IndexNow took ${urls.length} pages (${res.status})`);
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? "").href) await notify();
