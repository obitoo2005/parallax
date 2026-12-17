# Next engineering action

Updated 2026-12-17.

1. Done: CI builds the R8 release APK (`parallax-apk`) and runs it on an Android 14 emulator with random taps (job `emulator-check`). Latest work: a performance pass after the user found the debug build laggy and buggy on their phone (see FEATURES row 30), a crash log offered on the next launch, and the Liquid Glass default look with neutral colours, one icon size scale and faster screen transitions. On 2026-12-17 the app became Last Player with a white default look copied from the user's mockup, real backdrop blur on Android 12 and newer, and a video actions sheet (FEATURES rows 3 and 18). The emulator job prints small screenshots between `SHOT-BEGIN` and `SHOT-END` lines in its log, because the artifact download host is blocked from the agent's network.
2. Waiting on the user: which screens still feel slow or broken on the new build, and any crash details they copy. Fix those first.
3. Then: the Personal Memory Graph screen (core logic is done; an unfinished screen is in `git stash` as "memory-graph-screen" in the agent's working copy only, so it may be gone), M3U import and export, external audio track, per-video audio delay.
4. Performance still to do: an app-specific baseline profile (needs a Macrobenchmark run on the emulator job), and checking Focus Lens, Parallel Reality and Video Microscope, which decode frames themselves.
5. Add tests for `LibraryRepository`, `PlayerController` history recording and the vault import path.
