import assert from "node:assert/strict";
import { test } from "node:test";
import { dailySummary } from "./home.ts";
import { cover, earnedPostcard, fitSize, postcardText } from "./postcard.ts";
import { GAMES } from "./strings.ts";

const day = "2026-12-17";
const result = { solved: true, score: 1, guesses: ["PRIVATE_GUESS"], revealed: "PRIVATE_ANSWER" };
const results = { shortest_route: result, trivia: result, hot_or_cold: { ...result, solved: false, score: 207 } };
function award(finished, date = day) {
  const summary = dailySummary(date, {
    result: (game, d) => d === day ? finished[game] : null,
    progress: () => ({ guesses: ["SECRET"] }),
    days: game => ({ "2026-12-16": true, [day]: finished[game]?.solved }),
  });
  return earnedPostcard(date, summary);
}

test("a postcard requires all three finishes on one date, including unsuccessful attempts", () => {
  for (const game of GAMES) assert.equal(award({ ...results, [game]: null }), null);
  const card = award(results);
  assert.equal(card.day, day);
  assert.deepEqual(card.rows.map(row => row.streak), ["2-day streak", "2-day streak", "No streak"]);
  assert.deepEqual(award(structuredClone(results)), card);
  assert.equal(award(results, "2026-12-18"), null);
  assert.ok(award(Object.fromEntries(GAMES.map(game => [game, { solved: false, score: 0 }]))));
});

test("exports contain only the public destination, date, summaries, streaks and play link", () => {
  const card = award(results);
  const text = postcardText(card, { name: "Panama", place: "Coclé", visited: ["PRIVATE_TRAVEL"] });
  assert.match(text, /17 December 2026\nCoclé, Panama/);
  assert.match(text, /Hot or Cold · Gave up after 207 guesses · No streak/);
  assert.ok(text.endsWith("https://myvoyage.app/daily"));
  assert.doesNotMatch(JSON.stringify(card) + text, /SECRET|PRIVATE|guesses":|revealed|game=/);
  assert.match(postcardText(card), /Trivia · Solved in 1 guess/);
});

test("portrait and square crops preserve proportions and centre the painting", () => {
  for (const [width, height] of [[1170, 720], [900, 1600], [2000, 600]]) {
    for (const horizon of [770, 500]) {
      const { x, y, w, h } = cover(width, height, 1080, horizon);
      assert.ok(Math.abs(w / h - 1080 / horizon) < 0.00001);
      assert.ok(x >= -0.00001 && y >= -0.00001);
      assert.equal(x * 2 + w, width);
      assert.equal(y * 2 + h, height);
    }
  }
});

test("long scores and streaks shrink within their separate columns", () => {
  for (const [size, width, measured] of [[33, 635, 910], [30, 300, 405], [98, 964, 1800]]) {
    assert.ok(fitSize(size, width, measured) * measured / size <= width);
    assert.equal(fitSize(size, width, 100), size);
  }
});
