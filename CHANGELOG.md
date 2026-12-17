# Changelog

## 1.1
- **Fixed: no sound.** The emulator core's master volume was never initialised and stayed at 0. Verified with an
  automated test: before = silence, after = clean 440 Hz tone at 1x/2x/4x/8x/16x.
- **Layout editor** (Settings > Layouts > Edit layout, or in-game Menu > Edit layout): drag every button and the game
  screen anywhere, resize each one, and **stretch the screen** independently in width and height. Separate portrait
  and landscape layouts.
- **New buttons:** hand-drawn glass buttons with gloss, rims, shadows and pressed states; three styles
  (Glass, Classic GBA, Outline) and adjustable opacity; D-pad with arrows and sliding.
- **New in-game menu** in the style of classic handheld emulators: tiles, a big speed picker, and save/load slots with
  screenshots and dates (plus an Auto-save slot).
- **ROM folder:** choose your games folder once; every .gba/.agb inside (and sub-folders) is listed. Search, recently
  played, "Continue playing" card with the last screenshot. Single files can still be opened.
- **New home screen and overall design**, new settings design, new app icon (adaptive + themed icon).
- **Battery:** the emulator thread now sleeps (no polling) and the audio device is released while paused or in the
  background; no per-frame memory allocation; optional "Battery saver" audio mode; idle-loop optimisation on by
  default; frame skipping while fast-forwarding.
- App renamed to MyGBA.

## 1.0
- First version: load, save states, fast-forward (pitch-preserving audio), cheats, settings.
