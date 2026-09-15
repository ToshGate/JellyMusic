# Changelog

All notable changes to this project are documented here. Dates use YYYY-MM-DD.

## [Unreleased]

### Fixed
- Compatibility with Jellyfin 12.0: the server removed its legacy
  authorization headers/query parameter (`X-Emby-Authorization`,
  `X-Emby-Token`, `api_key=`) entirely. Login still worked against a
  12.0 server (a separate code path), but every subsequent request —
  browsing the library, streaming, downloads — was being rejected,
  since they relied on the now-removed legacy scheme. Switched to the
  standard `Authorization: MediaBrowser ...` header and the `ApiKey=`
  query parameter, which also keeps working against older servers.
- Chromecast: local playback now resumes exactly where casting left off
  when disconnecting, instead of staying frozen at the position/track from
  when casting started.
- Chromecast button icon now follows the app's theme color instead of
  being fixed white.

## 1.19.0 – 1.21.2 — Chromecast: full queue support

The Chromecast integration grew from casting a single track to owning the
whole playback queue.

### Added
- The full queue (not just the current track) is sent to the Chromecast
  device, including shuffle and repeat state, so casting survives the app
  being backgrounded or brief network hiccups.
- Next/previous now use Chromecast's own native queue navigation instead of
  reloading a single track manually.
- Shuffle and repeat toggles made mid-session sync to the connected
  Chromecast device.
- Tapping a queue item jumps directly to it, both locally and while
  casting.
- Now-playing info (title, artist, album, artwork), lyrics, and the
  favorite/download/artist/album actions in the Player all reflect the
  Chromecast's real playback state while connected, instead of the local
  player (which stays paused throughout a cast session).

### Changed
- Shuffle order for casting is computed by the app itself and sent
  pre-ordered, rather than relying on Chromecast's native shuffle mode —
  the Cast SDK only reports a small window of the queue back to senders,
  which made a full queue view impossible with the native approach.

### Fixed
- Several correctness issues in queue/position tracking during casting
  (wrong track identified as "current" after a reorder, playback
  restarting when toggling shuffle, the displayed queue getting stuck on
  the wrong track, the progress bar briefly showing an incorrect position
  during track transitions) — all traced back to the same root cause:
  translating an index between two independently-tracked orderings is
  fragile. Fixed by identifying the current track by a stable identifier
  everywhere, never by raw index.
- A startup crash caused by a Kotlin property being referenced before its
  own initialization had completed.
- A crash when starting a cast session, caused by an unboxed nullable
  value returned from the Cast SDK.
- A race condition in the Cast connection lifecycle where the queue could
  be sent to the device before the app had started listening for its
  status updates.

## 1.16.0 – 1.18.1 — Playback reporting, library additions, code audits

### Added
- The app now reports playback progress to the Jellyfin server (start,
  periodic progress, stop), enabling Jellyfin's own "Continue Listening"
  and recently-played features, which never worked before this.
- New "Recently played albums" option for the Home screen's third shelf,
  built client-side since Jellyfin only tracks play history at the track
  level, not the album level.

### Changed
- Standardized the track-fetch limit used by all "shuffle play" actions
  (genre, artist, favorites, library) to 2000 tracks.

### Fixed
- Coroutine scopes in the playback and Cast managers were never
  cancelled, leaking after the app closed.
- A logged download URL exposed an access token; removed from the log.
- Several rounds of dead code removal (unused functions, a duplicated
  "is favorite" check reimplemented in four places) and minor performance
  fixes (missing stable list keys) found during two full-codebase audits.

## 1.12.0 – 1.15.1 — Chromecast (basic), configurable home shelf

### Added
- Basic Chromecast support: casting the current track, with play/pause/
  seek and the Player's controls following the Chromecast session once
  connected.
- The Home screen's third shelf is now configurable (Settings → Home):
  Artists (discovery), Continue Listening, or Recently Played.

### Fixed
- Starting new playback from any screen while casting now properly stops
  local audio and casts the new content, instead of starting a second,
  parallel local playback alongside whatever was already casting.
- Several Chromecast bugs around lyrics not loading, duration not
  updating, and playback restarting unexpectedly when reopening the
  Player mid-cast.
- Genre and artist shuffle now mixes across the whole result set instead
  of shuffling within each album separately, which wasn't a genuine
  shuffle.

## 1.10.0 – 1.11.4 — Chromecast (introduced)

### Added
- Chromecast support, phase one: the phone acts as a remote control, the
  Chromecast streams directly from the Jellyfin server. Getting a working
  Cast button and device picker required several fixes around this app's
  theme not being based on `Theme.AppCompat`, which some of the Cast
  SDK's classic Android View components require even though the rest of
  the app is built with Compose.

### Fixed
- The Cast device picker requires the local network permissions Android
  expects for device discovery (Wi-Fi state, nearby devices) — casting
  silently failed to find any devices without them.

## 1.7.0 – 1.9.7 — Session resume, floating controls, library UX

### Added
- The app now resumes the previous playback session (track, queue,
  position, shuffle, repeat) if the background playback service was
  killed by the system, instead of losing everything.
- Redesigned bottom playback controls as floating, translucent docks over
  scrolling content, instead of reserving fixed space.
- The Library screen's title collapses on scroll to free up space.

### Fixed
- Image loading performance: capped concurrent image decode/network
  requests and disabled respecting the server's HTTP cache headers, which
  had been preventing the local image cache from ever being used.

## 1.0.0 — First stable release

After 68 beta iterations: multi-server login, favorites, synced lyrics
(LRCLIB), offline downloads (including artwork), playlist management,
light/dark theme with a customizable accent color, partial PT/EN
localization, and a full player (shuffle, repeat, floating dock, gestures,
queue view).

## 1.0.0-beta1 – beta68 — Initial development

The app's core was built over 68 beta iterations, including:

- Jellyfin authentication over HTTPS, with encrypted local token storage
  and support for multiple saved servers.
- Background playback via Media3/ExoPlayer, with lock-screen and
  notification controls.
- Browsing: Home (recents, albums, artists, playlists, favorites),
  Search (including genre browsing), Library (albums/artists/playlists/
  favorites tabs), Artist and Album screens.
- Full-screen player with artwork, synced lyrics, queue view, shuffle/
  repeat, swipe gestures, and a floating mini-player.
- Offline downloads via Android's `DownloadManager`, surviving the app
  being killed, with a dedicated downloads management screen.
- Playlist creation, editing, and deletion.
- Configurable playback quality (bitrate cap; transcoding, when needed,
  always happens server-side).
- Light/dark theme with a customizable accent color.
- Partial internationalization (Portuguese default, English available).
