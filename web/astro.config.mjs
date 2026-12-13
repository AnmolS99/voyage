// A static site: `astro build` writes dist/, which wrangler.jsonc serves as
// Workers static assets. Pages are written as files (privacy.html, not
// privacy/index.html), so /privacy and /daily keep their old addresses.
import { defineConfig } from "astro/config";
import { SITE_URL } from "./src/links.js";

export default defineConfig({
  site: SITE_URL,
  output: "static",
  outDir: "./dist",
  trailingSlash: "never",
  build: { format: "file", inlineStylesheets: "never" },
  // The fonts, icon, textures and Journey art are read straight from the repo
  // (shared/data, the iOS asset catalog), never copied into web/.
  vite: { server: { fs: { allow: [".."] } } },
});
