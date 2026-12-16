# PARALLAX feature matrix

Every section of the specification, with its honest status. Statuses follow the spec's own scale:
Not started, In progress, Implemented, Tested, Device-verified, Platform-limited, Blocked.

- **Implemented** means the code is written and the debug APK builds on GitHub Actions. It has not been run on a phone.
- **Tested** means automated tests cover it and pass on CI. Today only the pure-Kotlin `core` module has tests.
- **Device-verified** is used for nothing yet, because no device or emulator testing has happened.

Last updated: 2026-12-16.

| # | Spec section | Status | What exists / what is missing |
|---|---|---|---|
| 1 | Core product philosophy | In progress | Real local media only, no fake data or metrics anywhere. Offline, no account, no network permission. |
| 2 | Technology stack | Implemented | Kotlin, Compose, Material 3 (custom theme), Media3 ExoPlayer, MediaSession and Transformer, MediaStore, SAF (open file, subtitle picker), Room, DataStore, Coroutines/Flow, Hilt, WorkManager, Coil 3. Versions pinned in `gradle/libs.versions.toml`. |
| 3 | Visual identity (Liquid Cinema) | Implemented | Nine palettes (AMOLED, Obsidian, Midnight, Frost, Cinema Red, Monochrome, Retro Film, Cyberpunk, Warm Paper), monospace HUD numerals, reduce-motion setting. Missing: animated liquid transitions, custom typeface, motion system. |
| 4 | Navigation architecture | Implemented | Five destinations (Discover, Library, Moments, Studio, Space), bottom bar on phones and rail at 600dp and wider, type-safe routes, mini player, command palette. |
| 5 | Intelligent gallery and media library | In progress | MediaStore scan (all volumes the platform exposes), Room index, metadata probe (codec, bitrate, HDR, rotation, channels, subtitles), scoped storage with partial-access support, external open. Layouts: grid, posters, list, compact, folders. Sorting by 13 fields. Quick filters: unwatched, in progress, favorites, landscape, portrait, 4K, HDR, short, long, problems. Missing: masonry, calendar, timeline, cover flow, filmstrip, magazine, wall, constellation, map layouts; saved smart collections; tags UI; duplicate detection; animated previews; custom thumbnail choice; blur and black-frame avoidance. |
| 6 | Discover screen | Implemented | Hero plus rows from real history: continue, recently added, recently watched, forgotten, never opened, on this day, this week, long watches, quick watches, most replayed, favorites, time capsule. Surprise me. Missing: hidden gems scoring beyond the rules in `core`. |
| 7 | Universal playback engine | In progress | Media3 ExoPlayer with platform decoders, unified `PlayerController`, background playback through `MediaSessionService`, resume points, per-video speed, error messages, device decoder report. No claim of universal format support: Parallax plays what the device's decoders handle. Missing: software decoder backend (FFmpeg extension needs a licensing review), manual decoder choice, 360° video, buffering policy settings, external player hand-off. |
| 8 | Player interface modes | In progress | Standard, Minimal, Cinema and Precision modes; mini player (compact). Missing: Social (vertical swipe) mode, Custom layout editor, waveform and scene markers in Precision. |
| 9 | Playback controls | In progress | Play/pause, stop, previous/next, configurable skip, double-tap seek, scrub seek, frame step forward and back, repeat one/all, shuffle, A-B loop, sleep timer (minutes or end of video), speed 0.25× to 4× with remember-per-video, hold-to-boost, orientation control, touch lock, keep awake, background audio, auto resume, completion threshold. Missing: seek thumbnails, multiple saved segments, intro/outro skip, chapters, pause at timestamp, speed profiles, pitch toggle, child lock. |
| 10 | Gesture engine | In progress | Tap, double tap left/right, vertical brightness/volume, horizontal seek, pinch zoom with pan, long-press boost; each can be turned off; left-handed swap; haptics toggle. Missing: two-finger screenshot, swipe down/up actions, triple tap, sensitivity, zones editor, one-handed mode, keyboard and controller shortcuts, tutorial. |
| 11 | Advanced visual controls | In progress | Fit, fill, stretch, 16:9, 4:3, 21:9; zoom and pan. Missing: brightness/contrast/saturation/sharpness filters, crop, mirror, rotate, deinterlace, color presets. |
| 12 | Professional audio system | In progress | Audio track selection with unsupported tracks flagged. Missing: equalizer, boost, normalization, delay sync, downmix, audio-only visualizer. |
| 13 | Subtitle laboratory | In progress | Embedded track selection, external SRT/VTT/ASS (text) loading through SAF, style (size, background, bold, outline), dialogue navigator with search. Parser and tools live in `core` with tests. Missing: delay adjust UI, dual subtitles, translation, editing, export. |
| 14 | Signature features | In progress | See 14.1 to 14.20. |
| 14.1 | Temporal Lens | Not started | |
| 14.2 | Time Microscope | Not started | Frame stepping exists in Precision mode; the dedicated tool does not. |
| 14.3 | Video Genome | Not started | |
| 14.4 | Parallel Reality | Not started | |
| 14.5 | Personal Memory Graph | Not started | Session history is recorded and can feed it later. |
| 14.6 | Ghost Timeline | Implemented | Watched ranges and replay heat recorded per video, drawn in details and on the seek bar, with clear. Range math tested in `core`. |
| 14.7 | Living Thumbnails | Not started | |
| 14.8 | Moment Capsules | In progress | Moments save time, frame, subtitle line, speed and accent color; edit, search, delete, play from moment. Missing: capsule bundling and export. |
| 14.9 | Video Teleport | Not started | |
| 14.10 | Quantum Queue | Not started | A plain queue exists. |
| 14.11 | Cinematic Atmosphere | Implemented | Ambient edge color sampled from the frame (TextureView mode only). |
| 14.12 | Playback DNA | Not started | |
| 14.13 | Shadow Room | Not started | |
| 14.14 | Video X-Ray | Implemented | Live decoder names, codecs, resolution, frame rate, bitrate, buffer, rendered/dropped/skipped frames. |
| 14.15 | Echo Moments | Not started | |
| 14.16 | Temporal Playlists | Not started | |
| 14.17 | Video Microscope | Not started | |
| 14.18 | Focus Lens | Not started | |
| 14.19 | Playback Time Machine | Not started | Watch history screen exists. |
| 14.20 | Scene Deck | Not started | |
| 15 | On-device AI intelligence | Not started | No model is bundled. |
| 16 | Universal search | In progress | Command palette parses natural phrases into library queries, navigation, themes, control modes and Studio tools (`core`, tested). Missing: search inside subtitles across the library, voice. |
| 17 | Playlists and queue | In progress | Room tables exist; play queue with reorder-free removal. Missing: playlist UI, smart playlists. |
| 18 | File management | In progress | Rename inside Parallax only, hide, share. Never renames, moves or deletes the file itself. Missing: real file operations with system confirmation, duplicates. |
| 19 | Private Space | Not started | Hiding from the library exists; a locked, biometric private space does not. |
| 20 | Studio | In progress | Trim, extract audio (Media3 Transformer) and contact sheet; output goes to new files in Movies/Music/Pictures/Parallax, originals never touched; Android 10 or newer for saving. Missing: merge, convert, compress, GIF, speed ramp, rotate, filters. |
| 21 | Multitasking and Android integration | In progress | Picture in picture (auto on Android 12+), media notification and session, open-with and share intents, launcher shortcuts. Missing: widgets, Quick Settings tile, Cast, split-screen tuning. |
| 22 | Advanced session modes | Not started | |
| 23 | Viewing analytics | In progress | Totals and session history in Space. Missing: charts and insights. |
| 24 | Personalization | In progress | Themes, control mode, gestures, playback defaults. Missing: profiles, icon choice, layout editor. |
| 25 | Accessibility and internationalization | In progress | All UI strings in `strings.xml`, RTL-aware seek bar and mirrored icons, content descriptions, reduce motion. Gap: phrases built inside `core` (query descriptions) are English. No translations yet. |
| 26 | Screen inventory | In progress | Built: Discover, Library, Details, Player, Moments, Studio, Space, Playback settings, History, Device capabilities, command palette. Each has loading, empty, error and no-access states where they apply. |
| 27 | Application architecture | Implemented | Modules `core` (pure Kotlin) and `app`; MVVM with Hilt; single player owner. See `docs/ARCHITECTURE.md`. |
| 28 | Database and persistence | Implemented | Room: videos, video state, moments, sessions, playlists. DataStore for settings. |
| 29 | Permissions and storage | Implemented | READ_MEDIA_VIDEO (13+), READ_MEDIA_VISUAL_USER_SELECTED (14+), READ_EXTERNAL_STORAGE (12 and lower), notifications. No all-files access. |
| 30 | Performance engineering | Not started | No profiling yet. Baseline profile not generated. |
| 31 | Security and privacy | In progress | No network permission, no analytics, backup rules exclude all app data. Missing: private space encryption. |
| 32 | Production testing | In progress | 24 unit tests in `core` pass on CI. No Android unit, UI or device tests yet. |
| 33 | Release engineering | In progress | CI builds a debug APK. No release signing, R8 tuning or store listing. |
| 34 | Implementation strategy | In progress | Foundation first; see `docs/ROADMAP.md`. |
| 35 | Coding-agent behavior | In progress | This matrix and `docs/NEXT.md` carry the honest state. |
| 36 | Definition of done | Not met | The app has not been run on a device. |
