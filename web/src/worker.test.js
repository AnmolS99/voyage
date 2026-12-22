import assert from "node:assert/strict";
import { test } from "node:test";
import { APP_STORE_URL, PLAY_SHARE_URL, PLAY_URL, storeFor } from "./links.js";
import worker, { isPlayableDay } from "./worker.js";

const IPHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko)";
const ANDROID = "Mozilla/5.0 (Linux; Android 16; Pixel 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36";

const cases = {
  "iPhone Safari": [`${IPHONE} Version/18.5 Mobile/15E148 Safari/604.1`, APP_STORE_URL],
  "Instagram's browser on iPhone": [`${IPHONE} Mobile/15E148 Instagram 390.0.0`, APP_STORE_URL],
  "Android Chrome": [ANDROID, PLAY_SHARE_URL],
  "Facebook's browser on Android": [`${ANDROID} [FB_IAB/FB4A;FBAV/500.0.0;]`, PLAY_SHARE_URL],
  "Mac, and iPad posing as one": ["Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Version/18.5 Safari/605.1.15", null],
  "Windows": ["Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/140.0.0.0 Safari/537.36", null],
  "iMessage preview": ["Mozilla/5.0 (Macintosh; Intel Mac OS X 10_11_1) AppleWebKit/601.2.4 Safari/601.2.4 facebookexternalhit/1.1 Facebot Twitterbot/1.0", null],
  "WhatsApp preview": ["WhatsApp/2.25.10.71 A", null],
  "Slack preview": ["Slackbot-LinkExpanding 1.0 (+https://api.slack.com/robots)", null],
  "Googlebot on a phone": [`${ANDROID} (compatible; Googlebot/2.1; +http://www.google.com/bot.html)`, null],
  "no user agent": ["", null],
};

for (const [name, [userAgent, store]] of Object.entries(cases)) {
  test(name, () => {
    assert.equal(storeFor(userAgent), store);
    assert.equal(storeFor(userAgent, PLAY_URL), store === PLAY_SHARE_URL ? PLAY_URL : store);
  });
}

const NOW = Date.parse("2026-12-15T12:00:00Z");
test("only someone's today can be played", () => {
  for (const day of ["2026-12-14", "2026-12-15", "2026-12-16"]) assert.ok(isPlayableDay(day, NOW), day);
  for (const day of ["2026-12-13", "2026-12-17", "2026-02-30", "2026-12-15T00", "", null]) assert.ok(!isPlayableDay(day, NOW), String(day));
});

const today = new Date().toISOString().slice(0, 10);
const env = { SUPABASE_URL: "https://example.supabase.co", SUPABASE_PUBLISHABLE_KEY: "sb_publishable_test", ASSETS: { fetch: () => new Response("page") } };
const call = (path, e = env) => worker.fetch(new Request(`https://myvoyage.app${path}`), e, { waitUntil() {} });

test("today's puzzles and buckets come from Supabase with the public key", async (t) => {
  const seen = [];
  t.mock.method(globalThis, "fetch", async (url, init) => {
    seen.push([String(url), init.headers.apikey]);
    return Response.json(String(url).includes("daily_puzzles")
      ? [{ game: "hot_or_cold", payload: { answer: "PE" } }]
      : [{ game: "hot_or_cold", bucket_floors: [1, 2, 3] }]);
  });
  const res = await call(`/api/daily?day=${today}`);
  assert.equal(res.status, 200);
  assert.deepEqual(await res.json(), { day: today, puzzles: { hot_or_cold: { answer: "PE" } }, floors: { hot_or_cold: [1, 2, 3] } });
  assert.ok(seen.every(([url, key]) => url.startsWith("https://example.supabase.co/rest/v1/") && key === "sb_publishable_test"));
  assert.ok(seen.some(([url]) => url.endsWith(`daily_puzzles?select=game,payload&date=eq.${today}`)));
});

test("world stats", async (t) => {
  t.mock.method(globalThis, "fetch", async (url) => {
    assert.ok(String(url).endsWith(`rpc/get_daily_stats?day=${today}&game=trivia`));
    return Response.json([{ players: 3, solved: 2, histogram: [1, 1, 0, 0, 0, 1] }]);
  });
  const res = await call(`/api/daily/stats?day=${today}&game=trivia`);
  assert.deepEqual(await res.json(), { players: 3, solved: 2, histogram: [1, 1, 0, 0, 0, 1] });
});

test("the API refuses other days and games, and says when it isn't set up", async () => {
  assert.equal((await call("/api/daily?day=2020-01-01")).status, 400);
  assert.equal((await call(`/api/daily/stats?day=${today}&game=chess`)).status, 400);
  assert.equal((await call(`/api/daily?day=${today}`, { ...env, SUPABASE_PUBLISHABLE_KEY: "" })).status, 503);
});

test("browser fallback forwards Daily links with their game selector intact", async () => {
  const assets = { fetch: (request) => new Response(request.url) };
  for (const game of [null, "trivia", "shortest_route", "hot_or_cold", "unknown"]) {
    const path = game ? `/daily?game=${game}` : "/daily";
    const page = await call(path, { ...env, ASSETS: assets });
    assert.equal(await page.text(), `https://myvoyage.app${path}`);
  }
});

const id = "3f1c0a52-7c1e-4b7a-9d55-0c2f4c1d9e10";
const finished = { id, day: today, game: "trivia", guesses: ["DE", "FR"], hintsUsed: 0, graphVersion: "abc" };
const allow = { limit: async () => ({ success: true }) };
const submitEnv = { ...env, SUPABASE_CLOUDFLARE_WORKER_SECRET_KEY: "sb_secret_test", RESULT_LIMITER: allow };
const submit = (body, { e = submitEnv, origin = "https://myvoyage.app", method = "POST" } = {}) =>
  worker.fetch(new Request("https://myvoyage.app/api/daily/results", {
    method, headers: { Origin: origin, "CF-Connecting-IP": "192.0.2.1" }, body: method === "POST" ? JSON.stringify(body) : undefined,
  }), e, { waitUntil() {} });

test("a finished game is counted with the secret key and answers with the new stats", async (t) => {
  const row = { players: 4, solved: 3, histogram: [1, 2, 0, 0, 0, 1] };
  t.mock.method(globalThis, "fetch", async (url, init) => {
    assert.equal(String(url), "https://example.supabase.co/rest/v1/rpc/submit_guest_result");
    assert.equal(init.method, "POST");
    assert.equal(init.headers.apikey, "sb_secret_test");
    assert.deepEqual(JSON.parse(init.body), { id, day: today, game: "trivia", guesses: ["DE", "FR"], hints_used: 0, graph_version: "abc" });
    return Response.json([row]);
  });
  const res = await submit(finished);
  assert.equal(res.status, 200);
  assert.equal(res.headers.get("Cache-Control"), "no-store");
  assert.deepEqual(await res.json(), row);
});

test("results that can't count never reach Supabase", async (t) => {
  const fetched = t.mock.method(globalThis, "fetch", async () => Response.json([]));
  for (const bad of [null, {}, { ...finished, id: "me" }, { ...finished, day: "2020-01-01" }, { ...finished, game: "chess" },
    { ...finished, guesses: "FR" }, { ...finished, hintsUsed: "1" }, { ...finished, guesses: ["x".repeat(9000)] }]) {
    assert.equal((await submit(bad)).status, 400, JSON.stringify(bad)?.slice(0, 80));
  }
  assert.equal((await submit(finished, { origin: "https://example.com" })).status, 403);
  assert.equal((await submit(finished, { method: "GET" })).status, 405);
  assert.equal((await submit(finished, { e: { ...submitEnv, SUPABASE_CLOUDFLARE_WORKER_SECRET_KEY: "" } })).status, 503);
  let key;
  const limited = { limit: async (options) => { key = options.key; return { success: false }; } };
  assert.equal((await submit(finished, { e: { ...submitEnv, RESULT_LIMITER: limited } })).status, 429);
  assert.equal(key, "192.0.2.1");
  assert.equal(fetched.mock.callCount(), 0);
});

test("only a result the server refuses is final; other failures can be retried", async (t) => {
  t.mock.method(console, "error", () => {});
  for (const [status, expected] of [[400, 400], [401, 502], [404, 502], [500, 502]]) {
    const mock = t.mock.method(globalThis, "fetch", async () => new Response("{}", { status }));
    assert.equal((await submit(finished)).status, expected);
    mock.mock.restore();
  }
});
