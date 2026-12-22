# Building JellyMusic

Requirements: Android Studio (recent, supporting AGP 8.13), JDK 17+, Android
SDK 36. The Gradle wrapper (8.14.5) is included. minSdk is 34 (Android 14).

## Debug build

Android Studio: `File > Open` the project folder, accept the Gradle sync,
then run on a device or emulator with Android 14+.

Command line (with `ANDROID_HOME` set):

```bash
./gradlew assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

## Release build (signed)

1. Create a keystore once and keep it safe (losing it means you can no
   longer update the installed app):

   ```bash
   keytool -genkeypair -v -keystore jellymusic.jks -alias jellymusic \
     -keyalg RSA -keysize 2048 -validity 10000
   ```

2. Create `keystore.properties` in the project root (it is git-ignored):

   ```
   storeFile=jellymusic.jks
   storePassword=...
   keyAlias=jellymusic
   keyPassword=...
   ```

3. Build:

   ```bash
   ./gradlew assembleRelease
   ```

   Output: `app/build/outputs/apk/release/app-release.apk`.
   Without `keystore.properties` the release APK is built unsigned.

The release build uses R8 (minify + shrink resources). Rules are in
`app/proguard-rules.pro`. **Always install and test the release APK on a
device before publishing**: R8 problems only show up there, not in debug.

## Release checklist

- Bump `versionName` and `versionCode` in `app/build.gradle.kts`.
- Update `CHANGELOG.md` and the release notes (`RELEASE_NOTES.md`).
- `./gradlew assembleRelease`, install it, and run through the main flows:
  login, playback in background, queue/lyrics, downloads, offline mode.
- Tag the commit `vX.Y.Z` and attach the APK to a GitHub release.
