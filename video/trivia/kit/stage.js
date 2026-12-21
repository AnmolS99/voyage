import * as T from "three";
import { RoundedBoxGeometry } from "./node_modules/three/examples/jsm/geometries/RoundedBoxGeometry.js";
await document.fonts.load("700 80px v");
const W = 1080,
  H = 1920,
  canvas = document.createElement("canvas"),
  ctx = canvas.getContext("2d");
canvas.width = W;
canvas.height = H;
const R = new T.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true });
R.setSize(W, H);
R.shadowMap.enabled = true;
R.shadowMap.type = T.PCFSoftShadowMap;
const cam = new T.PerspectiveCamera(47, W / H, 0.04, 250),
  { sin, cos, PI } = Math,
  V = T.Vector3;
const clamp = (x) => Math.max(0, Math.min(x, 1)),
  ease = (x) => clamp(x) ** 2 * (3 - 2 * clamp(x));
let seed = 369;
const rand = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
function add(p, o, x = 0, y = 0, z = 0) {
  p.add(o);
  o.position.set(x, y, z);
  return o;
}
const group = (p, ...a) => add(p, new T.Group(), ...a);
function mesh(p, g, c, ...a) {
  let m = add(
    p,
    new T.Mesh(
      g,
      c.isMaterial
        ? c
        : new T.MeshStandardMaterial({ color: c, roughness: 0.54 }),
    ),
    ...a,
  );
  m.castShadow = m.receiveShadow = true;
  return m;
}
const box = (p, c, x, y, z, w, h, d, r = 0.025) =>
  mesh(p, new RoundedBoxGeometry(w, h, d, 2, r), c, x, y, z);
function ball(p, c, x, y, z, w, h = w, d = w) {
  let m = mesh(p, new T.SphereGeometry(1, 28, 20), c, x, y, z);
  m.scale.set(w, h, d);
  return m;
}
function tube(p, c, r, ...pts) {
  return mesh(
    p,
    new T.TubeGeometry(
      new T.CatmullRomCurve3(pts.map((a) => new V(...a))),
      Math.max(8, pts.length * 3),
      r,
      8,
    ),
    c,
  );
}
const flat = (color) => new T.MeshBasicMaterial({ color }),
  ink = 0x10162a,
  milk = 0xfff5df,
  gold = 0xffb126,
  red = 0xea4028,
  blue = 0x193356;
function scene(bg) {
  let s = new T.Scene();
  s.background = new T.Color(bg);
  s.add(new T.HemisphereLight(0xfff6ed, 0xa8b5e8, 1.46));
  let l = add(s, new T.DirectionalLight(0xffd198, 2.55), 5, 7, 3);
  l.castShadow = true;
  l.shadow.mapSize.set(1536, 1536);
  Object.assign(l.shadow.camera, { left: -5, right: 5, top: 5, bottom: -5 });
  l.shadow.normalBias = 0.006;
  add(s, new T.DirectionalLight(0x99daff, 2.3), -3, 3, -5);
  return s;
}
const axis = new V(0, 1, 0);
function limb(part, a, b) {
  part.position.lerpVectors(a, b, 0.5);
  part.scale.y = a.distanceTo(b) / 2 + 0.077;
  part.quaternion.setFromUnitVectors(axis, b.clone().sub(a).normalize());
}
const hold = (t, a, b, r = 0.36) => ease((t - a) / r) * (1 - ease((t - b) / r));
// Each strip follows the changing contours of the upper and lower lids or lips.
function strip(parent, cols, rows, material) {
  const g = new T.PlaneGeometry(1, 1, cols, rows);
  const o = mesh(parent, g, material);
  o.frustumCulled = false;
  o.castShadow = false;
  o.material.side = T.DoubleSide;
  const p = g.attributes.position;
  return (fn) => {
    for (let k = 0; k < p.count; k++) {
      const x = (2 * (k % (cols + 1))) / cols - 1,
        y = 1 - Math.floor(k / (cols + 1)) / rows;
      p.setXYZ(k, ...fn(x, y));
    }
    p.needsUpdate = true;
    g.computeVertexNormals();
  };
}
function camera(x, y, z, b, c, d) {
  cam.position.set(x, y, z);
  cam.lookAt(b, c, d);
}
function dolly(t, path) {
  let k = path.findIndex((r) => r[0] > t) - 1;
  let [prev, a, b, next] = path.slice(k - 1, k + 3),
    d = b[0] - a[0],
    u = clamp((t - a[0]) / d);
  let [x, y, z, bx, by, bz, roll] = a
    .map(
      (v, i) =>
        v +
        (b[i] - v) * ease(u) +
        d *
          u *
          (1 - u) *
          (((1 - u) * (b[i] - prev[i])) / (b[0] - prev[0]) -
            (u * (next[i] - v)) / (next[0] - a[0])),
    )
    .slice(1);
  camera(x, y, z, bx, by, bz);
  cam.rotateZ((roll * PI) / 180);
}

function text(s, y, size = 88, color = "white", x = 540) {
  if (ctx.globalAlpha > 0) window.frameText?.push(String(s));
  ctx.font = "700 " + size + "px v";
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  ctx.lineJoin = "round";
  ctx.strokeStyle = "#0a0e1c";
  ctx.lineWidth = size * 0.155;
  ctx.shadowColor = "#0009";
  ctx.shadowBlur = 14;
  ctx.shadowOffsetY = 7;
  ctx.strokeText(s, x, y, 928);
  ctx.shadowColor = "transparent";
  ctx.fillStyle = color;
  ctx.fillText(s, x, y, 928);
}
const wordmark = new Image();
wordmark.src = "voyage-wordmark.png";
await wordmark.decode();
const focusPass = new T.Scene(),
  screenCam = new T.OrthographicCamera(-1, 1, 1, -1, 0, 1);
const plate = new T.WebGLRenderTarget(W, H, {
  type: T.HalfFloatType,
  samples: 4,
  depthTexture: new T.DepthTexture(W, H),
});
const grade = new T.ShaderMaterial({
  uniforms: {
    colorMap: { value: plate.texture },
    depthMap: { value: plate.depthTexture },
    focus: { value: 4 },
    aperture: { value: 1 },
  },
  vertexShader: `varying vec2 st; void main(){st=uv;gl_Position=vec4(position.xy,0.,1.);}`,
  fragmentShader: `varying vec2 st;uniform sampler2D colorMap,depthMap;uniform float focus,aperture;
 float distanceAt(vec2 p){float z=texture2D(depthMap,p).r;return .04*250./(250.-z*(250.-.04));}
 float coc(float z){return min(11.,aperture*abs(1.-focus/z));}
 void main(){
 float z=distanceAt(st);float radius=coc(z);
 vec3 col=texture2D(colorMap,st).rgb;
 float wt=1.;
 vec2 v=vec2(1.,0.);
 vec3 glow=vec3(0.);
 for(int i=0;i<24;i++){
 v=mat2(-.73737,.67549,-.67549,-.73737)*v;
 float f=sqrt((float(i)+.5)/24.);
 vec2 uv=st+v*f*radius/vec2(1080,1920);
 float sampleZ=distanceAt(uv);
 float weight=smoothstep(-.2,.4,sampleZ-z+.19)+.03;
 vec3 src=texture2D(colorMap,uv).rgb;
 col+=src*weight;wt+=weight;
 glow+=max(texture2D(colorMap,st+v*f*f*34./vec2(1080,1920)).rgb-.9,0.);
 }
 col=col/wt+glow*.008;
 col=col*vec3(1.033,1.,.991)+vec3(.001,.0015,.004);
 col=mix(col,.76+.24*(1.-exp(-(col-.76)*4.)),step(.76,col));
 gl_FragColor=vec4(col,1.);
 #include <colorspace_fragment>
 }`,
});
focusPass.add(new T.Mesh(new T.PlaneGeometry(2, 2), grade));
function expose(sea, head, offset = 0.46, aperture) {
  const dist = cam.position.distanceTo(head.getWorldPosition(new V()));
  grade.uniforms.focus.value = dist - offset;
  grade.uniforms.aperture.value =
    aperture ?? 1.24 + 6.4 * (1 - ease((dist - 2.75) / 4));
  R.setRenderTarget(plate);
  R.render(sea, cam);
  R.setRenderTarget(null);
  R.render(focusPass, screenCam);
}

const vignette = ctx.createRadialGradient(540, 854, 315, 540, 900, 1180);
vignette.addColorStop(0, "#07183a00");
vignette.addColorStop(1, "#03102798");
const paint = () => ctx.drawImage(R.domElement, 0, 0);

const episode = await (await fetch("episode.json")).json();
const duration = episode.frames / 30;
const date = new Date(episode.date + "T00:00:00Z").toLocaleDateString("en-GB", {
  day: "numeric",
  month: "short",
  year: "numeric",
  timeZone: "UTC",
});
function promo(t, start, end) {
  ctx.globalAlpha = hold(t, start, end, 0.32) * 0.84;
  ctx.save();
  ctx.filter = "brightness(0) invert(1) drop-shadow(0px 3px 4px #090e22)";
  ctx.drawImage(wordmark, 450, 1460, 180, 58);
  ctx.restore();
  ctx.globalAlpha = 1;
}
export {
  T,
  W,
  H,
  canvas,
  ctx,
  R,
  cam,
  sin,
  cos,
  PI,
  V,
  clamp,
  ease,
  rand,
  add,
  group,
  mesh,
  box,
  ball,
  tube,
  flat,
  ink,
  milk,
  gold,
  red,
  blue,
  scene,
  limb,
  hold,
  strip,
  camera,
  dolly,
  text,
  expose,
  vignette,
  paint,
  promo,
  episode,
  duration,
};
