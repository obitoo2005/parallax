# Last Player

Last Player (repository name `parallax`) is an offline Android video player built around your own local videos: a smart library, a player with gestures and precision tools, saved Moments, and a small Studio that makes new files without touching the originals.

**Status: early build.** Every push builds an optimised APK on GitHub Actions, installs it on an Android 14 emulator and taps around at random; the build fails if the app crashes or freezes. It has been tried on one phone, where the older debug build felt laggy, which the current build addresses. Expect rough edges. [FEATURES.md](FEATURES.md) lists every part of the specification and what is actually done.

## Get the APK

1. Open the [Actions tab](../../actions/workflows/android.yml) and pick the newest green run on `main`.
2. Download the `parallax-apk` artifact (you need to be signed in to GitHub) and unzip it.
3. Install `app-release.apk` on an Android 8.0 or newer device. Android will ask you to allow installs from that source.

If an older build is installed, uninstall it once first: the older builds were signed with a different key, so Android refuses to install over them. After that, new builds install over each other and keep your library and settings.

The signing key is made by CI and kept in this repository's Actions cache, so it stays the same between builds. GitHub drops that cache after 7 days without a build; the next APK then needs one more uninstall. To keep one key for good, store a keystore as the repository secrets `PARALLAX_KEYSTORE_B64` (the file, base64) and `PARALLAX_KEYSTORE_PASSWORD`, with the key alias `parallax`.

If the app closes unexpectedly, it offers the details on the next launch with a **Copy details** button. Nothing is sent anywhere.

## What works in the code today

- **Library:** scans the videos Android shares through MediaStore, reads real metadata (codec, bitrate, HDR, rotation, audio channels, subtitles), and keeps a Room index. Search, 13 sort fields, quick filters, five layouts, details with full file facts. Works with Android 14's "selected photos and videos" access.
- **Discover:** rows built from your real history, such as continue watching, never opened, on this day and most replayed. No made-up content.
- **Player:** Media3 ExoPlayer, background playback with a media notification, picture in picture, gestures (seek, brightness, volume, zoom, hold to speed up), four control modes, frame stepping, A-B loop, sleep timer, speed per video, audio and subtitle tracks, external subtitle files, a searchable dialogue list, X-Ray decoder stats, and an ambient color glow.
- **Ghost Timeline:** remembers which parts of each video you watched and how often.
- **Moments:** save the current frame, time and subtitle line; edit, search and replay them.
- **Studio:** trim, extract audio and make a contact sheet. Results are saved as new files under Movies, Music or Pictures in a `Last Player` folder. Saving needs Android 10 or newer.
- **Look:** white (light) mode by default, with Dark, AMOLED and Frost in Space. The bottom bar, mini player and the video actions sheet are frosted glass that blurs what scrolls behind them on Android 12 and newer; older phones get a solid frosted fill.
- **Video actions:** the ⋮ button or a long press on a video opens a sheet with play next, add to queue, favorite, add to Moments, share, rename, move to Private Space, file info and delete. Delete moves the file to the system trash after Android's own confirmation, on Android 11 and newer only.
- **Space:** four looks, playback and gesture settings, watch history, hidden videos, history clearing and a device decoder report.
- **Command palette:** type things like "unwatched 4K videos longer than 20 minutes" or "dark theme".
- **Signature tools:** Temporal Lens (an analysed timeline of scenes, motion, loudness and your watching), Video Genome fingerprints, Similar videos, Echo Moments, Video Teleport (jump to "the quiet part" or a line of dialogue), Quantum Queue, Playback DNA rules, Playback Time Machine checkpoints and Scene Deck.
- **Picture:** brightness, contrast, exposure, gamma, saturation, hue, temperature, tint, night viewing, color modes and color-vision help, mirror and flip, with hold-to-compare and presets. Display only, the file never changes.
- **Audio:** balance, mono and channel swap processed inside the app, plus the device's own equalizer and loudness boost where the phone offers them.
- **Subtitle lab:** delay and frame-rate fixes for loaded subtitle files, save an adjusted copy, a second subtitle line, and pause, repeat or copy each line.
- **Time Microscope and Living Thumbnails:** hold the seek bar for a filmstrip that zooms down to single frames; hold a video card and slide to look through it.
- **Playlists:** whole videos or just a time range of them, played in order or saved as one new video.
- **Private Space:** an encrypted vault (AES-256-GCM, key bound to a PIN or password and to this phone) with protected names and thumbnails, auto-lock, screenshot blocking and fingerprint or face unlock on Android 11 and newer. Originals are deleted only after the encrypted copy is checked and you agree.

The app has no internet permission and no account. Nothing leaves the device.

## Not done yet

The specification is large. The biggest missing pieces are the rest of section 14 (Parallel Reality, Video Microscope, Shadow Room and others), on-device AI, smart playlists, sharpness and LUTs, audio delay and normalization, widgets, and any device or UI testing. See [FEATURES.md](FEATURES.md) and [docs/ROADMAP.md](docs/ROADMAP.md).

## Build it yourself

Requirements: JDK 17 and the Android SDK (AGP downloads the platform it needs).

```
./gradlew :core:test :app:assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. Without the `PARALLAX_KEYSTORE` environment variables it is signed with your local debug key.

- Kotlin 2.5, AGP 9.5, Gradle 9.6, compileSdk 37.1, targetSdk 37, minSdk 26.
- `core` is a plain Kotlin module with the query engine, command parser, subtitle parser, watch-range math and Discover rules. It also holds analysis, queue, colour, audio-mix and vault-encryption logic, with 58 unit tests.
- `app` is the Android app: Compose, Hilt, Room, DataStore, WorkManager, Media3, Coil 3.

More in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). The next engineering step is always in [docs/NEXT.md](docs/NEXT.md).
