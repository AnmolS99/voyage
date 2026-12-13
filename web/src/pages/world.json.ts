import type { APIRoute } from "astro";
import { worldForWeb } from "../lib/world";

export const GET: APIRoute = () => new Response(JSON.stringify(worldForWeb()));
