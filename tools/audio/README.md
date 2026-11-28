# Solve Block audio generator

All sound effects and both music loops are **synthesized from code** in
`synth.py`. No samples or downloaded material are used, so the audio is
original and license-free. Output is deterministic (fixed random seeds), so a
re-run produces the same files.

## Regenerate

```sh
python3 tools/audio/synth.py            # everything (~30 s on a laptop)
python3 tools/audio/check_audio.py      # verify format, levels, clicks, loop seams
```

Useful options:

```sh
python3 tools/audio/synth.py --list                        # list all names
python3 tools/audio/synth.py --only sfx_gem music_menu     # render a subset
python3 tools/audio/synth.py --music-format wav            # force WAV music
python3 tools/audio/synth.py --verbose                     # print music stem levels
python3 tools/audio/check_audio.py --plots /tmp/plots      # PNG waveform + spectrogram (needs Pillow)
```

Requirements: Python 3.8+ with only the standard library. On macOS, `afconvert`
is used to encode the music as FLAC. Without it, the script falls back to WAV
music (`--music-format auto`). `check_audio.py` also uses `afconvert` and `afinfo`
to decode and inspect FLAC files.

## Output (`app/src/main/res/raw/`)

| File | Length | Notes |
|---|---|---|
| `sfx_tile_slide.wav` | 0.18 s | swept band-passed noise, stick-slip grain, wood resonances |
| `sfx_tile_snap.wav` | 0.12 s | modal maple knock + tiny settle bounce |
| `sfx_blocked.wav` | 0.15 s | low pitch-dropping thud, low-passed, soft rebound |
| `sfx_rotate.wav` | 0.15 s | three ratchet clicks (wood body + brass tick) |
| `sfx_launch.wav` | 0.30 s | kick thump + brass bar modes + spring "boing" |
| `sfx_roll_loop.wav` | 1.000 s | **seamless loop**: rumble + groove resonances, 7/14 Hz rotation texture |
| `sfx_gem.wav` | 0.40 s | two-note FM chime E6 to B6 |
| `sfx_portal.wav` | 0.45 s | rising band-pass whoosh + gliding tremolo shimmer |
| `sfx_goal_drop.wav` | 0.70 s | glass tick, hollow wood clunk, accelerating rattle, descending swirl |
| `sfx_star_1/2/3.wav` | 0.45 s | soft stamp thump + warm chime on C6 / E6 / G6 |
| `sfx_win.wav` | 2.0 s | marimba arpeggio C5-E6, shimmering detuned bell chord, twinkles |
| `sfx_button.wav` | 0.08 s | rounded pitch-drop "pop" |
| `sfx_coin.wav` | 0.25 s | two-tone ding B5 to E6 |
| `sfx_unlock.wav` | 0.70 s | rising celesta arpeggio G5-D7 + swell |
| `sfx_wheel_tick.wav` | 0.04 s | tiny wooden peg click |
| `sfx_purchase.wav` | 0.60 s | coin-clink cascade + C6/G6 chime |
| `sfx_hint.wav` | 0.40 s | soft pentatonic sparkle pings + air |
| `sfx_undo.wav` | 0.15 s | reverse swish (descending band, reversed knock) |
| `sfx_chest.wav` | 0.80 s | latch knock, stick-slip wooden creak, sparkle arpeggio |
| `music_menu.flac` | 48.0 s | C major, 90 BPM, light swing; A / A' / B / tag (18 bars) |
| `music_game.flac` | 64.0 s | F major, 75 BPM, calmer; A / B / tag (20 bars), no percussion |

All files are mono, 44.1 kHz, 16-bit. Every sound effect starts and ends on an
exact zero, has an attack ramp of at least 2 ms and a smooth release, has zero
DC, and peaks at -1 dBFS. The music peaks at -3 dBFS.

## Why FLAC for music (not AAC/m4a)

AAC encoders add priming and padding samples, which leave a gap or click at the
loop point and add start-up latency. FLAC is lossless and sample-exact:
the decoded files are bit-identical to the rendered WAVs and have the exact
frame counts (48.000 s and 64.000 s). Android decodes FLAC natively. Never put
`music_x.wav` and `music_x.flac` in `res/raw` together, because Android would
see a duplicate resource name. The script removes the other format.

## How the loops are made seamless

* **Music:** the song is rendered with a 6 s silent tail. After mixing and
  reverb, everything past the loop length (ringing notes, reverb tail, pads
  releasing) is added back onto the start, and notes humanized to before 0:00
  are wrapped to the end. That is exactly what the loop sounds like in steady
  state, so the seam has no gap, click or missing reverb.
* **Rolling loop:** the noise layers are rendered 0.12 s longer than 1 s, and
  the extra tail is equal-power crossfaded into the start. All periodic
  modulators use whole-Hz rates, so they repeat exactly every second.

## Playback notes

* SFX: `SoundPool` (all files are small, uncompressed PCM).
* Music: `MediaPlayer.setLooping(true)` works. On some devices, `MediaPlayer` can
  leave a few ms between loop iterations. If that is audible, use ExoPlayer/Media3
  with `REPEAT_MODE_ONE`, which typically loops FLAC gaplessly.
* `sfx_roll_loop` is meant to play looped with its volume and rate scaled by
  ball speed (SoundPool `loop = -1` and `setRate`).

## Synthesis techniques (see `synth.py`)

* Modal synthesis: two-pole resonator recurrences produce exponentially decaying
  sinusoids, so `sin()` isn't called per sample. Inharmonic ratios give wood,
  marimba, kalimba, brass and coins.
* FM synthesis: bells, chimes and sparkle.
* Karplus-Strong: harp arpeggios in the music, with allpass fractional-delay tuning.
* Filtered noise: one-pole filters and RBJ biquads, static or swept.
* Mono Schroeder reverb: 4 damped combs + 2 allpasses, with energy-normalized
  wet level.
* Music: chord progressions with voice-led pads (common tones are held),
  per-pitch note caching, humanized timing and velocity, and velocity-dependent
  mallet brightness.
