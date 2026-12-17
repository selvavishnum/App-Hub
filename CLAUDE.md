# App Hub

A native Android app by Selva Vishnu (Tulsi Groups). Plain Java 8, no AndroidX, no Kotlin, no third-party libraries.
This file carries over the decisions from the claude.ai chat where the apps were built.

## Status

- App Hub 4.0 (`versionCode 4`) builds (Gradle and `build.sh`) and is signed. The AI Compare module was removed from the project.
- Versions 2 to 4 have not been confirmed on a phone yet. Only App Hub 1.0 was seen running (widget with app icons).
- Notification access was blocked on the owner's phone by Android's restricted settings for sideloaded apps.
  Fix on the phone: App info, ⋮, Allow restricted settings, then turn the access on. Not yet confirmed.

## Modules

`app/` is App Hub, package `com.tulsigroups.apphub`:

- `ShelfActivity` (launcher screen): the shelf of cards. Hosts real widgets of other apps by `AppWidgetHost`.
  `ShelfLayout` places cards in 2 columns and detects the long press. `Shelf` stores the cards as JSON.
- `SettingsActivity`: all settings. `Look` stores them. It asks the shelf to act through the extra `ShelfActivity.DO`.
- `MainActivity`: picks the apps of a group, adds Home screen widgets, and is the widgets' configure screen.
- `HubWidget` (4x4) with `HubSmall`, `HubMedium`, `HubFull`: the Home screen widgets. `HubItemsService` fills their lists.
- `NotifyService`: notification listener. Keeps notifications in memory only.
- `OpenActivity`: opens an app, a notification, or a page inside an app.
- `Groups`: My apps, Social, AI, Shopping, Music, Banking, Entertainment, Education, with known package names.
- `ShelfTile`: quick settings tile. `Ui`: shared colors and the bottom sheet.

## Rules

- All text in both apps is English. The owner writes in Tamil and Tanglish: reply to him that way.
- Look: luxury white. White cards, pearl ground `#F6F5F2`, ink `#16181D`, gold `#8A6A3B`. No green anywhere.
- App Hub must never get the INTERNET permission, because it reads notifications.
- Hide the text of notifications from banking apps on the shelf and the widgets.
- Never put API keys in the code, a commit or a log.
- Keep both package names and the signing key, or updates will not install over the old version.
- Raise `versionCode` in `app/build.gradle` and `build.sh` for each release.
- Keep the stored preference keys, so that an update does not lose the person's cards and groups.

## Build

- Android Studio or Gradle: `gradle :app:assembleDebug` (works with Android SDK 34). There is no Gradle wrapper in the project.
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
