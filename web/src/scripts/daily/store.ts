// What the daily games remember in this browser: each finished game (for the
// list, the result and the streaks) and the game in progress. Nothing leaves
// the browser; the apps keep their own.
import type { Outcome } from "./games.ts";
import type { DailyGame } from "./strings.ts";

export type Moves = { guesses: string[]; hintsUsed: number; revealed: string | null };
export type Finished = Outcome & Moves;
type Saved = { v: 1; results: Record<string, Finished>; progress: Partial<Record<DailyGame, Moves & { day: string }>> };

const KEY = "voyage.daily";

let persistent = true;

function load(): Saved {
  try {
    const s = JSON.parse(localStorage.getItem(KEY) ?? "null");
    if (s?.v === 1 && s.results && s.progress) return s;
  } catch { persistent = false; }
  return { v: 1, results: {}, progress: {} };
}

let saved = load();
function write() {
  try {
    localStorage.setItem(KEY, JSON.stringify(saved));
  } catch {
    persistent = false;
  }
  store.onChange?.();
}

// Another tab may have played meanwhile.
addEventListener("storage", (e) => { if (e.key === KEY || e.key === null) store.refresh(); });

export const store = {
  onChange: null as (() => void) | null,
  get persistent() { return persistent; },
  refresh() {
    if (persistent) saved = load();
    store.onChange?.();
  },
  result: (game: DailyGame, day: string): Finished | null => saved.results[`${game}|${day}`] ?? null,
  progress(game: DailyGame, day: string): Moves | null {
    const p = saved.progress[game];
    return p && p.day === day ? { guesses: p.guesses, hintsUsed: p.hintsUsed, revealed: p.revealed } : null;
  },
  save(game: DailyGame, day: string, moves: Moves) {
    saved.progress[game] = { day, ...moves };
    write();
  },
  finish(game: DailyGame, day: string, finished: Finished) {
    saved.results[`${game}|${day}`] = finished;
    delete saved.progress[game];
    write();
  },
  /** Each day this game was finished, and whether it was solved. */
  days(game: DailyGame): Record<string, boolean> {
    const days: Record<string, boolean> = {};
    for (const [key, r] of Object.entries(saved.results)) {
      const [g, day] = key.split("|");
      if (g === game) days[day] = r.solved;
    }
    return days;
  },
};
