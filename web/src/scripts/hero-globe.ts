// The hero globe: drag to spin, tap to colour a country in (visited, then
// wishlist, then off). It looks like the apps with Terrain on: WebGL draws the
// Earth texture with the status fills and hard-lights the relief over both, and
// a 2D canvas on top draws the borders. Without WebGL it falls back to flat
// colours. The counter and the medal bars follow it.
import { geoDistance, geoEquirectangular, geoOrthographic, geoPath } from "d3-geo";
import { countryAt, loadWorld, type World } from "./world";

const $ = (id: string) => document.getElementById(id)!;
const COL = { v: "#F2F013", w: "#9966CC", land: "#34BE82", ocean: "#2F86A6" } as const;
const SAMPLE = {
  visited: ["NO", "SE", "DK", "GB", "FR", "ES", "IT", "DE", "NL", "GR", "PT", "CH", "AT", "IE", "BE", "CZ", "TR", "IN", "JP", "AE", "US"],
  wishlist: ["IS", "MA", "PE", "KE", "NZ"],
};

// The apps' continent medals (Achievement.explorerThresholds): UN states only,
// gold is the whole continent.
const CONTINENTS: [string, number, number][] = [
  ["Europe", 10, 25], ["Asia", 10, 25], ["Africa", 10, 30],
  ["North America", 5, 15], ["South America", 3, 8], ["Oceania", 3, 8],
];
const NON_UN = new Set(["Antarctica", "Bermuda", "Falkland Islands", "Faroe Islands", "French Guiana", "French Southern and Antarctic Lands",
  "Greenland", "Kosovo", "New Caledonia", "Puerto Rico", "Taiwan", "Western Sahara"]);

type Status = "v" | "w";

export function startHeroGlobe() {
  const cv = $("globe") as HTMLCanvasElement;
  const ctx = cv.getContext("2d")!;
  const tip = $("tip");
  const status = new Map<string, Status>();
  const seed = () => {
    status.clear();
    SAMPLE.visited.forEach((c) => status.set(c, "v"));
    SAMPLE.wishlist.forEach((c) => status.set(c, "w"));
  };
  seed();

  let world: World | null = null;
  let size = 0, dpr = 1, rot: [number, number, number] = [-10, -32, 0], vel = [0.12, 0], dragging = false, last = 0, idleAt = 0;
  let shade: CanvasGradient | null = null;
  // Zoom, so the small countries drawn as dots are easy to tap. 1 is the whole globe.
  const ZOOM_MIN = 1, ZOOM_MAX = 4;
  let zoom = 1, zoomTo = 1;
  const radius = () => (size / 2 - 6) * zoom;
  let needs = true;
  const draw = () => { needs = true; };
  const proj = geoOrthographic().clipAngle(90).precision(0);
  const path = geoPath(proj, ctx).pointRadius(3.2);
  const sphere = { type: "Sphere" } as const;

  const gl = earth($("gl") as HTMLCanvasElement, status, () => world, draw);

  function resize() {
    const r = cv.getBoundingClientRect();
    size = r.width;
    dpr = Math.min(2, window.devicePixelRatio || 1);
    cv.width = size * dpr;
    cv.height = size * dpr;
    proj.translate([size / 2, size / 2]).scale(radius());
    shade = ctx.createRadialGradient(size * 0.36, size * 0.3, size * 0.05, size / 2, size / 2, size / 2);
    shade.addColorStop(0, "rgba(255,255,255,.18)");
    shade.addColorStop(0.6, "rgba(0,0,0,0)");
    shade.addColorStop(1, "rgba(0,0,0,.28)");
    draw();
  }

  function render() {
    needs = false;
    if (!size) return;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, size, size);
    proj.rotate(rot);
    const centre: [number, number] = [-rot[0], -rot[1]];
    const real = gl?.ok;
    if (real) gl!.draw(rot, size, dpr, radius());
    path.context(ctx);
    if (!real) { ctx.beginPath(); path(sphere); ctx.fillStyle = COL.ocean; ctx.fill(); }
    if (world) {
      const vis = world.features.filter((f) => geoDistance(f._c, centre) < Math.PI / 2 + f._r);
      const all = new Path2D();
      path.context(all as any);
      for (const f of vis) if (f.geometry.type !== "Point") path(f);
      if (!real) {
        ctx.fillStyle = COL.land;
        ctx.fill(all);
        for (const k of ["v", "w"] as const) {
          const p = new Path2D();
          path.context(p as any);
          let any = false;
          for (const f of vis) if (status.get(f.id) === k) { path(f); any = true; }
          if (any) { ctx.fillStyle = COL[k]; ctx.fill(p); }
        }
      }
      ctx.strokeStyle = "rgba(26,26,31,.7)";
      ctx.lineWidth = 0.6;
      ctx.lineJoin = "round";
      ctx.stroke(all);
      path.context(ctx);
    }
    ctx.fillStyle = shade!;
    ctx.beginPath();
    path(sphere);
    ctx.fill();
    // Countries too small to draw get a dot on top, a little bigger as you zoom in.
    if (world) {
      const r = 3 + (zoom - 1) * 0.8;
      for (const f of world.features) {
        if (f.geometry.type !== "Point" || geoDistance(f.geometry.coordinates, centre) > Math.PI / 2 - 0.02) continue;
        const [x, y] = proj(f.geometry.coordinates)!;
        const s = status.get(f.id);
        ctx.beginPath();
        ctx.arc(x, y, r, 0, 2 * Math.PI);
        ctx.fillStyle = s ? COL[s] : "#FFFDF9";
        ctx.fill();
        ctx.lineWidth = 1.2;
        ctx.strokeStyle = "#1A1A1F";
        ctx.stroke();
      }
    }
  }

  const motion = matchMedia("(prefers-reduced-motion: reduce)");
  function tick(t: number) {
    const dt = Math.min(50, t - (last || t));
    last = t;
    if (Math.abs(zoomTo - zoom) > 1e-3) {
      zoom = motion.matches ? zoomTo : zoom + (zoomTo - zoom) * 0.25;
      proj.scale(radius());
      draw();
    }
    if (motion.matches) {
      vel[0] = vel[1] = 0;
    } else if (!dragging) {
      const idle = t - idleAt > 2500;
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

  const hit = (x: number, y: number) => (world ? countryAt(world, proj, x, y, [-rot[0], -rot[1]]) : null);
  let down: { x: number; y: number; moved: number } | null = null;
  // Fingers on the globe, for pinch zoom.
  const touches = new Map<number, { x: number; y: number }>();
  let pinch: { dist: number; zoom: number } | null = null;
  const spread = () => { const [a, b] = [...touches.values()]; return Math.hypot(a.x - b.x, a.y - b.y); };
  const setZoom = (z: number, now = false) => {
    zoomTo = Math.max(ZOOM_MIN, Math.min(ZOOM_MAX, z));
    if (now) { zoom = zoomTo; proj.scale(radius()); draw(); }
    ($("zoom-out") as HTMLButtonElement).disabled = zoomTo <= ZOOM_MIN;
    ($("zoom-in") as HTMLButtonElement).disabled = zoomTo >= ZOOM_MAX;
  };
  cv.addEventListener("pointerdown", (e) => {
    touches.set(e.pointerId, { x: e.clientX, y: e.clientY });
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
    if (down.moved < 6) {
      const f = hit(e.clientX - r.left, e.clientY - r.top);
      if (f) {
        const s = status.get(f.id);
        if (!s) status.set(f.id, "v");
        else if (s === "v") status.set(f.id, "w");
        else status.delete(f.id);
        update();
        draw();
        const now = status.get(f.id);
        showTip(f.properties.n + (now === "v" ? " · visited" : now === "w" ? " · wishlist" : ""), e.clientX - r.left, e.clientY - r.top);
      }
    }
    down = null;
    dragging = false;
    idleAt = performance.now();
    cv.classList.remove("drag");
  };
  cv.addEventListener("pointerup", end);
  cv.addEventListener("pointercancel", end);
  cv.addEventListener("pointerleave", () => { if (!dragging) tip.style.opacity = "0"; });
  $("reset").onclick = () => {
    if (status.size) { status.clear(); $("reset").textContent = "Show the sample"; }
    else { seed(); $("reset").textContent = "Start from zero"; }
    update();
    draw();
  };

  function update() {
    gl?.dirty();
    const v = [...status.values()].filter((s) => s === "v").length;
    $("cnt").textContent = v + (v === 1 ? " country" : " countries");
    $("pct").textContent = Math.round((v / 207) * 100) + "%";
    const conts = document.getElementById("conts");
    if (!world || !conts) return;
    conts.innerHTML = CONTINENTS.map(([c, b, s]) => {
      const all = world!.features.filter((f) => f.properties.c === c && !NON_UN.has(f.properties.n));
      const n = all.length, have = all.filter((f) => status.get(f.id) === "v").length;
      const tier = have >= n ? "gold" : have >= s ? "silver" : have >= b ? "bronze" : "none";
      const next = tier === "gold" ? "Gold earned" : tier === "none" ? `${b - have} more for bronze` : tier === "bronze" ? `${s - have} more for silver` : `${n - have} more for gold`;
      return `<div class="cont"><div class="medal ${tier}">${tier === "none" ? "–" : tier[0].toUpperCase()}</div><div><div class="row">${c}<span>${have} of ${n} · ${next}</span></div><div class="track"><span style="width:${(have / n) * 100}%"></span><i style="left:${(b / n) * 100}%"></i><i style="left:${(s / n) * 100}%"></i></div></div></div>`;
    }).join("");
  }

  update();
  new ResizeObserver(resize).observe(cv);
  loadWorld().then((w) => { world = w; update(); draw(); }).catch(() => {});
  requestAnimationFrame(tick);
}

/**
 * The realistic Earth: a full-screen quad whose shader inverts d3's
 * orthographic rotation per pixel, samples the Earth texture and an
 * equirectangular mask of the status fills, and hard-lights the relief over
 * both (as iOS's TerrainRelief does). Null without WebGL.
 */
function earth(c: HTMLCanvasElement, status: Map<string, Status>, world: () => World | null, redraw: () => void) {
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
  mask.width = 2048;
  mask.height = 1024;
  const mc = mask.getContext("2d")!;
  const mp = geoPath(geoEquirectangular().scale(1024 / Math.PI).translate([1024, 512]).precision(0), mc).pointRadius(2.5);
  let maskDirty = true;
  return {
    get ok() { return ready === 2; },
    dirty() { maskDirty = true; },
    draw(rot: number[], size: number, dpr: number, scale: number) {
      if (c.width !== Math.round(size * dpr)) c.width = c.height = Math.round(size * dpr);
      const w = world();
      if (maskDirty && w) {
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
