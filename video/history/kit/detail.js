// Dressing for the sets: fur, forests, mountain ranges, sparkling snow, goods, birds and floating dust.
import { clock, T, V, sin, cos, PI, clamp, ease, group, mesh, box, ball, tube, flat } from "./stage.js";
import { mergeGeometries } from "./node_modules/three/examples/jsm/utils/BufferGeometryUtils.js";
import { std, soft, brass, canvasTexture } from "./figure.js";
import { grain, glow } from "./props.js";

let seed = 77;
export const roll = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
const between = (a, b) => a + (b - a) * roll();
const time = { get value() { return clock.t; }, set value(_) {} };

// Bends anything thin in the breeze, more towards its tip.
function breezy(material, amount) {
  material.onBeforeCompile = (s) => {
    s.uniforms.time = time;
    s.vertexShader = "uniform float time;\n" + s.vertexShader.replace("#include <begin_vertex>", `#include <begin_vertex>
 #ifdef USE_INSTANCING
 vec4 root=instanceMatrix*vec4(0.,0.,0.,1.);
 #else
 vec4 root=vec4(0.);
 #endif
 transformed.x+=${amount.toFixed(3)}*position.y*position.y*sin(time*2.6+root.x*4.+root.z*5.+root.y*3.);`);
  };
  material.customProgramCacheKey = () => "breezy" + amount;
  return material;
}
// Paints each copy a slightly different shade.
export function tint(copies, spread = 0.12, warm = 0.05) {
  const c = new T.Color();
  for (let k = 0; k < copies.count; k++) { const n = 1 + spread * (2 * roll() - 1), w = warm * (2 * roll() - 1); copies.setColorAt(k, c.setRGB(n + w, n, n - w)); }
  return copies;
}

const tuft = new T.ConeGeometry(1, 1, 5, 3, true).translate(0, 0.5, 0);
{
  const p = tuft.attributes.position, n = tuft.attributes.normal, tones = [];
  for (let k = 0; k < p.count; k++) {
    const y = p.getY(k), v = new V(p.getX(k), 1.1, p.getZ(k)).normalize(), s = 0.5 + 0.72 * y;
    n.setXYZ(k, v.x, v.y, v.z);
    p.setX(k, p.getX(k) + 2.6 * y * y);
    tones.push(s, s, s);
  }
  tuft.setAttribute("color", new T.Float32BufferAttribute(tones, 3));
}
// The same hair without dark roots, for light coats.
const paleTuft = tuft.clone();
paleTuft.setAttribute("color", new T.Float32BufferAttribute(Array.from(tuft.attributes.color.array, (v) => 0.86 + 0.16 * v), 3));
// Fur over a set of ellipsoids [x, y, z, rx, ry, rz]. lay is the way the hair is brushed.
export function pelt(parent, color, count, lumps, { len = 0.09, width = 0.009, lay = [0, -0.6, 0], keep = () => true, pale = false } = {}) {
  const area = lumps.map(([, , , a, b, c]) => a * b + b * c + a * c), all = area.reduce((a, b) => a + b), spots = [];
  const inside = (p, own) => lumps.some(([x, y, z, a, b, c], j) => j !== own && ((p.x - x) / a) ** 2 + ((p.y - y) / b) ** 2 + ((p.z - z) / c) ** 2 < 0.9);
  for (let tries = 0; spots.length < count && tries < count * 6; tries++) {
    let pick = roll() * all, j = 0;
    while (pick > area[j] && j < lumps.length - 1) pick -= area[j++];
    const [x, y, z, a, b, c] = lumps[j], u = 2 * roll() - 1, w = roll() * 2 * PI, r = Math.sqrt(1 - u * u);
    const n = new V(r * cos(w), u, r * sin(w)), p = new V(x + n.x * a, y + n.y * b, z + n.z * c);
    n.set(n.x / a, n.y / b, n.z / c).normalize();
    if (!inside(p, j) && keep(p, n)) spots.push([p, n]);
  }
  const m = new T.InstancedMesh(pale ? paleTuft : tuft, breezy(std(color, 0.78, { vertexColors: true, side: T.DoubleSide }), 0.5), spots.length);
  const M = new T.Matrix4(), q = new T.Quaternion(), twist = new T.Quaternion(), up = new V(0, 1, 0), brush = new V(...lay);
  spots.forEach(([p, n], k) => {
    const d = n.clone().add(brush).add(new V(between(-0.22, 0.22), between(-0.22, 0.22), between(-0.22, 0.22))).normalize();
    const s = len * between(0.65, 1.25);
    q.setFromUnitVectors(up, d).multiply(twist.setFromAxisAngle(up, roll() * 6.3));
    m.setMatrixAt(k, M.compose(p.addScaledVector(n, -0.12 * len), q, new V(width, s, width)));
  });
  tint(m, 0.16, 0.03);
  m.castShadow = m.receiveShadow = true;
  m.frustumCulled = false;
  parent.add(m);
  return m;
}

const hash = (x, y) => { const s = sin(x * 127.1 + y * 311.7) * 43758.5453; return s - Math.floor(s); };
const noise = (x, y) => { const i = Math.floor(x), j = Math.floor(y), u = ease(x - i), v = ease(y - j); return (hash(i, j) * (1 - u) + hash(i + 1, j) * u) * (1 - v) + (hash(i, j + 1) * (1 - u) + hash(i + 1, j + 1) * u) * v; };
const ridges = (x, y) => { let a = 0, w = 0.55, f = 1, last = 1; for (let k = 0; k < 6; k++) { const r = (1 - Math.abs(2 * noise(x * f + 9.2 * k, y * f - 4.7 * k) - 1)) ** 2; a += r * w * last; last = 0.35 + 0.65 * r; f *= 2.07; w *= 0.5; } return a; };
// A mountain range with ridges, snow on the gentle slopes and bare rock on the steep ones.
export function range(world, { x = 0, z = -30, width = 70, depth = 22, height = 9, rock = 0x66759c, snow = 0xf6f9ff, y = -0.4, shift = 0, scale = 0.13 } = {}) {
  const g = new T.PlaneGeometry(width, depth, 420, 130).rotateX(-PI / 2), p = g.attributes.position;
  for (let k = 0; k < p.count; k++) {
    const u = p.getX(k), v = p.getZ(k), edge = sin(PI * clamp(v / depth + 0.5)) ** 0.8;
    p.setY(k, height * edge * (0.12 + 1.25 * ridges(u * scale + shift, v * scale + shift * 1.7)));
  }
  g.computeVertexNormals();
  const n = g.attributes.normal, tones = [], white = new T.Color(snow), stone = new T.Color(rock), dark = stone.clone().multiplyScalar(0.62), c = new T.Color();
  for (let k = 0; k < p.count; k++) {
    const u = p.getX(k), v = p.getZ(k), h = p.getY(k) / height, grit = noise(u * 2.2, v * 2.2 + p.getY(k) * 3);
    c.copy(stone).lerp(dark, grit).lerp(white, ease((n.getY(k) - 0.62 + 0.25 * (grit - 0.5) + 0.55 * h) / 0.34));
    c.toArray(tones, k * 3);
  }
  g.setAttribute("color", new T.Float32BufferAttribute(tones, 3));
  const m = mesh(world, g, std(0xffffff, 0.9, { vertexColors: true }), x, y, z);
  m.castShadow = false;
  return m;
}

const crumbs = canvasTexture(512, 512, (g) => {
  g.fillStyle = "#808080";
  g.fillRect(0, 0, 512, 512);
  for (let k = 0; k < 5200; k++) {
    const x = roll() * 512, y = roll() * 512, r = 0.6 + 5 * roll() ** 4 * 2, v = Math.floor(90 + 90 * roll());
    g.fillStyle = `rgba(${v},${v},${v},.35)`;
    for (const [a, b] of [[0, 0], [512, 0], [0, 512]]) { g.beginPath(); g.arc(x - a, y - b, r, 0, 7); g.fill(); }
  }
}, false);
// Snow with a soft crumbly surface and points of light that wink as the camera moves.
export function snowSkin(color = 0xf4f8ff, repeat = 14) {
  const bump = crumbs.clone();
  bump.repeat.set(repeat, repeat);
  const m = std(color, 0.86, { bumpMap: bump, bumpScale: 2.2 });
  m.onBeforeCompile = (s) => {
    s.uniforms.time = time;
    s.vertexShader = "varying vec3 spot;\n" + s.vertexShader.replace("#include <begin_vertex>", "#include <begin_vertex>\nspot=(modelMatrix*vec4(position,1.)).xyz;");
    s.fragmentShader = "varying vec3 spot;uniform float time;\n" + grain + "\n" + s.fragmentShader.replace("#include <opaque_fragment>", `
 vec2 cell=(spot.xz+spot.y*.7)*38.;float pick=hash(floor(cell)),away=distance(cameraPosition,spot);
 float wink=pow(.5+.5*sin(pick*913.+dot(cameraPosition,vec3(23.,31.,19.))+time*1.7),10.);
 outgoingLight+=vec3(1.,.98,.94)*step(.93,pick)*wink*smoothstep(.3,.05,length(fract(cell)-.5))*smoothstep(13.,3.,away)*.9;
 #include <opaque_fragment>`);
  };
  m.customProgramCacheKey = () => "sparkle";
  return m;
}

// One fir with jagged, snow-laden boughs.
const fir = (() => {
  const parts = [], green = new T.Color(0x2f6b50), deep = new T.Color(0x173f38), white = new T.Color(0xf4f9ff), bark = new T.Color(0x5b3a28), c = new T.Color();
  const paint = (g, tone) => { const a = []; for (let k = 0; k < g.attributes.position.count; k++) tone(k, g.attributes.position).toArray(a, k * 3); g.setAttribute("color", new T.Float32BufferAttribute(a, 3)); parts.push(g.index ? g.toNonIndexed() : g); };
  paint(new T.CylinderGeometry(0.03, 0.055, 0.4, 8).translate(0, 0.18, 0), () => bark);
  for (let j = 0; j < 8; j++) {
    const v = j / 8, r = 0.36 * (1 - v) ** 0.85 + 0.03, y = 0.2 + 0.78 * v, g = new T.ConeGeometry(r, 0.26 - 0.1 * v, 26, 3, true).translate(0, y + 0.08, 0), p = g.attributes.position, top = y + 0.21 - 0.05 * v;
    for (let k = 0; k < p.count; k++) { const x = p.getX(k), z = p.getZ(k), out = Math.hypot(x, z) / r, a = Math.round((Math.atan2(z, x) / (2 * PI)) * 26), tooth = a % 2 ? 1 : -1; const f = 1 + 0.17 * tooth * out + 0.1 * sin(a * 3 + j) * out; p.setXYZ(k, x * f, p.getY(k) - 0.05 * out * out - 0.022 * tooth * out, z * f); }
    g.computeVertexNormals();
    paint(g, (k, q) => { const out = Math.hypot(q.getX(k), q.getZ(k)) / r, a = Math.atan2(q.getZ(k), q.getX(k)); return c.copy(deep).lerp(green, out).lerp(white, ease((0.34 + 0.34 * sin(a * 4 + j * 2) - Math.abs(out - 0.55) * 1.3) * 1.6)); });
  }
  const g = mergeGeometries(parts.map((q) => { const e = q.clone(); e.deleteAttribute("uv"); return e; }));
  return g;
})();
// spots are [x, z, height]
export function forest(world, spots, y = 0) {
  const m = new T.InstancedMesh(fir, breezy(std(0xffffff, 0.85, { vertexColors: true, side: T.DoubleSide }), 0.03), spots.length), M = new T.Matrix4(), q = new T.Quaternion(), up = new V(0, 1, 0);
  spots.forEach(([x, z, h, yy = y], k) => m.setMatrixAt(k, M.compose(new V(x, yy - 0.03, z), q.setFromAxisAngle(up, roll() * 6.3), new V(h * between(0.85, 1.1), h, h * between(0.85, 1.1)))));
  tint(m, 0.12, 0.04);
  m.castShadow = m.receiveShadow = true;
  m.frustumCulled = false;
  world.add(m);
  return m;
}
export const woods = (n, [x0, x1], [z0, z1], [h0, h1], gap = 0) => Array.from({ length: n }, () => { let x; do x = between(x0, x1); while (Math.abs(x) < gap); return [x, between(z0, z1), between(h0, h1)]; });

// Boulders, capped with snow when frost is above 0. spots are [x, y, z, size].
export function rocks(world, spots, color = 0x7b8296, frost = 1) {
  const g = new T.IcosahedronGeometry(1, 5), p = g.attributes.position, tones = [], stone = new T.Color(color), white = new T.Color(0xf6faff), c = new T.Color();
  for (let k = 0; k < p.count; k++) { const v = new V().fromBufferAttribute(p, k), n = 0.72 + 0.5 * noise(v.x * 1.7 + 5, v.y * 1.7 + v.z * 1.3 + 9) + 0.1 * noise(v.x * 6, v.z * 6 + v.y * 5); p.setXYZ(k, v.x * n, v.y * n * 0.72, v.z * n); }
  g.computeVertexNormals();
  for (let k = 0; k < p.count; k++) c.copy(stone).multiplyScalar(0.75 + 0.45 * noise(p.getX(k) * 7, p.getZ(k) * 7 + p.getY(k) * 6)).lerp(white, frost * ease((g.attributes.normal.getY(k) - 0.45) / 0.2)).toArray(tones, k * 3);
  g.setAttribute("color", new T.Float32BufferAttribute(tones, 3));
  const m = new T.InstancedMesh(g, std(0xffffff, 0.75, { vertexColors: true, bumpMap: crumbs, bumpScale: 1.5 }), spots.length), M = new T.Matrix4(), q = new T.Quaternion();
  spots.forEach(([x, y, z, s], k) => m.setMatrixAt(k, M.compose(new V(x, y, z), q.setFromAxisAngle(new V(0, 1, 0), roll() * 6.3), new V(s * between(0.8, 1.3), s, s * between(0.8, 1.2)))));
  tint(m, 0.1, 0.03);
  m.castShadow = m.receiveShadow = true;
  m.frustumCulled = false;
  world.add(m);
  return m;
}
// Dry stalks poking out of the snow, or reeds.
export function stalks(world, spots, color = 0xb99a63, len = 0.3) {
  const n = 9, m = new T.InstancedMesh(tuft, breezy(std(color, 0.85, { vertexColors: true, side: T.DoubleSide }), 0.9), spots.length * n), M = new T.Matrix4(), q = new T.Quaternion();
  spots.forEach(([x, z, y = 0], j) => { for (let k = 0; k < n; k++) m.setMatrixAt(j * n + k, M.compose(new V(x + between(-0.05, 0.05), y - 0.02, z + between(-0.05, 0.05)), q.setFromEuler(new T.Euler(between(-0.4, 0.4), roll() * 6, between(-0.4, 0.4))), new V(0.008, len * between(0.5, 1.2), 0.008))); });
  tint(m, 0.2, 0.05);
  m.castShadow = true;
  m.frustumCulled = false;
  world.add(m);
  return m;
}

const wisps = [0, 1, 2].map(() => canvasTexture(192, 192, (g) => {
  for (let k = 0; k < 70; k++) { const a = roll() * 6.3, d = 52 * Math.sqrt(roll()), x = 96 + d * cos(a), y = 96 + d * sin(a), r = 14 + 26 * roll() * (1 - d / 90), q = g.createRadialGradient(x, y, 0, x, y, r), v = Math.floor(205 + 50 * (1 - y / 192)); q.addColorStop(0, `rgba(${v},${v},${v},.24)`); q.addColorStop(1, `rgba(${v},${v},${v},0)`); g.fillStyle = q; g.fillRect(0, 0, 192, 192); }
}));
// Smoke, steam and frost. place(k) returns x, y, z and size, as for puffs.
export function vapour(parent, color, n, opacity = 0.6) {
  const all = Array.from({ length: n }, (_, k) => { const s = new T.Sprite(new T.SpriteMaterial({ map: wisps[k % 3], color, opacity, transparent: true, depthWrite: false })); s.material.rotation = k * 2.4; parent.add(s); return s; });
  return (place) => all.forEach((s, k) => { const [x, y, z, size] = place(k); s.visible = size > 0.001; s.position.set(x, y, z); s.scale.setScalar(Math.max(0.001, size * 3.1)); s.material.rotation = k * 2.4 + 0.25 * clock.t * (k % 2 ? 1 : -1); });
}
// Dust hanging in lamplight, or embers when rise is above 0.
export function motes(world, count, [x, y, z], [w, h, d], color = 0xffdca0, size = 0.016, rise = 0) {
  const at = Array.from({ length: count }, () => [roll(), roll(), roll(), roll()]), list = at.map(() => glow(world, 0, 0, 0, size, color, 0.5));
  return () => {
    const t = clock.t;
    list.forEach((s, k) => { const [a, b, c, e] = at[k], u = (b + t * rise * (0.5 + e)) % 1; s.position.set(x + w * (a - 0.5) + 0.12 * sin(t * (0.3 + e * 0.4) + k), y + h * (u - 0.5) + (rise ? 0 : 0.09 * sin(t * 0.37 + k * 2)), z + d * (c - 0.5)); s.material.opacity = (0.25 + 0.4 * (0.5 + 0.5 * sin(t * (0.9 + e) + k * 3))) * (rise ? sin(PI * u) : 1); s.scale.setScalar(size * (0.6 + 1.2 * e)); });
  };
}
const flameShape = new T.LatheGeometry([[0, 0], [0.55, 0.12], [0.8, 0.4], [0.62, 0.8], [0.28, 1.25], [0, 1.7]].map((p) => new T.Vector2(...p)), 18);
export function candle(parent, x, y, z, height = 0.26, stick = brass) {
  const c = group(parent, x, y, z);
  mesh(c, new T.CylinderGeometry(0.1, 0.12, 0.025, 32), stick, 0, 0.013, 0);
  mesh(c, new T.TorusGeometry(0.1, 0.01, 8, 32), stick, 0, 0.03, 0).rotation.x = PI / 2;
  mesh(c, new T.CylinderGeometry(0.03, 0.045, 0.1, 20), stick, 0, 0.07, 0);
  mesh(c, new T.CylinderGeometry(0.034, 0.036, height, 20), soft(0xfff3da, 0.5, 0xffc27a, 0.8), 0, 0.12 + height / 2, 0);
  for (let k = 0; k < 6; k++) ball(c, 0xfff3da, 0.034 * sin(k * 1.9), 0.11 + height * between(0.45, 0.98), 0.034 * cos(k * 1.9), 0.009, between(0.02, 0.05), 0.009);
  const f = mesh(c, flameShape, new T.MeshBasicMaterial({ color: new T.Color(0xffd27a).multiplyScalar(1.5) }), 0, 0.125 + height, 0), g = glow(c, 0, 0.17 + height, 0.02, 0.75, 0xff9f45, 0.55);
  f.castShadow = f.receiveShadow = false;
  return () => { const t = clock.t + x * 9; f.scale.set(0.02, 0.043 + 0.006 * sin(t * 13) + 0.004 * sin(t * 23), 0.02); f.rotation.z = 0.12 * sin(t * 5.1) + 0.06 * sin(t * 11); g.material.opacity = 0.5 + 0.08 * sin(t * 13); };
}

// Birds. where(k, t) returns x, y, z, heading and how hard it flaps.
export function birds(world, count, where, { wing = 0xffffff, tip = 0x3b4256, size = 0.16 } = {}) {
  const shape = (i) => { const g = new T.PlaneGeometry(1, 0.42, 8, 2).translate(0.5, 0, 0).rotateX(-PI / 2), p = g.attributes.position, tones = [], a = new T.Color(wing), b = new T.Color(tip), c = new T.Color(); for (let k = 0; k < p.count; k++) { const x = p.getX(k); p.setXYZ(k, i * x, 0.16 * sin(PI * x), p.getZ(k) * (1 - 0.75 * x) + 0.35 * x * x); c.copy(a).lerp(b, clamp((x - 0.7) * 5)).toArray(tones, k * 3); } g.setAttribute("color", new T.Float32BufferAttribute(tones, 3)); g.computeVertexNormals(); return g; };
  const skin = std(0xffffff, 0.8, { vertexColors: true, side: T.DoubleSide }), plume = std(wing, 0.8), flock = Array.from({ length: count }, () => { const b = group(world); b.scale.setScalar(size); ball(b, plume, 0, 0, 0, 0.16, 0.14, 0.42); ball(b, plume, 0, 0.08, -0.42, 0.12); mesh(b, new T.ConeGeometry(0.045, 0.16, 8), std(0xf2a53a, 0.5), 0, 0.07, -0.58).rotation.x = -PI / 2; return { b, w: [-1, 1].map((i) => mesh(b, shape(i), skin)) }; });
  return (t = clock.t) => flock.forEach(({ b, w }, k) => { const [x, y, z, turn = 0, flap = 1] = where(k, t); b.position.set(x, y, z); b.rotation.set(0, turn, 0.2 * sin(t * 1.3 + k)); w.forEach((m, j) => (m.rotation.z = (j ? 1 : -1) * (0.1 + 0.6 * flap * sin(t * 9 + k * 2)))); });
}

export function makeHusky(world) {
  const o = group(world), grey = 0x6d7690, white = 0xfaf6ee, skin = std(0x515a72, 0.9), pale = std(0xf6f1e8, 0.9), dark = std(0x17141c, 0.2);
  const chest = [0, 0.42, 0.02, 0.21, 0.3, 0.2], rump = [0, 0.24, -0.2, 0.24, 0.24, 0.26];
  for (const l of [chest, rump]) ball(o, skin, ...l);
  ball(o, pale, 0, 0.4, 0.08, 0.17, 0.27, 0.17);
  pelt(o, grey, 1900, [chest, rump], { len: 0.085, lay: [0, -0.7, -0.3], keep: (p) => p.z < 0.1 });
  pelt(o, white, 900, [[0, 0.4, 0.08, 0.175, 0.28, 0.175]], { len: 0.1, lay: [0, -0.8, 0.1], pale: true, keep: (p) => p.z > 0.09 });
  for (const i of [-1, 1]) { mesh(o, new T.CapsuleGeometry(0.052, 0.27, 8, 16), pale, i * 0.1, 0.19, 0.16); ball(o, pale, i * 0.1, 0.035, 0.2, 0.066, 0.045, 0.09); ball(o, pale, i * 0.2, 0.035, 0.02, 0.066, 0.045, 0.11); }
  const tail = group(o, 0, 0.3, -0.42), curl = Array.from({ length: 6 }, (_, k) => [0, 0.09 + 0.075 * k, -0.06 - 0.05 * sin(k * 0.8) + 0.02 * k, 0.07, 0.07, 0.07]);
  pelt(tail, grey, 700, curl, { len: 0.1, lay: [0, 0.7, 0] });
  const head = group(o, 0, 0.8, 0.06), skull = [0, 0, 0, 0.2, 0.185, 0.18];
  ball(head, skin, ...skull); ball(head, pale, 0, -0.045, 0.09, 0.165, 0.12, 0.13); ball(head, pale, 0, -0.055, 0.2, 0.082, 0.066, 0.115); ball(head, dark, 0, -0.022, 0.305, 0.034, 0.026, 0.024);
  pelt(head, grey, 700, [skull], { len: 0.05, lay: [0, 0.1, -0.8], keep: (p) => p.z < 0.07 || p.y > 0.09 });
  pelt(head, white, 420, [[0, -0.045, 0.09, 0.168, 0.123, 0.13]], { len: 0.05, lay: [0, -0.4, -0.5], pale: true, keep: (p) => p.z < 0.17 && p.y < 0.03 });
  for (const i of [-1, 1]) {
    const ear = mesh(head, new T.ConeGeometry(0.07, 0.16, 20), skin, i * 0.115, 0.205, -0.02); ear.rotation.z = -i * 0.2; ear.scale.z = 0.55;
    const pink = mesh(head, new T.ConeGeometry(0.042, 0.11, 16), std(0xe8a59a, 0.7), i * 0.115, 0.195, 0.012); pink.rotation.z = -i * 0.2; pink.scale.z = 0.4;
    ball(head, pale, i * 0.075, 0.085, 0.148, 0.026, 0.018, 0.02);
  }
  const eyes = [-1, 1].map((i) => { const e = group(head, i * 0.075, 0.03, 0.163); ball(e, dark, 0, 0, 0, 0.032, 0.036, 0.02); ball(e, std(0x7fc4ee, 0.15), 0, 0, 0.01, 0.022, 0.026, 0.014); ball(e, dark, 0, 0, 0.018, 0.012, 0.014, 0.01); ball(e, flat(0xffffff), -0.009, 0.012, 0.024, 0.006); return e; });
  const jaw = group(head, 0, -0.095, 0.12); ball(jaw, pale, 0, 0, 0.07, 0.055, 0.026, 0.09); ball(jaw, std(0xe8606a, 0.4), 0, 0.016, 0.1, 0.034, 0.014, 0.085);
  // howl is 0 to 1.
  return { o, head, pose(t, { howl = 0, yaw = 0, blink = 0 } = {}) {
    head.rotation.set(-0.85 * howl + 0.04 * sin(t * 2), yaw * (1 - howl), 0.08 * sin(t * 1.4) * (1 - howl), "YXZ");
    jaw.rotation.x = 0.16 + 0.05 * sin(t * 15) * (1 - howl) + 0.4 * howl;
    tail.rotation.z = 0.5 * sin(t * 13);
    eyes.forEach((e) => (e.scale.y = Math.max(0.1, 1 - blink - 0.8 * howl)));
    o.scale.set(1, 1 + 0.012 * sin(t * 11), 1);
  } };
}

// Goods for shelves. Each returns its group, standing on y.
const glass = (color, opacity = 0.32) => new T.MeshPhysicalMaterial({ color, roughness: 0.06, transparent: true, opacity, clearcoat: 1, depthWrite: false });
const tag = (color, ink, words) => std(0xffffff, 0.7, { map: canvasTexture(128, 128, (g) => { g.fillStyle = color; g.fillRect(0, 0, 128, 128); g.strokeStyle = g.fillStyle = ink; g.lineWidth = 5; g.strokeRect(9, 9, 110, 110); g.font = "700 40px v"; g.textAlign = "center"; g.textBaseline = "middle"; g.fillText(words, 64, 50, 96); g.fillRect(28, 82, 72, 6); g.fillRect(40, 96, 48, 5); }) });
export const goods = {
  jar(p, x, y, z, sweets, s = 1) {
    const j = group(p, x, y, z); j.scale.setScalar(s);
    const m = new T.InstancedMesh(new T.SphereGeometry(0.03, 12, 9), std(0xffffff, 0.25), 90), M = new T.Matrix4(), c = new T.Color();
    for (let k = 0; k < 90; k++) { const a = roll() * 6.3, r = 0.098 * Math.sqrt(roll()); m.setMatrixAt(k, M.makeTranslation(r * sin(a), 0.03 + 0.0024 * k, r * cos(a))); m.setColorAt(k, c.set(sweets[k % sweets.length])); }
    j.add(m); m.castShadow = true;
    mesh(j, new T.CylinderGeometry(0.135, 0.135, 0.3, 32), glass(0xe8f6ff), 0, 0.155, 0).castShadow = false;
    mesh(j, new T.CylinderGeometry(0.115, 0.125, 0.04, 32), brass, 0, 0.32, 0); ball(j, brass, 0, 0.355, 0, 0.028);
    return j;
  },
  tin(p, x, y, z, bg, ink, words, s = 1) {
    const g = group(p, x, y, z); g.scale.setScalar(s);
    box(g, std(new T.Color(bg).getHex(), 0.4), 0, 0.17, 0, 0.27, 0.34, 0.2, 0.025); box(g, std(new T.Color(bg).multiplyScalar(0.7).getHex(), 0.35), 0, 0.345, 0, 0.28, 0.04, 0.21, 0.015);
    mesh(g, new T.PlaneGeometry(0.21, 0.23), tag("#fbeecb", ink, words), 0, 0.17, 0.102);
    return g;
  },
  books(p, x, y, z, n, lean = 0) {
    let at = x;
    for (let k = 0; k < n; k++) { const w = between(0.045, 0.085), h = between(0.26, 0.38), g = group(p, at + w / 2, y, z); g.rotation.z = k === n - 1 ? lean : 0; box(g, std([0x7a2836, 0x2f5a52, 0x2e4470, 0x8a5a2c, 0x4a2f52][Math.floor(roll() * 5)], 0.6), 0, h / 2, 0, w, h, 0.22, 0.01); for (const v of [0.18, 0.8]) box(g, brass, 0, h * v, 0.112, w * 0.98, 0.012, 0.004, 0.001); at += w + 0.004; }
  },
  bagels(p, x, y, z, n = 6) {
    // Rings of bread on a string.
    const g = group(p, x, y, z), crust = soft(0xd08a42, 0.5, 0xffd9a0, 0.5);
    tube(g, 0x8a6a44, 0.006, [-0.3, 0, 0], [0, -0.2, 0.02], [0.3, 0, 0]);
    for (let k = 0; k < n; k++) { const u = (k / (n - 1)) * 1.7 - 0.85, m = mesh(g, new T.TorusGeometry(0.055, 0.024, 12, 26), crust, 0.3 * u, -0.2 * (1 - u * u) - 0.05, 0.02); m.rotation.set(between(-0.3, 0.3), between(0.5, 1.2) * (k % 2 ? 1 : -1), 0); }
    return g;
  },
  teapot(p, x, y, z, color, s = 1) {
    const g = group(p, x, y, z), m = std(color, 0.16), dot = std(0xffd36a, 0.3); g.scale.setScalar(s);
    ball(g, m, 0, 0.13, 0, 0.15, 0.125, 0.15); mesh(g, new T.CylinderGeometry(0.075, 0.09, 0.02, 28), m, 0, 0.01, 0); ball(g, m, 0, 0.25, 0, 0.075, 0.03, 0.075); ball(g, dot, 0, 0.285, 0, 0.02);
    tube(g, m, 0.024, [0.12, 0.1, 0], [0.2, 0.14, 0], [0.24, 0.23, 0]); mesh(g, new T.TorusGeometry(0.065, 0.013, 10, 26), m, -0.17, 0.14, 0);
    for (let k = 0; k < 7; k++) { const a = -1.1 + 0.37 * k; ball(g, dot, 0.146 * sin(a), 0.13 + 0.03 * sin(k * 2.4), 0.146 * cos(a), 0.012, 0.012, 0.005); }
    return g;
  },
  scales(p, x, y, z, s = 1) {
    const g = group(p, x, y, z); g.scale.setScalar(s);
    mesh(g, new T.CylinderGeometry(0.11, 0.14, 0.04, 36), brass, 0, 0.02, 0); mesh(g, new T.CylinderGeometry(0.016, 0.026, 0.56, 16), brass, 0, 0.3, 0); ball(g, brass, 0, 0.6, 0, 0.032);
    const beam = group(g, 0, 0.55, 0); tube(beam, brass, 0.012, [-0.28, 0, 0], [0, 0.035, 0], [0.28, 0, 0]);
    const pans = [-1, 1].map((i) => { const h = group(beam, i * 0.28, 0, 0); for (let k = 0; k < 3; k++) { const a = k * 2.1; tube(h, brass, 0.003, [0, 0, 0], [0.05 * sin(a), -0.14, 0.05 * cos(a)], [0.1 * sin(a), -0.27, 0.1 * cos(a)]); } const b = mesh(h, new T.SphereGeometry(0.115, 30, 12, 0, 2 * PI, 2.1, 1.05), std(0xffc65c, 0.25, { metalness: 0.4, side: T.DoubleSide }), 0, -0.21, 0); return h; });
    return () => { const a = 0.12 * sin(clock.t * 1.9) + 0.04 * sin(clock.t * 4.3); beam.rotation.z = a; pans.forEach((h) => (h.rotation.z = -a)); };
  },
};
