# JellyMusic 1.32.51

Big update since 1.22: new look, podcasts, Android Auto and a diagnostic log.
Requires Android 14 or newer. Download `JellyMusic.v1.32.51.apk` below.

## What's new since 1.22

- **New interface**: floating mini player and pill navigation bar, full-screen
  player with queue and synced lyrics, rounded cards, Plus Jakarta Sans font and
  Tabler icons.
- **Downloads**: download, see and remove whole albums or artists; dedicated
  offline mode.
- **Podcasts**: episodes with audio or video, playback speed (kept between
  episodes), resume position, full-screen video.
- **Android Auto**: browse albums, artists, playlists and favorites, play and
  search by voice or keyboard.
- **Launcher shortcuts**: continue listening, favorites, podcasts, search.
- **Settings**: short explanations behind an (i) button, "update library" per
  music library on the Jellyfin server (admin account required), cache size.
- **Diagnostic log** (Settings → Registo): stored on the phone, tokens and
  passwords masked, shared only when you choose to.
- **Jellyfin 12.0 compatibility** (new authorization scheme).
- **Chromecast** support.

## Recent fixes (1.32.44 – 1.32.51)

- Android Auto lists the app and answers folders and search correctly.
- A podcast episode restored on app start no longer opens in the music player.
- "Continue" shortcut resumes playback and opens the player.
- Cache value aligned in Settings.

Full list: [CHANGELOG.md](https://github.com/ToshGate/JellyMusic/blob/main/CHANGELOG.md)

## Installing

**Coming from v1.22.1 or earlier:** this is installed as a separate app, not as
an update. The package name changed (`com.jellyfinmusic.player` →
`com.jellymusic.player`) and so did the signing key. Install the new version,
sign in again and download your offline music again, then uninstall the old
app. Uninstalling it removes its settings and downloads.

> Most of this project's code was written with AI assistance (Claude),
> directed, reviewed and tested by the maintainer.
