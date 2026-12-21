import { test } from "node:test";
import assert from "node:assert/strict";
import { checkText } from "./kit/text-review.mjs";

test("flags a graphic repeated in a simultaneous caption", () => {
  for (const lines of [
    ["1879", "in 1879."],
    ["the Pacific", "WAR OF THE PACIFIC"],
    ["PERU", "Peru’s on"],
    ["5,000 sailors", "around 5000 people"],
  ]) {
    assert.throws(() => checkText(lines, 701), /frame 701/);
  }
});

test("allows complementary text and the same fact on different frames", () => {
  checkText(["WAR OF THE PACIFIC", "1879"], 701);
  checkText(["in 1879."], 702);
  checkText(["PERU", "one side.", "?"], 403);
  checkText(["1", "in 1879", "• • •"], 9);
});
