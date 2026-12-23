import { test } from "node:test";
import assert from "node:assert/strict";
import { Group, MeshBasicMaterial, Vector3 } from "./kit/node_modules/three/build/three.module.js";
import { cylinderGrip, makeHand, palmFrame, placeHand } from "./kit/hand.js";

function model(side) {
  const hand = new Group();
  const material = new MeshBasicMaterial();
  const sculpt = makeHand(hand, side, material, material);
  const [skin, ...nails] = hand.children;
  return { hand, skin, nails, sculpt };
}

test("parallel directions cannot specify palm orientation", () => {
  assert.throws(() => palmFrame([0, 1, 0], [0, -1, 0]));
});

for (const side of [-1, 1]) {
  const name = side === -1 ? "right" : "left";
  test(name + " hand hangs palm inward with thumb forward and wrist in the cuff", () => {
    const { hand, nails, sculpt } = model(side);
    const { wrist } = placeHand(hand, side);
    sculpt({ curl: 0 });
    const palm = new Vector3(0, 0, 1).applyQuaternion(hand.quaternion);
    assert.ok(palm.x * side < -0.99);
    assert.ok(nails[4].position.x * side < -0.08);
    assert.ok(nails[4].getWorldPosition(new Vector3()).z > hand.position.z);
    assert.ok(nails.slice(0, 4).every(n => n.getWorldPosition(new Vector3()).y < wrist.y));
    assert.ok(hand.localToWorld(new Vector3(0, -.101, 0)).distanceTo(wrist) < 1e-6);
  });

  test(name + " fingers close around a rotated handle without passing through it", () => {
    const { hand, skin, sculpt } = model(side);
    const anchor = new Vector3(.38, .24, .2);
    const rotation = palmFrame([1, .1, .2], [0, -1, .15]);
    const axis = new Vector3(1, 0, 0).applyQuaternion(rotation);
    const vertex = new Vector3();
    for (const radius of [.034, .054]) {
      const pose = cylinderGrip(anchor, rotation, radius);
      placeHand(hand, side, pose);
      for (const grip of [0, .25, .5, .75, 1]) {
        sculpt({ ...pose, prepare: 1, grip });
        hand.updateMatrixWorld();
        let nearest = Infinity;
        for (let i = 0; i < skin.geometry.drawRange.count; i++) {
          vertex.fromBufferAttribute(skin.geometry.attributes.position, i).applyMatrix4(skin.matrixWorld);
          nearest = Math.min(nearest, vertex.sub(anchor).cross(axis).length());
        }
        assert.ok(nearest >= radius - .0003);
        if (grip === 1) assert.ok(nearest <= radius + .0003);
      }
    }
  });
}
