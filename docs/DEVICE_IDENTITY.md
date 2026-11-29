# Device identity

Daily game results are sent to Supabase without asking the player to make an
account. Each player is one Supabase user, created from a **device credential**
that the app generates and the player never sees.

> Server side: [#198](https://github.com/AnmolS99/voyage/issues/198).
> App side (generating, syncing and using the credential): [#201](https://github.com/AnmolS99/voyage/issues/201).

## The pieces

```mermaid
flowchart TB
  Cred["Device credential<br/>#lt;uuid#gt;@device.voyage.invalid + random password"]
  subgraph Device["Each device"]
    App["voyage app"] --- Session["Own session<br/>access + refresh token"]
  end
  subgraph Supabase
    Auth["Auth<br/>auth.users · auth.sessions"]
    Hook["hook_before_user_created"]
    DB["public.profiles"]
  end
  Cred <-- "synced by iCloud Keychain / Block Store" --> App
  App -- "sign up / sign in" --> Auth
  Auth -. "allowed?" .-> Hook
  Auth -- "trigger" --> DB
```

| Piece | What it is | Where |
| --- | --- | --- |
| Device credential | A generated email and password. The only thing that syncs between devices. | Synced Keychain item (iOS) or Block Store (Android) |
| Session | That device's access token (JWT, 1 h) and refresh token | The SDK's own storage, never synced |
| User | One `auth.users` row per player; its `id` keys everything else | Supabase Auth |
| Profile | One `public.profiles` row per user, readable only by that user | Postgres, RLS |

The `.invalid` top-level domain can never be a real address, so no email is
ever sent, and email confirmation is turned off.

## First device: sign up

The account is opt-in. The online daily games stay locked behind a setup screen
(`AccountSetupView` on iOS, `AccountSetupScreen` on Android) that lists what an
account sends and what it doesn't, and asks for a **display name**. The account is
made only when the player taps **Set up account**. Until then nothing signs in and
nothing is sent. In the apps this is `UserAccount`, the one account every online
feature shares (daily games now, friends and sharing later).

```mermaid
sequenceDiagram
  participant App as iPhone
  participant Store as Keychain (synced)
  participant Auth as Supabase Auth
  participant Hook as hook_before_user_created
  participant DB as Postgres

  App->>Store: read credential
  Store-->>App: none
  App->>App: generate uuid + 32 random bytes
  App->>Store: save credential
  App->>Auth: signUp(email, password, data: display_name)
  Auth->>Hook: is this sign-up allowed?
  Hook-->>Auth: yes (device pattern, usable name)
  Auth->>DB: insert auth.users → trigger inserts profiles (with the name)
  Auth-->>App: session (user id, access + refresh token)
```

## More devices: sign in as the same user

When the credential has synced to another device (an iPad on the same Apple
ID, or a new Android phone on the same Google account), that device signs in
with it and gets a **session of its own**.

```mermaid
sequenceDiagram
  participant Pad as iPad
  participant Store as Keychain (synced)
  participant Auth as Supabase Auth

  Pad->>Store: read credential
  Store-->>Pad: found (synced from the iPhone)
  Pad->>Auth: signInWithPassword(email, password)
  Auth-->>Pad: new session, same user id
```

Every sign-in creates a new row in `auth.sessions`. Each session has its own
refresh-token chain, and Supabase's refresh-token rotation and reuse detection
only compare tokens within one chain. So devices refresh on their own
schedule and never sign each other out:

```mermaid
flowchart LR
  U["user 3f1c…<br/>one profile, one set of results"]
  U --- S1["session 1 · iPhone<br/>r1 → r1′ → r1″ …"]
  U --- S2["session 2 · iPad<br/>r2 → r2′ → r2″ …"]
```

**Why only the credential syncs, not the session:** if two devices shared one
session, they would share one chain. As soon as one device has refreshed
twice, the other is holding an old token. Supabase answers that with
`refresh_token_already_used` and signs that device out.

## Rules that keep this working

- **Sign out with the local scope.** supabase-swift v2 defaults to `global`,
  which ends every session of the user, so signing out on one device would log
  out the others. Both apps pass the local scope, pinned by
  `SupabaseBackendRequestTests` / `SupabaseBackendRequestTest`.
- **Keep "Single session per user" off** in the Auth settings. It would end the
  other devices' sessions on every sign-in.
- **Only device credentials can sign up.** `hook_before_user_created` refuses
  any sign-up that isn't an email matching
  `<uuid>@device.voyage.invalid`, with 403. That rules out real addresses,
  phone and OAuth sign-ups. Passwords shorter than 32 characters get 422, and
  so does a missing or unusable display name.
  Sign-ups are also limited to 30 per 5 minutes per IP.
- **The password is sent only twice per device:** at sign-up, or at the first
  sign-in on a new device. After that the device stays signed in with its
  refresh token.

## Display names

Every user has a name in `profiles.display_name`. Names are not unique. The
server alone decides whether a name is usable, with `display_name_problem(name)`:
2–20 characters, letters in any script plus digits, single spaces and `. - _ '`,
and not on the blocklist. The apps call it as the player types, so they never
ship the rules or the list. The sign-up hook and `set_display_name()` (a rename,
from Settings → Online account) apply the same check.

The blocklist is the LDNOOBW word lists in all their languages (see
[DATA.md](DATA.md#display-name-blocklist)). A name is refused when one of its
words is a listed entry, or when it contains an entry of 6+ characters. In
scripts written without spaces (Thai, kana, CJK, Hangul), 2+ characters count
too. Matching ignores case, NFKC differences, common leetspeak and separators,
so "B a d", "B.A.D" and "8@d" compare alike. The 6-character floor keeps names
like "Cassandra" and "Francesca" usable, at the cost of missing short words run
into longer ones. Like any blocklist it also catches some real names ("Dick").

## Deleting data

**Delete my online data** (Settings → Online account, shown only while there is
an account) calls `delete_my_data()`. It deletes the
caller's `auth.users` row, and Postgres cascades that to the profile, every
session and every daily result. Then the app wipes the credential, which syncs,
so the player's other devices lock too, and the result outbox. The other
devices' sessions stop working on their next refresh. World statistics keep
their counts. Setting up again makes a new, unrelated user.

```mermaid
flowchart LR
  RPC["rpc: delete_my_data()"] --> Users["auth.users row"]
  Users -- cascade --> Profile["profiles"]
  Users -- cascade --> Sessions["all sessions"]
  Users -- cascade --> Results["daily_results"]
```

## Limits

- **iOS ↔ Android:** iCloud Keychain and Block Store don't talk to each other,
  so switching platforms starts a new user. Linking Sign in with Apple or Google
  ([#209](https://github.com/AnmolS99/voyage/issues/209)) fixes this later.
- **iCloud Keychain off, or no Google account:** the credential doesn't sync,
  so each device is its own user.
- **No account set up:** no credential is created and nothing is sent.

## Where it lives

| What | File |
| --- | --- |
| Profiles, trigger, hook, `delete_my_data` | `shared/supabase/migrations/20261123210000_create_device_identity.sql` |
| Auth settings (hook, confirmation, password length) | `shared/supabase/config.toml` (`[auth]`; production values in `[remotes.production]`) |
| Display names and the blocklist | `shared/supabase/migrations/20261128145000_add_display_names.sql`, `scripts/generate_blocked_words.py` |
| Database tests | `shared/supabase/tests/device_identity_test.sql`, `display_names_test.sql` |
| The apps | `ios/voyage/Account/`, `android/.../account/` (`UserAccount`, `CredentialStore`, `SupabaseBackend`, the setup screen) |
| End-to-end check against a running project | `scripts/smoke_test_device_identity.py` |

```bash
supabase db start --workdir shared && supabase test db --workdir shared
```

```bash
python3 scripts/smoke_test_device_identity.py http://127.0.0.1:54321 <local publishable key>
```

The smoke test needs the full stack running (`supabase start`), not just the
database. It creates one user and deletes it again.
