// /daily: today's real daily puzzles, played by the apps' rules (games.ts),
// on the site's small globes. The puzzles come from /api/daily (src/worker.js),
// the country data from /daily-data.json, and results stay in this browser.
import { storeFor, APP_STORE_URL } from "../../links.js";
import { miniGlobe, type MiniGlobe } from "../mini-globe";
import { loadWorld, type World } from "../world";
import { CORRECT, HEAT, ROUTE, ROUTE_ENDS, ROUTE_MISSED, WRONG } from "./colors";
import { TAB } from "./tabs";
import { dailySummary, selectedGame } from "./home";
import { localDay, secondsUntilMidnight } from "./day";
import { HINT, HotOrCold, ShortestRoute, Trivia, triviaPuzzle, type Outcome, type RoutePuzzle, type TriviaPuzzle } from "./games";
import { makeGraph, type GameData, type Graph } from "./graph";
import { aliasLabel, SearchIndex } from "./search";
import { betterThan, bucketFor, bucketLabels, FAILURE_LABEL, HISTOGRAM_MOTION, solveRate } from "./stats";
import { store, type Finished, type Moves } from "./store";
import { GAMES, S, type DailyGame } from "./strings";

type Daily = { day: string; puzzles: Partial<Record<DailyGame, Record<string, unknown>>>; floors: Partial<Record<DailyGame, number[]>> };
type Stats = { players: number; solved: number; histogram: number[] };
type Ctx = { day: string; data: GameData; graph: Graph; world: World; floors: Daily["floors"]; byCode: Map<string, GameData["countries"][number]>; byName: Map<string, string> };

const $ = <T extends HTMLElement = HTMLElement>(id: string) => document.getElementById(id) as T;
const esc = (s: string) => s.replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
/** + and − on a globe, for a mouse without a pinch. */
function zoomButtons(globe: MiniGlobe, canvas: HTMLElement) {
  const box = document.createElement("div");
  box.className = "zoom";
  box.innerHTML = `<button type="button" aria-label="Zoom in">+</button><button type="button" aria-label="Zoom out">−</button>`;
  const [zin, zout] = box.querySelectorAll("button");
  zin.onclick = () => globe.zoomBy(1.5);
  zout.onclick = () => globe.zoomBy(1 / 1.5);
  canvas.parentElement!.append(box);
}
const reduceMotion = () => matchMedia("(prefers-reduced-motion: reduce)").matches;
const wait = (ms: number) => new Promise((r) => setTimeout(r, ms));
/** How long the last move shows before the result, as in the apps. */
const END_MS = { route: 2200, routeMiss: 3500, trivia: 1200, hot: 2700 };

const flag = (code: string) => (/^[A-Z]{2}$/.test(code) ? String.fromCodePoint(...[...code].map((c) => 0x1f1a5 + c.charCodeAt(0))) : "");

function flash(el: HTMLElement & { _t?: number }, text: string, color?: string) {
  el.textContent = text;
  el.toggleAttribute("data-marker", !!color);
  el.style.setProperty("--marker", color ?? "");
  el.classList.add("on");
  clearTimeout(el._t);
  el._t = window.setTimeout(() => el.classList.remove("on"), 2400);
}

export function startDaily() {
  const day = localDay();
  $("d-date").textContent = new Date().toLocaleDateString("en-GB", { weekday: "long", day: "numeric", month: "long" });
  phoneBanner();
  navigateGames();
  store.onChange = () => renderList(day);
  renderList(day);
  clock(day);

  Promise.all([
    fetch(`/api/daily?day=${day}`).then((r) => (r.ok ? r.json() : Promise.reject(r.status))) as Promise<Daily>,
    fetch("/daily-data.json").then((r) => r.json()) as Promise<GameData>,
    loadWorld(),
  ])
    .then(([daily, data, world]) => {
      $("d-msg").hidden = true;
      const ctx: Ctx = {
        day, data, world, floors: daily.floors,
        graph: makeGraph(data),
        byCode: new Map(data.countries.map((c) => [c.code, c])),
        byName: new Map(data.countries.map((c) => [c.name, c.code])),
      };
      const route = daily.puzzles.shortest_route, trivia = daily.puzzles.trivia, hot = daily.puzzles.hot_or_cold;
      const rp = route && typeof route.start === "string" && typeof route.end === "string" && typeof route.shortest === "number" ? (route as RoutePuzzle) : null;
      rp ? shortestRoute(ctx, rp) : unavailable("shortest_route");
      const tp = trivia ? triviaPuzzle(trivia) : null;
      tp ? triviaGame(ctx, tp) : unavailable("trivia");
      typeof hot?.answer === "string" ? hotOrCold(ctx, hot.answer) : unavailable("hot_or_cold");
      if (rp) $("play-shortest_route").querySelector("small")!.textContent = $("dr-title").textContent;
      if (tp) $("play-trivia").querySelector("small")!.textContent = tp.question;
      renderList(day);
    })
    .catch((e) => {
      console.error(e);
      for (const game of GAMES) missing.set(game, "Couldn’t load");
      renderList(day);
      const msg = $("d-msg");
      msg.hidden = false;
      msg.innerHTML = `Today's puzzles didn't load. <button type="button" class="linky">Try again</button>`;
      msg.querySelector("button")!.onclick = () => location.reload();
    });
}

// MARK: - Page

/** On a phone, a bar that offers its store: the game stays playable here. */
function phoneBanner() {
  const store = storeFor(navigator.userAgent);
  if (!store) return;
  $("d-getbar-os").textContent = store === APP_STORE_URL ? "iPhone" : "Android";
  ($("d-getbar-link") as HTMLAnchorElement).href = store;
  $("d-getbar").hidden = false;
}

const redraws: (() => void)[] = [];

function navigateGames() {
  function show(focus = true) {
    if (!$("d-new").hidden) return;
    const active = selectedGame(location.search);
    $("d-hub").hidden = !!active;
    $("d-header").hidden = !active;
    $("d-title").textContent = active ? S.name(active) : "";
    for (const game of GAMES) $(`ds-${TAB[game]}`).hidden = active !== game;
    redraws.forEach((redraw) => redraw());
    if (focus) {
      (active ? $("d-title") : $("d-hub").querySelector("h1")!).focus({ preventScroll: true });
      window.scrollTo({ top: 0, behavior: "instant" });
    }
  }
  for (const link of document.querySelectorAll<HTMLAnchorElement>("#d-hub a, #d-back")) {
    link.onclick = (event) => {
      if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
      event.preventDefault();
      if (link.id === "d-back" && history.state?.fromHub) return history.back();
      if (link.id === "d-back") history.replaceState(null, "", link.href);
      else history.pushState({ fromHub: true }, "", link.href);
      show();
    };
  }
  addEventListener("popstate", () => show());
  show(false);
}

function clock(day: string) {
  let timer: number;
  const tick = () => {
    clearTimeout(timer);
    const now = new Date();
    if (localDay(now) !== day) {
      $("d-clock").textContent = "It’s a new day.";
      $("d-new").hidden = false;
      $("d-hub").hidden = $("d-header").hidden = true;
      $("daily").querySelector<HTMLElement>(".console")!.hidden = true;
      return;
    }
    const seconds = secondsUntilMidnight(now);
    $("d-clock").textContent = S.countdown(seconds);
    timer = window.setTimeout(tick, Math.min(60, seconds) * 1000 + 50);
  };
  $("d-new").onclick = () => location.reload();
  addEventListener("pageshow", tick);
  document.addEventListener("visibilitychange", tick);
  tick();
}

const missing = new Map<DailyGame, string>();

function renderList(day: string) {
  const { entries, played } = dailySummary(day, store);
  $("d-count").textContent = `${played}/${entries.length} played`;
  $("d-storage").hidden = store.persistent;
  for (const { game, started, finished, detail, streak } of entries) {
    const link = $(`play-${game}`);
    const reason = missing.get(game);
    link.toggleAttribute("data-finished", finished);
    link.querySelector(".streak")!.textContent = streak ? S.streak(streak) : "";
    link.querySelector(".game-status")!.textContent = finished ? detail : reason ?? (started ? "Resume" : "Play");
    if (reason) {
      link.removeAttribute("href");
      link.setAttribute("aria-disabled", "true");
      link.onclick = null;
    }
  }
}

function unavailable(game: DailyGame) {
  missing.set(game, S.unavailable);
  const stage = $(`ds-${TAB[game]}`);
  stage.innerHTML = `<p class="what">${S.unavailable}. Try another game or come back tomorrow.</p>`;
}

/** "Reveal answer", then a confirm in place, as the apps' alert. */
function revealButton(button: HTMLButtonElement, box: HTMLElement, onReveal: () => void) {
  button.onclick = () => {
    box.hidden = false;
    box.innerHTML = `<p><b>${S.revealTitle}</b> ${S.revealMessage}</p><div class="hints"><button type="button" class="danger">${S.revealAnswer}</button><button type="button">${S.keepPlaying}</button></div>`;
    const [yes, no] = box.querySelectorAll("button");
    yes.onclick = () => { box.hidden = true; onReveal(); };
    no.onclick = () => { box.hidden = true; button.focus(); };
    (no as HTMLButtonElement).focus();
  };
}

/** A guess field with the apps' ranked suggestions; Enter submits the top one. */
function suggest(input: HTMLInputElement, list: HTMLElement, index: SearchIndex, used: () => Set<string>, onSubmit: (typed: string, raw: string) => void) {
  let rows: { item: string }[] = [], active = 0;
  const close = () => { list.hidden = true; input.setAttribute("aria-expanded", "false"); input.removeAttribute("aria-activedescendant"); };
  const paint = () => {
    rows = index.suggestions(input.value).slice(0, 5);
    if (!rows.length) return close();
    active = Math.min(active, rows.length - 1);
    const u = used();
    list.innerHTML = (rows as ReturnType<SearchIndex["search"]>).map((m, i) =>
      `<li role="option" id="${list.id}-${i}" aria-selected="${i === active}" class="${u.has(m.item) ? "used" : ""}">${esc(m.item)}${m.alias ? `<small>${esc(aliasLabel(m.alias))}</small>` : ""}</li>`).join("");
    list.hidden = false;
    input.setAttribute("aria-expanded", "true");
    input.setAttribute("aria-activedescendant", `${list.id}-${active}`);
  };
  const submit = (item?: string) => {
    const raw = input.value;
    const typed = item ?? (rows[active]?.item || index.guessToSubmit(raw));
    if (!raw.trim() && !item) return;
    input.value = "";
    active = 0;
    close();
    onSubmit(typed, raw);
  };
  input.addEventListener("input", () => { active = 0; paint(); });
  input.addEventListener("focus", paint);
  input.addEventListener("blur", () => setTimeout(close, 120));
  input.addEventListener("keydown", (e) => {
    if (e.key === "ArrowDown" || e.key === "ArrowUp") {
      if (!rows.length) return;
      e.preventDefault();
      active = (active + (e.key === "ArrowDown" ? 1 : -1) + rows.length) % rows.length;
      paint();
    } else if (e.key === "Escape") close();
  });
  list.addEventListener("pointerdown", (e) => {
    const li = (e.target as HTMLElement).closest("li");
    if (!li) return;
    e.preventDefault();
    submit(rows[[...list.children].indexOf(li)]?.item);
  });
  input.form!.addEventListener("submit", (e) => { e.preventDefault(); submit(); });
}

/** The result, as the apps' result screen: answer, how it went, how the world did, a share, and the apps. */
async function result(ctx: Ctx, game: DailyGame, el: HTMLElement, r: Finished, parts: { headline?: string; answer: string; long?: boolean; readMore?: string | null; line: string; detail?: string | null; share: string; labels?: string[] }) {
  const text = S.shareText(game, ctx.day, parts.share);
  el.innerHTML = `
    ${parts.headline ? `<p class="headline">${esc(parts.headline)}</p>` : ""}
    <p class="answer${parts.long ? " long" : ""}">${esc(parts.answer)}</p>
    ${parts.readMore ? `<a class="more" href="${esc(parts.readMore)}" target="_blank" rel="noopener">${S.readMore}</a>` : ""}
    <p class="line ${r.solved ? "won" : "lost"}">${esc(parts.line)}${parts.detail ? `<span> · ${esc(parts.detail)}</span>` : ""}</p>
    <div class="world" aria-live="polite"></div>
    <div class="sharebox"><code>${esc(text)}</code><button type="button" class="pill">${S.share}</button></div>`;
  el.append(($("d-getapp") as HTMLTemplateElement).content.cloneNode(true));
  el.hidden = false;
  const btn = el.querySelector<HTMLButtonElement>(".sharebox button")!;
  btn.onclick = async () => {
    if (navigator.share && matchMedia("(pointer: coarse)").matches) {
      try { await navigator.share({ text }); return; } catch (e) { if ((e as Error).name === "AbortError") return; }
    }
    try { await navigator.clipboard.writeText(text); btn.textContent = "Copied"; } catch { btn.textContent = "Select and copy"; }
    setTimeout(() => (btn.textContent = S.share), 1800);
  };

  const floors = ctx.floors[game];
  if (!floors) return;
  let stats: Stats | null = null;
  try {
    const res = await fetch(`/api/daily/stats?day=${ctx.day}&game=${game}`);
    stats = res.ok ? await res.json() : null;
  } catch {}
  if (!stats || stats.histogram.length !== floors.length + 1) return;
  // The app's players are counted; this visitor isn't, so they join their own bar.
  const bucket = bucketFor(r, floors);
  const histogram = stats.histogram.map((n, i) => n + (i === bucket ? 1 : 0));
  const labels = parts.labels ?? bucketLabels(floors);
  const largest = Math.max(...histogram, 1);
  const percent = betterThan(histogram, bucket);
  const rate = solveRate(stats.players, stats.solved);
  const world = el.querySelector<HTMLElement>(".world")!;
  world.innerHTML = `
    <div class="bars">${histogram.map((n, i) => `<div class="row${i === bucket ? " mine" : ""}"><span>${esc(labels[i] ?? "")}</span><i><b style="--w:${Math.max((n / largest) * 100, 2)}%;--d:${i * HISTOGRAM_MOTION.staggerMs}ms"></b></i><em>${n.toLocaleString("en")}</em></div>`).join("")}</div>
    ${percent !== null ? `<p>${S.betterThan(percent)}</p>` : ""}
    ${rate !== null ? `<p class="muted">${S.players(stats.players, rate)}</p>` : ""}`;
  requestAnimationFrame(() => requestAnimationFrame(() => world.classList.add("grown")));
  setTimeout(() => world.classList.add("lit"), reduceMotion() ? 0 : HISTOGRAM_MOTION.highlightDelay(histogram.length));
}

/** Brings a result that just appeared under the globe into view. */
function reveal(el: HTMLElement) {
  if (!el.getClientRects().length) return;
  el.scrollIntoView({ behavior: reduceMotion() ? "auto" : "smooth", block: "nearest" });
}

// MARK: - Shortest Route

function shortestRoute(ctx: Ctx, puzzle: RoutePuzzle) {
  const G: DailyGame = "shortest_route";
  const name = (c: string) => ctx.byCode.get(c)?.name ?? c;
  const index = new SearchIndex(ctx.data.countries.map((c) => ({ name: c.name, aliases: c.aliases, code: c.code })));
  const finished = store.result(G, ctx.day);
  const moves: Moves = finished ?? store.progress(G, ctx.day) ?? { guesses: [], hintsUsed: 0, revealed: null };
  const game = new ShortestRoute(puzzle, ctx.graph, moves.guesses, moves.hintsUsed & ~ShortestRoute.revealedAnswerBit, moves.revealed);
  let outcome: Outcome | null = finished ? { score: finished.score, solved: finished.solved } : null;
  if (finished) game.hintsUsed = finished.hintsUsed;
  const scoreText = ShortestRoute.scoreText;

  $("dr-title").textContent = S.route.prompt(name(puzzle.start), name(puzzle.end));
  const missed = (id: string) => !!outcome && !outcome.solved && game.route.includes(id);
  const globe = miniGlobe($("dr-globe") as HTMLCanvasElement, ctx.world, {
    zoomable: true,
    fill: (id) => id === puzzle.start || id === puzzle.end || id === game.hinted ? ROUTE_ENDS : game.guesses.includes(id) ? ROUTE[game.detour(id)] : missed(id) ? ROUTE_MISSED : null,
    outline: (id) => id === puzzle.start || id === puzzle.end || game.guesses.includes(id) || id === game.hinted || missed(id),
    borders: () => game.hasUsed(HINT.allOutlines) || !!outcome,
  });
  redraws.push(() => globe.redraw());
  zoomButtons(globe, $("dr-globe"));
  // Frame both ends: closer for neighbours, the whole globe for a route across it.
  const a = ctx.world.byId.get(puzzle.start), b = ctx.world.byId.get(puzzle.end);
  if (a && b) {
    const span = Math.acos(Math.max(-1, Math.min(1, Math.sin(a._c[1] * Math.PI / 180) * Math.sin(b._c[1] * Math.PI / 180) + Math.cos(a._c[1] * Math.PI / 180) * Math.cos(b._c[1] * Math.PI / 180) * Math.cos((a._c[0] - b._c[0]) * Math.PI / 180))));
    // An orthographic globe at zoom z shows asin(1 / z) radians around its centre.
    // Just past 1 the globe's edge would be cut off, so a route across it shows the whole globe.
    const z = Math.min(2.6, 1 / Math.sin(Math.min(span / 2 + 0.3, Math.PI / 2)));
    globe.zoom(z < 1.4 ? 1 : z);
  }
  globe.jump(puzzle.start, puzzle.end);

  const paint = () => {
    $("dr-left").textContent = outcome ? "" : S.guessesLeft(game.guessesLeft);
    $("dr-list-guesses").innerHTML = game.guesses.map((c) => `<span class="gchip"><i style="background:${ROUTE[game.detour(c)]}"></i>${esc(name(c))}</span>`).join("");
    for (const bit of [1, 2, 4]) ($(`dr-h${bit}`) as HTMLButtonElement).disabled = !!outcome || game.hasUsed(bit);
    ($("dr-reveal") as HTMLButtonElement).disabled = !!outcome;
    $("dr-init").hidden = !game.hasUsed(HINT.initials);
    $("dr-init").textContent = game.route.map((c) => ShortestRoute.initials(name(c))).join(" · ");
    globe.redraw();
  };
  const save = () => store.save(G, ctx.day, { guesses: game.guesses, hintsUsed: game.hintsUsed, revealed: game.revealed });

  const showResult = () => {
    if (!outcome) return;
    $("dr-play").hidden = true;
    const route = [puzzle.start, ...(game.foundRoute ?? game.route), puzzle.end].map(name).join(" → ");
    const hints = game.guesses.length ? ShortestRoute.hintCount(game.hintsUsed) : null;
    result(ctx, G, $("dr-done"), { ...outcome, ...moves, guesses: game.guesses, hintsUsed: game.hintsUsed, revealed: game.revealed }, {
      answer: route, long: true,
      line: ShortestRoute.resultText(ShortestRoute.resultLine(outcome, hints)),
      share: ShortestRoute.shareSummary(outcome, puzzle, game.guesses, game.hintsUsed, ctx.graph),
      labels: ctx.floors[G] ? [...ctx.floors[G]!.map((f) => scoreText({ score: f, solved: true })), FAILURE_LABEL] : undefined,
    });
  };
  const end = async (o: Outcome) => {
    outcome = o;
    store.finish(G, ctx.day, { ...o, guesses: game.guesses, hintsUsed: game.hintsUsed, revealed: game.revealed });
    paint();
    if (!o.solved) globe.fly(puzzle.start, puzzle.end);
    flash($("dr-banner"), scoreText(o), o.solved ? ROUTE[0] : WRONG);
    await wait(reduceMotion() ? 600 : o.solved ? END_MS.route : END_MS.routeMiss);
    showResult();
    reveal($("dr-done"));
  };

  suggest($("dr-in") as HTMLInputElement, $("dr-list"), index, () => new Set(game.guesses.map(name)), (typed, raw) => {
    const code = ctx.byName.get(typed);
    if (!code) return flash($("dr-banner"), S.unknownCountry(raw.trim()), WRONG);
    const entry = game.guess(code);
    if (entry.kind === "rejected") {
      if (entry.why === "unknown") flash($("dr-banner"), S.unknownCountry(typed), WRONG);
      if (entry.why === "alreadyGuessed") flash($("dr-banner"), S.alreadyGuessed(typed), WRONG);
      if (entry.why === "startOrEnd") flash($("dr-banner"), S.route.startOrEnd(typed), WRONG);
      return;
    }
    globe.fly(code);
    if (game.outcome) return void end(game.outcome);
    save();
    paint();
  });
  for (const bit of [HINT.nextCountry, HINT.allOutlines, HINT.initials]) {
    $(`dr-h${bit}`).onclick = () => {
      if (!game.use(bit)) return;
      if (bit === HINT.nextCountry && game.revealed) globe.fly(game.revealed);
      save();
      paint();
    };
  }
  revealButton($("dr-reveal") as HTMLButtonElement, $("dr-confirm"), () => { const o = game.giveUp(); if (o) void end(o); });

  paint();
  if (outcome) showResult();
}

// MARK: - Trivia

function triviaGame(ctx: Ctx, puzzle: TriviaPuzzle) {
  const G: DailyGame = "trivia";
  const capital = puzzle.answerType === "capital";
  const capitals = new Set(ctx.data.countries.flatMap((c) => c.capitals));
  const index = capital ? new SearchIndex([...capitals].map((name) => ({ name }))) : new SearchIndex(ctx.data.countries.map((c) => ({ name: c.name, aliases: c.aliases, code: c.code })));
  const label = (g: string) => (capital ? g : ctx.byCode.get(g)?.name ?? g);
  const finished = store.result(G, ctx.day);
  const moves: Moves = finished ?? store.progress(G, ctx.day) ?? { guesses: [], hintsUsed: 0, revealed: null };
  const game = new Trivia(puzzle, moves.guesses, moves.hintsUsed);
  let outcome: Outcome | null = finished ? { score: finished.score, solved: finished.solved } : game.outcome;

  $("dq-question").textContent = puzzle.question;
  const input = $("dq-in") as HTMLInputElement;
  input.placeholder = capital ? S.trivia.capitalPlaceholder : S.trivia.countryPlaceholder;

  const paint = () => {
    $("dq-dots").innerHTML = Array.from({ length: Trivia.maxGuesses }, (_, i) =>
      `<i style="background:${i < game.guesses.length ? (game.guesses[i] === puzzle.answer ? CORRECT : WRONG) : ""}"></i>`).join("");
    $("dq-guesses").innerHTML = game.guesses.map((g) => {
      const right = g === puzzle.answer;
      return `<span class="gchip"><i style="background:${right ? CORRECT : WRONG}"></i>${esc(label(g))}</span>`;
    }).join("");
    const hint = $("dq-hint");
    if (game.hintShown) hint.innerHTML = `<p class="hinted">💡 ${esc(puzzle.hint)}</p>`;
    else if (!outcome) {
      hint.innerHTML = `<div class="hints"><button type="button" ${game.canUseHint ? "" : "disabled"}>${game.canUseHint ? S.trivia.showHint : `🔒 ${S.trivia.hintLocked}`}</button></div>`;
      hint.querySelector("button")!.onclick = () => { if (game.useHint()) { save(); paint(); } };
    }
    ($("dq-reveal") as HTMLButtonElement).disabled = !!outcome;
  };
  const save = () => store.save(G, ctx.day, { guesses: game.guesses, hintsUsed: game.hintsUsed, revealed: null });
  const showResult = () => {
    if (!outcome) return;
    $("dq-play").hidden = true;
    const country = ctx.byCode.get(puzzle.country)?.name ?? puzzle.country;
    result(ctx, G, $("dq-done"), { ...outcome, guesses: game.guesses, hintsUsed: game.hintsUsed, revealed: null }, {
      headline: puzzle.question,
      answer: capital ? `${puzzle.answer}, ${country} ${flag(puzzle.country)}` : `${country} ${flag(puzzle.country)}`,
      readMore: puzzle.source,
      line: Trivia.scoreText(outcome),
      detail: game.hintsUsed > 0 ? S.trivia.hintUsed : null,
      share: Trivia.shareSummary(outcome, puzzle.answer, game.guesses, game.hintsUsed),
    });
  };
  const end = async (o: Outcome, now = false) => {
    outcome = o;
    store.finish(G, ctx.day, { ...o, guesses: game.guesses, hintsUsed: game.hintsUsed, revealed: null });
    paint();
    if (!now) await wait(reduceMotion() ? 400 : END_MS.trivia);
    showResult();
    reveal($("dq-done"));
  };
  const nope = (text: string) => { $("dq-nope").textContent = text; };

  suggest(input, $("dq-list"), index, () => new Set(game.guesses.map(label)), (typed, raw) => {
    let guess: string;
    if (capital) {
      if (!capitals.has(typed)) return nope(S.trivia.unknownCapital(raw.trim()));
      guess = typed;
    } else {
      const code = ctx.byName.get(typed);
      if (!code) return nope(S.unknownCountry(raw.trim()));
      guess = code;
    }
    const entry = game.guess(guess);
    if (entry === "alreadyGuessed") return nope(S.alreadyGuessed(label(guess)));
    if (entry === "gameOver") return;
    nope("");
    if (entry === "solved" || entry === "outOfGuesses") return void end(game.outcome!);
    save();
    paint();
  });
  revealButton($("dq-reveal") as HTMLButtonElement, $("dq-confirm"), () => { const o = game.giveUp(); if (o) void end(o, true); });

  paint();
  if (outcome) showResult();
}

// MARK: - Hot or Cold

function hotOrCold(ctx: Ctx, answer: string) {
  const G: DailyGame = "hot_or_cold";
  const name = (c: string) => ctx.byCode.get(c)?.name ?? c;
  const finished = store.result(G, ctx.day);
  const moves: Moves = finished ?? store.progress(G, ctx.day) ?? { guesses: [], hintsUsed: 0, revealed: null };
  const game = new HotOrCold(answer, ctx.graph.borderDistanceKm, moves.guesses);
  let outcome: Outcome | null = finished ? { score: finished.score, solved: finished.solved } : game.outcome;

  const shown = () => !!outcome;
  const globe = miniGlobe($("dh-globe") as HTMLCanvasElement, ctx.world, {
    zoomable: true,
    fill: (id) => {
      const g = game.guesses.find((x) => x.code === id);
      if (g) return id === answer ? CORRECT : HEAT[g.step];
      return shown() && id === answer ? CORRECT : null;
    },
    outline: (id) => game.codes.includes(id) || id === game.pending || (shown() && id === answer),
    borders: () => true,
    onTap: (code) => tap(code),
  });
  redraws.push(() => globe.redraw());
  zoomButtons(globe, $("dh-globe"));
  globe.jump(game.guesses.length ? game.guesses[game.guesses.length - 1].code : "CF");

  const paint = () => {
    const n = game.guesses.length;
    $("dh-count").textContent = n ? `${n} ${n === 1 ? "guess" : "guesses"}` : "";
    $("dh-guesses").innerHTML = game.listed.map((g) => `<span class="gchip"><i style="background:${g.code === answer ? CORRECT : HEAT[g.step]}"></i>${esc(name(g.code))}<em>${g.code === answer ? "" : g.km === 0 ? S.hot.neighbour : S.hot.km(g.km)}</em></span>`).join("");
    ($("dh-reveal") as HTMLButtonElement).disabled = !!outcome;
    globe.redraw();
  };
  const showResult = () => {
    if (!outcome) return;
    $("dh-play").hidden = true;
    result(ctx, G, $("dh-done"), { ...outcome, guesses: game.codes, hintsUsed: 0, revealed: null }, {
      answer: `${name(answer)} ${flag(answer)}`,
      line: HotOrCold.scoreText(outcome),
      share: HotOrCold.shareSummary(outcome, answer, game.codes, ctx.graph.borderDistanceKm),
    });
  };
  const end = async (o: Outcome) => {
    outcome = o;
    store.finish(G, ctx.day, { ...o, guesses: game.codes, hintsUsed: 0, revealed: null });
    paint();
    globe.fly(answer);
    flash($("dh-banner"), o.solved ? HotOrCold.scoreText(o) : S.itWas(name(answer)), o.solved ? CORRECT : WRONG);
    await wait(reduceMotion() ? 600 : END_MS.hot);
    showResult();
    reveal($("dh-done"));
  };
  const tap = (code: string) => {
    const t = game.tap(code);
    if (t.kind === "marked") { flash($("dh-banner"), `${name(code)}: ${S.hot.confirm.toLowerCase()}`); globe.redraw(); return; }
    if (t.kind === "ignored") return;
    store.save(G, ctx.day, { guesses: game.codes, hintsUsed: 0, revealed: null });
    if (t.kind === "solved") return void end(game.outcome!);
    flash($("dh-banner"), `${name(code)}: ${t.guess.km === 0 ? S.hot.neighbour.toLowerCase() : S.hot.km(t.guess.km)}`, HEAT[t.guess.step]);
    paint();
  };
  revealButton($("dh-reveal") as HTMLButtonElement, $("dh-confirm"), () => { const o = game.giveUp(); if (o) void end(o); });

  paint();
  if (outcome) showResult();
}
