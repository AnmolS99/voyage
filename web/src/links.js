export const SITE_URL = "https://myvoyage.app";

// No country in the path, so the App Store opens in each visitor's own storefront.
export const APP_STORE_URL = "https://apps.apple.com/app/id6758411779";
export const PLAY_URL = "https://play.google.com/store/apps/details?id=com.anmol.voyage";

// Play Console reports installs by these tags. They say which link, never who.
const campaign = new URLSearchParams({ utm_source: "voyage", utm_medium: "share", utm_campaign: "daily-share" });
export const PLAY_SHARE_URL = `${PLAY_URL}&referrer=${encodeURIComponent(campaign)}`;

const PREVIEW_BOT = /bot|crawl|spider|preview|facebookexternalhit|whatsapp/i;

/** The store for a phone we're sure about: /daily's "get the app" banner. Anything else, link preview bots included, gets none. */
export function storeFor(userAgent) {
  if (PREVIEW_BOT.test(userAgent)) return null;
  if (/iPhone|iPod/.test(userAgent)) return APP_STORE_URL;
  if (/Android/.test(userAgent)) return PLAY_SHARE_URL;
  return null;
}
