import type { APIRoute } from "astro";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { destinations, journeyDir } from "../../lib/journey";

// The shared paintings are already compressed 1170 × 720 WebPs.
export const getStaticPaths = () => destinations().flatMap(scene =>
  (["day", "night"] as const).filter(time => scene[time]).map(time => ({
    params: { art: `${scene.code}_${time}` },
  }))
);

export const GET: APIRoute = ({ params }) => new Response(
  readFileSync(join(journeyDir, `${params.art}.webp`)),
  { headers: { "Content-Type": "image/webp" } }
);
