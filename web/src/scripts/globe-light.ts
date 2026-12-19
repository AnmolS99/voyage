// Project the native camera's unit sphere (eye at z=4) onto d3's disc.
// Canvas can only darken the encoded pixels, so approximate the sRGB scale.
export function shadowAlpha(x: number, y: number) {
  const d = x * x + y * y;
  if (d > 1) return 0;
  const depth = 15 / (4 + Math.sqrt(1 - d));
  const incidence = ((x + y) * depth / Math.sqrt(15) + 2 * (4 - depth)) / Math.sqrt(6);
  const light = 0.08 + 0.8 * Math.max(0, incidence);
  return Math.round(255 * (1 - light ** (1 / 2.2)));
}

export function shadowPixels(size: number) {
  const data = new Uint8ClampedArray(size * size * 4);
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      data[(y * size + x) * 4 + 3] = shadowAlpha((2 * x + 1) / size - 1, 1 - (2 * y + 1) / size);
    }
  }
  return data;
}

let shadow: HTMLCanvasElement | undefined;

export function shadeGlobe(ctx: CanvasRenderingContext2D, [x, y]: number[], radius: number) {
  if (!shadow) {
    shadow = document.createElement("canvas");
    shadow.width = shadow.height = 512;
    shadow.getContext("2d")!.putImageData(new ImageData(shadowPixels(512), 512), 0, 0);
  }
  ctx.drawImage(shadow, x - radius, y - radius, radius * 2, radius * 2);
}
