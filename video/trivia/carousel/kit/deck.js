import episode from "./episode.js";

const reveal = new URLSearchParams(location.search).has("reveal");
await Promise.all(["104px Newsreader", ...[500, 600, 700].map((w) => `${w} 40px Schibsted`)].map((f) => document.fonts.load(f)));

const { cover, clues, recap, end, answer } = episode;
const dots = (k) => `<div class="dots">${clues.map((_, i) => `<i class="${i < k ? "on" : i === k ? "on now" : ""}"></i>`).join("")}</div>`;
const heading = (s) => `<h2 data-copy>${s.title}</h2>${s.more ? `<p data-copy>${s.more}</p>` : ""}`;
const slides = [
  { art: "horizon", cls: "cover shade", ...cover, html: heading(cover) },
  ...clues.map((c, i) => ({ ...c, cls: c.shade ? "shade" : "", html: `<div class="step" data-copy>${dots(i)}Clue ${i + 1} of ${clues.length}</div>${heading(c)}` })),
  { cls: "recap", ...recap, html: heading(recap) },
  { art: "globe", cls: "end", ...end, html: heading(end) },
];

// One flight path runs through the whole deck. Each slide is a window onto it.
const stops = [[760, 1120], [1080, 1010], [1500, 760], [2160, 930], [2700, 640], [3240, 900], [3800, 1180], [4320, 860], [4900, 640], [5400, 960], [6000, 700], [6480, 1000], [7000, 1215], [7560, 1010], [7900, 700]];
const line = stops.map(([x, y], i) => {
  if (!i) return `M${x} ${y}`;
  const [a, b, c, d] = [stops[Math.max(0, i - 2)], stops[i - 1], stops[i], stops[Math.min(stops.length - 1, i + 1)]];
  return `C${b[0] + (c[0] - a[0]) / 6} ${b[1] + (c[1] - a[1]) / 6} ${c[0] - (d[0] - b[0]) / 6} ${c[1] - (d[1] - b[1]) / 6} ${x} ${y}`;
}).join("");
const picture = (name) => `art/${name}.png`;
const tile = (c) => {
  const [x, y, size] = c.crop, k = 146 / size;
  return `<div data-copy><span style="background:${c.bg}"><img src="${picture(c.art)}" style="width:${1080 * k}px;left:${-(x - size / 2) * k}px;top:${-(y - size / 2) * k}px"></span>${c.short}</div>`;
};
const main = document.querySelector("main");

function section(s, id, html) {
  const e = document.createElement("section");
  e.id = id;
  e.className = s.cls ?? "";
  e.style.cssText = `--bg:${s.bg};--fg:${s.fg}`;
  e.innerHTML = html;
  main.append(e);
}

if (reveal) {
  const clue = clues.find((c) => c.art === answer.art);
  section({ ...end, cls: "story" }, "story", `<p>The answer is</p><h2>${answer.name}</h2><div style="background:${clue.bg}"><img src="${picture(clue.art)}"></div><p>Which clue gave it away?</p>`);
} else {
  if (slides.length !== 8) throw Error("The flight path is drawn for five clues, eight slides in all.");
  slides.forEach((s, i) => {
    const planes = [2, 4, 6].filter((b) => b === i || b === i + 1).map((b) => {
      const y = stops.find(([x]) => x === b * 1080)[1];
      return `<img class="plane" src="${picture("sprite")}" style="left:${(b - i) * 1080 - 115}px;top:${y - 144}px">`;
    });
    section(s, String(i + 1).padStart(2, "0"), `<svg class="path" viewBox="${i * 1080} 0 1080 1350"><path d="${line}"/></svg>${s.art ? `<img class="art" src="${picture(s.art)}">` : ""}${planes.join("")}
      <header>${s.html}</header>${s === slides.at(-2) ? `<div class="list">${clues.map(tile).join("")}</div>` : ""}${s.follow ? `<div class="follow" data-copy>${s.follow}</div>` : `<footer><b></b><span data-copy>@myvoyage.app</span></footer>`}`);
  });
}
await Promise.all([...document.images].map((m) => m.decode()));
window.ready = true;
