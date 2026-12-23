# App Hub

A native Android app by Selva Vishnu (Tulsi Groups). Since 6.0 the screens are Kotlin + Jetpack Compose (Material 3); the data, widgets and services stay plain Java 17.
The owner chose this on purpose (it replaced "no AndroidX, no Kotlin"). Only Google's own AndroidX/Compose libraries are used, nothing from other makers, and no icon library: the icons are drawn in `Glyphs.kt`.
This file carries over the decisions from the claude.ai chat where the apps were built.

## Direction (the owner's idea, 22 Dec 2026)

"In the future there are no apps: everything lives inside one, and every app can be controlled and viewed with no app icon." App Hub continues in that mindset.
Android keeps apps apart, so this is built only from what an app lets another app do. Build in this order, each step useful alone:

1. Notifications you can act on: reply, mark read, and the other buttons of a notification, from the shelf (the actions and `RemoteInput` of the notification itself).
2. Media control: play, pause, next and the title of what plays in any music or video app, through the media sessions that notification access allows.
3. Widgets of other apps (done) and cards that App Hub makes for an app (done: "Make a widget of this app").
4. Shortcuts and deep links: an app's own launcher shortcuts and links ("message this person", "new note") from the shelf, so the icon is not needed.
5. Voice commands inside App Hub (the phone's own recogniser, `RECORD_AUDIO` only, no INTERNET), run on these steps.
6. Only if the owner asks again: an opt-in AccessibilityService for apps that give nothing else. Play polices it hard, so it is not the default.

Limits that stay: an app's content cannot be read, only what the app shows as notifications, widgets and shortcuts. Instagram does not let another app play its Reels. INTERNET is allowed (see Rules) but only through `Net.java`.

## Status

- App Hub 6.0 (`versionCode 12`, package `com.appshub.app`): new Compose UI. Targets Android 16 (API 36). Gradle only (AGP 8.13, Kotlin 2.2.20, Compose BOM 2025.09.01). Release APK about 1.5 MB (it was 91 KB without Compose). Signed with the upload key from `keystore.properties`, else the test key. The screens were drawn off a phone with Robolectric (`RenderTest`) and look right; hold-and-drag, the bottom sheets' swipe, the widget host and the permission prompts have NOT been tried on a real phone.
- Versions 2 to 4 have not been confirmed on a phone yet. Only App Hub 1.0 was seen running (widget with app icons).
- Notification access was blocked on the owner's phone by Android's restricted settings for sideloaded apps.
  Fix on the phone: App info, ⋮, Allow restricted settings, then turn the access on. Not yet confirmed.

## Modules

`app/` is App Hub. Its name on the phone and on Google Play is `com.appshub.app` (`applicationId`); the code stays in the package `com.tulsigroups.apphub` (`namespace`).

Screens (Kotlin, Compose):

- `ShelfActivity` (launcher): hosts the widgets of other apps (`AppWidgetHost`), asks for the step permission on a tap, takes the commands of widgets (`DO` extra). `Screens.kt` draws everything: top bar of round buttons, one rounded sheet, the floating `PillNav`, tabs Home, Groups, Steps, Settings, search, and the sheets (`Sheets.kt`, Material 3 `ModalBottomSheet`).
- `ShelfState`: the cards (immutable `CardUi`, saved through Java `Shelf` on one writer), the apps of each group read off the screen thread. `ShelfGrid`: 2 columns, sizes 1x1, 2x1, 2x2, cards move by translation only (hold = lift 1.05 + tick, drag, or drop on the Remove zone at the top). `Cards.kt`: the contents of each card. `AppCache`: the app list in `cacheDir` and the icon cache.
- `MainActivity`: the settings of one Home screen widget (group, view). `Theme.kt`: colours (white `#FAFAF8`, gold `#B8975A`, optional dark `#1A1A1A`), the spring, and "Remove animations" (all motion off).

Data, widgets, services (Java):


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
- Look: luxury white. Ground `#FAFAF8`, cards `#FFFFFF` with 28 dp corners and a very soft shadow, text `#111111` and `#6B6B6B`, one gold `#B8975A` used sparingly. No green anywhere. Dark mode is optional, in Settings; white is the default.
- Motion: only translation, scale and alpha (never size or padding), 200 to 350 ms, one spring (0.8 / 400). With "Remove animations" on, nothing moves.
- INTERNET was allowed by the owner on 22 Dec 2026 for features that need it (weather first), on one condition: no data of the phone is shared. Every request goes through `Net.java`, which allows only listed hosts; add a host only together with a line in the privacy policy. Notifications, steps, notes and the app list are never sent. Keep the Play Data safety form true to this.
- Hide the text of notifications from banking apps on the shelf and the widgets.
- Never put API keys in the code, a commit or a log.
- Keep the package name `com.appshub.app` and the signing key, or updates will not install over the old version. (It was `com.tulsigroups.apphub` up to 5.4; `com.apphub.app` was tried and Google Play asked to prove ownership of it, so it was dropped. Neither was ever on Google Play. Do not install a build of the Play name on a phone before the app exists in Play Console: the name would be "seen" with the test key.)
- Owner's rule (23 Dec 2026): show a preview BEFORE starting any release build (APK or AAB), and only then build. The preview is the Robolectric pictures of the changed screens (`RenderTest`, `-Pshots=<folder>`), sent to the owner first. Say what a preview cannot show (sheets, hosted widgets, touch, animation).
- Raise `versionCode` in `app/build.gradle` for each release (`build.sh` is gone).
- Keep the stored preference keys, so that an update does not lose the person's cards and groups.
- Step data stays on the phone and is never sent (INTERNET exists only for the weather). Do not add a service, wake-lock or foreground notification for steps.

## Build

- `./gradlew :app:assembleDebug`, `:app:assembleRelease` (the small shrunk APK), `:app:bundleRelease` (the bundle for Google Play). Gradle 8.14.3 through the wrapper, Android SDK 36 (put the path in `local.properties`, which is ignored). The first run downloads a lot; Maven Central may answer 429 when busy, so run it again.
- Play: `keystore.properties` (ignored by git) names the private upload key: `storeFile`, `storePassword`, `keyAlias`, `keyPassword`. Play also asks for a privacy policy and the health and notification declarations in the Console.
- Look at the screens without a phone: `./gradlew :app:testDebugUnitTest` draws Home, Groups, Steps, Settings and Home in dark into `app/build/shots` (`-Pshots=<folder>` to move them) and checks that the sheets and a hold open. The test needs `repo1.maven.org` and `gcp.mirrors.maven.org` once, for Robolectric.
- `build.sh` and `stubs/` were removed: the old aapt route cannot build Kotlin.
- `test.keystore` is the old test key and is in `.gitignore`. Keep a private copy of the upload key too: lose it and updates need Google's help.

## Limits that were already checked

- The phone maker's own Shelf cannot be changed by an app.
- Widgets cannot play video, so Reels cannot run inside one. The Reels and Shorts keys open the page in the app.
- An app cannot read the content of other apps. Only their notifications are available.

## Next

1. Install both APKs on the phone and test: long press on a Weather widget (drag, menu, remove), notification access, adding a group widget.
2. Fix what fails, then try the Gradle build.
3. ArthaNote (`com.arthanote.app`) is a separate project.
