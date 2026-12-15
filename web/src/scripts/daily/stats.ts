// Streaks and the result screen's world stats, as the apps work them out
// (DailyStreak.swift, DailyStats.swift), pinned by shared/fixtures/daily/
// streaks.json and percentile.json.
import type { Outcome } from "./games.ts";

const dayNumber = (day: string) => {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(day);
  return m ? Math.round(Date.UTC(+m[1], +m[2] - 1, +m[3]) / 86_400_000) : null;
};

/** `days` maps each day the game was finished to whether it was solved. Only solved days count. */
export function streakOf(days: Record<string, boolean>, today: string) {
  const t = dayNumber(today);
  if (t === null) return { current: 0, best: 0 };
  const numbers = new Set(Object.entries(days).filter(([, solved]) => solved).map(([d]) => dayNumber(d)).filter((n): n is number => n !== null && n <= t));
  let best = 0;
  for (const day of numbers) {
    if (numbers.has(day - 1)) continue;
    let length = 1;
    while (numbers.has(day + length)) length++;
    best = Math.max(best, length);
  }
  let end = days[today] === undefined ? t - 1 : t;
  let current = 0;
  while (numbers.has(end)) { current++; end--; }
  return { current, best };
}

export const FAILURE_LABEL = "✗";

/** The bucket a result falls in: the last whose floor a solved score reaches, or the failures' bucket after them. */
export function bucketFor(o: Outcome, floors: number[]) {
  if (!o.solved) return floors.length;
  return Math.max(floors.filter((f) => f <= o.score).length - 1, 0);
}

/** "1", "2", "3–4", …, "13+", then the failures'. */
export function bucketLabels(floors: number[]) {
  return [
    ...floors.map((floor, i) => {
      if (i + 1 >= floors.length) return `${floor}+`;
      const top = floors[i + 1] - 1;
      return top > floor ? `${floor}–${top}` : `${floor}`;
    }),
    FAILURE_LABEL,
  ];
}

/** The share of today's other players this result beat outright, rounded down; null for a failure or when nobody else played. The histogram may already count the player. */
export function betterThan(histogram: number[], bucket: number): number | null {
  if (bucket < 0 || bucket >= histogram.length - 1) return null;
  const others = histogram.reduce((a, b) => a + b, 0) - Math.min(histogram[bucket], 1);
  if (others <= 0) return null;
  const worse = histogram.slice(bucket + 1).reduce((a, b) => a + b, 0);
  return Math.floor((worse * 100) / others);
}

/** Solved players as a whole percentage, rounded half up. */
export function solveRate(players: number, solved: number): number | null {
  return players > 0 ? Math.floor((solved * 200 + players) / (2 * players)) : null;
}

/** The histogram grows in, then the player's bar turns the accent colour. */
export const HISTOGRAM_MOTION = { growMs: 700, staggerMs: 60, highlightMs: 300, highlightDelay: (bars: number) => 60 * Math.max(bars - 1, 0) + 700 };
