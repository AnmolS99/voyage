import { getImage } from "astro:assets";
import earthTexture from "../../../shared/data/textures/earth_texture.jpg";
import reliefTexture from "../../../shared/data/textures/relief.png";

export const earth = await getImage({ src: earthTexture, width: 4096, format: "webp", quality: 82 });
export const relief = await getImage({ src: reliefTexture, width: 4096, format: "webp", quality: 82 });
