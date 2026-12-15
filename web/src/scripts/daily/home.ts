import { GAMES, S, type DailyGame } from "./strings.ts";
import { HotOrCold, ShortestRoute, Trivia } from "./games.ts";
import { streakOf } from "./stats.ts";
import type { store } from "./store.ts";

export function selectedGame(search: string): DailyGame | null {
  const requested = new URLSearchParams(search).get("game");
  if (requested === null) return null;
  return GAMES.find((game) => game === requested) ?? "shortest_route";
}

export const dailyLink = (game: DailyGame) => `/daily?game=${game}`;

export const invitations = {
  shortest_route: "Cross the fewest borders",
  trivia: "Name a country or capital",
  hot_or_cold: "Find the mystery country",
};

const scores = {
  shortest_route: ShortestRoute.scoreText,
  trivia: Trivia.scoreText,
  hot_or_cold: HotOrCold.scoreText,
};

export function dailySummary(day: string, history: Pick<typeof store, "result" | "progress" | "days">) {
  const entries = GAMES.map((game) => {
    const result = history.result(game, day);
    const started = !result && !!history.progress(game, day);
    const { current } = streakOf(history.days(game), day);
    const detail = result ? scores[game](result) : started ? S.inProgress : invitations[game];
    return { game, started, finished: !!result, detail, streak: current };
  });
  const played = entries.filter((entry) => entry.finished).length;
  const next = entries.find((entry) => entry.started) ?? entries.find((entry) => !entry.finished);
  const action = !next ? "View Today’s Results" : next.started ? "Resume Game" : played ? "Play Next Game" : "Play Today’s Games";
  return { entries, played, action, href: next ? dailyLink(next.game) : "/daily" };
}
