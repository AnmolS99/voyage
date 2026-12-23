// A configurable Voyage character. The hip is at the origin, facing +z, with the head centre 1.27 above it.
import { MarchingCubes } from "./node_modules/three/examples/jsm/objects/MarchingCubes.js";
import { clock, T, V, sin, cos, PI, clamp, ease, group, mesh, ball, tube, strip } from "./stage.js";

export const std = (color, roughness = 0.7, extra = {}) =>
  new T.MeshStandardMaterial({ color, roughness, ...extra });
export const brass = std(0xffbc52, 0.31, { metalness: 0.36 });
export const spring = (u, f = 15, d = 5.5) => (u <= 0 ? 0 : 1 - cos(f * u) * Math.exp(-d * u));
export const wobble = (u, f = 17, d = 5.8) => (u <= 0 ? 0 : sin(f * u) * Math.exp(-d * u));
export const blinks = (t, ...at) =>
  Math.max(0, ...at.map((a) => Math.exp(-(((t - a) / (t < a ? 0.05 : 0.09)) ** 2))));

export function canvasTexture(w, h, paint, srgb = true) {
  const c = document.createElement("canvas");
  c.width = w;
  c.height = h;
  paint(c.getContext("2d"), w, h);
  const t = new T.CanvasTexture(c);
  t.wrapS = t.wrapT = T.RepeatWrapping;
  t.anisotropy = 8;
  if (srgb) t.colorSpace = T.SRGBColorSpace;
  return t;
}
const wool = canvasTexture(128, 128, (g) => {
  for (let y = 0; y < 128; y += 2)
    for (let x = 0; x < 128; x += 2) {
      const n = 176 + 40 * (((x + y) / 2) % 4 < 2) + 22 * sin(x * 12.9 + y * 78.2);
      g.fillStyle = `rgb(${n},${n},${n})`;
      g.fillRect(x, y, 2, 2);
    }
}, false);
wool.repeat.set(9, 7);
// Soft light at grazing angles, for wool, velvet and skin.
export const soft = (color, roughness, glow, amount, extra = {}) =>
  new T.MeshPhysicalMaterial({ color, roughness, sheen: amount, sheenColor: new T.Color(glow), sheenRoughness: 0.45, ...extra });
export const cloth = (color, roughness = 0.88) =>
  soft(color, roughness, new T.Color(color).lerp(new T.Color(0xffffff), 0.45), 0.55, { bumpMap: wool, bumpScale: 1.1 });
const skinned = (color, roughness, extra) => soft(color, roughness, 0xffb59a, 0.4, extra);
// Fine lines that run along each lock of hair.
const combed = (srgb) => canvasTexture(512, 64, (g) => {
  for (let x = 0; x < 512; x++) {
    const n = 208 + 30 * sin(x * 0.9 + 3 * sin(x * 0.21)) + 24 * sin(x * 2.3 + 1) - 26 * (sin(x * 0.37) > 0.86);
    g.fillStyle = `rgb(${n},${n},${n})`;
    g.fillRect(x, 0, 1, 64);
  }
}, srgb);
const hairTone = combed(true), hairBump = combed(false), hairOf = new Map();
function hair(m) {
  if (!hairOf.has(m)) {
    const h = soft(m.color, 0.5, new T.Color(m.color).lerp(new T.Color(0xffe2c0), 0.4), 0.5, { map: hairTone, bumpMap: hairBump, bumpScale: 2.4 });
    hairOf.set(m, h);
  }
  return hairOf.get(m);
}

// A tube whose path and radius can change every frame.
export function softTube(parent, material, rings = 26, sides = 22) {
  const g = new T.BufferGeometry(), idx = [], uv = [];
  const p = new Float32Array((rings + 1) * (sides + 1) * 3);
  for (let i = 0; i <= rings; i++)
    for (let j = 0; j <= sides; j++) {
      uv.push(j / sides, i / rings);
      if (i === rings || j === sides) continue;
      const a = i * (sides + 1) + j, b = a + sides + 1;
      idx.push(a, a + 1, b, b, a + 1, b + 1);
    }
  g.setIndex(idx);
  g.setAttribute("position", new T.BufferAttribute(p, 3));
  g.setAttribute("uv", new T.Float32BufferAttribute(uv, 2));
  mesh(parent, g, material).frustumCulled = false;
  const tangent = new V(), side = new V(), up = new V(), v = new V();
  return (points, radius) => {
    const curve = new T.CatmullRomCurve3(points);
    side.set(0.2, 0.1, 1);
    for (let i = 0; i <= rings; i++) {
      const c = curve.getPoint(i / rings);
      curve.getTangent(i / rings, tangent);
      side.addScaledVector(tangent, -side.dot(tangent)).normalize();
      up.crossVectors(tangent, side);
      for (let j = 0; j <= sides; j++) {
        const a = (j / sides) * 2 * PI, r = radius(i / rings);
        v.copy(c).addScaledVector(side, cos(a) * r).addScaledVector(up, sin(a) * r)
          .toArray(p, (i * (sides + 1) + j) * 3);
      }
    }
    g.attributes.position.needsUpdate = true;
    g.computeVertexNormals();
  };
}

// Fingers point along +y and the palm faces +z. side is -1 or 1.
export function makeHand(parent, side, material, nail) {
  const n = 64, extent = 0.19, unit = (2 * extent) / n;
  const shape = new MarchingCubes(n, material, false, false, 24000);
  parent.add(shape);
  shape.position.y = 0.05;
  shape.scale.setScalar(extent);
  shape.castShadow = shape.receiveShadow = true;
  shape.frustumCulled = false;
  shape.isolation = 0;
  const nails = [0, 1, 2, 3].map((k) => ball(parent, nail, 0, 0, 0, k === 3 ? 0.01 : 0.012, 0.014, 0.004));
  const field = shape.field;
  function solid(x, y, z, w, h, d) {
    const C = [n / 2 + x / unit, n / 2 + (y - 0.05) / unit, n / 2 + z / unit];
    const reach = (Math.max(w, h, d) + 0.021) / unit, k = Math.min(w, h, d);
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
      const p = a.clone().lerp(b, k / 5), size = r + ((r2 - r) * k) / 5;
      solid(p.x, p.y, p.z, size, size, size);
    }
  }
  let last;
  // curl is 0 for straight fingers and 1 for a fist, for one finger or all four.
  return ({ curl = 0.35, spread = 0.1, thumb = 0 }) => {
    const curls = Array.isArray(curl) ? curl : [curl, curl, curl, curl];
    const key = [...curls, spread, thumb].map((x) => x.toFixed(3)).join();
    if (key === last) return;
    last = key;
    shape.reset();
    field.fill(-0.08);
    solid(0, -0.013, 0, 0.085, 0.093, 0.047);
    solid(0, 0.036, 0, 0.092, 0.053, 0.04);
    solid(0, -0.068, 0, 0.062, 0.05, 0.046);
    solid(-side * 0.049, -0.005, 0.019, 0.039, 0.059, 0.033);
    const base = new V(-side * 0.094, 0.007, 0.039);
    segment(new V(-side * 0.054, -0.018, 0.02), base, 0.03, 0.025);
    segment(base, new V(-side * (0.115 - 0.07 * thumb), 0.058, 0.055 + 0.018 * thumb), 0.025, 0.021);
    for (let k = 0; k < 4; k++) {
      let p = new V(side * [-0.066, -0.022, 0.022, 0.066][k], [0.065, 0.068, 0.064, 0.054][k], -0.003), angle = 0;
      for (let j = 0; j < 3; j++) {
        angle += curls[k] * [0.95, 1.5, 0.95][j];
        const end = new V(side * (k - 1.5) * spread, cos(angle), sin(angle))
          .multiplyScalar([0.115, 0.127, 0.116, 0.091][k] * [0.44, 0.32, 0.24][j]).add(p);
        const r = (k === 3 ? 0.0175 : 0.0205) - 0.001 * j;
        segment(p, end, r, r - 0.001);
        if (j === 2) {
          nails[k].position.lerpVectors(p, end, 0.76).addScaledVector(new V(0, sin(angle), -cos(angle)), r);
          nails[k].rotation.x = angle;
        }
        p = end;
      }
    }
    shape.update();
  };
}

function makeEyes(head, { iris, browInk, lid, brow }) {
  const rig = [-1, 1].map((i) => {
    const socket = group(head, i * 0.2, 0.02, 0.493);
    socket.rotation.y = i * 0.353;
    const shader = new T.ShaderMaterial({
      uniforms: { gaze: { value: new T.Vector2() }, dilation: { value: 1 }, tint: { value: new T.Color(iris) }, light: { value: 1 } },
      vertexShader: `varying vec2 pt,st;void main(){st=uv;pt=position.xy;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}`,
      fragmentShader: `varying vec2 pt,st;uniform vec2 gaze;uniform float dilation,light;uniform vec3 tint;
 float disk(vec2 p,float r){return 1.-smoothstep(r-.013,r+.013,length(p));}
 void main(){vec2 p=(pt-gaze)/vec2(.099,.108);float r=length(p),a=atan(p.y,p.x);
 float spokes=.6+.2*sin(55.*a+4.*r)+.15*sin(121.*a-2.*r)+.09*cos(89.*a+8.*r);
 vec3 c=mix(tint*.1,tint*1.6,(.6-.45*p.y)*spokes);
 c=mix(c,tint*.04,smoothstep(.79,.98,r));
 c=mix(c,vec3(.009,.006,.015),disk(p,.6*dilation));
 c=mix(vec3(1.,.92,.83),c,disk(p,1.));
 c*=(.66+.34*smoothstep(0.,.18,min(1.-st.y,st.y+.083)))*light;
 vec2 f=p-vec2(.32,.24);
 c+=vec3(1.,.6,.16)*.4*exp(-60.*dot(f,f));
 c+=vec3(1.,.94,.86)*(disk(p-vec2(-.32,.4),.2)+.85*disk(p-vec2(.35,-.34),.085));
 gl_FragColor=vec4(c,1.);
 #include <colorspace_fragment>
 }`,
    });
    return { i, shader, white: strip(socket, 48, 20, shader), lash: strip(socket, 48, 3, 0x2a1a1c),
      lower: strip(socket, 48, 2, lid), upper: strip(socket, 48, 3, lid), brow: strip(socket, 36, 6, browInk) };
  });
  return ({ blink = 0, shock = 0, puzzled = 0, grin = 0, down = 0, squint = 0, gx = 0, gy = 0, light = 1 }) => {
    for (const e of rig) {
      const { i } = e, u = e.shader.uniforms;
      u.gaze.value.set(0.058 * gx - i * 0.009, 0.045 * gy);
      u.dilation.value = 1 - 0.16 * shock + 0.06 * grin;
      u.light.value = light;
      const s = 1 + 0.15 * shock - 0.13 * grin - 0.4 * squint - 0.087 * puzzled * i;
      const edge = (x) => {
        const r = Math.sqrt(Math.max(0, 1 - x * x)), c = r * (0.008 + 0.037 * grin - 0.018 * down);
        return [c + (1 - blink) * r * (0.141 * s - 0.03 * down + 0.012 * x * i), c - (1 - blink) * r * (0.117 * s - 0.017 * grin), r];
      };
      const dome = (x, y) => 0.027 + 0.064 * Math.max(0, 1 - x * x - (y / 0.185) ** 2);
      e.white((x, v) => { const [a, b] = edge(x), y = b + v * (a - b); return [0.147 * x, y, dome(x, y)]; });
      e.lash((x, v) => { const [a, , r] = edge(x); return [0.149 * x, a + 0.017 * r * (v - 0.2), dome(x, a) + 0.005]; });
      e.upper((x, v) => { const [a, , r] = edge(x); return [0.152 * x, a + r * (0.013 + 0.024 * v), dome(x, a) + 0.003 - 0.03 * v]; });
      e.lower((x, v) => { const [, b, r] = edge(x); return [0.147 * x, b - 0.011 * r * v, dome(x, b) + 0.001]; });
      const lift = 0.222 + 0.055 * shock - 0.03 * down + 0.05 * i * puzzled - 0.014 * blink - 0.05 * squint;
      e.brow((x, v) => {
        const y = lift + 0.033 * (1 - x * x) + x * i * (0.012 - 0.05 * shock - 0.03 * grin + 0.05 * squint);
        const edgeNoise = 1 + 0.13 * sin(x * 21 + i) * (v > 0.6);
        return [x * 0.135, y + (v - 0.5) * brow * edgeNoise * Math.sqrt(1 - x * x * 0.97),
          0.05 - 0.024 * x * x - (y - 0.19) * 0.42 + brow * 0.42 * sin(v * PI) * Math.sqrt(1 - x * x)];
      });
    }
  };
}

const FACE = [0.57, 0.557, 0.521];
export const faceDepth = (x, y) =>
  0.035 + FACE[2] * Math.sqrt(Math.max(0, 1 - (x / FACE[0]) ** 2 - (y / FACE[1]) ** 2));

function makeFace(head, { skin, blush, lip }) {
  const material = skinned(0xffffff, 0.6, { vertexColors: true });
  const face = mesh(head, new T.SphereGeometry(1, 112, 86), material, 0, 0, 0.035);
  face.scale.set(...FACE);
  const pos = face.geometry.attributes.position, tones = [];
  const base = new T.Color(skin), pink = new T.Color(blush), c = new T.Color();
  for (let j = 0; j < pos.count; j++) {
    const x = pos.getX(j), y = pos.getY(j), z = pos.getZ(j);
    const cheek = Math.exp(-28 * ((Math.abs(x) - 0.58) ** 2 + (y + 0.28) ** 2)) * (z > 0);
    const muzzle = Math.exp(-36 * (x * x + (y + 0.41) ** 2)) * (z > 0);
    pos.setXYZ(j, x * (1 + 0.084 * cheek), y, z + 0.058 * cheek + 0.04 * muzzle);
    const mottle = 0.05 * (sin(x * 23 + y * 17) * sin(y * 29 - z * 11) + 1) + 0.16 * Math.exp(-40 * (x * x + (y + 0.17) ** 2)) * (z > 0);
    c.copy(base).lerp(pink, 0.75 * cheek + mottle).toArray(tones, j * 3);
  }
  face.geometry.setAttribute("color", new T.Float32BufferAttribute(tones, 3));
  const rest = pos.array.slice();
  const inside = strip(head, 48, 12, 0x401426), edge = strip(head, 48, 3, lip);
  const teeth = strip(head, 48, 3, 0xfff6e6), tongue = strip(head, 48, 5, 0xe77270);
  return ({ smile = 0, grin = 0, gasp = 0, down = 0, puzzled = 0, talk = 0 }) => {
    const wide = Math.max(smile, grin);
    const part = 0.01 + 0.075 * gasp + 0.05 * grin + 0.05 * talk, width = 0.12 + 0.06 * wide - 0.035 * gasp - 0.012 * talk;
    for (let j = 0; j < pos.count; j++) {
      const x = rest[j * 3], y = rest[j * 3 + 1], z = rest[j * 3 + 2];
      const cheek = Math.exp(-23 * ((Math.abs(x) - 0.55) ** 2 + (y + 0.29) ** 2)) * wide * clamp(z * 2);
      const jaw = ease((-y - 0.34) / 0.6) * part;
      pos.setXYZ(j, x + 0.019 * x * cheek, y - 0.79 * jaw + 0.028 * cheek, z + 0.024 * cheek);
    }
    pos.needsUpdate = true;
    face.geometry.computeVertexNormals();
    const at = (x, v, off = 0) => {
      const r = Math.sqrt(Math.max(0, 1 - x * x)), xx = x * width;
      const y = -0.262 + (0.082 * wide - 0.045 * down) * (x * x - 0.35) + x * (0.018 * puzzled) + part * r * (v * 1.72 - 1.1);
      return [xx, y, faceDepth(xx, y) + 0.027 + 0.006 * r + off];
    };
    inside((x, v) => at(x, v));
    edge((x, v) => { const p = at(x, 0, 0.001); p[1] -= 0.013 * v * (1 - x * x); p[2] -= 0.005 * v; return p; });
    teeth((x, v) => at(x, 1 - 0.32 * clamp(wide + 0.5 * talk) * (1 - v), 0.002));
    tongue((x, v) => at(0.82 * x, 0.36 * v * Math.sqrt(1 - x * x) * clamp((part - 0.021) * 20), 0.002));
  };
}

const BODY = [0.4, 0.535, 0.31];
export const chestDepth = (x, y) =>
  BODY[2] * Math.sqrt(Math.max(0, 1 - (x / BODY[0]) ** 2 - ((y - 0.432) / BODY[1]) ** 2));

// An open Victorian coat over a waistcoat, high collar and cravat.
function dress(body, { coat, vest, tie, lapel = coat, legs }) {
  const outer = cloth(coat), inner = cloth(vest, 0.6), linen = std(0xfff3df, 0.8);
  ball(body, outer, 0, 0.432, 0, ...BODY);
  // left(v) and right(v) are the edges of a panel laid on the chest, from the bottom up.
  const panel = (material, y0, y1, left, right, off) =>
    strip(body, 12, 24, material)((x, v) => {
      const a = left(v), b = right(v), xx = a + ((b - a) * (x + 1)) / 2, y = y0 + (y1 - y0) * v;
      return [xx, y, chestDepth(xx, y) + off];
    });
  const open = (v) => 0.075 + 0.1 * ease(v * 1.15);
  panel(inner, 0.08, 0.86, (v) => -open(v), open, 0.008);
  panel(linen, 0.56, 0.9, (v) => -0.13 * v, (v) => 0.13 * v, 0.016);
  const facing = cloth(lapel, 0.62);
  for (const i of [-1, 1]) {
    panel(facing, 0.3, 0.84, (v) => i * open(0.28 + 0.72 * v), (v) => i * (open(0.28 + 0.72 * v) + 0.115 * sin(PI * clamp(0.1 + 0.82 * v)) ), 0.02);
    ball(body, outer, i * 0.215, 0.7, -0.01, 0.17, 0.13, 0.17).rotation.z = -i * 0.42;
  }
  for (let k = 0; k < 4; k++) {
    const y = 0.5 - 0.1 * k;
    ball(body, brass, 0, y, chestDepth(0, y) + 0.016, 0.017, 0.017, 0.01);
  }
  tube(body, brass, 0.006, [0.01, 0.4, chestDepth(0, 0.4) + 0.022], [0.06, 0.335, chestDepth(0.06, 0.33) + 0.026], [0.12, 0.37, chestDepth(0.12, 0.37) + 0.028]);
  const thread = std(new T.Color(coat).lerp(new T.Color(0xffffff), 0.22), 0.8);
  for (const i of [-1, 1]) {
    // Pocket flaps, top stitching and sleeve seams.
    strip(body, 14, 4, facing)((x, v) => { const xx = i * (0.235 + 0.075 * x), y = 0.27 + 0.05 * v + 0.02 * x * i * -1 - 0.012 * (1 - v) * (1 - x * x); return [xx, y, chestDepth(xx, y) + 0.022]; });
    const seam = Array.from({ length: 14 }, (_, k) => { const v = k / 13, xx = i * (open(0.28 + 0.72 * v) + 0.1 * sin(PI * clamp(0.1 + 0.82 * v))), y = 0.31 + 0.52 * v; return [xx, y, chestDepth(xx, y) + 0.026]; });
    for (let k = 0; k < 13; k++) { const a = new V(...seam[k]).lerp(new V(...seam[k + 1]), 0.2), b = new V(...seam[k]).lerp(new V(...seam[k + 1]), 0.7); tube(body, thread, 0.0035, a.toArray(), a.clone().lerp(b, 0.5).toArray(), b.toArray()); }
    ball(body, brass, i * 0.235, 0.3, chestDepth(0.235, 0.3) + 0.03, 0.014, 0.014, 0.008);
  }
  mesh(body, new T.CylinderGeometry(0.175, 0.19, 0.16, 40), linen, 0, 0.86, 0.01);
  const silk = std(tie, 0.42);
  mesh(body, new T.TorusGeometry(0.182, 0.032, 12, 44), silk, 0, 0.83, 0.01).rotation.x = PI / 2;
  for (const i of [-1, 1]) {
    ball(body, silk, i * 0.075, 0.8, 0.245, 0.085, 0.052, 0.034).rotation.z = i * 0.28;
    ball(body, silk, i * 0.05, 0.725, 0.262, 0.035, 0.075, 0.018).rotation.z = i * 0.3;
  }
  ball(body, silk, 0, 0.8, 0.262, 0.034, 0.037, 0.032);
  if (!legs) return;
  mesh(body, new T.CylinderGeometry(0.33, 0.43, 0.52, 48, 1, true, 0.3, 2 * PI - 0.6), cloth(coat), 0, 0.0, -0.02).material.side = T.DoubleSide;
  const trousers = cloth(legs), boot = std(0x15121b, 0.28);
  for (const i of [-1, 1]) {
    mesh(body, new T.CapsuleGeometry(0.135, 0.52, 8, 24), trousers, i * 0.155, -0.26, 0);
    ball(body, boot, i * 0.16, -0.685, 0.07, 0.125, 0.075, 0.2);
  }
}

export function makeFigure(parent, look) {
  const { skin, blush = 0xe0624a, lip = 0xa8503f, lid = skin, iris = 0x8a4a1c, browInk, brow = 0.04, nose = [0.075, 0.058, 0.071], coat, cuff = 0xfff3df } = look;
  const root = group(parent), body = group(root), head = group(body, 0, 1.27, 0);
  const flesh = skinned(skin, 0.6), tip = skinned(new T.Color(skin).lerp(new T.Color(blush), 0.35), 0.5);
  dress(body, look);
  const face = makeFace(head, { skin, blush, lip });
  const eyes = makeEyes(head, { iris, browInk, lid: new T.Color(lid).lerp(new T.Color(blush), 0.07), brow });
  ball(head, tip, 0, -0.095, 0.53 + nose[2] * 0.35, ...nose);
  for (const i of [-1, 1]) {
    ball(head, tip, i * nose[0] * 0.68, -0.095 - nose[1] * 0.28, 0.53 + nose[2] * 0.12, nose[0] * 0.46, nose[1] * 0.5, nose[2] * 0.62);
    ball(head, flesh, i * 0.56, -0.063, 0.012, 0.115, 0.155, 0.08);
    ball(head, tip, i * 0.585, -0.068, 0.062, 0.066, 0.094, 0.034);
  }
  const arms = [-1, 1].map((i) => {
    const sleeve = softTube(body, cloth(coat)), link = group(body);
    mesh(link, new T.CylinderGeometry(0.088, 0.094, 0.07, 32), std(cuff, 0.8));
    ball(link, brass, 0, 0, 0.092, 0.014);
    const hand = group(body), sculpt = makeHand(hand, i, flesh, tip);
    return ({ at, turn = [0, 0, 0], elbow = 0.6, ...grip }) => {
      const s = new V(i * 0.29, 0.7, 0), w = new V(...at), d = w.clone().sub(s);
      const reach = Math.max(0.36, d.length() * 0.52), out = new V(i * elbow, -1, -0.4).projectOnPlane(d).normalize();
      const joint = s.clone().lerp(w, 0.5).addScaledVector(out, Math.sqrt(Math.max(0.004, reach ** 2 - d.lengthSq() / 4)));
      hand.position.copy(w);
      hand.rotation.set(...turn, "YXZ");
      const heel = new V(0, -0.1, 0).applyEuler(hand.rotation).add(w);
      const wrist = heel.clone().lerp(joint, 0.12);
      sleeve([new V(i * 0.16, 0.74, -0.01), s, joint, wrist], (k) => 0.142 - 0.04 * k);
      link.position.copy(wrist).lerp(heel, 0.45);
      link.quaternion.setFromUnitVectors(new V(0, 1, 0), heel.clone().sub(joint).normalize());
      sculpt(grip);
    };
  });
  const loose = [], seed = coat % 97, was = {};
  const step = (x) => { const k = Math.floor(x), h = (q) => ((sin(q * 91.7 + seed) * 4375.5) % 1); return h(k) + (h(k + 1) - h(k)) * ease((x - k) * 9); };
  return {
    root, body, head, flesh,
    // Things that trail behind the movement: hair, tassels, medals.
    dangle(object, gain = 1) { loose.push([object, gain, object.rotation.clone()]); return object; },
    pose({ x = 0, y = 0, z = 0, turn = 0, lean = 0, sway = 0, twist = 0, yaw = 0, pitch = 0, roll = 0, left, right, ...feeling }) {
      const t = clock.t, now = { x: x + sway * -1.2, y, tilt: roll + sway, nod: pitch + lean, turn: yaw + twist };
      if (clock.ghost) Object.assign(was, now);
      const lag = (k, most) => Math.max(-most, Math.min(most, now[k] - (was[k] ?? now[k])));
      const breath = sin(t * 2.3 + seed), rise = lag("y", 0.2);
      yaw += 0.012 * sin(t * 1.7 + seed) + 0.008 * sin(t * 3.9);
      roll += 0.009 * sin(t * 1.3 + seed * 2);
      feeling.gx = (feeling.gx ?? 0) + 0.07 * step(t * 1.6);
      feeling.gy = (feeling.gy ?? 0) + 0.05 * step(t * 1.3 + 9);
      root.position.set(x, y, z);
      root.rotation.y = turn;
      body.rotation.set(lean, twist, sway);
      body.scale.set(1 - 0.35 * rise, 1 + 0.006 * breath + 0.5 * rise, 1 + 0.012 * breath - 0.35 * rise);
      head.scale.set(1 - 0.2 * rise, 1 + 0.32 * rise, 1 - 0.2 * rise);
      head.rotation.set(pitch, yaw, roll, "YXZ");
      for (const [o, g, r] of loose) o.rotation.set(r.x - g * (0.5 * lag("nod", 0.3) - 0.6 * rise), r.y - g * 0.45 * lag("turn", 0.4), r.z - g * (0.6 * lag("tilt", 0.3) - 0.8 * lag("x", 0.25)) + 0.012 * g * sin(t * 2.1 + r.z * 7));
      head.position.z = 0.05 * (feeling.down ?? 0) - 0.05 * (feeling.shock ?? 0);
      // left and right are screen sides when the character faces the camera.
      arms[0](left ?? { at: [-0.42, 0.2, 0.22], turn: [0.4, 0, PI] });
      arms[1](right ?? { at: [0.42, 0.2, 0.22], turn: [0.4, 0, -PI] });
      eyes(feeling);
      face(feeling);
    },
  };
}

// A tapered lock that follows a curve of points, thickest near the root.
export function strand(head, ink, points, r, tip = 0.25) {
  softTube(head, hair(ink), 26, 20)(points.map((p) => new V(...p)), (k) => r * Math.min(1, 6 * k + 0.35) * (1 - (1 - tip) * k ** 2.2) * Math.sqrt(1 - k ** 14));
}

// Overlapping rounded locks. Each spot is x, y, z, width, height, depth, tilt.
export function locks(head, ink, spots) {
  return spots.map(([x, y, z, w, h, d, tilt = 0]) => {
    const lock = ball(head, ink, x, y, z, w, h, d);
    lock.rotation.z = tilt;
    return lock;
  });
}
