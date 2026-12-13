import { resolve } from "node:path";

/** The repo root. Builds run from web/ (npm run build), and bundling moves this file, so import.meta.url can't be used. */
export const REPO = resolve(process.cwd(), "..");
