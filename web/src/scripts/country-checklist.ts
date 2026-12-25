import { TOTAL_COUNTRIES } from "./country-count";
import { travels } from "./travels";

/** The countries by continent on /countries-visited-map, ticking the same marks as the globe. */
export function startCountryChecklist() {
  const root = document.getElementById("checklist")!;
  const boxes = [...root.querySelectorAll<HTMLInputElement>("input")];
  // On a phone the open lists would put pages of scrolling before the questions.
  if (matchMedia("(max-width:660px)").matches) {
    for (const continent of root.querySelectorAll("details")) continent.open = false;
  }

  const refresh = () => {
    for (const box of boxes) box.checked = travels.isVisited(box.value);
    for (const continent of root.querySelectorAll("details")) {
      const count = continent.querySelector("[data-count]");
      if (count) count.textContent = String(continent.querySelectorAll("input[data-counts]:checked").length);
    }
    const visited = travels.visitedCount;
    document.getElementById("list-count")!.textContent = String(visited);
    document.getElementById("list-share")!.textContent = `${Math.round((visited / TOTAL_COUNTRIES) * 100)}%`;
  };
  for (const box of boxes) box.onchange = () => travels.toggleVisited(box.value);
  travels.onChange(refresh);
  refresh();
}
