import type { DailyGame } from "./strings";

export const TAB = { shortest_route: "route", trivia: "trivia", hot_or_cold: "hot" } as const satisfies Record<DailyGame, string>;

export function startTabs(redraw: () => void) {
  const tabs = Array.from(document.querySelectorAll<HTMLButtonElement>(".daily [role=tab]"));
  function select(active: HTMLButtonElement) {
    for (const tab of tabs) {
      const selected = tab === active;
      tab.setAttribute("aria-selected", String(selected));
      tab.tabIndex = selected ? 0 : -1;
      document.getElementById(tab.getAttribute("aria-controls")!)!.hidden = !selected;
    }
    redraw();
  }

  tabs.forEach((tab, index) => {
    tab.onclick = () => select(tab);
    tab.onkeydown = (event) => {
      let next;
      switch (event.key) {
        case "Home": next = 0; break;
        case "End": next = tabs.length - 1; break;
        case "ArrowLeft": case "ArrowUp": next = (index + tabs.length - 1) % tabs.length; break;
        case "ArrowRight": case "ArrowDown": next = (index + 1) % tabs.length; break;
        default: return;
      }
      event.preventDefault();
      select(tabs[next]);
      tabs[next].focus();
    };
  });
}
