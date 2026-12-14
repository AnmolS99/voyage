import type { APIRoute } from "astro";
import { previewJpeg } from "../lib/preview";

export const GET: APIRoute = async () => new Response(new Uint8Array(await previewJpeg()));
