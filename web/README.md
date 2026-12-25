# voyage website

The marketing site and privacy policy, served by Cloudflare Workers. It's a
static [Astro](https://astro.build) site: `astro build` writes `dist/`, and the
Worker serves it as static assets. Whatever the apps also have comes straight
from the repo at build time and is never copied into `web/`:

| On the site                 | Comes from                                                    |
| --------------------------- | ------------------------------------------------------------- |
| `/privacy`                  | `PRIVACY.md` at the repo root (the only copy of the policy)   |
| Hero globe                  | `/world.json`, made from `shared/data/world.geojson` (simplified as one topology), and `shared/data/textures/` (`earth_texture.jpg` with `relief.png` hard-lit over it, as in the apps with Terrain on) |
| Country card and Explore sheet | Names and capitals in `/world.json`; cities, attractions and Journey places in `/explore.json`, made from `shared/data/country_highlights.json` and `journey/`, fetched the first time Explore opens |
| Checklist on `/countries-visited-map` | Names and continents in `shared/data/world.geojson`, with the same saved marks as the globe |
| Practice rounds on `/practice` | `/daily.json`, made from `shared/data/neighbors.json` and `border_distances.json` |
| Today's puzzles on `/daily` | The puzzles from Supabase at run time (`/api/daily`, below); the graph, names, capitals and aliases from `/daily-data.json`, made from `shared/data/` |
| Today’s Journey             | `shared/data/journey/places.json`, paired WebPs and country details from `shared/data/world.geojson`. The local puzzle date selects the scene independently of game answers.        |
| Phone screens               | `src/assets/screens/`: the raw 1.14.0 captures from the store screenshots in Figma (section 1.14.0, `screen:*`) |
| Fonts                       | `shared/data/fonts/`                                          |
| Icon                        | `ios/voyage/Assets.xcassets/AppIcon.appiconset/`              |
| `/favicon.*`                | Drawn from the icon at build time, at fixed addresses because Google Search needs a stable favicon URL |
| Link preview `/preview.jpg` | Drawn at build time from the same globe data and textures     |
| Colors                      | Mirrored by hand from `ios/voyage/ColorPalette.swift` in `src/styles/global.css` |

`src/pages/` has one file per address. The home page is built from the sections
in `src/components/`, and the scripts that run in the browser (the globes and
the games) are in `src/scripts/`. `public/` is copied as is (Cloudflare's
`_headers` and `.well-known/`). The site's address and the store links are
constants in `src/links.js`. Light and dark follow the sun, like the
apps' Daylight theme: `src/scripts/daylight.ts` ports `Daylight.swift` and reads the
city of the visitor's time zone from `shared/data/timezone_locations.json`.

The homepage links to each real puzzle at `/daily/<game>`: `shortest-route`,
`trivia` and `hot-or-cold`. `/daily` is the overview. Players can switch games in
place, even when storage is disabled. In that case progress only lasts for the current page.
The date, scores, streaks and next game use browser storage and local time.
The homepage makes no puzzle API request. The globe loads independently when
Explore enters the viewport. Tapping a country opens the apps' dock card (Visit,
Wish, Explore). Marks and checked places are kept in local storage only
(`src/scripts/travels.ts`, key `voyage.travels`), so they cost no requests. Practice lives at `/practice` and does
not affect daily progress.

## Today's puzzles: `/daily`

`/daily` plays the day's real Shortest Route, Trivia and Hot or Cold, the same
puzzles the apps get, without an account. The rules are ported from the apps in
`src/scripts/daily/` and checked against the same vectors in
`shared/fixtures/daily/` (`npm test`), so a rule change on the apps is a change
here too. Results, progress and streaks are kept in the browser's local storage.
A finished game is also sent once, without anything about the player, to count in
the world stats (`src/scripts/daily/submit.ts`); a failed send is tried again on
the next visit. The result screen shows how the day's players did, on the apps and
the website together, and offers the apps.

The Worker (`src/worker.js`) fetches puzzles for the site, so visitors never talk directly to Supabase.

- `/api/daily?day=YYYY-MM-DD`: that day's puzzles and each game's histogram
  buckets. Only someone's today is served: within a day of UTC today, the same
  window `submit_result` takes.
- `/api/daily/stats?day=…&game=…`: `get_daily_stats`, the counts the apps'
  result screens show.

- `POST /api/daily/results`: counts a finished game through `submit_guest_result`
  and answers with the new stats. Same-origin only, and limited per IP address by
  the `RESULT_LIMITER` binding in `wrangler.jsonc`.

The first two are cached at the edge. The day is the visitor's local date, as in the apps.

Shared results end with `/daily/<game>` and open the recipient’s local puzzle for
today, including any saved progress or result. The apps wait for account setup
before opening a game. Each address is listed in `apple-app-site-association` and
the Android manifest, so a new game goes there too.

Each game's page has its own title, description, rules and social tags
(`src/pages/daily/[game].astro`, `src/components/GameRules.astro`).
The 1200 × 630 JPEGs at `/preview/<game>.jpg` use fixed Journey illustrations,
the app icon and shared fonts. They never read the puzzle or player data.
With `npm run preview` running, use `node --test tests/daily-previews.test.js`
to verify the raw HTML and image files. These checks need no Supabase key.

iOS checks `apple-app-site-association` and Android checks `assetlinks.json`
in `public/.well-known/`. Both must be served as JSON without a redirect.
When the OS opens the link in a browser, the page also offers the phone’s store.

`assetlinks.json` lists both keys Google Play signs the app with: the first for
Android 17 and later, the second for older versions. The upload key doesn't belong
there.

## Search engines

`/sitemap.xml` lists every page in `src/pages/` except `/404`, with the three
`/daily/<game>` pages. New pages join it by themselves. `/robots.txt`
allows all crawlers and points to the sitemap. With `npm run preview` running,
`node --test tests/search.test.js` checks that every listed address loads
without a redirect, names itself as canonical, and has its own title,
description and visible heading.

After a deploy from `main` that changes the website, `.github/workflows/indexnow.yml`
runs `indexnow.js`, which sends the sitemap's pages to Bing and the other
[IndexNow](https://www.indexnow.org) search engines. The key it uses is public: the site
serves it at `/<key>.txt` from `public/`. Google doesn't use IndexNow.

Search Console measures impressions and clicks without a script on the site.
Verify `myvoyage.app` there as a domain property (a DNS record in Cloudflare),
then submit `https://myvoyage.app/sitemap.xml`.

## Run it locally

```bash
cd web
npm install
npm test               # the daily games' rules against shared/fixtures/daily, and the Worker
npm run dev            # Astro's dev server on http://localhost:4321, reloads on every save
npm run preview        # builds, then serves dist/ through the Worker (wrangler) on :4321, /api/daily included
```

`/daily` needs the API, so try it with `npm run preview` and a `web/.dev.vars`
file (ignored by git) holding `SUPABASE_PUBLISHABLE_KEY=…`; add
`SUPABASE_URL=http://127.0.0.1:54321` to use a local `supabase start` instead of
production. Finished games are only counted with a `SUPABASE_CLOUDFLARE_WORKER_SECRET_KEY` too: use
the local stack's, never production's, or your test games end up in the real stats.

The build fails if `PRIVACY.md` is missing. To preview with a different policy file,
set `PRIVACY_MD=/path/to/file.md`.

## Deploy (one-time setup)

The site is a Cloudflare Worker: `wrangler.jsonc` serves `dist/` as Astro builds it, with
`dist/404.html` for unknown paths, and runs `src/worker.js` for `/api/*`. Workers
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
4. Under the Worker's **Settings → Variables and Secrets**, add the secret
   `SUPABASE_PUBLISHABLE_KEY`: the project's publishable key, the same one the
   apps ship (repository secret of that name). `SUPABASE_URL` is in
   `wrangler.jsonc`. Without the key, `/daily` says the puzzles didn't load.
   Also add the secret `SUPABASE_CLOUDFLARE_WORKER_SECRET_KEY`: a secret key made only for this
   Worker (Supabase → **Settings → API Keys**), so it can be revoked on its own.
   It bypasses row level security, so it belongs nowhere else. Without it,
   finished games aren't counted.
5. After the first deploy, under **Settings → Build**: set the production branch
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
