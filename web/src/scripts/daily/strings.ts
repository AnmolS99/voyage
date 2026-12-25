// What the daily games say, word for word as the apps (DailyStrings.swift),
// pinned by shared/fixtures/daily/strings.json.

import { SITE_URL } from "../../links.js";

export type DailyGame = "shortest_route" | "trivia" | "hot_or_cold";
export const GAMES: DailyGame[] = ["shortest_route", "trivia", "hot_or_cold"];

const plural = (n: number, one: string, other: string) => (n === 1 ? one : other).replace("{n}", String(n));
const num = (n: number) => n.toLocaleString("en");

export const flag = (code: string) => (/^[A-Z]{2}$/.test(code) ? String.fromCodePoint(...[...code].map((c) => 0x1f1a5 + c.charCodeAt(0))) : "");

export const slug = (game: DailyGame) => game.replaceAll("_", "-");
export const dailyLink = (game: DailyGame) => `/daily/${slug(game)}`;

// What people search for: they don't know the games by name.
const pitch: Record<DailyGame, string> = {
  shortest_route: "connect two countries by their borders",
  trivia: "geography question of the day",
  hot_or_cold: "guess the country on a globe",
};
export const dailyTitle = (game: DailyGame | null) => game ? `${S.name(game)}: ${pitch[game]} · voyage` : "Daily geography games: 3 free puzzles · voyage";
export const dailyHeading = (game: DailyGame) => ({
  shortest_route: "Shortest Route: connect two countries",
  trivia: "Geography question of the day",
  hot_or_cold: "Hot or Cold: guess the country",
})[game];

/** The game a /daily address names, or null for the overview. */
export const gameAt = (path: string): DailyGame | null => GAMES.find((game) => path === dailyLink(game)) ?? null;

export const S = {
  name: (game: DailyGame) => ({ shortest_route: "Shortest Route", trivia: "Trivia", hot_or_cold: "Hot or Cold" })[game],
  notStarted: "Play today's puzzle",
  inProgress: "In progress",
  unavailable: "No puzzle today",
  share: "Share",
  readMore: "Read more",
  outOfGuesses: "Out of guesses",
  countdown(secondsLeft: number) {
    const minutes = Math.ceil(secondsLeft / 60);
    return minutes >= 60 ? `New puzzles in ${Math.floor(minutes / 60)}h ${minutes % 60}m` : `New puzzles in ${minutes}m`;
  },
  streak: (days: number) => plural(days, "🔥 {n} day", "🔥 {n} days"),
  betterThan: (percent: number) => `You did better than ${percent}% of players today.`,
  players: (players: number, solvedPercent: number) => `🌍 ${num(players)} played · ${solvedPercent}% solved`,
  shareText: (game: DailyGame, day: string, summary: string) => `${S.name(game)} · ${day}\n${summary}\n${SITE_URL}${dailyLink(game)}`,
  guessesLeft: (n: number) => plural(n, "{n} guess left", "{n} guesses left"),
  alreadyGuessed: (country: string) => `You've already guessed ${country}`,
  unknownCountry: (name: string) => `No country called ${name}`,
  itWas: (answer: string) => `It was ${answer}`,
  revealAnswer: "Reveal answer",
  revealTitle: "Reveal the answer?",
  revealMessage: "This ends the game, and it counts as not solved.",
  keepPlaying: "Keep playing",
  gaveUp: "Gave up",
  gaveUpAfter: (n: number) => (n === 0 ? "Gave up" : plural(n, "Gave up after {n} guess", "Gave up after {n} guesses")),

  route: {
    placeholder: "Name a country on the way",
    perfect: "Perfect",
    nextCountry: "Next country",
    allOutlines: "All borders",
    initials: "Initials",
    prompt: (start: string, end: string) => `${start} to ${end}`,
    flagPrompt: (start: string, end: string) => `${start} → ${end}`,
    over: (n: number) => `+${n}`,
    startOrEnd: (country: string) => `${country} is already on the map`,
    hintsUsed: (n: number) => plural(n, "{n} hint used", "{n} hints used"),
    resultPerfect: "Perfect! No extra guesses or hints used",
    someHintsUsed: "hints used",
    extraGuesses: (n: number) => plural(n, "{n} extra guess", "{n} extra guesses"),
    noExtraGuesses: (hints: string) => `No extra guesses, but ${hints}`,
    extraGuessesAndHints: (guesses: string, hints: string) => `${guesses} and ${hints}`,
  },

  hot: {
    prompt: "Find today's country",
    start: "Tap a country, then tap it again to guess.",
    confirm: "Tap again to confirm your guess",
    neighbour: "Neighbour",
    km: (km: number) => `${num(km)} km`,
    found: (n: number) => plural(n, "Found it in {n} guess", "Found it in {n} guesses"),
  },

  trivia: {
    countryPlaceholder: "Name a country",
    capitalPlaceholder: "Name a capital",
    showHint: "Show hint",
    hintLocked: "Hint after 2 wrong guesses",
    hintUsed: "Hint used",
    unknownCapital: (name: string) => `No capital called ${name}`,
    solved: (n: number) => plural(n, "Solved in {n} guess", "Solved in {n} guesses"),
  },
};
