import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { POSTCARD_TUNING, postcardLight, PostcardMotion } from "./postcard-motion.ts";

const fixture = JSON.parse(readFileSync(new URL("../../../../shared/fixtures/postcard_motion.json", import.meta.url)));

function close(actual, expected, path, tolerance = 1e-6) {
  if (typeof expected === "number") assert.ok(Math.abs(actual - expected) < tolerance, `${path}: ${actual} is not ${expected}`);
  else for (const key in expected) close(actual[key], expected[key], `${path}.${key}`, tolerance);
}

test("the postcard is tuned as the fixture says", () => assert.deepEqual(POSTCARD_TUNING, fixture.tuning));

for (const { name, calm, events, poses } of fixture.cases) {
  test(`the postcard ${name}`, () => {
    const motion = new PostcardMotion(calm);
    for (let frame = 0; frame < poses.at(-1).frame; frame++) {
      for (const { type, x, y } of events.filter(event => event.frame === frame)) motion[type](x, y);
      motion.advance(1 / fixture.frameRate);
      const expected = poses.find(pose => pose.frame === frame + 1);
      if (!expected) continue;
      close(motion.pose, expected.pose, `frame ${frame + 1}`);
      close(postcardLight(motion.pose), expected.light, `light ${frame + 1}`);
    }
  });
}

test("the postcard settles the same at any frame rate", () => {
  const settle = rate => {
    const motion = new PostcardMotion(true);
    motion.grab(0.4, -0.5);
    motion.drag(0.8, -0.2);
    for (let i = 0; i < rate; i++) motion.advance(1 / rate);
    return motion.pose;
  };
  for (const rate of [30, 90, 120]) close(settle(rate), settle(60), `${rate} fps`, 1e-3);
});
