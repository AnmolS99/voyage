// Name search for the guess fields, ported from the apps' CountrySearchIndex
// (iOS and Android, pinned by CountrySearchIndexTests on both): accents
// folded, aliases from country_aliases.json, and five ranked tiers.

export type AliasKind = "name" | "formerName" | "part" | "code";
export type Match = { item: string; alias: { text: string; kind: AliasKind } | null };

const FOLD: Record<string, string> = { "ø": "o", "æ": "ae", "œ": "oe", "ß": "ss", "ð": "d", "đ": "d", "þ": "th", "ł": "l", "-": " ", ".": "", "’": "'" };

/** Lowercase without accents: "Türkiye" and "turkiye" compare equal, hyphens read as spaces, full stops vanish. */
export function normalize(text: string) {
  return [...text.toLowerCase()].map((ch) => FOLD[ch] ?? ch).join("").normalize("NFD").replace(/\p{Mn}/gu, "");
}

/** Why a search listed an item its name doesn't explain. */
export function aliasLabel(alias: { text: string; kind: AliasKind }) {
  return { name: `Also known as ${alias.text}`, formerName: `Formerly ${alias.text}`, part: `Includes ${alias.text}`, code: `Country code ${alias.text}` }[alias.kind];
}

type Entry = { item: string; n: string; aliases: { text: string; kind: AliasKind; n: string }[]; code: { text: string; kind: AliasKind; n: string } | null };

export class SearchIndex {
  static minAliasQuery = 2;
  private entries: Entry[];

  constructor(items: { name: string; aliases?: [string, AliasKind][]; code?: string }[]) {
    this.entries = items
      .map(({ name, aliases = [], code }) => ({
        item: name,
        n: normalize(name),
        aliases: aliases.map(([text, kind]) => ({ text, kind, n: normalize(text) })),
        code: code ? { text: code, kind: "code" as const, n: normalize(code) } : null,
      }))
      .sort((a, b) => (a.n < b.n ? -1 : a.n > b.n ? 1 : 0));
  }

  search(query: string): Match[] {
    const q = normalize(query.trim());
    if (!q) return this.entries.map((e) => ({ item: e.item, alias: null }));
    const word = " " + q;
    const tiers: Match[][] = [[], [], [], [], []];
    for (const e of this.entries) {
      const contains = e.n.includes(q), prefix = e.n.startsWith(q);
      let tier: number;
      let alias: Entry["code"] = null;
      if ([...q].length < SearchIndex.minAliasQuery) {
        if (!contains) continue;
        tier = prefix ? 1 : 3;
      } else if ((alias = e.aliases.find((a) => a.n === q) ?? null)) tier = 0;
      else if (prefix) tier = 1;
      else if ((alias = e.aliases.find((a) => a.n.startsWith(q)) ?? (e.code?.n === q ? e.code : null))) tier = 2;
      else if (contains) tier = 3;
      else if ((alias = e.aliases.find((a) => (" " + a.n).includes(word)) ?? null)) tier = 4;
      else continue;
      tiers[tier].push({ item: e.item, alias: contains || !alias ? null : { text: alias.text, kind: alias.kind } });
    }
    return tiers.flat();
  }

  /** The dropdown for a guess field: nothing for a blank query. */
  suggestions(query: string) { return query.trim() ? this.search(query) : []; }

  /** What Enter submits: the dropdown's top row, or the typed text when nothing matches. */
  guessToSubmit(query: string) { return this.suggestions(query)[0]?.item ?? query; }
}
