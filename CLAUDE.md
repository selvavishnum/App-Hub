# App Hub

A native Android app by Selva Vishnu (Tulsi Groups). Plain Java 8, no AndroidX, no Kotlin, no third-party libraries.
This file carries over the decisions from the claude.ai chat where the apps were built.

## Status

- App Hub 5.6 (`versionCode 11`, package `com.appshub.app`, with the privacy policy in Settings and PRIVACY.md) targets Android 16 (API 36), as Google Play requires since 2026-08-31. It builds with Gradle (AGP 8.13, compileSdk 36); `build.sh` was edited for it but not run. It is signed with the test key unless `keystore.properties` names a private upload key. The AI Compare module, its shelf card and its widget key were removed; a saved card of that kind is dropped when the shelf loads.
- Versions 2 to 4 have not been confirmed on a phone yet. Only App Hub 1.0 was seen running (widget with app icons).
- Notification access was blocked on the owner's phone by Android's restricted settings for sideloaded apps.
  Fix on the phone: App info, ⋮, Allow restricted settings, then turn the access on. Not yet confirmed.

## Modules

`app/` is App Hub. Its name on the phone and on Google Play is `com.appshub.app` (`applicationId`); the code stays in the package `com.tulsigroups.apphub` (`namespace`), so no file moved:

- `ShelfActivity` (launcher screen): the shelf of cards. Hosts real widgets of other apps by `AppWidgetHost`.
  `ShelfLayout` places cards in 2 columns and detects the long press. `Shelf` stores the cards as JSON.
- `SettingsActivity`: all settings. `Look` stores them. It asks the shelf to act through the extra `ShelfActivity.DO`.
- `MainActivity`: picks the apps of a group, adds Home screen widgets, and is the widgets' configure screen.
- `HubWidget` (4x4) with `HubSmall`, `HubMedium`, `HubFull`: the Home screen widgets. `HubItemsService` fills their lists.
- `NotifyService`: notification listener. Keeps notifications in memory only.
- `OpenActivity`: opens an app, a notification, or a page inside an app.
- `Groups`: My apps, Social, AI, Shopping, Music, Banking, Entertainment, Education, with known package names.
- `ShelfTile`: quick settings tile. `Ui`: shared colors and the bottom sheet.
- `Usage`: the Frequent apps group (on by default, also added once to shelves saved before it existed). Counts apps opened from the Hub
  (shelf, search, widget app grid) in `cacheDir/app_usage_cache.json` as `{p: package, n: launches, t: last time, s: score at t}`.
  Score: each launch adds 1 and a score halves every 7 days. At most 60 apps, written whole through a side file, read as empty if missing or damaged.
  Work runs on one worker thread that ends when idle. The group shows pinned apps (ticked in the picker), then the best ranked, then "My apps" as a start;
  hidden apps and the on/off switch live in preferences, since a cache can be cleared. The system usage data (`PACKAGE_USAGE_STATS`) was removed for Google Play.
- `Steps`, `StepReceiver`: the Steps card (on by default, also added once to shelves saved before it existed). Reads `TYPE_STEP_COUNTER`,
  which counts by itself since the phone started, so no service runs: the total is read while the shelf is open, when a widget updates,
  and by one inexact alarm at about 23:57 so that the evening stays with its day. Today's steps are the change since the last reading;
  a lower total means the phone restarted. Days are kept as `yyyyMMdd` (last 14). The goal defaults to 8,000 and is set on the card or in Settings.
  `ACTIVITY_RECOGNITION` is asked when the person taps the card (never at start); after two refusals the tap opens App info.
  The My apps widget shows a "Steps" key, or the count in its title when it is too small for keys.

## Rules

- All text in both apps is English. The owner writes in Tamil and Tanglish: reply to him that way.
- Look: luxury white. White cards, pearl ground `#F6F5F2`, ink `#16181D`, gold `#8A6A3B`. No green anywhere.
- App Hub must never get the INTERNET permission, because it reads notifications.
- Hide the text of notifications from banking apps on the shelf and the widgets.
- Never put API keys in the code, a commit or a log.
- Keep the package name `com.appshub.app` and the signing key, or updates will not install over the old version. (It was `com.tulsigroups.apphub` up to 5.4; `com.apphub.app` was tried and Google Play asked to prove ownership of it, so it was dropped. Neither was ever on Google Play. Do not install a build of the Play name on a phone before the app exists in Play Console: the name would be "seen" with the test key.)
- Raise `versionCode` in `app/build.gradle` and `build.sh` for each release.
- Keep the stored preference keys, so that an update does not lose the person's cards and groups.
- Step data stays on the phone and App Hub has no INTERNET permission. Do not add a service, wake-lock or foreground notification for steps.

## Build

- Android Studio or Gradle: `./gradlew :app:assembleDebug` (Gradle 8.14.3, Android SDK 34; put the SDK path in `local.properties`, which is ignored).
  `./gradlew :app:assembleRelease` builds the small shrunk APK. The first run downloads Gradle; Maven Central may answer 429 when busy, so run it again.
- Play: put `storeFile`, `storePassword`, `keyAlias`, `keyPassword` of your private upload key in `keystore.properties` (ignored by git), then `./gradlew :app:bundleRelease`.
  Back is on the old system (`enableOnBackInvokedCallback="false"`); `build.sh` leaves that attribute out for the old aapt. Play also asks for a privacy policy and the health and notification declarations in the Console.
- Without Google's SDK (how it was built so far, Ubuntu):
  `apt-get install aapt apksigner zipalign dalvik-exchange libandroid-23-java android-sdk-platform-23`, then `./build.sh`.
  This compiles against API 23: newer APIs are called by reflection, `stubs/` is for the compiler alone, and lambdas are not possible.
- `test.keystore` is a test key and is in `.gitignore`. Keep a private copy. Use a new private key for the Play Store.

## Limits that were already checked

- The phone maker's own Shelf cannot be changed by an app.
- Widgets cannot play video, so Reels cannot run inside one. The Reels and Shorts keys open the page in the app.
- An app cannot read the content of other apps. Only their notifications are available.

## Next

1. Install both APKs on the phone and test: long press on a Weather widget (drag, menu, remove), notification access, adding a group widget.
2. Fix what fails, then try the Gradle build.
3. ArthaNote (`com.arthanote.app`) is a separate project.
