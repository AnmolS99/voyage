// Sets are built from these: wood, coins, clock dials, land, skies, water and snow.
import { T, V, sin, cos, PI, clamp, rand, group, mesh, box, ball } from "./stage.js";
import { std, brass, canvasTexture } from "./figure.js";

export const wood = (hue, u, v) => {
  const map = canvasTexture(256, 512, (g, w, h) => {
    g.fillStyle = hue;
    g.fillRect(0, 0, w, h);
    for (let k = 0; k < 170; k++) {
      const x = rand() * w, bend = 10 * rand();
      g.strokeStyle = rand() < 0.5 ? "#00000026" : "#ffd9a514";
      g.lineWidth = 0.6 + 2.4 * rand();
      g.beginPath();
      for (let y = 0; y <= h; y += 32) g.lineTo(x + bend * sin((y / h) * 2 * PI + k), y);
      g.stroke();
    }
  });
  map.repeat.set(u, v);
  return std(0xffffff, 0.46, { map, bumpMap: map, bumpScale: 1.6 });
};
const glowMap = canvasTexture(128, 128, (g) => {
  const r = g.createRadialGradient(64, 64, 0, 64, 64, 64);
  r.addColorStop(0, "#ffffffff");
  r.addColorStop(0.18, "#ffffff90");
  r.addColorStop(0.5, "#ffffff22");
  r.addColorStop(1, "#ffffff00");
  g.fillStyle = r;
  g.fillRect(0, 0, 128, 128);
}, false);
export function glow(p, x, y, z, size, color, opacity = 0.6) {
  const s = new T.Sprite(new T.SpriteMaterial({ map: glowMap, color, blending: T.AdditiveBlending, depthWrite: false, opacity }));
  p.add(s);
  s.position.set(x, y, z);
  s.scale.setScalar(size);
  return s;
}
const dialMap = canvasTexture(512, 512, (g) => {
  g.fillStyle = "#fff4dc";
  g.beginPath();
  g.arc(256, 256, 256, 0, 7);
  g.fill();
  g.fillStyle = g.strokeStyle = "#2a1b18";
  g.font = "700 62px serif";
  g.textAlign = "center";
  g.textBaseline = "middle";
  ["XII", "I", "II", "III", "IIII", "V", "VI", "VII", "VIII", "IX", "X", "XI"].forEach((s, k) => {
    g.save();
    g.translate(256, 256);
    g.rotate((k * PI) / 6);
    g.fillText(s, 0, -192);
    g.restore();
  });
  g.lineWidth = 4;
  g.beginPath();
  g.arc(256, 256, 240, 0, 7);
  g.stroke();
});
export function makeDial(parent, x, y, z) {
  const dial = group(parent, x, y, z);
  mesh(dial, new T.CircleGeometry(0.265, 64), std(0xffffff, 0.5, { map: dialMap }));
  mesh(dial, new T.TorusGeometry(0.272, 0.022, 14, 64), brass);
  const hand = (len, w) => {
    const g = group(dial, 0, 0, 0.018);
    box(g, 0x1d1420, 0, len / 2 - 0.02, 0, w, len, 0.008, 0.003);
    return g;
  };
  const hour = hand(0.14, 0.022), minute = hand(0.2, 0.014);
  ball(dial, brass, 0, 0, 0.024, 0.018);
  return { dial, hour, minute };
}

export const grain = `
float hash(vec2 p){vec3 p3=fract(vec3(p.xyx)*.1031);p3+=dot(p3,p3.yzx+33.33);return fract((p3.x+p3.y)*p3.z);}
float noise(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);
return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);}
float fb(vec2 p){float a=0.,w=.53;for(int i=0;i<5;i++){a+=noise(p)*w;p=mat2(1.74,-1.13,1.13,1.74)*p+20.;w*=.49;}return a;}`;
const rgb = (c) => ({ value: new T.Color(c) });

// Colours run from the horizon up. aurora and stars are 0 to 1.
export function sky(world, { low, mid, high, cloud = 0xffffff, clouds = 0.6, stars = 0, aurora = 0, sun = null, sunColor = 0xffe2a8 }) {
  const m = mesh(world, new T.SphereGeometry(120, 48, 32), new T.ShaderMaterial({
    side: T.BackSide, depthWrite: false,
    uniforms: { time: { value: 0 }, low: rgb(low), mid: rgb(mid), high: rgb(high), cloud: rgb(cloud), sunColor: rgb(sunColor), sun: { value: new V(...(sun ?? [0, -1, 0])).normalize() }, k: { value: new V(clouds, stars, aurora) } },
    vertexShader: `varying vec3 p;void main(){p=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}`,
    fragmentShader: grain + `varying vec3 p;uniform float time;uniform vec3 low,mid,high,cloud,sunColor,sun,k;
 void main(){vec3 n=normalize(p);float h=max(n.y,0.);
 vec3 c=mix(mix(low,mid,smoothstep(0.,.22,h)),high,smoothstep(.15,.75,h));
 float d=distance(n,sun);c+=sunColor*(.02/(d*d+.03)+2.*(1.-smoothstep(.05,.054,d)));
 vec2 uv=n.xz/(.16+h)*1.3+vec2(.02*time,0.);float a=fb(uv+fb(uv*.7));
 float lit=fb(uv+.16*normalize(sun.xz+.001)+fb(uv*.7+.1));vec3 body=cloud*mix(.74,1.06,smoothstep(-.12,.16,a-lit+.04));
 c=mix(c,body,smoothstep(.47,.66,a)*smoothstep(.02,.25,h)*k.x);
 vec2 s=vec2(atan(n.z,n.x)*60.,n.y*70.),q=fract(s)-.5;float r=hash(floor(s));
 c+=k.y*step(.93,r)*smoothstep(.13,.02,length(q))*(.6+.4*sin(time*3.+r*90.))*smoothstep(.05,.3,h);
 float w=n.x*3.+.7*sin(n.x*4.+time*.35)+.4*sin(n.x*9.-time*.5);
 float band=exp(-pow((h-.34-.1*sin(w))*8.,2.))+.7*exp(-pow((h-.55-.08*cos(w*1.4))*9.,2.));
 float rays=.55+.45*noise(vec2(n.x*26.+time*.6,time*.4));
 c+=k.z*band*rays*mix(vec3(.05,.9,.45),vec3(.35,.25,.95),smoothstep(.3,.62,h));
 gl_FragColor=vec4(c,1.);
 #include <colorspace_fragment>
 }`,
  }));
  m.castShadow = m.receiveShadow = false;
  m.renderOrder = -1;
  return (t) => (m.material.uniforms.time.value = t);
}
export function water(world, { deep, shallow, shine, haze, y = 0, size = 160, sun = [-4, 5, -3] }) {
  const m = mesh(world, new T.PlaneGeometry(size, size, 1, 1), new T.ShaderMaterial({
    uniforms: { time: { value: 0 }, deep: rgb(deep), shallow: rgb(shallow), shine: rgb(shine), haze: rgb(haze), sun: { value: new V(...sun) } },
    vertexShader: `varying vec3 pt;void main(){pt=(modelMatrix*vec4(position,1.)).xyz;gl_Position=projectionMatrix*viewMatrix*vec4(pt,1.);}`,
    fragmentShader: grain + `varying vec3 pt;uniform float time;uniform vec3 deep,shallow,shine,haze,sun;
 float wave(vec2 p){return fb(p*vec2(1.1,2.1)+vec2(.25,.5)*time)+.45*fb(p*vec2(2.7,4.6)-vec2(.3,.45)*time+7.);}
 void main(){vec2 p=pt.xz;float dist=distance(cameraPosition,pt),h=wave(p),e=.02+.004*dist;
 vec3 n=normalize(vec3((h-wave(p+vec2(e,0.)))/e*.2,1.,(h-wave(p+vec2(0.,e)))/e*.2)),view=normalize(cameraPosition-pt);
 float f=.04+.96*pow(1.-max(dot(n,view),0.),3.2),b=fb(p*vec2(1.7,3.4)-vec2(.3,.35)*time+7.);
 vec3 c=mix(deep,shallow,clamp(h*1.5-.65,0.,1.));
 c=mix(c,shine,.72*f);
 float foam=smoothstep(.95,1.03,h+.16*(noise(p*22.+time*.6)-.5));
 c=mix(c,shine*1.05,foam*.7*smoothstep(26.,4.,dist));
 c+=shine*smoothstep(.045,.0,abs(fb(p*3.1+vec2(.2,.3)*time)-.5))*.16*smoothstep(14.,3.,dist);
 c+=vec3(1.,.97,.88)*pow(max(dot(reflect(-normalize(sun),n),view),0.),90.)*1.4;
 c=mix(c,haze,smoothstep(12.,58.,dist)*.85);
 gl_FragColor=vec4(c,1.);
 #include <colorspace_fragment>
 }`,
  }), 0, y, 0);
  m.rotation.x = -PI / 2;
  m.castShadow = false;
  return (t) => (m.material.uniforms.time.value = t);
}
export function snowfield(world, { size = 40, y = 0, bumps = 0.35, flatTo = 3, skin } = {}) {
  const g = new T.PlaneGeometry(size, size, 260, 260).rotateX(-PI / 2), p = g.attributes.position;
  for (let k = 0; k < p.count; k++) {
    const x = p.getX(k), z = p.getZ(k), far = clamp((Math.hypot(x, z) - flatTo) / 6);
    p.setY(k, bumps * far * (sin(x * 0.7 + 1) * cos(z * 0.6) + 0.5 * sin(x * 1.5 + z)) + 0.02 * sin(x * 3.1 + z * 2) * cos(z * 3.7 - x) + 0.008 * sin(x * 8 + z * 5));
  }
  g.computeVertexNormals();
  return mesh(world, g, skin, 0, y, 0);
}
export function peaks(world, list, rock = 0x6f7fa6) {
  for (const [x, z, h, r] of list) {
    const g = new T.ConeGeometry(r, h, 26, 12), p = g.attributes.position, tones = [], white = new T.Color(0xf7faff), stone = new T.Color(rock);
    for (let k = 0; k < p.count; k++) {
      const v = p.getY(k) / h + 0.5, a = Math.atan2(p.getZ(k), p.getX(k)), n = 1 + 0.17 * sin(a * 5 + x * 3) * (1 - v) + 0.08 * sin(a * 11 + z + v * 9);
      p.setX(k, p.getX(k) * n);
      p.setZ(k, p.getZ(k) * n);
      white.clone().lerp(stone, clamp((0.62 + 0.1 * sin(a * 7 + x) - v) * 6)).toArray(tones, k * 3);
    }
    g.setAttribute("color", new T.Float32BufferAttribute(tones, 3));
    g.computeVertexNormals();
    mesh(world, g, std(0xffffff, 0.85, { vertexColors: true }), x, h / 2 - 0.02, z);
  }
}
export function flakes(world, count, [w, h, d]) {
  const m = new T.InstancedMesh(new T.SphereGeometry(1, 8, 6), new T.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.85 }), count);
  const seeds = Array.from({ length: count }, () => [rand(), rand(), rand(), rand()]), M = new T.Matrix4();
  m.frustumCulled = false;
  world.add(m);
  return (t, wind = 0.2) => {
    seeds.forEach(([a, b, c, q], k) => {
      const s = 0.008 + 0.014 * q, fall = (b + t * (0.1 + 0.08 * q)) % 1, x = (a + t * wind * 0.2 + 0.02 * sin(t * 2 + k)) % 1;
      M.makeScale(s, s, s).setPosition((x - 0.5) * w, (1 - fall) * h, (c - 0.5) * d);
      m.setMatrixAt(k, M);
    });
    m.instanceMatrix.needsUpdate = true;
  };
}

const coinFace = (mark) => canvasTexture(256, 256, (g) => {
  g.fillStyle = "#ffc94f";
  g.fillRect(0, 0, 256, 256);
  g.strokeStyle = "#b9771c";
  g.lineWidth = 9;
  g.beginPath();
  g.arc(128, 128, 108, 0, 7);
  g.stroke();
  g.fillStyle = "#b9771c";
  g.font = "700 150px v";
  g.textAlign = "center";
  g.textBaseline = "middle";
  g.fillText(mark, 128, 136);
});
export const coinShape = new T.CylinderGeometry(1, 1, 0.2, 40);
export function coinSkin(mark) {
  const face = coinFace(mark), top = std(0xffffff, 0.26, { map: face, metalness: 0.45, bumpMap: face, bumpScale: 3 });
  return [std(0xf2a93a, 0.28, { metalness: 0.45 }), top, top];
}
export function coin(parent, r, mark) {
  const c = mesh(parent, coinShape, 0xffffff);
  c.material = coinSkin(mark);
  c.scale.setScalar(r);
  return c;
}
// Resting places for n things in a cone-shaped pile, lowest first: x, y, z, turn, tilt.
export const heap = (n, radius, height) => Array.from({ length: n }, (_, k) => {
  const v = 1 - Math.cbrt(1 - k / n), a = rand() * 2 * PI, r = radius * (1 - v) * Math.sqrt(rand());
  return [r * sin(a), height * v, r * cos(a), rand() * 6.3, (rand() - 0.5) * 1.5 * clamp(k / 40)];
});
// Many copies of one shape. place(k) returns [x, y, z, scale, turn, tilt] or null.
export function crowd(parent, geometry, material, count) {
  const m = new T.InstancedMesh(geometry, material, count), M = new T.Matrix4(), q = new T.Quaternion(), e = new T.Euler();
  m.castShadow = m.receiveShadow = true;
  m.frustumCulled = false;
  parent.add(m);
  const c = new T.Color();
  for (let k = 0; k < count; k++) { const n = 0.86 + 0.28 * ((k * 0.618) % 1), w = 0.05 * sin(k * 2.4); m.setColorAt(k, c.setRGB(n + w, n, n - w)); }
  return (place) => {
    for (let k = 0; k < count; k++) {
      const [x, y, z, s, turn = 0, tilt = 0] = place(k) ?? [0, -50, 0, 0.0001];
      m.setMatrixAt(k, M.compose(new V(x, y, z), q.setFromEuler(e.set(tilt, turn, 0, "YXZ")), new V(s, s, s)));
    }
    m.instanceMatrix.needsUpdate = true;
  };
}

export const texture = (w, h, paint) => std(0xffffff, 0.8, { map: canvasTexture(w, h, paint), side: T.DoubleSide });
export const label = (words, { w = 512, h = 160, bg = "#6d4027", fg = "#ffe9c4", size = 104 } = {}) => texture(w, h, (g) => {
  g.fillStyle = bg;
  g.fillRect(0, 0, w, h);
  g.fillStyle = fg;
  g.font = `700 ${size}px v`;
  g.textAlign = "center";
  g.textBaseline = "middle";
  words.split("\n").forEach((s, k, all) => g.fillText(s, w / 2, h / 2 + 5 + (k - (all.length - 1) / 2) * size, w - 20));
});
// A flag flying towards +x from its pole at the origin.
export function flag(parent, w, h, material) {
  const g = new T.PlaneGeometry(w, h, 40, 16), p = g.attributes.position, rest = p.array.slice();
  mesh(parent, g, material).frustumCulled = false;
  return (t, open = 1) => {
    for (let k = 0; k < p.count; k++) {
      const u = rest[k * 3] / w + 0.5, y = rest[k * 3 + 1];
      p.setXYZ(k, u * w * open, y * (0.35 + 0.65 * open) - 0.05 * u * w, u * 0.13 * w * sin(u * 7 - t * 7 + y) + 0.03 * sin(u * 15 - t * 11));
    }
    p.needsUpdate = true;
    g.computeVertexNormals();
  };
}
export function puffs(parent, color, n, opacity = 0.9) {
  const m = std(color, 1, { transparent: opacity < 1, opacity }), all = Array.from({ length: n }, () => ball(parent, m, 0, -50, 0, 0.1));
  // place(k) returns x, y, z, size.
  return (place) => all.forEach((b, k) => { const [x, y, z, s] = place(k); b.position.set(x, y, z); b.scale.setScalar(Math.max(0.0001, s)); });
}
