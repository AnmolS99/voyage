export type Destination = {
  code: string;
  name: string;
  place: string;
  continent: string;
  capital?: string;
  day: boolean;
  night: boolean;
};
export type Light = "day" | "night";

// Count calendar dates, not elapsed local hours. A prime stride spreads neighbouring
// country codes across the cycle and visits each of the 207 destinations once.
export function journeyFor(day: string, scenes: Destination[]) {
  const date = Date.parse(day + "T00:00:00Z") / 86_400_000;
  const step = scenes.length % 79 === 0 ? 1 : 79;
  return scenes[((date * step) % scenes.length + scenes.length) % scenes.length];
}

export async function loadPainting(scene: Destination, preferred: Light, load: (src: string) => Promise<void>) {
  const times: Light[] = preferred === "day" ? ["day", "night"] : ["night", "day"];
  for (const time of times) {
    if (!scene[time]) continue;
    const src = `/journey/${scene.code}_${time}.webp`;
    try {
      await load(src);
      return { src, time };
    } catch {
      // Keep the destination even if only the other painting is available.
    }
  }
  return null;
}
