# Daily games: the server

Shortest Route, Trivia and Hot or Cold share one server platform in Supabase: the day's
puzzles, each player's results, and the world statistics shown after a game.

> Platform: [#200](https://github.com/AnmolS99/voyage/issues/200). Epic:
> [#210](https://github.com/AnmolS99/voyage/issues/210). The player's identity is
> in [DEVICE_IDENTITY.md](DEVICE_IDENTITY.md).

## Tables

| Table | Holds | Clients can |
| --- | --- | --- |
| `daily_puzzles` | One payload per day and game, generated months ahead | read rows up to tomorrow (UTC), signed in or not |
| `daily_games` | The games that can be played, with their histogram buckets | read |
| `daily_results` | One result per player, day and game, scored by the server | read their own |
| `daily_guest_results` | One score per game finished on the website, with no player or guesses | nothing |
| `daily_stats` | Players, solves and the histogram per day and game | read, by anyone (counts only) |

The apps write only through `submit_result`, and the website through its Worker. The payload includes the answer,
so a game can give instant feedback offline. Only today's puzzle can be played,
so the most a curious player can spoil is today's puzzle, for themselves.

## Submitting a result

```
submit_result(day date, game daily_game, guesses jsonb, hints_used int = 0, graph_version text = null)
  → { score, solved }
```

- `guesses` is a JSON array of ISO codes, in the order they were made. A Trivia
  capital question takes capital names instead.
- `graph_version` is the app's `CountryGraph.version`. Shortest Route needs it, and
  the other games send `null`.
- The server scores the guesses again itself, stores the result, and adds it
  to `daily_stats` in the same transaction.
- A second submission for the same day and game changes nothing and returns
  the first result, so an outbox can retry safely.

Errors (PostgREST returns them as 4xx). Drop the entry for any of these, and
retry only network and 5xx failures:

| SQLSTATE | When |
| --- | --- |
| `42501` | Not signed in |
| `22023` | `day` isn't within a day of UTC today, the game isn't playable yet, or the guesses are malformed: not an array of distinct two-letter ISO codes (distinct names for a Trivia capital question), or broken by the game's own rules |
| `P0002` | No puzzle for that day and game |

`get_daily_stats(day, game)` returns `{ players, solved, histogram }`, with
zeros before anyone has played. The client works out the player's percentile
from the histogram. Anyone may call it, so the website's guests see the same
numbers.

## On the website

`myvoyage.app/daily` plays the same puzzles without an account: a third port of
the rules (`web/src/scripts/daily/`, checked against the same fixtures by
`npm test` in `web/`). Streaks stay in the browser. A rule change lands there in
the same PR as the apps. See `web/README.md`.

Finished games count in the same `daily_stats` as the apps', so everyone sees one
total. `submit_guest_result` scores the guesses like `submit_result`, but stores
only the score, under an id the browser makes up for that one game: a retry isn't
counted twice, and a player's games can't be linked. Only `service_role` may call
it, so results come in through the Worker, which limits them per IP address.

Guests can replay in a private window, so don't rank players by these results.
To see how many of a day's players came from the website:

```sql
select s.date, s.game, s.players, count(g.id) as website
from daily_stats s left join daily_guest_results g using (date, game)
group by s.date, s.game order by s.date desc, s.game;
```

## In the apps

Both apps have the same pieces, with the same names (`ios/voyage/DailyGames/`,
`android/.../daily/`):

- **`DailyPuzzles`** reads today's puzzles (the device's local date) without an
  account and caches the last fetch, so a game started online can finish offline.
- **`ResultOutbox`** holds finished games until the server has them. It is
  flushed when a game ends, when the app comes to the foreground, and when the
  network returns. It sends only once the player has an account
  ([DEVICE_IDENTITY.md](DEVICE_IDENTITY.md)), signing in first. A result the
  server takes or refuses (`22023`, `P0002`) leaves the queue; anything else
  waits for the next flush. Results for days outside the server's window are
  dropped.
- **`DailyDate`** is the only way a day is written: `yyyy-MM-dd` in the Gregorian
  calendar, whatever the device's calendar or locale.
- **`DailyHub`** is the Daily tab: a card per game (not started, in progress,
  or its score once done), the game's streak, and a countdown to local midnight.
  Only today can be played: at midnight an open hub turns to the new day and
  closes any game still in progress, without a result. Until the first day in
  `daily_puzzles` arrives, the tab keeps the old daily (iOS) or its placeholder
  (Android). Without an account the games are locked behind the setup screen.
- **`PlayableDailyGame`** is what each game adds (to `DailyGames.playable`): its
  score text, a spoiler-free share summary, the answer for the result screen, its
  histogram labels (numbers by default), and
  its screen, which saves moves and finishes through a `DailyGameSession`. A game on the globe gets its own
  in-memory `GlobeState` on iOS, and borrows Home's globe through the session's
  `scene` on Android.
- **`DailyGamesStore`** keeps each finished result, the day's moves (until
  midnight, so a finished game can still be shared) and the cutover. On iOS results sync through iCloud (`GlobeState.resolveSynced`); on
  both, the player's `daily_results` are merged in once a launch, so a new device
  has its streaks. Deleting the online data clears it.
- **Reveal answer** ends any of the games unsolved, after a confirmation, at
  any time, even before the first guess. The result reads "Gave up".
- **Streaks** are per game and count only days the puzzle was solved, so a
  failed puzzle ends the streak (`shared/fixtures/daily/streaks.json`).
- **The result screen** shows the player's result and the day's answer, then, with an account and a
  connection, the day's histogram (their bar highlighted), the share of other
  players they beat, and players with the solve rate. The maths is pinned by
  `shared/fixtures/daily/percentile.json`: a failure, or a day nobody else has
  played, gets no percentile line.

## Hot or Cold

Find the day's country by tapping countries on the globe: tap to mark, tap
again to guess. Each guess is filled by its heat, from its border distance to
the answer (`border_distances.json`): neighbours (0 km), then under 500, 1000,
2000, 4000 and 8000 km, then the rest. The score is the number of guesses. Any country can be the
answer, microstate dots included, except Antarctica. The server only counts
guesses. Rules, heat steps and the share line are pinned by
`shared/fixtures/daily/hot_or_cold.json`.

## Shortest Route

Get from the start to the end through neighbouring countries by typing their
names: a walk, where bridges and tunnels count and exclaves don't (Kaliningrad
gives Russia no border with Poland; see [DATA.md](DATA.md)). Puzzles have at least 2 countries in between on a shortest route, with
no upper limit, and the player gets that many guesses plus 5. The game is won
once the guesses, with the start and end, hold a chain of neighbours; the score
is 0 for a Perfect (the shortest route with no hints) and otherwise the guesses
beyond the shortest route plus one, shown as "+0", "+1", …. So hints count only
against a Perfect, and every solved score has a bar of its own:
`bucket_floors` `{0,…,6}` is Perfect, +0 to +5, then ✗. Each guess is coloured by its detour
(`border_crossings.json`): how many more countries the shortest route through
it needs, so green on a shortest route, then yellow, orange and red for 1, 2,
and 3 or more extra (or no route through it). The globe shows only the start, the end and the guesses' borders
(`outlinedCountries`); a miss also outlines the route the player was nearest to.

Three hints, each usable once: the next country on
that route (kept in `Progress.revealed`, so a resumed game shows the same one),
every border, and the initials of the route's countries. `hints_used` is a bitmask (1, 2, 4),
plus 8 when the answer was revealed, which isn't a hint but tells the server the
game ended unsolved before its budget.

The server rebuilds the route from `country_neighbors`. A client with an older
`graph_version` is scored leniently: a game that ended before the budget, without
the answer revealed, counts as solved. Rules, routes, colours and the share line are pinned by
`shared/fixtures/daily/shortest_route.json`.

## Trivia

Answer the day's question with a country or a capital, typed with the search
field, in up to 5 guesses; a repeated guess costs nothing. A capital question
is answered with one capital's name exactly as in `world.geojson`, and only
that capital counts: for the highest capital, La Paz solves and Sucre, Bolivia's
other capital, is wrong. So the search offers only capitals then, and `guesses`
are names. The hint is opt-in: its button opens after 2 wrong guesses, and
using it doesn't change the score, the number of guesses (✗ when unsolved).
`hints_used` is 1 once it is shown, and the result screen and share line say
so. Once the game is over, the result screen links to the question's source
(**Read more**). Questions come from a reviewed bank, each dated for the day it
runs ([TRIVIA_QUESTIONS.md](TRIVIA_QUESTIONS.md)). Rules and the share line are
pinned by `shared/fixtures/daily/trivia.json`.

## Histogram buckets

`daily_games.bucket_floors` lists the lowest score in each solved bucket. A
solved score goes in the last bucket whose floor it reaches. A failure goes in
one more bucket after them, so the histogram has `cardinality(bucket_floors) + 1`
entries. For example, `{1,2,3,5,8,13}` gives 1, 2, 3–4, 5–7, 8–12, 13+ and ✗.

## Adding a game

A game's PR adds, on both platforms and the server together:

1. A migration with its `daily_games` row and its scorer:
   ```sql
   public.score_<game>(puzzle jsonb, guesses text[], hints_used int, graph_version text)
     returns public.daily_score  -- (score int, solved boolean)
   ```
   `guesses` arrive already checked as distinct two-letter codes (an unknown
   code is simply a wrong guess), or for Trivia as distinct non-blank text. The scorer checks the game's own rules
   (limits, hints) and raises `22023` for anything malformed. `public.score_daily` already dispatches to it.
2. A generator plugin, `scripts/daily_puzzles/<game>.py` (the contract is in
   the docstring of `scripts/generate_daily_puzzles.py`).
3. Shared vectors, `shared/fixtures/daily/<game>.json`, read by the iOS and
   Android tests and turned into a pgTAP test by the generator.

## Generating puzzles

```bash
python3 scripts/generate_daily_puzzles.py --through 2027-06-30   # --check is what CI runs
```

With no options it only rewrites the pgTAP tests generated from the vectors.

Each run appends the days after every game's last puzzle as a new
`*_add_daily_puzzles.sql` migration, which deploys like any other. Puzzles are
never changed once written: a merged migration may already be live, CI refuses
edits to it, and a second row for a day fails the deploy. The first day in
`daily_puzzles` is the cutover from the old daily.

Every puzzle is validated: its answers are real countries, each game has a
puzzle every day from its first, and an answer doesn't come back within 60 days
in the same game. Different games may share an answer. A game with no puzzles
yet starts on the first day its plugin can pick one, so Trivia waits until the
first day in its question bank.
