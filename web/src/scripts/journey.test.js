import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { localDay, watchLocalDay } from "./daily/day.ts";
import { journeyFor, loadPainting } from "./journey.ts";

const places = JSON.parse(readFileSync(new URL("../../../shared/data/journey/places.json", import.meta.url)));
const scenes = Object.keys(places).sort().map(code => ({ code, place: places[code], day: true, night: true }));
const today = journeyFor("2026-12-17", scenes);

test("Journey repeats on the same local date and visits every destination before repeating", () => {
  const rotation = Array.from({ length: scenes.length + 1 }, (_, i) =>
    journeyFor(localDay(new Date(2026, 11, 17 + i, 12)), scenes).code);
  assert.equal(rotation[0], rotation.pop());
  assert.equal(new Set(rotation).size, scenes.length);
  assert.equal(journeyFor(localDay(new Date(2026, 11, 17, 23, 59)), structuredClone(scenes)).code, today.code);
});

test("an open page advances at local midnight and catches up after sleep", t => {
  const now = new Date(2026, 11, 17, 23, 59, 59, 900);
  t.mock.timers.enable({ apis: ["Date", "setTimeout"], now: now.getTime() });
  globalThis.window = Object.assign(new EventTarget(), { setTimeout });
  globalThis.document = new EventTarget();
  t.after(() => {
    delete globalThis.window;
    delete globalThis.document;
  });
  const seen = [];
  watchLocalDay(date => seen.push(journeyFor(localDay(date), scenes).code));
  t.mock.timers.tick(99);
  assert.deepEqual(seen, [today.code]);
  t.mock.timers.tick(101);
  assert.deepEqual(seen, [today.code, journeyFor("2026-12-18", scenes).code]);
  t.mock.timers.setTime(new Date(2026, 11, 19, 9).getTime());
  document.dispatchEvent(new Event("visibilitychange"));
  assert.equal(seen.at(-1), journeyFor("2026-12-19", scenes).code);
});

test("only the selected artwork is requested", async () => {
  for (const time of ["night", "day"]) {
    const requests = [];
    const art = await loadPainting(today, time, async src => requests.push(src));
    assert.equal(art.time, time);
    assert.deepEqual(requests, [`/journey/${today.code}_${time}.webp`]);
  }
});

test("missing and broken paintings fall back within the same destination", async () => {
  const requests = [];
  const load = async src => {
    requests.push(src);
    if (src.endsWith("_night.webp")) throw new Error("decode failed");
  };
  const day = `/journey/${today.code}_day.webp`;
  assert.equal((await loadPainting({ ...today, night: false }, "night", load)).src, day);
  assert.deepEqual(requests, [day]);
  assert.equal((await loadPainting(today, "night", load)).src, day);
  assert.deepEqual(requests.slice(1), [`/journey/${today.code}_night.webp`, day]);
  assert.equal(await loadPainting({ ...today, day: false }, "night", load), null);
});
