import type { ImageMetadata } from "astro";
// The Journey headers the site shows, straight from shared/data/journey so it
// never keeps its own copy. Listed one by one: a glob would put all 400+ of
// them in the build.
import NO_day from "../../../shared/data/journey/NO_day.webp";
import NO_night from "../../../shared/data/journey/NO_night.webp";
import JP_day from "../../../shared/data/journey/JP_day.webp";
import JP_night from "../../../shared/data/journey/JP_night.webp";
import PE_day from "../../../shared/data/journey/PE_day.webp";
import PE_night from "../../../shared/data/journey/PE_night.webp";
import MA_day from "../../../shared/data/journey/MA_day.webp";
import MA_night from "../../../shared/data/journey/MA_night.webp";
import IS_day from "../../../shared/data/journey/IS_day.webp";
import IS_night from "../../../shared/data/journey/IS_night.webp";
import IT_day from "../../../shared/data/journey/IT_day.webp";
import IT_night from "../../../shared/data/journey/IT_night.webp";
import KE_day from "../../../shared/data/journey/KE_day.webp";
import KE_night from "../../../shared/data/journey/KE_night.webp";
import NZ_day from "../../../shared/data/journey/NZ_day.webp";
import NZ_night from "../../../shared/data/journey/NZ_night.webp";
import MX_day from "../../../shared/data/journey/MX_day.webp";
import MX_night from "../../../shared/data/journey/MX_night.webp";
import IN_day from "../../../shared/data/journey/IN_day.webp";
import IN_night from "../../../shared/data/journey/IN_night.webp";

const ART: Record<string, ImageMetadata> = { NO_day, NO_night, JP_day, JP_night, PE_day, PE_night, MA_day, MA_night, IS_day, IS_night, IT_day, IT_night, KE_day, KE_night, NZ_day, NZ_night, MX_day, MX_night, IN_day, IN_night };

export function journeyArt(code: string, time: "day" | "night"): ImageMetadata {
  const image = ART[`${code}_${time}`];
  if (!image) throw new Error(`Import ${code}_${time}.webp in src/lib/journey.ts to use it`);
  return image;
}
