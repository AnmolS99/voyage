import * as T from "three";
import { MarchingCubes } from "./node_modules/three/examples/jsm/objects/MarchingCubes.js";

const V = T.Vector3;
const { sin, cos } = Math;
const gripY = 0.023,
  palmDepth = 0.044;

export function palmFrame(fingers, palm) {
  const y = new V(...fingers).normalize();
  const x = new V().crossVectors(y, new V(...palm));
  if (x.lengthSq() < 1e-8) throw new Error("Palm and fingers must define a plane");
  x.normalize();
  const z = new V().crossVectors(x, y);
  return new T.Quaternion().setFromRotationMatrix(new T.Matrix4().makeBasis(x, y, z));
}

// The cylinder runs across the palm along local X. Anchor and rotation are in body space.
export function cylinderGrip(anchor, rotation, radius) {
  const at = anchor.clone().sub(new V(0, gripY, palmDepth + radius).applyQuaternion(rotation));
  return { at: at.toArray(), rotation, radius, grip: 1 };
}

export function placeHand(
  hand,
  side,
  {
    at = [side * 0.47, 0.046, 0.14],
    rotation,
    turn,
    fingers = [0, -1, 0.26],
    palm = [-side, 0, 0],
    elbow = 0.6,
    pole,
    shoulder = [side * 0.29, 0.7, 0],
  } = {},
) {
  hand.position.set(...at);
  if (rotation) hand.quaternion.copy(rotation);
  else if (turn) hand.rotation.set(...turn, "YXZ");
  else hand.quaternion.copy(palmFrame(fingers, palm));
  const s = new V(...shoulder);
  const wrist = new V(0, -0.101, 0).applyQuaternion(hand.quaternion).add(hand.position);
  const d = wrist.clone().sub(s);
  const out = new V(...(pole ?? [side * elbow, -1, -0.55])).projectOnPlane(d);
  if (!pole && !turn)
    out.addScaledVector(new V(0, -1, 0).applyQuaternion(hand.quaternion).projectOnPlane(d), 2);
  if (out.lengthSq() < 1e-8) out.set(0, 0, 1).projectOnPlane(d);
  if (out.lengthSq() < 1e-8) out.set(side, 0, 0);
  out.normalize();
  const joint = s
    .clone()
    .lerp(wrist, 0.5)
    .addScaledVector(out, Math.sqrt(Math.max(0.001, 0.345 ** 2 - d.lengthSq() / 4)));
  return { wrist, joint, shoulder: s };
}

// Fingers point along +y and the palm faces +z. side is -1 or 1.
export function makeHand(parent, side, material, nail) {
  const n = 72,
    extent = 0.216,
    unit = (2 * extent) / n;
  if (side !== -1 && side !== 1) throw new Error("Expected -1 for right or +1 for left");
  const shape = new MarchingCubes(n, material, false, false, 24000);
  parent.add(shape);
  shape.position.y = 0.045;
  shape.scale.setScalar(extent);
  shape.castShadow = shape.receiveShadow = true;
  shape.frustumCulled = false;
  shape.isolation = 0;
  const nails = Array.from({ length: 5 }, (_, k) => {
    const plate = new T.Mesh(new T.SphereGeometry(1, 12, 8), nail);
    plate.scale.set(k === 3 ? 0.009 : k === 4 ? 0.014 : 0.011, 0.012, 0.003);
    parent.add(plate);
    return plate;
  });
  function digit(k, points, radius) {
    for (let j = 1; j < points.length; j++)
      segment(points[j - 1], points[j], radius - 0.001 * (j - 1), radius - 0.001 * j);
    const [a, b] = points.slice(-2);
    const along = b.clone().sub(a).normalize();
    const back = k === 4
      ? new V(-side, 0, 0).projectOnPlane(along).normalize()
      : new V().crossVectors(along, new V(1, 0, 0)).normalize();
    const across = new V().crossVectors(back, along);
    nails[k].position.lerpVectors(a, b, 0.77).addScaledVector(back, radius - 0.003);
    nails[k].quaternion.setFromRotationMatrix(new T.Matrix4().makeBasis(across, along, back.negate()));
  }
  const field = shape.field;
  function solid(x, y, z, w, h, d) {
    const C = [n / 2 + x / unit, n / 2 + (y - 0.045) / unit, n / 2 + z / unit];
    const reach = (Math.max(w, h, d) + 0.021) / unit,
      k = Math.min(w, h, d);
    const lo = C.map((c) => Math.max(0, Math.floor(c - reach)));
    const hi = C.map((c) => Math.min(n - 1, Math.ceil(c + reach)));
    for (let iz = lo[2]; iz <= hi[2]; iz++)
      for (let iy = lo[1]; iy <= hi[1]; iy++) {
        const q = (((iy - C[1]) * unit) / h) ** 2 + (((iz - C[2]) * unit) / d) ** 2;
        for (let ix = lo[0]; ix <= hi[0]; ix++) {
          const at = iz * n * n + iy * n + ix;
          const value = k * (1 - Math.sqrt(q + (((ix - C[0]) * unit) / w) ** 2));
          const s = Math.max(0, 0.007 - Math.abs(field[at] - value));
          field[at] = Math.max(field[at], value) + (s * s) / 0.028;
        }
      }
  }
  function segment(a, b, r, r2) {
    for (let k = 0; k <= 5; k++) {
      const p = a.clone().lerp(b, k / 5),
        size = r + ((r2 - r) * k) / 5;
      solid(p.x, p.y, p.z, size, size, size);
    }
  }
  let last;
  // curl is 0 for straight fingers and 1 for a fist, for one finger or all four.
  return ({
    curl = [0.18, 0.23, 0.29, 0.36],
    spread = 0.045,
    thumb = 0.25,
    grip = 0,
    prepare = grip,
    radius = 0.034,
  }) => {
    const curls = Array.isArray(curl) ? curl : [curl, curl, curl, curl];
    const key = [...curls, spread, thumb, grip, prepare, radius].map((x) => x.toFixed(3)).join();
    if (key === last) return;
    last = key;
    shape.reset();
    field.fill(-0.08);
    solid(0, -0.013, 0, 0.085, 0.093, 0.047);
    solid(0, 0.036, 0, 0.092, 0.053, 0.04);
    solid(0, -0.068, 0, 0.062, 0.05, 0.046);
    solid(-side * 0.049, -0.005, 0.019, 0.039, 0.059, 0.033);
    const v = (x, y, z) => new V(-side * x, y, z);
    const center = palmDepth + radius;
    const fold = (free, closed) => free.lerp(closed, grip);
    digit(
      4,
      [
        v(0.046, -0.047, 0.017),
        v(0.084, -0.018, 0.039).lerp(v(0.086, gripY - radius - 0.028, 0.047), prepare),
        v(0.112 - 0.032 * thumb, 0.017, 0.061).lerp(v(0.08, gripY - radius - 0.033, center + 0.018), prepare),
        fold(
          v(0.124 - 0.065 * thumb, 0.064, 0.067 + 0.024 * thumb).lerp(
            v(0.077, gripY - radius - 0.04, center + 0.06),
            prepare,
          ),
          v(0.047, gripY - 0.025, center + radius + 0.023),
        ),
      ],
      0.026,
    );
    for (let k = 0; k < 4; k++) {
      const x = side * [-0.065, -0.022, 0.021, 0.062][k];
      const r = [0.021, 0.021, 0.02, 0.018][k];
      let p = new V(x, [0.061, 0.067, 0.062, 0.051][k], -0.002),
        angle = 0;
      const joints = [p];
      for (let j = 0; j < 3; j++) {
        angle += curls[k] * [1.19, 1.56, 1.02][j];
        p = new V(side * (k - 1.5) * spread, cos(angle), sin(angle))
          .multiplyScalar([0.149, 0.16, 0.15, 0.126][k] * [0.45, 0.32, 0.23][j])
          .add(p);
        const theta = [-0.22, 0.68, 1.36][j] - (k === 3 ? 0.13 : 0);
        const arc = radius + r + 0.005;
        const wrapped = new V(x, gripY + arc * cos(theta), center + arc * sin(theta));
        joints.push(fold(p.clone(), wrapped));
      }
      digit(k, joints, r);
    }
    // Compress the pads against the handle without letting the mesh enter it.
    if (prepare) {
      const contact = radius - 0.12 * (1 - prepare);
      for (let iz = 0; iz < n; iz++)
        for (let iy = 0; iy < n; iy++) {
          const clearance =
            Math.hypot((iy - n / 2) * unit + 0.045 - gripY, (iz - n / 2) * unit - center) - contact;
          if (clearance > 0.03) continue;
          const start = (iz * n + iy) * n;
          for (let x = start; x < start + n; x++) field[x] = Math.min(field[x], clearance);
        }
    }
    shape.update();
  };
}
