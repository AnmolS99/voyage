import { T, cam, clock } from "./stage.js";
const v = new T.Vector3(),
  tmp = new T.Matrix4(),
  col = new T.Color(),
  base = new T.Color();
const layers = ["town", "shops", "cast"];
export function bridge(s, shot, cuts) {
  const catalog = new Map(),
    shutter = new Map(),
    irises = {};
  const packet = (layer) => {
    let meshes = [],
      nv = 0,
      nf = 0;
    for (const root of s.children) {
      if ((root.userData.layer || "town") !== layer) continue;
      root.traverseVisible((m) => {
        if (!m.isMesh) return;
        const g = m.geometry,
          n = Math.min(
            g.drawRange.count,
            g.index?.count ?? g.attributes.position.count,
          );
        const count = g.index ? g.attributes.position.count : n;
        if (!n) return;
        const copies = m.isInstancedMesh ? m.count : 1;
        meshes.push([m, count, n, copies]);
        nv += copies * count;
        nf += (n * copies) / 3;
      });
    }
    const buf = new ArrayBuffer(
      8 + nv * (layer === "cast" ? 36 : 24) + nf * 16,
    );
    const ints = new Uint32Array(buf),
      floats = new Float32Array(buf);
    ints[0] = nv;
    ints[1] = nf;
    let offset = 0,
      tr = 2 + nv * 6;
    for (const [m, count, n, copies] of meshes) {
      const g = m.geometry,
        p = g.attributes.position,
        mat = m.material,
        u = mat.uniforms;
      const kind = u?.gaze
        ? "eye" + u.tint.value.getHexString()
        : mat.metalness > 0.3
          ? "gold"
          : mat.metalness > 0.15
            ? "lacquer"
            : mat.sheen === 0.55
              ? "silk"
              : mat.sheen
                ? "skin"
                : mat.emissive?.r > 0.45
                  ? "light"
                  : mat.emissive?.r > 0.1
                    ? "paper"
                    : (mat.userData.kind ?? "plain");
      if (!catalog.has(kind)) catalog.set(kind, catalog.size);
      const id = catalog.get(kind);
      if (u?.gaze) irises[kind] = [u.tint.value.toArray(), u.dilation.value];
      for (let k = 0; k < copies; k++) {
        if (m.isInstancedMesh) {
          m.getMatrixAt(k, tmp);
          tmp.premultiply(m.matrixWorld);
        } else tmp.copy(m.matrixWorld);
        col.copy(mat.color ?? new T.Color());
        if (m.instanceColor) m.getColorAt(k, col);
        base.copy(col);
        for (let j = 0; j < count; j++) {
          v.fromBufferAttribute(p, j).applyMatrix4(tmp);
          const l = 2 + (offset + j) * 6;
          floats[l] = v.x;
          floats[l + 1] = -v.z;
          floats[l + 2] = v.y;
          if (layer === "cast") {
            const endpoints = shutter.get(m);
            const l2 = 2 + nv * 6 + nf * 4 + (offset + j) * 3;
            v.fromBufferAttribute(p, j).applyMatrix4(endpoints.delta);
            if (v.lengthSq() > 0.65) v.set(0, 0, 0);
            floats[l2] = v.x;
            floats[l2 + 1] = -v.z;
            floats[l2 + 2] = v.y;
          }
          if (u?.gaze) {
            const x = (p.getX(j) - u.gaze.value.x) / 0.099,
              y = (p.getY(j) - u.gaze.value.y) / 0.108,
              r = Math.hypot(x, y);
            const q = g.attributes.uv.getY(j);
            col.setRGB(
              0.5 + x * 0.25,
              0.5 + y * 0.25,
              0.66 +
                0.34 *
                  T.MathUtils.smoothstep(Math.min(1 - q, q + 0.083), 0, 0.18),
            );
          } else if (g.attributes.color)
            col.fromBufferAttribute(g.attributes.color, j).multiply(base);
          floats[l + 3] = col.r;
          floats[l + 4] = col.g;
          floats[l + 5] = col.b;
        }
        for (let j = 0; j < n; j += 3) {
          for (let d = 0; d < 3; d++)
            ints[tr++] = offset + (g.index ? g.index.array[j + d] : j + d);
          ints[tr++] = id;
        }
        offset += count;
      }
    }
    return new Uint8Array(buf).toBase64();
  };
  window.snapshot = (i, setup) => {
    const start = i / 30,
      end = Math.min(
        start + 0.55 / 30,
        (cuts.find((a) => a > start) ?? Infinity) - 0.0001,
      );
    function sample(t) {
      clock.ghost = true;
      shot((clock.t = t));
      s.updateMatrixWorld(true);
      cam.updateMatrixWorld(true);
      return cam.matrixWorld.toArray();
    }
    shutter.clear();
    const cameras = [sample(start)];
    for (const root of s.children)
      if (root.userData.layer === "cast")
        root.traverse((m) => {
          if (m.isMesh) shutter.set(m, { delta: m.matrixWorld.clone() });
        });
    cameras.push(sample(end));
    for (const [m, o] of shutter) {
      const a = o.delta.elements,
        b = m.matrixWorld.elements;
      for (let j = 0; j < 16; j++) a[j] = b[j] - a[j];
      a[15] = 1;
    }
    sample((start + end) / 2);
    clock.ghost = false;
    const near = s.children.filter((o) => o.userData.layer === "shops");
    const townVisible =
      s.children.find((o) => o.name === "town")?.visible ?? true;
    const show = near[0]?.visible ?? false;
    if (setup)
      s.children
        .filter((o) => o.name === "town")
        .forEach((o) => (o.visible = true));
    if (setup) near.forEach((o) => (o.visible = true));
    const data = {};
    for (const layer of setup ? layers : ["cast"]) data[layer] = packet(layer);
    if (!window.focusDist) throw Error("Set focus with expose()");
    return {
      data,
      meta: {
        townVisible,
        cameras,
        irises,
        camera: cam.matrixWorld.toArray(),
        show,
        focus: window.focusDist,
        materials: [...catalog.keys()],
        flash: s.children.find((o) => o.name === "impact")?.intensity ?? 0,
      },
    };
  };
}
