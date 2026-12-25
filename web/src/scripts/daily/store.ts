// What the daily games remember in this browser: each finished game (for the
// list, the result and the streaks), whether it's in the world stats yet
// (submit.ts), and the game in progress. The apps keep their own.
import { browserStore } from "../browser-store.ts";
import type { Outcome } from "./games.ts";
import type { DailyGame } from "./strings.ts";

export type Moves = { guesses: string[]; hintsUsed: number; revealed: string | null };
export type Finished = Outcome & Moves;
type Submission = { id: string; counted: boolean };
type Saved = { v: 1; submissions: Record<string, Submission>; results: Record<string, Finished>; progress: Partial<Record<DailyGame, Moves & { day: string }>> };

const saved = browserStore<Saved>("voyage.daily", (s) =>
  s?.v === 1 && s.results && s.progress ? { ...s, submissions: s.submissions ?? {} } : { v: 1, submissions: {}, results: {}, progress: {} });

export const store = {
  set onChange(listener: (() => void) | null) { saved.onChange = listener; },
  get persistent() { return saved.persistent; },
  refresh: saved.refresh,
  result: (game: DailyGame, day: string): Finished | null => saved.value.results[`${game}|${day}`] ?? null,
  progress(game: DailyGame, day: string): Moves | null {
    const p = saved.value.progress[game];
    return p && p.day === day ? { guesses: p.guesses, hintsUsed: p.hintsUsed, revealed: p.revealed } : null;
  },
  save(game: DailyGame, day: string, moves: Moves) {
    saved.value.progress[game] = { day, ...moves };
    saved.write();
  },
  finish(game: DailyGame, day: string, finished: Finished) {
    saved.value.results[`${game}|${day}`] = finished;
    const id = globalThis.crypto?.randomUUID?.();
    if (id) saved.value.submissions[`${game}|${day}`] = { id, counted: false };
    delete saved.value.progress[game];
    saved.write();
  },
  submission: (game: DailyGame, day: string): Submission | null => saved.value.submissions[`${game}|${day}`] ?? null,
  /** The server counted the game, or refused it for good. */
  settle(game: DailyGame, day: string, counted: boolean) {
    const key = `${game}|${day}`;
    if (counted && saved.value.submissions[key]) saved.value.submissions[key].counted = true;
    else delete saved.value.submissions[key];
    saved.write();
  },
  /** Finished games the server doesn't have yet. */
  unsent: () => Object.entries(saved.value.submissions).filter(([, s]) => !s.counted).map(([key]) => key.split("|") as [DailyGame, string]),
  /** Each day this game was finished, and whether it was solved. */
  days(game: DailyGame): Record<string, boolean> {
    const days: Record<string, boolean> = {};
    for (const [key, r] of Object.entries(saved.value.results)) {
      const [g, day] = key.split("|");
      if (g === game) days[day] = r.solved;
    }
    return days;
  },
};
