import assert from "node:assert/strict";
import { test } from "node:test";
import { localDay, secondsUntilMidnight } from "./day.ts";
import { dailySummary } from "./home.ts";

const before = new Date(2026, 11, 31, 23, 59, 59, 500);
const day = localDay(before);
const moves = { guesses: ["ES"], hintsUsed: 1, revealed: "ES" };
const result = { guesses: ["NO"], hintsUsed: 0, revealed: null, solved: true, score: 1 };

async function openStore(id, storage) {
  Object.defineProperty(globalThis, "localStorage", { configurable: true, value: storage });
  globalThis.addEventListener = () => {};
  return (await import(`./store.ts?${id}`)).store;
}

test("guesses, hints and results survive reload and roll over at local midnight", async () => {
  const data = new Map();
  const storage = { getItem: key => data.get(key), setItem: (key, value) => data.set(key, value) };
  const first = await openStore("first", storage);
  first.save("shortest_route", day, moves);
  first.finish("trivia", day, result);
  const store = await openStore("reload", storage);
  assert.equal(store.persistent, true);
  assert.deepEqual(store.progress("shortest_route", day), moves);
  assert.deepEqual(store.result("trivia", day), result);
  assert.equal(secondsUntilMidnight(before), 0.5);
  const tomorrow = localDay(new Date(before.getTime() + 500));
  assert.equal(tomorrow, "2027-01-01");
  const { entries, played } = dailySummary(tomorrow, store);
  assert.equal(played, 0);
  assert.equal(entries[0].started, false);
  assert.equal(entries[1].streak, 1);
  assert.deepEqual(store.result("trivia", day), result);
});

for (const blocked of ["read", "write"]) {
  test(`blocked storage ${blocked} keeps progress and scores in memory`, async () => {
    const store = await openStore(blocked, {
      getItem() { if (blocked === "read") throw new Error("disabled"); },
      setItem() { throw new Error("disabled"); },
    });
    const states = [];
    store.onChange = () => states.push(dailySummary(day, store).entries[1]);
    store.save("trivia", day, moves);
    assert.equal(store.persistent, false);
    assert.equal(states[0].started, true);
    store.refresh();
    assert.deepEqual(store.progress("trivia", day), moves);
    store.finish("trivia", day, result);
    assert.equal(states.at(-1).finished, true);
    assert.equal(store.progress("trivia", day), null);
    assert.deepEqual(store.result("trivia", day), result);
  });
}
