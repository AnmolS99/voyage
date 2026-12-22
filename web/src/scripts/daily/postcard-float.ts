import { postcardLight, PostcardMotion } from "./postcard-motion";

const PERSPECTIVE = 3;
const px = (value: number) => `${value.toFixed(2)}px`;

/** Floats the sheet inside a stage that stays put, so its resting place can always be measured. */
export function floatPostcard(stage: HTMLElement) {
  const motion = new PostcardMotion(matchMedia("(prefers-reduced-motion: reduce)").matches);
  const part = (name: string) => stage.querySelector<HTMLElement>(`.${name}`)!;
  const sheet = part("sheet"), sheen = part("sheen"), shade = part("shade");
  const contactShadow = part("contact-shadow"), castShadow = part("cast-shadow");
  const listeners = new AbortController();
  const { signal } = listeners;
  let held: number | null = null;
  let frame = 0;
  let last = performance.now();

  const locate = (event: PointerEvent) => {
    const box = stage.getBoundingClientRect();
    return {
      x: (event.clientX - box.left - box.width / 2) / box.width,
      y: (event.clientY - box.top - box.height / 2) / box.width,
    };
  };

  sheet.addEventListener("pointerdown", event => {
    if (held !== null || event.button !== 0) return;
    held = event.pointerId;
    sheet.setPointerCapture(held);
    const { x, y } = locate(event);
    motion.lean(0, 0);
    motion.grab(x, y);
  }, { signal });
  sheet.addEventListener("pointermove", event => {
    if (event.pointerId !== held) return;
    const { x, y } = locate(event);
    motion.drag(x, y);
  }, { signal });
  sheet.addEventListener("lostpointercapture", event => {
    if (event.pointerId !== held) return;
    held = null;
    motion.release();
  }, { signal });
  document.addEventListener("pointermove", event => {
    if (event.pointerType !== "mouse" || held !== null) return;
    const { x, y } = locate(event);
    motion.lean(x, y);
  }, { signal });
  document.documentElement.addEventListener("pointerleave", () => motion.lean(0, 0), { signal });

  const paint = () => {
    const { pose } = motion;
    const width = stage.clientWidth;
    const { contact, cast, sheen: glow, shade: dim } = postcardLight(pose);
    const move = (x: number, y: number) => `translate(${px(x * width)},${px(y * width)})`;

    sheet.style.transform = `${move(pose.x, pose.y)} perspective(${px(PERSPECTIVE * width)}) `
      + `translateZ(${px(pose.z * width)}) rotateX(${pose.pitch}rad) rotateY(${pose.yaw}rad) rotateZ(${pose.roll}rad)`;
    for (const [element, shadow] of [[contactShadow, contact], [castShadow, cast]] as const) {
      element.style.transform = `${move(shadow.x, shadow.y)} rotate(${pose.roll}rad) scale(${shadow.scaleX},${shadow.scaleY})`;
      element.style.opacity = `calc(var(--shadow) * ${shadow.opacity})`;
    }
    sheen.style.transform = move(glow.x, glow.y);
    sheen.style.opacity = String(glow.opacity);
    shade.style.opacity = String(dim);
  };
  const tick = (now: number) => {
    motion.advance(Math.max(0, now - last) / 1000);
    last = now;
    paint();
    frame = requestAnimationFrame(tick);
  };
  frame = requestAnimationFrame(tick);

  return () => {
    cancelAnimationFrame(frame);
    listeners.abort();
  };
}
