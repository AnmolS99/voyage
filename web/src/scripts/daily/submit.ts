import type { Stats } from "./results.ts";
import { store } from "./store.ts";
import type { DailyGame } from "./strings.ts";

const sent = new Map<string, Promise<Stats | null>>();

async function send(game: DailyGame, day: string, graphVersion: string): Promise<Stats | null> {
  const finished = store.result(game, day);
  const submission = store.submission(game, day);
  if (!finished || !submission || submission.counted) return null;
  const { guesses, hintsUsed } = finished;
  const res = await fetch("/api/daily/results", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ id: submission.id, day, game, guesses, hintsUsed, graphVersion }),
    keepalive: true,
  });
  if (!res.ok) {
    if (res.status === 400) store.settle(game, day, false);
    return null;
  }
  const stats = await res.json();
  store.settle(game, day, true);
  return stats;
}

/** Adds a finished game to the world stats once, and resolves to them. Null when they couldn't be had: a failed send is tried again on the next visit. */
export function submitResult(game: DailyGame, day: string, graphVersion: string): Promise<Stats | null> {
  const key = `${game}|${day}`;
  const known = sent.get(key);
  if (known) return known;
  const attempt = send(game, day, graphVersion).catch(() => null);
  sent.set(key, attempt);
  attempt.then((stats) => { if (!stats) sent.delete(key); });
  return attempt;
}
