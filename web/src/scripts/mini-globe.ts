import { GAME_GRID, GAME_LAND, GAME_OCEAN, ROUTE_ENDS } from "./daily/colors";
import { geoDistance, geoGraticule, geoInterpolate, geoOrthographic, geoPath } from "d3-geo";
import { earth } from "./earth";
import { countryAt, type World } from "./world";

type Options = {
  fill: (id: string) => string | null;
  outline: (id: string) => boolean;
  borders: () => boolean;
  surface?: () => "blank" | "earth";
  onTap?: (id: string) => void;
  zoom?: number;
  /** Pinch (touch or trackpad) zooms, between MIN_ZOOM and MAX_ZOOM. */
  zoomable?: boolean;
};

export const MIN_ZOOM = 1, MAX_ZOOM = 8;

export type MiniGlobe = {
  redraw(): void;
  fly(id: string, id2?: string): void;
  jump(id: string, id2?: string): void;
  frameRoute(stops: string[], instant?: boolean): void;
  /** Changes the zoom, where 1 fits the whole globe. */
  zoom(z: number): void;
  /** Zooms by a factor, within MIN_ZOOM and MAX_ZOOM. */
  zoomBy(f: number): void;
};

export function miniGlobe(cv: HTMLCanvasElement, world: World, { fill, outline, borders, surface, onTap, zoom = 1, zoomable = false }: Options): MiniGlobe {
  const c = cv.getContext("2d")!;
  const pr = geoOrthographic().clipAngle(90).precision(0);
  const pa = geoPath(pr, c).pointRadius(2.6);
  let r = [0, 0], sz = 0, w = 0, h = 0, dp = 1, want: number[] | null = null, dirty = true;
  let down: { x: number; y: number; m: number } | null = null;
  const fit = () => {
    const b = cv.getBoundingClientRect();
    if (!b.width) return;
    // The globe fits the shorter side, so a wide canvas shows more around it.
    w = b.width;
    h = b.height || b.width;
    sz = Math.min(w, h);
    dp = Math.min(2, devicePixelRatio || 1);
    cv.width = Math.round(w * dp);
    cv.height = Math.round(h * dp);
    pr.translate([w / 2, h / 2]).scale((sz / 2 - 4) * zoom);
    dirty = true;
  };
  new ResizeObserver(fit).observe(cv);
  const shape = (f: any) => { const p = new Path2D(); pa.context(p as any); pa(f); return p; };

  const grid = geoGraticule().step([15, 15]).precision(1)();
  let layer: HTMLCanvasElement | undefined;
  let terrain: ReturnType<typeof earth>;
  function paint() {
    dirty = false;
    if (!sz) return;
    c.setTransform(dp, 0, 0, dp, 0, 0);
    c.clearRect(0, 0, w, h);
    pr.rotate(r as [number, number]);
    const ctr: [number, number] = [-r[0], -r[1]];
    pa.context(c);
    const mode = surface?.();
    const blank = mode === "blank";
    c.beginPath(); pa({ type: "Sphere" });
    if (mode !== "earth") {
      const radius = pr.scale();
      const sea = c.createRadialGradient(w / 2 - radius * .22, h / 2 - radius * .28, 0, w / 2, h / 2, radius);
      sea.addColorStop(0, "#203D59");
      sea.addColorStop(.68, GAME_OCEAN);
      sea.addColorStop(1, "#0C1B31");
      c.fillStyle = sea;
      c.fill();
      // Resample the long meridians without adding points to country boundaries.
      pr.precision(.3);
      c.beginPath(); pa(grid);
      pr.precision(0);
      c.strokeStyle = GAME_GRID;
      c.lineWidth = .9;
      c.stroke();
    } else {
      c.fillStyle = GAME_OCEAN;
      c.fill();
    }
    const vis = world.features.filter((f) => geoDistance(f._c, ctr) < Math.PI / 2 + f._r);
    if (mode === "earth" && !layer) {
      layer = document.createElement("canvas");
      Object.assign(layer.dataset, cv.dataset);
      terrain = earth(layer, null, () => null, () => { dirty = true; });
    }
    const textured = mode === "earth" && terrain?.ok;
    if (textured) {
      terrain!.draw(r, w, dp, pr.scale(), h);
      c.drawImage(layer!, 0, 0, w, h);
    }
    if (!blank || borders()) {
      const land = new Path2D();
      pa.context(land as any);
      for (const f of vis) pa(f);
      if (!textured && !blank) { c.fillStyle = GAME_LAND; c.fill(land); }
      if (borders()) { c.strokeStyle = blank ? "#93AEC4" : "rgba(12,27,49,.65)"; c.lineWidth = 0.6; c.stroke(land); }
    }
    for (const f of vis) {
      const col = fill(f.id);
      if (!col) continue;
      const p = shape(f);
      c.fillStyle = col;
      c.fill(p);
      if (outline(f.id)) { c.strokeStyle = blank ? "#0C1B31" : "#1A1A1F"; c.lineWidth = 1.1; c.stroke(p); }
    }
    for (const f of vis) {
      if (fill(f.id) || !outline(f.id)) continue;
      c.strokeStyle = ROUTE_ENDS; c.lineWidth = 2; c.stroke(shape(f));
    }
    pa.context(c);
    c.beginPath(); pa({ type: "Sphere" }); c.lineWidth = 2.5; c.strokeStyle = "#1A1A1F"; c.stroke();
  }

  const motion = matchMedia("(prefers-reduced-motion: reduce)");
  const loop = () => {
    if (want && !down) {
      const step = motion.matches ? 1 : 0.12;
      r[0] += (want[0] - r[0]) * step;
      r[1] += (want[1] - r[1]) * step;
      dirty = true;
      if (Math.abs(want[0] - r[0]) + Math.abs(want[1] - r[1]) < 0.05) want = null;
    }
    if (dirty && !cv.closest("[hidden]")) paint();
    requestAnimationFrame(loop);
  };
  requestAnimationFrame(loop);

  const setZoom = (z: number) => {
    zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, z));
    if (sz) pr.scale((sz / 2 - 4) * zoom);
    dirty = true;
  };
  // Two fingers pinch: the zoom follows the change in their distance, and no tap or drag counts.
  const touches = new Map<number, { x: number; y: number }>();
  let pinch: { d: number; z: number } | null = null;
  const spread = () => { const [a, b] = [...touches.values()]; return Math.hypot(a.x - b.x, a.y - b.y) || 1; };

  cv.addEventListener("pointerdown", (e) => {
    touches.set(e.pointerId, { x: e.clientX, y: e.clientY });
    cv.setPointerCapture(e.pointerId);
    want = null;
    if (zoomable && touches.size === 2) { pinch = { d: spread(), z: zoom }; down = null; return; }
    if (touches.size === 1) down = { x: e.clientX, y: e.clientY, m: 0 };
  });
  cv.addEventListener("pointermove", (e) => {
    if (touches.has(e.pointerId)) touches.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (pinch && touches.size === 2) { setZoom(pinch.z * (spread() / pinch.d)); return; }
    if (!down) return;
    const k = (180 / (sz * Math.PI * zoom)) * 1.1, dx = e.clientX - down.x, dy = e.clientY - down.y;
    down.m += Math.abs(dx) + Math.abs(dy);
    r[0] += dx * k;
    r[1] = Math.max(-80, Math.min(80, r[1] - dy * k));
    down.x = e.clientX;
    down.y = e.clientY;
    dirty = true;
  });
  cv.addEventListener("pointerup", (e) => {
    touches.delete(e.pointerId);
    if (pinch) { if (!touches.size) pinch = null; return; }
    if (down && down.m < 6 && onTap) {
      const b = cv.getBoundingClientRect();
      const f = countryAt(world, pr, e.clientX - b.left, e.clientY - b.top, [-r[0], -r[1]], 10);
      if (f) onTap(f.id);
    }
    down = null;
  });
  cv.addEventListener("pointercancel", (e) => { touches.delete(e.pointerId); if (!touches.size) pinch = null; down = null; });
  // A trackpad pinch arrives as a wheel with ctrlKey. A plain wheel scrolls the page.
  if (zoomable) cv.addEventListener("wheel", (e) => {
    if (!e.ctrlKey) return;
    e.preventDefault();
    setZoom(zoom * Math.exp(-e.deltaY * 0.01));
  }, { passive: false });

  const globe: MiniGlobe = {
    redraw() { dirty = true; },
    fly(id, id2) {
      const a = world.byId.get(id);
      if (!a) return;
      let ll: number[] = a._c;
      const b = id2 ? world.byId.get(id2) : null;
      if (b) ll = geoInterpolate(a._c, b._c)(0.5);
      let lon = -ll[0];
      while (lon - r[0] > 180) lon -= 360;
      while (lon - r[0] < -180) lon += 360;
      want = [lon, -ll[1]];
    },
    jump(id, id2) { globe.fly(id, id2); if (want) { r = want.slice(); want = null; } dirty = true; },
    frameRoute(stops, instant = false) {
      const first = stops[0], last = stops[stops.length - 1];
      const a = world.byId.get(first), b = world.byId.get(last);
      if (!a || !b) return;
      const midpoint = geoInterpolate(a._c, b._c)(0.5);
      let radius = 0;
      for (const id of stops) {
        const f = world.byId.get(id);
        if (f) radius = Math.max(radius, geoDistance(midpoint, f._c) + Math.min(f._r, 0.22));
      }
      const z = Math.min(4, 0.86 / Math.sin(Math.min(radius + 0.04, Math.PI / 2)));
      setZoom(z < 1.2 ? 1 : z);
      if (instant) globe.jump(first, last);
      else globe.fly(first, last);
    },
    zoom(z) { setZoom(z); },
    zoomBy(f) { setZoom(zoom * f); },
  };
  return globe;
}
