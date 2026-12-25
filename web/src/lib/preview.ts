import { shadowPixels } from "../scripts/globe-light";
// The card chats show for a link to the site (/preview.jpg): the hero globe,
// drawn the way the page draws it, on the page's paper. sharp renders SVG
// without CSS variables or web paths, so everything is inlined.
import { join } from "node:path";
import { geoOrthographic, geoPath } from "d3-geo";
import sharp from "sharp";
import { REPO } from "./repo";
import { worldForWeb } from "./world";

const SIZE = 560;
const ROTATE: [number, number] = [-10, -32];
const VISITED = ["NO", "SE", "DK", "GB", "FR", "ES", "IT", "DE", "NL", "GR", "PT", "CH", "AT", "IE", "BE", "CZ", "TR", "IN", "JP", "AE", "US"];
const WISHLIST = ["IS", "MA", "PE", "KE", "NZ"];
const PAPER = "#FAF5ED", VISITED_FILL = "#F2F013", WISHLIST_FILL = "#9966CC";

const orthographic = (s: number) => geoOrthographic().rotate(ROTATE).translate([s / 2, s / 2]).scale(s / 2).clipAngle(90);

/** A texture from shared/data/textures projected onto the globe, as raw pixels. */
async function project(file: string, channels: 1 | 3, px: number, width: number) {
  const height = width / 2;
  const src = await sharp(join(REPO, "shared/data/textures", file))
    .resize(width, height, { fit: "fill" })
    .toColourspace(channels === 1 ? "b-w" : "srgb")
    .raw()
    .toBuffer();
  const projection = orthographic(px);
  const out = Buffer.alloc(px * px * channels, 128);
  for (let y = 0; y < px; y++) {
    for (let x = 0; x < px; x++) {
      if (Math.hypot(x + 0.5 - px / 2, y + 0.5 - px / 2) > px / 2) continue;
      const lonLat = projection.invert!([x + 0.5, y + 0.5]);
      if (!lonLat) continue;
      const u = ((lonLat[0] + 180) / 360) * width - 0.5;
      const v = Math.min(Math.max(((90 - lonLat[1]) / 180) * height - 0.5, 0), height - 1);
      const x0 = Math.floor(u), y0 = Math.floor(v), fx = u - x0, fy = v - y0;
      const xa = (x0 + width) % width, xb = (x0 + 1 + width) % width, yb = Math.min(y0 + 1, height - 1);
      for (let c = 0; c < channels; c++) {
        const at = (xx: number, yy: number) => src[(yy * width + xx) * channels + c];
        const top = at(xa, y0) * (1 - fx) + at(xb, y0) * fx;
        const bottom = at(xa, yb) * (1 - fx) + at(xb, yb) * fx;
        out[(y * px + x) * channels + c] = Math.round(top * (1 - fy) + bottom * fy);
      }
    }
  }
  return (await sharp(out, { raw: { width: px, height: px, channels } }).png().toBuffer()).toString("base64");
}

/** The globe as an SVG `size` px wide, with the sample countries marked or, like the live globe's first frame, none. */
async function globeSvg(size: number, { marked, textureWidth }: { marked: boolean; textureWidth: number }) {
  const path = geoPath(orthographic(SIZE)).digits(1).pointRadius(marked ? 2.2 : 3);
  const px = Math.max(size, SIZE * 2);
  const [earth, relief] = await Promise.all([project("earth_texture.jpg", 3, px, textureWidth), project("relief.png", 1, px, textureWidth)]);
  const shadow = (await sharp(shadowPixels(px), { raw: { width: px, height: px, channels: 4 } })
    .png().toBuffer()).toString("base64");
  const countries = worldForWeb().features.map((f: any) => ({ id: f.id, dot: f.geometry.type === "Point", d: path(f.geometry) })).filter((c: any) => c.d);
  const dots = marked ? [] : countries.filter((c: any) => c.dot);
  const outlined = countries.filter((c: any) => !dots.includes(c));
  const fillOf = (id: string) => (!marked ? null : VISITED.includes(id) ? VISITED_FILL : WISHLIST.includes(id) ? WISHLIST_FILL : null);
  const fills = countries.filter((c: any) => fillOf(c.id)).map((c: any) => `<path fill="${fillOf(c.id)}" d="${c.d}"/>`).join("");
  const sphere = path({ type: "Sphere" });
  const image = (data: string, extra = "") => `<image href="data:image/png;base64,${data}" width="${SIZE}" height="${SIZE}"${extra}/>`;
  return Buffer.from(`<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 ${SIZE} ${SIZE}">
<defs><clipPath id="sphere"><path d="${sphere}"/></clipPath></defs>
<g clip-path="url(#sphere)">${image(earth)}${fills}${image(shadow)}${image(relief, ' style="mix-blend-mode:hard-light"')}</g>
<path fill="none" stroke="rgba(26,26,31,.7)" stroke-width=".6" d="${outlined.map((c: any) => c.d).join("")}"/>
<path fill="#FFFDF9" stroke="#1A1A1F" stroke-width="1.2" d="${dots.map((c: any) => c.d).join("")}"/>
</svg>`);
}

export async function previewJpeg(): Promise<Buffer> {
  const svg = await globeSvg(SIZE, { marked: true, textureWidth: 2048 });
  return sharp({ create: { width: 1200, height: 630, channels: 3, background: PAPER } })
    .composite([{ input: svg, gravity: "centre" }])
    .jpeg({ quality: 85 })
    .toBuffer();
}

/** What the homepage shows until the live globe has loaded: the same view, sharp on high-density screens. */
export async function globeStill(): Promise<Buffer> {
  return sharp(await globeSvg(1200, { marked: false, textureWidth: 4096 })).webp({ quality: 82 }).toBuffer();
}
