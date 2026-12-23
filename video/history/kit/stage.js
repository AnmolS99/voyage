import * as T from "three";
import { RoundedBoxGeometry } from "./node_modules/three/examples/jsm/geometries/RoundedBoxGeometry.js";
const episode = await (await fetch("episode.json")).json();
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
  s.add(new T.HemisphereLight(0xffe7ce, 0xa3bfda, 1.67));
  let l = add(s, new T.DirectionalLight(0xffd19b, 3.21), .55, 5, -6);
  l.castShadow = true;
  l.shadow.mapSize.set(3072, 3072);
  l.shadow.radius = 3;
  Object.assign(l.shadow.camera, { left: -5, right: 5, top: 5, bottom: -5 });
  l.shadow.normalBias = 0.006;
  add(s, new T.DirectionalLight(0xffeddd, 1.79), -2, 3, 5);
  reflect(s);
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
  showPass = new T.Scene(),
  screenCam = new T.OrthographicCamera(-1, 1, 1, -1, 0, 1);
const plate = new T.WebGLRenderTarget(W, H, {
  type: T.HalfFloatType,
  samples: 4,
  depthTexture: new T.DepthTexture(W, H),
});
const sum = new T.WebGLRenderTarget(W, H, { type: T.HalfFloatType, depthBuffer: false });
const wholeScreen = `varying vec2 st; void main(){st=uv;gl_Position=vec4(position.xy,0.,1.);}`;
const grade = new T.ShaderMaterial({
  uniforms: {
    colorMap: { value: plate.texture },
    depthMap: { value: plate.depthTexture },
    focus: { value: 4 },
    aperture: { value: 1 },
    part: { value: 1 },
    turn: { value: 0 },
    haze: { value: new T.Color(0) },
    air: { value: new T.Vector2(0, 0) },
  },
  depthTest: false,
  depthWrite: false,
  transparent: true,
  blending: T.CustomBlending,
  blendSrc: T.OneFactor,
  blendDst: T.OneFactor,
  vertexShader: wholeScreen,
  fragmentShader: `varying vec2 st;uniform sampler2D colorMap,depthMap;uniform float focus,aperture,part,turn;uniform vec3 haze;uniform vec2 air;
 const vec2 size=vec2(1080,1920);
 float distanceAt(vec2 p){float z=texture2D(depthMap,p).r;return .04*250./(250.-z*(250.-.04));}
 float coc(float z){return min(13.,aperture*abs(1.-focus/z));}
 float hashAt(vec2 p){return fract(52.98*fract(dot(p,vec2(.0671,.00584)))+turn);}
 float near(float d){return clamp(d,-1.,1.)*(1.-smoothstep(1.4,2.6,d));}
 // Darkens creases and the places where things touch, from the depth of opposite neighbours.
 float contact(float z){
 if(z>60.)return 0.;
 float o=0.,a0=6.283*hashAt(gl_FragCoord.xy);
 for(int i=0;i<16;i++){float f=(float(i)+.5)/16.,r=mix(.012,.3,f*f),a=a0+2.4*float(i);
 vec2 d=vec2(cos(a),sin(a))*clamp(r*2208./z,1.5,240.)/size;
 o+=max(0.,.5*(near((z-distanceAt(st+d))/r)+near((z-distanceAt(st-d))/r))-.05);}
 return min(.62,o/16.*2.1);
 }
 void main(){
 float z=distanceAt(st),radius=coc(z);
 vec3 col=texture2D(colorMap,st).rgb;
 float wt=1.,s0=6.283*hashAt(gl_FragCoord.yx);
 vec2 v=vec2(cos(s0),sin(s0));
 vec3 glow=vec3(0.);
 for(int i=0;i<22;i++){
 v=mat2(-.73737,.67549,-.67549,-.73737)*v;
 float f=sqrt((float(i)+.5)/22.);
 vec2 uv=st+v*f*radius/size;
 float sampleZ=distanceAt(uv);
 float weight=smoothstep(-.2,.4,sampleZ-z+.19)+.03;
 vec3 src=min(texture2D(colorMap,uv).rgb,vec3(6.));
 col+=src*weight;wt+=weight;
 glow+=min(max(texture2D(colorMap,st+v*f*f*46./size).rgb-.92,0.),vec3(3.));
 }
 col/=wt;
 float shade=contact(z);
 col*=mix(vec3(1.),vec3(.2,.13,.2),shade);
 col=mix(col,haze,z>200.?0.:(1.-exp(-max(0.,z-air.x)*air.y)));
 col+=glow*.016;
 gl_FragColor=vec4(col*part,part);
 }`,
});
focusPass.add(new T.Mesh(new T.PlaneGeometry(2, 2), grade));
const show = new T.ShaderMaterial({
  uniforms: { map: { value: sum.texture } },
  depthTest: false,
  vertexShader: wholeScreen,
  fragmentShader: `varying vec2 st;uniform sampler2D map;
 void main(){vec3 c=texture2D(map,st).rgb;
 float l=dot(c,vec3(.3,.59,.11));c=mix(vec3(l),c,1.1);
 c=c*vec3(1.033,1.,.991)+vec3(.001,.0015,.004);
 c=mix(c,.76+.24*(1.-exp(-(c-.76)*4.)),step(.76,c));
 gl_FragColor=vec4(c,1.);
 #include <colorspace_fragment>
 }`,
});
showPass.add(new T.Mesh(new T.PlaneGeometry(2, 2), show));

// Soft studio reflections so metal, glass and wet surfaces have something to mirror.
const pmrem = new T.PMREMGenerator(R);
function reflect(s, { top = 0xbfd4ff, side = 0x8d7f86, floor = 0x3a2c30, lamp = 0xffe3b8, strength = 0.42 } = {}) {
  const e = new T.Scene(), c = [floor, side, top].map((x) => new T.Color(x));
  const dome = new T.Mesh(new T.SphereGeometry(20, 32, 24), new T.ShaderMaterial({
    side: T.BackSide, uniforms: { a: { value: c[0] }, b: { value: c[1] }, c: { value: c[2] } },
    vertexShader: `varying float h;void main(){h=normalize(position).y;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}`,
    fragmentShader: `varying float h;uniform vec3 a,b,c;void main(){gl_FragColor=vec4(h<0.?mix(b,a,min(1.,-h*2.5)):mix(b,c,min(1.,h*1.6)),1.);}`,
  }));
  e.add(dome);
  for (const [x, y, z, w, h, k] of [[-9, 8, 9, 6, 5, 9], [10, 6, 5, 2.5, 8, 5], [0, 12, -7, 9, 3, 4]]) {
    const m = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshBasicMaterial({ color: new T.Color(lamp).multiplyScalar(k), side: T.DoubleSide }));
    m.position.set(x, y, z);
    m.lookAt(0, 0, 0);
    e.add(m);
  }
  s.environment = pmrem.fromScene(e, 0.03).texture;
  s.environmentIntensity = strength;
}
// Distance haze: colour, where it starts and how fast it thickens.
const haze = (s, color, start, density) => (s.userData.haze = [new T.Color(color), start, density]);

const PARTS = Number(new URLSearchParams(location.search).get("parts")) || episode.parts || 10, clock = { t: 0, ghost: false, cut: true };
function expose(sea, head, offset = 0.46, aperture) {
  window.focusDist = cam.position.distanceTo(head.getWorldPosition(new V())) - offset;
  if (clock.ghost) return;
  const dist = cam.position.distanceTo(head.getWorldPosition(new V())), u = grade.uniforms;
  const [c, start, density] = sea.userData.haze ?? [new T.Color(0), 0, 0];
  u.haze.value.copy(c);
  u.air.value.set(start, density);
  u.focus.value = dist - offset;
  u.aperture.value = aperture ?? 1.24 + 6.4 * (1 - ease((dist - 2.75) / 4));
  R.setRenderTarget(plate);
  R.render(sea, cam);
  R.autoClear = false;
  R.setRenderTarget(sum);
  R.render(focusPass, screenCam);
  R.autoClear = true;
}
// Draws one frame as several moments half a frame apart, so fast things blur and edges are smooth.
// A silent pass just before it lets loose things trail behind the characters.
function shoot(run, t, start, end = Infinity, parts = PARTS) {
  clock.ghost = true;
  clock.t = Math.max(start, t - 0.085);
  clock.cut = t - 0.085 < start;
  run(clock.t);
  clock.ghost = false;
  R.setRenderTarget(sum);
  R.setClearColor(0, 0);
  R.clear();
  for (let k = 0; k < parts; k++) {
    clock.t = Math.min(end - 1e-4, t + ((k + 0.5) / parts) * (0.55 / 30));
    grade.uniforms.part.value = 1 / parts;
    grade.uniforms.turn.value = k / parts;
    cam.setViewOffset(W, H, ((k * 0.618) % 1) - 0.5, ((k * 0.38 + 0.2) % 1) - 0.5, W, H);
    run(clock.t);
  }
  R.setRenderTarget(null);
  R.render(showPass, screenCam);
  ctx.drawImage(R.domElement, 0, 0);
}

const vignette = ctx.createRadialGradient(540, 854, 315, 540, 900, 1180);
vignette.addColorStop(0, "#07183a00");
vignette.addColorStop(1, "#03102770");
const paint = () => {};

// The mark of a history cover: a wax seal pressed with the year of the story.
function yearSeal(year, x = 168, y = 404, r = 112) {
  const [light, wax, dark, ink] = ["#e5525a", "#b3222f", "#6f0f1c", "#ffe3c2"];
  const blob = (size, wave) => {
    ctx.beginPath();
    for (let k = 0; k <= 180; k++) {
      const a = (k / 180) * 2 * PI, q = size * (1 + wave * (0.5 * sin(a * 5 + 1) + 0.35 * sin(a * 8 + 2) + 0.3 * sin(a * 3)));
      ctx.lineTo(q * cos(a), q * sin(a));
    }
    ctx.closePath();
  };
  const shine = (size, from, to) => {
    const g = ctx.createLinearGradient(-size * 0.6, -size, size * 0.6, size);
    g.addColorStop(0, from);
    g.addColorStop(1, to);
    return g;
  };
  ctx.save();
  ctx.translate(x, y);
  ctx.rotate(-0.14);
  ctx.shadowColor = "#090e22b0";
  ctx.shadowBlur = 22;
  ctx.shadowOffsetY = 9;
  blob(r, 0.075);
  ctx.fillStyle = shine(r, light, dark);
  ctx.fill();
  ctx.shadowColor = "transparent";
  blob(r * 0.94, 0.07);
  ctx.fillStyle = wax;
  ctx.fill();
  // The pressed disc is lit from the opposite side, so it reads as sunken.
  ctx.beginPath();
  ctx.arc(0, 0, r * 0.76, 0, 7);
  ctx.fillStyle = shine(r * 0.76, dark, light);
  ctx.fill();
  ctx.beginPath();
  ctx.arc(0, 0, r * 0.72, 0, 7);
  ctx.fillStyle = shine(r * 0.72, dark, wax);
  ctx.fill();
  ctx.font = `700 ${r * 0.56}px v`;
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  ctx.fillStyle = "#00000066";
  ctx.fillText(year, 0, r * 0.045 + 3);
  ctx.fillStyle = ink;
  ctx.fillText(year, 0, r * 0.045);
  ctx.restore();
}

const duration = episode.frames / 30;
const date = new Date(episode.date + "T00:00:00Z").toLocaleDateString("en-GB", {
  day: "numeric",
  month: "short",
  year: "numeric",
  timeZone: "UTC",
});
function promo(t, start, end) {
  ctx.globalAlpha = hold(t, start, end, 0.32) * 0.96;
  ctx.save();
  ctx.filter = "brightness(0) invert(1) drop-shadow(0px 0px 9px #090e22) drop-shadow(0px 3px 6px #090e22)";
  ctx.drawImage(wordmark, 410, 1456, 260, 84);
  ctx.restore();
  ctx.globalAlpha = 1;
}
export {
  yearSeal,
  tube as rope,
  clock,
  shoot,
  reflect,
  haze,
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
