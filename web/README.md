# voyage website

The marketing site and privacy policy, served by Cloudflare Workers. It's a
static [Astro](https://astro.build) site: `astro build` writes `dist/`, and the
Worker serves it as static assets. Whatever the apps also have comes straight
from the repo at build time and is never copied into `web/`:

| On the site                 | Comes from                                                    |
| --------------------------- | ------------------------------------------------------------- |
| `/privacy`                  | `PRIVACY.md` at the repo root (the only copy of the policy)   |
| Hero globe                  | `/world.json`, made from `shared/data/world.geojson` (simplified as one topology), and `shared/data/textures/` (`earth_texture.jpg` with `relief.png` hard-lit over it, as in the apps with Terrain on) |
| Daily games practice rounds | `/daily.json`, made from `shared/data/neighbors.json` and `border_distances.json` |
| Journey scenes              | `shared/data/journey/` (listed in `src/lib/journey.ts`)        |
| Phone screens               | `src/assets/screens/`: the raw 1.14.0 captures from the store screenshots in Figma (section 1.14.0, `screen:*`) |
| Fonts                       | `shared/data/fonts/`                                          |
| Icon                        | `ios/voyage/Assets.xcassets/AppIcon.appiconset/`              |
| Link preview `/preview.jpg` | Drawn at build time from the same globe data and textures     |
| Colors                      | Mirrored by hand from `ios/voyage/ColorPalette.swift` in `src/styles/global.css` |

`src/pages/` has one file per address. The home page is built from the sections
in `src/components/`, and the scripts that run in the browser (the globes and
the games) are in `src/scripts/`. `public/` is copied as is (Cloudflare's
`_headers` and `.well-known/`). The site's address and the store links are
constants in `src/links.js`. Light and dark follow the visitor's system setting.

## The shared link: `/daily`

The daily games' share text ends with a link to `/daily`, and whoever opens it can
be on any device. `src/worker.js` runs for that path only: iPhones go to the App
Store and Android phones to Google Play. Everything else, including the bots that
fetch link previews for chats, gets the `/daily` page with both badges. Links
already sent can't be changed, so `/daily` has to keep working.

Where voyage is installed, the phone opens the app's Daily tab instead of asking
the site. Each system checks that through a file in `src/static/.well-known/`:
`apple-app-site-association` for iOS and `assetlinks.json` for Android. Both must
be served as JSON, without a redirect.

`assetlinks.json` lists both keys Google Play signs the app with: the first for
Android 17 and later, the second for older versions. The upload key doesn't belong
there.

## Run it locally

```bash
cd web
npm install
npm test               # which device /daily sends where
npm run dev            # Astro's dev server on http://localhost:4321, reloads on every save
npm run preview        # builds, then serves dist/ through the Worker (wrangler) on :4321, /daily redirects included
```

The build fails if `PRIVACY.md` is missing. To preview with a different policy file,
set `PRIVACY_MD=/path/to/file.md`.

## Deploy (one-time setup)

The site is a Cloudflare Worker: `wrangler.jsonc` serves `dist/` as Astro builds it, with
`dist/404.html` for unknown paths, and runs `src/worker.js` for `/daily`. Workers
Builds deploys it from Git.

1. Cloudflare dashboard → **Workers & Pages** → **Create application** →
   **Import a repository** → pick `AnmolS99/voyage`.
2. Project name: `voyage`. It must match `name` in `wrangler.jsonc`, and
   it becomes the URL, `https://voyage.<account subdomain>.workers.dev`.
3. Build settings:
   - Build command: `npm run build`
   - Deploy command: `npx wrangler deploy`
   - Non-production branch deploy command: `npx wrangler versions upload`
   - Under **Advanced settings**: root directory `web`, and the build variable
     `NODE_VERSION` = `24` (Astro 7 needs Node 22.23.4 or later)
4. After the first deploy, under **Settings → Build**: set the production branch
   to `main` and, optionally, the build watch paths to `web/*`, `PRIVACY.md`,
   `shared/data/*`, `shared/store/*` and `ios/voyage/Assets.xcassets/AppIcon.appiconset/*`, so app-only commits don't redeploy the site. Other
   branches get their own preview URLs.

After that, every push to `main` redeploys the site. That includes edits to
`PRIVACY.md`, so the policy shown in the stores always matches the repo.

## Privacy policy URL for the stores

Use `https://voyage.<account subdomain>.workers.dev/privacy` in both places:

- **App Store Connect** → the app → **App Information** → **Privacy Policy URL**
- **Google Play Console** → the app → **Policy and programs → App content →
  Privacy policy**

Changing the App Store's privacy policy URL may require a new version to be
submitted. Play applies the change right away.

## Custom domain

The site's address is `https://myvoyage.app`, added under the Worker's
**Settings → Domains & Routes**. The `workers.dev` URL keeps working, and the
Android app and the store listings still link to its `/privacy`.
