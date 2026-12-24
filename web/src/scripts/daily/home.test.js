import assert from "node:assert/strict";
import { test } from "node:test";
import { dailySummary } from "./home.ts";
import { dailyLink, gameAt, GAMES, S } from "./strings.ts";

const day = "2026-12-15";
const solved = { solved: true, score: 2 };
const summary = (results = {}, started = [], date = day) => dailySummary(date, {
  result: (game, d) => d === day ? results[game] : null,
  progress: (game, d) => d === day && started.includes(game) ? {} : null,
  days: (game) => results[game] ? { [day]: results[game].solved } : {},
});

test("each game has its own address, and any other opens no game", () => {
  assert.deepEqual(GAMES.map(dailyLink), ["/daily/shortest-route", "/daily/trivia", "/daily/hot-or-cold"]);
  for (const game of GAMES) assert.equal(gameAt(dailyLink(game)), game);
  for (const path of ["/daily", "/daily/", "/daily/hot_or_cold", "/daily/constructor", "/"]) assert.equal(gameAt(path), null, path);
});

test("the primary action resumes progress ahead of a fresh game", () => {
  assert.equal(summary().href, dailyLink("shortest_route"));
  const { entries, played, href } = summary({ trivia: solved }, ["hot_or_cold"]);
  assert.equal(played, 1);
  assert.equal(entries[1].detail, S.trivia.solved(2));
  assert.equal(entries[2].detail, S.inProgress);
  assert.equal(href, dailyLink("hot_or_cold"));
});

test("finished rounds count even after a reveal, and do not get suggested again", () => {
  const results = { shortest_route: { solved: false, score: 1 }, trivia: solved };
  assert.equal(summary(results).href, dailyLink("hot_or_cold"));
  const all = summary({ ...results, hot_or_cold: solved });
  assert.equal(all.played, 3);
  assert.equal(all.entries[0].streak, 0);
  assert.equal(all.href, "/daily");
  assert.equal(all.action, "View Today’s Results");
});

test("a new local day clears progress while keeping yesterday’s streak", () => {
  const { entries, played, href } = summary({ trivia: solved }, ["hot_or_cold"], "2026-12-16");
  assert.equal(played, 0);
  assert.equal(entries[1].streak, 1);
  assert.equal(href, dailyLink("shortest_route"));
});
