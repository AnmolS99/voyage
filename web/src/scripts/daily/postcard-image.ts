import { cover, fitSize, playURL, type Postcard } from "./postcard";
import type { Destination } from "../journey";

const LOOKS = {
  light: { paper: "#FAF5ED", footer: "#F2E8DE", line: "#E6DAD0", ink: "#33261A", muted: "#66594C", accent: "#88401F" },
  dark: { paper: "#333340", footer: "#40404C", line: "#40404C", ink: "#FFFFFF", muted: "#B2B2BF", accent: "#D98C59" },
};

export async function postcardFonts() {
  await Promise.all([
    document.fonts.load('500 76px "Newsreader"'),
    document.fonts.load('600 36px "Schibsted Grotesk"'),
    document.fonts.load('400 32px "Schibsted Grotesk"'),
  ]);
}

export function drawPostcard(canvas: HTMLCanvasElement, card: Postcard, scene: Destination, art: HTMLImageElement, dark: boolean) {
  const { paper, footer, line, ink, muted, accent } = LOOKS[dark ? "dark" : "light"];
  const ctx = canvas.getContext("2d")!;
  const { width, height } = canvas;
  const edge = 58, horizon = height - 580;
  const text = (value: string, x: number, y: number, width: number, size: number,
                color = ink, align: CanvasTextAlign = "left", font = '600 SIZEpx "Schibsted Grotesk"') => {
    ctx.fillStyle = color;
    ctx.textAlign = align;
    ctx.font = font.replace("SIZE", String(size));
    const fitted = fitSize(size, width, ctx.measureText(value).width);
    if (fitted < size) ctx.font = font.replace("SIZE", String(fitted));
    ctx.fillText(value, x, y, width);
  };

  ctx.fillStyle = paper;
  ctx.fillRect(0, 0, width, height);
  const { x, y, w, h } = cover(art.naturalWidth, art.naturalHeight, width, horizon);
  ctx.drawImage(art, x, y, w, h, 0, 0, width, horizon);
  const shade = ctx.createLinearGradient(0, horizon - 330, 0, horizon);
  shade.addColorStop(0, "rgba(12,15,30,0)");
  shade.addColorStop(1, "rgba(12,15,30,.88)");
  ctx.fillStyle = shade;
  ctx.fillRect(0, horizon - 330, width, 330);
  text(scene.name, edge, horizon - 102, width - edge * 2, 98, "#fff", "left", '500 SIZEpx "Newsreader"');
  text(scene.place, edge, horizon - 46, width - edge * 2, 36, "#fff");

  text("DAILY  /  3 OF 3", edge, horizon + 68, 410, 31, accent);
  text(card.date, width - edge, horizon + 68, 520, 32, muted, "right");
  for (const [index, row] of card.rows.entries()) {
    const top = horizon + 104 + index * 119;
    ctx.fillStyle = line;
    ctx.fillRect(edge, top, width - edge * 2, 2);
    text(row.name, edge, top + 51, 635, 38);
    text(row.score, edge, top + 94, 635, 33, muted, "left", '400 SIZEpx "Schibsted Grotesk"');
    text(row.streak, width - edge, top + 72, 300, 30, row.streak === "No streak" ? muted : accent, "right");
  }

  ctx.fillStyle = footer;
  ctx.fillRect(0, height - 112, width, 112);
  const mark = document.querySelector<SVGPathElement>(".voyage-wordmark path")!;
  const box = mark.ownerSVGElement!.viewBox.baseVal;
  const scale = 204 / box.width;
  ctx.save();
  ctx.translate(edge - box.x * scale, height - 56 - (box.y + box.height / 2) * scale);
  ctx.scale(scale, scale);
  ctx.fillStyle = ink;
  ctx.fill(new Path2D(mark.getAttribute("d")!));
  ctx.restore();
  text(playURL.replace("https://", ""), width - edge, height - 44, 600, 32, muted, "right");
}
