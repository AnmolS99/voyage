// The world as the site's globes draw it: /world.json (made from
// shared/data/world.geojson at build time), fetched once per page.
import { geoArea, geoCentroid, geoContains, geoDistance } from "d3-geo";

export type Country = {
  type: "Feature";
  id: string;
  /** Name, continent, and capitals as [name, longitude, latitude]. */
  properties: { n: string; c: string; k: [string, number, number][] };
  geometry: any;
  /** Centroid, and the angular radius around it, so globes can skip countries on the far side. */
  _c: [number, number];
  _r: number;
};
export type World = { features: Country[]; byId: Map<string, Country> };

let loading: Promise<World> | null = null;

export function loadWorld(): Promise<World> {
  loading ??= fetch("/world.json")
    .then((r) => r.json())
    .then((w) => {
      for (const f of w.features as Country[]) {
        if (f.geometry.type === "MultiPolygon") {
          f.geometry.coordinates = f.geometry.coordinates.map((rings: number[][][]) =>
            geoArea({ type: "Polygon", coordinates: rings }) > 2 * Math.PI ? rings.map((r) => r.reverse()) : rings);
        }
        f._c = geoCentroid(f) as [number, number];
        let r = 0;
        if (f.geometry.type === "MultiPolygon") {
          for (const poly of f.geometry.coordinates) for (const pt of poly[0]) r = Math.max(r, geoDistance(f._c, pt));
        }
        f._r = r;
      }
      return { features: w.features, byId: new Map(w.features.map((f: Country) => [f.id, f])) };
    });
  return loading;
}

const DOT_DEGREES = 0.8;

/** A microstate dot's radius on screen: fixed on the globe as in the apps, but never below `min`. */
export const dotRadius = (globeRadius: number, min: number) => Math.max(min, (globeRadius * DOT_DEGREES * Math.PI) / 180);

/** The country under a point of a globe: microstate dots first (within `reach` px), then shapes. */
export function countryAt(world: World, projection: any, x: number, y: number, centre: [number, number], reach = 9): Country | null {
  const ll = projection.invert([x, y]);
  if (!ll || geoDistance(ll, centre) > Math.PI / 2) return null;
  let best: Country | null = null;
  let bd = reach;
  for (const f of world.features) {
    if (f.geometry.type !== "Point" || geoDistance(f.geometry.coordinates, centre) >= Math.PI / 2) continue;
    const p = projection(f.geometry.coordinates);
    const d = Math.hypot(p[0] - x, p[1] - y);
    if (d < bd) { bd = d; best = f; }
  }
  return best ?? world.features.find((f) => f.geometry.type !== "Point" && geoContains(f, ll)) ?? null;
}

export const MIN_ZOOM = 1, MAX_ZOOM = 8;
const FIT_MARGIN = 0.85;

/** The zoom where a country of angular radius `radius` fills the globe's window. */
export const zoomToFit = (radius: number) =>
  Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, FIT_MARGIN / Math.sin(Math.min(Math.max(radius, 1e-6), Math.PI / 2))));
