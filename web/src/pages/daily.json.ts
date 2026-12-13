import type { APIRoute } from "astro";
import { dailyForWeb } from "../lib/world";

export const GET: APIRoute = () => new Response(JSON.stringify(dailyForWeb()));
