import { APP_STORE_URL, PLAY_SHARE_URL } from "./links.js";

const PREVIEW_BOT = /bot|crawl|spider|preview|facebookexternalhit|whatsapp/i;

/** The store for a phone we're sure about. Anything else, link preview bots included, gets the page. */
export function storeFor(userAgent) {
  if (PREVIEW_BOT.test(userAgent)) return null;
  if (/iPhone|iPod/.test(userAgent)) return APP_STORE_URL;
  if (/Android/.test(userAgent)) return PLAY_SHARE_URL;
  return null;
}

export default {
  async fetch(request, env) {
    const store = storeFor(request.headers.get("User-Agent") ?? "");
    if (!store) return env.ASSETS.fetch(request);
    return new Response(null, {
      status: 302,
      headers: { Location: store, "Cache-Control": "no-store", Vary: "User-Agent" },
    });
  },
};
