# Store privacy answers

What to enter in the stores' privacy forms, so they match
[PRIVACY.md](../PRIVACY.md) and `ios/voyage/PrivacyInfo.xcprivacy`. Both forms
are filled in by hand in the dashboards, not in CI. Change all four together
when the app starts collecting something new.

The only data that leaves the device is the optional online account for the
daily games ([DEVICE_IDENTITY.md](DEVICE_IDENTITY.md)): a display name, a random
account ID, and the daily results (guesses, hints used, score, solved, day).
Puzzle downloads carry no identifiers.

## App Store Connect: App Privacy

App Store Connect → the app → **App Privacy** → Data Types → Edit.

| Data type | Linked to the user | Used for tracking | Purposes |
| --- | --- | --- | --- |
| Identifiers → **User ID** (display name, account ID) | Yes | No | App Functionality |
| Usage Data → **Gameplay Content** (daily results) | Yes | No | App Functionality, Analytics |

Analytics covers the developer looking at results to judge how hard puzzles
are and how many people play each game; the world statistics players see are
App Functionality. Everything else: not collected. Both are linked because they
are stored under the account, even though it holds no real identity. The tip
jar goes through Apple and adds nothing. The privacy policy URL is
`https://voyage.<account subdomain>.workers.dev/privacy` (see
[web/README.md](../web/README.md)).

## Google Play Console: Data safety

Play Console → the app → **Policy and programs → App content → Data safety**.

- **Does your app collect or share any of the required user data types?** Yes.
- **Is all of the user data collected by your app encrypted in transit?** Yes.
- **Account creation methods:** Other, described as "Optional anonymous account
  for the daily games. The player only chooses a display name; the app
  generates a random login the player never sees."
- **Delete account URL:**
  `https://voyage.anmol-singh.workers.dev/privacy#deleting-your-data`, which
  Play asks for because the app lets players create an account.
- **Can users delete some or all data without deleting their account?** No.

| Data type | Collected | Shared | Optional | Purposes |
| --- | --- | --- | --- | --- |
| Personal info → **Name** (display name; Play's Name includes nicknames) | Yes | No | Yes | App functionality, Account management |
| Personal info → **User IDs** (account ID) | Yes | No | Yes | App functionality, Account management |
| App activity → **Other actions** (daily results) | Yes | No | Yes | App functionality, Analytics |

None is processed ephemerally: all are stored until the player deletes them.
Supabase is a service provider processing on the developer's behalf, which Play
doesn't count as sharing.
