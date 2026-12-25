import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";
import { TERRITORIES, TOTAL_COUNTRIES } from "./country-count.ts";
import { countryStyle } from "./country-style.ts";
import { fitTitle } from "./journey-title.ts";
import { zoomToFit } from "./world.ts";

const data = new Map();
globalThis.addEventListener = () => {};
Object.defineProperty(globalThis, "localStorage", {
  configurable: true,
  value: { getItem: (key) => data.get(key) ?? null, setItem: (key, value) => data.set(key, value) },
});
const open = async (id) => import(`./travels.ts?${id}`);
const { travels } = await open("first");

test("Marks and checked places survive a reload", async () => {
  assert.equal(travels.isEmpty, true);
  travels.toggleVisited("NO");
  travels.toggleWished("NO");
  travels.toggleWished("JP");
  travels.toggleChecked("NO", "cities", "Oslo");
  const { travels: reloaded } = await open("reload");
  assert.equal(reloaded.isVisited("NO") && reloaded.isWished("NO") && reloaded.isWished("JP"), true);
  assert.equal(reloaded.isChecked("NO", "cities", "Oslo"), true);
  assert.equal(reloaded.isChecked("NO", "attractions", "Oslo"), false);
});

test("Checking a place visits its country, unchecking keeps the visit", () => {
  travels.toggleChecked("FR", "attractions", "Eiffel Tower");
  assert.equal(travels.isVisited("FR"), true);
  travels.toggleChecked("FR", "attractions", "Eiffel Tower");
  assert.equal(travels.isVisited("FR"), true);
  assert.equal(JSON.parse(data.get("voyage.travels")).checked.FR, undefined);
});

test("Territories can be visited but don't count toward the 195", () => {
  const before = travels.visitedCount;
  travels.toggleVisited("GL");
  assert.equal(travels.isVisited("GL"), true);
  assert.equal(travels.visitedCount, before);
  const { features } = JSON.parse(readFileSync(new URL("../../../shared/data/world.geojson", import.meta.url), "utf8"));
  assert.equal(features.filter((f) => !TERRITORIES.has(f.id)).length, TOTAL_COUNTRIES);
});

test("Every listener hears about a change", () => {
  const heard = [];
  travels.onChange(() => heard.push("globe"));
  travels.onChange(() => heard.push("checklist"));
  travels.toggleVisited("IS");
  assert.deepEqual(heard, ["globe", "checklist"]);
});

test("A selected country shows its status on the border only", () => {
  assert.deepEqual(countryStyle(true, true, false), { fill: "both", border: "plain" });
  assert.deepEqual(countryStyle(true, false, true), { fill: "plain", border: "visited" });
  assert.deepEqual(countryStyle(false, true, true), { fill: "plain", border: "wishlist" });
  assert.deepEqual(countryStyle(false, false, false), { fill: "plain", border: "plain" });
});

test("Selecting frames a country to its size, within the zoom limits", () => {
  assert.equal(zoomToFit(0), 8);
  assert.equal(zoomToFit(2), 1);
  assert.ok(Math.abs(zoomToFit(Math.PI / 6) - 1.7) < 0.001);
});

test("Journey titles fit as in the apps", () => {
  const fit = (name) => fitTitle(name, 222, (text) => text.length * 20);
  assert.deepEqual(fit("Chad"), { size: 40, lines: ["Chad"] });
  assert.deepEqual(fit("United Kingdom"), { size: 31.5, lines: ["United Kingdom"] });
  assert.deepEqual(fit("United States of America"), { size: 30, lines: ["United States", "of America"] });
  assert.deepEqual(fit("Democratic Republic of the Congo"), { size: 23, lines: ["Democratic Republic", "of the Congo"] });
  assert.deepEqual(fit("Kyrgyzstanabcdefghij"), { size: 22, lines: ["Kyrgyzstanabcdefghij"] });
});
