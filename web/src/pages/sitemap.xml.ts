import type { APIRoute } from "astro";
import { SITE_URL } from "../links.js";
import { dailyLink, GAMES } from "../scripts/daily/strings";

const pages = Object.keys(import.meta.glob("./**/*.astro"))
  .map((file) => file.replace(/^\.\/|\.astro$/g, "").replace(/(^|\/)index$/, ""))
  .filter((page) => page !== "404" && !page.includes("["))
  .map((page) => `/${page}`);

export const GET: APIRoute = () => {
  const urls = [...pages, ...GAMES.map(dailyLink)].map((path) => `  <url><loc>${SITE_URL}${path}</loc></url>`);
  return new Response(`<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
${urls.join("\n")}
</urlset>
`);
};
