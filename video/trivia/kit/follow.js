import { ctx, ease, hold } from "./stage.js";
export function follow(t, start, line) {
  const alpha = hold(t, start, start + 2.02, 0.18);
  if (!alpha) return;
  window.frameText?.push("Follow voyage", line);
  ctx.save();
  ctx.globalAlpha = alpha;
  ctx.translate(540, 266 + (1 - alpha) * 10);
  ctx.fillStyle = "rgba(18,21,36,.83)";
  ctx.beginPath();
  ctx.roundRect(-340, -66, 680, 132, 32);
  ctx.fill();
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  ctx.font = "700 46px v";
  ctx.fillStyle = "#ffda38";
  ctx.fillText("Follow voyage", 0, -22);
  ctx.fillStyle = "#fffaf1";
  ctx.font = "700 37px v";
  ctx.fillText(line, 0, 26, 622);
  const trace = ease((t - start) / 0.47);
  ctx.strokeStyle = "#ffda38";
  ctx.lineWidth = 4;
  ctx.lineCap = "round";
  for (const i of [-1, 1]) {
    ctx.beginPath();
    ctx.moveTo(i * 188, -21);
    ctx.lineTo(i * (188 + 76 * trace), -21);
    ctx.stroke();
    ctx.beginPath();
    ctx.arc(i * (188 + 76 * trace), -21, 6, 0, Math.PI * 2);
    ctx.fillStyle = "#ffda38";
    ctx.fill();
  }
  ctx.restore();
}
