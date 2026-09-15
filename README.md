# JellyfinMusic

An Android music client for [Jellyfin](https://jellyfin.org/), built with
Kotlin and Jetpack Compose.

> **Note:** Most of this project's code was written with AI assistance
> (Claude), directed, reviewed, and tested by the maintainer. If that
> matters to you as a user or contributor, now you know.

## Features

- Browse and play your Jellyfin music library: albums, artists, playlists,
  favorites, genres.
- Background playback via Media3/ExoPlayer, with lock-screen and
  notification controls.
- Synced lyrics via [LRCLIB](https://lrclib.net/).
- Offline downloads, including artwork, that survive the app being
  killed.
- Google Cast (Chromecast) support: casts the full queue (including
  shuffle and repeat) to a connected device, not just the current track.
- Session resume: reopening the app after the background playback
  service was killed picks up right where you left off.
- Playlist management (create, edit, delete).
- Light/dark theme with a customizable accent color.
- Multiple saved servers, with encrypted local token storage.
- Partial internationalization (Portuguese default, English available).

## Tech stack

- Kotlin, Jetpack Compose (Material 3)
- Media3 / ExoPlayer for playback
- Retrofit + kotlinx.serialization for the Jellyfin API
- Coil for image loading
- Google Cast SDK for Chromecast support
- Android `DownloadManager` for offline downloads

## Building

Requires Android Studio (or the command line with Android SDK + JDK 21)
and a `local.properties` file pointing at your Android SDK — see
[BUILD.md](BUILD.md) for details.

```
./gradlew assembleDebug
```

## License

Licensed under the GNU General Public License v3.0 — see
[LICENSE](LICENSE).

## Contributing

Issues and pull requests are welcome.
