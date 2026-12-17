# MyGBA

A free Game Boy Advance emulator for Android. Powered by [mGBA](https://mgba.io) (MPL-2.0). Costs $0 to build and run.
Plan: `docs/PLAN.md`. Beginner setup, signing key and updates: **`docs/GUIDE.md`**.

## Features
- **Load**: pick your ROM folder once and every `.gba` in it is listed (search, recents, continue-playing card); or open a single file. No storage permission needed.
- **Save**: in-game (battery) saves are automatic; save-state to 9 slots; optional auto-save/auto-load on exit/start.
- **Fast-forward**: 2x / 4x / 8x / 16x, toggle or hold, on-screen button, menu, or controller hotkey.
- **Audio unaffected by fast-forward**: a WSOLA time-stretcher keeps pitch natural and sound smooth at every speed
  (Settings > Audio can also mute during fast-forward). Tested: a 440 Hz tone stays ~440 Hz at 2x/4x/8x/16x.
- **Cheats**: add/edit/delete/toggle, GameShark, Action Replay, CodeBreaker, VBA (auto-detected), saved per game.
- **Settings**: Video, Audio, Input (button remapping), Layouts, Misc, Advanced, About.
- **Layout editor**: move and resize every button and the game screen, stretch the screen, separate portrait/landscape layouts.
- See `CHANGELOG.md` for what's new.

## Build it for free (pick one)

### A) Android Studio (free)
1. `./setup_mgba.sh` (downloads mGBA into `app/src/main/cpp/mgba`).
2. Open this folder in Android Studio, let it install the SDK, NDK 26.3 and CMake 3.22.1 when prompted.
3. Run. For an APK: Build > Build APK(s). It is signed with the debug key, so it installs without a paid account.

### B) No PC: GitHub Actions (free for public repos)
Push this folder to a GitHub repo. The workflow in `.github/workflows/build.yml` builds the APK; download it from the
run's **Artifacts** (`MyGBA-apk`).

## Notes
- Games: bring your own legally-owned ROMs. No BIOS needed (mGBA's built-in replacement is used).
- 16x needs a fast CPU. If audio crackles at high speeds on an older phone, use a lower speed or raise
  Settings > Audio > latency.
- The audio keeps pitch at any speed, but the music's tempo follows the game (that's how fast-forward works).

## Status
Native core builds and links on the host, and the stretcher was unit-tested. The Kotlin/Compose UI and on-device
behaviour have NOT been compiled or run yet (no Android SDK was available while writing this). Expect a few small
fixes on first build; see the issues you hit and send them over.
