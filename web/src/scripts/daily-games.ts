// Practice rounds of the three daily games, following the apps' rules
// (ShortestRouteGame.swift, HotOrColdGame.swift; colours from AppColors.route
// and AppColors.heat). /daily.json carries the neighbours and border distances.
import { SITE_URL } from "../links.js";
import { miniGlobe, type MiniGlobe } from "./mini-globe";
import { loadWorld, type World } from "./world";

const $ = (id: string) => document.getElementById(id)!;
const ROUTE = ["#1A8C40", "#EBB93A", "#EE6A2C", "#D9402F"], ENDS = "#D98C59", FOUND = "#1A8C40";
const HEAT = ["#A11D1D", "#D63A2A", "#EE6A2C", "#F59A3A", "#E9D27A", "#9CC3DE", "#5E86B8"];
const SHARE_LINK = `${new URL(SITE_URL).host}/daily`;
type Data = { neighbors: Record<string, string[]>; km: Record<string, Record<string, number>> };

const flash = (el: HTMLElement & { _t?: number }, text: string) => {
  el.textContent = text;
  el.classList.add("on");
  clearTimeout(el._t);
  el._t = window.setTimeout(() => el.classList.remove("on"), 2200);
};

const setShare = (game: string, summary: string) => {
  const d = new Date();
  const day = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
  $("share-text").textContent = `${game} · ${day}\n${summary}\n${SHARE_LINK}`;
};

export function startDailyGames() {
  // The page is built ahead of time, so the sample's date is set here.
  setShare("Shortest Route", "Perfect\n🟩🟩🟩");
  let srG: MiniGlobe | undefined, hcG: MiniGlobe | undefined;
  const tabs = ["route", "trivia", "hot"];
  tabs.forEach((t) => ($("t-" + t).onclick = () => {
    tabs.forEach((u) => { $("t-" + u).setAttribute("aria-selected", String(u === t)); $("s-" + u).hidden = u !== t; });
    srG?.redraw();
    hcG?.redraw();
  }));

  // Trivia: one real question from December.
  const opts: [string, boolean][] = [["Eritrea", false], ["Ethiopia", true], ["Iran", false], ["Nepal", false]];
  $("opts").innerHTML = opts.map(([n], i) => `<button type="button" data-i="${i}">${n}</button>`).join("");
  $("opts").onclick = (e) => {
    const b = (e.target as HTMLElement).closest("button");
    if (!b) return;
    [...$("opts").children].forEach((x, i) => { x.classList.remove("wrong"); if (opts[i][1]) x.classList.add("right"); });
    const right = opts[Number(b.dataset.i)][1];
    if (!right) b.classList.add("wrong");
    $("reveal").textContent = right
      ? "Right! Ethiopia's year has 12 months of 30 days, then a short 13th month of 5 or 6."
      : "Not quite. It's Ethiopia, in the Horn of Africa, where New Year falls in September.";
  };

  $("copy").onclick = async () => {
    try { await navigator.clipboard.writeText($("share-text").textContent ?? ""); $("copy").textContent = "Copied"; }
    catch { $("copy").textContent = "Select and copy"; }
    setTimeout(() => ($("copy").textContent = "Copy"), 1800);
  };

  Promise.all([loadWorld(), fetch("/daily.json").then((r) => r.json())])
    .then(([world, data]) => {
      $("names").innerHTML = [...world.byId.values()].map((f) => f.properties.n).sort()
        .map((n) => `<option value="${n.replace(/"/g, "&quot;")}">`).join("");
      srG = shortestRoute(world, data);
      hcG = hotOrCold(world, data);
    })
    .catch(() => {});
}

/** Shortest Route: name the countries on the way; each guess is coloured by how far it is off a shortest route. */
function shortestRoute(world: World, data: Data): MiniGlobe {
  const nameOf = (id: string) => world.byId.get(id)?.properties.n ?? id;
  const SR = { start: "PT", end: "PL", guesses: [] as string[], hints: 0, revealed: null as string | null, done: null as string | null, solved: false };
  const bfs = (from: string) => {
    const d: Record<string, number> = { [from]: 0 }, q = [from];
    while (q.length) { const c = q.shift()!; for (const n of data.neighbors[c] ?? []) if (d[n] === undefined) { d[n] = d[c] + 1; q.push(n); } }
    return d;
  };
  const dS = bfs(SR.start), dE = bfs(SR.end), total = dS[SR.end], shortest = total - 1;
  const detour = (c: string) => (dS[c] === undefined || dE[c] === undefined ? 3 : Math.min(dS[c] + dE[c] - total, 3));
  const onRoute = (c: string) => dS[c] !== undefined && dE[c] !== undefined && dS[c] + dE[c] === total;
  const connects = () => {
    const ok = new Set([...SR.guesses, SR.start, SR.end]), seen = new Set([SR.start]), st = [SR.start];
    while (st.length) { const c = st.pop()!; for (const n of data.neighbors[c] ?? []) if (ok.has(n) && !seen.has(n)) { seen.add(n); st.push(n); } }
    return seen.has(SR.end);
  };
  // The shortest route through as many of the guesses as possible, without its ends.
  const route = () => {
    const found = new Set(SR.guesses), memo: Record<string, [number, string[]]> = {};
    const best = (c: string): [number, string[]] => {
      if (c === SR.end) return [0, []];
      if (memo[c]) return memo[c];
      const step = dS[c] + 1;
      let top: [number, string[]] | null = null;
      for (const n of [...(data.neighbors[c] ?? [])].sort()) {
        if (!onRoute(n) || dS[n] !== step) continue;
        const rest = best(n), cnt = rest[0] + (found.has(n) ? 1 : 0);
        if (!top || cnt > top[0]) top = [cnt, [n, ...rest[1]]];
      }
      return (memo[c] = top ?? [0, []]);
    };
    return best(SR.start)[1].slice(0, -1);
  };
  const budget = () => shortest + 5;
  const initials = (n: string) => n.split(/[ -]/).map((w) => w[0]).filter((ch) => ch && ch === ch.toUpperCase() && /[A-Z]/.test(ch)).join("");

  const paint = () => {
    $("sr-left").textContent = SR.done ? "" : `${budget() - SR.guesses.length} guesses left`;
    $("sr-list").innerHTML = SR.guesses.map((c) => `<span class="gchip"><i style="background:${ROUTE[detour(c)]}"></i>${nameOf(c)}</span>`).join("");
    for (const [id, bit] of [["h-next", 1], ["h-borders", 2], ["h-init", 4]] as const) ($(id) as HTMLButtonElement).disabled = !!SR.done || !!(SR.hints & bit);
    ($("sr-reveal") as HTMLButtonElement).disabled = !!SR.done;
    $("sr-init").hidden = !(SR.hints & 4);
    $("sr-init").textContent = route().map((c) => initials(nameOf(c))).join(" · ");
    globe.redraw();
  };
  const end = (solved: boolean, gave: boolean) => {
    const extra = Math.max(SR.guesses.length - shortest, 0), perfect = solved && extra === 0 && !SR.hints;
    const score = !solved ? (gave ? "Gave up" : "Out of guesses") : perfect ? "Perfect" : `+${extra}`;
    SR.done = score;
    SR.solved = solved;
    const marks = SR.guesses.map((c) => ["🟩", "🟨", "🟧", "🟥"][detour(c)]).join("");
    const bulbs = "💡".repeat([1, 2, 4].filter((b) => SR.hints & b).length);
    const line = [marks, bulbs].filter(Boolean).join(" ");
    setShare("Shortest Route", line ? score + "\n" + line : score);
    $("sr-result").hidden = false;
    $("sr-result").innerHTML = `<b>${score}</b>${!solved ? `<span>${[SR.start, ...route(), SR.end].map(nameOf).join(" → ")}</span>` : ""}<button type="button" id="sr-again">Play again</button>`;
    $("sr-again").onclick = reset;
    flash($("sr-banner"), score);
    paint();
    globe.fly(SR.start, SR.end);
  };
  const guess = (name: string) => {
    if (SR.done) return;
    const q = name.trim().toLowerCase();
    if (!q) return;
    const f = [...world.byId.values()].find((f) => f.properties.n.toLowerCase() === q);
    if (!f) return flash($("sr-banner"), `No country called ${name.trim()}`);
    const c = f.id;
    if (c === SR.start || c === SR.end) return flash($("sr-banner"), `${nameOf(c)} is already on the map`);
    if (SR.guesses.includes(c)) return flash($("sr-banner"), `You've already guessed ${nameOf(c)}`);
    SR.guesses.push(c);
    globe.fly(c);
    if (connects()) return end(true, false);
    if (SR.guesses.length >= budget()) return end(false, false);
    flash($("sr-banner"), ["On a shortest route", "One country off", "Two countries off", "Way off"][detour(c)]);
    paint();
  };
  const reset = () => {
    Object.assign(SR, { guesses: [], hints: 0, revealed: null, done: null, solved: false });
    $("sr-result").hidden = true;
    paint();
    globe.fly(SR.start, SR.end);
  };

  const missed = (id: string) => !!SR.done && !SR.solved && route().includes(id);
  const globe = miniGlobe($("sr-globe") as HTMLCanvasElement, world, {
    fill: (id) => id === SR.start || id === SR.end || (id === SR.revealed && !SR.guesses.includes(id)) ? ENDS
      : SR.guesses.includes(id) ? ROUTE[detour(id)] : missed(id) ? "#7CC495" : null,
    outline: (id) => id === SR.start || id === SR.end || SR.guesses.includes(id) || id === SR.revealed || missed(id),
    borders: () => !!(SR.hints & 2) || !!SR.done,
    zoom: 2.6,
  });

  const input = $("sr-in") as HTMLInputElement;
  $("sr-form").onsubmit = (e) => { e.preventDefault(); guess(input.value); input.value = ""; };
  $("h-next").onclick = () => {
    const n = route().find((c) => !SR.guesses.includes(c));
    if (!n) return;
    SR.revealed = n;
    SR.hints |= 1;
    globe.fly(n);
    flash($("sr-banner"), "Next on the route is marked");
    paint();
  };
  $("h-borders").onclick = () => { SR.hints |= 2; paint(); };
  $("h-init").onclick = () => { SR.hints |= 4; paint(); };
  $("sr-reveal").onclick = () => end(false, true);

  globe.jump(SR.start, SR.end);
  paint();
  return globe;
}

/** Hot or Cold: tap a country, tap again to guess; its fill shows the border-to-border distance to the answer. */
function hotOrCold(world: World, data: Data): MiniGlobe {
  const nameOf = (id: string) => world.byId.get(id)?.properties.n ?? id;
  const HC = { answer: "", guesses: [] as string[], pending: null as string | null, done: null as string | null };
  const step = (km: number) => (km <= 0 ? 0 : [500, 1000, 2000, 4000, 8000].findIndex((x) => km < x) + 1 || 6);
  const km = (c: string) => data.km[HC.answer][c];

  const paint = () => {
    const list = HC.guesses.map((c, i) => ({ c, km: km(c), i }));
    const closest = [...list].sort((a, b) => a.km - b.km || b.i - a.i).slice(0, 3);
    const newest = list[list.length - 1];
    if (newest && !closest.includes(newest)) closest.splice(2, 1, newest);
    const n = HC.guesses.length;
    $("hc-count").textContent = n ? `${n} ${n === 1 ? "guess" : "guesses"}` : "";
    $("hc-list").innerHTML = closest.map((g) => `<span class="gchip"><i style="background:${g.c === HC.answer ? FOUND : HEAT[step(g.km)]}"></i>${nameOf(g.c)}<em>${g.c === HC.answer ? "Found" : g.km === 0 ? "Neighbour" : g.km.toLocaleString("en") + " km"}</em></span>`).join("");
    ($("hc-reveal") as HTMLButtonElement).disabled = !!HC.done;
    globe.redraw();
  };
  const end = (solved: boolean) => {
    const n = HC.guesses.length;
    const score = solved ? (n === 1 ? "Found it in 1 guess" : `Found it in ${n} guesses`)
      : n === 0 ? "Gave up" : n === 1 ? "Gave up after 1 guess" : `Gave up after ${n} guesses`;
    HC.done = score;
    const marks = HC.guesses.slice(0, 20).map((c) => (c === HC.answer ? "✅" : ["🔥", "🟥", "🟧", "🟨", "🟩", "🟦", "⬜"][step(km(c))])).join("");
    setShare("Hot or Cold", marks ? score + "\n" + marks : score);
    globe.fly(HC.answer);
    $("hc-result").hidden = false;
    $("hc-result").innerHTML = `<b>${score}</b>${solved ? "" : `<span>It was ${nameOf(HC.answer)}</span>`}<button type="button" id="hc-again">New country</button>`;
    $("hc-again").onclick = reset;
    flash($("hc-banner"), solved ? `${nameOf(HC.answer)}!` : `It was ${nameOf(HC.answer)}`);
    paint();
  };
  const tap = (c: string) => {
    if (HC.done || HC.guesses.includes(c)) return;
    if (HC.pending !== c) { HC.pending = c; flash($("hc-banner"), `${nameOf(c)}: tap again to guess`); globe.redraw(); return; }
    HC.pending = null;
    HC.guesses.push(c);
    if (c === HC.answer) return end(true);
    const d = km(c);
    flash($("hc-banner"), d === 0 ? `${nameOf(c)}: neighbour!` : `${nameOf(c)}: ${d.toLocaleString("en")} km`);
    paint();
  };
  const reset = () => {
    const pool = Object.keys(data.km).filter((c) => c !== HC.answer && world.byId.has(c));
    HC.answer = pool[Math.floor(Math.random() * pool.length)];
    Object.assign(HC, { guesses: [], pending: null, done: null });
    $("hc-result").hidden = true;
    paint();
  };

  const globe = miniGlobe($("hc-globe") as HTMLCanvasElement, world, {
    fill: (id) => (HC.guesses.includes(id) ? (id === HC.answer ? FOUND : HEAT[step(km(id))]) : HC.done && id === HC.answer ? FOUND : null),
    outline: (id) => HC.guesses.includes(id) || id === HC.pending || (!!HC.done && id === HC.answer),
    borders: () => true,
    onTap: tap,
  });
  $("hc-reveal").onclick = () => end(false);
  reset();
  globe.jump("CF");
  return globe;
}
