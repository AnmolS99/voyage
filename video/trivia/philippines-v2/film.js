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
const skin = new T.MeshStandardMaterial({ color: 0xc5714e, roughness: 0.71 });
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
  facePos.setXYZ(j, x * (1 + 0.084 * blush), y, z + 0.058 * blush + 0.04 * lip);
  tones.push(1, 1 - 0.46 * blush, 1 - 0.23 * blush);
}
face.geometry.setAttribute("color", new T.Float32BufferAttribute(tones, 3));
face.geometry.computeVertexNormals();
skin.vertexColors = true;
const warm = 0xd98155;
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
ball(head, 0xd97551, 0, -0.09, 0.546, 0.075, 0.058, 0.071);
ball(head, 0xf09769, -0.014, -0.072, 0.592, 0.036, 0.019, 0.017);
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
      0.14 * hold(t, 2.37, 2.54, 0.075) -
      0.5 * hold(t, 5.69, 6.12, 0.09);
    const focus = shader.uniforms.gaze.value;
    focus.set(
      0.082 * glance -
        i * 0.009 +
        0.003 * sin(11 * t) +
        0.014 * hold(t, -1.65, 0.52),
      -0.056 * down + 0.022 * shock - 0.011 * puzzled + 0.005 * cos(t * 6),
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
        (1 - blink) * round * (0.141 * stretch - 0.023 * grin + 0.021 * x * i);
      const bottom =
        curve - (1 - blink) * round * (0.115 * stretch - 0.017 * grin);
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
        y + (v - 0.5) * 0.03 * Math.sqrt(1 - x * x) * (0.96 - 0.23 * x * i),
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
      -3.4, -2.63, -1.29, 0.46, 1.414, 2.76, 4.18, 5.25, 6.53, 10.23, 11.4,
      13.14, 14.85, 22.42, 23.57, 24.98,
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
const curlInk = new T.MeshStandardMaterial({
  color: 0x301426,
  roughness: 0.45,
});
const ribbon = new T.MeshStandardMaterial({
  color: 0xd31237,
  bumpMap: weave,
  bumpScale: 0.01,
});
const buns = [],
  earrings = [];
head.scale.set(0.965, 1.043, 1);
ball(head, hair, 0, 0.277, -0.076, 0.628, 0.443, 0.569);
for (let i of [-1, 1]) {
  const puff = group(head, i * 0.433, 0.445, -0.126);
  buns.push(puff);
  ball(puff, hair, i * 0.122, 0.12, 0, 0.307, 0.31, 0.319);
  for (let k = 0; k < 41; k++) {
    const h = k / 20 - 1,
      r = Math.sqrt(1 - h * h),
      a = k * 2.4;
    let c = ball(
      puff,
      k % 4 ? hair : curlInk,
      i * 0.131 + 0.27 * r * sin(a),
      0.133 + 0.268 * h,
      0.281 * r * cos(a),
      0.096,
      0.095,
      0.097,
    );
    c.rotation.z = a;
  }
  const bow = group(puff, i * 0.02, 0.042, 0.339);
  for (let j of [-1, 1]) {
    ball(bow, ribbon, j * 0.088, 0.018, 0, 0.118, 0.078, 0.059).rotation.z =
      j * 0.44;
    tube(
      bow,
      ribbon,
      0.034,
      [0, 0, 0.011],
      [j * 0.069, -0.07, 0.008],
      [j * 0.116, -0.141, 0.024],
    );
  }
  ball(bow, brass, 0, 0, 0.052, 0.049);
  bow.rotation.z = -i * 0.61;
  const e = group(head, i * 0.568, -0.147, 0.109);
  ball(e, brass, 0, 0, 0, 0.033);
  mesh(e, new T.TorusGeometry(0.049, 0.01, 10, 32), brass, 0, -0.062, 0);
  ball(e, 0xfae2cd, 0, -0.118, 0, 0.024, 0.038, 0.024);
  earrings.push(e);
  for (let j = 0; j < 7; j++) {
    let bangs = ball(
      head,
      j % 3 ? hair : curlInk,
      i * (0.061 + 0.068 * j),
      0.51 - 0.022 * j,
      0.348 - 0.014 * j,
      0.094,
      0.162,
      0.119,
    );
    bangs.rotation.z = i * (0.74 - 0.05 * j);
  }
}
const glasses = group(head, 0, 0.004, 0.607);
for (let i of [-1, 1]) {
  const lens = group(glasses, i * 0.214, 0, -0.004);
  lens.rotation.y = 0.153 * i;
  mesh(lens, new T.TorusGeometry(0.194, 0.014, 12, 80), 0x592333);
  mesh(lens, new T.TorusGeometry(0.187, 0.004, 10, 80), brass, 0, 0, 0.009);
  tube(
    lens,
    brass,
    0.012,
    [i * 0.189, 0.027, 0],
    [i * 0.273, 0.063, -0.089],
    [i * 0.366, 0.064, -0.432],
    [i * 0.344, 0.017, -0.55],
  );
  ball(lens, brass, i * 0.198, 0.026, 0, 0.021);
  const lensMat = new T.MeshBasicMaterial({
    color: 0xc4eeff,
    transparent: true,
    opacity: 0.042,
    depthWrite: false,
  });
  ball(lens, lensMat, 0, 0, 0, 0.18, 0.18, 0.019);
  const glint = new T.MeshBasicMaterial({
    color: 0xfff7da,
    transparent: true,
    opacity: 0.41,
    depthWrite: false,
  });
  tube(
    lens,
    glint,
    0.005,
    [-0.137, 0.093, 0.019],
    [-0.106, 0.126, 0.023],
    [-0.048, 0.155, 0.021],
  );
}
tube(
  glasses,
  brass,
  0.012,
  [-0.031, 0.023, 0.025],
  [0, 0.041, 0.048],
  [0.031, 0.023, 0.025],
);
const shirt = new T.MeshStandardMaterial({
  color: 0xce1843,
  bumpMap: weave,
  bumpScale: 0.014,
});
ball(cap, shirt, 0, 0.432, 0, 0.37, 0.535, 0.28);
ball(cap, warm, 0, 0.81, 0, 0.164, 0.19, 0.157);
for (let i of [-1, 1]) {
  ball(cap, 0xffe9bf, i * 0.112, 0.724, 0.19, 0.145, 0.117, 0.085).rotation.z =
    0.56 * i;
  for (let k = 0; k < 5; k++) {
    const x = i * (0.134 + 0.082 * (k % 2)),
      y = 0.559 - 0.098 * k,
      z = 0.28 * Math.sqrt(1 - (x / 0.37) ** 2 - ((y - 0.432) / 0.535) ** 2);
    for (let a = 0; a < 6.2; a += 1.257)
      ball(
        cap,
        0xffedd6,
        x + 0.023 * sin(a),
        y + 0.023 * cos(a),
        z,
        0.013,
        0.022,
        0.015,
      ).rotation.z = -a;
    ball(cap, brass, x, y, z + 0.009, 0.013);
  }
}
for (let j = 0; j < 4; j++)
  ball(cap, brass, 0, 0.625 - j * 0.122, 0.279, 0.021);
const spring = (u, a) =>
  u < a ? 0 : sin(17 * (u - a)) * Math.exp(-5.85 * (u - a));
const arms = [-1, 1].map((i) => {
  const upper = ball(cap, shirt, 0, 0, 0, 0.114, 0.2, 0.121);
  const fore = ball(cap, warm, 0, 0, 0, 0.082, 0.2, 0.079);
  const elbow = ball(cap, warm, 0, 0, 0, 0.084);
  const cuff = mesh(cap, new T.TorusGeometry(0.09, 0.017, 12, 38), 0xffe8b3);
  const hand = group(cap);
  ball(hand, warm, 0, 0.004, 0, 0.094, 0.107, 0.063);
  const fingers = [];
  for (let k = 0; k < 4; k++) {
    const root = group(hand, i * (k - 1.5) * 0.044, 0.063, 0.004);
    ball(root, warm, 0, 0.039, 0, 0.025, 0.061, 0.025);
    let tip = group(root, 0, 0.078, 0);
    ball(tip, warm, 0, 0.024, 0, 0.024, 0.057 - 0.005 * Math.abs(1 - k), 0.024);
    fingers.push([root, tip]);
  }
  const thumb = ball(hand, warm, -i * 0.082, 0.023, 0.034, 0.039, 0.081, 0.037);
  const bracelet = mesh(cap, new T.TorusGeometry(0.071, 0.011, 12, 40), brass);
  return (t, listen, point, reach, holdStar) => {
    let s = new V(i * 0.275, 0.67, 0);
    let wrist = new V(i * 0.318, 0.405, 0.36);
    let ear = new V(i * 0.603, -0.105, 0.153)
      .applyQuaternion(head.quaternion)
      .add(head.position);
    wrist.lerp(ear, listen);
    wrist.lerp(new V(i * 0.691, 1.047 + 0.092 * spring(t, 3.26), 0.478), point);
    wrist.lerp(new V(-0.47, 0.785, 0.612), reach);
    wrist.lerp(
      new V(i * 0.302, 0.656 + 0.017 * sin((t - 22.36) * 4.4), 0.696),
      holdStar,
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
    limb(fore, joint, wrist);
    cuff.position.lerpVectors(s, joint, 0.866);
    bracelet.position.lerpVectors(joint, wrist, 0.766);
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
    fingers.forEach(([root, tip], k) => {
      let curl =
        0.35 +
        0.21 * cos(5 * t + k * 0.34) -
        0.38 * listen +
        point * (k ? 1 : -0.56) +
        0.18 * holdStar;
      root.rotation.z = i * (1.5 - k) * (0.084 + 0.112 * listen);
      root.rotation.x = -curl;
      tip.rotation.x = -curl * 0.81;
    });
    thumb.rotation.z = i * (0.55 + 0.35 * listen);
  };
});
const lamp = add(home, new T.PointLight(0xffcb8c, 2.3, 4), -0.9, 2, 1.55);
const rim = add(home, new T.PointLight(0xff6d35, 4.5, 4), 1.1, 2, -0.78);
function act(t, lantern = false) {
  const shock =
    hold(t, 1.51, 2.44, 0.22) +
    0.54 * hold(t, -3.94, -3.43, 0.21) +
    0.57 * hold(t, 22.55, 23.34, 0.31);
  const down = hold(t, -1.94, 0.63, 0.39) + 0.46 * hold(t, 22.01, 25.22, 0.31);
  const grin =
    0.83 * hold(t, 2.76, 4.62, 0.56) +
    0.85 * hold(t, -3.52, -2.34, 0.45) +
    0.86 * hold(t, 23.36, 25.63, 0.56);
  const look = (u) =>
    -0.64 * hold(u, -4.11, -3.03, 0.36) +
    0.45 * hold(u, -2.07, 0.44, 0.29) -
    0.68 * hold(u, 0.59, 1.59, 0.32) +
    0.48 * hold(u, 2.51, 4.55, 0.31) -
    0.24 * hold(u, 22.41, 23.89, 0.32);
  const puzzled =
    0.9 * hold(t, 0.56, 1.46, 0.32) + 0.6 * hold(t, -1.84, -0.4, 0.44);
  const listen = hold(t, 1.22, 2.57, 0.498) + hold(t, -3.82, -2.97, 0.432);
  const point = hold(t, 2.81, 4.23, 0.463);
  const reach =
    hold(t, -2.98, -2.08, 0.344) + 0.81 * hold(t, 0.51, 1.152, 0.323);
  const nod = sin(t * 9.44) * hold(t, -3.53, -2.12, 0.27);
  cap.position.y =
    0.48 +
    0.012 * sin(4 * t) +
    0.05 * shock +
    0.072 * spring(t, 1.556) +
    0.032 * nod -
    0.045 * reach;
  cap.position.x = 0.078 * look(t - 0.17) - 0.07 * reach;
  cap.rotation.set(
    0.089 * reach,
    0.24 * look(t - 0.15),
    0.048 * nod - 0.044 * look(t),
  );
  head.rotation.set(
    0.257 * down -
      0.19 * grin -
      0.082 * shock +
      0.031 * sin(4 * t) -
      0.13 * spring(t, 1.54) +
      0.074 * nod +
      0.12 * reach,
    0.59 * look(t) + 0.026 * sin(4 * t) - 0.063 * spring(t, 2.58),
    -0.211 * puzzled +
      0.116 * grin -
      0.104 * listen +
      0.037 * sin(5 * t) +
      0.082 * spring(t, 1.58),
  );
  head.position.z = 0.076 * down - 0.06 * shock + 0.025 * cos(4 * t);
  glasses.position.y = 0.004 - 0.012 * down + 0.012 * spring(t, 1.6);
  buns.forEach((o, j) => {
    let lag =
      0.124 * spring(t, 1.69 + 0.042 * j) +
      0.08 * spring(t, 2.95 + 0.039 * j) +
      0.029 * nod;
    o.rotation.z = 0.061 * sin(t * 5 + j) + lag - 0.19 * look(t - 0.13);
    o.position.y = 0.452 + lag * 0.39 + 0.012 * sin(6 * t + j);
    earrings[j].rotation.z =
      0.41 * look(t - 0.13) + 0.118 * cos(t * 6) + lag * 3;
  });
  arms[0](t, listen, 0, reach, +lantern);
  arms[1](t, 0, point, 0, +lantern);
  expression(
    t,
    shock,
    puzzled,
    grin,
    down - 0.53 * grin,
    0.52 * puzzled,
    look,
    spring,
  );
  lamp.intensity = 1.86 + 0.74 * shock + 0.13 * cos(t * 6);
}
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
for (let i = 0; i < 21; i++) {
  let x = (i % 2 ? 1 : -1) * (4 + rand() * 12),
    z = 6 - i * 2.49,
    h = 1.28 + rand() * 5;
  let g = new T.SphereGeometry(1, 54, 35),
    a = g.attributes.position;
  for (let j = 0; j < a.count; j++) {
    let X = a.getX(j),
      Y = a.getY(j),
      Z = a.getZ(j),
      k =
        1 +
        0.083 * sin(15 * X + Z * 6) * cos(16 * Z + Y * 5) +
        0.051 * cos(35 * X + Z * 17) * sin(14 * Y);
    a.setXYZ(j, X * k, Y * k, Z * k);
  }
  g.computeVertexNormals();
  let m = mesh(coast, g, 0x49625c, x, -0.11, z);
  m.scale.set(2.4, h, 2.84);
  m = mesh(coast, g, 0x247047, x, h * 0.28, z);
  m.scale.set(2.42, h * 0.81, 2.83);
  ball(coast, 0xfed799, x, -0.15, z, 3.34, 0.39, 3.6);
  if (i < 12)
    palm(coast, x - Math.sign(x) * 2.62, 0.09, z, 0.37 + 0.25 * rand());
}
for (let i of [-1, 1]) {
  palm(home, i * 2.17, -0.04, -2.57, 1.39);
  palm(home, i * 3.96, -0.04, -4.15, 1.68);
  box(home, 0x794331, 2 * i, 0.63, -1.1, 0.16, 1.52, 0.16);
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
for (let j = 0; j < 33; j++)
  box(home, 0x975735, (j - 16) * 0.177, 0.76, -1.16, 0.058, 0.93, 0.066);
box(home, 0x784230, 0, 1.24, -1.16, 6.5, 0.104, 0.125);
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
function lights(p, z, y, w, n) {
  const pts = [];
  for (let i = 0; i <= n; i++) {
    let x = (i / n) * 2 - 1,
      h = y + 0.67 * x * x,
      c = [0xffbc41, 0xff6027, 0x8bffdf, 0xffe17e][i % 4];
    pts.push([x * w, h, z]);
    ball(p, flat(c), x * w, h - 0.048, z, 0.03, 0.049, 0.03);
    glow(p, x * w, h - 0.051, z + 0.04, 0.51, c, 0.86);
  }
  tube(p, 0x422638, 0.012, ...pts);
}
lights(home, -1.78, 2.84, 3.7, 22);
lights(home, -2.87, 1.69, 4.5, 30);
function star(p, x, y, z, s, rot = 0) {
  const hinge = group(p, x, y + s, z),
    b = group(hinge, 0, -s, 0);
  b.scale.setScalar(s);
  hinge.rotation.y = rot;
  lanterns.push(hinge);
  tube(b, 0x502f27, 0.013, [0, 1, 0], [0, 2, 0], [0, 4, 0]);
  const pt = (j, r = j % 2 ? 0.432 : 1, d = 0) => [
    sin((j * PI) / 5) * r,
    cos((j * PI) / 5) * r,
    d,
  ];
  for (let j = 0; j < 10; j++) {
    const a = pt(j),
      c = pt(j + 1);
    for (let k of [1, -1]) {
      const g = new T.BufferGeometry();
      g.setAttribute(
        "position",
        new T.Float32BufferAttribute([...a, ...c, 0, 0, 0.35 * k], 3),
      );
      mesh(
        b,
        g,
        new T.MeshBasicMaterial({
          color: [0xffd351, 0xff9325, 0xff6033, 0xffb927][j % 4],
          side: T.DoubleSide,
        }),
      );
    }
    tube(b, 0x9e411f, 0.018, a, c);
    tube(b, flat(0xfff1a3), 0.011, a, [0, 0, 0.354]);
    ball(b, flat(0xffedac), ...a, 0.033);
    if (j % 2 === 0) {
      const petal = group(b);
      petal.rotation.z = (-j * PI) / 5;
      for (let i of [-1, 1])
        tube(
          petal,
          flat(0xfff4b2),
          0.013,
          [0, 0.26, 0.293],
          [i * 0.103, 0.45, 0.218],
          [0, 0.74, 0.11],
        );
    }
  }
  for (let i of [-1, 1])
    for (let k = -1; k <= 1; k++)
      tube(
        b,
        k ? 0xff6623 : 0xffca38,
        0.029,
        [i * 0.586, -0.79, 0],
        [i * 0.66 + 0.06 * k, -1.06, 0.03],
        [i * 0.59 + 0.093 * k, -1.37, 0.085],
        [i * 0.67 + 0.112 * k, -1.63 + 0.04 * k, 0],
      );
  ball(b, flat(0xfffbd0), 0, 0, 0.329, 0.139);
  glow(b, 0, 0, 0.39, 2.56, 0xffb632, 0.58);
  return b;
}
star(home, -1.24, 2.118, -0.92, 0.42);
const rightStar = star(home, 1.4, 2.46, -1.21, 0.37);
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
function hero(t, cover) {
  if (cap.parent !== home) home.add(cap);
  act(t);
  atmosphere(t);
  radioGlow.material.opacity = 0.58 + 0.38 * sin(15 * t);
  const swing = hold(t, 1.36, 2.1, 0.25);
  radio.rotation.z = 0.014 * sin(31 * t) * swing;
  if (cover) {
    camera(0.115 + 0.32 * sin((t - 1.93) * 6), 1.89, 3.57, 0, 1.633, 0);
    cam.rotateZ(0.042 * cos(5 * t));
    expose(sea, head, 0.52);
  } else {
    dolly(t, [
      [-5.7, 4, 2.33, 4.85, 0, 1.7, 0, -8],
      [-4.29, 2.65, 1.49, 4.1, 0, 1.53, 0, -7],
      [-3.63, 1.56, 1.61, 3.82, -0.08, 1.52, 0, -4],
      [-2.76, -0.38, 1.92, 3.53, -0.15, 1.617, 0.17, 3],
      [-1.97, -1.57, 1.67, 3.68, -0.07, 1.52, 0.25, 5],
      [-1.33, -1.19, 1.6, 4.39, 0.12, 1.45, 0.22, 1],
      [-0.68, -0.59, 1.76, 4.31, 0.23, 1.36, 0.52, -3],
      [-0.19, -0.24, 1.48, 3.42, 0.305, 1.193, 0.814, -6],
      [0.24, -0.129, 1.242, 2.554, 0.413, 1.054, 1.12, -4],
      [0.6, 0.145, 1.18, 2.52, 0.39, 1.041, 1.11, 0],
      [1.11, 0.31, 1.33, 3.32, -0.146, 1.295, 0.62, 6],
      [1.38, 0.072, 1.27, 3.54, -0.284, 1.399, 0.454, 4],
      [1.66, -0.543, 1.61, 3.61, -0.117, 1.593, 0.22, -3],
      [1.98, -0.492, 1.923, 3.12, -0.04, 1.711, 0.17, -4],
      [2.45, -0.075, 1.878, 3.32, 0, 1.699, 0.19, 1],
      [3.11, 0.885, 1.624, 3.983, 0.12, 1.66, 0.23, 4],
      [3.56, 1.331, 1.411, 4.2, 0.29, 1.752, 0.023, 2],
      [3.84, 1.42, 1.23, 4.18, 0.412, 1.924, -0.07, 0],
      [4.08, 1.12, 1.058, 3.866, 1.183, 2.52, -0.85, -6],
      [5, 1, 0.54, 3.91, 2, 3.6, -1, -8],
    ]);
    if (t < 0.69) focusBetween(glasses, desk, ease((t + 0.99) / 0.74), 10);
    else if (t < 1.24) focusBetween(desk, radio, ease((t - 0.69) / 0.4), 11);
    else if (t < 3.61)
      focusBetween(radio, glasses, ease((t - 1.24) / 0.365), 10);
    else focusBetween(glasses, rightStar, ease((t - 3.61) / 0.41), 11);
  }
  paint();
}
for (let i of [-1, 1]) {
  ball(cap, blue, i * 0.161, 0.061, 0, 0.18, 0.195, 0.209);
  ball(cap, warm, i * 0.16, -0.052, 0, 0.104, 0.15, 0.123);
  ball(cap, red, i * 0.16, -0.084, 0.046, 0.141, 0.093, 0.211);
}
box(home, 0x8d4524, 0, 0.635, 1.11, 3, 0.103, 1.06);
for (let j = 0; j < 9; j++)
  box(
    home,
    plank(j % 2 ? 0xb16b3d : 0xb97545),
    0,
    0.697,
    0.652 + 0.114 * j,
    3,
    0.025,
    0.11,
    0.006,
  );
const radio = group(home, -0.521, 0.737, 0.92);
radio.rotation.y = 0.31;
box(radio, 0xb93021, 0, 0.201, 0, 0.669, 0.459, 0.223, 0.06);
box(radio, 0xf8bb6e, 0, 0.209, 0.107, 0.61, 0.366, 0.043, 0.022);
for (let i = 0; i < 11; i++)
  box(
    radio,
    0x4b2823,
    -0.24 + 0.03 * i,
    0.21,
    0.131,
    0.019,
    0.227,
    0.012,
    0.006,
  );
for (let i = 0; i < 2; i++)
  ball(radio, 0xffedbc, 0.187, 0.13 + i * 0.167, 0.137, 0.068, 0.068, 0.044);
tube(
  radio,
  0x452233,
  0.026,
  [-0.2, 0.416, 0],
  [-0.182, 0.528, 0],
  [0.165, 0.528, 0],
  [0.199, 0.42, 0],
);
tube(
  radio,
  0xceaf89,
  0.01,
  [-0.294, 0.413, 0],
  [-0.37, 0.68, 0],
  [-0.5, 1.05, 0],
);
ball(radio, gold, -0.5, 1.05, 0, 0.024);
const radioGlow = glow(radio, 0.102, 0.3, 0.165, 0.234, 0xffbd51, 0.8);
function page(p, title, num) {
  const c = document.createElement("canvas");
  c.width = 768;
  c.height = 820;
  const f = c.getContext("2d");
  f.fillStyle = "#fff4d7";
  f.fillRect(0, 0, 768, 820);
  f.fillStyle = "#b82728";
  f.fillRect(0, 0, 768, 254);
  f.textAlign = "center";
  f.fillStyle = "white";
  f.font = "700 119px v";
  f.fillText(title, 384, 201, 689);
  if (title.endsWith("BER")) {
    f.fillStyle = "#b82728";
    f.fillRect(0, 0, 768, 254);

    let m = ["SeptemBER", "OctoBER", "NovemBER", "DecemBER"].indexOf(title);
    f.font = "700 117px v";
    f.fillStyle = "#ffdf94";
    f.fillText("COUNTDOWN", 384, 205, 684);
    f.fillStyle = "#fff4d7";
    f.fillRect(0, 255, 768, 562);
    let lead = title.slice(0, -3).toUpperCase();
    f.font = "700 128px v";
    let wid = f.measureText(lead + "BER").width;
    f.save();
    f.translate(384, 0);
    f.scale(Math.min(1, 704 / wid), 1);
    f.textAlign = "left";
    f.fillStyle = "#162d45";
    f.fillText(lead, -wid / 2, 523);
    f.fillStyle = "#cf3027";
    f.fillText("BER", -wid / 2 + f.measureText(lead).width, 523);
    f.restore();
    for (let k = 0; k < 4; k++) {
      f.fillStyle = k <= m ? "#e4991d" : "#e3cab0";
      f.beginPath();
      for (let j = 0; j < 10; j++) {
        let r = j % 2 ? 30 : 68;
        f.lineTo(
          135 + k * 166 + r * sin((j * PI) / 5),
          670 - r * cos((j * PI) / 5),
        );
      }
      f.fill();
    }
  } else {
    f.fillStyle = "#1b2945";
    f.font = "700 528px v";
    f.fillText(num, 384, 712);
  }
  const map = new T.CanvasTexture(c);
  map.colorSpace = T.SRGBColorSpace;
  const pivot = group(p, 0, 0.55, 0.068);
  mesh(
    pivot,
    new T.PlaneGeometry(0.508, 0.541),
    new T.MeshStandardMaterial({ map, side: T.FrontSide }),
    0,
    -0.27,
    0,
  );
  return pivot;
}
function calendar(p, x, y, z, months) {
  const b = group(p, x, y, z);
  box(b, 0x954538, 0, 0.276, 0, 0.536, 0.563, 0.12);
  const sheets = months.map((m, i) => {
    let o = page(b, m, "1");
    o.position.z += 0.002 * (4 - i);
    return o;
  });
  for (let i of [-1, 1])
    mesh(
      b,
      new T.TorusGeometry(0.067, 0.01, 10, 28),
      gold,
      i * 0.154,
      0.54,
      0.011,
    ).rotation.y = PI / 2;
  return [b, sheets];
}
const [desk] = calendar(home, 0.401, 0.725, 1.026, ["September"]);
desk.rotation.y = -0.22;
const [book, pages] = calendar(town, 0, 1.445, 2.04, [
  "SeptemBER",
  "OctoBER",
  "NovemBER",
  "DecemBER",
]);
book.scale.setScalar(2.09);
const oldTable = box(town, 0x6d3927, 0, 1.315, 1.51, 5, 0.238, 2.58);
const mainStar = star(town, 0, 2.94, 0.03, 0.955);
const lanternLight = add(town, new T.PointLight(0xff9931, 6, 5), 0, 2.91, 0.48);
for (let j = -2; j <= 2; j++) {
  let house = group(town, 4.04 * j, 0, -0.7 - Math.abs(j) * 0.51);
  box(
    house,
    [0x217274, 0x975648, 0x215761, 0x885443, 0x296671][j + 2],
    0,
    2.2,
    -1.63,
    4,
    4.4,
    3,
  );
  for (let k = 0; k < 19; k++)
    box(house, 0x542e2a, 0, k * 0.233, -0.132, 3.96, 0.018, 0.023);
  for (let k = -1; k <= 1; k++) {
    const win = group(house, k * 1.21, 2.81, -0.065);
    box(win, 0x412329, 0, 0, 0, 1.24, 2.25, 0.126);
    for (let x = 0; x < 4; x++)
      for (let y = 0; y < 7; y++)
        box(
          win,
          flat(
            [0xf99245, 0xffc673, 0xffae57, 0xf67d33, 0xffda88][
              Math.floor(rand() * 5)
            ],
          ),
          (x - 1.5) * 0.279,
          (y - 3) * 0.292,
          0.07,
          0.255,
          0.269,
          0.026,
          0.004,
        );
    if (j !== 0) star(win, 0, 0.2, 0.21, 0.49);
  }
  box(house, 0x50242a, 0, 1.66, 0.031, 4.05, 0.18, 0.32);
  box(house, 0x642332, 0, 4.51, -0.09, 4.13, 0.19, 1.84).rotation.x = 0.25;
  for (let i of [-1, 1]) {
    box(house, 0x442431, i * 1.915, 2.09, 0.018, 0.166, 4.19, 0.196);
    box(house, 0xffb24f, i * 1.915, 1.64, 0.021, 0.237, 0.36, 0.232);
  }
  lights(house, 0.36, 3.96, 2, 18);
}
for (let i of [-1, 1]) {
  palm(town, i * 3.51, 0, 0.87, 1.58);
  star(town, i * 1.86, 2.31, 0.73, 0.432);
  lights(town, 1.48, 4.49 + i * 0.277, 4, 22);
}
const dust = Array.from({ length: 112 }, () => {
  let o = ball(
    town,
    flat(0xffde81),
    rand() * 9 - 4.5,
    rand() * 6,
    0.17 + rand() * 3.64,
    0.003 + rand() * 0.009,
  );
  return [o, o.position.x, o.position.y];
});
const reef = group(coast);
const shoals = [];
const terrainMat = new T.MeshStandardMaterial({
  vertexColors: true,
  roughness: 0.98,
});
for (let [x, z, r, h] of [
  [-0.63, -14.71, 1.79, 2.14],
  [2.61, -17.49, 1.61, 1.36],
  [-3.21, -19, 1.26, 1.07],
  [0.93, -21.8, 2.46, 1.86],
  [4.48, -11.56, 2.38, 2.62],
  [-4.07, -9.62, 1.34, 1.66],
]) {
  const atoll = group(reef, x, 0, z);
  shoals.push(new V(x, z, r));
  const g = new T.PlaneGeometry(2.96, 2.96, 116, 116);
  g.rotateX(-PI / 2);
  const a = g.attributes.position,
    colors = [];
  for (let j = 0; j < a.count; j++) {
    const u = a.getX(j),
      v = a.getZ(j),
      angle = Math.atan2(v, u);
    const radius = Math.hypot(u, v);
    const d =
      radius *
      (1 +
        0.14 * cos(3 * angle + z) +
        0.087 * sin(angle * 6 + x) +
        0.033 * cos(11 * angle + z));
    const ravine =
      sin(u * 13 + x) * cos(v * 9 + z) * 0.074 +
      cos(u * 23 + v * 7) * 0.038 +
      sin(u * 43 - v * 31) * 0.022;
    const rough =
      0.039 * sin(u * 72 + x) * cos(v * 88) + 0.03 * cos(u * 122 + v * 72);
    const mass =
      0.36 +
      0.39 * ease((1 - d) / 0.83) +
      0.155 * sin(5 * u + z) * cos(6 * v + x) +
      0.46 * ravine;
    const y =
      (0.143 + h * ease((0.84 - d + ravine * 0.6) / 0.34) * mass) *
        (1 + 0.046 * sin(u * 25 + v * 7)) +
      rough * ease((1 - d) / 0.29) -
      0.48 * ease((d - 0.86) / 0.32);
    const shade = new T.Color(0xffdf9c);
    if (y > 0.182) {
      const green = ease(
        (y / h - 0.29 + ravine + 0.14 * cos(v * 18) + rough * 2) / 0.21,
      );
      shade
        .set(0x675351)
        .lerp(
          new T.Color(0xdfc692),
          0.36 + 0.23 * sin(55 * u + z) + 0.11 * sin(114 * u),
        )
        .lerp(
          new T.Color(0x247043).lerp(
            new T.Color(0xacc63c),
            0.23 + rough * 4 + ravine,
          ),
          green,
        );
    }
    shade.multiplyScalar(0.87 + 4 * rough + 0.16 * cos(u * 83 - v * 117));
    colors.push(...shade.toArray());
    a.setXYZ(j, u * r, y, v * r);
  }
  g.setAttribute("color", new T.Float32BufferAttribute(colors, 3));
  g.computeVertexNormals();
  mesh(atoll, g, terrainMat);
  for (let i of [-1, 0, 1])
    palm(
      atoll,
      i * r * 0.195,
      0.095,
      r * (0.84 - 0.052 * i),
      0.22 + 0.103 * cos(i * 4 + x),
    );
}
wave.uniforms.reefs = { value: shoals };
wave.fragmentShader = wave.fragmentShader
  .replace(
    "uniform sampler2D tDiffuse;",
    "uniform sampler2D tDiffuse; uniform vec3 reefs[6];",
  )
  .replace(
    "gl_FragColor=vec4(col,1.);",
    `
if(t>8.4&&t<11.6){
 float edge=5.;
 for(int j=0;j<6;j++){
 vec2 off=p-reefs[j].xy;
 edge=min(edge,length(off)/reefs[j].z);
 }
 edge+=ripple.x*.32;
 col=mix(col,vec3(.018,.61,.591)+.36*ripple.y,.76*(1.-smoothstep(.78,1.71,edge)));
 col+=vec3(.43,.59,.49)*exp(-18.*abs(edge-1.05-.08*sin(t*4.+p.x*2.)))*smoothstep(-.14,.16,ripple.y);
}
gl_FragColor=vec4(col,1.);`,
  );
const rail = group(town);
box(rail, plank(0xab6946), 0, 0.946, 3.52, 6, 0.136, 0.371);
for (let i = -17; i <= 17; i++)
  box(rail, plank(0x955138), i * 0.192, 0.431, 3.516, 0.092, 0.91, 0.102);
for (let i = -8; i < 9; i++) {
  const u = i * 0.193,
    h = 0.825 + 0.057 * cos(i * 0.95);
  ball(rail, flat(i % 2 ? 0xffdb77 : 0xff8235), u, h, 3.62, 0.026);
  glow(rail, u, h, 3.67, 0.301, 0xff8e38, 0.54);
}
box(rail, plank(0x602521), 0, 0.55, 3, 7, 0.094, 3);

const pocket = star(cap, 0, 0.733, 0.674, 0.35);
pocket.children[0].visible = false;
const lightInHands = add(
  pocket,
  new T.PointLight(0xff9832, 1.32, 2.47),
  0,
  0.29,
  -0.21,
);
const softKey = add(
  town,
  new T.PointLight(0xffd1bb, 2.45, 4),
  1.09,
  3.224,
  4.7,
);
const showcase = group(town, -0.035, 0.292, 2.49);
function portrait(t) {
  if (cap.parent !== showcase) showcase.add(cap);
  act(t, true);
  const u = t - 22.36;
  pocket.parent.rotation.z = 0.064 * sin(u * 4);
  pocket.parent.position.y = 0.999 + 0.017 * sin(u * 4.4);
  lightInHands.intensity =
    0.84 + 0.32 * sin(u * 5) + 0.72 * ease((u - 1.8) / 0.64);
  softKey.intensity = 2.31 + 0.24 * sin(u * 2);
  head.rotation.x += 0.177 - 0.144 * ease((u - 0.99) / 0.53);
  const surge = ease((u - 2.13) / 1.14);
  dolly(u, [
    [-1, -4, 3.6, 7.6, 0.4, 2.4, 3, 12],
    [-0.1, -2.4, 2.92, 6.6, 0.1, 1.83, 2.87, 7],
    [0.64, -1.19, 2.43, 6.26, 0.029, 1.802, 2.93, 3],
    [1.58, 0.14, 1.88, 6.39, -0.03, 1.792, 3.07, -2],
    [2.14, 0.69, 1.72, 6.468, -0.055, 1.711, 3.04, -3],
    [2.7, 0.65, 1.52, 5.24, -0.016, 1.541, 3.19, -1],
    [3.26, 0.04, 1.43, 4.76, -0.032, 1.435, 3.26, 2],
    [4, -0.65, 1.39, 4.28, -0.06, 1.4, 3.21, 3],
  ]);
  focusBetween(glasses, pocket, ease((u - 1.57) / 0.71), 10 + surge * 4);
}
function street(t) {
  atmosphere(t);
  dust.forEach(([o, x, y], i) =>
    o.position.set(x + 0.2 * sin(t + i), (y + 0.184 * t) % 6, o.position.z),
  );
  lanternLight.intensity = 5 + sin(t * 4);
  book.visible = t >= 16.9 && t < 22.36;
  if (t >= 22.36) {
    portrait(t);
  } else if (book.visible) {
    const clock = t - 19.76;
    pages.forEach((p, i) => {
      let a = ease((clock - 0.53 - i * 0.624) / 0.251);
      p.rotation.x = i == 3 ? 0 : -PI * a;
      p.visible = i == 3 || a < 0.55;
    });
    book.rotation.y = -0.065;
    camera(
      1.27 * cos(clock * 0.9 + 1),
      2.27 + 0.42 * cos(clock * 0.8 + 1),
      5.81 + 0.38 * cos(clock * 0.76),
      0,
      1.946,
      2.08,
    );
    expose(sea, book, 0.12);
  } else {
    let f = t < 10 ? t - 4.06 : t - 22.36;
    dolly(f, [
      [-2, 5, 1, 8, 0, 3, 0, 0],
      [-0.35, 5.41, 0.45, 6.94, 1.61, 2.08, 0, -6],
      [0.81, 2.34, 1.861, 6.13, 0.11, 2.97, 0, -4],
      [2.43, -1.04, 2.88, 5.46, 0, 2.89, 0, 4],
      [3.68, -1.66, 3.24, 4.89, 0, 2.93, 0, 6],
      [4.46, -0.16, 2.95, 1.23, 0, 2.94, 0, -1],
      [6, 1, 3, 1, 0, 3, 0, 0],
    ]);
    expose(sea, mainStar, 0.19);
  }
  paint();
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

const country = group(earth);
for (const bo of await (await fetch("ph.json")).json()) {
  let outline = bo.map(([x, y]) => [(x * PI) / 180, (y * PI) / 180]);
  let patch = new T.ShapeGeometry(
    new T.Shape(outline.map((a) => new T.Vector2(...a))),
  );
  let pos = patch.attributes.position;
  for (let i = 0; i < pos.count; i++) {
    let a = pos.getX(i),
      b = pos.getY(i);
    pos.setXYZ(
      i,
      2.035 * cos(a) * cos(b),
      2.035 * sin(b),
      -2.035 * sin(a) * cos(b),
    );
  }
  let mark = mesh(
    country,
    patch,
    new T.MeshBasicMaterial({ color: 0xffc12d, side: T.DoubleSide }),
  );
}
for (let i = 0; i < 310; i++)
  ball(
    space,
    flat(0xcbd9ff),
    rand() * 16 - 8,
    rand() * 26 - 13,
    -6,
    0.004 + rand() * 0.013,
  );
function planet(t) {
  let u = t - 11.55;
  earth.rotation.order = "XYZ";
  earth.rotation.x = 0.217;
  earth.rotation.y =
    -PI / 2 -
    (122 * PI) / 180 +
    1.86 * (1 - ease(u / 2.26)) -
    0.044 * sin((u - 2.26) * 2);
  country.visible = t >= 13.79;
  clouds.rotation.y = 0.02 * u;
  camera(
    0,
    0,
    11.04 - 6.51 * ease((u - 0.41) / 2.66) + 2.27 * ease((u - 3.87) / 1.48),
    0,
    0,
    0,
  );
  cam.rotateZ(0.125 * cos(u * 1.2));
  R.render(space, cam);
  paint();
}
const night = scene(0x111837);
night.fog = new T.FogExp2(0x292646, 0.026);
const orb = group(night);
const beacon = star(orb, 0, 0, 0, 1);
const flare = glow(night, 0, 0, 0.12, 3.7, 0xffce66, 0.64);
const sparks = [];
for (let i = 0; i < 370; i++) {
  let x = rand() * 20 - 10,
    y = rand() * 23 - 10,
    z = -rand() * 13 - 1;
  let g = ball(
    night,
    flat(i % 3 ? 0xffe2b6 : 0x83cfea),
    x,
    y,
    z,
    0.006 + rand() * 0.018,
  );
  if (i % 7 === 0) glow(night, x, y, z, 0.36, 0xffbf74, 0.46);
  sparks.push(g);
}
for (let i = 0; i < 4; i++) {
  let ray = glow(night, 0, 0, 0.45, 1, 0xfffacc, 0.91);
  ray.scale.set(0.066, i % 2 ? 2 : 4, 1);
  ray.material.rotation = (i * PI) / 4;
}
for (let j = 0; j < 3; j++) {
  for (let i = 0; i < 43; i++) {
    let x = i * 0.36 - 7.5,
      h = 0.58 * cos(x * 1.6 + j) + 0.6 * sin(x * 2 + j) - 4.6 + 0.61 * j;
    box(night, 0x16132f, x, h, -2 - j * 2, 0.424, 2.56, 0.63, 0.03);
    for (let k = 0; k < 3; k++)
      if (rand() > 0.3)
        box(
          night,
          flat(0xffb44e),
          x + 0.11 * k - 0.11,
          h + 0.95,
          -1.66 - j * 2,
          0.043,
          0.089,
          0.038,
        );
  }
}
function heaven(t) {
  let u = ease((t - 25.36) / 2.42);
  orb.scale.setScalar(0.98 - 0.48 * u);
  beacon.children[0].visible = false;
  for (let i = 0; i < 6; i++)
    beacon.children[beacon.children.length - 3 - i].scale.setScalar(
      1 - ease(u * 2.4),
    );
  orb.rotation.z = 0.036 * cos(t * 4);
  beacon.parent.rotation.z = 0;
  sparks.forEach((o, i) =>
    o.scale.setScalar(0.012 + 0.007 * sin(i * 9 + t * 5)),
  );
  flare.material.opacity = 0.6 + 0.21 * sin(6 * t);
  camera(0.39 * (u - 0.5), -0.33 * u, 4.77 + 3.56 * u, 0, -0.64 * u, 0);
  R.render(night, cam);
  paint();
}

const cues = [
  [0, null],
  [1.83, "Is that"],
  [2.54, "Christmas music?", 1],
  [3.64, null],
  [4.06, "Look up.", 1],
  [4.8, null],
  [5, "Those stars"],
  [5.78, "in the windows?"],
  [7.14, "They’re lanterns.", 1],
  [8.38, "And you’re on"],
  [9.12, "one of over"],
  [9.67, "7,000 islands.", 1],
  [11.55, "Which country"],
  [12.13, "are you in?"],
  [12.72, null],
  [13.79, "The Philippines!", 1],
  [14.79, "The Christmas"],
  [15.61, "countdown"],
  [16.12, "can start"],
  [16.74, "as soon as"],
  [17.18, "you hit"],
  [17.61, "the first of the"],
  [18.48, "“ber” months.", 1],
  [19.57, null],
  [22.4, "And that lantern?"],
  [23.49, "It’s called a"],
  [24.08, "parol.", 1],
  [25.07, "That shape"],
  [25.7, "represents the"],
  [26.33, "Star of Bethlehem.", 1],
  [27.58, null],
  [27.8, "So imagine"],
  [28.37, "waking up to"],
  [29.03, "Christmas carols,", 1],
  [30.18, "checking the date,"],
  [31.02, "and realizing…"],
  [31.7, null],
];
function sceneSample(t, cover) {
  town.visible = (t >= 4.04 && t < 8.45) || (t >= 16.9 && t < 27.77);
  home.visible = t < 4.04 || t >= 27.77;
  coast.visible = !town.visible;
  water.visible = !town.visible;
  desk.visible = !cover;
  radio.visible = !cover;
  pocket.parent.visible = t >= 22.36 && t < 25.59;
  showcase.visible = rail.visible = softKey.visible = pocket.parent.visible;
  oldTable.visible = mainStar.parent.visible = !showcase.visible;
  reef.visible = t >= 8.45 && t < 11.55;
  if (!showcase.visible && cap.parent !== home) home.add(cap);
  if (home.visible) hero(t > 20 ? t - duration : t, cover);
  else if (t >= 25.59 && t < 27.77) heaven(t);
  else if (town.visible) street(t);
  else if (t < 11.55) {
    const u = t - 8.45;
    atmosphere(t);
    dolly(u, [
      [-1, -0.74, 0.94, 10, 0, 1, -4, 11],
      [-0.07, -1.53, 0.66, 6.57, 0.19, 0.64, -4, 9],
      [0.67, 0.19, 0.762, 1.116, 0.41, 1.04, -6, 1],
      [1.45, 1.44, 2.39, -4.21, -0.8, 0.62, -11, -9],
      [2.34, -0.17, 7.65, -8.72, -0.45, 0, -14.44, -4],
      [3.17, -1.48, 17.71, -10.13, 0, 0, -16.72, 15],
      [4.5, -1, 23, -11, 0, 0, -13, 31],
    ]);
    R.render(sea, cam);
    paint();
  } else planet(t);
}
window.draw = (t, cover = false) => {
  if (t === duration) t = 0;
  // Sample motion before compositing sharp captions. Never integrate across a cut.
  const moving =
    !cover &&
    [
      [0, 2],
      [2.58, 4.03],
      [4.1, 4.87],
      [7.8, 11.54],
      [12, 14],
      [20.18, 21.94],
      [22.38, 23.35],
      [24.53, 25.56],
      [27.8, 32],
    ].some(([a, b]) => t >= a && t < b);
  if (moving) {
    let samples = [-0.006, 0.006, 0];
    for (const [i, dt] of samples.entries()) {
      ctx.globalAlpha = 1 / (i + 1);
      sceneSample(t + dt < 0 ? t + dt + duration : t + dt, false);
    }
    ctx.globalAlpha = 1;
  } else sceneSample(t, cover);
  for (let [cut, d] of [
    [8.45, 0.19],
    [25.59, 0.255],
  ]) {
    let k = Math.abs(t - cut) / d;
    if (k < 1) {
      ctx.globalAlpha = 0.96 * (1 - ease(k));
      ctx.fillStyle = "#fff3bc";
      ctx.fillRect(0, 0, W, H);
      ctx.globalAlpha = 1;
    }
  }
  ctx.fillStyle = vignette;
  ctx.fillRect(0, 0, W, H);
  if (cover) {
    text("Christmas starts", 1198, 100);
    text("in September?!", 1320, 111, "#ffda38");
  } else {
    const [a, s, y] = cues.filter(([k]) => k <= t).at(-1);
    if (s)
      text(
        s,
        t >= 22.36 && t < 25.59
          ? 1430
          : book.visible && town.visible
            ? 1392
            : t < 4
              ? 1216
              : t >= 27.77
                ? 1193
                : 1326,
        (y ? 103 : 89) * (1 + 0.05 * Math.exp(-21 * (t - a))),
        y ? "#ffda38" : "white",
      );
    if (t >= 12.72 && t < 13.79)
      for (let i = 0; i < 3; i++) {
        ctx.beginPath();
        ctx.arc(466 + i * 74, 1325, 19, 0, PI * 2);
        ctx.fillStyle = t > 12.76 + i * 0.312 ? "#ffca32" : "#ffffff88";
        ctx.fill();
      }
    promo(t, 28.04, 31.16);
  }
  return canvas.toDataURL("image/jpeg", 0.95);
};
