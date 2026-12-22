# JellyMusic

<p align="center">
  <a href="#requirements-and-download"><img alt="Android 14+" src="https://img.shields.io/badge/Android-14%2B-3DDC84?logo=android&logoColor=white"></a>
  <a href="https://github.com/ToshGate/JellyMusic/releases"><img alt="Version 1.32.51" src="https://img.shields.io/badge/version-1.32.51-blue"></a>
  <img alt="Kotlin 2.1" src="https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white">
  <a href="LICENSE"><img alt="License GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-green"></a>
  <img alt="Developed with AI" src="https://img.shields.io/badge/developed%20with-AI-orange">
</p>

An Android music client for [Jellyfin](https://jellyfin.org/), built with
Kotlin and Jetpack Compose.

> **Note:** Most of this project's code was written with AI assistance
> (Claude), directed, reviewed, and tested by the maintainer. If that
> matters to you as a user or contributor, now you know.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/home.png" width="160" alt="Home"><br>Home</td>
    <td align="center"><img src="docs/screenshots/library-albums.png" width="160" alt="Library"><br>Library</td>
    <td align="center"><img src="docs/screenshots/album.png" width="160" alt="Album"><br>Album</td>
    <td align="center"><img src="docs/screenshots/player.png" width="160" alt="Player"><br>Player</td>
    <td align="center"><img src="docs/screenshots/lyrics.png" width="160" alt="Synced lyrics"><br>Synced lyrics</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/queue.png" width="160" alt="Queue"><br>Queue</td>
    <td align="center"><img src="docs/screenshots/podcast.png" width="160" alt="Podcast"><br>Podcast</td>
    <td align="center"><img src="docs/screenshots/offline-albums.png" width="160" alt="Offline mode"><br>Offline mode</td>
    <td align="center"><img src="docs/screenshots/search.png" width="160" alt="Search"><br>Search</td>
    <td align="center"><img src="docs/screenshots/home-light.png" width="160" alt="Light theme"><br>Light theme</td>
  </tr>
</table>

The interface is shown in Portuguese, the default language. Every artist, album,
podcast, cover and lyric in these pictures is made up.

## Features

- Browse and play your Jellyfin music library: albums, artists, playlists,
  favorites, genres.
- Background playback via Media3/ExoPlayer, with lock-screen and
  notification controls.
- Synced lyrics via [LRCLIB](https://lrclib.net/).
- Offline downloads, including artwork, that survive the app being
  killed.
- Redesigned interface: floating mini player, full-screen player with
  queue and synced lyrics, rounded cards, Plus Jakarta Sans.
- Download whole albums or artists, see what is already downloaded, and
  remove it in one go; dedicated offline mode.
- Google Cast (Chromecast) support.
- Podcasts: episodes (audio and video) with playback speed, resume
  position and a video view.
- Android Auto browsing and search, plus launcher shortcuts (continue
  listening, favorites, podcasts, search).
- Optional diagnostic log that stays on the phone until you share it, with
  tokens and passwords masked.
- Session resume: reopening the app after the background playback
  service was killed picks up right where you left off.
- Playlist management (create, edit, delete).
- Light/dark theme with a customizable accent color.
- Encrypted local token storage.
- Partial internationalization (Portuguese default, English available).

## Tech stack

- Kotlin, Jetpack Compose (Material 3)
- Media3 / ExoPlayer for playback
- Retrofit + kotlinx.serialization for the Jellyfin API
- Coil for image loading
- Google Cast SDK for Chromecast support
- Android `DownloadManager` for offline downloads

## Requirements and download

Android 14 (API 34) or newer. The signed APK is attached to each
[release](https://github.com/ToshGate/JellyMusic/releases) as
`JellyMusic.v<version>.apk`. Current version: **1.32.51**.

Versions up to 1.22.1 used a different package name and signing key, so newer
versions install as a separate app: sign in again and uninstall the old one.

## Building

Requires Android Studio (or the command line with Android SDK + JDK 17+)
and a `local.properties` file pointing at your Android SDK — see
[BUILD.md](BUILD.md) for details.

```
./gradlew assembleDebug
```

The app bundles the Plus Jakarta Sans font (SIL Open Font License 1.1,
see `licenses/PlusJakartaSans-OFL.txt`) and the player control icons from
Tabler Icons (MIT, see `licenses/Tabler-Icons-MIT.txt`).

## License

Licensed under the GNU General Public License v3.0 — see
[LICENSE](LICENSE).

## Contributing

Issues and pull requests are welcome.
