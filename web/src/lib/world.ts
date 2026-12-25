// The site's copies of the apps' world data, made at build time from
// shared/data so they can never drift from what the apps ship.
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { geoArea } from "d3-geo";
import { topology } from "topojson-server";
import { presimplify, quantile, simplify } from "topojson-simplify";
import { feature } from "topojson-client";
import { TERRITORIES } from "../scripts/country-count";
import { REPO } from "./repo";

const read = (name: string) => JSON.parse(readFileSync(join(REPO, "shared/data", name), "utf8"));

/** Steradians. Islands smaller than this are dropped when the country has more land. */
const TINY = 3e-6;
const round = (n: number) => Math.round(n * 1000) / 1000;

// GeoJSON winds outer rings counter-clockwise, d3-geo clockwise: a polygon d3
// reads as covering more than half the sphere is reversed.
const forD3 = (rings: number[][][]) =>
  geoArea({ type: "Polygon", coordinates: rings }) > 2 * Math.PI ? rings.map((ring) => [...ring].reverse()) : rings;
// The smaller side of a ring, whichever way it winds.
const area = (rings: number[][][]) => {
  const a = geoArea({ type: "Polygon", coordinates: [rings[0]] });
  return Math.min(a, 4 * Math.PI - a);
};

/**
 * world.geojson, light enough for a browser to spin: simplified as one
 * topology so neighbours keep shared borders (snapping coordinates to a grid
 * instead breaks d3's clipping), with each country's name, continent and capitals.
 */
export function worldForWeb() {
  const source = read("world.geojson");
  const polygons = {
    type: "FeatureCollection",
    features: source.features.filter((f: any) => f.geometry.type !== "Point"),
  };
  const topo = presimplify(topology({ countries: polygons }));
  const simple = feature(simplify(topo, quantile(topo, 0.1)), topo.objects.countries) as any;
  const shapes = new Map<string, any>(simple.features.map((f: any) => [f.id, f.geometry]));

  const features = source.features.map((f: any) => {
    const { name, continent, capital, capitalLon, capitalLat, otherCapitals = [] } = f.properties;
    const capitals = [...(capital ? [{ name: capital, lon: capitalLon, lat: capitalLat }] : []), ...otherCapitals]
      .map((c: any) => [c.name, round(c.lon), round(c.lat)]);
    const properties = { n: name, c: continent, k: capitals };
    // topojson-client leaves Points quantized, so microstates come from the source.
    if (f.geometry.type === "Point") {
      return { type: "Feature", id: f.id, properties, geometry: { type: "Point", coordinates: f.geometry.coordinates.map(round) } };
    }
    const shape = shapes.get(f.id);
    let parts: number[][][][] = shape.type === "Polygon" ? [shape.coordinates] : shape.coordinates;
    parts = parts
      .filter((rings) => rings[0].length >= 4)
      .map((rings) => forD3(rings.filter((ring, i) => ring.length >= 4 && (i === 0 || area([ring]) > TINY))));
    const big = parts.filter((rings) => area(rings) > TINY);
    const coordinates = (big.length ? big : parts).map((rings) => rings.map((ring) => ring.map(([x, y]) => [round(x), round(y)])));
    return { type: "Feature", id: f.id, properties, geometry: { type: "MultiPolygon", coordinates } };
  });
  return { type: "FeatureCollection", features };
}

/** In the order of the apps' `Continent.allCases`. */
const CONTINENTS = ["Africa", "Asia", "Europe", "North America", "South America", "Oceania", "Antarctica"];

/** Every place on the map by continent, by name, with whether it counts toward the 195. */
export function countriesByContinent() {
  const countries = read("world.geojson").features.map((f: any) => ({
    code: f.id as string,
    name: f.properties.name as string,
    continent: f.properties.continent as string,
    counts: !TERRITORIES.has(f.id),
  }));
  const stray = countries.find((c: any) => !CONTINENTS.includes(c.continent));
  if (stray) throw new Error(`${stray.name} is on an unknown continent: ${stray.continent}`);
  const sortName = (name: string) => name.replace(/^The /, "");
  return CONTINENTS.map((name) => {
    const places: { code: string; name: string; counts: boolean }[] = countries
      .filter((c: any) => c.continent === name)
      .sort((a: any, b: any) => sortName(a.name).localeCompare(sortName(b.name), "en"));
    return { name, places, total: places.filter((place) => place.counts).length };
  });
}

export const highlights = (): Record<string, { cities: string[]; attractions: string[] }> => read("country_highlights.json");

/** Possible Hot or Cold answers on the site's practice round. */
const HOT_OR_COLD = ["KE", "PE", "MN", "VN", "PL", "MA", "CA", "AU", "AR", "EG", "FI", "TH", "CO", "IR", "NG", "NO"];

/**
 * What the daily games' practice rounds need: every country's land neighbours
 * (Shortest Route) and the border-to-border km from each possible Hot or Cold
 * answer to every country.
 */
export function dailyForWeb() {
  const { neighbors } = read("neighbors.json");
  const { codes, rows } = read("border_distances.json");
  // rows[i][k] is the km between codes[i] and codes[i + 1 + k]
  const between = (a: number, b: number) => (a === b ? 0 : a < b ? rows[a][b - a - 1] : rows[b][a - b - 1]);
  const km = Object.fromEntries(
    HOT_OR_COLD.map((answer) => {
      const i = codes.indexOf(answer);
      if (i < 0) throw new Error(`${answer} is not in border_distances.json`);
      return [answer, Object.fromEntries(codes.map((code: string, j: number) => [code, between(i, j)]))];
    }),
  );
  return { neighbors, km };
}

/**
 * Everything today's real daily games need to play and check a guess on the
 * site, as the apps ship it: the graph (neighbours, border crossings and
 * border-to-border km, as triangles) and each country's name, capitals and
 * search aliases. The puzzles themselves come from Supabase at run time.
 */
export function dailyGameData() {
  const { version, neighbors } = read("neighbors.json");
  const crossings = read("border_crossings.json");
  const distances = read("border_distances.json");
  if (crossings.codes.join() !== distances.codes.join()) throw new Error("border_crossings.json and border_distances.json list different countries");
  const aliases = read("country_aliases.json");
  const countries = read("world.geojson").features.map((f: any) => {
    const a = aliases[f.id] ?? {};
    return {
      code: f.id,
      name: f.properties.name,
      capitals: [f.properties.capital, ...(f.properties.otherCapitals ?? []).map((c: any) => c.name)].filter(Boolean),
      // [text, kind]: other names first, then former names, then parts, as the apps search them.
      aliases: [
        ...(a.names ?? []).map((t: string) => [t, "name"]),
        ...(a.formerly ?? []).map((t: string) => [t, "formerName"]),
        ...(a.includes ?? []).map((t: string) => [t, "part"]),
      ],
    };
  });
  return { version, codes: distances.codes, crossings: crossings.rows, km: distances.rows, neighbors, countries };
}
