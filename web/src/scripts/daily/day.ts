// A puzzle day is the visitor's local date, yyyy-MM-dd, as in the apps (DailyDate.swift).

export function localDay(date = new Date()) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
}

/** Seconds from `date` to the next local midnight, when new puzzles arrive. */
export function secondsUntilMidnight(date = new Date()) {
  const next = new Date(date.getFullYear(), date.getMonth(), date.getDate() + 1);
  return Math.max((next.getTime() - date.getTime()) / 1000, 0);
}
