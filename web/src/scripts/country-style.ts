export type Paint = "plain" | "visited" | "wishlist" | "both";
export type CountryStyle = { fill: Paint; border: Paint };

/** The apps' `CountryStyle`: a selected country gives its paint up to its border and shows plain land inside. */
export function countryStyle(visited: boolean, wished: boolean, selected: boolean): CountryStyle {
  const status: Paint = visited && wished ? "both" : visited ? "visited" : wished ? "wishlist" : "plain";
  return selected ? { fill: "plain", border: status } : { fill: status, border: "plain" };
}
