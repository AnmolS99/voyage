// The country graph as the apps read it (CountryGraph.swift, Android
// CountryGraph): neighbours, plus border crossings and border-to-border km
// stored as upper triangles. /daily-data.json carries the same files.

export type Triangle = number[][];
export type Alias = [text: string, kind: "name" | "formerName" | "part"];
export type CountryData = { code: string; name: string; capitals: string[]; aliases: Alias[] };
export type GameData = {
  version: string;
  codes: string[];
  crossings: Triangle;
  km: Triangle;
  neighbors: Record<string, string[]>;
  countries: CountryData[];
};

export type Graph = {
  version: string;
  /** The countries bordering `code`, sorted; empty for an island or an unknown code. */
  neighbors(code: string): string[];
  /** The fewest borders a route between two countries crosses: 0 for the same one, null for no route or an unknown code. */
  borderCrossings(a: string, b: string): number | null;
  /** Great-circle km between the closest points of two countries' outlines: 0 for neighbours, null for an unknown code. */
  borderDistanceKm(a: string, b: string): number | null;
};

export function makeGraph(data: Pick<GameData, "version" | "codes" | "crossings" | "km" | "neighbors">): Graph {
  const index = new Map(data.codes.map((c, i) => [c, i]));
  // rows[i][k] is the value between codes[i] and codes[i + 1 + k].
  const value = (rows: Triangle, a: string, b: string) => {
    const i = index.get(a), j = index.get(b);
    if (i === undefined || j === undefined) return null;
    if (i === j) return 0;
    return i < j ? rows[i][j - i - 1] : rows[j][i - j - 1];
  };
  return {
    version: data.version,
    neighbors: (code) => data.neighbors[code] ?? [],
    borderCrossings: (a, b) => {
      const v = value(data.crossings, a, b);
      return v === null || v < 0 ? null : v;
    },
    borderDistanceKm: (a, b) => value(data.km, a, b),
  };
}
