import assert from "node:assert/strict";
import test from "node:test";
import { geoOrthographic } from "d3-geo";
import { countryAt, dotRadius } from "./world.ts";

test("A dot grows with the globe and never shrinks below its minimum", () => {
  assert.equal(dotRadius(100, 2.6), 2.6);
  assert.ok(Math.abs(dotRadius(1000, 2.6) - 13.963) < 0.001);
  assert.equal(dotRadius(2000, 2.6), 2 * dotRadius(1000, 2.6));
});

test("The whole of a zoomed-in dot can be tapped", () => {
  const dot = { id: "MT", geometry: { type: "Point", coordinates: [0, 0] } };
  const projection = geoOrthographic().translate([0, 0]).scale(2000);
  const radius = dotRadius(2000, 10);
  const at = (x) => countryAt({ features: [dot] }, projection, x, 0, [0, 0], radius);
  assert.equal(at(radius - 1), dot);
  assert.equal(at(radius + 1), null);
});
