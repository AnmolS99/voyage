import puppeteer from "puppeteer-core";
import { checkText } from "./text-review.mjs";
import fs from "node:fs";
const browser = await puppeteer.launch({
  executablePath:
    process.env.CHROME ||
    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
  args: ["--allow-file-access-from-files", "--enable-gpu"],
});
try {
  const page = await browser.newPage();
  page.on("pageerror", (e) => console.error(e));
  await page.goto(new URL("index.html", import.meta.url).href);
  await page.waitForFunction('typeof window.composite==="function"');
  const args = process.argv.slice(2).map(Number);
  const ids = args.length
    ? args
    : Array.from(
        { length: JSON.parse(fs.readFileSync("episode.json")).frames },
        (_, i) => i,
      ).filter(
        (i) => !fs.existsSync("frames/" + String(i).padStart(4, "0") + ".png"),
      );
  fs.mkdirSync("frames", { recursive: true });
  for (const i of ids) {
    const id = String(i).padStart(4, "0");
    const [data, lines] = await page.evaluate(
      async ([i, path]) => {
        window.frameText = [];
        const composite = await window.composite(path, i / 30);
        return [composite, window.frameText];
      },
      [i, "cycles/" + id + ".png"],
    );
    checkText(lines, i);
    fs.writeFileSync(
      "frames/" + id + ".png",
      Buffer.from(data.split(",")[1], "base64"),
    );
    if (i % 60 === 0) console.log(i);
  }
} finally {
  await browser.close();
}
