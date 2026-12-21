import { dailyPreview } from "./lib/daily-preview.ts";
import { GAMES, S, selectedGame } from "./scripts/daily/strings.ts";

const DAY = /^\d{4}-\d{2}-\d{2}$/;
const ONE_DAY = 86_400_000;

/** Whether `day` is someone's today somewhere: within a day of UTC today, as `submit_result` takes it. */
export function isPlayableDay(day, now = Date.now()) {
  if (typeof day !== "string" || !DAY.test(day)) return false;
  const t = Date.parse(`${day}T00:00:00Z`);
  if (Number.isNaN(t) || new Date(t).toISOString().slice(0, 10) !== day) return false;
  const today = Math.floor(now / ONE_DAY) * ONE_DAY;
  return Math.abs(t - today) <= ONE_DAY;
}

const json = (body, status = 200, maxAge = 0) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", "Cache-Control": maxAge ? `public, max-age=${maxAge}` : "no-store" },
  });

async function supabase(env, path) {
  const res = await fetch(`${env.SUPABASE_URL}/rest/v1/${path}`, {
    headers: { apikey: env.SUPABASE_PUBLISHABLE_KEY, Accept: "application/json" },
  });
  if (!res.ok) throw new Error(`Supabase ${res.status}: ${path.split("?")[0]}`);
  return res.json();
}

/** The day's puzzle for each game that has one, and each game's histogram buckets. */
async function puzzles(env, day) {
  const [rows, games] = await Promise.all([
    supabase(env, `daily_puzzles?select=game,payload&date=eq.${day}`),
    supabase(env, "daily_games?select=game,bucket_floors"),
  ]);
  return {
    day,
    puzzles: Object.fromEntries(rows.map((r) => [r.game, r.payload])),
    floors: Object.fromEntries(games.map((g) => [g.game, g.bucket_floors])),
  };
}

/** How the app's players did: the same numbers the apps' result screens show. */
async function stats(env, day, game) {
  const [row] = await supabase(env, `rpc/get_daily_stats?day=${day}&game=${game}`);
  return row ? { players: row.players, solved: row.solved, histogram: row.histogram } : null;
}

export async function api(request, env, ctx) {
  const url = new URL(request.url);
  if (request.method !== "GET") return json({ error: "Method not allowed" }, 405);
  const day = url.searchParams.get("day");
  if (!isPlayableDay(day)) return json({ error: "Only today's puzzles can be played" }, 400);
  const game = url.searchParams.get("game");
  const route = url.pathname === "/api/daily" ? "puzzles" : url.pathname === "/api/daily/stats" ? "stats" : null;
  if (!route) return json({ error: "Not found" }, 404);
  if (route === "stats" && !GAMES.includes(game)) return json({ error: "Unknown game" }, 400);
  if (!env.SUPABASE_URL || !env.SUPABASE_PUBLISHABLE_KEY) return json({ error: "Daily games aren't set up" }, 503);

  // One cache entry per day (and game), whatever else the URL carries.
  const key = new Request(`${url.origin}${url.pathname}?day=${day}${route === "stats" ? `&game=${game}` : ""}`);
  const cache = globalThis.caches?.default;
  const hit = await cache?.match(key);
  if (hit) return hit;
  try {
    // A day's puzzles never change once published; stats move as people play.
    const res = route === "puzzles" ? json(await puzzles(env, day), 200, 600) : json(await stats(env, day, game), 200, 60);
    ctx?.waitUntil?.(cache?.put(key, res.clone()));
    return res;
  } catch (e) {
    console.error(e);
    return json({ error: "Couldn't reach the daily games" }, 502);
  }
}

function previewPage(response, game) {
  if (!response.ok || !response.headers.get("content-type")?.includes("text/html")) return response;
  const { title, description, image, alt, url } = dailyPreview(game);
  const page = new HTMLRewriter()
    .on("title", { element: (el) => { el.setInnerContent(title); } })
    .on('link[rel="canonical"]', { element: (el) => { el.setAttribute("href", url); } })
    .on("#d-hub", { element: (el) => { el.setAttribute("hidden", ""); } })
    .on("#d-header", { element: (el) => { el.removeAttribute("hidden"); } })
    .on("#d-title", { element: (el) => { el.setInnerContent(S.name(game)); } });
  const metadata = {
    'meta[property="og:title"], meta[name="twitter:title"]': title,
    'meta[name="description"], meta[property="og:description"], meta[name="twitter:description"]': description,
    'meta[property="og:url"]': url,
    'meta[property="og:image"], meta[name="twitter:image"]': image,
    'meta[property="og:image:alt"], meta[name="twitter:image:alt"]': alt,
  };
  for (const [selector, value] of Object.entries(metadata)) {
    page.on(selector, { element: (el) => { el.setAttribute("content", value); } });
  }
  const result = page.transform(response);
  result.headers.delete("etag");
  return result;
}

export default {
  async fetch(request, env, ctx) {
    const { pathname, search } = new URL(request.url);
    if (pathname === "/daily" && request.method === "GET") {
      const game = selectedGame(search);
      if (game) return previewPage(await env.ASSETS.fetch(request), game);
    }
    if (pathname === "/api/daily" || pathname.startsWith("/api/daily/")) return api(request, env, ctx);
    return env.ASSETS.fetch(request);
  },
};
