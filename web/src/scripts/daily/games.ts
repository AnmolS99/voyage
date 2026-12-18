// The three daily games' rules, ported from the apps (ShortestRouteGame.swift,
// HotOrColdGame.swift, TriviaGame.swift and their Android twins) and pinned by
// the same vectors in shared/fixtures/daily/. The server scores the same moves
// the same way, so a rule change here is a change on every platform.
import type { Graph } from "./graph.ts";
import { S } from "./strings.ts";

/** How a finished game went, as submit_result scores it: lower is better. */
export type Outcome = { score: number; solved: boolean };

// MARK: - Shortest Route

export type RoutePuzzle = { start: string; end: string; shortest: number };
export type RouteEntry =
  | { kind: "guessed"; detour: number }
  | { kind: "solved" }
  | { kind: "outOfGuesses" }
  | { kind: "rejected"; why: "unknown" | "alreadyGuessed" | "startOrEnd" | "gameOver" };
export type RouteResultLine =
  | { kind: "perfect" }
  | { kind: "outOfGuesses" }
  | { kind: "gaveUp" }
  | { kind: "extra"; extraGuesses: number; hints: number | null };

/** The raw values are the bits of hintsUsed, as the server takes it. */
export const HINT = { nextCountry: 1, allOutlines: 2, initials: 4 } as const;
const HINT_BITS = [HINT.nextCountry, HINT.allOutlines, HINT.initials];

export class ShortestRoute {
  /** Guesses allowed beyond the shortest route; the server's `spare`. */
  static spareGuesses = 5;
  static maxDetour = 3;
  static shareMarks = ["🟩", "🟨", "🟧", "🟥"];
  static hintMark = "💡";
  /** The bit of hintsUsed that tells the server the player gave up. */
  static revealedAnswerBit = 8;
  static perfect = 0;

  puzzle: RoutePuzzle;
  graph: Graph;
  guesses: string[] = [];
  hintsUsed: number;
  /** The country the next-country hint showed, kept so a resumed game shows the same one. */
  revealed: string | null;
  outcome: Outcome | null = null;

  constructor(puzzle: RoutePuzzle, graph: Graph, guesses: string[] = [], hintsUsed = 0, revealed: string | null = null) {
    this.puzzle = puzzle;
    this.graph = graph;
    this.hintsUsed = hintsUsed;
    this.revealed = revealed;
    for (const g of guesses) this.guess(g);
  }

  get budget() { return this.puzzle.shortest + ShortestRoute.spareGuesses; }
  get guessesLeft() { return this.budget - this.guesses.length; }
  hasUsed(hint: number) { return (this.hintsUsed & hint) !== 0; }
  static hintCount(hintsUsed: number) { return HINT_BITS.filter((b) => hintsUsed & b).length; }

  guess(code: string): RouteEntry {
    const { start, end, shortest } = this.puzzle;
    if (this.outcome) return { kind: "rejected", why: "gameOver" };
    if (this.graph.borderCrossings(code, code) !== 0) return { kind: "rejected", why: "unknown" };
    if (code === start || code === end) return { kind: "rejected", why: "startOrEnd" };
    if (this.guesses.includes(code)) return { kind: "rejected", why: "alreadyGuessed" };
    this.guesses.push(code);
    if (this.connects()) {
      this.outcome = { score: ShortestRoute.score(Math.max(this.guesses.length - shortest, 0), this.hintsUsed), solved: true };
      return { kind: "solved" };
    }
    if (this.guesses.length >= this.budget) {
      this.outcome = { score: ShortestRoute.score(this.guesses.length - shortest, this.hintsUsed), solved: false };
      return { kind: "outOfGuesses" };
    }
    return { kind: "guessed", detour: this.detour(code) };
  }

  /** Marks `hint` used. The next-country hint also picks its country, or does nothing when every country of the route is found. */
  use(hint: number): boolean {
    if (this.outcome || this.hasUsed(hint)) return false;
    if (hint === HINT.nextCountry) {
      const next = this.nextCountry;
      if (!next) return false;
      this.revealed = next;
    }
    this.hintsUsed |= hint;
    return true;
  }

  get canGiveUp() { return !this.outcome; }

  giveUp(): Outcome | null {
    if (!this.canGiveUp) return null;
    this.hintsUsed |= ShortestRoute.revealedAnswerBit;
    this.outcome = { score: ShortestRoute.score(Math.max(this.guesses.length - this.puzzle.shortest, 0), this.hintsUsed), solved: false };
    return this.outcome;
  }

  private extraCountries(code: string): number | null {
    const { start, end } = this.puzzle;
    const total = this.graph.borderCrossings(start, end);
    const fromStart = this.graph.borderCrossings(start, code);
    const toEnd = this.graph.borderCrossings(code, end);
    if (total === null || fromStart === null || toEnd === null) return null;
    return fromStart + toEnd - total;
  }

  /** Whether `code` is on some shortest route from start to end (both ends included). */
  isOnRoute(code: string) { return this.extraCountries(code) === 0; }

  /** How many more countries the shortest route through `code` needs, capped at maxDetour (also for no route). */
  detour(code: string) { return Math.min(this.extraCountries(code) ?? ShortestRoute.maxDetour, ShortestRoute.maxDetour); }

  /** The countries in between on the shortest route through the most guessed countries; a tie takes the earliest by ISO code. */
  get route(): string[] {
    const { start, end } = this.puzzle;
    const found = new Set(this.guesses);
    const best = new Map<string, [number, string[]]>();
    const bestFrom = (code: string): [number, string[]] => {
      if (code === end) return [0, []];
      const known = best.get(code);
      if (known) return known;
      const step = (this.graph.borderCrossings(start, code) ?? 0) + 1;
      let top: [number, string[]] | null = null;
      for (const next of this.graph.neighbors(code)) {
        if (!this.isOnRoute(next) || this.graph.borderCrossings(start, next) !== step) continue;
        const rest = bestFrom(next);
        const count = rest[0] + (found.has(next) ? 1 : 0);
        if (count > (top?.[0] ?? -1)) top = [count, [next, ...rest[1]]];
      }
      const result = top ?? [0, []];
      best.set(code, result);
      return result;
    };
    return bestFrom(start)[1].slice(0, -1);
  }

  get revealRoute(): string[] {
    return [this.puzzle.start, ...(this.foundRoute ?? this.route), this.puzzle.end];
  }

  /** The countries in between on the shortest chain the guesses make from start to end; null until they connect. */
  get foundRoute(): string[] | null {
    return ShortestRoute.chain(this.puzzle, this.guesses, this.graph.neighbors);
  }

  static chain({ start, end }: Pick<RoutePuzzle, "start" | "end">, guesses: string[], neighbors: Graph["neighbors"]) {
    const allowed = new Set([...guesses, start, end]);
    const distance = new Map([[end, 0]]);
    let frontier = [end];
    while (frontier.length) {
      const next: string[] = [];
      for (const code of frontier) {
        for (const n of neighbors(code)) {
          if (allowed.has(n) && !distance.has(n)) { distance.set(n, distance.get(code)! + 1); next.push(n); }
        }
      }
      frontier = next;
    }
    let steps = distance.get(start);
    if (steps === undefined) return null;
    let code = start;
    const path: string[] = [];
    while (steps > 1) {
      steps -= 1;
      const closer = neighbors(code).filter((n) => distance.get(n) === steps).sort()[0];
      if (!closer) return null;
      code = closer;
      path.push(code);
    }
    return path;
  }

  get nextCountry(): string | null { return this.route.find((c) => !this.guesses.includes(c)) ?? null; }

  /** The hint's country while it is still to be guessed, which the globe marks. */
  get hinted(): string | null { return this.revealed && !this.guesses.includes(this.revealed) ? this.revealed : null; }

  private connects() {
    const { start, end } = this.puzzle;
    const allowed = new Set([...this.guesses, start, end]);
    const reached = new Set([start]);
    const frontier = [start];
    while (frontier.length) {
      const code = frontier.pop()!;
      for (const n of this.graph.neighbors(code)) if (allowed.has(n) && !reached.has(n)) { reached.add(n); frontier.push(n); }
    }
    return reached.has(end);
  }

  /** The first letters of the words in `name` that start with a capital: "DRC". */
  static initials(name: string) {
    return name.split(/[ -]/).filter(Boolean).map((w) => [...w][0]).filter((ch) => ch !== ch.toLowerCase() && ch === ch.toUpperCase()).join("");
  }

  static score(extraGuesses: number, hintsUsed: number) {
    return extraGuesses === 0 && hintsUsed === 0 ? ShortestRoute.perfect : extraGuesses + 1;
  }
  static gaveUp(o: Outcome) { return !o.solved && o.score - 1 < ShortestRoute.spareGuesses; }

  /** `hints` is how many were used, null when unknown. */
  static resultLine(o: Outcome, hints: number | null): RouteResultLine {
    if (!o.solved) return { kind: ShortestRoute.gaveUp(o) ? "gaveUp" : "outOfGuesses" };
    if (o.score === ShortestRoute.perfect) return { kind: "perfect" };
    return { kind: "extra", extraGuesses: o.score - 1, hints: hints && hints > 0 ? hints : null };
  }
  static resultText(line: RouteResultLine) {
    switch (line.kind) {
      case "perfect": return S.route.resultPerfect;
      case "outOfGuesses": return S.outOfGuesses;
      case "gaveUp": return S.gaveUp;
      case "extra":
        if (line.extraGuesses === 0) return S.route.noExtraGuesses(line.hints === null ? S.route.someHintsUsed : S.route.hintsUsed(line.hints));
        return line.hints === null ? S.route.extraGuesses(line.extraGuesses) : S.route.extraGuessesAndHints(S.route.extraGuesses(line.extraGuesses), S.route.hintsUsed(line.hints));
    }
  }
  static scoreText(o: Outcome) {
    if (!o.solved) return ShortestRoute.gaveUp(o) ? S.gaveUp : S.outOfGuesses;
    return o.score === ShortestRoute.perfect ? S.route.perfect : S.route.over(o.score - 1);
  }
  static shareSummary(o: Outcome, puzzle: RoutePuzzle, guesses: string[], hintsUsed: number, graph: Graph) {
    const game = new ShortestRoute(puzzle, graph);
    const marks = guesses.map((g) => ShortestRoute.shareMarks[game.detour(g)]).join("");
    const hints = ShortestRoute.hintMark.repeat(ShortestRoute.hintCount(hintsUsed));
    const line = [marks, hints].filter(Boolean).join(" ");
    return line ? `${ShortestRoute.scoreText(o)}\n${line}` : ShortestRoute.scoreText(o);
  }
}

// MARK: - Hot or Cold

export type HeatGuess = { code: string; km: number; step: number };
export type Tap = { kind: "marked" } | { kind: "guessed"; guess: HeatGuess } | { kind: "solved"; guess: HeatGuess } | { kind: "ignored" };

export class HotOrCold {
  /** The upper bounds of heat steps 1 to 5. Step 0 is a neighbour (0 km), step 6 the rest. */
  static heatCeilingsKm = [500, 1000, 2000, 4000, 8000];
  static shareMarks = ["🔥", "🟥", "🟧", "🟨", "🟩", "🟦", "⬜"];
  static shareAnswerMark = "✅";
  static shareLimit = 20;
  static listLimit = 3;

  answer: string;
  guesses: HeatGuess[] = [];
  pending: string | null = null;
  outcome: Outcome | null = null;
  private distanceKm: (a: string, b: string) => number | null;

  constructor(answer: string, distanceKm: (a: string, b: string) => number | null, guesses: string[] = []) {
    this.answer = answer;
    this.distanceKm = distanceKm;
    for (const g of guesses) this.guess(g);
  }

  get codes() { return this.guesses.map((g) => g.code); }

  /** The closest guesses first (the newer of a tie first), at most listLimit, always keeping the newest in view. */
  get listed(): HeatGuess[] {
    const closest = this.guesses.map((g, i) => ({ g, i })).sort((a, b) => a.g.km - b.g.km || b.i - a.i).map((x) => x.g);
    const shown = closest.slice(0, HotOrCold.listLimit);
    const newest = this.guesses[this.guesses.length - 1];
    if (!newest || shown.includes(newest)) return shown;
    return [...shown.slice(0, HotOrCold.listLimit - 1), newest];
  }

  static step(km: number) {
    if (km <= 0) return 0;
    const i = HotOrCold.heatCeilingsKm.findIndex((c) => km < c);
    return (i < 0 ? HotOrCold.heatCeilingsKm.length : i) + 1;
  }

  tap(code: string): Tap {
    if (this.outcome || this.codes.includes(code)) return { kind: "ignored" };
    if (code !== this.pending) { this.pending = code; return { kind: "marked" }; }
    this.pending = null;
    const guess = this.guess(code);
    return this.outcome ? { kind: "solved", guess } : { kind: "guessed", guess };
  }

  get canGiveUp() { return !this.outcome; }

  giveUp(): Outcome | null {
    if (!this.canGiveUp) return null;
    this.pending = null;
    this.outcome = { score: this.guesses.length, solved: false };
    return this.outcome;
  }

  private guess(code: string): HeatGuess {
    const km = this.distanceKm(code, this.answer) ?? Number.MAX_SAFE_INTEGER;
    const guess = { code, km, step: HotOrCold.step(km) };
    this.guesses.push(guess);
    if (code === this.answer) this.outcome = { score: this.guesses.length, solved: true };
    return guess;
  }

  static scoreText(o: Outcome) { return o.solved ? S.hot.found(o.score) : S.gaveUpAfter(o.score); }
  static shareSummary(o: Outcome, answer: string, guesses: string[], distanceKm: (a: string, b: string) => number | null) {
    const score = HotOrCold.scoreText(o);
    if (!guesses.length) return score;
    const marks = guesses.map((g) => (g === answer ? HotOrCold.shareAnswerMark : HotOrCold.shareMarks[HotOrCold.step(distanceKm(g, answer) ?? Number.MAX_SAFE_INTEGER)]));
    const overflow = marks.length > HotOrCold.shareLimit ? ` +${marks.length - HotOrCold.shareLimit}` : "";
    return `${score}\n${marks.slice(0, HotOrCold.shareLimit).join("")}${overflow}`;
  }
}

// MARK: - Trivia

export type TriviaPuzzle = {
  question: string;
  answerType: "country" | "capital";
  /** An ISO code, or a capital's name exactly as in the dataset. */
  answer: string;
  /** The ISO code of the country the answer is, or is the capital of. */
  country: string;
  hint: string;
  source: string | null;
};
export type TriviaEntry = "wrong" | "solved" | "outOfGuesses" | "alreadyGuessed" | "gameOver";

export function triviaPuzzle(payload: Record<string, unknown>): TriviaPuzzle | null {
  const { question, answer_type, answer, hint, country, source } = payload as Record<string, string | undefined>;
  if (typeof question !== "string" || typeof answer !== "string" || typeof hint !== "string") return null;
  if (answer_type !== "country" && answer_type !== "capital") return null;
  const of = answer_type === "country" ? answer : country;
  if (typeof of !== "string") return null;
  return { question, answerType: answer_type, answer, country: of, hint, source: typeof source === "string" && source.startsWith("https://") ? source : null };
}

export class Trivia {
  static maxGuesses = 5;
  static hintAfterWrongGuesses = 2;
  static rightMark = "🟩";
  static wrongMark = "🟥";
  static hintMark = "💡";

  puzzle: Pick<TriviaPuzzle, "answer">;
  /** ISO codes for a country question, capital names for a capital one. */
  guesses: string[] = [];
  hintsUsed = 0;
  outcome: Outcome | null = null;

  constructor(puzzle: Pick<TriviaPuzzle, "answer">, guesses: string[] = [], hintsUsed = 0) {
    this.puzzle = puzzle;
    for (const g of guesses) this.guess(g);
    this.hintsUsed = hintsUsed;
  }

  get wrongGuesses() { return this.guesses.filter((g) => g !== this.puzzle.answer).length; }
  get hintShown() { return this.hintsUsed > 0; }
  get canUseHint() { return !this.outcome && !this.hintShown && this.wrongGuesses >= Trivia.hintAfterWrongGuesses; }

  guess(answer: string): TriviaEntry {
    if (this.outcome) return "gameOver";
    if (this.guesses.includes(answer)) return "alreadyGuessed";
    this.guesses.push(answer);
    if (answer === this.puzzle.answer) { this.outcome = { score: this.guesses.length, solved: true }; return "solved"; }
    if (this.guesses.length === Trivia.maxGuesses) { this.outcome = { score: this.guesses.length, solved: false }; return "outOfGuesses"; }
    return "wrong";
  }

  useHint() {
    if (!this.canUseHint) return false;
    this.hintsUsed = 1;
    return true;
  }

  get canGiveUp() { return !this.outcome; }

  giveUp(): Outcome | null {
    if (!this.canGiveUp) return null;
    this.outcome = { score: this.guesses.length, solved: false };
    return this.outcome;
  }

  static gaveUp(o: Outcome) { return !o.solved && o.score < Trivia.maxGuesses; }
  static scoreText(o: Outcome) {
    if (!o.solved) return Trivia.gaveUp(o) ? S.gaveUpAfter(o.score) : S.outOfGuesses;
    return S.trivia.solved(o.score);
  }
  static shareSummary(o: Outcome, answer: string, guesses: string[], hintsUsed: number) {
    const marks = guesses.map((g) => (g === answer ? Trivia.rightMark : Trivia.wrongMark)).join("");
    const line = [marks, hintsUsed > 0 ? Trivia.hintMark : ""].filter(Boolean).join(" ");
    return line ? `${Trivia.scoreText(o)}\n${line}` : Trivia.scoreText(o);
  }
}
