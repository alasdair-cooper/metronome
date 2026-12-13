# Metronome

A classical practice metronome built with [Crux](https://redbadger.github.io/crux/),
Rust, a Kotlin/Jetpack Compose Android app, and a SolidJS 2.0 browser client.
The interface follows the approved **Study**
prototype: sage surfaces, a large tempo with a compact adjustment rail, quiet beat indicators,
and a compact rhythm summary in both light and dark mode.

- Application ID: `alasdaircooper.metronome`
- Minimum: Android 14 (API 34), matching the Crux example baseline
- Compile/target SDK: Android 16 (API 36)
- Native architectures: ARM64 devices/emulators and x86-64 emulators

## Web client

With [mise](https://mise.jdx.dev/getting-started.html) and Python 3 installed, run
from the repository root:

```sh
mise trust
mise install rust cargo:wasm-bindgen-cli node npm:vite-plus npm:typescript
mise run web-serve
```

Open [http://localhost:8000](http://localhost:8000) and press **Play**. Playback
stops when the tab is hidden. Tempo and rhythm are saved in the browser, and
appearance follows the system.

The web client also has the −10 / − / + / +10 tempo rail and **½ tempo** /
**2× tempo** shortcuts. Hold a rail button with a pointer, Space, or Enter to
repeat after 400 ms, accelerating after two seconds. Release, move the pointer
outside the button, or leave the window to stop. Tempo stays within 20–300 BPM;
halving rounds half-beats up.

`mise run web-dev` starts the Vite Plus development server. `mise run web-check`
type-checks the SolidJS client against the generated WebAssembly declarations.
`mise run web-build` type-checks and builds a self-contained static site in
`web/dist/`. Serve that directory over HTTP(S) with `.wasm` files served as
`application/wasm`.

The web app links to the [Metronome privacy policy](web/public/privacy.html),
served at `/privacy.html`. After deployment, use the public HTTPS URL for that
page in Google Play Console.

### VPS deployment

The [image workflow](.github/workflows/image.yml) publishes the browser image to
`ghcr.io/alasdair-cooper/metronome` on pushes to `main`. Production Compose and
the VPS deployment workflow live in
[`personal-infra`](https://github.com/alasdair-cooper/personal-infra).

## Android use

- While the app is open, raise media volume above zero to play or set it to
  zero to stop. The device's volume buttons control media volume in the app.
- Use the −10 / − / + / +10 rail, or tap the large number to edit the tempo
  inline (20–300 BPM). Hold a rail button to repeat after 400 ms, speeding up
  after two seconds. Release or drag away to stop.
- **½ tempo** and **2× tempo** halve or double the tempo. Halving rounds
  half-beats up to a whole BPM; all adjustments clamp to the same tempo limits.
- Tap the Italian tempo marking to choose a preset BPM.
- Tap **Tap to set tempo** repeatedly in time with the beat; two taps establish
  a tempo and up to six taps smooth it. A gap over three seconds begins a new
  sequence.
- Tap the rhythm summary to open settings: 1–12 beats per bar, quarter notes,
  eighth notes, triplets, sixteenth notes, and an optional first-beat accent.
  UK English uses crotchets, quavers, and semiquavers.
- Tempo and rhythm are remembered locally. Playback at launch follows the media
  volume.
- Appearance follows the system's light/dark mode and dynamic theme colours.
  Fonts are bundled, with their OFL licenses
  in the APK; the app requires no network access.

Playback stops when the app goes into the background, headphones disconnect, or
another app takes audio focus. It keeps the screen awake while playing. Rotation
retains the core; there is no background playback service.

## Setup

Install [mise](https://mise.jdx.dev/getting-started.html), then from this directory:

```sh
mise trust
mise install
mise run android-sdk
```

Review and accept the Android SDK licenses when prompted. The SDK task installs
platform tools, API 36, build-tools 36.0.0, and NDK 29.0.14206865 using the
`sdkmanager` supplied by mise. Licenses are not automatically accepted.
Rust (including Android targets, rustfmt, and Clippy), Java 21, Gradle 8.13,
Android SDK command-line tools, and the BoltFFI CLI are pinned in `mise.toml`
and installed by mise. The checked-in official Gradle wrapper is also pinned
to 8.13 with a distribution checksum for Android Studio compatibility; the
mise build tasks use mise's Gradle installation.

Use `mise run` or `mise exec -- …` so Java, Rust, and `ANDROID_HOME` are set
correctly. On macOS, native Rust builds also require Apple's Command Line Tools.
The initial setup downloads tools and dependencies and needs internet access.

## Commit conventions

Use [Conventional Commits](https://www.conventionalcommits.org/) for local commit
subjects and PR titles (for example, `fix: correct tap timing` or
`feat(audio)!: change playback controls`). In Delta, `/commit` helps prepare a
message from the staged changes.

Local hook installation is optional and is not part of `mise install`. For
automatic feedback on commits, run `mise run git-hooks` from a terminal with
permission to update the checkout's Git config. The task skips CI and preserves
an existing custom hooks path or active Git hook. Without installing the hook,
you can check a proposed message by saving it to a file and running
`.githooks/commit-msg <message-file>` directly.

GitHub Actions checks PR titles targeting `main` with the same validator.
In GitHub repository settings, require **Conventional PR title** on `main` and
use squash merges with **Pull request title** as the default squash commit
message so the checked title becomes the commit subject.

## Android release proposals

Gradle reads `versionName` and `versionCode` from `android/version.json`.
Release Please proposes the next SemVer version and changelog based on commits
on `main`. To enable proposals, install a repository-scoped GitHub App with
Contents, Pull requests, and Issues write permissions. Set the repository
variable `RELEASE_APP_ID` and Actions secret `RELEASE_APP_PRIVATE_KEY`.

After Release Please updates `versionName`, the workflow sets the release PR's
`versionCode` to one higher than `main`. The **Android release version** check
enforces this before merge. This workflow only proposes versions; it does not
create GitHub Releases or publish APKs.

### Signed APKs

Create an `android-signing` GitHub Actions environment restricted to `main`.
Set `ANDROID_KEY_ALIAS` as an environment variable and add
`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, and
`ANDROID_KEY_PASSWORD` as environment secrets. Use a dedicated release key and
keep a secure backup: Android requires the same key for in-place updates.
The packaging workflow accepts Android SDK licenses non-interactively in CI;
review those terms before enabling it.

After the release PR merges, run **Package Android release** on `main`.
Leave **draft** off to rehearse signing and download the verified APK as an
Actions artifact. Enable **draft** to attach it to a draft `v<versionName>`
release targeting the exact workflow commit. If the upload fails, rerun that
workflow run to retry without creating another draft.

Before publishing the draft in GitHub, confirm its target and APK version,
copy the corresponding notes from `CHANGELOG.md`, and test installation and
an in-place update from an older APK signed with the same key. A debug-signed
installation generally needs to be uninstalled first, which removes its data.

## Build and run

```sh
mise run android-build
```

Gradle's `preBuild` runs `mise run android-bindings`, which:

1. Generates Kotlin message types from the Rust app using Crux's type generator.
2. Uses BoltFFI to build and package the Rust library and Kotlin FFI bindings.

Generated files live in `android/generated/` and are ignored; do not edit them.
Both message generation and native packaging run on every Android build, while
Cargo reuses its compilation cache. A direct Gradle build also runs this step,
but `mise` must be on its PATH.

The debug APK is `android/app/build/outputs/apk/debug/app-debug.apk`.
Connect an Android 14+ device with USB debugging enabled (or start an ARM64 or
x86-64 emulator), then:

```sh
mise exec -- adb install -r android/app/build/outputs/apk/debug/app-debug.apk
mise exec -- adb shell am start -n alasdaircooper.metronome/.MainActivity
```

You can also open `android/` in Android Studio. Use the SDK directory printed by
`mise exec -- printenv ANDROID_HOME` and the Java installation printed by
`mise where java` in the IDE. Ensure the IDE can find `mise`, or launch it from
a mise-enabled shell. Android Studio and emulator system images are optional
and not installed by this project.

## Validation

```sh
mise run check          # Rust formatting + Clippy, including code generation
mise run test           # Rust core tests
mise run android-check # Android lint and JVM tests
mise run android-test  # Connected-device Compose smoke test
```

Device tests exercise tempo, playback, configuration, and background stopping
through the real Rust bridge.
There are no separate JVM-only tests yet. Rust checks do not require Android SDK
packages or a connected device.

For an optional ARM64 emulator (macOS on Apple Silicon), install its packages
through mise's SDK tools, then create and launch a virtual device:

```sh
mise exec -- sdkmanager "emulator" "system-images;android-36;google_apis;arm64-v8a"
mise exec -- avdmanager create avd -n metronome -k "system-images;android-36;google_apis;arm64-v8a"
mise exec -- emulator -avd metronome
```

Review any additional licenses interactively. On an x86-64 host, use an x86-64
system image instead. Audible latency and Bluetooth routing should also be
checked on real hardware.

## Layout

```text
shared/                 Portable Crux app, native and web bindings, Kotlin type generator
android/app/            Native UI, AudioTrack output, and device tests
web/src/                SolidJS UI and Web Audio playback
shared/boltffi.toml      Android native packaging configuration
mise.toml               Tool versions and setup/build/check tasks
```

`shared/src/app.rs` owns tempo limits, tap averaging, playback state, rhythm,
and the Crux view model. The core requests settings loads and saves, and tells
each shell when to start, stop, or reconfigure playback. The shells own their
storage and audio APIs and report audio interruptions back to the core.
`shared/src/audio.rs` synthesizes 48 kHz mono PCM
using a fractional sample clock: subdivision never changes the displayed
quarter-note BPM, and tempo changes preserve phase. The downbeat, other beats,
and subdivisions have distinct pitches and levels.

Android streams short buffers on an audio-priority worker, not the main/UI
thread. Beat callbacks come from that stream; queued callbacks from stopped
sessions are discarded. `MetronomeCore` retains the core across activity
recreation, handles preferences, and releases the bridges when cleared.
`MetronomeAudio` handles audio focus.
The visual beat follows the generated audio stream; device/output buffering
can introduce a small visual/audio offset, especially with Bluetooth.

The browser loads the same Rust app and synthesizer through WebAssembly.
It schedules short PCM buffers ahead on the Web Audio clock and uses the output
clock to update beat indicators.

## Upstream references

The bridge, code generation, and Android tool versions follow the
[Crux 0.20.0 counter example](https://github.com/redbadger/crux/tree/a3d1256ecad6a43fbb6abc45b97124e920f72b4f/examples/counter),
using its matching BoltFFI 0.29.3 release rather than unreleased Crux APIs.
The Gradle wrapper files come from Gradle 8.13.
