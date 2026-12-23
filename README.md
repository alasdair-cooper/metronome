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
lints handwritten web code (use arrow functions instead of `function` declarations)
and type-checks the SolidJS client against the generated WebAssembly declarations.
`mise run web-build` runs those checks and builds a self-contained static site in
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
  At zero volume, **Media volume is muted** appears below the tempo.
- Use the −10 / − / + / +10 rail, or tap the large number to edit the tempo
  inline (20–300 BPM). Hold a rail button to repeat after 400 ms, speeding up
  after two seconds. Release or drag away to stop.
- Tap the Italian tempo marking to choose a preset BPM.
- Tap **Tap to set tempo** repeatedly in time with the beat; two taps establish
  a tempo and up to six taps smooth it. A gap over three seconds begins a new
  sequence.
- Tap the rhythm summary to open settings: 1–12 beats per bar, quarter notes,
  eighth notes, triplets, sixteenth notes, and an optional first-beat accent.
  UK English uses crotchets, quavers, and semiquavers.
- Tempo and rhythm are remembered locally. Playback on the first open in a
  process follows the media volume.
- Appearance follows the system's light/dark mode and dynamic theme colours.
  Fonts are bundled, with their OFL licenses
  in the APK; the app requires no network access.

The shared Android and web tempo font, Metronome Tempo Italic, is a Latin
subset of Edwin Italic. Its original license is in `android/licenses/edwin-OFL.txt`.
To regenerate it, install `fonttools==4.60.2` in a Python virtual environment
and run `python android/subset-tempo-font.py /path/to/edwin_italic.otf`.
The original font is available from Git at
`bae8161:android/app/src/main/res/font/edwin_italic.otf`.

An active click continues when you switch apps or lock the screen. Use the
system media control to stop it, or turn media volume to zero. Playback also
stops when headphones disconnect or another app takes audio focus. Returning to
the app after a stop doesn't restart the click at the same volume; lower media
volume to zero and raise it again while the app is visible. The screen stays
awake while the app is visible and playing.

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

Merging a release PR changes `android/version.json` on `main` and starts
**Package Android release**. The workflow builds the exact merged commit,
signs and verifies the APK, attaches it to a draft `v<versionName>` release,
and publishes automatically once the upload succeeds. If packaging or upload
fails, rerun the failed workflow; the release remains unpublished.

You can also run the workflow manually on `main` with **publish** off to
download an Actions artifact for testing without creating a release. A
debug-signed installation generally needs to be uninstalled before installing
a release-signed APK, which removes its data.

### Google Play internal testing

**Package Android release** also produces `metronome.aab` in the
`metronome-play-bundle` Actions artifact. The same `android-signing` credentials
sign the APK and the bundle; for Play, that key must be registered as the app's
**upload key**. With Google managing a different **app signing key**, Play builds
and GitHub APKs cannot update one another in place. Use the Play install for
testing updates through Play.

If `android-signing` already works, reuse it rather than generating a new key.
For a fresh setup, create the key outside the checkout and back it up securely:

```sh
mise exec -- keytool -genkeypair -keystore "$HOME/metronome-upload.p12" \
  -storetype PKCS12 -alias metronome-upload -keyalg RSA -keysize 2048 -validity 10000
```

Set `ANDROID_KEY_ALIAS` to `metronome-upload`, set both password secrets to
the PKCS12 password, and, after creating the environment in GitHub, upload the
encoded keystore without printing it (from the repository, using `gh`):

```sh
base64 < "$HOME/metronome-upload.p12" |
  gh secret set ANDROID_KEYSTORE_BASE64 --repo alasdair-cooper/metronome --env android-signing
```

1. **Bootstrap the track.** Once the workflow is on `main` and `android-signing`
   is configured, run **Package Android release** on `main` with both publish
   options off. Download and unzip `metronome-play-bundle`. In Play Console,
   open **Testing → Internal testing**, add testers, and create the first
   release for `alasdaircooper.metronome` by uploading `metronome.aab`. Follow
   the Play App Signing prompts and roll out the release. Share the opt-in link
   with your testers and verify installation through Play.
2. **Create the CI identity in Google Cloud.** Enable the **Google Play Android
   Developer API** (`androidpublisher.googleapis.com`), **IAM**, **IAM Service
   Account Credentials**, and **Security Token Service** APIs. Create a dedicated
   service account without a JSON key. Set up
   [Workload Identity Federation for GitHub Actions](https://cloud.google.com/iam/docs/workload-identity-federation-with-deployment-pipelines):
   use issuer `https://token.actions.githubusercontent.com`, map
   `google.subject=assertion.sub` and `attribute.repository=assertion.repository`,
   and set the provider condition (for this repository) to:

   ```text
   assertion.repository == 'alasdair-cooper/metronome' &&
   assertion.ref == 'refs/heads/main' &&
   assertion.sub == 'repo:alasdair-cooper/metronome:environment:google-play-internal'
   ```

   Grant **Workload Identity User** (`roles/iam.workloadIdentityUser`) on the
   service account to
   `principalSet://iam.googleapis.com/projects/PROJECT_NUMBER/locations/global/workloadIdentityPools/POOL_ID/attribute.repository/alasdair-cooper/metronome`.
   Use a dedicated pool for this trust configuration, and use the numeric Google
   Cloud project number, not the project ID.
3. **Grant access to Play.** In Play Console → **Users and permissions**, invite
   the service account email. Under **App permissions**, select Metronome and
   grant **View app information (read-only)** and **Release apps to testing
   tracks**. Do not grant production release access.
4. **Enable the workflow.** Create a `google-play-internal` GitHub Actions
   environment restricted to `main`. Set environment variables
   `PLAY_WORKLOAD_IDENTITY_PROVIDER` to
   `projects/PROJECT_NUMBER/locations/global/workloadIdentityPools/POOL_ID/providers/PROVIDER_ID`
   and `PLAY_SERVICE_ACCOUNT` to the service account email. Then set the
   **repository** Actions variable `PLAY_INTERNAL_ENABLED` to `true`.
5. **Verify the next release.** Merge the next version proposal so
   `android/version.json` has a new `versionCode`. The packaging workflow
   independently publishes the GitHub APK and sends the AAB to Play internal
   testing. You can also manually dispatch with `publish_play` checked for a
   new version already on `main`; the bootstrap version is already on the
   track and is not an end-to-end test of uploading a new bundle. Check the
   workflow and confirm the new version in Play Console and on a tester device.

Production is deliberately manual. Complete the store listing, app content and
data safety declarations, and supply the public HTTPS privacy policy URL. If
Play Console requires a closed test before granting production access, internal
testing does not count. When eligible, select the tested bundle from the
library for your closed or production release and submit it in Play Console.
Declare the `mediaPlayback` foreground service in Play Console for the
background click.

## Build and run

```sh
mise run android-build
```

Gradle's `preBuild` runs `mise run android-bindings`, which:

1. Generates Kotlin message types from the Rust app using Crux's type generator.
2. Uses BoltFFI to build and package the Rust library and Kotlin FFI bindings.
   Both Android variants use the Cargo release profile for the native library,
   since Gradle shares the generated libraries between variants.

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

Device tests exercise tempo, playback, configuration, and background playback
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
sessions are discarded. The application owns `MetronomeCore` and its
preferences across activity recreation. `MetronomePlaybackService` holds a
media session and wake lock only during playback. `MetronomeAudio` handles audio
focus.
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
