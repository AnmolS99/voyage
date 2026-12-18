import type { MiniGlobe } from "../mini-globe";
import { ROUTE, ROUTE_ENDS } from "./colors";
import { flag, S } from "./strings";

export function routeView(input: HTMLInputElement, [start, end]: [string, string], playing: (id: string) => string | null, finished?: string[]) {
  const stage = input.closest<HTMLElement>(".stage")!;
  const canvas = stage.querySelector("canvas")!;
  const viewport = window.visualViewport;
  const compact = matchMedia("(max-width: 999px)");
  const title = stage.querySelector("h3")!;
  const prompt = title.textContent!;
  title.setAttribute("aria-label", prompt);
  const setTyping = (typing: boolean) => {
    stage.classList.toggle("typing", typing);
    title.textContent = typing ? S.route.flagPrompt(flag(start), flag(end)) : prompt;
  };
  const sync = () => {
    const typing = document.activeElement === input && compact.matches;
    setTyping(typing);
    if (!typing) return;
    stage.style.setProperty("--visible-height", (viewport?.height ?? innerHeight) + "px");
    stage.style.setProperty("--visible-top", (viewport?.offsetTop ?? 0) + "px");
  };
  input.addEventListener("focus", sync);
  input.addEventListener("blur", () => {
    const wasTyping = stage.classList.contains("typing");
    setTyping(false);
    if (wasTyping) stage.scrollIntoView({ block: "start" });
  });
  compact.addEventListener("change", sync);
  viewport?.addEventListener("resize", sync);
  viewport?.addEventListener("scroll", sync);
  stage.querySelector(".ask button")!.addEventListener("pointerdown", (event) => {
    if (stage.classList.contains("typing")) event.preventDefault();
  });
  const close = document.createElement("button");
  close.type = "button";
  close.className = "hide-keyboard";
  close.setAttribute("aria-label", "Hide keyboard");
  close.innerHTML = '<svg aria-hidden="true" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="m5 9 7 7 7-7"/></svg>';
  close.onpointerdown = (e) => e.preventDefault();
  close.onclick = () => input.blur();
  stage.querySelector(".ph")!.append(close);

  const color = (stops: string[], i: number) => i === 0 || i === stops.length - 1 ? ROUTE_ENDS : ROUTE[0];
  let trail = finished ? new Map(finished.map((id, i) => [id, color(finished, i)] as const)) : null;
  const form = input.form!;
  return {
    fill: (id: string) => trail ? trail.get(id) ?? null : playing(id),
    outline: (id: string) => trail ? trail.has(id) : !!playing(id),
    reset() {
      trail = null;
      form.hidden = false;
      canvas.scrollIntoView({ block: "nearest" });
    },
    async reveal(globe: MiniGlobe, stops: string[], name: (id: string) => string, label: (s: string) => void) {
      input.blur();
      form.hidden = true;
      canvas.scrollIntoView({ block: "nearest" });
      const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));
      const reduced = matchMedia("(prefers-reduced-motion: reduce)").matches;
      trail = new Map();
      globe.frameRoute(stops, reduced);
      if (!reduced) await wait(650);
      for (const [i, id] of stops.entries()) {
        if (!reduced) {
          trail.set(id, ROUTE[1]);
          label(`${i + 1} / ${stops.length} · ${name(id)}`);
          globe.redraw();
          await wait(Math.min(460, 4500 / stops.length));
        }
        trail.set(id, color(stops, i));
      }
      globe.redraw();
    },
  };
}
