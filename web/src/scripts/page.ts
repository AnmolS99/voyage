// Small things every page does: night skies, the wordmark replay, the Journey
// reel and the underline in the privacy heading.
const $ = (id: string) => document.getElementById(id)!;

export function startPage() {
  // A tap on the wordmark writes it again.
  document.getElementById("brand")?.addEventListener("click", () => {
    const mark = document.querySelector(".voyage-wordmark");
    mark?.replaceWith(mark.cloneNode(true));
  });

  // About 70 stars per night band, each twinkling on its own clock. CSS shows them in dark mode only.
  for (const band of document.querySelectorAll(".hero,.daily,.night")) {
    const sky = document.createElement("div");
    sky.className = "sky";
    sky.setAttribute("aria-hidden", "true");
    sky.innerHTML = Array.from({ length: 70 }, () => {
      const big = Math.random() < 0.12;
      const s = big ? 2.2 + Math.random() : 0.8 + Math.random() * 1.2;
      return `<i class="${big ? "b" : ""}" style="left:${(Math.random() * 100).toFixed(2)}%;top:${(Math.random() * 100).toFixed(2)}%;--s:${s.toFixed(1)}px;--o:${(big ? 0.85 : 0.35 + Math.random() * 0.45).toFixed(2)};--t:${(2.5 + Math.random() * 3.5).toFixed(1)}s;--dl:-${(Math.random() * 6).toFixed(1)}s"></i>`;
    }).join("");
    band.prepend(sky);
  }
}

export function startJourney() {
  const setNight = (on: boolean) => {
    $("journey").classList.toggle("night-on", on);
    $("day").setAttribute("aria-pressed", String(!on));
    $("nite").setAttribute("aria-pressed", String(on));
  };
  $("day").onclick = () => setNight(false);
  $("nite").onclick = () => setNight(true);
  const reel = $("reel");
  const step = (d: number) => reel.scrollBy({ left: d * ((reel.firstElementChild as HTMLElement).offsetWidth + 18), behavior: "smooth" });
  $("prev").onclick = () => step(-1);
  $("next").onclick = () => step(1);
  reel.onkeydown = (e) => {
    if (e.key === "ArrowRight") step(1);
    if (e.key === "ArrowLeft") step(-1);
  };
}

/** The hand-drawn line under "yours" draws once the heading is fully in view. */
export function startUnderline() {
  const line = document.querySelector(".uline");
  if (!line) return;
  const io = new IntersectionObserver((entries) => {
    if (entries.some((e) => e.isIntersecting)) { line.classList.add("on"); io.disconnect(); }
  }, { threshold: 1 });
  io.observe(line);
}
