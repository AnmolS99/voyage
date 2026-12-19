import assert from "node:assert/strict";
import test from "node:test";
import { shadowAlpha, shadowPixels } from "./globe-light.ts";

test("Canvas and preview shadows follow the iOS camera light", () => {
  assert.equal(shadowAlpha(0, 0), 34);
  assert.equal(shadowAlpha(0.5, 0.5), 14);
  assert.equal(shadowAlpha(-0.4, -0.9), 174);
  const pixels = shadowPixels(10);
  const alpha = (x, y) => pixels[(y * 10 + x) * 4 + 3];
  assert.equal(alpha(0, 0), 0);
  assert.ok(alpha(7, 2) < alpha(2, 7));
});
