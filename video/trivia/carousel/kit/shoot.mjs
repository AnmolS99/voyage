// node shoot.mjs            Exports slides/, then checks margins, contrast, spoilers, caption and crops.
// node shoot.mjs --reveal   Exports the answer Story to reveal-later/.
import fs from "node:fs";
import { compose, withPage } from "./browser.mjs";
import episode from "./episode.js";

const reveal = process.argv.includes("--reveal"), problems = [];
const height = reveal ? 1920 : 1350, folder = reveal ? "reveal-later" : "slides";

async function contrast(section) {
  await section.evaluate((e) => e.classList.add("textless"));
  const shot = await section.screenshot({ encoding: "base64" });
  return section.evaluate(async (e, data) => {
    e.classList.remove("textless");
    const image = new Image();
    image.src = `data:image/png;base64,${data}`;
    await image.decode();
    const canvas = Object.assign(document.createElement("canvas"), { width: 1080, height: e.offsetHeight }), g = canvas.getContext("2d");
    g.drawImage(image, 0, 0);
    const light = (c) => [.2126, .7152, .0722].reduce((s, w, i) => s + w * (c[i] / 255 <= .04045 ? c[i] / 255 / 12.92 : ((c[i] / 255 + .055) / 1.055) ** 2.4), 0);
    const top = e.getBoundingClientRect().top;
    return [...e.querySelectorAll("[data-copy]")].map((node) => {
      const r = node.getBoundingClientRect(), range = document.createRange();
      range.selectNodeContents(node.lastChild.nodeType === 3 ? node.lastChild : node);
      const b = range.getBoundingClientRect(), px = g.getImageData(b.left, b.top - top, b.width, b.height).data;
      const text = light(getComputedStyle(node).color.match(/[\d.]+/g).map(Number)), all = [];
      for (let i = 0; i < px.length; i += 16) {
        const back = light(px.subarray(i, i + 3));
        all.push((Math.max(text, back) + .05) / (Math.min(text, back) + .05));
      }
      return { copy: node.innerText.trim(), ratio: all.sort((x, y) => x - y)[Math.floor(all.length * .05)], tight: r.left < 60 || r.right > 1020 || r.top - top < 60 || r.bottom - top > e.offsetHeight - 40 };
    });
  }, shot);
}

await withPage(async (page) => {
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  await page.setViewport({ width: 1080, height });
  await page.goto(new URL("index.html", import.meta.url).href + (reveal ? "?reveal" : ""));
  await page.waitForFunction("window.ready", { timeout: 60000 }).catch((e) => { throw Error(errors.join("\n") || e.message); });
  fs.mkdirSync(folder, { recursive: true });
  fs.mkdirSync("review", { recursive: true });
  const names = [];
  for (const s of await page.$$("section")) {
    const name = `${folder}/${reveal ? "Story-answer" : await s.evaluate((e) => e.id)}.jpg`;
    names.push(name);
    await s.screenshot({ path: name, type: "jpeg", quality: 95 });
    for (const { copy, ratio, tight } of await contrast(s)) {
      if (tight) problems.push(`${name} "${copy}" is too close to the edge`);
      if (ratio < 4) problems.push(`${name} "${copy}" has contrast ${ratio.toFixed(1)}, want 4 or more`);
    }
  }
  if (reveal) return;

  const texts = { "slides": await page.evaluate(() => document.querySelector("main").innerText) };
  for (const f of ["caption.txt", "alt-text.txt"]) texts[f] = fs.existsSync(f) ? fs.readFileSync(f, "utf8") : "";
  for (const [where, text] of Object.entries(texts)) {
    if (!text.trim()) problems.push(`${where} is missing`);
    for (const word of [episode.answer.name, ...episode.answer.avoid]) if (text.toLowerCase().includes(word.toLowerCase())) problems.push(`${where} gives away the answer with "${word}"`);
  }
  if ((texts["caption.txt"].match(/#\w/g) ?? []).length > 5) problems.push("caption.txt has more than five hashtags");
  if (/https?:/.test(texts["caption.txt"])) problems.push("caption.txt has a link");

  await compose(page, `<div style="display:grid;grid-template-columns:repeat(4,480px);gap:10px;background:#808080">${names.map((n) => `<img src="${n}" width="480">`).join("")}</div>`, "review/sheet.jpg");
  const crop = (w, ratio) => `<div style="width:${w}px;aspect-ratio:${ratio};background:url(${names[0]}) center/cover"></div>`;
  await compose(page, `<img src="${names[0]}" hidden><div style="display:flex;align-items:start;gap:20px;background:#808080">${crop(675, "3/4")}${crop(675, "1")}${crop(130, "3/4")}</div>`, "review/crops.jpg");
});
console.log(problems.length ? problems.join("\n") : "All checks passed");
process.exitCode = problems.length ? 1 : 0;
