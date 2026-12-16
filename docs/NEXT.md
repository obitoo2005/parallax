# Next engineering action

Updated 2026-12-16.

1. Done: `:app:assembleDebug` is green on GitHub Actions and uploads `parallax-debug-apk`. Last green commit adds Private Space.
2. Install the debug APK on an emulator, walk every screen (including Picture, Audio, Subtitle lab and Private Space), and record what breaks in FEATURES.md.
3. Add biometric unlock to Private Space (BiometricPrompt with a Keystore key that needs user authentication).
4. Add tests for `LibraryRepository`, `PlayerController` history recording and the vault import path.
