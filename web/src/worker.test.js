import assert from "node:assert/strict";
import { test } from "node:test";
import { APP_STORE_URL, PLAY_SHARE_URL } from "./links.js";
import { storeFor } from "./worker.js";

const IPHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko)";
const ANDROID = "Mozilla/5.0 (Linux; Android 16; Pixel 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36";

const cases = {
  "iPhone Safari": [`${IPHONE} Version/18.5 Mobile/15E148 Safari/604.1`, APP_STORE_URL],
  "Instagram's browser on iPhone": [`${IPHONE} Mobile/15E148 Instagram 390.0.0`, APP_STORE_URL],
  "Android Chrome": [ANDROID, PLAY_SHARE_URL],
  "Facebook's browser on Android": [`${ANDROID} [FB_IAB/FB4A;FBAV/500.0.0;]`, PLAY_SHARE_URL],
  "Mac, and iPad posing as one": ["Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Version/18.5 Safari/605.1.15", null],
  "Windows": ["Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/140.0.0.0 Safari/537.36", null],
  "iMessage preview": ["Mozilla/5.0 (Macintosh; Intel Mac OS X 10_11_1) AppleWebKit/601.2.4 Safari/601.2.4 facebookexternalhit/1.1 Facebot Twitterbot/1.0", null],
  "WhatsApp preview": ["WhatsApp/2.25.10.71 A", null],
  "Slack preview": ["Slackbot-LinkExpanding 1.0 (+https://api.slack.com/robots)", null],
  "Googlebot on a phone": [`${ANDROID} (compatible; Googlebot/2.1; +http://www.google.com/bot.html)`, null],
  "no user agent": ["", null],
};

for (const [name, [userAgent, store]] of Object.entries(cases)) {
  test(name, () => assert.equal(storeFor(userAgent), store));
}
