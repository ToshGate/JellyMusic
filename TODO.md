# Known issues & future ideas

## Playback notification disappears while casting

The playback notification is managed by Media3 based on local player
state, which stays paused for the whole duration of a Cast session — so
Android eventually removes it. A proper fix needs Cast to act as the
source of truth for Media3, not just the local player; a deeper change
than the rest of the current Cast integration.

## No indicator for unsynced lyrics

When LRCLIB only has plain (unsynced) lyrics rather than time-synced
ones, the Player shows them correctly but without line highlighting or
auto-scroll — expected given the source data, but there's no UI
indication of *why* auto-scroll isn't happening. Worth adding a small
label in the lyrics panel for this case.

## Accessibility: a few touch targets below the recommended minimum

Found by static analysis, not fixed directly since it's a visual
trade-off:

- `LibraryTile.kt` — the favorite button overlaid on artwork thumbnails
  is 28dp (Material Design recommends 48dp). Likely intentional, given
  it's a small badge on a small thumbnail.
- `ArtistScreen.kt` — three primary action buttons (shuffle, favorite,
  download) are 38dp. These are primary actions, not small badges, so
  there's less justification for staying under the recommended size.

## Minor: isFavorite() reactivity

Several call sites use `viewModel.isFavorite(item)` (a plain function
reading a backing `MutableStateFlow` directly) instead of collecting
`favoriteIds` as Compose state. In practice this hasn't caused visible
staleness, since the screens involved already recompose often for other
reasons (e.g. playback position polling), but it's not a strictly correct
reactive link. Worth revisiting if a favorite ever visibly takes a moment
to update.

## Future consideration: Compose-native Cast button

Media3 ships a Compose-native Cast button (`androidx.media3.cast.MediaRouteButton`)
that would follow the app's theme color automatically, avoiding the
current button's manual drawable-tinting workaround. Not adopted yet:

- It's marked `@UnstableApi`, and its signature has changed even in
  recent Media3 releases — genuinely still evolving, not just
  nominally unstable.
- Would add a new dependency for a single button.

Worth reconsidering if the app ever moves to unifying local and Cast
playback through Media3's own `CastPlayer`, rather than keeping a
separate `CastManager` — at that point, switching this button could be
part of that larger change rather than an isolated one.
