# Garden Plan

Android app for the family vegetable garden in Harnett County, NC (zone 8a). It shows this week's garden jobs, a month calendar, the bed map with the crop rotation, and how to grow each crop. It sends reminders on the morning each job starts.

Everything stays on the phone: no account, no cloud. The only time the app goes online is to check this repo's Releases for a new version.

## Install on a Pixel

1. On the phone, open this repo's **Releases** page and download `garden-plan.apk` from the newest release.
2. Open the file. If Android asks, allow your browser to install apps, then tap **Install**.
3. Open Garden Plan and allow notifications when it asks.

Do this once on each phone. After that, updates install from inside the app: **Settings (gear icon) > Check for updates > Install update**. The first time, Android asks you to let Garden Plan install updates; allow it, then tap Install again.

Each phone keeps its own checkmarks.

## Release a new version

Releases are built and signed by GitHub Actions.

1. One time only: in the repo, go to **Settings > Secrets and variables > Actions > New repository secret**. Name it `SIGNING_PASSWORD` and give it a long password you choose.
   - **Save this password somewhere safe** (a password manager). Without it, future updates can't be signed and the phones won't accept them as updates.
   - The first release creates the signing key, encrypts it with this password, and saves it to `signing/release.jks.enc` on `main`.
2. Change the number in `version.txt` to the next version (for example `1.0.1`) and commit it to `main`. You can do this on github.com: open `version.txt`, tap the pencil, change the number, **Commit changes**.
3. The **Android** workflow tests the app, builds a signed `garden-plan.apk`, and publishes it as release `v1.0.1`. The phones see it the next time someone opens the app (it checks once a day) or taps **Check for updates**. Pushing a `v1.0.1` tag works too.

Version numbers must be `MAJOR.MINOR.PATCH`, each part 0–99 for minor and patch, and always higher than the last.

## Changing the plan

The plan lives in `app/src/main/assets/plan.json`: crops, planting windows, the rotation, bed layouts, jobs, cat-proofing checks and the 2026–27 reset schedule. Dates tied to frost move when you change the frost dates in Settings.

## Development

- Kotlin, Jetpack Compose, Material 3. Main code is in `app/src/main/java/com/netgician/gardenplan/`:
  - `Plan.kt` reads plan.json; `PlanEngine.kt` turns it into dates, beds and jobs for any year.
  - One file per screen: `WeekScreen.kt`, `CalendarScreen.kt`, `BedsScreen.kt`, `CropsScreen.kt`, `SettingsScreen.kt`.
  - `Reminders.kt` (notifications), `Updater.kt` (GitHub Releases), `Store.kt` (settings and checkmarks).
- Every push to `main` runs the unit tests, renders screenshots of each screen (light and dark) to the `screenshots` branch, and builds a debug APK (attached to the workflow run).
- Local build: `./gradlew recordRoborazziDebug assembleDebug` (needs the Android SDK).
