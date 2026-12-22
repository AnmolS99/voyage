// node render.mjs [--final] [scene ...]   Drafts go to review/ with a strip on the slide colours. Finals go to art/.
import { spawn } from "node:child_process";
import fs from "node:fs";
import { compose, withPage } from "./browser.mjs";
import episode from "./episode.js";

const args = process.argv.slice(2), final = args.includes("--final");
const colours = { horizon: episode.cover.bg, sprite: "#d9c9b8", globe: episode.end.bg, ...Object.fromEntries(episode.clues.map((c) => [c.art, c.bg])) };
const named = args.filter((a) => a !== "--final"), scenes = named.length ? named : Object.keys(colours);
const missing = scenes.filter((s) => !fs.existsSync(`${s}.py`));
if (missing.length) throw Error(`No scene file for ${missing}`);
const folder = final ? "art" : "review";
fs.mkdirSync(folder, { recursive: true });
fs.mkdirSync("review", { recursive: true });

const render = (scene) => new Promise((done) => {
  const out = `${folder}/${scene}.png`, log = [], start = Date.now();
  fs.rmSync(out, { force: true });
  const child = spawn(process.env.BLENDER || "blender", ["-b", "--factory-startup", "-P", "make.py", "--", scene, final ? 200 : 20, final ? 100 : 50, out]);
  for (const s of [child.stdout, child.stderr]) s.on("data", (d) => log.push(d));
  child.on("error", (e) => log.push(e.message));
  child.on("close", () => {
    fs.writeFileSync(`review/${scene}.log`, log.join(""));
    const ok = fs.existsSync(out);
    console.log(scene, ok ? `${((Date.now() - start) / 1000).toFixed(0)}s` : `FAILED\n${log.join("").split("\n").slice(-15).join("\n")}`);
    done(ok);
  });
});

const queue = [...scenes], results = [];
await Promise.all([1, 2, 3].map(async () => {
  while (queue.length) results.push(await render(queue.shift()));
}));
if (results.includes(false)) process.exit(1);
await withPage((page) => compose(page, scenes.map((s) => `<img src="${folder}/${s}.png" style="width:480px;background:${colours[s] ?? "#d9c9b8"}">`).join(""), "review/strip.jpg"));
