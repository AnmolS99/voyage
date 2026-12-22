import { journeyFor, loadPainting, type Destination } from "../journey";
import { earnedPostcard, postcardText, type Postcard } from "./postcard";
import type { dailySummary } from "./home";

let scenes: Promise<Destination[]> | undefined;

async function destination(day: string) {
  scenes ??= fetch("/journey.json").then(response => response.json()).catch(error => {
    scenes = undefined;
    throw error;
  });
  return journeyFor(day, await scenes);
}

export function updatePostcard(day: string, summary: ReturnType<typeof dailySummary>) {
  const card = earnedPostcard(day, summary);
  const slots = document.querySelectorAll<HTMLElement>(".card-slot");
  const template = document.querySelector<HTMLTemplateElement>("#postcard-invitation")!;
  for (const slot of slots) {
    if (!card) {
      slot.replaceChildren();
      continue;
    }
    if (!slot.childElementCount) slot.append(template.content.cloneNode(true));
    slot.querySelector("button")!.onclick = () => openPostcard(card);
  }
  if (card && !scenes) {
    destination(day).then(scene => {
      const time = scene.day ? "day" : "night";
      document.getElementById("daily")!.style.setProperty("--stamp", `url("/journey/${scene.code}_${time}.webp")`);
    }).catch(() => { /* Keep the plain stamp until the preview retries. */ });
  }
}

async function openPostcard(card: Postcard) {
  const dialog = document.querySelector<HTMLDialogElement>("#postcard-preview")!;
  const stage = dialog.querySelector<HTMLElement>(".floating-card")!;
  const canvas = stage.querySelector("canvas")!;
  const share = dialog.querySelector<HTMLButtonElement>("#share-card")!;
  const save = dialog.querySelector<HTMLAnchorElement>("#save-card")!;
  const copy = dialog.querySelector<HTMLButtonElement>("#copy-card")!;
  const fallback = dialog.querySelector("textarea")!;
  const status = dialog.querySelector<HTMLElement>("[role=status]")!;
  let text = postcardText(card);
  let file: File | undefined;
  let closed = false;
  let settle: (() => void) | undefined;
  stage.hidden = fallback.hidden = save.hidden = share.hidden = copy.disabled = true;
  status.textContent = "Preparing your postcard…";
  dialog.onclose = () => {
    closed = true;
    settle?.();
    if (save.href) URL.revokeObjectURL(save.href);
    save.removeAttribute("href");
    file = undefined;
  };
  dialog.querySelector<HTMLButtonElement>(".close-card")!.onclick = () => dialog.close();
  dialog.showModal();

  copy.onclick = async () => {
    try {
      await navigator.clipboard.writeText(text);
      status.textContent = "Copied to clipboard.";
    } catch {
      fallback.hidden = false;
      fallback.value = text;
      fallback.select();
      status.textContent = "Select and copy your results.";
    }
  };
  share.onclick = async () => {
    try {
      await navigator.share(file ? { files: [file] } : { text });
    } catch (error) {
      if ((error as Error).name !== "AbortError") status.textContent = "Sharing failed. Try downloading or copying the text.";
    }
  };
  try {
    const scene = await destination(card.day);
    if (closed) return;
    text = postcardText(card, scene);
    const art = new Image();
    const painting = await loadPainting(scene, "day", async src => {
      art.src = src;
      await art.decode();
    });
    if (!painting) throw new Error("Painting unavailable");
    const { drawPostcard, postcardFonts } = await import("./postcard-image");
    const { floatPostcard } = await import("./postcard-float");
    await postcardFonts();
    if (closed) return;
    canvas.setAttribute("aria-label", text);
    drawPostcard(canvas, card, scene, art);
    stage.hidden = false;
    settle = floatPostcard(stage);
    status.textContent = "";
    canvas.toBlob(blob => {
      if (closed) return;
      if (!blob) {
        status.textContent = "Image unavailable. Copy the text instead.";
        return;
      }
      save.download = `voyage-${card.day}-portrait.png`;
      save.href = URL.createObjectURL(blob);
      save.hidden = false;
      const png = new File([blob], save.download, { type: blob.type });
      if (navigator.canShare?.({ files: [png] })) file = png;
      share.hidden = !navigator.share;
      share.textContent = file ? "Share" : "Share text";
    }, "image/png");
  } catch {
    if (closed) return;
    settle?.();
    stage.hidden = true;
    fallback.value = text;
    fallback.hidden = false;
    status.textContent = "Image unavailable. You can still share your results.";
    share.hidden = !navigator.share;
    share.textContent = "Share text";
  } finally {
    if (!closed) copy.disabled = false;
  }
}
