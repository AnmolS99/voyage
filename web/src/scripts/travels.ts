import { browserStore } from "./browser-store.ts";
import { TERRITORIES } from "./country-count.ts";

type Checked = { cities?: string[]; attractions?: string[] };
export type Checklist = keyof Checked;
type Travels = { v: 1; visited: string[]; wishlist: string[]; checked: Record<string, Checked> };

const saved = browserStore<Travels>("voyage.travels", (s) =>
  s?.v === 1 && Array.isArray(s.visited) && Array.isArray(s.wishlist)
    ? { v: 1, visited: s.visited, wishlist: s.wishlist, checked: s.checked ?? {} }
    : { v: 1, visited: [], wishlist: [], checked: {} });

const listeners: (() => void)[] = [];
saved.onChange = () => { for (const listener of listeners) listener(); };

const without = (list: string[], item: string) => list.filter((other) => other !== item);
const toggled = (list: string[], item: string) => (list.includes(item) ? without(list, item) : [...list, item]);

export const travels = {
  onChange(listener: () => void) { listeners.push(listener); },
  get persistent() { return saved.persistent; },
  get isEmpty() { return !saved.value.visited.length && !saved.value.wishlist.length; },
  get visitedCount() { return saved.value.visited.filter((code) => !TERRITORIES.has(code)).length; },
  isVisited: (code: string) => saved.value.visited.includes(code),
  isWished: (code: string) => saved.value.wishlist.includes(code),
  toggleVisited(code: string) {
    saved.value.visited = toggled(saved.value.visited, code);
    saved.write();
  },
  toggleWished(code: string) {
    saved.value.wishlist = toggled(saved.value.wishlist, code);
    saved.write();
  },
  isChecked: (code: string, list: Checklist, item: string) => saved.value.checked[code]?.[list]?.includes(item) ?? false,
  /** Checking a place also marks its country visited. Unchecking it leaves the country as it is. */
  toggleChecked(code: string, list: Checklist, item: string) {
    const country = (saved.value.checked[code] ??= {});
    const items = toggled(country[list] ?? [], item);
    if (items.length) country[list] = items;
    else delete country[list];
    if (!Object.keys(country).length) delete saved.value.checked[code];
    if (items.includes(item) && !travels.isVisited(code)) saved.value.visited = [...saved.value.visited, code];
    saved.write();
  },
};
