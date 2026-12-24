import { shadeGlobe } from "./globe-light";
import { GAME_GRID, GAME_LAND, GAME_OCEAN, ROUTE_ENDS } from "./daily/colors";
import { geoDistance, geoGraticule, geoInterpolate, geoOrthographic, geoPath } from "d3-geo";
import { countryAt, dotRadius, type Country, type World } from "./world";

type Options = {
  fill: (id: string) => string | null;
  outline: (id: string) => boolean;
  borders: () => boolean;
  /** Draws no land, only the filled and outlined countries. */
  blank?: boolean;
  onTap?: (id: string) => void;
  zoom?: number;
  /** Pinch (touch or trackpad) zooms, between MIN_ZOOM and MAX_ZOOM. */
  zoomable?: boolean;
};

export const MIN_ZOOM = 1, MAX_ZOOM = 8;
const MIN_DOT = 2.6, MIN_DOT_REACH = 10;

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

export function miniGlobe(cv: HTMLCanvasElement, world: World, { fill, outline, borders, blank = false, onTap, zoom = 1, zoomable = false }: Options): MiniGlobe {
  const c = cv.getContext("2d")!;
  const pr = geoOrthographic().clipAngle(90).precision(0);
  const pa = geoPath(pr, c);
  let r = [0, 0], sz = 0, w = 0, h = 0, dp = 1, want: number[] | null = null, dirty = true;
  let down: { x: number; y: number; m: number } | null = null;
  const fit = () => {
    const b = cv.getBoundingClientRect();
    if (!b.width) return;
    const first = !sz;
    // The globe fits the shorter side, so a wide canvas shows more around it.
    w = b.width;
    h = b.height || b.width;
    sz = Math.min(w, h);
    dp = Math.min(2, devicePixelRatio || 1);
    cv.width = Math.round(w * dp);
    cv.height = Math.round(h * dp);
    pr.translate([w / 2, first ? h / 2 : pr.translate()[1]]);
    if (first) pr.scale(fitted());
    // Resizing clears the canvas, so a frame without a paint would flash.
    paint();
  };
  const fitted = () => (sz / 2 - 4) * zoom;
  const ease = (from: number, to: number) =>
    motion.matches || Math.abs(to - from) < 0.5 ? to : from + (to - from) * 0.2;
  new ResizeObserver(fit).observe(cv);
  const shape = (f: any) => { const p = new Path2D(); pa.context(p as any); pa(f); return p; };

  const grid = geoGraticule().step([15, 15]).precision(1)();
  function paint() {
    dirty = false;
    if (!sz) return;
    c.setTransform(dp, 0, 0, dp, 0, 0);
    c.clearRect(0, 0, w, h);
    pr.rotate(r as [number, number]);
    const ctr: [number, number] = [-r[0], -r[1]];
    pa.context(c);
    c.beginPath(); pa({ type: "Sphere" });
    const radius = pr.scale();
    pa.pointRadius(dotRadius(radius, MIN_DOT));
    c.fillStyle = GAME_OCEAN;
    c.fill();
    // Resample the long meridians without adding points to country boundaries.
    pr.precision(.3);
    c.beginPath(); pa(grid);
    pr.precision(0);
    c.strokeStyle = GAME_GRID;
    c.lineWidth = .9;
    c.stroke();
    const vis = world.features.filter((f) => geoDistance(f._c, ctr) < Math.PI / 2 + f._r);
    const dots = vis.filter((f) => f.geometry.type === "Point");
    const shapes = vis.filter((f) => f.geometry.type !== "Point");
    paintLand(shapes);
    shadeGlobe(c, pr.translate(), radius);
    paintMarked(shapes);
    // Dots go on top, so a coloured neighbour never hides one that can be tapped.
    for (const dot of dots) {
      const land = paintLand([dot]);
      if (!land) break;
      c.save();
      c.clip(land);
      shadeGlobe(c, pr.translate(), radius);
      c.restore();
    }
    paintMarked(dots);
    pa.context(c);
    c.beginPath(); pa({ type: "Sphere" }); c.lineWidth = 2.5; c.strokeStyle = "#1A1A1F"; c.stroke();
  }

  function paintLand(countries: Country[]) {
    if (blank && !borders()) return null;
    const land = new Path2D();
    pa.context(land as any);
    for (const f of countries) pa(f);
    if (!blank) { c.fillStyle = GAME_LAND; c.fill(land); }
    if (borders()) { c.strokeStyle = blank ? "#A9C4CB" : "rgba(51,38,26,.65)"; c.lineWidth = 0.6; c.stroke(land); }
    return land;
  }

  function paintMarked(countries: Country[]) {
    for (const f of countries) {
      const col = fill(f.id);
      if (!col) continue;
      const p = shape(f);
      c.fillStyle = col;
      c.fill(p);
      if (outline(f.id)) { c.strokeStyle = blank ? "#14323C" : "#1A1A1F"; c.lineWidth = 1.1; c.stroke(p); }
    }
    for (const f of countries) {
      if (fill(f.id) || !outline(f.id)) continue;
      c.strokeStyle = ROUTE_ENDS; c.lineWidth = 2; c.stroke(shape(f));
    }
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
    const y = pr.translate()[1];
    if (sz && (pr.scale() !== fitted() || y !== h / 2)) {
      pr.scale(ease(pr.scale(), fitted())).translate([w / 2, ease(y, h / 2)]);
      dirty = true;
    }
    if (dirty && !cv.closest("[hidden]")) paint();
    requestAnimationFrame(loop);
  };
  requestAnimationFrame(loop);

  const setZoom = (z: number) => {
    zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, z));
    if (sz) pr.scale(fitted());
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
      const f = countryAt(world, pr, e.clientX - b.left, e.clientY - b.top, [-r[0], -r[1]], dotRadius(pr.scale(), MIN_DOT_REACH));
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
