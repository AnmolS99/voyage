import assert from "node:assert/strict";
import { test } from "node:test";
import { dailySummary } from "./home.ts";
import { winFeedback, comparison, followUp } from "./results.ts";
import { GAMES } from "./strings.ts";

const solved = { solved: true, score: 1 };
const failed = { solved: false, score: 0 };
const next = (finished, started = [], missing = []) => followUp(dailySummary("2026-12-16", {
  result: (game) => finished.includes(game) ? failed : null,
  progress: (game) => started.includes(game) ? {} : null,
  days: () => ({}),
}, new Map(missing.map((game) => [game, "Unavailable"]))));

test("results prioritize a started puzzle and skip finished or unavailable games", () => {
  assert.deepEqual(next(["trivia"], ["hot_or_cold"]), {
    href: "/daily?game=hot_or_cold", label: "Resume Hot or Cold", progress: "1 of 3 played",
  });
  assert.equal(next(["trivia"], ["hot_or_cold"], ["hot_or_cold"]).label, "Play Shortest Route");
  assert.equal(next(["shortest_route"], [], ["trivia"]).label, "Play Hot or Cold");
});

test("only three finished games earn the all-finished message", () => {
  assert.deepEqual(next(GAMES), {
    href: "/daily", label: "View today’s results", progress: "All three games finished",
  });
  const partial = next(["shortest_route", "trivia"], [], ["hot_or_cold"]);
  assert.equal(partial.href, "/daily");
  assert.equal(partial.progress, "2 of 3 played");
});

const stats = { players: 10, solved: 8, histogram: [3, 5, 2] };
const floors = [1, 2];

test("the comparison leaves the player out, whether or not the stats count them, and never ranks a failed attempt", () => {
  assert.deepEqual(comparison(stats, floors, solved, false), { bucket: 0, percent: 70, rate: 80 });
  assert.deepEqual(comparison(stats, floors, failed, false), { bucket: 2, percent: null, rate: 80 });
  assert.deepEqual(comparison({ players: 11, solved: 9, histogram: [4, 5, 2] }, floors, solved, true), { bucket: 0, percent: 70, rate: 82 });
  assert.equal(comparison({ players: 1, solved: 1, histogram: [1, 0, 0] }, floors, solved, true).percent, null);
  assert.deepEqual(stats.histogram, [3, 5, 2]);
});

test("empty, missing or invalid statistics leave the comparison out", () => {
  for (const data of [null, {}, { players: 0, solved: 0, histogram: [0, 0, 0] },
    { ...stats, histogram: [1] }, { ...stats, histogram: [1, -1, 2] }, { ...stats, solved: 11 }]) {
    assert.equal(comparison(data, floors, solved, false), null);
  }
});

test("only a visible new win celebrates, with haptics alone under reduced motion", () => {
  const quiet = { vibrate: false, celebrate: false };
  assert.deepEqual(winFeedback(solved, true, true, false), { vibrate: true, celebrate: true });
  assert.deepEqual(winFeedback(solved, true, true, true), { vibrate: true, celebrate: false });
  assert.deepEqual(winFeedback(failed, true, true, false), quiet);
  assert.deepEqual(winFeedback(solved, false, true, false), quiet);
  assert.deepEqual(winFeedback(solved, true, false, false), quiet);
});
