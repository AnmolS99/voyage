import { checkText } from "./text-review.mjs";
import puppeteer from "puppeteer-core";
import fs from "node:fs";

const { frames, coverFrame } = JSON.parse(
  fs.readFileSync("episode.json", "utf8"),
);
const args = process.argv.slice(2);
const check = args.includes("--check-loop");
const compare = args[0] === "--covers";
const coverOnly = args[0] === "--cover-only";
const selected = args.slice(compare || coverOnly ? 1 : 0)
  .filter((x) => x !== "--check-loop").map(Number);
if (compare && (check || !selected.length))
  throw Error("Use --covers followed by candidate frame numbers");
if (coverOnly && args.length !== 1)
  throw Error("--cover-only uses coverFrame from episode.json");
if (
  !Number.isInteger(frames) ||
  frames < 2 ||
  (compare ? selected : [coverFrame, ...selected]).some(
    (i) => !Number.isInteger(i) || i < 0 || i >= frames,
  )
)
  throw Error(
    "Set frames, coverFrame and any selected frame numbers within the episode timeline.",
  );
const browser = await puppeteer.launch({
  executablePath:
    process.env.CHROME ||
    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
  args: ["--allow-file-access-from-files", "--enable-gpu"],
});
try {
  const page = await browser.newPage();
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  page.on("console", (m) => {
    if (m.type() === "error") errors.push(m.text());
  });
  await page.goto(new URL("index.html", import.meta.url).href);
  if (!errors.length)
    for (let k = 0; !(await page.evaluate("typeof window.draw === 'function'")); k++) {
      if (errors.length || k > 600) throw Error(errors.join("\n") || "The film did not load");
      await new Promise((r) => setTimeout(r, 100));
    }
  async function draw(i, cover = false) {
    if (errors.length) throw Error(errors.join("\n"));
    const plate = "cycles/" + String(i).padStart(4, "0") + ".png";
    const { data, lines } = await page.evaluate(
      async ([t, c, image]) => {
        window.frameText = [];
        const data = image && window.composite
          ? await window.composite(image, t, "cover")
          : await window.draw(t, c);
        return { data, lines: window.frameText };
      },
      [i / 30, cover, cover && fs.existsSync(plate) ? plate : null],
    );
    checkText(lines, cover ? `cover ${i}` : i);
    if (errors.length) throw Error(errors.join("\n"));
    if (!data.startsWith("data:image/jpeg;base64,"))
      throw Error("Expected a JPEG frame");
    return Buffer.from(data.split(",")[1], "base64");
  }
  if (check || !args.length) {
    const start = await draw(0);
    await draw(frames - 1);
    if (!start.equals(await draw(frames)))
      throw Error("Scene differs across the loop boundary");
    console.log("Loop frames match");
  }
  if (compare) {
    fs.mkdirSync("review/covers", { recursive: true });
    const rows = [];
    function addRow(label, src) {
      const previews = [320, 240, 180].map(h =>
        `<img alt="${label}" src="${src}" width="180" height="${h}">`
      ).join("");
      rows.push(`<section><strong>${label}</strong><a href="${src}">${previews}</a></section>`);
    }
    if (fs.existsSync("review/reference.jpg"))
      addRow("Style reference · Bolivia V6", "reference.jpg");
    for (const i of new Set(selected)) {
      const src = `covers/${i}.jpg`;
      fs.writeFileSync(`review/${src}`, await draw(i, true));
      addRow(`Frame ${i} · ${(i / 30).toFixed(2)}s`, src);
    }
    fs.writeFileSync("review/covers.html", `<!doctype html><meta charset="utf-8">
      <title>Reel covers</title><style>
      body{background:#171717;color:white;font:16px system-ui;margin:24px}
      section,a{display:flex;align-items:center;gap:16px}section{margin-bottom:16px}
      strong{width:170px}img{display:block;object-fit:cover}
      </style><h1>Full · 3:4 · Square</h1>${rows.join("")}`);
    console.log("Review candidates in review/covers.html");
  } else if (!check || selected.length) {
    fs.writeFileSync("Cover.jpg", await draw(coverFrame, true));
  }
  if (!compare && !coverOnly && (!check || selected.length)) {
    fs.mkdirSync("frames", { recursive: true });
    for (const i of selected.length
      ? selected
      : Array.from({ length: frames }, (_, i) => i)) {
      fs.writeFileSync(
        "frames/" + String(i).padStart(4, "0") + ".jpg",
        await draw(i),
      );
      if (i % 60 === 0) console.log(i, frames);
    }
  }
} finally {
  // Chrome sometimes never confirms that it closed.
  await Promise.race([browser.close(), new Promise((r) => setTimeout(r, 4000))]);
}
process.exit(0);
