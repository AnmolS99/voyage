// The site's port of the daily games against the vectors both apps and the
// server are pinned by (shared/fixtures/daily/).
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { makeGraph } from "./graph.ts";
import { HotOrCold, ShortestRoute, Trivia, triviaPuzzle } from "./games.ts";
import { betterThan, bucketFor, bucketLabels, HISTOGRAM_MOTION, solveRate, streakOf } from "./stats.ts";
import { flag, gameAt, slug, S } from "./strings.ts";
import { SearchIndex } from "./search.ts";

const repo = new URL("../../../../", import.meta.url);
const json = (path) => JSON.parse(readFileSync(new URL(path, repo), "utf8"));
const fixture = (name) => json(`shared/fixtures/daily/${name}.json`);
const neighbors = json("shared/data/neighbors.json");
const crossings = json("shared/data/border_crossings.json");
const distances = json("shared/data/border_distances.json");
const graph = makeGraph({ version: neighbors.version, neighbors: neighbors.neighbors, codes: distances.codes, crossings: crossings.rows, km: distances.rows });

test("shared links select the same game in the browser and apps", () => {
  const { opensDaily, games } = fixture("links");
  for (const url of opensDaily) assert.equal(gameAt(new URL(url).pathname), null);
  for (const [url, game] of Object.entries(games)) assert.equal(gameAt(new URL(url).pathname), game);
});

test("graph", () => {
  const f = fixture("graph");
  assert.equal(graph.version, f.version);
  for (const [code, list] of Object.entries(f.neighbors)) assert.deepEqual(graph.neighbors(code), list, code);
  for (const c of f.crossings) assert.equal(graph.borderCrossings(c.a, c.b), c.crossings, `${c.a}-${c.b}`);
  for (const d of f.distances) assert.equal(graph.borderDistanceKm(d.a, d.b), d.km, `${d.a}-${d.b}`);
});

test("shortest route", async (t) => {
  const f = fixture("shortest_route");
  assert.equal(ShortestRoute.spareGuesses, f.spareGuesses);
  for (const d of f.detours) assert.equal(new ShortestRoute({ start: d.start, end: d.end, shortest: 0 }, graph).detour(d.guess), d.detour, d.name);
  for (const r of f.routes) {
    const game = new ShortestRoute({ start: r.start, end: r.end, shortest: 99 }, graph, r.found);
    assert.deepEqual(game.route, r.route, r.name);
    assert.equal(game.nextCountry, r.next, r.name);
  }
  for (const r of f.foundRoutes) {
    const game = new ShortestRoute({ start: r.start, end: r.end, shortest: 99 }, graph, r.guesses);
    assert.deepEqual(game.foundRoute, r.route, r.name);
    assert.deepEqual(game.revealRoute, [r.start, ...(r.route ?? game.route), r.end], r.name);
  }
  for (const r of f.resultLines) {
    const want = r.line.kind === "extra" ? { kind: "extra", extraGuesses: r.line.extraGuesses, hints: r.line.hints } : r.line;
    assert.deepEqual(ShortestRoute.resultLine(r.outcome, r.hints), want, r.name);
  }
  for (const i of f.initials) assert.equal(ShortestRoute.initials(i.name), i.initials, i.name);
  for (const s of f.share) assert.equal(ShortestRoute.shareSummary(s.outcome, s.puzzle, s.guesses, s.hints_used, graph), s.summary, s.name);
  for (const c of f.cases.filter((c) => c.app)) {
    await t.test(c.name, () => {
      const hints = c.hints_used ?? 0;
      const game = new ShortestRoute(c.puzzle, graph, [], hints & ~ShortestRoute.revealedAnswerBit);
      for (const g of c.guesses) game.guess(g);
      if (hints & ShortestRoute.revealedAnswerBit) game.giveUp();
      assert.deepEqual(game.guesses, c.app.accepted);
      assert.deepEqual(game.outcome, c.app.outcome);
    });
  }
});

test("hot or cold", async (t) => {
  const f = fixture("hot_or_cold");
  const km = graph.borderDistanceKm;
  assert.deepEqual(HotOrCold.heatCeilingsKm, f.heatCeilingsKm);
  assert.equal(HotOrCold.listLimit, f.listLimit);
  for (const s of f.steps) assert.equal(HotOrCold.step(s.km), s.step, `${s.km} km`);
  for (const h of f.heat) {
    assert.equal(km(h.guess, h.answer), h.km, h.name);
    assert.equal(HotOrCold.step(h.km), h.step, h.name);
  }
  for (const l of f.listed) assert.deepEqual(new HotOrCold(l.answer, km, l.guesses).listed.map((g) => g.code), l.listed, l.name);
  for (const s of f.share) {
    const outcome = { score: s.guesses.length, solved: s.solved };
    assert.equal(HotOrCold.shareSummary(outcome, s.answer, s.guesses, km), s.summary, s.name);
  }
  for (const c of f.cases.filter((c) => c.app)) {
    await t.test(c.name, () => {
      const game = new HotOrCold(c.puzzle.answer, km);
      for (const code of c.taps ?? []) game.tap(code);
      if (c.giveUp) game.giveUp();
      assert.deepEqual(game.codes, c.app.guesses);
      assert.deepEqual(game.outcome, c.app.outcome);
    });
  }
});

test("trivia", async (t) => {
  const f = fixture("trivia");
  assert.equal(Trivia.maxGuesses, f.maxGuesses);
  assert.equal(Trivia.hintAfterWrongGuesses, f.hintAfterWrongGuesses);
  assert.deepEqual([Trivia.rightMark, Trivia.wrongMark, Trivia.hintMark], [f.shareMarks.right, f.shareMarks.wrong, f.shareMarks.hint]);
  for (const s of f.share) {
    const outcome = { score: s.guesses.length, solved: s.solved };
    assert.equal(Trivia.shareSummary(outcome, s.answer, s.guesses, s.hints_used), s.summary, s.name);
  }
  for (const c of f.cases.filter((c) => c.app)) {
    await t.test(c.name, () => {
      const puzzle = triviaPuzzle(c.puzzle);
      assert.ok(puzzle);
      const game = new Trivia(puzzle);
      for (const m of c.moves) m === "hint" ? game.useHint() : m === "reveal" ? game.giveUp() : game.guess(m);
      assert.deepEqual(game.guesses, c.app.guesses);
      assert.equal(game.hintsUsed, c.app.hints_used);
      assert.deepEqual(game.outcome, c.app.outcome);
    });
  }
});

test("streaks", () => {
  for (const v of fixture("streaks").vectors) assert.deepEqual(streakOf(v.days, v.today), { current: v.current, best: v.best }, v.name);
});

test("world stats", () => {
  const f = fixture("percentile");
  for (const b of f.buckets) assert.equal(bucketFor({ score: b.score, solved: b.solved }, b.floors), b.bucket);
  for (const l of f.labels) assert.deepEqual(bucketLabels(l.floors), l.labels);
  for (const b of f.betterThan) assert.equal(betterThan(b.histogram, b.bucket), b.betterThan, b.name);
  for (const s of f.solveRate) assert.equal(solveRate(s.players, s.solved), s.percent);
  const m = f.histogramMotion;
  assert.deepEqual([HISTOGRAM_MOTION.growMs, HISTOGRAM_MOTION.staggerMs, HISTOGRAM_MOTION.highlightMs], [m.growMillis, m.staggerMillis, m.highlightMillis]);
  for (const d of m.highlightDelay) assert.equal(HISTOGRAM_MOTION.highlightDelay(d.bars), d.millis);
});

test("strings", () => {
  const f = fixture("strings");
  const fill = (s, values) => s.replace(/\{(\w+)\}/g, (_, k) => String(values[k]));
  const plural = (p, n) => fill(n === 1 ? p.one : p.other, { n });
  for (const [game, name] of Object.entries(f.games)) assert.equal(S.name(game), name);
  for (const key of ["notStarted", "inProgress", "unavailable", "share", "readMore", "outOfGuesses", "revealAnswer", "revealTitle", "revealMessage", "keepPlaying", "gaveUp"]) assert.equal(S[key], f[key], key);
  for (const v of f.countdownVectors) assert.equal(S.countdown(v.seconds), v.text);
  for (const n of [1, 3]) {
    assert.equal(S.streak(n), plural(f.streak, n));
    assert.equal(S.guessesLeft(n), plural(f.guessesLeft, n));
    assert.equal(S.gaveUpAfter(n), plural(f.gaveUpAfter, n));
    assert.equal(S.route.extraGuesses(n), plural(f.shortestRoute.extraGuesses, n));
    assert.equal(S.route.hintsUsed(n), plural(f.shortestRoute.hintsUsed, n));
    assert.equal(S.hot.found(n), plural(f.hotOrCold.found, n));
    assert.equal(S.trivia.solved(n), plural(f.trivia.solved, n));
  }
  assert.equal(S.betterThan(42), fill(f.betterThan, { percent: 42 }));
  assert.equal(S.players(1234, 56), fill(f.players, { players: "1,234", percent: 56 }));
  for (const [gameId, game] of Object.entries(f.games)) {
    const day = "2026-12-15", summary = "Solved in 1 guess\n🟩";
    const text = S.shareText(gameId, day, summary);
    assert.equal(text, fill(f.shareText, { game, slug: slug(gameId), day, summary }));
    assert.equal(gameAt(new URL(text.split("\n").at(-1)).pathname), gameId);
  }
  assert.equal(S.alreadyGuessed("Peru"), fill(f.alreadyGuessed, { country: "Peru" }));
  assert.equal(S.unknownCountry("Narnia"), fill(f.unknownCountry, { name: "Narnia" }));
  assert.equal(S.itWas("Peru"), fill(f.itWas, { answer: "Peru" }));
  const r = f.shortestRoute;
  for (const key of ["placeholder", "perfect", "nextCountry", "allOutlines", "initials", "resultPerfect", "someHintsUsed"]) assert.equal(S.route[key], r[key], key);
  assert.equal(S.route.prompt("Portugal", "Poland"), fill(r.prompt, { start: "Portugal", end: "Poland" }));
  assert.equal(S.route.flagPrompt(flag("PT"), flag("PL")), fill(r.flagPrompt, { start: "🇵🇹", end: "🇵🇱" }));
  assert.equal(S.route.over(2), fill(r.over, { n: 2 }));
  assert.equal(S.route.startOrEnd("Peru"), fill(r.startOrEnd, { country: "Peru" }));
  assert.equal(S.route.noExtraGuesses("x"), fill(r.noExtraGuesses, { hints: "x" }));
  assert.equal(S.route.extraGuessesAndHints("a", "b"), fill(r.extraGuessesAndHints, { guesses: "a", hints: "b" }));
  for (const key of ["prompt", "start", "confirm", "neighbour"]) assert.equal(S.hot[key], f.hotOrCold[key], key);
  assert.equal(S.hot.km(1234), fill(f.hotOrCold.km, { km: "1,234" }));
  for (const key of ["countryPlaceholder", "capitalPlaceholder", "showHint", "hintLocked", "hintUsed"]) assert.equal(S.trivia[key], f.trivia[key], key);
  assert.equal(S.trivia.unknownCapital("X"), fill(f.trivia.unknownCapital, { name: "X" }));
});

// From the apps' CountrySearchIndexTests.
test("search", () => {
  const index = new SearchIndex([
    { name: "United Kingdom", code: "GB", aliases: [["UK", "name"], ["Britain", "name"], ["England", "part"], ["Northern Ireland", "part"]] },
    { name: "Ukraine", code: "UA" },
    { name: "Ireland", code: "IE" },
    { name: "Guinea", code: "GN" },
    { name: "Papua New Guinea", code: "PG" },
    { name: "United States", code: "US", aliases: [["USA", "name"]] },
    { name: "Australia", code: "AU" },
    { name: "Türkiye", code: "TR", aliases: [["Turkey", "formerName"]] },
    { name: "Israel", code: "IL" },
    { name: "Iceland", code: "IS" },
    { name: "Timor-Leste", code: "TL" },
  ]);
  const names = (q) => index.search(q).map((m) => m.item);
  assert.deepEqual(names("uk").slice(0, 2), ["United Kingdom", "Ukraine"]);
  assert.deepEqual(names("guinea"), ["Guinea", "Papua New Guinea"]);
  assert.deepEqual(names("us").slice(0, 2), ["United States", "Australia"]);
  assert.deepEqual(names("ireland"), ["Ireland", "United Kingdom"]);
  assert.equal(index.search("ireland")[1].alias.kind, "part");
  assert.deepEqual(names("is").slice(0, 2), ["Israel", "Iceland"]);
  assert.deepEqual(names("turkiye"), ["Türkiye"]);
  assert.deepEqual(names("timor leste"), ["Timor-Leste"]);
  assert.equal(index.guessToSubmit("norw"), "norw");
  assert.equal(index.guessToSubmit("brit"), "United Kingdom");
  assert.deepEqual(index.suggestions("  "), []);
});
