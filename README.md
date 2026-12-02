# MessMate AI — Full Android source

MessMate AI is a native Android mess-management app built with Kotlin, Jetpack Compose, Firebase Authentication, Cloud Firestore and a Room offline cache. Online AI is deliberately excluded; the Admin-only offline Bangla command parser is included.

## Project status

This archive contains the full first-release source implementation, accounting engine, Firebase repository, offline persistence queue, screens, tests, Firebase rules and GitHub Actions workflows. The source bundle includes the app screens, authentication flows, dynamic Admin rotation, accounting, private messaging with unread counts, offline command parsing, Room cache/queue, Firestore listeners, month closing, CSV export, tests and GitHub Actions workflows. Online AI is the only planned feature intentionally excluded from the first release.

Validation performed in this environment: all 21 pure Kotlin domain unit tests passed; all 6 XML resources, the Firebase CLI JSON configuration and both GitHub Actions YAML files parsed successfully; the included Debug keystore fingerprints were verified. The full Android app has not been compiled into an APK here because this environment has no Android SDK/Gradle installation and your new Firebase `google-services.json` has not yet been supplied. The GitHub Actions Debug build and device/Firebase acceptance tests are therefore still required before calling the app fully verified.

## Firebase project values

- Android package: `com.messmate.ai`
- Firestore root document: `messes/messmate-main`
- Authentication: Google and Email/Password
- Firestore: required
- Realtime Database: not used
- Firebase Storage: not required (Google profile photo URL is optional; custom upload is omitted to keep the project on Spark)

Add the latest downloaded Firebase configuration to the GitHub repository at `app/google-services.json` (the Actions workflow reads this exact path). The file must be from the new Firebase project and for the exact package above. When Google provider is enabled and the app signing fingerprints are registered, download the refreshed configuration so it contains the web OAuth client ID used by Credential Manager.

## Stable Debug signing fingerprints

The project includes a stable Debug keystore at `app/messmate-debug.keystore`, so GitHub Actions Debug APKs use the same signing identity on every build.

- SHA-1: `4C:81:7D:75:7C:01:57:72:6E:6D:EB:70:F3:B9:87:26:C6:39:07:DF`
- SHA-256: `A4:99:86:96:E4:48:27:8F:AD:4A:DF:6F:5A:68:2A:57:BF:E3:1D:E4:75:CB:97:D0:D6:51:98:50:7E:A9:A9:A7`

Register both fingerprints in Firebase Project Settings → Your Android App → SHA certificate fingerprints. The Debug keystore is for Debug builds only. Release builds require your own private release keystore and GitHub repository secrets; its SHA fingerprints must be registered separately.

## Build from GitHub using a phone

1. Create a GitHub repository and upload the contents of this folder (the project root, not the outer folder itself).
2. Add the new `google-services.json` to `app/google-services.json`.
3. Open the repository's **Actions** tab and run **Build Debug APK** (or push to `main`).
4. When the workflow succeeds, open the run's **Artifacts** and download `MessMateAI-debug`.
5. Install `app-debug.apk` on the Android phone and test with the scenarios in `docs/QA_TEST_PLAN.md`.
6. Do not treat the source-only ZIP as an installable APK; the APK is produced by the GitHub Actions artifact after the Firebase file is added.

For a Release build, add GitHub Actions secrets:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Then run **Build Release APK**. Never use the included Debug keystore as the Release signing key.

## First run and Admin setup inside the app

On the first online sign-in, the app creates the shared mess root document and seeds the eight fixed member entries. You do not need to manually create member records or a special Admin account.

There is no fixed Firebase-console Admin account. Every member signs in with their own account and links it to one of the eight fixed member entries during Profile Completion. When no current Admin has been selected, the first chosen member can tap **Make me the first Admin** inside the app. The current Admin selects one linked member as next month's Admin. The handover is applied when an app opens in the effective month and by a periodic WorkManager check (subject to Android scheduler/network availability); the old Admin remains current if no next Admin was selected.

## Core accounting definitions

- Breakfast `0.5`, Lunch `1.0`, Dinner `0.5`.
- Only `PRESENT` contributes; `ABSENT` and `NOT_RECORDED` remain distinct.
- Meal rate = month market total ÷ present weighted meals; a zero denominator produces a zero rate rather than a crash.
- Member meal cost = member weighted meals × meal rate.
- Gas defaults to ৳500/person/month and can be changed by the Admin.
- Rent is member-specific, stored by month, and the most recent base value carries forward.
- Other expenses support equal (rounding remainder assigned deterministically), custom (shares must sum to the total) and individual (entire expense assigned to one member) sharing.
- The person who paid market/other expenses receives separate payer credit; those expenses are not subtracted twice.
- Cash payments reduce the outstanding amount.
- Closing a month stores per-member bill snapshots. Reopening requires a reason.

## Source map

- `domain/` — accounting models, deterministic calculation engine, offline parser.
- `data/` — Firebase Auth/Firestore repository and Room cache/pending queue.
- `ui/` — Compose screens, state holder, theme, unread message badges.
- `firestore.rules`, `firebase.json` — Firestore rules/deploy config.
- `docs/` — schema, accounting rules, complete requirement tracker and QA scenarios.

See `docs/REQUIREMENTS_CHECKLIST.md` for implementation and verification status, `docs/QA_TEST_PLAN.md` for full device acceptance scenarios, and `docs/VALIDATION_REPORT.md` for what has and has not been tested in this environment.
