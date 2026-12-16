# Roadmap

Order of work, foundation first. Each step should end with a green CI build.

1. **Done (unverified on device):** core logic, data layer, playback engine, five destinations, player, Moments, Studio basics, Space settings, CI APK, picture adjustments, audio channel mix and device equalizer, subtitle lab, Private Space encryption, and eight section 14 features (Temporal Lens, Genome, Teleport, Quantum Queue, DNA, Echo, Time Machine, Scene Deck).
2. **Make it run well:** install on an emulator and real phones, fix crashes, permission flows on Android 8, 10, 13 and 14, PiP and background playback, rotation. Add Robolectric or instrumented tests for the repository and controller.
3. **Library depth:** saved smart collections, tags, duplicates, more layouts (timeline, calendar), animated previews, seek-bar thumbnails.
4. **Player depth:** chapters, intro/outro skip, saved segments, speed profiles, pitch, sharpness and LUTs (section 11), audio delay and normalization (section 12), subtitle editing (section 13), custom layout editor.
5. **Signature features (section 14):** Time Microscope, Living Thumbnails, Temporal Playlists, Parallel Reality, then the rest.
6. **Private Space:** biometric unlock and private playlists (encryption is done).
7. **Android integration:** widgets, Quick Settings tile, Cast (section 21).
8. **On-device intelligence** (section 15), only with a model that runs locally and has a clear license.
9. **Release:** R8 rules, baseline profile, release signing kept out of the repo, store assets (sections 30, 33).
