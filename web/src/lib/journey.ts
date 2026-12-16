import { readFileSync, readdirSync } from "node:fs";
import { join } from "node:path";
import { REPO } from "./repo";
import type { Destination } from "../scripts/journey";

const data = join(REPO, "shared/data");
export const journeyDir = join(data, "journey");

export function destinations(): Destination[] {
  const places = JSON.parse(readFileSync(join(journeyDir, "places.json"), "utf8"));
  const files = new Set(readdirSync(journeyDir));
  type Country = { name: string; continent: string; capital?: string };
  const { features }: { features: { id: string; properties: Country }[] } = JSON.parse(readFileSync(join(data, "world.geojson"), "utf8"));
  const countries = new Map<string, Country>(
    features.map(({ id, properties }) => [id, properties])
  );
  return Object.keys(places).sort().flatMap(code => {
    const country = countries.get(code);
    if (!country || !places[code]) return [];
    const { name, continent, capital } = country;
    return [{
      code, name, continent, capital, place: places[code],
      day: files.has(`${code}_day.webp`),
      night: files.has(`${code}_night.webp`),
    }];
  });
}
