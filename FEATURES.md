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
| 11 | Advanced visual controls | Implemented | Fit, fill, stretch, 16:9, 4:3, 21:9; zoom and pan. Picture panel (display only, the file is never changed): brightness, contrast, exposure, gamma, saturation, hue, temperature, tint, less blue light, night viewing, grayscale, sepia, negative, colour-vision help (approximate, not a medical aid), mirror and flip. Hold to compare with the original, reset per adjustment or all, named presets, remember for one video or use for all. Runs as a Media3 effect chain; the colour maths is tested in `core`. Missing: sharpness, highlights and shadows, black level, denoise, edge enhancement, crop, rotate by angle, LUT import, split-screen preview, presets by folder or playlist. |
| 12 | Professional audio system | Implemented | Audio track selection with unsupported tracks flagged. Processed inside Parallax for stereo PCM: balance, mono, channel swap (never louder than the source; mixing maths tested in `core`). Device effects, labelled as such in the UI: Android's Equalizer with the device's own presets and per-band levels, and LoudnessEnhancer capped at 10 dB; both report when a device doesn't offer them. Android's volume warnings are not bypassed. Missing: audio delay sync, external audio track, ReplayGain, normalization, compression, dialogue enhancement, night mode, visualizer, silence skipping as a toggle (DNA can skip silences), pitch. |
| 13 | Subtitle laboratory | Implemented | Embedded track selection, external SRT/VTT/ASS (text) loading through SAF, style (size, background, bold, outline), Dialogue Navigator with search. For a loaded file: delay in 0.1 s and 1 s steps, frame-rate fix (23.976, 24, 25), save an adjusted copy as a new SRT (the original is untouched). Second subtitle file shown above the main line. Pause after each line, repeat line and copy line, which also work for embedded tracks. Re-timing and lookup are tested in `core`. Missing: delay for embedded tracks (the player gives no full list of their lines), editing, translation, vocabulary bookmarks. |
| 14 | Signature features | In progress | See 14.1 to 14.20. |
| 14.1 | Temporal Lens | Implemented | On-device analysis (scene cuts, motion, loudness, silences, brightness) feeds a layered timeline with watched ranges, replay heat and moments; scrub with a frame preview and play from any point. Background analysis while charging is optional. |
| 14.2 | Time Microscope | Not started | Frame stepping exists in Precision mode; the dedicated tool does not. |
| 14.3 | Video Genome | Implemented | A compact visual fingerprint drawn from the analysis, shown in Details and the Lens, and used for Similar videos. |
| 14.4 | Parallel Reality | Not started | |
| 14.5 | Personal Memory Graph | Not started | Session history is recorded and can feed it later. |
| 14.6 | Ghost Timeline | Implemented | Watched ranges and replay heat recorded per video, drawn in details and on the seek bar, with clear. Range math tested in `core`. |
| 14.7 | Living Thumbnails | Not started | |
| 14.8 | Moment Capsules | In progress | Moments save time, frame, subtitle line, speed and accent color; edit, search, delete, play from moment. Missing: capsule bundling and export. |
| 14.9 | Video Teleport | Implemented | Type a moment ("quiet part", "loud scene", a line of dialogue, a time) and jump there across analysed videos and loaded subtitles. Query parsing is tested in `core`. |
| 14.10 | Quantum Queue | Implemented | Builds a queue from rules (time budget, count, length, folders, alternate folders, skip watched, unfinished first, shuffle) with a preview that explains what was left out; pin or drop items. Tested in `core`. |
| 14.11 | Cinematic Atmosphere | Implemented | Ambient edge color sampled from the frame (TextureView mode only). |
| 14.12 | Playback DNA | Implemented | Rules by folder, orientation, length or name set speed, subtitles, silence skipping and orientation lock when a matching video starts. A speed remembered for one video still wins. |
| 14.13 | Shadow Room | Not started | |
| 14.14 | Video X-Ray | Implemented | Live decoder names, codecs, resolution, frame rate, bitrate, buffer, rendered/dropped/skipped frames. |
| 14.15 | Echo Moments | Implemented | Finds moments in other videos that look and sound like the current one, from the analysis. |
| 14.16 | Temporal Playlists | Not started | |
| 14.17 | Video Microscope | Not started | |
| 14.18 | Focus Lens | Not started | |
| 14.19 | Playback Time Machine | Implemented | Checkpoints of the queue, position, speed and modes, saved automatically when a queue is replaced (up to 30) or by hand; restore or delete. Private Space playback is never saved. |
| 14.20 | Scene Deck | Implemented | Scenes from the analysis as cards: reorder, tag, hide (hidden scenes are skipped during playback, but you can still seek into them), play the deck as clips. |
| 15 | On-device AI intelligence | Not started | No model is bundled. |
| 16 | Universal search | In progress | Command palette parses natural phrases into library queries, navigation, themes, control modes and Studio tools (`core`, tested). Video Teleport searches moments and loaded subtitle text across the library. Missing: voice, search inside embedded subtitle tracks. |
| 17 | Playlists and queue | In progress | Room tables exist; play queue with reorder-free removal. Missing: playlist UI, smart playlists. |
| 18 | File management | In progress | Rename inside Parallax only, hide, share. Never renames, moves or deletes the file itself. Missing: real file operations with system confirmation, duplicates. |
| 19 | Private Space | Implemented | A real encrypted vault, separate from hiding. Files are encrypted with AES-256-GCM in segments (tested in `core` for tampering, truncation and wrong keys). The master key is sealed by a PBKDF2 key from a PIN (6+ digits) or password (8+ characters) and by an Android Keystore key, so it needs both the secret and this phone. Names, thumbnails and resume points are encrypted. Import checks the encrypted copy byte for byte before offering to delete the original, which is only deleted if you agree. Decrypted export, rate-limited unlock, lock right away or after 1 to 15 minutes, screenshot and recent-apps blocking, no history or checkpoints for vault playback, interrupted imports cleaned up. Fingerprint or face unlock on Android 11 and newer, using a Keystore key that needs a strong biometric check and stops working when fingerprints or faces change. The screen explains that a lost secret can't be recovered and that deleting from flash storage can't be guaranteed. Missing: private playlists beyond Play all; biometric unlock is Platform-limited on Android 8 to 10. |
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
| 31 | Security and privacy | Implemented | No network permission, no analytics, backup rules exclude all app data. Private Space encrypts stored media with keys bound to the device. Not audited by a third party. |
| 32 | Production testing | In progress | 58 unit tests in `core` pass locally and on CI (analysis, queues, subtitles, colour maths, audio mixing, vault encryption). No Android unit, UI or device tests yet. |
| 33 | Release engineering | In progress | CI builds a debug APK. No release signing, R8 tuning or store listing. |
| 34 | Implementation strategy | In progress | Foundation first; see `docs/ROADMAP.md`. |
| 35 | Coding-agent behavior | In progress | This matrix and `docs/NEXT.md` carry the honest state. |
| 36 | Definition of done | Not met | The app has not been run on a device. |
