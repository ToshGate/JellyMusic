# Changelog

All notable changes to this project are documented here. Dates use YYYY-MM-DD.

## 1.32.51 — 2026-12-12

### Fixed
- Android Auto: `onGetItem` answered "bad value" (-3) for every folder the car listed (Álbuns, Artistas, Listas,
  Favoritos, Recentes, and each album / artist / playlist). Those items are now answered, so the car can read
  their titles without an error.
- Android Auto search: a double space from the car's keyboard ("nome  artista") gave 0 results; whitespace in the
  query is now collapsed.

## 1.32.50 — 2026-12-12

### Fixed
- Android Auto never listed the app. The session's `onConnect` granted `DEFAULT_SESSION_COMMANDS`, which has
  no library commands; Media3's legacy browser stub then refused the browse connection before our
  `onGetLibraryRoot` was ever called (the car's log showed AA binding, being accepted and unbinding ~150 ms
  later, with no `onGetLibraryRoot` at all). It now grants `DEFAULT_SESSION_AND_LIBRARY_COMMANDS` (plus the
  app's own commands), so Android Auto and the Assistant can browse the library.

## 1.32.49 — 2026-12-11

### Fixed
- A podcast episode restored when the app opens showed up in the music player (shuffle/repeat, no speed or
  video buttons) and failed with error 3003 ("container unsupported"). When the app rebuilt its queue from the
  player's own items it turned every item into a song, losing the episode's type, show and picture track, and
  then saved that. The rebuild now keeps what the app already knows (and what it knows about episode ids).
  An episode saved in the broken way before this fix must be played again once to be saved correctly.

## 1.32.48 — 2026-12-11

### Fixed
- Settings: the cover-cache size ("250 MB") was bottom-aligned and sat lower than the setting's title once the
  (i) button made the title row taller; it is now vertically centred with the title.

## 1.32.47 — 2026-12-11

### Changed
- Settings: the explanatory text under each setting (playback quality, cover cache, Wi-Fi-only downloads,
  LRCLIB lyrics, diagnostic log, library update) moved behind a small Tabler `info-circle` (i) next to the
  setting's title, in the accent colour. Tapping it shows or hides the text under that setting.

## 1.32.46 — 2026-12-11

### Added
- Settings → Bibliotecas: **Atualizar «<biblioteca de música>»** for each music library of the server.
  It asks Jellyfin (`POST /Items/{id}/Refresh`, recursive, default modes) to look for new and changed
  files, like "Scan library" on the dashboard. Needs an administrator account; the app tells the user
  when it was requested, denied (401/403) or failed. Logged under `Biblioteca`.

## 1.32.45 — 2026-12-11

### Fixed
- Launcher shortcut **Continuar a ouvir** opened the app but neither resumed playback nor opened the
  player: consuming the shortcut cancelled the coroutine that waits for the restored session. The wait
  now runs in its own scope, opens the player and asks for playback until it really starts (logged
  under `Atalho`).

## 1.32.44 — 2026-12-11

### Added
- Launcher long-press menu on the app icon with four shortcuts: **Continuar a ouvir** (resumes the
  last session and opens the player), **Favoritos** (Biblioteca → Favoritos), **Podcasts**
  (Biblioteca → Podcasts, or Artistas when no podcast library is chosen) and **Pesquisar**.
  Coloured rounded-square icons with Tabler glyphs, like the other apps' menus. Works whether
  the app is closed or already open.

## 1.32.43 — 2026-12-10

### Added
- Log: the media service now records every bind and unbind with the intent action (browse
  connection from Android Auto versus session connection), to find out why Android Auto connects
  to the service but never asks for the library.

## 1.32.42 — 2026-12-10

### Changed
- Podcast on Cast: the speed button and the picture / audio button are hidden while casting
  (the speaker plays the sound only, at normal speed), and the picture is not shown. They come
  back when the Cast session ends.

## 1.32.41 — 2026-12-10

### Fixed
- Full-screen video: the elapsed time, the duration, the speed button and the minimize button are
  on the same line again (the duration had slipped above the buttons since 1.32.36). The line is
  pulled up a little and the minimize button is 36 dp so the times stay close to the bar.

## 1.32.40 — 2026-12-10

### Changed
- Podcast player: the speed button shows icons (Tabler multiplier 1x, 1.5x, 2x) instead of text.
  Tabler has no 1.25x, so that one was drawn in the same style (narrower digits, 1.75 stroke).
  Full screen keeps its text chip.

## 1.32.39 — 2026-12-10

### Changed
- Podcast player: the video now sits in the same rounded square as the artwork, centred, with
  black bars above and below (16:9) instead of a smaller rounded rectangle, so the title and
  controls stay at the same place and the picture matches the artwork's size. The full-screen
  button moved to the square's bottom-right corner.

## 1.32.38 — 2026-12-10

### Changed
- Podcast player: the playback speed you choose is now kept (between episodes and after closing
  the app); music always plays at 1x. The speed button (1x, 1.25x, 1.5x, 2x) is now also on the
  player page, to the left of the picture / audio button (full screen uses the same setting).
- Podcast player: swiping the picture left/right to change episode is off (music keeps it).
- Closing the player no longer resets the speed to 1x.

## 1.32.37 — 2026-12-10

### Fixed
- Podcast video: after leaving full screen the picture came back black on the player page (it
  only returned after minimizing the player or switching video → sound → video). The picture
  views are now tracked, so when the full-screen one is released the player page's view takes the
  picture again. The log now records when a picture view is connected or released.

## 1.32.36 — 2026-12-09

### Changed
- Full-screen video: the progress bar is closer to the times (about 20 dp between the bar and
  the numbers instead of 48 dp, as in the reference). Speed and the minimize button stay where
  they were.

## 1.32.35 — 2026-12-09

### Changed
- Podcast episodes no longer show the shuffle and heart buttons in the system player
  (notification, lock screen, media output panel): only previous / play-pause / next.

## 1.32.34 — 2026-12-09

### Changed
- The Chromecast button moves to the left edge of the player's bottom row, as far from the
  edge as the queue button is from the right one.

## 1.32.33 — 2026-12-09

### Changed
- Music on the Chromecast no longer follows the playback quality of Definições (undoes that
  part of 1.32.32): on an unlimited connection limiting it makes no sense. FLAC, Ogg, M4A / AAC
  and WAV tracks are always sent as the original file; anything else as the MP3 the server makes.

## 1.32.32 — 2026-12-08

### Changed
- Music on the Chromecast now follows the playback quality of Definições. With a limit
  (Muito alto ... Baixo) the server sends an MP3 no bigger than it (verified on the test server:
  a 354 kbps MP3 comes out at 96 kbps with "Normal"); with Automático nothing is limited.
- With Automático, FLAC, Ogg (Vorbis / Opus), M4A (AAC) and WAV tracks are sent to the
  Chromecast as the original file, with the right content type, instead of an MP3 transcode:
  quicker to start and jumps in the progress bar are immediate. Anything else, or a track whose
  format is not known, goes as before (MP3 made by the server).

## 1.32.31 — 2026-12-08

### Added
- Podcast episodes on the Chromecast: they are sent as the audio-only HLS playlist (the same
  stream the phone plays, under its own device id) with the episode's length, so the Chromecast
  starts at the right point at once and a jump in the progress bar or ±15 s is instant. Before,
  the progressive MP3 transcode (no length, no byte ranges) made it read everything up to the
  starting point: 3 minutes at 70 min into an episode (seen in the log).

## 1.32.30 — 2026-12-08

### Added
- Cast diagnostics in the log: what the Chromecast reports (player state, idle reason, current
  item), whether it accepted the queue, the first stream URL (keys blanked) and, for a session
  that ends or fails, the SDK's own name for the numeric error code.

## 1.32.29 — 2026-12-08

### Changed
- The Chromecast button is back, in the player's bottom row, to the left of the lyrics button
  (of the picture / audio switch for a podcast episode).

## 1.32.28 — 2026-12-08

### Added
- Definições › Registo › "Guardar no telemóvel": copies the log to Downloads/JellyMusic.

### Fixed
- The lyrics lookup asked for the length of the *previous* track (the player's duration is
  stale for a moment after a change), so lyrics could come back wrong or not at all. It now
  uses the track's own length.
- No lyrics lookup for podcast episodes (it only sent their titles to LRCLIB for nothing).
- The log no longer writes whole lyrics, only a one-line summary.

## 1.32.27 — 2026-12-08

### Added
- Diagnostic log (Definições › Registo): the app keeps a file with what it does (Android Auto
  connections accepted or refused with the client's package, every library call the car makes
  with its result and time, service start/stop, playback errors, crashes, the screen going
  visible/hidden). It can be switched off, shared and cleared there. At most 2 MB, tokens and
  API keys are blanked, and it never leaves the phone unless shared.

### Changed
- All of the app's `Log` calls go through that log too.

## 1.32.26 — 2026-12-08

### Added
- Video episodes in HEVC (H.265) and AV1 are now played as they are (no transcode on the
  server) when the phone decodes them in hardware; otherwise the server's H.264 transcode is
  used as before.

### Changed
- An episode that Jellyfin has as watched is unmarked when it starts being heard again, so it
  shows as in progress (the server also resets its play count). It is marked again when it ends.
- Episode audio asks the server for the HLS playlist directly instead of going through the
  master playlist, saving about 0.7 s when switching between audio and video.

## 1.32.25 — 2026-12-08

### Fixed
- Choosing another episode (or track) while one was playing reported the old one as stopped
  at the *new* one's starting position (the state was overwritten with it first). On Jellyfin
  the old episode went back to 0 or, when the new one started late enough, past 90% of the
  old one's length and was marked as watched. The one that is left is now reported at its
  own position, before the queue changes, and only once.

## 1.32.24 — 2026-12-08

### Fixed
- Listening progress sent to Jellyfin: with the screen off nothing refreshed the position the
  app kept (it is only polled while the app is on screen), so the reports every 30 s, the
  one when the track changed and the one when playback was stopped carried a position that
  could be minutes old; an episode that ended by itself was not reported as finished. Now
  the position is read when it is reported, and the end of a track is reported where Media3
  says it ended (or at its full length when it ended by itself).
- The show's page showed what was heard from the list loaded when it was opened. It is now
  reloaded when the player is closed and when the app comes back, so it matches Jellyfin.

## 1.32.23 — 2026-12-08

### Reverted
- The change of 1.32.22 (keeping the items the app already knew when the queue is rebuilt
  after being changed from outside) is taken out: with it the podcast stopped loading on the
  phone. The code is the one of 1.32.21 again.

## 1.32.21 — 2026-12-08

### Changed
- Podcasts have no shuffle: the "Reproduzir aleatoriamente" button is gone from the show's
  page, and starting a queue of episodes switches the shuffle and repeat modes off (a
  music queue could leave them on, with no button in the episode player to turn them off).
- The next episodes are no longer asked about in advance. In video mode, an episode
  reached by itself or by "next" gets its stream with the picture when it starts (a short
  cut at that moment); in audio mode nothing changes.

## 1.32.20 — 2026-12-08

### Changed
- Switching a video episode between audio and picture: the position to go back to is read
  after the server answers, not before (the episode kept playing meanwhile, so the switch
  used to repeat that stretch of sound); and a still valid answer (5 min) is reused instead
  of asking the server again.
- The position of an episode is refreshed once a second (it was 5 times a second in the
  player and 4 in full screen), and in full screen only while the controls are on screen.
- The shuffled order of the queue is worked out when the queue, the shuffle mode or the
  track changes, not on every refresh of the position.

## 1.32.19 — 2026-12-07

### Changed
- Every back / forward 15 s icon (podcast player and full screen video) is now Tabler's
  `ti-rewind-backward-15` / `ti-rewind-forward-15`, with the number part of the icon,
  instead of a rotate arrow with a "15" written over it.

## 1.32.18 — 2026-12-07

### Fixed
- The "audio only" headphones icon had its right ear cup 2 units lower than the left one
  (a typo in the path); it now matches Tabler's `ti-headphones`.

## 1.32.17 — 2026-12-07

### Fixed
- Full screen video, closer to the reference: the back / forward 15 icons are now an open
  circle with the arrow at the top (back: arrow to the left, forward: to the right) with a
  bold "15" over it - before they were swapped and the number overlapped the arrow; the
  bar is a thin line with a small round thumb (it was a thick pill); the play button,
  title, show name and times are smaller, in the proportions of the reference.

## 1.32.16 — 2026-12-07

### Changed
- Full screen video redone as in the reference picture: the picture is dimmed, the title
  and the show's name sit at the top left, back 15 / play-pause (big white circle) /
  forward 15 are in the middle, and the bar with the times (and the speed and the
  "leave full screen" button at the right) is at the bottom. No previous / next buttons
  here. The ±15 taps also wait 1 s after the last one before the seek. Everything still
  fades out after 5 s without a touch.

## 1.32.15 — 2026-12-07

### Changed
- Full screen video: the controls (top bar and bottom controls) fade out after 5 s
  without a touch on the screen; touching it brings them back. Any touch, including
  dragging the bar, restarts the 5 s.

## 1.32.14 — 2026-12-07

### Changed
- Full screen video: the "Só áudio" button is gone (the switch is in the player) and the
  speed (1x) sits to the right of +15.

## 1.32.13 — 2026-12-07

### Changed
- Podcast episodes: the next one is the one above in the list (the newer one), not the
  one below as with music. Tapping an episode plays it and then goes up the list;
  previous goes down. "Reproduzir tudo" and "Aleatório" are unchanged.

## 1.32.12 — 2026-12-07

### Changed
- Minimising the player while a video episode plays no longer turns it into audio only:
  the picture goes to the mini player, in the place of the artwork, and keeps playing
  (no cut in the sound). Opening the player again puts it back there. Leaving the app
  (Home, lock screen) or dismissing the mini player is still audio only.

## 1.32.11 — 2026-12-07

### Fixed
- Choosing another episode from the show's list while one was playing could bring the
  one that was playing back: switching on the picture swapped the old episode's stream
  and then moved playback to it again (it was still in the same list). It no longer
  touches an episode that is not the one playing.

## 1.32.10 — 2026-12-07

### Fixed
- Skipping to the next / previous podcast episode (or the next one starting when an
  episode ends) now resumes it where it was left, like opening it from the show's page,
  instead of always from 0.

## 1.32.9 — 2026-12-07

### Fixed
- **A podcast episode restored after the app was closed** (the "paused, ready to play"
  state on opening) is an episode again: it keeps its show (header "A reproduzir do
  podcast", the show's name, "Ir para o podcast", the show's picture), has no heart,
  lyrics button or shuffle/repeat, and a video episode is played with the audio-only
  stream instead of the whole file. Before, the saved queue only remembered
  title / artist / album, so it came back looking like music.

### Changed
- Back / forward 15 s: the taps are added up and the seek happens one second after the
  last tap (several taps = one seek). Meanwhile the counter and the bar already show
  where it will go.

## 1.32.8 — 2026-12-07

### Changed
- Player for a **podcast episode**:
  - the header says "A reproduzir do podcast" with the podcast's name (tap opens the podcast);
  - shuffle and repeat are replaced by **back 15 s** and **forward 15 s**;
  - the favourite heart is gone (player and the compact header of the queue view);
  - the "..." menu has "Ir para o podcast" instead of "Ir para o artista" and "Ir para o álbum";
  - tapping the show's name under the title also opens the podcast.

## 1.32.7 — 2026-12-07

### Changed
- Starting a podcast episode no longer waits for the server (it could take up to 2.5 s):
  it resumes at once from the last position the app reported, else the one in the list.
  The server is asked in the background, and if another device moved the position by
  more than 10 s, the episode jumps there in its first seconds.
- Dragging the progress bar in the player now shows, in the left counter, the time
  where it will resume (music and podcasts, as in full screen).

### Added
- `ToTest.md`: the tests of the podcast work that are not done yet.

## 1.32.6 — 2026-12-07

### Fixed
- A podcast episode now **resumes where it was left**. Starting an episode (from the
  show, from the search, "Reproduzir" or the shuffle button) asks the server for its
  saved position at that moment and starts there; before, it always started at 0
  unless the app had been closed with it playing. Not resumed when the episode was
  listened to the end, was barely started (under 5 s) or is in its last 15 s.

### Changed
- Back to how 1.32.4 switches between picture and audio only: no always-on video
  stream on Wi-Fi (1.32.5 is withdrawn); the sound can pause for 1 to 3 s when the
  stream is swapped (first switch to picture, closing the player, leaving the app).

## 1.32.4 — 2026-12-07

### Changed
- Video in the player: the picture is now centred where the artwork's centre is and
  the title, artist and controls no longer move (the picture sits inside the
  artwork's square).
- Switching between picture and audio only with the player's button no longer
  stops the sound: it only turns the picture track off or on (no new stream). The
  stream goes back to audio only (which can pause the sound for a moment) when the
  player is closed or the app is left; the first switch to picture after that
  swaps the stream again.

## 1.32.3 — 2026-12-07

### Fixed
- Durations over an hour are shown as hours: 3:02:54 instead of 182:54 (player
  position and length, track info) and "3 h 02 min" instead of "182 min" in a
  show's episode list.

## 1.32.2 — 2026-12-07

### Added
- **Podcasts.** Settings has a new **Bibliotecas** section that lists the server's
  series libraries; each one has a switch. Nothing is shown as podcasts until one
  is switched on.
- With a library on, **Biblioteca** gets a **Podcasts** pill (the shows, A-Z, round
  pictures like the artists, with the number of episodes) and **Procurar** gets
  "Podcasts" and "Episódios" sections in its results.
- A show opens like an artist: picture, name, play / shuffle, and its episodes
  newest first, each marked as video or audio, with a progress bar and "ouvido".
  Tapping an episode plays it and queues the ones after it.
- **Video in the player.** A video episode opens the same player as the music, with
  the picture where the artwork is. Podcasts have no lyrics, so the lyrics button is
  now a switch between picture (video icon) and audio only (headphones icon); it is
  not shown for audio-only episodes. A button on the picture opens it full screen
  (landscape, progress bar, play/pause, previous/next, -15 / +15 s, speed, "Só áudio").
- **Closing the player, leaving the app or locking the screen turns the picture off**:
  the episode goes on from the same second as audio only (audio-only HLS stream, so
  no video is downloaded in the background).
- The picture is played as is when the phone can (H.264 / HEVC / VP9 in MP4 or
  Matroska), otherwise the server transcodes it (HLS, H.264 + AAC). The quality
  setting applies.
- Progress is reported to Jellyfin as for music, so episodes get marked as played.

### Not yet
- Android Auto and Chromecast do not show podcasts.
- An episode restored from a saved queue after the app was closed is played from
  the original file (audio only) instead of the audio-only stream.

## 1.31.20 — 2026-12-07

### Changed
- **Notification / lock screen / media output panel**: besides previous, play/pause
  and next there are now two extra buttons, like Spotify's: **shuffle** on the left
  (bright when on, dimmed when off) and a **heart** on the right (filled when the
  track is a favourite). The heart uses the same server call as the app's hearts,
  so the app follows it and the other way round. The favourite state of a track is
  read from the server when the track starts.
- The notification's small icon is now the app's own mark (it was Media3's generic
  play symbol).

## 1.31.19 — 2026-12-07

### Added
- **Definições > Início: "Mostrar Álbuns recentes"** switch, to hide that shelf of
  Início (on by default).

## 1.31.18 — 2026-12-07

### Added
- **"Redescobrir" row at the top of Início**: a carousel of up to 8 suggestion cards
  (albums, playlists and tracks), each tagged with why it is there, with a play
  button on the artwork and an "Outras" button that draws a new set. Tapping a card
  opens the album / playlist (a track plays). A new set is drawn each time Início
  is loaded or pulled to refresh.
  Categories: Há muito que não ouves (albums whose tracks were played longest
  ago), Nunca ouvido (albums not played through yet), Das tuas listas, Dos teus
  favoritos, Ao acaso (random tracks).
- **Definições > Início**: "Mostrar Redescobrir" switch (the whole row on/off) and,
  when it is on, one switch per category to choose what may appear. Changes apply
  immediately.
- New icon: Tabler "refresh".

## 1.31.17 — 2026-12-07

### Fixed
- **The quality drop-down (and the theme / language ones) changed size** depending on
  the selected option: only the selected row had room for the tick, so the menu
  was wider or narrower and the labels shifted. Every row now reserves the tick's
  space, so the menu is always the same size.

## 1.31.16 — 2026-12-07

### Fixed
- **Signing out did not stop the music**: it kept playing (and could be controlled
  from the notification). Signing out now stops playback, clears the queue and
  the saved "resume" state, and disconnects Cast.

## 1.31.15 — 2026-12-07

### Changed
- **One icon set for the whole app: Tabler Icons (outline, MIT).** Every icon
  (navigation, back, menus, search, favourite heart, downloads, settings, login,
  sheets, the player...) now comes from `ui/theme/TablerIcons.kt` instead of mixing
  with the Material icons. A favourite is the filled heart (red); a non-favourite
  the outline one. The 1.31.14 icon files in `res/drawable` were folded into it.

## 1.31.14 — 2026-12-07

### Changed
- **Lyrics view simplified.** The artwork and heart are gone from it: the header
  shows just the track title and artist (centred), and the lyrics take the
  screen. Lines are left-aligned and a bit smaller (16 sp; the current line
  19 sp), and the current line sits about a third of the way down instead of the
  middle. Lines fade out over 26 dp at the top and at the bottom of the lyrics.
- **Player control icons** (shuffle, previous, play/pause, next, repeat, lyrics,
  queue) are now the Tabler Icons outline set (MIT, `licenses/Tabler-Icons-MIT.txt`).

## 1.31.13 — 2026-12-07

### Changed
- **Player header:** when the queue was started from a playlist it says
  "A reproduzir a lista" + the playlist's name (tap opens the playlist), instead
  of the current track's album. Remembered across restarts; a queue started from
  the car or anything else that is not a playlist shows the album as before.
  "Ir para o álbum" in the player menu always opens the track's album.

## 1.31.11 — 2026-12-06

### Fixed
- **Playlists showed "Disco 1 / Disco 2 / Disco 1" headers** between tracks (each
  track's disc number from its own album). Playlists have no disc headers now.

### Changed
- **Playlists:** tracks are numbered 1, 2, 3... in list order (they showed the
  number each track has on its own album). Albums are unchanged.
- **Playlists:** the small circle where the artist goes (a playlist has none) now
  shows the Jellyfin logo instead of an empty circle.

## 1.31.9 — 2026-12-06

### Fixed
- **Quality choice and transcoded tracks never played** — the real cause was the
  missing HLS module of the player (`media3-exoplayer-hls`); without it no
  transcode could be read. Module added.
- **Slower start of playback.** On "Automático" the track starts immediately
  (no server round trip first). With a quality limit the app waits at most 2 s
  for the server's answer, then falls back to the plain URL.
- A transient error while a track is being swapped to its resolved URL no longer
  flashes an error message (2.5 s grace period).

### Changed
- Look-ahead resolution of the next 3 tracks and the one-time retry of a failing
  track moved from the controller to the playback service (`StreamCoordinator`),
  so it also works when playback is driven by Android Auto, Assistant or a headset.
- The app queue is now synchronised from the player when the queue is started
  from outside the app (e.g. the car).

### Added
- **Android Auto**: the playback service is now a `MediaLibraryService` with a
  browse tree (Álbuns, Artistas, Listas, Favoritos, Recentes), voice search and
  the manifest declaration (`automotive_app_desc.xml`). Only the app itself and
  known Google clients (Android Auto, Assistant) may connect; refused
  connections are logged with tag `JellyAuto`.

## 1.31.8 — 2026-12-06

### Fixed
- **A track did not start (nor show its length) when the quality limit was
  below its bitrate** (even "Alta 320" for a higher-bitrate file); only
  Automático worked. When the server has to transcode, it answers the
  universal URL with an HLS playlist, which the player cannot read as a plain
  file. Tracks are now resolved with the server first (see below).

### Changed
- **Stream resolution like Jellify (PlaybackInfo).** Before a track plays, the
  app asks the server (`POST Items/{id}/PlaybackInfo`, with a device profile and
  the quality ceiling) how it will play: the original file, or an HLS
  transcode (AAC) with the right MIME type, so length and seeking work for
  transcoded tracks too. The track being started is resolved first (4 s limit,
  then the plain URL); then the next 3 tracks *in real play order* (shuffle and
  repeat included) are resolved in parallel and their URLs swapped in the
  queue (the shuffle order is put back after each swap). Answers are reused
  for 5 minutes and dropped when the quality changes. Downloaded tracks are not
  asked about.
- **Automatic retry:** if a track fails to play (e.g. it was reached before its
  answer arrived), the app asks the server again, swaps the URL and resumes at
  the same position, once per track.
- **Playback reports carry the PlaySessionId and the real PlayMethod**
  (DirectPlay / Transcode). The server uses them to keep a transcode alive while
  playing and to stop it when the track ends (before, transcodes were left
  running until they timed out).
- **Quality presets:** Automático, Muito alto (320 kbps), Alto (160 kbps),
  Normal (96 kbps), Baixo (24 kbps). The selector shows only the names; the
  kbps are in the note below it. Saved settings are migrated (old Alta 320 ->
  Muito alto, Média 192 -> Alto, Poupança 96 -> Normal).
- **Início, third shelf: new option "Listas"** (Definições > Início). When
  chosen, the separate "Listas" shelf at the bottom is hidden to avoid showing
  them twice.
- `playQueue()` now hands the queue to the player a moment after it returns;
  restoring the saved session (shuffle order, repeat) and the Cast queue
  reload run in the new `onQueueReady` callback.

## 1.31.7 — 2026-12-04

### Changed
- **No more music cache; streaming is only buffered** (as the Jellyfin app and
  Jellify do). The `SimpleCache`, the "Música em streaming" slider in
  Definições > Cache and its setting are gone; only the artwork cache remains.
  The old `stream_cache` folder and its database are deleted once on the first
  start (background thread). Downloads are not affected.
- **Player buffer:** ExoPlayer now keeps 30 s minimum / 120 s maximum ahead
  and 30 s behind (time-based limit, so lossless files also get the 120 s);
  playback starts after 1.5 s buffered (3 s after a stall).
- The length/seek correction of 1.31.6 is unchanged.

## 1.31.6 — 2026-12-04

### Fixed
- **Wrong track length (e.g. 17:54 for a 2:57 track, 14 min for a 4 min one).**
  It happens with the music cache off too, so the cache of 1.31.5 was not the
  cause (that change stays, it is harmless). The cause is ExoPlayer: for some
  MP3s (no usable VBR header, or a first frame far from the average bitrate)
  it estimates the total length from size / bitrate of the first frame. The
  server, the Jellyfin app and web have the right value. The player now
  compares its length with the one stored on the server and, when they differ
  by more than 3 s / 3 %, shows the server's length and rescales seeks (the
  same fraction of the file) so the bar, the time, the lyrics and the server
  progress reports follow the real time.
- Known limit: the system notification / lock-screen bar still shows the
  player's own (wrong) length for those files, and resuming a saved position
  of such a track can land slightly off.

## 1.31.5 — 2026-12-04

### Fixed
- **Track announced and played as ~14 min instead of ~4 min** (the Jellyfin
  app and web show the right length). Most likely cause: the music cache
  stored streams that the server converts on the fly (no announced length) by
  URL, and on later plays pieces of different conversions of the same track
  were glued together. Now a response without a known length is never cached,
  and the existing cache is wiped once on first start so no bad entry survives.
  If it still happens, set Definições > Cache > music cache to "Desligada" and
  tell me whether it stops (that proves the cache is involved).

## 1.31.4 — 2026-12-04

New player layout (colours/theme untouched).

### Changed
- **Top bar**: "A reproduzir do álbum" with the album name underneath (tap it to
  open the album) is now the only place the album appears; the "⋮" button sits
  on the right and the download button is gone from the top.
- **Favourite heart**: right-aligned between the title and the artist. Tapping
  it adds the track to the favourites and slides up a sheet to add it to an
  existing playlist or to a new one created on the spot. If the track already is
  a favourite, a tap just removes it (no sheet). The heart also shows in the
  Fila and Letra headers.
- **"⋮" menu** (sheet from the bottom): Informações da música, Ir para o
  artista, Ir para o álbum, Transferir (or remove / retry, per state) and
  Adicionar à lista.
- **Lyrics and queue buttons** moved under the repeat button (lyrics to the
  left of the queue).
- **Informações da música** now also shows the length stored by the server and,
  for the playing track, the length measured by the player.

## 1.31.3 — 2026-10-15

### Fixed
- **Login layout**: the screen sat too low and went behind the navigation
  buttons. It now keeps clear of the status bar and the navigation bar, starts
  higher (smaller top gap, logo and spacings) and still moves up with the
  keyboard.

## 1.31.2 — 2026-10-14

Battery usage.

### Changed
- **Progress polling only while the app is on screen**: the player's 200ms
  tick and the mini player's 1s tick (and the Transferências refresh) now
  stop when the screen is off or the app is in the background, so music
  playing with the phone locked no longer keeps waking the CPU for a seek bar
  nobody sees. Playback itself is untouched.
- **Downloads**: the 2s status check only runs while a download is pending;
  with nothing downloading nothing wakes up (it used to tick forever).
- **Chromecast**: the Cast SDK is no longer initialised while the Cast
  button is hidden, so it stops scanning the network for devices in the
  background. It comes back with `CAST_UI_ENABLED = true`.
- **Server progress reports** every 30s instead of 10s while playing (the
  resume position can be up to 30s older after a crash; pause/stop still
  report exactly).

## 1.31.1 — 2026-10-13

Login screen redesign (approved mockup in the Design artifact).

### Changed
- **Login**: accent-gradient logo tile with a music note, 30sp extra-bold
  title, and the fields inside a white rounded card. Each field has its label
  above, a soft filled background without outline, a ring in the accent colour
  when focused and a red one on error. The HTTPS helper has a small padlock.
  Pill "Entrar" button (soft grey when disabled, spinner while loading). Login
  errors show in a soft red box above the button. The screen moves up with the
  keyboard.

## 1.31.0 — 2026-10-13

Step 8 of the redesign (last): Definições, Transferências and Modo offline.
This completes the redesign (steps 1-8), hence 1.31.0.

### Release preparation
- Added the missing `LICENSE` (GPL v3), refreshed `README.md` and `BUILD.md`,
  added `RELEASE_NOTES.md` for the GitHub release.
- Optional release signing: `app/build.gradle.kts` reads `keystore.properties`
  (git-ignored) when present; otherwise the release APK stays unsigned.
  (Fixed a Gradle script error: `java.util.Properties` is now imported.)

### Changed
- **Definições**: every group is a white rounded card with a small tinted icon
  and title; 26sp extra-bold page title; dropdown values and the cache
  numbers in the accent colour; thin cache sliders with a round 20dp thumb;
  rounded switches; accent swatches spread across the width with a ring on the
  selected one; links (Gerir transferências, Modo offline) with a chevron; a
  soft red "Terminar sessão" button and the version underneath.
- **Transferências**: new header, "N transferidas de M" with an overall
  progress bar, rounded rows with a 48dp cover (gradient with the initial when
  there is none), a check / spinner / error state and a remove button.
- **Modo offline**: header with "Reproduzir" pill, shuffle button and the
  track count; Artistas | Álbuns as pills (Artistas first, like the Biblioteca)
  and the same 3-column cards as the Biblioteca.

## 1.30.17 — 2026-10-13

### Fixed
- **Mini player progress line** jumped back and raced forward after seeking in
  the full player (especially while paused) or on a track change. It now reads
  the position as soon as the full player closes, and a big change snaps
  instead of sweeping across. The full player also refreshes the position
  right after a seek while paused.

## 1.30.16 — 2026-10-13

Fixes to step 7.

### Fixed
- **Swiping the cover** no longer shows a grey square shadow: only the picture
  fades, the rounded shadow stays put.
- **Seek bar** no longer jumps back and races forward after you drop it: it
  stays at the chosen point until playback gets there.
- **Artwork flash**: when opening the player or changing track, the previous
  picture stays until the new one is ready (cross-fade); the gradient only
  shows when there is really no picture. Same in the Fila / Letra header.
- **Letra**: the current line stays in the vertical middle, with the next lines
  visible under it.
- **Letra keeps the screen on** (no dimming or locking) while that view is open.

## 1.30.15 — 2026-10-13

### Fixed
- Build error in the player (the custom seek bar uses an experimental Material3 API; opted in).

## 1.30.14 — 2026-10-13

Step 7 of the redesign: Leitor, Fila and Letra.

### Changed
- **Leitor**: soft accent-tinted gradient background; large rounded cover (28dp,
  shadow; gradient with the initial when there is no artwork); title extra-bold,
  artist semi-bold, album below; thin seek bar with a small round thumb; 76dp
  play button with an accent glow; round 44dp buttons in the top bar, the active
  one (Fila / Letra) with a tinted background.
- **Fila**: compact header (small cover + title/artist/album); rows with the
  playing track tinted, "álbum · artista" subtitle, fade at the bottom.
- **Letra**: compact header; current line large, bold and in the accent colour,
  the others fainter the further they are; centred, fade at the bottom.
- The download button in the player keeps showing the "downloaded" check for
  tracks that are on the phone (also when playing offline).

## 1.30.13 — 2026-10-13

### Fixed
- **Downloads only showed as finished after restarting the app**: the
  completion broadcast of the system DownloadManager was being dropped (the
  receiver was registered as not exported), so the checks, "Transferido" and
  the artist counts appeared late. The receiver is now exported (protected
  system action) and, while something is downloading, the app also asks
  DownloadManager every 2 seconds.
- **Offline artist, remove downloads**: closed two screens (ended in
  Definições); now it stays on the offline Artistas list.

### Added
- **Per-track marker in the album**: a check next to the ⋮ on tracks that are
  downloaded, and a small spinner on tracks being downloaded.

## 1.30.12 — 2026-10-13

### Added
- **"Transferido" markers**: a small accent check on album, artist and
  favourite-album cards (Biblioteca, and the albums in an artist) when
  something from them is downloaded. The album screen shows "Transferido" or
  "n de m transferidas", and its download button becomes a "done" icon when
  everything is downloaded. The artist screen shows "N músicas transferidas".
  (Albums only get the check for downloads made since the album id was stored.)
- **Remove downloads in bulk**: "Remover transferências" in the ⋮ menu of an
  album, an artist, and their offline versions (asks for confirmation). After
  removing an album from inside an offline artist, the artist list updates.

### Fixed
- Offline album: the artist avatar uses the saved artist picture.

## 1.30.11 — 2026-10-13

### Added
- **Artist picture offline**: the first download of an artist also saves that
  artist's picture (once, shared by all their tracks). The offline artist
  header and the offline artists list show it. It is removed with the last
  downloaded track of that artist. Downloads made before this version have no
  stored portrait and keep the gradient with the initial (download one more
  track of that artist and it gets one).

## 1.30.10 — 2026-10-13

Fixes to step 6.

### Fixed
- The round action buttons (shuffle, favourite, download) can no longer be
  squeezed into an oval on narrower screens (pill slightly tighter).
- Offline artist: the header (and the offline artists list) no longer show the
  first album's cover as if it were the artist's picture; a gradient with the
  initial is used instead.
- Offline Álbuns / Artistas lists, and an offline artist's albums, keep their
  scroll position when you open an item and come back.

## 1.30.9 — 2026-10-13

Step 6 of the redesign: Álbum and Artista, online and offline.

### Changed
- **Álbum header**: 132dp rounded artwork with shadow (gradient with the
  initial when there is no artwork), 2-line extra-bold title, artist with a
  round avatar (gradient with initial as fallback), year · tracks.
- **Artista header**: round 112dp artwork (gradient with the initial when
  there is none), name, album count, back button, "Álbuns e singles" title.
- **"Reproduzir" pill + round 48dp buttons** (shuffle, favourite, download) on
  Álbum, Artista and their offline versions. The new-releases badge stays on
  the artist download button.
- **Track rows** in the album: rounded rows, the playing track has an accent
  tinted background.
- **Offline Álbum / Artista** follow the same layout; offline tracks show a
  "downloaded" check; the offline artist now has Reproduzir and shuffle.
- The compact bar that appears when scrolling an album uses the gradient too.

## 1.30.8 — 2026-10-13

Fixes to step 5.

### Changed
- **Procurar results**: album artwork sits in a rounded square with room
  around it (no longer cut by the tile corner).
- **Search field**: an "x" on the right clears the text (only shown when
  there is text).
- **Procurar is cleared when you switch bottom tab**; it is still kept when
  you come back from a result opened from the search.

## 1.30.7 — 2026-10-13

Fixes to step 5.

### Changed
- **Início greeting**: the name is plain bold (it was extra-bold).
- **Procurar remembers its state**: opening a result (album, artist, ...) and
  going back leaves the query, the results, the chosen genre and the scroll
  positions as they were (the root keeps a `SearchUiState`; the screen is
  disposed when another screen is pushed on top). Coming back no longer
  searches again. The same now holds when you leave the tab and return to it.
- **Artists in the search results**: the picture sits inside a circle, with
  room around it, instead of filling (and being cut at) the left end of the
  tile.
- Version 1.30.7, versionCode 216.

## 1.30.6 — 2026-10-13

Step 5 of the interface redesign: Biblioteca, Procurar, Listas, Favoritos.

### Changed
- **Início greeting**: "Bom dia, " in medium weight and secondary colour, the
  name in extra-bold (as in the mockup). No more `LocalLifecycleOwner`
  deprecation warning (the lifecycle is taken from the view).
- **Biblioteca**: 26 sp title; the tabs are pills (accent when selected, white
  with a hairline otherwise) instead of Material chips; a count under the tabs
  on every tab (artistas / álbuns / listas / favoritos, with a heart on
  Favoritos); cards fill their grid cell: artists round with the name centred,
  albums and favoritos with a two-line title and the artist, Listas in two
  columns with larger cards. Tapping the selected tab still scrolls to the top;
  the A-Z strip is unchanged.
- **Procurar**: 26 sp title; the search field is a white pill with a soft
  shadow (accent border when focused); "Explorar géneros" heading; genres are
  80 dp gradient tiles, two per row, with a white bold name (the gradient is
  picked from the genre name); the albums of a genre use the same cards as
  Biblioteca; search results use the new tile look.
- Version 1.30.6, versionCode 215.

## 1.30.5 — 2026-10-13

Step 4 of the interface redesign: Início.

### Changed
- **Greeting by time of day**, on one line at the top: "Bom dia, Nome" from
  06:00 to 11:59, "Boa tarde" from 12:00 to 19:59, "Boa noite" from 20:00 to
  05:59 (English: Good morning / afternoon / evening). It is recomputed when
  the app returns to the foreground and when a boundary passes while the app
  stays open. The name is the first word of the server user name, with a
  capital first letter.
- **Cards and tiles**: album/artist/playlist cards have 16 dp corners (artists
  stay round) and a soft shadow; the "recently played" tiles have 14 dp
  corners, a white surface and a shadow.
- **Items without artwork** (or while it loads, or when it fails): a diagonal
  gradient with the title's initial, always the same gradient for the same
  title (`PlaceholderArt`), instead of a grey square with a note icon. The
  shared card/tile is used in Início, Biblioteca and Procurar, so they get it
  too; their layout is redesigned in the next step.
- Version 1.30.5, versionCode 214.

## 1.30.4 — 2026-10-13

### Fixed
- **Mini player progress line** only moved when playback was paused: the
  playback position is only refreshed when something polls the player, and
  only the full player did. The mini player now polls once a second while it
  is playing and the full player is closed (the line glides between polls).
- Version 1.30.4, versionCode 213.

## 1.30.3 — 2026-10-13

Step 3 of the interface redesign: bottom bar and mini player.

### Changed
- **Bottom bar**: flat surface with a hairline on top (no tonal tint), 24 dp
  icons, 11 sp labels (bold on the selected item), the selected item sits in
  a pill that is a light tint of the accent colour, unselected items use the
  secondary text colour.
- **Mini player**: rounder (20 dp) and tinted with the accent colour (13% over
  the surface in the light theme, 20% in the dark one) instead of the grey
  surface; 48 dp cover with 12 dp corners; bold 14 sp title, 12 sp artist; a
  thin progress line along its bottom edge (local playback only, not shown
  while casting). Swipe-to-dismiss and tap-to-open are unchanged.
- Version 1.30.3, versionCode 212.

## 1.30.2 — 2026-10-13

Step 2 of the interface redesign: the theme.

### Changed
- **Accent colour**: the default is now Azul `#1569A8` in the light theme.
  Each accent has two tones: darkened in the light theme (white text on it has
  a contrast of at least 4.5) and lighter in the dark theme (Azul `#4DA3E0`,
  the others as before). Text and icons drawn on the accent (play buttons, the
  selected chip, the login button) are white on the light theme and black on
  the dark theme (`OnAccent`). The colour you picked is kept.
- **Light theme colours**: background `#F5F7FB`, text `#0F1A2B`, secondary text
  `#5A667A`. The purple-ish tint of the stock Material components (navigation
  bar pill, containers) is replaced by a tint of the accent colour. The dark
  theme's surfaces are unchanged.
- **Typography**: Plus Jakarta Sans (SIL Open Font License, bundled in
  `res/font`, licence in `licenses/`) for the whole app; screen titles are
  extra-bold.
- **Rounder corners** in dialogs, menus, cards and fields (8/12/16/20/28 dp).
- **Messages ("Servidor inacessível", cast errors)** are a centred pill only as
  wide as its text, just above the mini player/bar, instead of a full-width bar.
- Version 1.30.2, versionCode 211.

## 1.30.1 — 2026-10-13

Step 1 of the interface redesign (1.31.0 is the end of the redesign; each step
before it bumps the last digit). See TODO.md, "Redesign".

### Changed
- **Bottom space is measured, not fixed**: every scrolling screen (Início,
  Procurar, Biblioteca, Álbum, Artista, Definições, Transferências, Modo
  offline and its album/artist screens) now ends above the mini player + bottom
  bar, using the real height of that overlay plus 16 dp (`LocalBottomInset`),
  instead of a fixed 100 dp. Before, with the mini player open, the last items
  (and the app version in Definições) stayed hidden behind it. The
  "Servidor inacessível" snackbar sits just above the overlay too.
- **Biblioteca tabs**: order is now Artistas, Álbuns, Listas, Favoritos, and the
  library opens on Artistas (the selected tab is still remembered while the app
  is open, and opening it from an Início shelf header still picks that tab).
- Definições: the bottom space is now content padding (the list scrolls to the
  very end) instead of shrinking the list.
- Version 1.30.1, versionCode 210.

## 1.30.0 — 2026-10-12

Less work in the app, more on the server: the app asks for lists and plays
what it receives.

### Changed
- **Genre and artist "random" play**: the server picks and orders the tracks
  (`SortBy=Random`, up to 500) instead of the app downloading up to 2000 by name
  and shuffling them. Side effect: the sample now comes from the whole genre or
  artist, not just the first 2000 alphabetically. The player's own shuffle
  button is unchanged.
- **Tracks of several albums** (play artist / genre, favorite albums, download
  artist): one request per batch of 50 albums (`AlbumIds`, comma-separated -
  checked on a live Jellyfin server) instead of one concurrent request per
  album. A failure now surfaces instead of silently dropping an album.
  Album order is kept; tracks stay in disc/track order.
- **Chromecast button hidden** while Cast work is paused (`CAST_UI_ENABLED`
  in `CastButton.kt`; the Cast code is untouched).

- **App renamed to "JellyMusic"**, everywhere: launcher name, login screen,
  README, project folder, Gradle project name, theme (`Theme.JellyMusic`), the
  classes `JellyMusicApp`, `JellyMusicRoot` and `JellyMusicTheme`, the name the
  app reports to the Jellyfin server, and the **package / application id, now
  `com.jellymusic.player`** (was `com.jellyfinmusic.player`). Older entries below
  were rewritten to the new name too.
  **Upgrade note:** Android treats a new application id as a different app, so
  this installs *next to* the old one and starts empty (no sign-in, no
  downloads, no saved queue). Uninstall the old app when you no longer need it.

- **Everything in Biblioteca is now A-Z** (Albuns, Artistas, Listas, Favoritos),
  with an **# A-Z filter strip on the right**: tap a letter to show only the
  items that start with it; tap the same letter again (or another letter) to
  go back to everything (or switch). The selected letter is highlighted, letters
  with nothing in them are dimmed and ignore taps, and the filter clears when you
  change tab. The "N albuns / favoritos" counts still show the full total, and
  "play all favorites" still plays all of them. Before, Albuns were ordered by
  date added (newest first); the other three were already by name. The order is
  applied in the app with one shared rule (`AlphabeticalOrder`: '#' for
  digits/symbols/non-Latin, then A-Z ignoring case and accents) so the order and
  the filter can't disagree - the server's own sort name can drop a leading
  "The", which would put "The Artista" among the B's under T. The Home shelf of
  recent albums is unchanged.
- **Albums inside an artist are now A-Z** (were newest first). Side effect: the
  artist's "play" button now queues the albums in that same A-Z order.

- **New "Cache" section in Definições** with two independent sliders, each up
  to 2 GB: **artwork** (album and artist covers; 100 MB - 2 GB, default 250 MB as
  before) and **music streamed from the server** (off - 2 GB, default 500 MB).
  The music cache is new: tracks played in streaming are kept (oldest out first
  when full) so playing them again needs no data and starts instantly. Downloads
  are separate and don't count toward either limit. Changes apply the next time
  the app starts. If streaming ever misbehaves, set the music cache to "Desligada".

- **Automatic offline mode removed.** The app no longer detects by itself that
  the device is offline, so it never switches itself to offline browsing, forces
  navigation, or swaps the bottom nav bar. The **Modo offline** entry in
  Definições still works exactly as before, and is now the only way in. Removed:
  the connectivity observer, the offline status badge with its retry, and the
  offline bottom nav bar.
- **Album screen: the shuffle button is now right next to Play** (it was after
  favorite and download). The other screens already had it there.

- **Favoritos: removed the "play all" and shuffle buttons** (only the total
  count stays), as already done for Albuns in 1.29.6. The function behind them
  (`playFavorites`) is gone, so the favorites queue - the one that merged favorite
  tracks with the tracks of favorite albums and shuffled them on the app - no
  longer exists.
- **A-Z filter fixes**: tapping the selected letter again now clears the filter
  (the tap handler was keeping a stale idea of which letter was selected), and
  the strip now ends above the mini player and nav bar instead of running under
  them, which hid the last letters (it looked cut off at "U").

- **Multiple servers removed.** The app now talks to a single server. Definições
  shows that server (name or address, and the user) and "Terminar sessão";
  gone are the server list, switching, removing one, and "+ Ligar a outro
  servidor". Upgrade: if an older version had several servers saved, the one that
  was active is kept (still signed in) and the others are dropped. To use another
  server: sign out and sign in again.

- **Play artist**: if loading the artist's remaining albums fails, it is now
  retried (3 attempts in total, 1.5 s apart). If all fail, a short message
  "Servidor inacessível" is shown; before, the failure was silent and the
  queue just stayed shorter.

### Not changed (on purpose)
- The album screen's shuffle button shuffles the already-loaded tracks (no
  request needed).

## 1.29.6 — 2026-08-20

### Removed
- **The play and shuffle buttons on Biblioteca -> Albuns.** "Play" queued the
  first album and then appended every other album in the library; "shuffle"
  fetched the first 2000 tracks *by name* and shuffled those (so on a library
  larger than that, the tail of the alphabet was never a candidate), taking
  ~5 s to start. Both produced the largest queues in the app and neither
  worked reliably on the whole library. The album count stays; Favoritos keeps
  its own play and shuffle buttons, and a genre's play/shuffle and the artist
  screen's play are unchanged (`playArtist`, the function behind the old "play"
  button, is still used by both). The two functions that only that button used
  (`playAllAlbumsShuffled`, `getAllTracksShuffled`) are gone; the measurements
  behind the 2000 limit now live in `getAllTracksForGenre`'s comment.

### Fixed
- **Track numbers were centred instead of left-aligned** in the album screen
  (a regression from 1.28.1, when the now-playing indicator replaced the
  number in a centred box) and in the queue. Numbers and the play/pause
  indicator now start at the left edge of their column.

## 1.29.5 — 2026-08-20

### Fixed
- **With shuffle on, the track you started from wasn't first when more
  tracks were appended after it** (playing an artist, or Favoritos, which
  start a first batch and then append the rest). ExoPlayer puts each
  appended track at a random position of the existing shuffle order, and
  that includes *before* the track that's playing - pushing it out of
  first place and leaving the tracks that landed in front unreachable.
  Appended tracks that land before the current one are now moved to a random
  spot after it; everything already in the order keeps its place. Without
  this the started track stayed first in 0 of 40 test runs; with it, 40/40.
- **Reopening the app didn't bring back the same queue order.** The saved
  state kept the queue, position and "shuffle on" but not the shuffle order
  itself, so a new random order was generated on restore. The order is now
  saved and re-applied exactly (older saved states, which have none, restore
  as before).
- **Offline playback order was scrambled** (since 1.26.0). The offline
  album and artist screens re-sorted what they played by download date,
  newest first: an album's "Reproduzir" played in reverse-download order, and
  tapping a track queued every download in the app instead of just that
  album. They now play exactly the tracks and order they show; "Reproduzir
  tudo" follows the grid (albums by name, tracks in track order).
- **Queue position numbers were cut off from 1000 up.** The number column
  is now wide enough for the biggest number in the queue.

### Changed
- The shuffle-order logic (`ShuffleStartCoordinator`) now covers three
  cases - a queue started at a chosen track, tracks appended afterwards, and
  restoring a saved order - and the session callback has a second command
  for the last one. Verified by an automated test of the real production
  classes against the real Media3 1.5.1.

## 1.29.4 — 2026-08-20

### Fixed
- **Crash when opening the queue** (`IllegalArgumentException: Key "..."
  was already used`). The queue list was keyed by track id, and a queue
  can contain the same track twice - which a `LazyColumn` does not
  tolerate. It's hit as soon as the list scrolls to the current track,
  since that composes everything in between. Not caused by 1.29.3's
  changes; found while testing it, because the favorites-shuffle queue
  (2000 tracks) contained duplicates. The key is now position + id.
- **"Play favorites shuffled" queued a track twice** when it was both a
  favorite and part of a favorited album - the likely source of those
  duplicates. It now skips what's already in the queue (the non-shuffled
  path as well).
- **Same crash class, two other lists**: the lyrics list was keyed by line
  timestamp (two lines can share one), and the offline album grids by
  album name + artist (two different albums can share both). Both now use
  keys that can't collide.

## 1.29.3 — 2026-08-20

### Fixed
- **Starting a queue at a later track with shuffle on still left earlier
  tracks unreachable** (1.29.0 and 1.29.2 did not fix it). Found by
  running the real Media3 1.5.1 in an automated test: the session
  command that was supposed to fix it reaches the playback service
  *before* the new queue has been applied to the player (it saw 0 items),
  so it silently did nothing while still reporting success. Now handled by
  a new `ShuffleStartCoordinator` that remembers the request (start index,
  track count, start track id) and applies the order once the player's
  queue actually matches it - whichever arrives first - and again if the
  queue is replaced by an identical one. Verified by tests of the real
  production classes: the started track is first in shuffle order in
  every run, turning shuffle off afterwards returns to the album's real
  order, and turning it back on keeps the started track first.
- **Crash when starting playback from a track past the 100th of a long
  list** (a playlist, Favoritos), and when restoring a saved queue whose
  saved position was past the 100th track at app start. The first batch
  of 100 tracks was sent with the full list's start index, which Media3
  rejects with an `IllegalSeekPositionException`. The batch containing
  the start position is now sent first, earlier batches inserted in
  front of it and later ones appended - same final queue, every call
  still at most 100 tracks.

### Changed
- `PlaybackService`'s session callback and the shuffle logic moved into
  their own classes (`PlaybackSessionCallback`, `ShuffleStartCoordinator`),
  and the callback now keeps everything Media3's default `onConnect`
  grants instead of replacing it.
- The shuffle fix is deliberately **not** applied while casting - see
  TODO.md (Chromecast) for why.

## 1.29.2 — 2026-08-20

### Fixed
- **Compile errors in 1.29.0 and 1.29.1** (neither version had been
  built yet when 1.29.1 shipped):
  - `PlaybackService.kt` was rewritten wholesale for the shuffle fix in
    1.29.0 and the `MediaSessionService` import was dropped in the
    process - every other error in that file (`onCreate`, `onDestroy`,
    `application`, `Context` mismatches...) cascaded from that one
    missing line.
  - `JellyMusicRoot.kt` used `Modifier.padding(...)` for the new
    Chromecast error message without importing it.
  - Nothing about the shuffle fix (1.29.0) or the Chromecast error
    handling (1.29.1) changed in behavior - both are still untested on
    a real device, now that they can finally be built.

## 1.29.1 — 2026-08-20

### Fixed
- **Chromecast could show "playing" even when starting playback had
  actually failed.** A failed `queueLoad` request only logged a warning
  before this - nothing user-visible happened, so a stale "still
  playing" state left over from before the failed attempt could linger
  with no indication anything had gone wrong. Now resets that state and
  shows a brief message when a load genuinely fails, and a 45-second
  timeout means a request that never gets any response at all also
  resolves as a failure instead of leaving the app looking like it's
  still trying indefinitely.
  - Doesn't fix the variable load time itself (reported anywhere from
    1-30+ seconds) - that's likely inherent to network/Cast device
    conditions on each person's own setup, not something the app's code
    can diagnose or fix directly. This only makes sure the app's own
    state accurately reflects what actually happened.
  - **Not yet tested on a real device.**

## 1.29.0 — 2026-08-20

### Fixed
- **Tracks before a manually-started one could never play, when shuffle
  was already on.** E.g. tapping an album's first track with shuffle
  enabled, and that track landing at position 5 in Media3's own internal
  shuffle order - tracks 1-4 became permanently unreachable, since
  normal forward playback never revisits positions "behind" the current
  one. Root cause: ExoPlayer's default shuffle order has no notion of
  "this index should play first" - it's a random permutation of every
  index, independent of which one was actually requested to start
  playing.
  - Fixed via a custom session command from the app's controller to its
    own background playback service (which holds the real `ExoPlayer`
    instance), following Media3's own recommended pattern for this
    class of problem - the controller can't call `setShuffleOrder()`
    directly, since it's specific to `ExoPlayer` and not part of the
    shared `Player` interface the controller is otherwise limited to.
  - **New mechanism for this app - not yet tested on a real device.**

## 1.28.3 — 2026-08-20

### Fixed
- **Switching from offline mode back to online didn't always show
  correct content** - restarting the app fixed it, which was the tell:
  returning online navigated back to Início but never re-fetched its
  data, so it could show whatever stale or errored state was left from
  before the connection dropped. A fresh app start reloads everything
  from scratch, which is why that "fixed" it. Now refreshes Início's data
  unconditionally whenever the device regains network, not just when
  navigating back to it.

## 1.28.2 — 2026-08-20

### Fixed
- **Automatic offline mode triggered incorrectly**, even with a perfectly
  working connection - `loadHome()` makes five parallel requests, and a
  single one of them timing out (a transient blip, common enough on
  mobile networks) was enough to flip offline mode on, even when the
  other four succeeded and the server was genuinely fine. Simplified:
  automatic offline mode is now based purely on whether the device has a
  working network connection (wifi or mobile data) - the separate
  Jellyfin-server-specific reachability check (periodic poll, reactive
  check from loadHome) is removed entirely, since it's what was causing
  the false positives. The "Offline" badge's retry button now does a
  direct connectivity re-check instead.

## 1.28.1 — 2026-08-20

### Added
- **A now-playing indicator on the Álbum screen's track list.** Whichever
  track is currently playing shows a play/pause icon in place of its
  track number, with its title tinted the app's accent color - matches
  whatever's actually casting when connected to a Chromecast, same as
  the rest of the app's now-playing displays.

## 1.28.0 — 2026-08-20

### Changed
- **Redesigned the Álbum screen's header** to a side-by-side layout -
  smaller artwork next to the title/artist/release info, instead of a
  large centered cover with everything stacked underneath. A pill-shaped,
  labelled "Reproduzir" button replaces the plain circular play icon, with
  favorite/download/shuffle as circular secondary actions alongside it.
  The overflow menu ("Ir para o Artista", deleting a playlist) moved up
  to the top bar, next to the back button.
  - No color/theme change - still the app's own fixed accent color
    throughout, nothing derived from the album artwork.

## 1.27.1 — 2026-08-20

### Fixed
- **Automatic offline mode didn't notice the server going down while
  already browsing** (network still working, just the server itself) -
  the app kept showing stale content with nothing updating, instead of
  switching to offline mode. The periodic reachability check only ran
  once already in offline mode; nothing was checking at all while things
  still looked fine online, so there was no way to notice the transition
  unless a new request happened to be made and hit `loadHome()`'s own
  reactive check. Now runs continuously (still every 60s) in both
  directions, closing that gap.

## 1.27.0 — 2026-08-20

### Added
- **Automatic offline mode.** The app now detects on its own when there's
  no network or the Jellyfin server specifically is unreachable, and
  switches to offline browsing (Álbuns/Artistas, built from what's
  downloaded) instead of showing connection errors across every screen -
  then switches back automatically once things work again, in both
  directions, without needing to dig through Definições for it.
  - Detection has two layers: Android's own real-time connectivity state
    (no network at all), and a reactive + periodic (every 60s, to avoid
    unnecessary battery/network use) check of the server itself, since
    the phone can have working network while the server specifically is
    down.
  - The bottom nav bar shows Álbuns/Artistas/Definições instead of the
    usual four tabs while this is active.
  - The header shows a tappable "Offline" badge (forces an immediate
    retry) instead of the usual "Bem-vindo"-only text.
  - **Not yet compiled or run** - see TODO.md for what to test first.

## 1.26.3 — 2026-08-20

### Fixed
- **The Procurar (Search) screen crashed the app when its network calls
  failed** (e.g. no connection, server unreachable) - it loads genres,
  search results, and per-genre albums directly from `LaunchedEffect`
  blocks with no error handling, unlike other screens, which handle this
  at the ViewModel layer instead. All three now degrade to an empty
  result instead of crashing, through a small shared helper that's
  careful to still let a *cancelled* load (e.g. an old search superseded
  by a newer keystroke) actually stop, rather than swallowing that too
  and letting it overwrite a newer result with a stale one.

## 1.26.2 — 2026-08-20

### Fixed
- **Compile error introduced by 1.26.1's own cleanup**: a `sed` command
  used to tidy up a fully-qualified `GridItemSpan` reference into a plain
  one (after adding its import) was too broad and matched the import
  line itself, corrupting `import androidx.compose.foundation.lazy.grid.GridItemSpan`
  down to a meaningless `import GridItemSpan`. Not a Compose version
  issue as it first looked - fixed by restoring the correct import.
  Checked the rest of the project for the same kind of corrupted,
  package-less import line; found none.

## 1.26.1 — 2026-08-20

### Fixed
- **Compile error introduced in 1.26.0**: `itemsIndexed` inside
  `OfflineAlbumScreen`'s track list was called via its fully-qualified
  package path instead of being imported - it's an extension function
  that needs to resolve against the surrounding `LazyColumn`'s implicit
  receiver, which doesn't work when called that way (unlike a plain
  constructor or object function, which are unaffected by this). Fixed
  with a proper import; also cleaned up a few similar fully-qualified
  references in the same batch of new files that happened to still
  compile correctly, to rule out the same mistake elsewhere.

## 1.26.0 — 2026-08-20

### Changed
- **Redesigned Modo offline** to match the online Biblioteca's look
  instead of being a plain flat list: now has Álbuns/Artistas tabs and a
  grid with large artwork, using the same card component the online
  library uses. Tapping an album or artist opens a proper detail screen
  (track list for albums; albums + any loose tracks for artists) -
  mirroring the online AlbumScreen/ArtistScreen layout. All built
  entirely from the local download registry, same as before - no network
  call anywhere in this flow.
  - Albums are grouped by Jellyfin's own album id when available (from
    downloads made recently enough to have it recorded), falling back to
    an (album name, artist) pair for older downloads - so two different
    albums that happen to share a name never merge together.
  - A downloaded track with no album name of its own shows as its own
    single-track "album" rather than being lumped into a generic
    catch-all bucket.
  - An artist's grid tile uses one of their own downloaded tracks'
    artwork, since offline data has no separate artist photo - not a
    real portrait, but still a distinct, recognizable image per artist
    rather than a blank tile.

## 1.25.1 — 2026-08-20

### Fixed
- **The favorite (heart) icon didn't update immediately when adding or
  removing a favorite** - needed the screen to be refreshed to show the
  change. All 5 places that checked favorite status read it as a plain,
  non-reactive function call rather than collected Compose state, so
  Compose had no way to know a composable needed to recompose when it
  changed. Fixed by reading the already-collected `favoriteIds` state
  directly instead - a known, documented risk (noted in TODO.md since
  1.23.0) that finally showed up in practice.

## 1.25.0 — 2026-08-20

### Changed
- Bottom navigation bar reordered: Início, Biblioteca, Pesquisa,
  Definições.

### Removed
- **Dynamic per-track color theming for the Player and mini-player**
  (added in 1.23.0), based on feedback after trying it - the Player and
  mini-player are back to the app's own fixed, user-chosen accent color,
  same as everywhere else. The `material-kolor` dependency this needed
  is removed too. The mini-player's Cast-awareness fix from the same
  batch of work (correctly showing the actual casting track's title/
  artist/artwork, not stale local info) is kept - that was a genuine,
  unrelated bug fix found along the way, not part of the color feature
  itself.

## 1.24.3 — 2026-08-20

### Changed
- The favorite (heart) icon's backdrop on shelf cards is back, but as a
  soft radial gradient instead of the flat, hard-edged circle removed in
  1.24.2 - keeps the icon legible over any artwork color without the
  harsh, pasted-on look.

## 1.24.2 — 2026-08-20

### Changed
- Removed the semi-transparent dark circle behind the favorite (heart)
  icon on horizontal shelf cards (e.g. the Home screen's Favoritos
  shelf) - it was originally there for legibility against any artwork
  color, but looked like an unwanted shadow.

## 1.24.1 — 2026-08-20

### Changed
- **Internal only, no behavior change**: consolidated three settings that
  each had their default value hardcoded independently in 2-3 separate
  places (accent color, theme mode, synced lyrics) into a single named
  constant each. 1.24.0's default-color change needed three separate
  edits found one at a time, rather than one - this makes that class of
  change (and any future one) a single edit instead.

## 1.24.0 — 2026-08-20

### Changed
- The favorite (heart) icon now always shows the same red when active,
  everywhere it appears (library, album, artist, and Player screens) -
  previously it used the app's own accent color, which would also have
  shifted with the Player's new per-track dynamic color theming.
- Default accent color changed from green to the app's own curated blue.
- Default theme mode confirmed as "follow system" (it already was) - a
  leftover, never-actually-used inconsistent default elsewhere in the
  code was also cleaned up.
- Synced lyrics (LRCLIB) are now enabled by default for new installs,
  instead of needing to be turned on in Settings.

## 1.23.6 — 2026-08-20

### Fixed
- **Dynamic per-track color theming occasionally showed the previous
  track's colors instead of the current one** - most noticeable during
  shuffle across a large library, where tracks can change quickly.
  Likely cause: a race condition. When the current track changes,
  Compose cancels the color extraction in flight for the old one - but
  cancellation is cooperative, not instant, so a slow extraction could
  still be mid-flight and finish *after* a newer one had already
  resolved correctly, overwriting it with its own, now-stale result.
  Guarded the final write with an explicit check that the extraction's
  own coroutine hasn't been cancelled in the meantime, so a late,
  superseded result can no longer overwrite a newer, correct one.

## 1.23.5 — 2026-08-20

### Fixed
- **Dynamic per-track color theming took 1-3 seconds to update, and
  re-extracted colors even within the same album.** Root cause: the
  color cache was keyed by each track's own resolved artwork URL, but
  this app builds that URL per-item (`/Items/{itemId}/Images/Primary`) -
  so two different tracks on the same album get two different URLs even
  though Jellyfin considers it the same image. The cache never actually
  hit across tracks, so every single change re-ran the full extraction.
  Now keyed by the image's own tag (`imageTags["Primary"]`) instead,
  which Jellyfin keeps identical across every item sharing that artwork -
  switching tracks within the same album is now instant, using the
  already-cached color.
- Genuinely new artwork is also faster to extract now: the color analysis
  requests a small (64×64px) version of the image from Coil instead of
  decoding and analyzing it at full display resolution - Material Color
  Utilities' scoring algorithm doesn't need more than that to find a
  suitable color.

## 1.23.4 — 2026-08-20

### Fixed
- **Dynamic per-track color theming only ever showed the first track's
  colors**, never updating for the rest of a playlist/album. A genuine
  bug in how the color-extraction code used `produceState`: its
  underlying state persists across key changes rather than resetting -
  only the extraction itself re-runs - so checking "is a color already
  known?" was actually checking the *previous* track's leftover color,
  which was always non-null after the first track, so extraction for
  every subsequent track got skipped. Fixed to look the specific,
  current track's artwork up in the cache directly, rather than trusting
  that leftover value.

## 1.23.3 — 2026-08-20

### Fixed
- **A genuine API difference this time**, not a dependency-version
  problem: at `material-kolor:2.1.1`, `rememberDynamicColorScheme`'s
  `isAmoled` parameter doesn't have a default value yet (added in later
  releases) - the version pinned in 1.23.2 to resolve the Kotlin
  metadata incompatibility. Passing `isAmoled = false` explicitly fixes
  it; this app has no separate concept of pure-black/AMOLED theming for
  this scheme to interact with either way.

## 1.23.2 — 2026-08-20

### Fixed
- **A second compile error with `material-kolor`** (1.23.1's `4.1.1` pin
  wasn't enough): that version was itself compiled with Kotlin 2.3.0,
  and Kotlin refuses to consume metadata built with a newer compiler
  than the consuming project's own version (this project pins exactly
  2.1.0). Pinned to `2.1.1` instead - confirmed via the library's own
  official release notes that it targets Kotlin 2.1.20, the same minor
  series as this project, where Kotlin's metadata compatibility is
  reliable regardless of exact patch version. See `TODO.md` for the
  reasoning in full, including why bumping this project's own Kotlin
  version instead wasn't the preferred fix (it's tied to three Gradle
  plugins that would all need to move together).

## 1.23.1 — 2026-08-20

### Fixed
- **Compile error introduced in 1.23.0**: `material-kolor:5.0.1` (used for
  the new dynamic color theming) itself bumped its own Compose dependency
  to a version requiring `compileSdk 37`/Android Gradle Plugin 9.1.0+,
  which this project doesn't have - upgrading either would have been a
  much bigger, riskier change than what was actually asked for. Pinned to
  `4.1.1` instead, the last release before that jump - confirmed the
  specific functions this app uses have been stable since long before
  4.x, and verified against two independent real projects that hit the
  exact same compile error. See `TODO.md` for the reasoning in full.

## 1.23.0 — 2026-08-20

### Added
- **Dynamic per-track color theming for the Player and mini-player**,
  Material You-style: the color scheme (icons, text, background) now
  derives from each track's own album artwork, using the same Material
  Color Utilities algorithm behind Android's own dynamic color. Everywhere
  else in the app keeps the fixed, user-chosen accent color from Settings
  unaffected - this is scoped to just these two screens.
  - Contrast between paired colors (e.g. text against its own background)
    is guaranteed by Material Color Utilities' own tonal palette
    generation, not computed by hand.
  - Color extraction happens once per track, off the main thread, with
    results cached for the app session - not repeated on every
    recomposition.
  - The mini-player now also reflects the real Chromecast state (title,
    artist, artwork) while casting, matching what the full Player screen
    already did - previously it always showed the local player's own
    (possibly stale) info regardless of casting.
  - See `TODO.md` for the reasoning behind the third-party dependency
    this uses (a Kotlin wrapper around Google's own Material Color
    Utilities, not a first-party Google package).
  - **Not yet confirmed on a real device.**

## 1.22.1 — 2026-08-20

### Added
- A notification now shows while actively casting (title, artist,
  artwork, play/pause/skip), separate from the standard playback
  notification, which disappears during a Cast session since it's
  driven by the local player, which stays paused throughout. Currently
  scoped to the app's foreground process, not a background service — see
  TODO.md for what surviving the app being killed outright would still
  need.
  - **Known issue:** tapping the notification doesn't currently open the
    app - the play/pause/skip buttons on it work fine. See TODO.md.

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
