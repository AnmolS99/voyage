import puppeteer from "puppeteer-core";

export async function withPage(run) {
  const browser = await puppeteer.launch({ executablePath: process.env.CHROME || "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", args: ["--allow-file-access-from-files"] });
  try {
    return await run(await browser.newPage());
  } finally {
    await browser.close();
  }
}

export async function compose(page, html, path) {
  await page.setViewport({ width: 2000, height: 1200 });
  await page.goto(new URL("blank.html", import.meta.url).href);
  await page.evaluate(async (h) => {
    document.body.innerHTML = `<main style="display:inline-block">${h}</main>`;
    await Promise.all([...document.images].map((m) => m.decode()));
  }, html);
  await (await page.$("main")).screenshot({ path, type: "jpeg", quality: 90 });
}
