import {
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
} from "./stage.js";
import { Reflector } from "./node_modules/three/examples/jsm/objects/Reflector.js";
const sea = scene(0xffd9bd),
  ship = group(sea);
sea.fog = new T.FogExp2(0xc8aaca, 0.018);
const sun = sea.children[1];
sun.position.set(4, 4, -7);
sun.intensity = 5.33;
sun.color.set(0xffb466);
sea.children[2].position.set(-4, 4, 5);
sea.children[2].intensity = 1.32;
sea.children[0].intensity = 1.07;
const grain = `
float hash(vec2 p){vec3 p3=fract(vec3(p.xyx)*.1031);p3+=dot(p3,p3.yzx+33.33);return fract((p3.x+p3.y)*p3.z);}
float noise(vec2 p){
vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);
return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);}
float fb(vec2 p){
 float a=0.,w=.53;for(int i=0;i<6;i++){a+=noise(p)*w;p=mat2(1.74,-1.13,1.13,1.74)*p+20.;w*=.49;}return a;}`;
const sky = mesh(
  sea,
  new T.SphereGeometry(145, 48, 30),
  new T.ShaderMaterial({
    side: T.BackSide,
    uniforms: { time: { value: 0 } },
    vertexShader: `varying vec3 p;void main(){p=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}`,
    fragmentShader:
      grain +
      `
 varying vec3 p;uniform float time;
 void main(){vec3 n=normalize(p);float h=max(n.y,0.);
 float d=distance(n,normalize(vec3(.26,.293,-1.)));
 vec3 c=mix(vec3(1.14,.328,.19),vec3(.026,.064,.235),smoothstep(.02,.51,h));
 vec2 uv=n.xz/(.13+h)*1.6+vec2(.014*time,0.);
 float a=fb(uv+fb(uv*.6));float b=fb(uv+vec2(.035,.057));
 vec3 cl=mix(vec3(.205,.137,.262),vec3(1.,.574,.313),smoothstep(.29,.55,b)+max(0.,b-a)*2.);
 c=mix(c,cl,smoothstep(.43,.69,a)*smoothstep(.05,.33,h)*.93);
 c+=vec3(1.,.52,.18)*(.027/(d*d+.017)+4.*(1.-smoothstep(.034,.036,d)));
 gl_FragColor=vec4(c,1.);
 #include <colorspace_fragment>
 }`,
  }),
);
sky.castShadow = false;
const water = add(
  sea,
  new Reflector(new T.PlaneGeometry(220, 220), {
    textureWidth: 900,
    textureHeight: 1600,
    multisample: 0,
    clipBias: 0.001,
  }),
);
water.rotation.x = -PI / 2;
const wave = water.material;
wave.uniforms.time = { value: 0 };
wave.vertexShader = `varying vec3 pt;varying vec4 refl; uniform mat4 textureMatrix;
void main(){pt=(modelMatrix*vec4(position,1.)).xyz;refl=textureMatrix*vec4(position,1.);gl_Position=projectionMatrix*viewMatrix*vec4(pt,1.);}`;
wave.fragmentShader =
  grain +
  `
varying vec3 pt;varying vec4 refl;uniform float time;uniform sampler2D tDiffuse;
void main(){
vec2 p=pt.xz;float t=time;
vec2 q=p-vec2(.23*t,-.52*t);
vec2 ripple=vec2(fb(q*vec2(2.,4.)+t*.41),fb(q*vec2(1.,3.)-t*.31))-.5;
float f=1.-normalize(cameraPosition-pt).y;
vec3 reflectCol=texture2D(tDiffuse,clamp(refl.xy/refl.w+ripple*vec2(.055,.124),.002,.998)).rgb;
vec3 col=mix(vec3(.005,.038,.105),vec3(.014,.353,.407),clamp(.39+ripple.y*1.6+.19*sin(q.x*2.+q.y),0.,1.));
col=mix(col,reflectCol,.24+.65*f);
col+=vec3(1.,.65,.2)*smoothstep(.25,.38,ripple.y)*smoothstep(.5,1.,f);
vec2 rip=vec2(fb(q*vec2(3.,9.)),fb(q*vec2(6.,14.)+13.))-.49;
vec3 N=normalize(vec3(rip.x*.51,1.,rip.y*.61));
vec3 V=normalize(cameraPosition-pt);
vec3 H=normalize(V+normalize(vec3(.26,.293,-1.)));
float sunGlint=pow(max(0.,dot(N,H)),390.);
col+=vec3(1.,.64,.24)*(3.4*sunGlint+.134*pow(max(0.,dot(N,H)),56.));
col=mix(col,vec3(.33,.254,.31),smoothstep(13.,47.,distance(cameraPosition,pt))*.58);
gl_FragColor=vec4(col,1.);
#include <colorspace_fragment>
}`;

const birds = Array.from({ length: 6 }, (_, i) => {
  let bird = group(sea);
  for (let k of [-1, 1])
    tube(
      bird,
      0x272036,
      0.026,
      [0, 0, 0],
      [0.18 * k, 0.09, 0],
      [0.43 * k, 0.03, -0.12],
    );
  return bird;
});
const home = group(sea),
  cap = group(home, 0, 0.48, 0),
  head = group(cap, 0, 1.27, 0);
const skin = new T.MeshStandardMaterial({ color: 0x9a4e36, roughness: 0.71 });
const hair = new T.MeshStandardMaterial({ color: 0x1f101f, roughness: 0.58 });
const peach = 0xd46d50;
ball(head, hair, 0, 0.055, -0.082, 0.608, 0.575, 0.507);
const face = ball(head, skin, 0, 0, 0.035, 0.57, 0.557, 0.521);
face.geometry = new T.SphereGeometry(1, 112, 86);
const facePos = face.geometry.attributes.position;
const tones = [];
for (let j = 0; j < facePos.count; j++) {
  const x = facePos.getX(j),
    y = facePos.getY(j),
    z = facePos.getZ(j);
  const blush = Math.exp(-32 * ((Math.abs(x) - 0.58) ** 2 + (y + 0.28) ** 2));
  const lip = Math.exp(-36 * (x * x + (y + 0.41) ** 2));
  facePos.setXYZ(j, x * (1 + 0.033 * blush), y, z + 0.058 * blush + 0.04 * lip);
  tones.push(1, 1 - 0.46 * blush, 1 - 0.23 * blush);
}
face.geometry.setAttribute("color", new T.Float32BufferAttribute(tones, 3));
face.geometry.computeVertexNormals();
skin.vertexColors = true;
const warm = 0xab5739;
for (let i of [-1, 1]) {
  ball(head, warm, i * 0.55, -0.063, 0.012, 0.121, 0.158, 0.085);
  ball(head, peach, i * 0.58, -0.068, 0.073, 0.069, 0.094, 0.034);
  ball(head, warm, i * 0.545, -0.087, 0.105, 0.036, 0.052, 0.028);
  for (let k = 0; k < 5; k++) {
    let lock = ball(
      head,
      hair,
      i * (0.51 + k * 0.012),
      0.209 - k * 0.055,
      0.184 - k * 0.02,
      0.069,
      0.14,
      0.081,
    );
    lock.rotation.z = i * (0.47 - 0.061 * k);
  }
  for (let k = 0; k < 6; k++) {
    let x = 0.277 + 0.026 * k,
      y = -0.15 - 0.043 * (k % 2) + 0.011 * sin(k * 5);
    let z =
      0.035 + 0.521 * Math.sqrt(1 - (x * x) / 0.325 - (y * y) / 0.31) + 0.028;
    ball(head, 0xa95136, i * x, y, z, 0.008 + (k % 3) * 0.002);
  }
}
for (let k = 0; k < 6; k++) {
  let curl = ball(
    head,
    hair,
    -0.352 + k * 0.066,
    0.303 + 0.011 * k,
    0.35 + 0.019 * k,
    0.061,
    0.127 - 0.006 * k,
    0.068,
  );
  curl.rotation.z = -0.74;
}
ball(head, 0xb75b3c, 0, -0.09, 0.546, 0.075, 0.058, 0.071);
ball(head, 0xdf8861, -0.014, -0.072, 0.592, 0.036, 0.019, 0.017);
for (let i of [-1, 1]) {
  tube(
    head,
    hair,
    0.014,
    [i * 0.495, 0.167, 0.266],
    [i * 0.536, 0.031, 0.211],
    [i * 0.528, -0.04, 0.187],
  );
  for (let j = 0; j < 5; j++) {
    const x = i * (0.504 + j * 0.008);
    tube(
      head,
      0x48212a,
      0.006,
      [x, 0.27, 0.204],
      [x + 0.016 * i, 0.173, 0.236],
      [x + 0.018 * i, 0.077, 0.196],
    );
  }
  ball(head, 0xba674f, 0.039 * i, -0.115, 0.592, 0.012, 0.006, 0.009);
}
const eyes = [];
for (let i of [-1, 1]) {
  const socket = group(head, i * 0.2, 0.009, 0.493);
  socket.rotation.y = i * 0.353;
  const shader = new T.ShaderMaterial({
    uniforms: { gaze: { value: new T.Vector2() }, dilation: { value: 1 } },
    vertexShader: `varying vec2 pt; varying vec2 st;
 void main(){st=uv;pt=position.xy;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}`,
    fragmentShader: `varying vec2 pt;varying vec2 st;uniform vec2 gaze;uniform float dilation;
 float disk(vec2 p,float r){return 1.-smoothstep(r-.013,r+.013,length(p));}
 void main(){
 vec2 p=(pt-gaze)/vec2(.099,.108);
 float r=length(p),a=atan(p.y,p.x);
 float spokes=.5+.2*sin(55.*a+4.*r)+.16*sin(121.*a-2.*r)+.09*cos(89.*a+8.*r);
 vec3 iris=mix(vec3(.028,.009,.008),vec3(.64,.233,.042),(.57-.47*p.y)*spokes);
 iris=mix(iris,vec3(.022,.009,.019),smoothstep(.79,.98,r));
 iris=mix(iris,vec3(.009,.006,.015),disk(p,.63*dilation));
 iris+=vec3(.057,.067,.103)*smoothstep(.08,.71,p.y);
 vec3 c=mix(vec3(1.,.903,.81),iris,disk(p,1.));
 c*=.68+.32*smoothstep(0.,.18,min(1.-st.y,st.y+.083));
 vec2 flash=p-vec2(.32,.28);
 c+=vec3(1.,.64,.11)*(.45*exp(-70.*dot(flash,flash))+.49*exp(-39.*min(abs(flash.x),abs(flash.y))-8.*length(flash)));
 c+=vec3(1.,.93,.84)*(disk(p-vec2(-.31,.39),.19)+.87*disk(p-vec2(.34,-.32),.082));
 gl_FragColor=vec4(c,1.);
 #include <colorspace_fragment>
 }`,
  });
  const white = strip(socket, 48, 20, shader),
    lash = strip(socket, 48, 3, hair),
    lower = strip(socket, 48, 2, 0xb15942);
  const brow = strip(socket, 36, 5, hair);
  eyes.push(({ blink, shock, puzzled, grin, down, t, look, scan, bounce }) => {
    const glance =
      look(t + 0.138) +
      0.29 * hold(t, 2.37, 2.54, 0.075) -
      0.5 * hold(t, 5.69, 6.12, 0.09);
    const focus = shader.uniforms.gaze.value;
    focus.set(
      0.082 * glance -
        i * 0.009 +
        0.003 * sin(11 * t) +
        0.014 * hold(t, -1.65, 0.52),
      -0.039 * down +
        0.009 * shock +
        0.028 * sin(PI * clamp((t - 20.56) / 1.08)) -
        0.011 * puzzled +
        0.005 * cos(t * 6) -
        0.021 * hold(t, 19.7, 20.57, 0.28) -
        0.026 * hold(t, 21.72, 22.75, 0.24),
    );
    shader.uniforms.dilation.value =
      1 - 0.13 * shock + 0.06 * grin + 0.018 * cos(t * 5);
    const stretch =
      1 + 0.115 * shock - 0.135 * grin - 0.175 * scan - 0.087 * puzzled * i;
    function edge(x) {
      const round = Math.sqrt(Math.max(0, 1 - x * x)),
        curve = round * (0.008 + 0.037 * grin - 0.018 * down);
      const top =
        curve +
        (1 - blink) * round * (0.158 * stretch - 0.023 * grin + 0.021 * x * i);
      const bottom =
        curve - (1 - blink) * round * (0.139 * stretch - 0.017 * grin);
      return [top, bottom, round];
    }
    const dome = (x, y) =>
      0.027 + 0.064 * Math.max(0, 1 - x * x - (y / 0.181) ** 2);
    white((x, v) => {
      let [a, b] = edge(x),
        y = b + v * (a - b);
      return [0.147 * x, y, dome(x, y)];
    });
    lash((x, v) => {
      let [a, , r] = edge(x);
      return [
        0.147 * x,
        a + (0.018 + 0.006 * i * x) * r * (v - 0.22),
        dome(x, a) + 0.004,
      ];
    });
    lower((x, v) => {
      let [, b, r] = edge(x);
      return [0.147 * x, b - 0.008 * r * v, dome(x, b) + 0.001];
    });
    const lift =
      0.218 +
      0.045 * shock -
      0.027 * down +
      0.044 * i * puzzled +
      0.027 * bounce(t, 1.56) -
      0.014 * blink;
    brow((x, v) => {
      const y =
        lift +
        0.033 * (1 - x * x) +
        x * i * (0.016 - 0.046 * shock - 0.03 * grin + 0.016 * down);
      return [
        x * 0.123,
        y + (v - 0.5) * 0.054 * Math.sqrt(1 - x * x) * (0.96 - 0.23 * x * i),
        0.046 - 0.024 * x * x - (y - 0.19) * 0.46 + 0.009 * sin(v * PI),
      ];
    });
  });
}
const jawRest = facePos.array.slice();
const mouthInside = strip(head, 48, 12, 0x401426),
  lipEdge = strip(head, 48, 3, 0xb64d3d);
const teeth = strip(head, 48, 3, 0xfff6e6),
  tongue = strip(head, 48, 5, 0xe77270);
function expression(t, shock, puzzled, grin, down, scan, look, bounce) {
  const blink = Math.max(
    ...[
      -3.4, -2.63, -1.29, 0.66, 1.69, 3.05, 4.18, 5.25, 6.53, 10.23, 11.4,
      13.14, 14.85, 20.28, 21.83, 23.11, 23.57, 24.98,
    ].map((a) => Math.exp(-(((t - a) / (t < a ? 0.051 : 0.089)) ** 2))),
  );
  for (let e of eyes)
    e({ t, blink, grin, shock, puzzled, down, scan, look, bounce });
  const smile = grin + 0.25 * hold(t, 3.15, 3.87) + 0.42 * hold(t, 12.48, 13.1);
  const gasp =
    shock * (0.84 + 0.16 * cos((t - 1.38) * 6)) +
    0.16 * hold(t, 1.32, 1.47, 0.09);
  const part =
    0.012 +
    0.069 * gasp +
    0.014 * puzzled +
    0.019 * down +
    0.045 * smile +
    0.017 * hold(t, -1.95, -1.29, 0.26);
  const width = 0.117 + 0.059 * smile - 0.032 * gasp + 0.009 * puzzled;
  for (let j = 0; j < facePos.count; j++) {
    const x = jawRest[j * 3],
      y = jawRest[j * 3 + 1],
      z = jawRest[j * 3 + 2];
    const cheek =
      Math.exp(-23 * ((Math.abs(x) - 0.55) ** 2 + (y + 0.29) ** 2)) *
      smile *
      clamp(z * 2);
    const jaw = ease((-y - 0.34) / 0.6) * part;
    facePos.setXYZ(
      j,
      x + 0.019 * x * cheek,
      y - 0.79 * jaw + 0.028 * cheek,
      z + 0.024 * cheek,
    );
  }
  facePos.needsUpdate = true;
  face.geometry.computeVertexNormals();
  const lip = (x, v, offset = 0) => {
    const r = Math.sqrt(Math.max(0, 1 - x * x));
    const y =
      -0.225 +
      (0.078 * smile - 0.013 * down + 0.009 * puzzled) * (x * x - 0.35) +
      x * (0.016 * puzzled + 0.009 * smile) +
      part * r * (v * 1.72 - 1.1);
    const xx = x * width;
    const z =
      0.035 +
      0.521 * Math.sqrt(1 - (xx / 0.57) ** 2 - (y / 0.567) ** 2) +
      0.026 +
      0.006 * r +
      offset;
    return [xx, y, z];
  };
  mouthInside((x, v) => lip(x, v));
  lipEdge((x, v) => {
    let p = lip(x, 0, 0.001);
    p[1] -= 0.011 * v * (1 - x * x);
    p[2] -= 0.005 * v;
    return p;
  });
  teeth((x, v) => lip(x, 1 - 0.34 * smile * (1 - v), 0.002));
  tongue((x, v) =>
    lip(
      0.82 * x,
      0.36 * v * Math.sqrt(1 - x * x) * clamp((part - 0.021) * 20),
      0.002,
    ),
  );
}
const weave = new T.DataTexture(new Uint8Array(64 * 64 * 4), 64, 64);
for (let k = 0; k < 4096; k++) {
  const n =
    207 +
    23 * sin((k * PI) / 2) * cos((Math.floor(k / 64) * PI) / 2) +
    18 * cos(k * PI);
  weave.image.data.set([n, n, n, 255], 4 * k);
}
weave.wrapS = weave.wrapT = T.RepeatWrapping;
weave.repeat.set(8, 5);
weave.generateMipmaps = true;
weave.minFilter = T.LinearMipmapLinearFilter;
weave.magFilter = T.LinearFilter;
weave.needsUpdate = true;
const brass = new T.MeshStandardMaterial({
  color: 0xffbc52,
  metalness: 0.36,
  roughness: 0.31,
});
const spring = (u, a) =>
  u < a ? 0 : sin(17 * (u - a)) * Math.exp(-5.85 * (u - a));
const shirt = new T.MeshStandardMaterial({
  color: 0xff9b16,
  bumpMap: weave,
  bumpScale: 0.012,
});
import { MarchingCubes } from "./node_modules/three/examples/jsm/objects/MarchingCubes.js";
function makeHand(parent, side) {
  const n = 68,
    extent = 0.185,
    unit = (2 * extent) / n;
  const shape = add(
    parent,
    new MarchingCubes(
      n,
      new T.MeshStandardMaterial({ color: warm, roughness: 0.64 }),
      false,
      false,
      24000,
    ),
    0,
    0.05,
    0,
  );
  shape.scale.setScalar(extent);
  shape.castShadow = shape.receiveShadow = true;
  shape.isolation = 0;
  const nails = Array.from({ length: 4 }, (_, j) =>
    ball(parent, 0xbd7159, 0, 0, 0, j === 3 ? 0.009 : 0.011, 0.013, 0.003),
  );
  const field = shape.field;
  function solid(x, y, z, w, h, d) {
    const X = n / 2 + x / unit,
      Y = n / 2 + (y - 0.05) / unit,
      Z = n / 2 + z / unit;
    const radius = Math.max(w, h, d) + 0.021;
    const lo = (v) => Math.max(0, Math.floor(v - radius / unit)),
      hi = (v) => Math.min(n - 1, Math.ceil(v + radius / unit));
    const a = lo(X),
      b = hi(X),
      c = lo(Y),
      e = hi(Y),
      f = lo(Z),
      g = hi(Z);
    const k = Math.min(w, h, d);
    for (let iz = f; iz <= g; iz++)
      for (let iy = c; iy <= e; iy++) {
        let q = (((iy - Y) * unit) / h) ** 2 + (((iz - Z) * unit) / d) ** 2;
        for (let ix = a; ix <= b; ix++) {
          const index = iz * n * n + iy * n + ix;
          const value = k * (1 - Math.sqrt(q + (((ix - X) * unit) / w) ** 2));
          const old = field[index],
            s = Math.max(0, 0.007 - Math.abs(old - value));
          field[index] = Math.max(old, value) + (s * s) / 0.028;
        }
      }
  }
  function segment(a, b, r, r2) {
    for (let step = 0; step <= 5; step++) {
      const p = a.clone().lerp(b, step / 5),
        size = r + ((r2 - r) * step) / 5;
      solid(p.x, p.y, p.z, size, size, size);
    }
  }
  return (t, typing, listen, point, present, press) => {
    shape.reset();
    field.fill(-0.08);
    solid(0, -0.013, 0, 0.083, 0.093, 0.046);
    solid(0, 0.036, 0, 0.091, 0.053, 0.039);
    solid(0, -0.068, 0, 0.061, 0.05, 0.044);
    solid(-side * 0.049, -0.005, 0.019, 0.039, 0.059, 0.033);
    const thumb = new V(-side * 0.054, -0.018, 0.02);
    const base = new V(-side * 0.094, 0.007, 0.039);
    const tip = new V(
      -side * (0.111 + 0.018 * typing),
      0.052 - 0.039 * typing,
      0.057 + 0.02 * point - 0.042 * typing,
    );
    segment(thumb, base, 0.029, 0.023);
    segment(base, tip, 0.023, 0.019);
    for (let k = 0; k < 4; k++) {
      const index = k === 0;
      const len = [0.115, 0.127, 0.116, 0.091][k];
      const x = side * [-0.066, -0.022, 0.022, 0.066][k];
      let p = new V(x, [0.065, 0.068, 0.064, 0.054][k], -0.003);
      const fold = 0.24 + 0.061 * k + 0.038 * sin(5 * t + k);
      const bend =
        fold * (1 - typing - listen - point - present) +
        typing * (index ? 0.11 + 0.22 * press : 0.26 + 0.046 * k) +
        listen * 0.125 +
        point * (index ? 0.024 : 0.94) +
        present * 0.235;
      const spread =
        side * (k - 1.48) * (0.095 + 0.065 * listen + 0.045 * point);
      let angle = typing * (index ? 0.023 : -0.274) - present * 0.12;
      for (let j = 0; j < 3; j++) {
        angle += bend * [0.48, 1.15, 0.79][j];
        const L = len * [0.44, 0.32, 0.24][j];
        const end = p
          .clone()
          .add(new V(spread, cos(angle), sin(angle)).multiplyScalar(L));
        const radius = (k === 3 ? 0.0158 : 0.0187) - 0.001 * j;
        segment(p, end, radius, radius - 0.001);
        if (j === 2) {
          const normal = new V(0, sin(angle), -cos(angle));
          nails[k].position
            .lerpVectors(p, end, 0.76)
            .addScaledVector(normal, radius + 0.0004);
          nails[k].rotation.x = angle;
        }
        p = end;
      }
    }
    shape.update();
  };
}

const arms = [-1, 1].map((i) => {
  const upper = ball(cap, shirt, 0, 0, 0, 0.114, 0.2, 0.121);
  const fore = ball(cap, warm, 0, 0, 0, 0.082, 0.2, 0.079);
  const elbow = ball(cap, warm, 0, 0, 0, 0.084);
  const cuff = mesh(cap, new T.TorusGeometry(0.09, 0.017, 12, 38), 0xffe8b3);
  const hand = group(cap);
  const sculpt = makeHand(hand, i);
  const bracelet = mesh(cap, new T.TorusGeometry(0.056, 0.008, 12, 40), brass);
  return (t, listen, point, reach, holdStar) => {
    let s = new V(i * 0.275, 0.67, 0);
    const typing = hold(t, -1.13, 1.26, 0.274) + hold(t, 3.74, 7.22, 0.31);
    let wrist = new V(i * 0.317, 0.524 + 0.022 * sin(t * 5 + i), 0.427);
    const aim = keys.get(i < 0 ? "T" : "V").b.getWorldPosition(new V());
    aim.y += 0.107 + 0.018 * (1 - tap(t, i));
    const release = hold(t, i > 0 ? 0.31 : 0.48, 1.39, 0.216);
    aim.x += i * (0.08 + 0.157 * release);
    aim.y += 0.106 * release;
    aim.z -= 0.076 * release;
    aim.z -= 0.17;
    wrist.lerp(cap.worldToLocal(aim), typing);

    let ear = new V(i * 0.698, -0.088, 0.153)
      .applyQuaternion(head.quaternion)
      .add(head.position);
    wrist.lerp(ear, listen);
    wrist.lerp(new V(i * 0.691, 1.047 + 0.092 * spring(t, 3.26), 0.478), point);
    wrist.lerp(new V(-0.47, 0.785, 0.612), reach);
    wrist.lerp(
      new V(i * 0.302, 0.656 + 0.017 * sin((t - 22.36) * 4.4), 0.696),
      holdStar,
    );
    const present =
      i > 0 ? hold(t, 19.25, 20.73, 0.37) : hold(t, 21.12, 22.46, 0.54);
    const catchY =
      i > 0
        ? 0.035 * sin(PI * clamp((t - 20.17) / 0.54))
        : -0.085 * hold(t, 21.71, 22.16, 0.21);
    wrist.lerp(
      cap.worldToLocal(new V(i > 0 ? 0.5 : -0.398, 1.142 + catchY, 0.719)),
      present,
    );
    let open = listen + point,
      arc = sin(PI * clamp(open));
    wrist.z += 0.225 * arc;
    wrist.x += i * 0.092 * arc;
    const mid = s.clone().lerp(wrist, 0.5),
      dir = wrist.clone().sub(s);
    const bend = new V(i * (0.54 + open * 0.65), -1, -0.47)
      .projectOnPlane(dir)
      .normalize();
    let length = Math.max(0.368, dir.length() * 0.52),
      h = Math.sqrt(Math.max(0.009, length ** 2 - dir.lengthSq() / 4));
    let joint = mid.addScaledVector(bend, h);
    elbow.position.copy(joint);
    limb(upper, s, joint);
    const socket = wrist.clone().lerp(joint, 0.13);
    limb(fore, joint, socket);
    fore.scale.y = joint.distanceTo(socket) / 2 + 0.045;
    fore.scale.x = fore.scale.z = 0.068;
    cuff.visible = t < -0.488 || t >= 0.745;
    cuff.position.lerpVectors(s, joint, 0.77);
    bracelet.position.lerpVectors(joint, wrist, 0.827);
    for (let [o, a, b] of [
      [cuff, s, joint],
      [bracelet, joint, wrist],
    ])
      o.quaternion.setFromUnitVectors(
        new V(0, 0, 1),
        b.clone().sub(a).normalize(),
      );
    hand.position.copy(wrist);
    hand.rotation.set(
      1.27 * (1 - open - holdStar) -
        0.31 * point -
        0.28 * holdStar +
        0.09 * sin(6 * t),
      -i * (0.43 + 0.92 * listen + 0.42 * holdStar),
      i * (0.21 - 0.49 * point - 0.28 * listen + 0.06 * cos(8 * t)),
    );
    hand.rotation.x += (1.68 - hand.rotation.x) * typing;
    hand.rotation.y *= 1 - typing;
    hand.rotation.z *= 1 - typing;
    hand.rotation.x += present * (1.236 - hand.rotation.x);
    hand.rotation.y *= 1 - present;
    hand.rotation.z *= 1 - present;
    sculpt(t, typing, listen, point, present, tap(t, i));
  };
});
const lamp = add(home, new T.PointLight(0xffcb8c, 2.3, 4), -0.9, 2, 1.55);
const rim = add(home, new T.PointLight(0xff6d35, 4.5, 4), 1.1, 2, -0.78);
const coast = group(sea),
  town = group(sea),
  lanterns = [],
  trees = [];
function palm(parent, x, y, z, s) {
  const p = group(parent, x, y, z);
  p.scale.setScalar(s);
  tube(
    p,
    0x613737,
    0.113,
    [0, 0, 0],
    [0.083, 1, 0],
    [0.34, 2, 0.16],
    [0.28, 3, 0.22],
  );
  const crown = group(p, 0.28, 3, 0.22);
  trees.push(crown);
  for (let j = 0; j < 13; j++) {
    const leaf = group(crown);
    leaf.rotation.y = j * 2.4;
    leaf.rotation.z = 0.37 * cos(j * 4);
    const g = new T.PlaneGeometry(1, 1, 40, 4),
      pos = g.attributes.position;
    for (let q = 0; q < pos.count; q++) {
      const u = pos.getX(q) + 0.5,
        v = pos.getY(q) * 2;
      pos.setXYZ(
        q,
        u * 1.85,
        1.56 * u - 2.13 * u * u - 0.117 * v * v,
        v * 0.246 * Math.pow(sin(PI * u), 0.69) * (1 - 0.44 * (q % 3 === 1)) +
          0.113 * u,
      );
    }
    g.computeVertexNormals();
    mesh(
      leaf,
      g,
      new T.MeshStandardMaterial({
        color: [0x125348, 0x40863f, 0x1b7351][j % 3],
        side: T.DoubleSide,
      }),
    );
  }
  for (let i = 0; i < 5; i++)
    ball(
      crown,
      0x74552c,
      0.144 * cos(i * 2),
      -0.15,
      0.144 * sin(i * 2),
      0.118,
      0.156,
      0.118,
    );
}
const wood = new T.DataTexture(new Uint8Array(256 * 128 * 4), 256, 128);
for (let j = 0; j < 128; j++)
  for (let i = 0; i < 256; i++) {
    let x = i / 256,
      y = j / 128,
      k = 2 * Math.PI;
    let n =
      198 +
      18 * sin(y * 86 + 4 * sin(k * x) + sin(6 * y + 7 * x)) +
      14 * cos(173 * y + 4 * sin(x * 12) + 2 * y) +
      24 * rand();
    wood.image.data.set([n, n, n, 255], 4 * (i + j * 256));
  }
wood.needsUpdate = true;
wood.magFilter = T.LinearFilter;
const plank = (c) =>
  new T.MeshStandardMaterial({
    color: c,
    map: wood,
    roughness: 0.39,
    bumpMap: wood,
    bumpScale: 0.001,
  });
for (let j = 0; j < 15; j++)
  box(
    home,
    plank(j % 2 ? 0xa65934 : 0x9f543d),
    0,
    0.267,
    2.5 - j * 0.33,
    7,
    0.15,
    0.323,
  );
const glowCanvas = document.createElement("canvas");
glowCanvas.width = glowCanvas.height = 128;
const gc = glowCanvas.getContext("2d"),
  gradient = gc.createRadialGradient(64, 64, 0, 64, 64, 64);
["#fff", "#ffffff66", "#ffffff1f", "#ffffff08", "#ffffff00"].forEach((c, i) =>
  gradient.addColorStop(i / 4, c),
);
gc.fillStyle = gradient;
gc.fillRect(0, 0, 128, 128);
const glowMap = new T.CanvasTexture(glowCanvas);
function glow(p, x, y, z, s, c, opacity) {
  let sp = add(
    p,
    new T.Sprite(
      new T.SpriteMaterial({
        map: glowMap,
        color: c,
        blending: T.AdditiveBlending,
        depthWrite: false,
        opacity,
      }),
    ),
    x,
    y,
    z,
  );
  sp.scale.setScalar(s);
  return sp;
}
function atmosphere(t) {
  sky.material.uniforms.time.value = t;
  wave.uniforms.time.value = t;
  lanterns.forEach((o, i) => (o.rotation.z = 0.088 * sin(2.4 * t + i * 2)));
  trees.forEach((o, i) => (o.rotation.z = 0.036 * sin(i + 1.92 * t)));
  birds.forEach((o, i) => {
    o.position.set(
      -4 + i * 1.16 + 1.41 * t,
      5 + 0.32 * i + 0.176 * sin(i + t),
      -12 - i,
    );
    o.children.forEach(
      (wing, k) => (wing.rotation.z = (k ? 1 : -1) * 0.53 * sin(6 * t + i)),
    );
  });
}
const focusTarget = group(sea);
function focusBetween(a, b, amount, aperture) {
  const near = a.getWorldPosition(new V()),
    far = b.getWorldPosition(new V());
  focusTarget.position.lerpVectors(near, far, amount);
  expose(sea, focusTarget, 0, aperture);
}
const space = scene(0x101731),
  earth = group(space);
let texture = await new T.TextureLoader().loadAsync("world.jpg");
texture.colorSpace = T.SRGBColorSpace;
let globe = mesh(
  earth,
  new T.SphereGeometry(2, 144, 96),
  new T.MeshPhongMaterial({ map: texture, shininess: 6, specular: 0x25334a }),
);
globe.castShadow = false;
const clouds = mesh(
  earth,
  new T.SphereGeometry(2.019, 144, 96),
  new T.ShaderMaterial({
    transparent: true,
    depthWrite: false,
    vertexShader:
      "varying vec3 p;void main(){p=normalize(position);gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}",
    fragmentShader:
      grain +
      `
 varying vec3 p;
 void main(){
 vec2 q=vec2(atan(p.z,p.x)*10.,p.y*21.);
 float detail=fb(q*.95+vec2(fb(q*.6),sin(q.y*.9)) + vec2(.25*sin(q.y*1.35),0.));
 gl_FragColor=vec4(.97,.965,.94,smoothstep(.54,.79,detail)*.315);
 }`,
  }),
);
clouds.castShadow = false;
const halo = mesh(
  earth,
  new T.SphereGeometry(2.007, 128, 96),
  new T.ShaderMaterial({
    transparent: true,
    depthWrite: false,
    blending: T.AdditiveBlending,
    vertexShader: `varying float edge;void main(){vec4 v=modelViewMatrix*vec4(position,1.);edge=1.-max(0.,dot(normalMatrix*normal,normalize(-v.xyz)));gl_Position=projectionMatrix*v;}`,
    fragmentShader: `varying float edge;void main(){gl_FragColor=vec4(.28,.68,1.,.82*pow(edge,3.));}`,
  }),
);
halo.castShadow = false;
space.children[1].position.set(-5, 6, 3);
space.children[1].intensity = 3.55;
space.children[0].intensity = 1.01;

for (let i = 0; i < 310; i++)
  ball(
    space,
    flat(0xcbd9ff),
    rand() * 16 - 8,
    rand() * 26 - 13,
    -6,
    0.004 + rand() * 0.013,
  );
const cyan = flat(0x59ffff),
  purple = flat(0xc367ff),
  rubber = 0x161830;
head.scale.set(1.01, 1.022, 0.99);
ball(cap, shirt, 0, 0.419, 0, 0.411, 0.54, 0.307);
ball(cap, shirt, 0, 0.768, -0.15, 0.495, 0.23, 0.346);
ball(cap, warm, 0, 0.819, 0, 0.161, 0.22, 0.154);
ball(cap, blue, 0, 0.095, 0, 0.392, 0.228, 0.261);
const eyelets = group(cap);
const curls = [];
for (let i of [-1, 1]) {
  tube(
    eyelets,
    milk,
    0.014,
    [i * 0.094, 0.761, 0.229],
    [i * 0.112, 0.63, 0.279],
    [i * 0.134, 0.456, 0.3],
  );
  ball(eyelets, ink, i * 0.134, 0.451, 0.301, 0.022, 0.051, 0.021);
  let cup = group(head, i * 0.605, -0.016, 0.028);
  ball(cup, rubber, 0, 0, 0, 0.147, 0.259, 0.244);
  ball(cup, 0x434672, i * 0.081, 0, 0, 0.12, 0.218, 0.211);
  mesh(
    cup,
    new T.TorusGeometry(0.149, 0.014, 12, 48),
    cyan,
    i * 0.166,
    0,
    0,
  ).rotation.y = PI / 2;
  ball(cup, rubber, i * 0.177, 0, 0, 0.036, 0.126, 0.127);
  for (let j = 0; j < 3; j++)
    box(
      cup,
      cyan,
      i * 0.214,
      (j - 1) * 0.038,
      0,
      0.009,
      0.012,
      0.122 - 0.029 * j,
    );
  tube(
    head,
    0x333662,
    0.068,
    [i * 0.612, 0.109, 0],
    [i * 0.562, 0.468, -0.062],
    [i * 0.343, 0.726, -0.09],
    [0, 0.773, -0.09],
  );
}
for (let j = 0; j < 60; j++) {
  let a = j * 2.4,
    v = j / 60,
    r = Math.sqrt(1 - v * v);
  let o = ball(
    head,
    j % 3 ? 0x211323 : 0x39192b,
    0.524 * r * cos(a),
    0.358 + 0.337 * v + 0.076 * cos(a),
    0.397 * r * sin(a) - 0.014,
    0.111 + 0.038 * rand(),
    0.132,
    0.133,
  );
  curls.push([o, o.position.y]);
}
tube(
  head,
  rubber,
  0.021,
  [-0.66, -0.096, 0.08],
  [-0.597, -0.211, 0.372],
  [-0.39, -0.232, 0.565],
  [-0.234, -0.227, 0.621],
);
ball(head, rubber, -0.222, -0.227, 0.616, 0.086, 0.049, 0.056);
ball(head, cyan, -0.22, -0.226, 0.666, 0.033, 0.012, 0.01);
const desk = group(home, 0, 0.723, 0.86);
box(desk, plank(0x664364), 0, -0.062, 0.15, 5, 0.144, 1.92);
box(desk, 0x15152d, 0, 0.014, 0.075, 2.32, 0.031, 1.38);
box(desk, purple, 0, -0.035, 1.112, 4.95, 0.013, 0.014);
const plastic = (color, roughness = 0.32, metalness = 0.16) =>
  new T.MeshStandardMaterial({ color, roughness, metalness });
const shell = plastic(0x20203c),
  trim = plastic(0x626489, 0.26, 0.53),
  onyx = plastic(0x111222);
const rig = group(desk, 0, 0, -0.091);
rig.rotation.y = PI;
box(rig, shell, 0, 0.062, 0, 1.588, 0.097, 0.6, 0.036);
box(rig, cyan, 0, 0.052, 0, 1.59, 0.009, 0.601, 0.004);
box(rig, onyx, 0, 0.114, 0, 1.537, 0.026, 0.568, 0.011);
const rows = [
  "ESC 1 2 3 4 5 6 7 8 9 0 - = DEL:2",
  "TAB:1.5 Q W E R T Y U I O P [ ] |:1.5",
  "CAPS:1.8 A S D F G H J K L ; ’ ENTER:2.2",
  "SHIFT:2.25 Z X C V B N M , . / SHIFT:2.75",
  "CTRL:1.4 FN ALT:1.3 _:6.3 ALT ◀ ▲ ▼ ▶",
];
function surface(w, h) {
  const c = document.createElement("canvas");
  c.width = w;
  c.height = h;
  const tex = new T.CanvasTexture(c);
  tex.colorSpace = T.SRGBColorSpace;
  tex.anisotropy = 8;
  return [c.getContext("2d"), tex];
}
const keys = new Map();
for (let [j, row] of rows.entries()) {
  let x = -0.75;
  for (const item of row.split(" ")) {
    let [label, n] = item.split(":"),
      w = Number(n || 1) * 0.1;
    const b = group(rig, x + w * 0.5, 0.165, (j - 2) * 0.109);
    x += w;
    const special = label === "ESC" || label === "ENTER",
      light = label === "T" || label === "V";
    const capMat = plastic(
      light
        ? 0x25e1cf
        : special
          ? 0xff9244
          : j === 4 || w > 0.105
            ? 0x454465
            : 0xd8e1fa,
      0.47,
      0.03,
    );
    box(b, capMat, 0, 0, 0, w - 0.008, 0.072, 0.098, 0.014);
    box(b, capMat, 0, 0.03, 0, w - 0.018, 0.023, 0.084, 0.009);
    box(b, j % 2 ? purple : cyan, 0, -0.037, 0, w - 0.006, 0.009, 0.099, 0.003);
    const [f, map] = surface(Math.round(1080 * w), 100);
    f.font = "700 " + (label.length === 1 ? 48 : 25) + "px v";
    f.textAlign = "center";
    f.textBaseline = "middle";
    f.fillStyle =
      light || (!special && j !== 4 && w < 0.105) ? "#151635" : "white";
    f.fillText(
      label === "_" ? "━" : label,
      f.canvas.width / 2,
      53,
      f.canvas.width * 0.85,
    );
    const print = mesh(
      b,
      new T.PlaneGeometry(w - 0.017, 0.081),
      new T.MeshBasicMaterial({ map, transparent: true, depthWrite: false }),
      0,
      0.042,
      0,
    );
    print.rotation.x = -PI / 2;
    print.castShadow = false;
    keys.set(label, { b, capMat });
  }
}
const mouse = group(desk, -1, 0.01, 0.015);
ball(mouse, onyx, 0, 0.048, 0, 0.146, 0.096, 0.229);
ball(mouse, cyan, 0, 0.065, 0, 0.144, 0.088, 0.228);
for (let i of [-1, 1])
  ball(mouse, shell, 0.058 * i, 0.092, 0, 0.097, 0.089, 0.234);
ball(mouse, trim, 0, 0.168, 0.081, 0.027, 0.028, 0.046);
tube(
  desk,
  rubber,
  0.012,
  [-1, 0.112, 0.246],
  [-1, 0.044, 0.556],
  [-0.72, 0.029, 0.849],
  [-0.143, 0.006, 0.96],
);
tube(
  desk,
  rubber,
  0.012,
  [0.47, 0.071, 0.16],
  [0.46, 0.044, 0.414],
  [0.18, 0.032, 0.545],
  [0.04, 0.097, 0.88],
);
const set = group(home, 0, 0.727, 1.81);
set.rotation.y = PI;
const monitor = group(set, 0, 0.924, 0);
box(monitor, shell, 0, 0, -0.022, 2.381, 1.406, 0.117, 0.052);
box(monitor, onyx, 0, 0.024, 0.035, 2.342, 1.329, 0.024, 0.019);
box(monitor, trim, 0, -0.671, 0.036, 2.283, 0.043, 0.02, 0.008);
ball(monitor, cyan, 1.076, -0.67, 0.052, 0.013, 0.005, 0.008);
for (let j = 0; j < 22; j++)
  box(monitor, onyx, (j - 10.5) * 0.025, -0.671, 0.05, 0.013, 0.016, 0.005);
box(monitor, shell, 0, 0.744, 0.003, 0.312, 0.093, 0.091);
for (let [r, z, col] of [
  [0.043, 0.041, trim],
  [0.033, 0.056, onyx],
  [0.022, 0.07, blue],
  [0.009, 0.082, cyan],
])
  ball(monitor, col, 0, 0.744, z, r, r, r * 0.58);
box(set, trim, 0, 0.263, -0.118, 0.187, 0.512, 0.147);
for (let i of [-1, 1]) {
  box(set, shell, i * 0.242, 0.042, 0.135, 0.674, 0.067, 0.117).rotation.y =
    -i * 0.675;
  tube(
    set,
    onyx,
    0.019,
    [i * 0.12, 0.59, -0.193],
    [i * 0.2, 0.15, -0.176],
    [i * 0.29, 0.036, -0.048],
    [i * 0.73, 0.028, 0.052],
  );
}
const [ui, screenMap] = surface(1920, 1080);
const glass = mesh(
  monitor,
  new T.PlaneGeometry(2.29, 1.285),
  new T.MeshBasicMaterial({ map: screenMap }),
  0,
  0.023,
  0.051,
);
const target = group(monitor, 0, 0.525, 0.056);
const wall = group(set);
box(wall, 0x242039, 0, 1, -1, 9, 6, 0.12);
for (let j = -19; j <= 19; j++)
  box(wall, j % 2 ? 0x3c3047 : 0x453246, j * 0.196, 1, -0.913, 0.142, 5, 0.122);
for (let i of [-1, 1]) {
  box(
    wall,
    i === 1 ? cyan : purple,
    i * 1.24,
    0.913,
    -0.713,
    0.025,
    3.6,
    0.029,
  );
  add(
    wall,
    new T.PointLight(i === 1 ? 0x19ecff : 0xbc32ff, 7, 3),
    1.23 * i,
    1,
    -0.357,
  );
}
const tower = group(set, 1.643, 0, 0.046);
tower.rotation.y = -0.38;
box(tower, shell, 0, 0.716, 0, 0.713, 1.398, 0.857, 0.055);
box(tower, onyx, 0, 0.716, 0.429, 0.654, 1.313, 0.018);
const fans = [];
for (let j = 0; j < 3; j++) {
  let y = 0.313 + j * 0.41,
    fan = group(tower, 0, y, 0.46);
  fans.push(fan);
  for (let k = 0; k < 9; k++) {
    let b = group(fan);
    b.rotation.z = (k * 2 * PI) / 9;
    ball(b, trim, 0, 0.088, 0, 0.046, 0.092, 0.012).rotation.z = 0.34;
  }
  ball(fan, shell, 0, 0, 0.027, 0.053);
  mesh(
    tower,
    new T.TorusGeometry(0.179, 0.013, 10, 56),
    j % 2 ? purple : cyan,
    0,
    y,
    0.475,
  );
}
const pot = group(set, -1.499, 0, 0.277);
mesh(pot, new T.CylinderGeometry(0.176, 0.128, 0.312, 32), milk, 0, 0.161, 0);
for (let j = 0; j < 18; j++) {
  let p = group(pot, 0, 0.258, 0);
  p.rotation.y = 2.4 * j;
  p.rotation.z = 0.28 + (0.98 * (j % 7)) / 7;
  ball(p, j % 2 ? 0x30a27e : 0x1b704f, 0, 0.29, 0, 0.063, 0.307, 0.034);
}
const deckLight = add(
  set,
  new T.PointLight(0x93cfff, 1.42, 2.6),
  0,
  0.6,
  0.531,
);
function display(t) {
  const f = ui,
    rect = (x, y, w, h, col, r = 0) => {
      f.fillStyle = col;
      f.beginPath();
      f.roundRect(x, y, w, h, r);
      f.fill();
    };
  const label = (s, x, y, n, col = "#edeeff") => {
    f.fillStyle = col;
    f.font = "700 " + n + "px v";
    f.fillText(s, x, y);
  };
  const dot = (x, y, r, c) => {
    f.fillStyle = c;
    f.beginPath();
    f.arc(x, y, r, 0, 2 * PI);
    f.fill();
  };
  rect(0, 0, 1920, 1080, "#191829");
  rect(0, 0, 1920, 66, "#292839");
  ["#ff647a", "#ffd371", "#62e4bd"].forEach((c, i) =>
    dot(36 + i * 35, 32, 10, c),
  );
  rect(163, 9, 349, 66, "#39394f", 15);
  label("Live stream", 208, 49, 27);
  label("×     +", 464, 49, 30);
  rect(0, 65, 1920, 135, "#39394f");
  label("←    →    ↻", 39, 147, 43);
  rect(260, 79, 1440, 105, "#111421", 49);
  rect(642, 86, 636, 91, "#24253b", 42);
  label("★", 1608, 150, 39);
  dot(1815, 132, 34, "#8373f8");
  label("⋮", 1880, 149, 42);
  let name = "twitch.tv".slice(
    0,
    [4.73, 5, 5.22, 5.41, 5.66, 5.93, 6.36, 6.7, 6.98].filter((a) => t >= a)
      .length,
  );
  const width = (s) => {
    f.font = "700 78px v";
    return f.measureText(s).width;
  };
  let left = 960 - width("twitch.tv") / 2;
  label(name.slice(0, 6), left, 156, 78);
  label(name.slice(6), left + width("twitch"), 156, 78, "#ffce47");
  if (t < 7.36) rect(left + width(name) + 5, 101, 4, 62, "#78faff");
  rect(34, 229, 1352, 714, "#372255", 15);
  const sunset = f.createLinearGradient(0, 225, 0, 940);
  ["#34227e", "#c557bc", "#ffae79", "#523284", "#161344"].forEach((c, i) =>
    sunset.addColorStop(i / 4, c),
  );
  rect(34, 229, 1352, 714, sunset, 15);
  dot(737, 597, 176, "#ffda89");
  for (let j = 0; j < 4; j++) {
    f.fillStyle = ["#95408b", "#582e84", "#2a2060", "#21183f"][j];
    f.beginPath();
    f.moveTo(34, 924);
    for (let x = 34; x <= 1386; x += 4)
      f.lineTo(
        x,
        611 +
          j * 67 +
          76 * sin(0.008 * x + j + t * 0.22) +
          26 * sin(x * 0.021 + j + t * 0.37) +
          8 * cos(x * 0.059 - j),
      );
    f.lineTo(1386, 924);
    f.fill();
  }
  for (let j = 0; j < 30; j++)
    rect(
      55 + ((j * 217 + t * 123) % 1230),
      734 + j * 6,
      48 + 32 * cos(j),
      2,
      "#feaaab70",
    );
  rect(65, 261, 116, 48, "#d12958", 10);
  label("LIVE", 86, 296, 32);
  rect(56, 893, 1300, 6, "#60547d");
  rect(56, 893, 778 + 100 * sin(t), 6, "#b084ff");
  label("Ⅱ    ◀   )))", 66, 932, 26);
  label("HD     ⛶", 1238, 932, 25);
  dot(88, 1012, 39, "#6658ee");
  label("Sunset sessions", 152, 1027, 40);
  rect(1420, 229, 474, 819, "#232235", 17);
  label("Stream chat", 1545, 290, 37);
  for (let j = 0; j < 10; j++) {
    let y = 358 + j * 57;
    dot(1466, y, 16, ["#29dfab", "#f486a5", "#e7be3f"][j % 3]);
    rect(1504, y - 12, 92 + (j % 3) * 21, 10, "#ae96fc", 5);
    rect(1504, y + 7, 184 + 93 * cos(j * 5), 9, "#77748c", 4);
  }
  rect(1452, 954, 404, 61, "#42405b", 13);
  label("Send a message", 1482, 993, 24);
  const sheen = f.createLinearGradient(0, 0, 1920, 860);
  sheen.addColorStop(0, "#c9edff22");
  sheen.addColorStop(0.44, "#ffffff00");
  sheen.addColorStop(1, "#9b77ff13");
  rect(0, 0, 1920, 1080, sheen);
  screenMap.needsUpdate = true;
  fans.forEach((b, j) => (b.rotation.z = t * (6 + j)));
}
for (let i of [-1, 1]) {
  palm(home, i * 3.63, 0, -5.46, 1.52);
  box(home, 0x281d37, i * 1.58, 1.86, -1.83, 1.5, 5, 0.25);
  for (let j = 0; j < 16; j++)
    box(home, 0x583449, i * 1.57, j * 0.263, -1.672, 1.48, 0.216, 0.05);
  for (let j = 0; j < 3; j++) {
    box(
      home,
      i > 0 ? cyan : purple,
      i * (1.03 + j * 0.16),
      1.83,
      -1.57,
      0.03,
      2.94,
      0.038,
    );
    glow(
      home,
      i * (1.03 + j * 0.16),
      1.77,
      -1.46,
      1,
      i > 0 ? 0x16ecff : 0xc247ff,
      0.42,
    );
  }
  box(home, 0x19172c, i * 0.95, 0.972, 0.138, 0.35, 0.604, 0.341, 0.055);
  for (let j = 0; j < 2; j++) {
    ball(
      home,
      0x35345b,
      i * 0.95,
      0.87 + 0.274 * j,
      0.308,
      0.138,
      0.138,
      0.033,
    );
    mesh(
      home,
      new T.TorusGeometry(0.094, 0.01, 8, 40),
      j ? purple : cyan,
      i * 0.95,
      0.87 + 0.274 * j,
      0.344,
    );
  }
}
for (let j = 0; j < 7; j++)
  box(home, 0x36192d, 0, 3.03 + j * 0.174, -1.713, 2, 0.114, 0.12);
box(home, 0x231c36, 0, 1.49, -0.618, 1.05, 1.773, 0.258, 0.129);
box(home, 0x372958, 0, 1.49, -0.51, 1.023, 1.752, 0.099, 0.112);
for (let i of [-1, 1]) {
  box(set, onyx, i * 1.65, -0.453, 0.819, 0.128, 0.92, 0.134);
  box(set, trim, i * 1.65, -0.482, 1.24, 0.09, 0.078, 1.49);
}
box(set, plank(0x331928), 0, -0.796, 1, 8, 0.11, 5);
const backObjects = home.children.filter(
  (obj) => obj !== set && obj !== desk && obj !== cap && !obj.isLight,
);
const screenLight = add(
  home,
  new T.PointLight(0x77caff, 2.31, 4),
  0.86,
  1.63,
  1.74,
);
rim.color.set(0xbe54ff);
rim.position.set(-1.15, 2.12, -0.43);
rim.intensity = 6;
const tap = (t, i) =>
  (hold(t, -0.96, i > 0 ? 0.31 : 0.48, 0.12) + hold(t, 3.92, 7.22, 0.23)) *
  Math.pow(0.5 + 0.5 * cos(18 * t + (i * PI) / 2), 3);
function act(t) {
  for (let i of [-1, 1]) {
    const { b, capMat } = keys.get(i < 0 ? "T" : "V"),
      press = tap(t, i);
    b.position.y = 0.165 - 0.025 * press;
    capMat.emissive.setRGB(0.03, press * 0.41, press * 0.91);
  }
  const shock =
    hold(t, 1.73, 2.81, 0.26) +
    0.61 * hold(t, 20.674, 21.48, 0.219) +
    0.67 * hold(t, 8.31, 9.07, 0.25) +
    hold(t, -3.26, -2.33, 0.274);
  const grin =
    0.75 * hold(t, 3.03, 4.8, 0.528) +
    0.64 * hold(t, 9.44, 11.21, 0.35) +
    0.64 * hold(t, 19.41, 20.615, 0.41) +
    0.96 * hold(t, 21.582, 22.96, 0.41) +
    0.94 * hold(t, -2.13, -1.07, 0.34);
  const down = hold(t, -0.84, 0.49, 0.32) + 0.47 * hold(t, 19.7, 20.49, 0.29);
  const puzzled =
    0.87 * hold(t, 0.81, 1.641, 0.31) + 0.87 * hold(t, 7.79, 8.23, 0.22);
  const look = (u) =>
    -0.37 * hold(u, 0.5, 1.58, 0.35) +
    0.52 * hold(u, 2.84, 4.55, 0.381) -
    0.48 * hold(u, 7.41, 8.4, 0.4) +
    0.37 * hold(u, 9.29, 10.64, 0.48) +
    (0.23 - 0.46 * ease((u - 20.54) / 1.06)) * hold(u, 19.21, 22.22, 0.36) -
    0.34 * hold(u, -3.56, -2.78, 0.38);
  let nod = 0.078 * sin(10 * t) * grin;
  cap.position.set(
    0.166 * look(t - 0.168),
    0.51 + 0.054 * shock + 0.054 * spring(t, 1.78) + 0.018 * cos(6 * t),
    0.026 * grin,
  );
  cap.rotation.set(
    0.11 * down - 0.093 * shock,
    0.278 * look(t - 0.174),
    -0.078 * look(t) + nod * 0.48,
  );
  head.rotation.set(
    0.139 * down - 0.142 * shock - 0.079 * grin + nod + 0.034 * cos(5 * t),
    0.679 * look(t) + 0.052 * sin(4 * t),
    -0.188 * puzzled + 0.11 * grin + 0.05 * cos(3 * t) + 0.107 * spring(t, 1.9),
  );
  head.position.z = 0.092 * down - 0.093 * shock + 0.025 * sin(5 * t);
  curls.forEach(
    ([o, y], i) =>
      (o.position.y =
        y +
        0.033 * spring(t, 1.84 + 0.001 * i) +
        0.016 * sin(7 * t + i * 0.1) * grin),
  );
  const point = hold(t, 2.92, 4.37, 0.45) + hold(t, 9.2, 10.79, 0.43) + 0;
  arms[0](
    t,
    hold(t, 1.31, 2.54, 0.533) +
      hold(t, 7.63, 8.65, 0.42) +
      hold(t, -3.39, -2.68, 0.39),
    0,
    0,
    0,
  );
  arms[1](t, hold(t, -2.77, -1.93, 0.35), point, 0, 0);
  expression(
    t,
    shock,
    puzzled,
    grin,
    down - 0.54 * shock,
    0.4 * puzzled,
    look,
    spring,
  );
  lamp.intensity = 2.21 + shock * 0.77 + 0.17 * sin(t * 5);
}
function coin(p) {
  const b = group(p);
  mesh(b, new T.CylinderGeometry(0.168, 0.168, 0.04, 48), brass).rotation.x =
    PI / 2;
  for (let i of [-1, 1]) {
    mesh(
      b,
      new T.TorusGeometry(0.148, 0.009, 8, 44),
      0xffed70,
      0,
      0,
      i * 0.021,
    );
    const label = type(b, "$", 0, 0, i * 0.024, 1.12, 0.274, "#fff7ad");
    label.rotation.y = i < 0 ? PI : 0;
  }
  return b;
}
const coins = Array.from({ length: 28 }, () => coin(home));
function shower(t) {
  coins.forEach((c, j) => {
    const v = t + 3.84 - j * 0.064;
    const u = t < 0 ? v : t - 1.72 - j * 0.072;
    c.visible = u >= 0 && u < 1.51;
    c.position.set(
      (j % 2 ? 1 : -1) * (0.764 + 0.14 * sin(j * 4) + u * 0.218),
      0.77 + u * (4.7 + sin(j * 7)) - 4.66 * u * u,
      0.64 + cos(j * 31) * 0.65,
    );
    c.rotation.set(5 * u + j, 6 * u, j + u * 2);
  });
}
const coinHand = coin(home);
const flash = add(home, new T.PointLight(0xffa536, 0.05, 1.92), 0, 1, 0);
const dressing = group(home);
backObjects.push(dressing);
for (let i of [-1, 1]) {
  const cuff = group(eyelets, i * 0.113, 0.736, 0.253);
  mesh(cuff, new T.TorusGeometry(0.031, 0.009, 10, 24), brass);
  box(dressing, plank(0x995071), i * 1.57, 2.46, -1.38, 1.34, 0.091, 0.524);
  box(dressing, cyan, i * 1.57, 2.424, -1.139, 1.34, 0.01, 0.018);
  for (let k = 0; k < 6; k++) {
    let h = 0.26 + 0.169 * cos(2.41 * k);
    let spine = group(dressing, i * (1.422 + 0.122 * k), 2.523, -1.358);
    box(
      spine,
      [0x009d99, 0x244871, 0xff8a40, 0xea4779][k % 4],
      0,
      h / 2,
      0,
      0.103,
      h,
      0.28,
    );
    box(spine, milk, 0, h * 0.83, 0.143, 0.082, 0.014, 0.003);
  }
  for (let j = 0; j < 3; j++) {
    let a = j * 0.1;
    tube(
      dressing,
      0x2e1b35,
      0.011,
      [i * 1.21, 2.52, -1.298],
      [i * (1.195 + a), 2.12, -1.12],
      [i * (1.28 - a), 1.7 + a, -1.15],
    );
    for (let k = 0; k < 7; k++)
      ball(
        dressing,
        0x137453,
        i * (1.221 + 0.048 * sin(j + k * 2)),
        2.45 - 0.105 * k + 0.023 * j,
        -1.13 + a * 0.5,
        0.067,
        0.093,
        0.037,
      ).rotation.z = sin(k * 3 + j);
  }
  for (let k = 0; k < 11; k++) {
    let a = k * 0.59;
    ball(
      head,
      trim,
      i * 0.775,
      0.139 * sin(a) - 0.016,
      0.139 * cos(a) + 0.028,
      0.009,
    );
  }
}
const motes = [];
for (let j = 0; j < 66; j++) {
  const a = 2.399 * j;
  const o = ball(
    home,
    flat(j % 2 ? 0xffbf89 : 0x82dfff),
    1.83 * cos(a),
    1.81 + 1.63 * sin(a),
    -0.9 + 0.64 * sin(j * 96),
    0.0038 + (0.004 * (j % 4)) / 4,
  );
  motes.push([o, o.position.y]);
}
const heroSpot = group(head, 0, 0.023, 0.538);
function perform(t) {
  const flip = clamp((t - 20.65) / 1.12);
  const catchBeat = hold(t, 21.71, 22.16, 0.21);
  const recoil = spring(t, 1.81) + 0.73 * spring(t, -3.11);
  const watch = hold(t, 20.31, 22.29, 0.37);
  const up = sin(PI * flip);
  head.rotation.x +=
    0.035 * recoil +
    0.129 * hold(t, 1.27, 1.63, 0.185) +
    (0.103 - 0.37 * up) * watch;
  head.rotation.y += watch * (0.23 - 0.39 * flip) + 0.056 * spring(t, 2.83);
  head.rotation.z += 0.154 * catchBeat - 0.089 * hold(t, 9.4, 10.13, 0.28);
  cap.rotation.z += 0.061 * recoil - 0.078 * watch;
  cap.position.y -= 0.046 * catchBeat + 0.049 * hold(t, 1.38, 1.64, 0.176);
  cap.position.z +=
    0.132 * hold(t, 1.02, 1.73, 0.37) -
    0.08 * recoil +
    0.074 * hold(t, 9.13, 10.36, 0.384);
  motes.forEach(([o, y], j) => (o.position.y = y + 0.169 * cos(t + j)));
  screenLight.intensity = 2.11 + 0.41 * sin(7 * t) + 0.61 * watch;
  coinHand.visible = t >= 19.98 && t < 22.81;
  coinHand.position.set(
    0.498 - 0.886 * flip,
    1.338 + 4.84 * flip * (1 - flip) - 0.088 * catchBeat,
    0.796 + 0.14 * up,
  );
  coinHand.rotation.set(
    0.27 * up,
    flip * PI * 4 + 0.29 * sin(t * 4),
    0.15 - 0.32 * flip,
  );
  flash.position.copy(coinHand.position);
  flash.position.z -= 0.19;
  flash.intensity = coinHand.visible ? 0.49 : 0;
}

function player(t, cover) {
  act(t);
  atmosphere(t);
  shower(t);
  perform(t);
  if (!cover && t >= -0.488 && t < 0.745) {
    dolly(t, [
      [-2, -1, 2, 0.24, 0, 0.85, 0.76, -12],
      [-0.53, -0.451, 1.645, 0.121, 0.077, 0.928, 0.746, -7],
      [0.048, -0.121, 1.768, 0.183, 0.095, 0.942, 0.776, 2],
      [0.79, 0.46, 1.755, 0.322, 0.131, 0.932, 0.786, 8],
      [1.7, 1.45, 1, 0.66, 0.4, 0.95, 0.73, 6],
    ]);
    focusBetween(keys.get("T").b, keys.get("V").b, ease((t + 0.18) / 0.61), 6);
    paint();
    return;
  }
  if (cover) camera(0.39 * sin(7 * t), 1.94, 3.484, 0, 1.654, 0);
  else if (t < 5)
    dolly(t, [
      [-6, 3, 3, 5, 0, 1.7, 0, 0],
      [-4, 2, 1.43, 4.44, 0, 1.46, 0, 9],
      [-2.55, 0.11, 1.61, 3.842, 0, 1.664, 0, -5],
      [-1.52, -1.11, 1.91, 3.77, 0, 1.6, 0, -1],
      [-0.36, -0.6, 2.39, 3.26, 0, 1.22, 0.426, 6],
      [0.46, 0.51, 2.12, 3.81, 0, 1.584, 0.26, 3],
      [1.39, 0.517, 1.551, 3.92, 0, 1.64, 0, -6],
      [2.07, 0.12, 1.893, 3.11, 0, 1.732, 0, 3],
      [2.74, -0.31, 1.893, 3.51, 0, 1.667, 0, -2],
      [3.7, 0.767, 1.42, 4.28, 0.115, 1.53, 0.04, 6],
      [4.49, 2.14, 2.53, 4.72, 0.23, 1.34, 0.54, 8],
      [6, 3, 3, 5, 0, 1.6, 0, 2],
    ]);
  else if (t > 19) {
    dolly(t, [
      [18, -4, 2.8, 5, 0, 1, 0, 8],
      [19.9, -1.22, 1.71, 4.465, 0.21, 1.481, 0.3, 6],
      [20.52, -0.363, 1.449, 3.778, 0.19, 1.563, 0.21, 2],
      [21.23, 0.487, 1.59, 4.092, 0, 2.013, 0.369, -4],
      [21.92, 1.13, 1.896, 4.292, -0.21, 1.58, 0.235, -6],
      [22.44, 0.518, 1.744, 3.888, -0.17, 1.572, 0.24, 1],
      [22.92, -0.23, 1.427, 3.057, -0.24, 1.379, 0.48, 8],
      [24, -1.3, 1, 2, -0.5, 1, 0.7, 13],
    ]);
    focusBetween(
      heroSpot,
      coinHand,
      0.36 + 0.44 * hold(t, 20.49, 21.74, 0.32),
      9,
    );
    paint();
    return;
  } else {
    let u = t < 12 ? t - 8 : t - 20;
    camera(
      -1.45 + u * 0.93,
      1.77 + 0.32 * cos(2 * u),
      3.66 + 0.62 * sin(1.83 * u),
      0.06,
      1.634,
      0.04,
    );
    cam.rotateZ(0.082 * cos(2 * u));
  }
  expose(sea, head, 0.497, 10);
  paint();
}
const islands = group(coast);
for (let j = 0; j < 83; j++) {
  let a = (j / 83) * PI * 2,
    x = 12 * cos(a) + 0.9 * cos(4 * a),
    z = -10 + 8 * sin(a) + 0.9 * sin(5 * a);
  if (j > 15 && j < 21) continue;
  ball(islands, 0xe9c78a, x, -0.132, z, 1.61, 0.348, 1.18);
  ball(islands, 0x44743b, x, 0.039, z, 1.28, 0.219, 0.796);
  if (j % 2 === 0) palm(islands, x, 0.134, z, 0.32 + 0.247 * rand());
  if (j % 3 === 0) {
    let h = group(islands, x + 0.345, 0.196, z - 0.27);
    h.rotation.y = a;
    box(h, milk, 0, 0.155, 0, 0.641, 0.372, 0.412);
    box(h, blue, 0, 0.203, 0.213, 0.253, 0.177, 0.021);
    for (let i of [-1, 1])
      box(
        h,
        j % 2 ? 0x28769a : 0x9c3332,
        0,
        0.384,
        0.158 * i,
        0.71,
        0.043,
        0.382,
      ).rotation.x = 0.32 * i;
  }
}
wave.fragmentShader = wave.fragmentShader.replace(
  "gl_FragColor=vec4(col,1.);",
  `
vec2 v=(p+vec2(0.,10.))/vec2(12.,8.);
float d=length(v)+ripple.x*.1;
col=mix(col,vec3(.017,.47,.51)+.27*ripple.y,.7*(1.-smoothstep(.6,1.47,d))*(1.-f*.88));
col+=vec3(.22,.43,.39)*exp(-32.*abs(d-1.19+.033*sin(14.*atan(v.y,v.x)+.85*t)))*smoothstep(-.3,.13,ripple.y);
gl_FragColor=vec4(col,1.);`,
);
const jetty = group(coast, 5.93, 0, -3.4);
for (let j = 0; j < 43; j++) {
  box(jetty, plank(0x965437), 0, 0.31, -j * 0.157, 1.043, 0.066, 0.148);
  if (j % 5 === 0)
    for (let i of [-1, 1])
      box(jetty, 0x4e3029, i * 0.465, 0.235, -j * 0.157, 0.089, 0.78, 0.086);
}
const skiff = group(coast, 4.15, 0, -9.7);
ball(skiff, 0xd64e30, 0, 0.063, 0, 0.264, 0.258, 1.345);
ball(skiff, milk, 0, 0.164, 0, 0.278, 0.198, 1.294);
ball(skiff, 0x784634, 0, 0.261, 0, 0.205, 0.126, 1.113);
for (let i of [-1, 1]) {
  ball(skiff, milk, 0.918 * i, 0.046, 0, 0.052, 0.063, 1.165);
  for (let k of [-1, 1])
    tube(
      skiff,
      milk,
      0.028,
      [0, 0.301, 0.65 * k],
      [i * 0.78, 0.259, 0.65 * k],
      [i * 0.918, 0.064, 0.65 * k],
    );
}
for (let j = 0; j < 43; j++) {
  const a = (2 * PI * j) / 43,
    x = 12 * cos(a) + 0.9 * cos(4 * a),
    z = -10 + 8 * sin(a) + 0.9 * sin(5 * a);
  if (j > 7 && j < 11) continue;
  for (let k = 0; k < 9; k++) {
    let b = 2.4 * k + 0.73 * j;
    let shrub = mesh(
      islands,
      new T.IcosahedronGeometry(0.18, 1),
      [0x367344, 0x43834f, 0x74a740][k % 3],
      x + 0.87 * cos(b),
      0.243 + 0.067 * sin(j * b),
      z + 0.55 * sin(b),
    );
    shrub.scale.set(1.31, 0.67, 1.21);
  }
  if (j % 3 === 1) palm(islands, x + 0.67, 0.117, z - 0.47, 0.32);
}
for (let j = 0; j < 9; j++) {
  let z = -3.4 - j * 0.785;
  for (let i of [-1, 1]) {
    mesh(
      jetty,
      new T.TorusGeometry(0.066, 0.01, 10, 24),
      0xdebb82,
      i * 0.465,
      0.58,
      -j * 0.785,
    ).rotation.x = PI / 2;
    if (j < 8)
      tube(
        jetty,
        0xb98d52,
        0.013,
        [0.465 * i, 0.56, -j * 0.785],
        [0.465 * i, 0.424, -j * 0.785 - 0.392],
        [0.465 * i, 0.56, -j * 0.785 - 0.785],
      );
    for (let k = 0; k < 4; k++)
      ball(
        jetty,
        0x623e2d,
        0.35 * i,
        0.349,
        -j * 0.785 - 0.157 * k,
        0.012,
        0.006,
        0.012,
      );
  }
}
for (let k = -2; k < 3; k++)
  box(skiff, plank(0xb98249), 0, 0.384, k * 0.337, 0.404, 0.043, 0.12, 0.01);
tube(
  skiff,
  0xffefde,
  0.018,
  [0, 0.21, 1.27],
  [0, 0.282, 1.34],
  [0, 0.55, 1.36],
);
box(skiff, 0x3abdc0, 0, 0.478, 1.461, 0.018, 0.103, 0.19);
for (let j = 0; j < 9; j++) {
  const a = 1.5 + j * 1.67;
  const c = group(coast, 4.17 + cos(a) * 1.1, 0.027, -10.36 + 0.3 * j);
  for (let k = 0; k < 4; k++) {
    let q = k * 0.35 + 0.26 * j;
    ball(
      c,
      flat(0x68c6ca),
      sin(q) * 0.196,
      0,
      cos(q) * 0.196,
      0.016,
      0.008,
      0.027,
    );
  }
}

function fly(t) {
  let u = t - 10.79;
  atmosphere(u);
  skiff.position.y = 0.04 * sin(4 * u);
  skiff.rotation.z = 0.08 * cos(4 * u);
  dolly(u, [
    [-2, 8, 1, 5, 6, 1, -6, 0],
    [-0.1, 6.08, 0.802, -3.64, 5.81, 0.42, -8, -7],
    [0.68, 5.29, 1.469, -6.65, 4.28, 0.366, -9.8, 8],
    [1.3, 2.29, 5.556, -5.01, 3.73, 0.03, -10.4, 16],
    [2.26, -0.2, 30, -4.92, 0, 0.13, -10, -3],
    [3.15, -1, 74, -8, 0, 0, -10, -37],
    [4, 0, 113, -8, 0, 0, -10, -62],
  ]);
  R.render(sea, cam);
  paint();
}
const digital = scene(0x100f2d),
  panel = group(digital);
digital.fog = new T.FogExp2(0x120d32, 0.047);
const neon = add(digital, new T.PointLight(0x17ecff, 11, 8), -2, 2, 1);
add(digital, new T.PointLight(0xff4b99, 12, 8), 2, -1, 1);
for (let j = 0; j < 98; j++) {
  const a = j * 2.4,
    r = 2 + rand() * 3.6;
  box(
    digital,
    j % 3 ? 0x35235b : j % 2 ? cyan : purple,
    cos(a) * r,
    sin(a) * r,
    -rand() * 12,
    0.012,
    0.012,
    rand() * 2 + 0.23,
  );
}
function type(p, str, x, y, z, w, h, col = "#fff") {
  const c = document.createElement("canvas");
  c.width = 1280;
  c.height = 288;
  const f = c.getContext("2d");
  f.textAlign = "center";
  f.textBaseline = "middle";
  f.font = "700 219px v";
  f.fillStyle = col;
  f.fillText(str, 640, 139, 1240);
  const map = new T.CanvasTexture(c);
  map.colorSpace = T.SRGBColorSpace;
  return mesh(
    p,
    new T.PlaneGeometry(w, h),
    new T.MeshBasicMaterial({ map, transparent: true, depthWrite: false }),
    x,
    y,
    z,
  );
}
const duo = group(panel);
const tiles = ["T", "V"].map((s, i) => {
  let b = group(duo, (i - 0.5) * 1.01, 0, 0);
  box(b, shell, 0, 0, -0.072, 0.952, 0.951, 0.28, 0.088);
  box(b, cyan, 0, 0, -0.025, 0.956, 0.955, 0.034, 0.08);
  box(b, 0x00a599, 0, 0, 0.089, 0.922, 0.92, 0.228, 0.086);
  for (const a of [0, PI / 2])
    box(b, trim, 0, 0, -0.243, 0.324, 0.088, 0.13, 0.026).rotation.z = a;
  box(b, 0x22cec7, 0, 0.007, 0.138, 0.877, 0.85, 0.269, 0.1);
  type(b, s, 0, 0, 0.279, 3.61, 0.78, "#121733");
  return b;
});
const office = scene(0xffdfae);
office.children[1].position.set(4, 7, -3);
office.children[2].position.set(-3, 3, 4);
office.children[2].intensity = 1.36;
box(office, plank(0x89482e), 0, -0.18, 0, 12, 0.16, 12);
const folio = group(office);
folio.rotation.y = -0.085;
box(folio, 0x06454a, 0, -0.06, 0, 2.52, 0.08, 3.44, 0.04);
box(folio, 0xe4c58b, 0, -0.012, 0, 2.28, 0.02, 3.2, 0.008);
const [paper, print] = surface(1710, 2400);
paper.fillStyle = "#ffe6bb";
paper.fillRect(0, 0, 1710, 2400);
for (let i = 0; i < 80000; i++) {
  paper.fillStyle = i % 2 ? "#98592216" : "#fffeda44";
  paper.fillRect(rand() * 1710, rand() * 2400, rand() * 5, 2);
}
paper.strokeStyle = "#176167";
for (const n of [52, 65, 100, 128]) {
  paper.lineWidth = n === 65 ? 12 : 3;
  paper.strokeRect(n, n, 1710 - 2 * n, 2400 - 2 * n);
}
function rosette(x, y, r, n) {
  paper.lineWidth = 2;
  for (let k = 0; k < n; k++) {
    paper.beginPath();
    paper.ellipse(x, y, r, r * 0.67, (k * PI) / n, 0, 2 * PI);
    paper.stroke();
  }
}
for (let x of [144, 1566]) for (let y of [144, 2256]) rosette(x, y, 98, 13);
paper.strokeStyle = "#bd853b";
rosette(855, 357, 168, 18);
for (let j = 0; j < 6; j++) {
  paper.beginPath();
  for (let x = 242; x < 1468; x++)
    paper.lineTo(x, 345 + 17 * sin(x * 0.042 + j * 0.5) + j * 9);
  paper.stroke();
}
paper.textAlign = "center";
paper.font = "bold 550px Georgia";
paper.fillStyle = "#bd8234";
paper.fillText(".tv", 855, 966);
paper.fillStyle = "#073652";
paper.fillText(".tv", 855, 953);
for (let k = 0; k < 13; k++) {
  paper.fillStyle = "#275b605e";
  paper.fillRect(267, 1080 + k * 50, k % 5 === 4 ? 590 : 1140, 9);
}
paper.strokeStyle = "#123864";
paper.lineWidth = 6;
for (let x of [276, 990]) {
  paper.beginPath();
  paper.moveTo(x, 2010);
  paper.bezierCurveTo(x + 440, 1750, x, 1730, x + 108, 2050);
  for (let k = 1; k < 9; k++)
    paper.quadraticCurveTo(
      x + 24 + 40 * k,
      1820 + rand() * 200,
      x + 92 + 40 * k,
      1990 - rand() * 100,
    );
  paper.stroke();
  paper.fillRect(x, 2070, 444, 5);
}
mesh(
  folio,
  new T.PlaneGeometry(2.28, 3.2),
  new T.MeshStandardMaterial({ map: print }),
  0,
  0,
  0,
).rotation.x = -PI / 2;
function disc(p, r, h, y, m) {
  return mesh(p, new T.CylinderGeometry(r, r, h, 72), m, 0, y, 0);
}
function stampRim(p, r, h, y, m) {
  mesh(p, new T.TorusGeometry(r, h, 10, 72), m, 0, y, 0).rotation.x = PI / 2;
}
const pen = group(folio, -1.18, 0.066, 0.21);
pen.rotation.set(PI / 2, 0, -0.16);
disc(pen, 0.063, 1.69, 0, 0x081b32);
for (const y of [-0.84, -0.55, -0.51, 0.47, 0.76, 0.84])
  stampRim(pen, 0.06, 0.009, y, brass);
mesh(pen, new T.CylinderGeometry(0.009, 0.057, 0.22), brass, 0, 0.95, 0);
box(pen, brass, 0, -0.62, -0.069, 0.028, 0.4, 0.023);
const die = group(folio, 0.18, 0, 0.266),
  mark = group(folio, 0.18, 0, 0.266);
disc(die, 0.395, 0.052, 0.026, 0x211324);
disc(die, 0.415, 0.115, 0.108, brass);
stampRim(die, 0.4, 0.016, 0.159, brass);
const lacquer = new T.MeshStandardMaterial({
  color: 0x5e1520,
  roughness: 0.235,
});
mesh(
  die,
  new T.LatheGeometry(
    [
      [0.4, 0.161],
      [0.38, 0.205],
      [0.23, 0.23],
      [0.18, 0.265],
      [0.13, 0.34],
      [0.119, 0.46],
      [0.155, 0.59],
      [0.22, 0.69],
      [0.248, 0.79],
      [0.237, 0.88],
      [0.19, 0.954],
      [0.1, 0.99],
      [0, 1],
    ].map(([x, y]) => new T.Vector2(x, y)),
    80,
  ),
  lacquer,
);
stampRim(die, 0.151, 0.027, 0.322, brass);
stampRim(die, 0.13, 0.012, 0.372, brass);
disc(mark, 0.374, 0.017, 0.01, 0xa71617);
stampRim(mark, 0.35, 0.017, 0.023, 0xea3421);
stampRim(mark, 0.284, 0.008, 0.021, 0xffb340);
for (let i = 0; i < 36; i++)
  ball(
    mark,
    0xffbd57,
    0.315 * sin((i * PI) / 18),
    0.02,
    0.315 * cos((i * PI) / 18),
    0.009,
  );
for (const [x, z, w, a] of [
  [-0.109, 0.051, 0.218, -0.74],
  [0.067, 0.007, 0.351, 0.839],
])
  box(mark, 0xffe9a2, x, 0.03, z, w, 0.025, 0.068, 0.012).rotation.y = a;

for (let k = 0; k < 11; k++) {
  box(office, 0x184655, 0, 0.13 + k * 0.37, -6, 24, 0.14, 0.32).rotation.x =
    -0.44;
}
for (let x = -10; x < 11; x += 2.5)
  box(office, 0x173b46, x, 2, -5.8, 0.128, 5, 0.23);
for (let j = 0; j < 6; j++) {
  const book = group(
    office,
    (j % 2 ? 1 : -1) * 2.22,
    Math.floor(j / 2) * 0.242 + 0.025,
    -1.63,
  );
  book.rotation.y = 0.32 * sin(j * 4.1);
  box(book, 0xfcdb9c, 0, 0, 0, 1.35, 0.204, 1.8);
  for (let y of [-0.109, 0.109])
    box(book, [blue, 0x783038, 0x095550][j % 3], 0, y, 0, 1.4, 0.024, 1.85);
}
const [edge, edgeMap] = surface(1024, 64);
for (let j = 0; j < 1024; j++) {
  let l = 49 + 15 * sin((PI * j) / 8) + 9 * cos((PI * j) / 128);
  edge.fillStyle = "hsl(38,95%," + l + "%)";
  edge.fillRect(j, 0, 1, 64);
}
const reeded = new T.MeshStandardMaterial({
  map: edgeMap,
  roughness: 0.27,
  metalness: 0.21,
});
const minted = [];
for (const [x, z, count] of [
  [0.1, 0.27, 8],
  [-0.58, 0.57, 5],
  [0.71, 0.68, 7],
  [0.11, 1, 4],
  [-0.73, -0.04, 3],
]) {
  for (let i = 0; i < count; i++) {
    let c = coin(folio);
    c.children[0].material = [reeded, brass, brass];
    c.scale.setScalar(1.64);
    c.rotation.order = "YXZ";
    c.rotation.y = 0.24 * sin(i * 57 + x);
    minted.push({
      c,
      x: x + 0.014 * sin(i * 5),
      z,
      y: 0.05 + 0.095 * i,
      at: 25.205 + i * 0.174 + z * 0.37,
    });
  }
}
const focal = group(folio);
function licenseShot(t) {
  const lift = 1 - ease((t - 23.22) / 0.38) + ease((t - 23.77) / 0.66);
  die.position.y = lift * 3.1;
  die.rotation.z = -lift * 0.46;
  die.position.x = 0.18 + lift * 0.72;
  mark.visible = t >= 23.6;
  for (const { c, x, z, y, at } of minted) {
    const u = t - at;
    c.visible = u > -0.38;
    c.position.set(
      x,
      y +
        22 * Math.min(0, u) ** 2 +
        (u > 0 ? 0.062 * Math.abs(sin(u * 28)) * Math.exp(-15 * u) : 0),
      z,
    );
    c.rotation.x = -PI / 2 + Math.min(0, u) * 2;
  }
  if (t < 24.82) {
    dolly(t, [
      [22, -2, 4, 3, 0, 0, 0, -15],
      [22.78, -0.94, 4.32, 2.8, 0, 0, 0, -9],
      [23.6, 0.27, 3.37, 2.23, 0.08, 0, 0.15, 4],
      [24.2, 0.48, 3.87, 1.39, 0.04, 0, 0.15, 6],
      [24.84, 0.32, 4.51, 0.61, 0, 0, 0.1, 1],
      [25, 0, 5, 0.3, 0, 0, 0, 0],
    ]);
    cam.position.y -= 0.085 * Math.exp(-23 * Math.abs(t - 23.6));
    focal.position.set(0.1, 0, 0.1);
  } else {
    dolly(t, [
      [24, -4, 3, 2, 0, 0, 0, -10],
      [24.78, -2.03, 2.1, 3.26, 0, 0.23, 0.52, -6],
      [25.86, -0.1, 1.57, 3.95, 0, 0.45, 0.54, 0],
      [26.95, 2.27, 1.25, 3.19, 0, 0.55, 0.54, 5],
      [27.4, 3, 1, 2, 0, 0.6, 0.54, 6],
    ]);
    focal.position.set(0.1, 0.4, 0.52);
  }
  expose(office, focal, 0, 6);
  paint();
}
function tech(t) {
  if (t >= 22.81) return licenseShot(t);
  let v = t - 7.94;
  tiles.forEach((b, i) => {
    let a = ease((v - 0.12 * i) / 0.49);
    b.rotation.set(
      (1 - a) * PI * 1.61,
      0.38 * sin(v * 3 + i),
      0.117 * cos(v * 4 + i),
    );
    b.position.y = 0.108 * cos(v * 4 + i) + (1 - a) * (i ? 1 : -1) * 1.42;
  });
  camera(
    1.21 * cos(v * 2),
    0.73 * sin(v * 3),
    5.91 + 0.66 * cos(v * 2.64),
    0,
    0,
    0,
  );
  cam.rotateZ(0.13 * sin(v * 3));
  R.render(digital, cam);
  paint();
}
const loc = group(earth);
const pins = [
  [179.19, -8.52],
  [-2.1, 54.32],
].map(([lon, lat]) => {
  const a = (lon * PI) / 180,
    b = (lat * PI) / 180;
  const p = group(
    loc,
    2.046 * cos(a) * cos(b),
    2.046 * sin(b),
    -2.046 * sin(a) * cos(b),
  );
  p.quaternion.setFromUnitVectors(
    new V(0, 0, 1),
    p.position.clone().normalize(),
  );
  ball(p, flat(0xffb108), 0, 0, 0, 0.034);
  mesh(p, new T.TorusGeometry(0.069, 0.008, 12, 54), flat(0xffdf63));
  glow(p, 0, 0, 0.02, 0.354, 0xffaf14, 0.9);
  return p;
});
function globeShot(t) {
  const u = t - 13.15,
    uk = hold(t, 15.27, 17.37, 0.68);
  earth.rotation.order = "XYZ";
  earth.rotation.x = -0.149 + 1.097 * uk;
  earth.rotation.y =
    -PI / 2 - (179.19 * PI) / 180 + 3.164 * uk + 0.821 * (1 - ease(u / 1.59));
  clouds.rotation.y = 0.023 * u;
  pins.forEach((p, i) => {
    p.visible = i ? uk > 0.995 : t >= 14.74 && uk < 0.005;
    p.scale.setScalar(1 + 0.108 * sin(11 * t));
  });
  camera(
    0,
    0,
    10.8 -
      6.59 * ease(u / 1.78) +
      4.6 * sin(uk * PI) +
      0.84 * ease((u - 5.68) / 0.91),
    0,
    0.02,
    0,
  );
  cam.rotateZ(0.24 * sin(u * 2.95));
  R.render(space, cam);
  paint();
}
const cues = [
  [0, "These two letters"],
  [0.89, "earned one country"],
  [1.77, "$5.5 million.", 1],
  [3.05, "You’ve probably"],
  [3.72, "seen them"],
  [4.37, "at the end of"],
  [5.21, "a web address."],
  [6.34, null],
  [9.14, "It actually"],
  [9.92, "stands for"],
  [10.34, "a country.", 1],
  [11.26, "Nine islands"],
  [12.06, "in the Pacific.", 1],
  [12.99, "Can you name it?"],
  [13.72, null],
  [14.74, "Tuvalu!", 1],
  [15.41, "Just like .uk"],
  [16.45, "is for the"],
  [16.99, "United Kingdom,"],
  [18, ".tv belongs"],
  [18.96, "to Tuvalu.", 1],
  [20, "And for video"],
  [20.93, "websites,"],
  [21.51, "those letters"],
  [22.06, "were perfect.", 1],
  [22.86, "So Tuvalu"],
  [23.32, "licensed the rights"],
  [24.31, "to run it."],
  [25.04, "In 2017 alone,"],
  [26.47, "the fees brought in"],
  [27.27, "US$5.5 million.", 1],
  [29.4, "Which is how…"],
  [30.34, null],
];
function shot(t, cover) {
  home.visible =
    t < 4.34 ||
    (t >= 8.97 && t < 10.79) ||
    (t >= 19.98 && t < 22.81) ||
    t >= 26.89;
  coast.visible = t >= 10.79 && t < 13.15;
  water.visible = coast.visible || home.visible;
  set.visible = t >= 4.34 && t < 7.94;
  eyelets.visible = !(t >= 29.912 || t < 0.745);
  head.visible = !(t >= 29.912 || t < 0.745) && !set.visible;
  coinHand.visible = false;
  flash.intensity = 0;
  cap.visible = !set.visible;
  for (const o of backObjects) o.visible = !set.visible;
  if (set.visible) {
    home.visible = true;
    display(t);
    atmosphere(t);
    act(t);
    shower(t);
    for (const c of coins) c.visible = false;
    dolly(t, [
      [3, -2, 2, -4, 0, 1.42, 1, 5],
      [4.21, -2.14, 2.28, -3.51, 0.12, 1.367, 1.58, 6],
      [4.99, -0.95, 1.887, -4.22, -0.352, 1.424, 1.58, 1],
      [5.53, 0.36, 1.941, -2.88, 0, 1.58, 1.72, -4],
      [6.39, 0.32, 2.117, -0.74, 0, 2.06, 1.745, -1],
      [7.35, -0.14, 2.119, -0.064, 0, 2.147, 1.754, 1],
      [7.77, -0.08, 2.132, -0.001, 0, 2.147, 1.754, 0],
      [8.16, 0.52, 2.29, 1.11, 0, 2.143, 1.754, -9],
      [9, 0.65, 2.5, 1.5, 0, 2.2, 1.7, -17],
    ]);
    expose(sea, target, 0, 6);
    paint();
  } else if (home.visible) player(t >= 26.89 ? t - duration : t, cover);
  else if (coast.visible) fly(t);
  else if (t >= 13.15 && t < 19.98) globeShot(t);
  else tech(t);
}
window.draw = (t, cover = false) => {
  if (t === duration) t = 0;
  const blur =
    !cover &&
    [
      0.745, 29.912, 4.34, 7.94, 8.97, 10.79, 13.15, 19.98, 22.81, 24.82, 26.89,
    ].every((a) => Math.abs(t - a) > 0.012) &&
    [
      [0.56, 2.1],
      [3.3, 4.4],
      [5.34, 6.38],
      [7.94, 8.62],
      [10.74, 13.34],
      [15.3, 16.01],
      [17.39, 18.12],
      [22.81, 24.1],
      [25.4, 27.91],
    ].some(([a, b]) => t >= a && t < b);
  if (blur) {
    for (let [j, dt] of [-0.006, 0.006, 0].entries()) {
      ctx.globalAlpha = 1 / (j + 1);
      shot(t + dt, false);
    }
    ctx.globalAlpha = 1;
  } else shot(t, cover);
  ctx.fillStyle = vignette;
  ctx.fillRect(0, 0, W, H);
  if (cover) {
    text("Two letters.", 1200, 117);
    text("$5.5 million?!", 1338, 122, "#ffda38");
  } else {
    let [a, s, g] = cues.filter(([i]) => t >= i).at(-1);
    if (s)
      text(
        s,
        1306,
        (g ? 114 : 88) * (1 + 0.067 * Math.exp(-21 * (t - a))),
        g ? "#ffda38" : "white",
      );
    if (t >= 13.72 && t < 14.74)
      for (let j = 0; j < 3; j++) {
        ctx.beginPath();
        ctx.arc(460 + 80 * j, 1297, 20, 0, PI * 2);
        ctx.fillStyle = t >= 13.76 + j * 0.29 ? "#ffcb32" : "#ffffff99";
        ctx.fill();
      }
    promo(t, 14.39, 16.11);
  }
  return canvas.toDataURL("image/jpeg", 0.95);
};
