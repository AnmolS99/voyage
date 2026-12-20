// The same cases as DaylightTests.swift and DaylightTest.kt.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { followDaylight, isNight } from "./daylight.ts";

const locations = JSON.parse(readFileSync(new URL("../../../shared/data/timezone_locations.json", import.meta.url)));

function check(cases) {
  for (const [utc, zone, night] of cases) {
    assert.equal(isNight(new Date(utc), zone, locations), night, `${utc} in ${zone}`);
  }
}

test("night falls at sunset in the time zone's city", () => check([
  ["2026-12-21T13:30:00Z", "Europe/Oslo", false],
  ["2026-12-21T15:00:00Z", "Europe/Oslo", true],
  ["2026-06-21T12:00:00Z", "Europe/Oslo", false],
  ["2026-06-21T23:30:00Z", "Europe/Oslo", true],
]));

test("the same moment is day in one zone and night in another", () => check([
  ["2026-03-20T03:00:00Z", "Asia/Kolkata", false],
  ["2026-03-20T03:00:00Z", "America/Los_Angeles", true],
]));

test("polar night and the midnight sun last all day", () => check([
  ["2026-12-21T11:00:00Z", "Arctic/Longyearbyen", true],
  ["2026-06-21T23:00:00Z", "Arctic/Longyearbyen", false],
]));

test("the theme turns over on the minute the apps name", () => check([
  ["2026-12-21T08:18:59Z", "Europe/Oslo", true],
  ["2026-12-21T08:19:00Z", "Europe/Oslo", false],
  ["2026-12-21T14:11:59Z", "Europe/Oslo", false],
  ["2026-12-21T14:12:00Z", "Europe/Oslo", true],
  ["2026-11-16T14:46:59Z", "Europe/Oslo", false],
  ["2026-11-16T14:47:00Z", "Europe/Oslo", true],
]));

test("a zone with no city is dark from 19 to 7 on its clock", () => check([
  ["2026-01-01T07:00:00Z", "UTC", false],
  ["2026-01-01T18:59:00Z", "UTC", false],
  ["2026-01-01T19:00:00Z", "UTC", true],
  ["2026-01-01T06:59:00Z", "UTC", true],
  ["2026-01-01T06:00:00Z", "Etc/GMT-2", false],
]));

test("an open page changes theme on the minute and catches up after sleep", t => {
  t.mock.timers.enable({ apis: ["Date", "setTimeout"], now: Date.parse("2026-12-21T14:11:30Z") });
  const meta = {};
  const root = { dataset: {} };
  globalThis.window = Object.assign(new EventTarget(), { setTimeout });
  globalThis.document = Object.assign(new EventTarget(), { documentElement: root, querySelector: () => meta });
  t.after(() => {
    delete globalThis.window;
    delete globalThis.document;
  });
  let changes = 0;
  document.addEventListener("themechange", () => changes++);
  const inOslo = now => isNight(now, "Europe/Oslo", locations);
  followDaylight(inOslo, locations, { light: "#light", dark: "#dark" });
  assert.deepEqual([root.dataset.theme, meta.content, changes], ["light", "#light", 1]);
  t.mock.timers.tick(29_999);
  assert.equal(root.dataset.theme, "light");
  t.mock.timers.tick(1);
  assert.deepEqual([root.dataset.theme, meta.content, changes], ["dark", "#dark", 2]);

  t.mock.timers.setTime(Date.parse("2026-12-22T11:00:00Z"));
  window.dispatchEvent(new Event("pageshow"));
  assert.deepEqual([root.dataset.theme, changes], ["light", 3]);
});
