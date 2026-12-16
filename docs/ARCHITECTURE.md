# Architecture

## Modules

- `core`: pure Kotlin, no Android. Library query engine and filters, natural-language command parser, subtitle parser and tools (SRT, WebVTT, ASS text), watch ranges and replay heat (Ghost Timeline), Discover section rules and Surprise Me, formatters. Unit-tested.
- `app`: the Android application.

## App layers (`com.parallax.player`)

| Package | Role |
|---|---|
| `data.db` | Room entities and DAOs: videos, per-video state (resume point, watched ranges, heat, speed, favorite, hidden, custom title), moments, playback sessions, playlists. |
| `data.settings` | `SettingsRepository` over DataStore, exposing `AppSettings`. |
| `data.media` | `MediaAccess` (permission state, including partial access), `MediaStoreScanner`, `MetadataProbe` (MediaExtractor and MediaMetadataRetriever). |
| `data.repo` | `LibraryRepository` (scan, index, observe, favorites, hide, rename) and `MomentsRepository`. |
| `work` | WorkManager jobs: periodic rescan and background metadata probing. |
| `playback` | `PlayerHolder` owns the single ExoPlayer. `PlaybackService` is the `MediaSessionService`. `PlayerController` publishes `PlaybackUiState` and records history, ranges, heat and sessions. |
| `studio` | `StudioEngine`: Media3 Transformer trim and audio extraction, contact sheets, publishing through MediaStore with `IS_PENDING`. Never overwrites. |
| `capability` | `DeviceCapabilities`: decoders, HDR types, refresh rates, PiP support. |
| `ui.*` | Compose screens with Hilt ViewModels, one package per destination, plus `components`, `theme`, `navigation`, `command`. |

## Flow

`MainActivity` hosts `ParallaxRoot`, which applies the theme from settings and builds the `NavHost` with type-safe routes. Screens read `StateFlow`s from their ViewModels. Every screen models loading, empty, error and no-access states explicitly.

Playback is screen-independent: any screen asks `PlayerController` to play a list, and the mini player, the full player and the notification all observe the same state.

## Rules the code follows

- Scoped storage only: content URIs, no all-files access.
- Originals are never modified; Parallax-only renames live in Room.
- All user-facing text is in `res/values/strings.xml`.
