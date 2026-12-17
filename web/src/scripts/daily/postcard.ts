import { SITE_URL } from "../../links.js";
import type { dailySummary } from "./home.ts";
import { GAMES, S } from "./strings.ts";
import type { Destination } from "../journey.ts";

type Summary = ReturnType<typeof dailySummary>;

// The three dated results are the award record. Never pass puzzle data to the renderer.
export function earnedPostcard(day: string, { entries }: Summary) {
  if (entries.length !== GAMES.length || !entries.every(entry => entry.finished)) return null;
  const rows = entries.map(({ game, detail, streak }) => ({
    name: S.name(game), score: detail, streak: streak ? `${streak}-day streak` : "No streak",
  }));
  const date = new Date(day + "T12:00:00").toLocaleDateString("en-GB", {
    day: "numeric", month: "long", year: "numeric",
  });
  return { day, date, rows };
}

export type Postcard = NonNullable<ReturnType<typeof earnedPostcard>>;
export const playURL = SITE_URL + "/daily";

export function postcardText(card: Postcard, destination?: Destination) {
  return [
    `Voyage Daily · ${card.date}`,
    ...(destination ? [`${destination.place}, ${destination.name}`] : []),
    ...card.rows.map(row => `${row.name} · ${row.score} · ${row.streak}`),
    playURL,
  ].join("\n");
}

export function cover(width: number, height: number, targetWidth: number, targetHeight: number) {
  const scale = Math.max(targetWidth / width, targetHeight / height);
  const w = targetWidth / scale, h = targetHeight / scale;
  return { x: (width - w) / 2, y: (height - h) / 2, w, h };
}

export function fitSize(size: number, width: number, measured: number) {
  return measured <= width ? size : Math.max(1, Math.floor(size * width / measured));
}
