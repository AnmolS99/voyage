import { dailyLink, dailyTitle, S, type DailyGame } from "../scripts/daily/strings.ts";
import { SITE_URL } from "../links.js";

const games = {
  shortest_route: {
    scene: "NZ",
    alt: "A stone bridge and cottages among rolling green hills",
    description: "Can you connect two countries in the fewest border crossings? Trace today’s route on the globe for free.",
  },
  trivia: {
    scene: "JP",
    alt: "A red pagoda above cherry blossoms and a distant snowy peak",
    description: "One new geography question every day. Name the country or capital and see how your guesses compare.",
  },
  hot_or_cold: {
    scene: "IS",
    alt: "A waterfall cascading from a cliff at sunset",
    description: "Find today’s mystery country on the globe. Each guess tells you if you’re getting warmer or colder.",
  },
} satisfies Record<DailyGame, object>;

export function dailyPreview(game: DailyGame) {
  const name = S.name(game);
  const { alt, ...details } = games[game];
  return {
    ...details,
    title: dailyTitle(game),
    alt: `${name} — ${alt}`,
    url: SITE_URL + dailyLink(game),
    image: `${SITE_URL}/preview/${game}.jpg`,
  };
}
