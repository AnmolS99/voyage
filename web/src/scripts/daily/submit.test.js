import assert from "node:assert/strict";
import { test } from "node:test";

const data = new Map();
Object.defineProperty(globalThis, "localStorage", { configurable: true, value: { getItem: (key) => data.get(key) ?? null, setItem: (key, value) => data.set(key, value) } });
globalThis.addEventListener = () => {};
const { store } = await import("./store.ts");
const { submitResult } = await import("./submit.ts");

const day = "2026-12-22";
const finished = { guesses: ["DE", "FR"], hintsUsed: 1, revealed: null, solved: true, score: 2 };
const stats = { players: 1, solved: 1, histogram: [0, 1, 0, 0, 0, 0] };

test("a finished game is sent once, even when the result screen asks too", async (t) => {
  const sent = [];
  t.mock.method(globalThis, "fetch", async (url, init) => { sent.push([url, JSON.parse(init.body)]); return Response.json(stats); });
  store.finish("trivia", day, finished);
  const { id } = store.submission("trivia", day);
  assert.deepEqual(await Promise.all([submitResult("trivia", day, "v1"), submitResult("trivia", day, "v1")]), [stats, stats]);
  assert.deepEqual(sent, [["/api/daily/results", { id, day, game: "trivia", guesses: ["DE", "FR"], hintsUsed: 1, graphVersion: "v1" }]]);
  assert.equal(store.submission("trivia", day).counted, true);
  assert.deepEqual(store.unsent(), []);
});

test("a failed send keeps its id for the next try", async (t) => {
  let respond = async () => { throw new Error("offline"); };
  const ids = [];
  t.mock.method(globalThis, "fetch", (url, init) => { ids.push(JSON.parse(init.body).id); return respond(); });
  store.finish("hot_or_cold", day, finished);
  assert.equal(await submitResult("hot_or_cold", day, "v1"), null);
  respond = async () => new Response("{}", { status: 502 });
  assert.equal(await submitResult("hot_or_cold", day, "v1"), null);
  assert.deepEqual(store.unsent(), [["hot_or_cold", day]]);
  respond = async () => Response.json(stats);
  assert.deepEqual(await submitResult("hot_or_cold", day, "v1"), stats);
  assert.equal(new Set(ids).size, 1);
  assert.deepEqual(store.unsent(), []);
});

test("a refused game isn't tried again, and stays in the browser", async (t) => {
  const fetched = t.mock.method(globalThis, "fetch", async () => new Response("{}", { status: 400 }));
  store.finish("shortest_route", day, finished);
  assert.equal(await submitResult("shortest_route", day, "v1"), null);
  assert.equal(await submitResult("shortest_route", day, "v1"), null);
  assert.equal(fetched.mock.callCount(), 1);
  assert.deepEqual(store.result("shortest_route", day), finished);
});

test("games finished before results were sent are left alone", async (t) => {
  const fetched = t.mock.method(globalThis, "fetch", async () => Response.json(stats));
  const older = "2026-12-21";
  data.set("voyage.daily", JSON.stringify({ v: 1, results: { [`trivia|${older}`]: finished }, progress: {} }));
  store.refresh();
  assert.deepEqual(store.result("trivia", older), finished);
  assert.deepEqual(store.unsent(), []);
  assert.equal(await submitResult("trivia", older, "v1"), null);
  assert.equal(fetched.mock.callCount(), 0);
});
