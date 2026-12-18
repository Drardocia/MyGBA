# Changelog

## 1.2
- **Fast-forward audio:** the sound no longer sounds sped up. The new default, "Normal speed", plays the game's
  sound at its real pitch and tempo in 0.75-second clips (skipping ahead between them) while the game runs faster.
  Tested: at 4x a 4 Hz rhythm stays 4 Hz (a sped-up sound would be 16 Hz). "Sped up" (the old smooth mode) and
  "Muted" are still available in Settings > Audio.
- **Smoother fast-forward (second pass):** fast-forward now ticks in step with the screen's refresh (Choreographer,
  any refresh rate) instead of the audio buffer's timing, so every screen refresh shows exactly one new picture.
  Before, ticks and refreshes slowly drifted apart and a picture was now and then shown twice or skipped, which at 4x is
  a 4-frame hitch. Sound is written without blocking during fast-forward so it can't disturb the pacing.
- **Fast-forward button removed** from the screen. The Fast-forward tile in the in-game menu is now one tap: it turns
  fast-forward on at the speed from Settings > Misc (the only place the speed is set) and tapping it again turns it off.
- **D-pad works like a thumbstick:** the whole box is the touch area (the cross is drawn smaller inside it), the finger
  keeps steering when it slides past the edge, 8 directions with wider diagonals, and directions don't flicker on borders.
- **Layout editor: Remove / add buttons.** Remove any button you don't need; removed buttons are listed so you can add
  them back. Screen and Menu can't be removed. "Reset all" restores everything.
- **Save import / export** (Settings > Misc > Save files): bring in an in-game `.sav` (e.g. from MyBoy!) with size checks,
  a backup of the old save, and the auto-save state set aside (it would otherwise override the imported save).
- **Smooth fast-forward (first pass):** the old code handed the audio device uneven chunks (512 / 1024 frames in turns), so some
  frames lasted half as long as others and the picture looked blurry and juddery. Every tick now delivers exactly one
  steady slice of audio, so frames are evenly paced. Verified with the automated audio test (`tools/audio_test`).
- **Settings redesign:** side-by-side categories on tablets and in landscape, segmented selectors, value badges,
  cleaner sections. New **Remove** button for the ROM folder, and a list of added games with a remove button each
  (saves and save states are kept).
- **Buttons:** new default "Flat" style, soft translucent grey with a thin rim, like MyBoy!. Classic GBA and Outline
  are still there. The D-pad is one cross-shaped piece with arrows.
- **Video quality** (Settings > Video): 100 / 75 / 50 / 35 / 25 % of the screen's pixels. Lower = softer handheld look
  and less battery. The "Sharp" filter now keeps every pixel the same width at any zoom, so scrolling doesn't shimmer.
- **Menu button** is icon only.
- **Layout editor:** the screen can no longer leave the play area, snaps to the middle line (shown as a guide), stays
  centred while you change its width, and there is a Center button. Width is capped at the full width.
- **Battery:** the GPU only draws when the picture actually changes, no depth buffer, 60 Hz hint for 120 Hz phones,
  muted fast-forward skips audio processing, fewer pixels at lower video quality.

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
