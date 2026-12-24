import type { APIRoute } from "astro";
import { join } from "node:path";
import sharp from "sharp";
import { REPO } from "../lib/repo";

const ICONS = join(REPO, "ios/voyage/Assets.xcassets/AppIcon.appiconset");
const ICO_SIZE = 48;

const png = (source: string, size: number) => sharp(join(ICONS, source)).resize(size).png().toBuffer();

function ico(image: Buffer) {
  const header = Buffer.alloc(22);
  header.writeUInt16LE(1, 2); // type: icon
  header.writeUInt16LE(1, 4); // image count
  header.writeUInt8(ICO_SIZE, 6);
  header.writeUInt8(ICO_SIZE, 7);
  header.writeUInt16LE(1, 10); // color planes
  header.writeUInt16LE(32, 12); // bits per pixel
  header.writeUInt32LE(image.length, 14);
  header.writeUInt32LE(header.length, 18);
  return Buffer.concat([header, image]);
}

const favicons: Record<string, { type: string; render: () => Promise<Buffer> }> = {
  "favicon.ico": { type: "image/x-icon", render: async () => ico(await png("voyage_icon.png", ICO_SIZE)) },
  "favicon.png": { type: "image/png", render: () => png("voyage_icon.png", 96) },
  "favicon-dark.png": { type: "image/png", render: () => png("voyage_icon_dark.png", 96) },
};

export const getStaticPaths = () => Object.keys(favicons).map((favicon) => ({ params: { favicon } }));

export const GET: APIRoute = async ({ params }) => {
  const { type, render } = favicons[params.favicon!];
  return new Response(new Uint8Array(await render()), { headers: { "Content-Type": type } });
};
