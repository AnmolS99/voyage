import type { APIRoute } from "astro";
import { destinations } from "../lib/journey";

export const GET: APIRoute = () => Response.json(destinations());
