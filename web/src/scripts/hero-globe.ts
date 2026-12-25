// The homepage globe: drag to spin, tap a country to open its card. It looks
// like the apps with Terrain on: WebGL draws the Earth texture with the status
// fills and hard-lights the relief over both, and a 2D canvas on top draws the
// borders and the gradient. Without WebGL or its textures it falls back to flat colours.
import { geoDistance, geoOrthographic, geoPath } from "d3-geo";
import globeLight from "../../../shared/shaders/globe.glsl?raw";
import { startCountryCard } from "./country-card";
import { countryStyle, type Paint } from "./country-style";
import { shadeGlobe } from "./globe-light";
import { travels } from "./travels";
import { countryAt, loadWorld, MAX_ZOOM, MIN_ZOOM, zoomToFit, type Country, type World } from "./world";

const $ = (id: string) => document.getElementById(id)!;
const COL = { visited: "#F2F013", wishlist: "#9966CC", land: "#34BE82", ocean: "#2F86A6", ink: "#1A1A1F", dot: "#FFFDF9" } as const;
const SEAL = { fill: "#D98C59", rim: "#33261A", star: "#FFF7EC", radius: 7 } as const;
const FLIGHT_MS = 800;
const easeInOut = (t: number) => (t < 0.5 ? 4 * t ** 3 : 1 - (2 - 2 * t) ** 3 / 2);

type Rotation = [number, number, number];
type Fill = { colour: string; shape: Path2D };

export async function startHeroGlobe() {
  const cv = $("globe") as HTMLCanvasElement;
  const ctx = cv.getContext("2d")!;
  const tip = $("tip");
  let selected: Country | null = null;
  const styleOf = (f: Country) => countryStyle(travels.isVisited(f.id), travels.isWished(f.id), f === selected);

  let world: World | null = null;
  let size = 0, dpr = 1, rot: Rotation = [-10, -32, 0], vel = [0.12, 0], dragging = false, last = 0, idleAt = 0;
  let zoom = 1, zoomTo = 1;
  let flight: { from: Rotation; to: Rotation; zoom: number; start: number } | null = null;
  const radius = () => (size / 2 - 6) * zoom;
  let needs = true;
  const draw = () => { needs = true; };
  const proj = geoOrthographic().clipAngle(90).precision(0);
  const path = geoPath(proj, ctx).pointRadius(3.2);
  const sphere = { type: "Sphere" } as const;

  const gl = earth($("gl") as HTMLCanvasElement);

  function resize() {
    const r = cv.getBoundingClientRect();
    size = r.width;
    dpr = Math.min(2, window.devicePixelRatio || 1);
    cv.width = size * dpr;
    cv.height = size * dpr;
    proj.translate([size / 2, size / 2]).scale(radius());
    draw();
  }

  /** The apps' visited-and-wishlist gradient runs from the bottom left of the country to its top right. */
  function colour(paint: Paint, f: Country) {
    if (paint !== "both") return paint === "plain" ? COL.ink : COL[paint];
    const [[x0, y0], [x1, y1]] = f.geometry.type === "Point"
      ? [proj(f.geometry.coordinates)!.map((v) => v - 4), proj(f.geometry.coordinates)!.map((v) => v + 4)]
      : path.bounds(f);
    // Entirely on the far side, where nothing is drawn.
    if (!Number.isFinite(x0)) return COL.visited;
    const gradient = ctx.createLinearGradient(x0, y1, x1, y0);
    gradient.addColorStop(0, COL.visited);
    gradient.addColorStop(1, COL.wishlist);
    return gradient;
  }

  const trace = (countries: Country[]) => {
    const shape = new Path2D();
    path.context(shape as any);
    for (const f of countries) path(f);
    path.context(ctx);
    return shape;
  };

  function render() {
    needs = false;
    if (!size) return;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, size, size);
    proj.rotate(rot);
    const centre: [number, number] = [-rot[0], -rot[1]];
    if (!world) return;
    const visible = world.features.filter((f) => geoDistance(f._c, centre) < Math.PI / 2 + f._r);
    const shapes = visible.filter((f) => f.geometry.type !== "Point");
    const all = trace(shapes);
    const fills = (["visited", "wishlist"] as const).flatMap((paint) => {
      const marked = shapes.filter((f) => styleOf(f).fill === paint);
      return marked.length ? [{ colour: COL[paint], shape: trace(marked) }] : [];
    });
    if (gl?.ok) {
      gl.draw(rot, size, dpr, radius(), fills);
    } else {
      ctx.beginPath();
      path(sphere);
      ctx.fillStyle = COL.ocean;
      ctx.fill();
      for (const { colour, shape } of [{ colour: COL.land, shape: all }, ...fills]) {
        ctx.fillStyle = colour;
        ctx.fill(shape);
      }
      shadeGlobe(ctx, proj.translate(), radius());
    }
    for (const f of shapes.filter((f) => styleOf(f).fill === "both")) {
      ctx.fillStyle = colour("both", f);
      ctx.fill(trace([f]));
    }
    ctx.strokeStyle = "rgba(26,26,31,.7)";
    ctx.lineWidth = 0.6;
    ctx.lineJoin = "round";
    ctx.stroke(all);
    if (selected && shapes.includes(selected)) {
      ctx.strokeStyle = colour(styleOf(selected).border, selected);
      ctx.lineWidth = 2.4;
      ctx.stroke(trace([selected]));
    }

    for (const f of visible) {
      if (f.geometry.type !== "Point" || !facesUs(f.geometry.coordinates, centre)) continue;
      const [x, y] = proj(f.geometry.coordinates)!;
      const { fill, border } = styleOf(f);
      ctx.beginPath();
      ctx.arc(x, y, dotSize(), 0, 2 * Math.PI);
      ctx.fillStyle = fill === "plain" ? COL.dot : colour(fill, f);
      ctx.fill();
      ctx.lineWidth = f === selected ? 2.4 : 1.2;
      ctx.strokeStyle = colour(border, f);
      ctx.stroke();
    }
    for (const [, lon, lat] of selected?.properties.k ?? []) {
      if (facesUs([lon, lat], centre)) drawSeal(ctx, proj([lon, lat])!);
    }
  }
  const facesUs = (point: [number, number], centre: [number, number]) => geoDistance(point, centre) < Math.PI / 2 - 0.02;
  /** Countries too small to draw get a dot, a little bigger as you zoom in. */
  const dotSize = () => 3 + (zoom - 1) * 0.8;

  const motion = matchMedia("(prefers-reduced-motion: reduce)");
  function tick(t: number) {
    const dt = Math.min(50, t - (last || t));
    last = t;
    if (flight) {
      const { from, to, zoom: start } = flight;
      const p = motion.matches ? 1 : Math.min(1, (t - flight.start) / FLIGHT_MS), k = easeInOut(p);
      rot = [from[0] + (to[0] - from[0]) * k, from[1] + (to[1] - from[1]) * k, 0];
      zoom = start * (zoomTo / start) ** k;
      proj.scale(radius());
      if (p === 1) flight = null;
      draw();
    } else if (Math.abs(zoomTo - zoom) > 1e-3) {
      zoom = motion.matches ? zoomTo : zoom + (zoomTo - zoom) * 0.25;
      proj.scale(radius());
      draw();
    }
    if (motion.matches) {
      vel[0] = vel[1] = 0;
    } else if (!dragging && !flight) {
      const idle = !selected && t - idleAt > 2500;
      // The idle spin slows as you zoom in, so the view doesn't race past.
      vel[0] = idle ? vel[0] + (0.012 / zoom - vel[0]) * 0.02 : vel[0] * 0.94;
      vel[1] *= 0.94;
      if (Math.abs(vel[0]) > 1e-4 || Math.abs(vel[1]) > 1e-4) {
        rot[0] += vel[0] * dt;
        rot[1] = Math.max(-80, Math.min(80, rot[1] - vel[1] * dt));
        draw();
      }
    }
    if (needs) render();
    requestAnimationFrame(tick);
  }

  const hit = (x: number, y: number) => (world ? countryAt(world, proj, x, y, [-rot[0], -rot[1]], Math.max(9, dotSize())) : null);
  let down: { x: number; y: number; moved: number } | null = null;
  // Fingers on the globe, for pinch zoom.
  const touches = new Map<number, { x: number; y: number }>();
  let pinch: { dist: number; zoom: number } | null = null;
  const spread = () => { const [a, b] = [...touches.values()]; return Math.hypot(a.x - b.x, a.y - b.y); };
  const setZoom = (z: number, now = false) => {
    flight = null;
    zoomTo = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, z));
    if (now) { zoom = zoomTo; proj.scale(radius()); draw(); }
    limitZoom();
  };
  const limitZoom = () => {
    ($("zoom-out") as HTMLButtonElement).disabled = zoomTo <= MIN_ZOOM;
    ($("zoom-in") as HTMLButtonElement).disabled = zoomTo >= MAX_ZOOM;
  };
  cv.addEventListener("pointerdown", (e) => {
    touches.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (flight) { flight = null; zoomTo = zoom; }
    cv.setPointerCapture(e.pointerId);
    if (touches.size === 2) {
      pinch = { dist: spread(), zoom: zoomTo };
      if (down) down.moved = Infinity; // a pinch is never a tap
      return;
    }
    down = { x: e.clientX, y: e.clientY, moved: 0 };
    dragging = true;
    vel = [0, 0];
    cv.classList.add("drag");
  });
  cv.addEventListener("pointermove", (e) => {
    const r = cv.getBoundingClientRect(), x = e.clientX - r.left, y = e.clientY - r.top;
    if (touches.has(e.pointerId)) touches.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (pinch && touches.size === 2) { setZoom(pinch.zoom * (spread() / pinch.dist), true); return; }
    if (dragging && down) {
      const dx = e.clientX - down.x, dy = e.clientY - down.y, k = (180 / (size * Math.PI * zoom)) * 1.2;
      down.moved += Math.abs(dx) + Math.abs(dy);
      rot[0] += dx * k;
      rot[1] = Math.max(-80, Math.min(80, rot[1] - dy * k));
      vel = [(dx * k) / 16, (dy * k) / 16];
      down.x = e.clientX;
      down.y = e.clientY;
      draw();
      tip.style.opacity = "0";
      return;
    }
    if (e.pointerType === "mouse") {
      const f = hit(x, y);
      if (f) showTip(f.properties.n, x, y);
      else tip.style.opacity = "0";
    }
  });
  // Trackpad pinches arrive as ctrl+wheel. A plain wheel keeps scrolling the page.
  cv.addEventListener("wheel", (e) => {
    if (!e.ctrlKey) return;
    e.preventDefault();
    setZoom(zoomTo * Math.exp(-e.deltaY * 0.01), true);
  }, { passive: false });
  $("zoom-in").onclick = () => setZoom(zoomTo * 1.6);
  $("zoom-out").onclick = () => setZoom(zoomTo / 1.6);
  setZoom(1);
  const showTip = (text: string, x: number, y: number) => {
    tip.textContent = text;
    tip.style.left = x + "px";
    tip.style.top = y + "px";
    tip.style.opacity = "1";
  };
  const end = (e: PointerEvent) => {
    touches.delete(e.pointerId);
    if (touches.size < 2) pinch = null;
    if (!down || touches.size) return;
    const r = cv.getBoundingClientRect();
    if (e.type === "pointerup" && down.moved < 6) {
      tip.style.opacity = "0";
      select(hit(e.clientX - r.left, e.clientY - r.top));
    }
    down = null;
    dragging = false;
    idleAt = performance.now();
    cv.classList.remove("drag");
  };
  cv.addEventListener("pointerup", end);
  cv.addEventListener("pointercancel", end);
  cv.addEventListener("pointerleave", () => { if (!dragging) tip.style.opacity = "0"; });

  function select(country: Country | null) {
    if (country === selected) return;
    selected = country;
    idleAt = performance.now();
    if (country) flyTo(country);
    card.show(country);
    draw();
  }

  function flyTo({ _c: [lon, lat], _r }: Country) {
    const turn = ((-lon - rot[0] + 540) % 360 + 360) % 360 - 180;
    zoomTo = zoomToFit(_r);
    vel = [0, 0];
    flight = { from: rot, to: [rot[0] + turn, Math.max(-80, Math.min(80, -lat)), 0], zoom, start: performance.now() };
    limitZoom();
    draw();
  }

  [world] = await Promise.all([loadWorld(), gl?.loaded]);
  const card = startCountryCard(world, select);
  travels.onChange = () => { card.refresh(); draw(); };
  new ResizeObserver(resize).observe(cv);
  requestAnimationFrame(tick);
}

/** The apps' `CapitalMarker`: a terracotta seal with an ink rim and a cream star. */
function drawSeal(ctx: CanvasRenderingContext2D, [x, y]: [number, number]) {
  const { radius } = SEAL, rim = radius / 6;
  ctx.beginPath();
  ctx.arc(x, y, radius - rim / 2, 0, 2 * Math.PI);
  ctx.fillStyle = SEAL.fill;
  ctx.fill();
  ctx.lineWidth = rim;
  ctx.strokeStyle = SEAL.rim;
  ctx.stroke();
  ctx.beginPath();
  for (let corner = 0; corner < 10; corner++) {
    const angle = (corner * Math.PI) / 5, reach = radius * 0.6 * (corner % 2 ? 0.45 : 1);
    ctx.lineTo(x + Math.sin(angle) * reach, y - Math.cos(angle) * reach);
  }
  ctx.closePath();
  ctx.fillStyle = SEAL.star;
  ctx.fill();
}

/**
 * The realistic Earth: a full-screen quad whose shader inverts d3's
 * orthographic rotation per pixel, samples the Earth texture, covers it with
 * the status fills and hard-lights the relief over both (as iOS's
 * TerrainRelief does). The fills arrive in screen space, traced like the
 * borders, so the two always meet. Null without WebGL.
 */
function earth(c: HTMLCanvasElement) {
  const g = c.getContext("webgl", { premultipliedAlpha: true, antialias: true });
  if (!g) return null;
  const vs = "attribute vec2 p;void main(){gl_Position=vec4(p,0.,1.);}";
  const fs = `precision highp float;uniform sampler2D E,R,M;uniform vec2 rot,ctr,res;uniform float rad;
  ${globeLight}
  float hl(float b,float r){return r<.5?2.*b*r:1.-2.*(1.-b)*(1.-r);}
  void main(){ vec2 q=(gl_FragCoord.xy-ctr)/rad; float d=dot(q,q); if(d>1.){gl_FragColor=vec4(0.);return;}
    float z=sqrt(1.-d), ph=asin(clamp(q.y,-1.,1.)), la=atan(q.x,z);
    float x=cos(ph)*cos(la), y=cos(ph)*sin(la), zz=sin(ph);
    float l=atan(y,x*cos(rot.y)+zz*sin(rot.y))-rot.x, f=asin(clamp(zz*cos(rot.y)-x*sin(rot.y),-1.,1.));
    vec2 uv=vec2(fract(l/6.2831853+.5),.5-f/3.1415927);
    vec4 m=texture2D(M,vec2(gl_FragCoord.x,res.y-gl_FragCoord.y)/res); vec3 b=mix(texture2D(E,uv).rgb,m.rgb,m.a); float r=texture2D(R,uv).r;
    // Match the native perspective for lighting while keeping d3 geography orthographic.
    float depth = 15.0 / (4.0 + z);
    b = globeLight(b, vec3(q * depth / sqrt(15.0), 4.0 - depth));
    vec3 o=vec3(hl(b.r,r),hl(b.g,r),hl(b.b,r));
    float edge=1. - smoothstep(rad - 1., rad, sqrt(d) * rad); gl_FragColor=vec4(o*edge,edge); }`;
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
  let ready = false;
  const load = async (t: WebGLTexture | null, unit: number, src: string) => {
    const im = new Image();
    im.src = src;
    await im.decode();
    g.activeTexture(g.TEXTURE0 + unit);
    g.bindTexture(g.TEXTURE_2D, t);
    g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, g.RGBA, g.UNSIGNED_BYTE, im);
  };
  const loaded = Promise.all([load(tE, 0, c.dataset.earth!), load(tR, 1, c.dataset.relief!)])
    .then(() => { ready = true; }, () => { /* Flat colours instead. */ });
  const mask = document.createElement("canvas");
  const mc = mask.getContext("2d")!;
  let masked = true;
  return {
    loaded,
    get ok() { return ready; },
    draw(rot: number[], size: number, dpr: number, scale: number, fills: Fill[]) {
      const px = Math.round(size * dpr);
      if (c.width !== px) c.width = c.height = px;
      if (fills.length || masked) {
        masked = fills.length > 0;
        mask.width = mask.height = px;
        mc.scale(dpr, dpr);
        for (const { colour, shape } of fills) { mc.fillStyle = colour; mc.fill(shape); }
        g.activeTexture(g.TEXTURE2);
        g.bindTexture(g.TEXTURE_2D, tM);
        g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, g.RGBA, g.UNSIGNED_BYTE, mask);
      }
      g.viewport(0, 0, c.width, c.height);
      g.clearColor(0, 0, 0, 0);
      g.clear(g.COLOR_BUFFER_BIT);
      g.uniform2f(U("rot"), (rot[0] * Math.PI) / 180, (rot[1] * Math.PI) / 180);
      g.uniform2f(U("ctr"), c.width / 2, c.height / 2);
      g.uniform2f(U("res"), c.width, c.height);
      g.uniform1f(U("rad"), scale * dpr);
      g.drawArrays(g.TRIANGLE_STRIP, 0, 4);
    },
  };
}
