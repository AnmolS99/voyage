// A small draggable globe styled like the apps' game globes: ocean blue, green
// land and only the fills and outlines the game asks for.
import { geoDistance, geoInterpolate, geoOrthographic, geoPath } from "d3-geo";
import { countryAt, type World } from "./world";

type Options = {
  fill: (id: string) => string | null;
  outline: (id: string) => boolean;
  borders: () => boolean;
  onTap?: (id: string) => void;
  zoom?: number;
};

export type MiniGlobe = {
  redraw(): void;
  fly(id: string, id2?: string): void;
  jump(id: string, id2?: string): void;
  /** Changes the zoom, where 1 fits the whole globe. */
  zoom(z: number): void;
};

export function miniGlobe(cv: HTMLCanvasElement, world: World, { fill, outline, borders, onTap, zoom = 1 }: Options): MiniGlobe {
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

  function paint() {
    dirty = false;
    if (!sz) return;
    c.setTransform(dp, 0, 0, dp, 0, 0);
    c.clearRect(0, 0, w, h);
    pr.rotate(r as [number, number]);
    const ctr: [number, number] = [-r[0], -r[1]];
    pa.context(c);
    c.beginPath(); pa({ type: "Sphere" }); c.fillStyle = "#2F86A6"; c.fill();
    const vis = world.features.filter((f) => geoDistance(f._c, ctr) < Math.PI / 2 + f._r);
    const land = new Path2D();
    pa.context(land as any);
    for (const f of vis) pa(f);
    c.fillStyle = "#34BE82";
    c.fill(land);
    if (borders()) { c.strokeStyle = "rgba(26,26,31,.55)"; c.lineWidth = 0.6; c.stroke(land); }
    for (const f of vis) {
      const col = fill(f.id);
      if (!col) continue;
      const p = shape(f);
      c.fillStyle = col;
      c.fill(p);
      if (outline(f.id)) { c.strokeStyle = "#1A1A1F"; c.lineWidth = 1.1; c.stroke(p); }
    }
    for (const f of vis) {
      if (fill(f.id) || !outline(f.id)) continue;
      c.strokeStyle = "#1A1A1F"; c.lineWidth = 2; c.stroke(shape(f));
    }
    pa.context(c);
    c.beginPath(); pa({ type: "Sphere" }); c.lineWidth = 2.5; c.strokeStyle = "#1A1A1F"; c.stroke();
  }

  const loop = () => {
    if (want && !down) {
      r[0] += (want[0] - r[0]) * 0.12;
      r[1] += (want[1] - r[1]) * 0.12;
      dirty = true;
      if (Math.abs(want[0] - r[0]) + Math.abs(want[1] - r[1]) < 0.05) want = null;
    }
    if (dirty && !cv.closest("[hidden]")) paint();
    requestAnimationFrame(loop);
  };
  requestAnimationFrame(loop);

  cv.addEventListener("pointerdown", (e) => { down = { x: e.clientX, y: e.clientY, m: 0 }; want = null; cv.setPointerCapture(e.pointerId); });
  cv.addEventListener("pointermove", (e) => {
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
    if (down && down.m < 6 && onTap) {
      const b = cv.getBoundingClientRect();
      const f = countryAt(world, pr, e.clientX - b.left, e.clientY - b.top, [-r[0], -r[1]], 10);
      if (f) onTap(f.id);
    }
    down = null;
  });
  cv.addEventListener("pointercancel", () => { down = null; });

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
    zoom(z) { zoom = z; fit(); },
  };
  return globe;
}
