const FULL_SIZE = 40, SMALLEST_SINGLE_LINE = 30, TWO_LINE_SIZE = 30;
const floorToHalf = (size: number) => Math.floor(size * 2) / 2;

/** The apps' `JourneyTitle.fit`: one line down to 30px, then the two most even lines. */
export function fitTitle(name: string, width: number, widthAtFullSize: (text: string) => number) {
  const oneLine = floorToHalf(Math.min(FULL_SIZE, (FULL_SIZE * width) / widthAtFullSize(name)));
  const words = name.split(" ");
  if (oneLine >= SMALLEST_SINGLE_LINE || words.length < 2) return { size: oneLine, lines: [name] };
  const [best] = words.slice(1)
    .map((_, i) => [words.slice(0, i + 1).join(" "), words.slice(i + 1).join(" ")])
    .map((lines) => ({ lines, wider: Math.max(...lines.map(widthAtFullSize)) }))
    .sort((a, b) => a.wider - b.wider);
  return { size: floorToHalf(Math.min(TWO_LINE_SIZE, (FULL_SIZE * width) / best.wider)), lines: best.lines };
}
