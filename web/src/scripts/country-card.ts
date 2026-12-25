import { flag } from "./daily/strings";
import { fitTitle } from "./journey-title";
import { loadPainting, type Destination } from "./journey";
import { TOTAL_COUNTRIES } from "./country-count";
import { travels, type Checklist } from "./travels";
import type { Country, World } from "./world";

type Place = Destination & { cities: string[]; attractions: string[] };
const LISTS: Checklist[] = ["cities", "attractions"];

let places: Promise<Record<string, Place>> | undefined;
const loadPlaces = () => (places ??= fetch("/explore.json")
  .then((response) => { if (!response.ok) throw new Error(String(response.status)); return response.json(); })
  .catch((error) => { places = undefined; throw error; }));

const $ = <T extends HTMLElement>(selector: string, root: ParentNode = document) => root.querySelector<T>(selector)!;

/** The apps' dock: visited progress that opens into the selected country's card, and its Explore sheet. */
export function startCountryCard(world: World, select: (country: Country | null) => void) {
  const dock = $("#dock"), card = $(".dock-card", dock), picker = $<HTMLSelectElement>("select", dock);
  const visit = $<HTMLButtonElement>(".visit", dock), wish = $<HTMLButtonElement>(".wish", dock);
  const sheet = startExploreSheet();
  let country: Country | null = null;

  picker.append(...[...world.features]
    .sort((a, b) => a.properties.n.localeCompare(b.properties.n))
    .map((f) => new Option(f.properties.n, f.id)));
  picker.onchange = () => {
    const picked = world.byId.get(picker.value);
    picker.value = "";
    if (!picked) return;
    select(picked);
    visit.focus({ preventScroll: true });
  };
  visit.onclick = () => country && travels.toggleVisited(country.id);
  wish.onclick = () => country && travels.toggleWished(country.id);
  $(".explore", dock).onclick = () => country && sheet.open(country);
  $(".dock-close", dock).onclick = () => select(null);
  addEventListener("keydown", (e) => {
    if (e.key === "Escape" && country && !document.querySelector("dialog[open]")) select(null);
  });

  const api = {
    show(next: Country | null) {
      const hadFocus = card.contains(document.activeElement);
      country = next;
      dock.classList.toggle("open", !!next);
      card.inert = !next;
      if (next) {
        const { n, k } = next.properties;
        $(".dock-flag", dock).textContent = flag(next.id);
        $(".dock-name", dock).textContent = n;
        $(".dock-capital", dock).textContent = k.map(([name]) => name).join(", ");
      } else if (hadFocus) {
        picker.focus({ preventScroll: true });
      }
      api.refresh();
    },
    refresh() {
      const count = travels.visitedCount, share = count / TOTAL_COUNTRIES;
      $("#cnt").textContent = String(count);
      $("#pct").textContent = `${Math.round(share * 100)}%`;
      $(".dock-bar i", dock).style.transform = `scaleX(${share})`;
      $("#globe-hint").classList.toggle("shown", travels.isEmpty && !country);
      $("#unsaved").hidden = travels.persistent;
      if (country) {
        const visited = travels.isVisited(country.id), wished = travels.isWished(country.id);
        visit.classList.toggle("on", visited);
        $("span", visit).textContent = visited ? "Visited" : "Visit";
        wish.classList.toggle("on", wished);
        $("span", wish).textContent = wished ? "Wished" : "Wish";
      }
      sheet.refresh();
    },
  };
  api.refresh();
  return api;
}

function startExploreSheet() {
  const dialog = $<HTMLDialogElement>("#explore-sheet"), body = $(".sheet-body", dialog);
  const header = $(".journey-header", dialog), image = $<HTMLImageElement>("img", header), title = $("h2", header);
  const pin = $<HTMLButtonElement>(".place-pin", header), status = $("[role=status]", dialog);
  let country: Country | null = null, place: Place | null = null;

  const measure = document.createElement("canvas").getContext("2d")!;
  const widthAtFullSize = (text: string) => {
    measure.font = "500 40px Newsreader, Georgia, serif";
    return Math.ceil(measure.measureText(text).width);
  };
  const fit = () => {
    const room = title.clientWidth;
    if (!country || !room) return;
    const { size, lines } = fitTitle(country.properties.n, room, widthAtFullSize);
    title.style.fontSize = `${size}px`;
    title.replaceChildren(...lines.flatMap((line, i) => (i ? [document.createElement("br"), line] : [line])));
  };
  new ResizeObserver(fit).observe(header);

  async function paint() {
    if (!place) return;
    const shown = place;
    const art = await loadPainting(shown, document.documentElement.dataset.theme === "dark" ? "night" : "day", async (src) => {
      const next = new Image();
      next.src = src;
      await next.decode();
    });
    if (place !== shown || !art) return;
    image.src = art.src;
    image.alt = `Painting of ${shown.place}`;
    header.dataset.light = art.time;
  }
  document.addEventListener("themechange", () => { if (dialog.open) paint(); });

  function fill(shown: Country, { cities, attractions, place: name }: Place) {
    const capitals = new Set(shown.properties.k.map(([capital]) => capital));
    const items = { cities, attractions };
    for (const list of LISTS) {
      $(`[data-list=${list}] ul`, body).replaceChildren(...items[list].map((item) => {
        const row = $<HTMLTemplateElement>("#checklist-row").content.cloneNode(true) as DocumentFragment;
        const box = $<HTMLInputElement>("input", row);
        box.value = item;
        box.onchange = () => travels.toggleChecked(shown.id, list, item);
        $("span", row).textContent = item;
        if (list === "cities" && capitals.has(item)) $(".capital-mark", row).removeAttribute("hidden");
        return row;
      }));
    }
    $("b", pin).textContent = name;
    pin.hidden = false;
  }

  function refresh() {
    if (!country) return;
    for (const list of LISTS) {
      for (const box of body.querySelectorAll<HTMLInputElement>(`[data-list=${list}] input`)) {
        box.checked = travels.isChecked(country.id, list, box.value);
      }
    }
  }

  pin.onclick = () => pin.setAttribute("aria-expanded", String(pin.getAttribute("aria-expanded") !== "true"));
  $(".close-card", dialog).onclick = () => dialog.close();
  dialog.onclick = (e) => { if (e.target === dialog) dialog.close(); };

  return {
    refresh,
    async open(next: Country) {
      country = next;
      place = null;
      $(".flag", header).textContent = flag(next.id);
      title.textContent = next.properties.n;
      delete header.dataset.light;
      image.removeAttribute("src");
      image.alt = "";
      pin.hidden = true;
      pin.setAttribute("aria-expanded", "false");
      body.hidden = true;
      status.textContent = "";
      dialog.showModal();
      dialog.scrollTop = 0;
      document.fonts.load("500 40px Newsreader").then(fit, fit);
      try {
        const found = (await loadPlaces())[next.id];
        if (country !== next) return;
        place = found;
        fill(next, found);
        refresh();
        body.hidden = false;
        paint();
      } catch {
        if (country === next) status.textContent = "The places didn’t load. Close this and try again.";
      }
    },
  };
}
