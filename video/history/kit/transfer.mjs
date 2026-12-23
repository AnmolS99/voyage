import puppeteer from "puppeteer-core";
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
  await page.waitForFunction("window.snapshot!==undefined");
  fs.mkdirSync("cache", { recursive: true });
  let setup = true;
  for (const i of process.argv.slice(2).map(Number)) {
    const { data, meta } = await page.evaluate(
      (i, setup) => window.snapshot(i, setup),
      i,
      setup,
    );
    for (const [l, b] of Object.entries(data))
      fs.writeFileSync(
        "cache/" + (l === "cast" ? i : l) + ".bin",
        Buffer.from(b, "base64"),
      );
    fs.writeFileSync("cache/" + i + ".json", JSON.stringify(meta));
    if (setup || !(i % 30)) console.log(i, meta.materials);
    setup = false;
  }
} finally {
  await browser.close();
}
