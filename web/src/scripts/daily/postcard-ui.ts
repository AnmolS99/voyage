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
  const sheet = stage.querySelector<HTMLElement>(".sheet")!;
  const look = dialog.querySelector<HTMLButtonElement>("#look-card")!;
  const share = dialog.querySelector<HTMLButtonElement>("#share-card")!;
  const save = dialog.querySelector<HTMLAnchorElement>("#save-card")!;
  const copy = dialog.querySelector<HTMLButtonElement>("#copy-card")!;
  const fallback = dialog.querySelector("textarea")!;
  const status = dialog.querySelector<HTMLElement>("[role=status]")!;
  const text = postcardText(card);
  let file: File | undefined;
  let closed = false;
  let settle: (() => void) | undefined;
  let shown: boolean | undefined;
  let latest = 0;
  stage.hidden = fallback.hidden = save.hidden = share.hidden = look.hidden = true;
  copy.textContent = "Copy text";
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

  const showText = (message: string) => {
    fallback.value = text;
    fallback.hidden = false;
    status.textContent = message;
  };
  const imageUnavailable = () => {
    showText("Image unavailable. You can still share your results.");
    share.hidden = !navigator.share;
  };
  copy.onclick = async () => {
    try {
      await navigator.clipboard.writeText(text);
      copy.textContent = "Copied";
    } catch {
      showText("Select and copy your results.");
      fallback.select();
    }
  };
  share.onclick = async () => {
    try {
      await navigator.share(file ? { files: [file] } : { text });
    } catch (error) {
      if ((error as Error).name !== "AbortError") status.textContent = "Sharing failed. Try downloading or copying the text.";
    }
  };
  const show = async (dark: boolean) => {
    const request = ++latest;
    look.setAttribute("aria-pressed", String(dark));
    try {
      const [next, { floatPostcard }] = await Promise.all([renderPostcard(card, dark), import("./postcard-float")]);
      if (closed || request !== latest) return;
      next.canvas.setAttribute("aria-label", next.description);
      const current = sheet.querySelectorAll("canvas");
      current[current.length - 1].after(next.canvas);
      const drop = () => current.forEach(canvas => canvas.remove());
      if (settle) next.canvas.animate({ opacity: [0, 1] }, { duration: 200, easing: "ease" }).finished.then(drop, drop);
      else drop();
      if (save.href) URL.revokeObjectURL(save.href);
      save.download = `voyage-${card.day}-portrait${dark ? "-dark" : ""}.png`;
      save.href = URL.createObjectURL(next.blob);
      const png = new File([next.blob], save.download, { type: next.blob.type });
      file = navigator.canShare?.({ files: [png] }) ? png : undefined;
      stage.hidden = save.hidden = look.hidden = false;
      share.hidden = !navigator.share;
      status.textContent = "";
      shown = dark;
      settle ??= floatPostcard(stage);
    } catch {
      if (closed || request !== latest) return;
      if (shown === undefined) return imageUnavailable();
      look.setAttribute("aria-pressed", String(shown));
      status.textContent = "Couldn’t switch the postcard. Try again.";
    }
  };
  look.onclick = () => show(look.getAttribute("aria-pressed") !== "true");
  await show(document.documentElement.dataset.theme === "dark");
}

async function renderPostcard(card: Postcard, dark: boolean) {
  const scene = await destination(card.day);
  const art = new Image();
  const painting = await loadPainting(scene, dark ? "night" : "day", async src => {
    art.src = src;
    await art.decode();
  });
  if (!painting) throw new Error("Painting unavailable");
  const { drawPostcard, postcardFonts } = await import("./postcard-image");
  await postcardFonts();
  const canvas = document.createElement("canvas");
  canvas.width = 1080;
  canvas.height = 1350;
  canvas.setAttribute("role", "img");
  drawPostcard(canvas, card, scene, art, dark);
  const blob = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, "image/png"));
  if (!blob) throw new Error("Image unavailable");
  return { canvas, blob, description: `${scene.place}, ${scene.name}\n${postcardText(card)}` };
}
