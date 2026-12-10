# Tempo control studies

Open `tempo-controls.html` directly in a browser. No build, dependencies, network
access, or Android SDK is needed. It follows the native screen’s sage palette,
serif tempo marking, large BPM, and quiet rhythm summary, using system fonts
rather than downloading or duplicating the bundled Android fonts.

Three independent interactive alternatives:

1. **Familiar, with a faster lane** — existing side buttons, ±10, and a session
   return point. Recommended as the smallest production change.
2. **One compact control rail** — grouped ±1 / ±10 plus half/double tempo.
3. **Find it, then refine it** — side buttons, ±10, slider, and tempo presets.

All step buttons repeat after a 400 ms hold, every 90 ms, accelerating to 45 ms
after two seconds. They stop on release, cancellation, focus loss, tab hiding,
or the 20–300 BPM limits. Space and Enter support holding; standard button
activation supports assistive technology. Large jumps clamp rather than wrap.
Half/double rounds to the nearest whole BPM and clamps to the same limits.

These are design prototypes, not changes to the Android app. Playback, tap
tempo, configuration, direct numeric entry, persistence, and live beat animation
are deliberately not simulated. Marking ranges are illustrative; the Rust core
remains the production source of truth.

Suggested review: compare at phone width and in light/dark system appearance;
try short taps, long holds, cancellation, keyboard controls, and both limits.
