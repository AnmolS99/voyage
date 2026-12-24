// Regenerates shared/fixtures/postcard_motion.json from the website's port, after retuning the postcard.
// Run `node scripts/generate_postcard_fixture.js`, then copy the tuning into the Swift and Kotlin ports.
import { writeFileSync } from "node:fs";
import { POSTCARD_TUNING, postcardLight, PostcardMotion } from "../web/src/scripts/daily/postcard-motion.ts";

const at = (frame, type, x, y) => ({ frame, type, ...(type === "release" ? {} : { x, y }) });
const scripts = [
  { name: "hovers when left alone", calm: false, events: [] },
  { name: "leans toward a point", calm: false, events: [at(0, "lean", 1, -0.5)] },
  { name: "limits how far it leans", calm: false, events: [at(0, "lean", 9, 9)] },
  { name: "dips where it is tapped", calm: false, events: [at(0, "press", 0.45, 0.55), at(8, "release")] },
  { name: "sinks when its centre is held", calm: false, events: [at(0, "press", 0, 0)] },
  { name: "dips while it leans", calm: false, events: [at(0, "lean", 1, 1), at(12, "press", -0.4, 0.2), at(30, "release")] },
  { name: "rests in reduced motion", calm: true, events: [at(0, "lean", 1, 1), at(4, "press", 0.4, 0.4)] },
];
const samples = [1, 6, 12, 18, 30, 60, 120, 240];

const cases = scripts.map(({ name, calm, events }) => {
  const motion = new PostcardMotion(calm);
  const poses = [];
  for (let frame = 0; frame < samples.at(-1); frame++) {
    for (const { type, x, y } of events.filter(event => event.frame === frame)) motion[type](x, y);
    motion.advance(1 / 60);
    if (samples.includes(frame + 1)) poses.push({ frame: frame + 1, pose: { ...motion.pose }, light: postcardLight(motion.pose) });
  }
  return { name, calm, events, poses };
});

// A phone tilt fades with a 2.5 s memory and reaches full lean at 0.3 rad. x is about the screen's width, y about its height, y up.
const phoneTilt = [
  { x: 0, y: 1, frames: 6 }, { x: 0, y: 1, frames: 60 }, { x: 0.5, y: -0.5, frames: 12 }, { x: 0, y: 0, frames: 0 },
].map(turn => {
  const angle = { x: 0, y: 0 };
  for (let frame = 0; frame < turn.frames; frame++) {
    for (const axis of ["x", "y"]) {
      angle[axis] = Math.max(-0.3, Math.min(0.3, (angle[axis] + turn[axis] / 60) * Math.exp(-1 / 60 / 2.5)));
    }
  }
  return { ...turn, lean: { x: -angle.y / 0.3 || 0, y: -angle.x / 0.3 || 0 } };
});

const file = new URL("../shared/fixtures/postcard_motion.json", import.meta.url);
writeFileSync(file, JSON.stringify({ tuning: POSTCARD_TUNING, frameRate: 60, cases, phoneTilt }, null, 1) + "\n");
