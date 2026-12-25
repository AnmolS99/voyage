// Named hand poses and moves between them.
import { T, V, sin, PI } from "./stage.js";
import { palmFrame, cylinderGrip } from "./hand.js";

const mix = (a, b, k) => a + (b - a) * k;
// Hands move between named poses. fingers and palm are directions in the body's space.
export const CURL = [0.18, 0.23, 0.29, 0.36];
export const between = (a, b, k) => a.map((v, i) => mix(v, b[i], k));
export const toward = (a, b, k, back = 0) => ({ at: between(a.at, b.at, k).map((v, i) => v - (i === 2 ? back * sin(PI * k) : 0)), fingers: between(a.fingers, b.fingers, k), palm: between(a.palm, b.palm, k), curl: between(a.curl ?? CURL, b.curl ?? CURL, k), spread: mix(a.spread ?? 0.045, b.spread ?? 0.045, k), thumb: mix(a.thumb ?? 0.25, b.thumb ?? 0.25, k) });
export const REST = (i) => ({ at: [i * 0.3, 0.32, 0.52], fingers: [-i * 0.25, -0.3, 1], palm: [0, -1, -0.3], curl: [0.02, 0.03, 0.04, 0.06], spread: 0.07, thumb: 0.05 });
export const SIDE = (i) => ({ at: [i * 0.52, 0.12, 0.08], fingers: [0, -1, 0.2], palm: [-i, 0, 0] });
const local = new V();
export const inBody = (f, x, y, z) => { f.body.updateWorldMatrix(true, false); return f.body.worldToLocal(local.set(x, y, z)).toArray(); };
const turn = new T.Quaternion();
// A fist round a shaft of radius r at a point of the world. The palm faces along `palm` and the fingers point away from the body.
export function fistOn(f, point, shaft, palm, r, pole) {
  f.body.updateWorldMatrix(true, false);
  const axis = shaft.clone().normalize().applyQuaternion(f.body.getWorldQuaternion(turn).invert()), face = new V(...palm).projectOnPlane(axis).normalize(), fingers = new V().crossVectors(face, axis);
  if (fingers.z < 0) fingers.negate();
  return { ...cylinderGrip(new V(...inBody(f, point.x, point.y, point.z)), palmFrame(fingers.toArray(), face.toArray()), r), pole };
}
const up = new V(0, 1, 0);
// Puts a prop, whose handle runs along its own +y, in a fist at a point of the body. Returns the hand's pose.
export function carry(prop, at, fingers, palm, r, pole, flip = 1) {
  const rotation = palmFrame(fingers, palm);
  prop.position.set(...at); prop.quaternion.setFromUnitVectors(up, new V(flip, 0, 0).applyQuaternion(rotation));
  return { ...cylinderGrip(new V(...at), rotation, r), pole };
}
