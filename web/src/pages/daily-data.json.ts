import type { APIRoute } from "astro";
import { dailyGameData } from "../lib/world";

export const GET: APIRoute = () => new Response(JSON.stringify(dailyGameData()));
