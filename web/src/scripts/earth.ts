import { geoEquirectangular, geoPath } from "d3-geo";
import type { World } from "./world";

export type Status = "v" | "w";
export const COL = { v: "#F2F013", w: "#9966CC", land: "#34BE82", ocean: "#2F86A6" } as const;

/**
 * The realistic Earth: a full-screen quad whose shader inverts d3's
 * orthographic rotation per pixel, samples the Earth texture and an
 * equirectangular mask of the status fills, and hard-lights the relief over
 * both (as iOS's TerrainRelief does). Null without WebGL.
 */
export function earth(c: HTMLCanvasElement, status: Map<string, Status> | null, world: () => World | null, redraw: () => void) {
  const g = c.getContext("webgl", { premultipliedAlpha: true, antialias: true });
  if (!g) return null;
  const vs = "attribute vec2 p;void main(){gl_Position=vec4(p,0.,1.);}";
  const fs = `precision highp float;uniform sampler2D E,R,M;uniform vec2 rot,ctr;uniform float rad;
  float hl(float b,float r){return r<.5?2.*b*r:1.-2.*(1.-b)*(1.-r);}
  void main(){ vec2 q=(gl_FragCoord.xy-ctr)/rad; float d=dot(q,q); if(d>1.){gl_FragColor=vec4(0.);return;}
    float z=sqrt(1.-d), ph=asin(clamp(q.y,-1.,1.)), la=atan(q.x,z);
    float x=cos(ph)*cos(la), y=cos(ph)*sin(la), zz=sin(ph);
    float l=atan(y,x*cos(rot.y)+zz*sin(rot.y))-rot.x, f=asin(clamp(zz*cos(rot.y)-x*sin(rot.y),-1.,1.));
    vec2 uv=vec2(fract(l/6.2831853+.5),.5-f/3.1415927);
    vec4 m=texture2D(M,uv); vec3 b=mix(texture2D(E,uv).rgb,m.rgb,m.a); float r=texture2D(R,uv).r;
    vec3 o=vec3(hl(b.r,r),hl(b.g,r),hl(b.b,r));
    float edge=smoothstep(1.,.985,sqrt(d)); gl_FragColor=vec4(o*edge,edge); }`;
  const shader = (type: number, src: string) => {
    const s = g.createShader(type)!;
    g.shaderSource(s, src);
    g.compileShader(s);
    if (!g.getShaderParameter(s, g.COMPILE_STATUS)) throw new Error(g.getShaderInfoLog(s) ?? "shader");
    return s;
  };
  const pr = g.createProgram()!;
  g.attachShader(pr, shader(g.VERTEX_SHADER, vs));
  g.attachShader(pr, shader(g.FRAGMENT_SHADER, fs));
  g.linkProgram(pr);
  g.useProgram(pr);
  g.bindBuffer(g.ARRAY_BUFFER, g.createBuffer());
  g.bufferData(g.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), g.STATIC_DRAW);
  const loc = g.getAttribLocation(pr, "p");
  g.enableVertexAttribArray(loc);
  g.vertexAttribPointer(loc, 2, g.FLOAT, false, 0, 0);
  const U = (n: string) => g.getUniformLocation(pr, n);
  const texture = (unit: number, name: string) => {
    const t = g.createTexture();
    g.activeTexture(g.TEXTURE0 + unit);
    g.bindTexture(g.TEXTURE_2D, t);
    g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, 1, 1, 0, g.RGBA, g.UNSIGNED_BYTE, new Uint8Array(name === "R" ? [128, 128, 128, 255] : [0, 0, 0, 0]));
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MIN_FILTER, g.LINEAR);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MAG_FILTER, g.LINEAR);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_WRAP_S, g.CLAMP_TO_EDGE);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE);
    g.uniform1i(U(name), unit);
    return t;
  };
  const tE = texture(0, "E"), tR = texture(1, "R"), tM = texture(2, "M");
  let ready = 0;
  const load = (t: WebGLTexture | null, unit: number, src: string | undefined) => {
    if (!src) return;
    const im = new Image();
    im.onload = () => {
      g.activeTexture(g.TEXTURE0 + unit);
      g.bindTexture(g.TEXTURE_2D, t);
      g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, g.RGBA, g.UNSIGNED_BYTE, im);
      ready++;
      redraw();
    };
    im.src = src;
  };
  load(tE, 0, c.dataset.earth);
  load(tR, 1, c.dataset.relief);
  const mask = document.createElement("canvas");
  mask.width = status ? 2048 : 1;
  mask.height = status ? 1024 : 1;
  const mc = mask.getContext("2d")!;
  const mp = geoPath(geoEquirectangular().scale(1024 / Math.PI).translate([1024, 512]).precision(0), mc).pointRadius(2.5);
  let maskDirty = true;
  return {
    get ok() { return ready === 2; },
    dirty() { maskDirty = true; },
    draw(rot: number[], size: number, dpr: number, scale: number, height = size) {
      if (c.width !== Math.round(size * dpr)) c.width = Math.round(size * dpr);
      if (c.height !== Math.round(height * dpr)) c.height = Math.round(height * dpr);
      const w = world();
      if (maskDirty && w && status) {
        maskDirty = false;
        mc.clearRect(0, 0, 2048, 1024);
        for (const k of ["v", "w"] as const) {
          mc.beginPath();
          for (const f of w.features) if (status.get(f.id) === k && f.geometry.type !== "Point") mp(f);
          mc.fillStyle = COL[k];
          mc.fill();
        }
        g.activeTexture(g.TEXTURE2);
        g.bindTexture(g.TEXTURE_2D, tM);
        g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, g.RGBA, g.UNSIGNED_BYTE, mask);
      }
      g.viewport(0, 0, c.width, c.height);
      g.clearColor(0, 0, 0, 0);
      g.clear(g.COLOR_BUFFER_BIT);
      g.uniform2f(U("rot"), (rot[0] * Math.PI) / 180, (rot[1] * Math.PI) / 180);
      g.uniform2f(U("ctr"), c.width / 2, c.height / 2);
      g.uniform1f(U("rad"), scale * dpr);
      g.drawArrays(g.TRIANGLE_STRIP, 0, 4);
    },
  };
}
