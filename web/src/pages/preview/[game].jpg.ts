import type { APIRoute } from "astro";
import { join } from "node:path";
import opentype from "opentype.js";
import sharp from "sharp";
import { REPO } from "../../lib/repo";
import { dailyPreview } from "../../lib/daily-preview";
import { invitations } from "../../scripts/daily/home";
import { GAMES, S, type DailyGame } from "../../scripts/daily/strings";

export const getStaticPaths = () => GAMES.map((game) => ({ params: { game } }));

const fonts = join(REPO, "shared/data/fonts");
const title = opentype.loadSync(join(fonts, "Newsreader-Medium.ttf"));
const body = opentype.loadSync(join(fonts, "SchibstedGrotesk-SemiBold.ttf"));

export const GET: APIRoute = async ({ params }) => {
  const game = params.game as DailyGame;
  const { scene } = dailyPreview(game);
  const overlay = Buffer.from(`<svg width="1200" height="630" xmlns="http://www.w3.org/2000/svg">
    <defs><linearGradient id="wash">
      <stop stop-color="#FAF5ED"/><stop offset=".36" stop-color="#FAF5ED" stop-opacity=".97"/>
      <stop offset=".72" stop-color="#FAF5ED" stop-opacity="0"/>
    </linearGradient></defs>
    <rect width="1200" height="630" fill="url(#wash)"/>
    <g fill="#33261A">
      <path d="${body.getPath("Voyage Daily", 162, 187, 34).toPathData(2)}"/>
      <path d="${title.getPath(S.name(game), 72, 347, game === "shortest_route" ? 94 : 112).toPathData(2)}"/>
      <path d="${body.getPath(invitations[game], 76, 429, 38).toPathData(2)}"/>
    </g>
  </svg>`);
  const icon = await sharp(join(REPO, "ios/voyage/Assets.xcassets/AppIcon.appiconset/voyage_icon.png"))
    .resize(68).composite([{ input: Buffer.from('<svg width="68" height="68"><rect width="68" height="68" rx="16"/></svg>'), blend: "dest-in" }]).png().toBuffer();
  const jpeg = await sharp(join(REPO, "shared/data/journey", `${scene}_day.webp`))
    .resize(1200, 630)
    .composite([{ input: overlay }, { input: icon, left: 76, top: 140 }])
    .jpeg({ quality: 91 }).toBuffer();
  return new Response(new Uint8Array(jpeg), { headers: { "Content-Type": "image/jpeg" } });
};
