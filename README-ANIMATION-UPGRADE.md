# TPhatmod 1.7.9 — Lyrics animation integration

This source update extends the existing lyric renderer rather than importing or bundling either reference mod.

## Reference mechanisms inspected

- LyricsFlow 1.0: `LFConfig.EnterAnim` (`WORD`, `FADE`, `RISE`, `NEON`) and `LFConfig.ExitAnim` (`FLOAT_UP`, `DRIFT`, `FADE`), plus its HUD/word timing and font resources.
- ShowTheLyrics 2.1.1: `Motion`, `LyricEffects`, `WordScatter`, `Frame`, `GlowLetters`, and the renderer's intro/outro/idle animation pipeline. Its motion model includes staggered per-character typing/deletion, wave/bounce/shake/pulse/float/sway, and word-layout scatter/stack/around placement.

## TPhatmod controls

### Entrance (15)
0 Pop, 1 Fade, 2 Float up, 3 Drop, 4 Typewriter, 5 Letter wave, 6 Neon flicker, 7 Slide from left, 8 Slide from right, 9 Zoom in, 10 Rotate in, 11 Scatter assemble, 12 Elastic pop, 13 Character typewriter, 14 Rise + fade.

### Exit (10)
0 Fade, 1 Float up, 2 Drift, 3 Shrink, 4 Drop, 5 Backspace, 6 Spin out, 7 Scatter, 8 Delete letters, 9 Zoom out.

### Idle motion (10)
0 None, 1 Wave, 2 Bounce, 3 Shake, 4 Pulse, 5 Float, 6 Sway, 7 Orbit, 8 Tilt, 9 Shimmer.

The existing 15 3D layout modes, per-word timestamps, karaoke highlighting, glow, outlines, extrusion, and world anchoring remain in place. Entrance/exit/idle effects are applied in the shared `LyricShapes.postFx` stage, so they work across the existing layouts. Character effects use the existing per-letter drawing path and preserve the current Minecraft text renderer/font pipeline.

## Compatibility notes

- Existing configuration keys are retained; the integer ranges for `lyricAppear`, `lyricExit`, and `lyricIdle` are extended. Existing values 0–6 keep their prior meanings.
- No classes or resources from the reference JARs are copied into TPhatmod.
- The source archive has not been Gradle-built in this environment (Gradle executable/wrapper and resolved Minecraft/Fabric dependencies are unavailable). Run `./gradlew build` in a configured Java 21 + Gradle environment before distributing the JAR.

## Network audio prefetch upgrade (server playback)

- Online YouTube PCM is decoded on a dedicated `TPhat-Audio-Prefetch` producer thread.
- A bounded 2 MiB PCM queue separates HTTP/Opus decoding from OpenAL writes (about 10.9 s at 48 kHz stereo 16-bit).
- HTTP range requests use 2 MiB ranges to reduce request churn and allow longer continuous reads; connect/read timeouts are 12 s / 30 s.
- The prefetch source propagates upstream errors and closes the HTTP stream when playback is stopped or the watchdog retries.
- This reduces short network jitter/under-runs; it cannot fix server-side packet loss, YouTube throttling, or a completely unstable connection.

Validation performed: `BufferedPcmSource` compiled with Java 21 and passed a 100-chunk producer/consumer continuity test. A full Fabric build was not run because Gradle is unavailable and this environment cannot resolve external hosts.
