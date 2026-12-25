import type { APIRoute } from "astro";
import { destinations } from "../lib/journey";
import { highlights } from "../lib/world";

export const GET: APIRoute = () => {
  const places = highlights();
  return Response.json(Object.fromEntries(destinations().map((scene) => [scene.code, { ...scene, ...places[scene.code] }])));
};
