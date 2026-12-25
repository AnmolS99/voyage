import type { APIRoute } from "astro";
import { globeStill } from "../lib/preview";

export const GET: APIRoute = async () => new Response(new Uint8Array(await globeStill()), { headers: { "Content-Type": "image/webp" } });
