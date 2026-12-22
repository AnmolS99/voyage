import { S } from "./strings.ts";
import { betterThan, bucketFor, solveRate } from "./stats.ts";
import type { Outcome } from "./games.ts";
import type { dailySummary } from "./home.ts";

export function winFeedback(outcome: Outcome, fresh: boolean, visible: boolean, reducedMotion: boolean) {
  const won = fresh && visible && outcome.solved;
  return { vibrate: won, celebrate: won && !reducedMotion };
}

type Summary = ReturnType<typeof dailySummary>;

export function followUp({ entries, played, next, href }: Summary) {
  return {
    progress: played === entries.length ? "All three games finished" : `${played} of ${entries.length} played`,
    label: next ? `${next.started ? "Resume" : "Play"} ${S.name(next.game)}` : "View today’s results",
    href,
  };
}

export type Stats = { players: number; solved: number; histogram: number[] };

export function comparison(stats: Stats | null, floors: number[], outcome: Outcome, counted: boolean) {
  if (!stats || !Number.isInteger(stats.players) || stats.players <= 0 ||
      !Number.isInteger(stats.solved) || stats.solved < 0 || stats.solved > stats.players ||
      !Array.isArray(stats.histogram) || stats.histogram.length !== floors.length + 1 ||
      !stats.histogram.every((n) => Number.isInteger(n) && n >= 0)) return null;
  const bucket = bucketFor(outcome, floors);
  // The shared percentile calculation expects the player in their own bucket.
  const withPlayer = counted ? stats.histogram : stats.histogram.map((n, i) => n + Number(i === bucket));
  return { bucket, percent: betterThan(withPlayer, bucket), rate: solveRate(stats.players, stats.solved) };
}
