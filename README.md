<div align="center">
  <img alt="EdgeMind" src="branding/EdgeMind_Primary_Brand_Reversed.png" width="380">
</div>

<h1 align="center">EdgeMind</h1>

<p align="center">
  <a href="https://github.com/LWWZH/EdgeMind/actions/workflows/android.yml"><img src="https://github.com/LWWZH/EdgeMind/actions/workflows/android.yml/badge.svg" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow.svg" alt="License: MIT"></a>
  <img src="https://img.shields.io/badge/Android-arm64--v8a%20only-brightgreen" alt="Android arm64">
</p>

<p align="center">
  An AI workstation that runs entirely on your Android phone. The first engine is a
  local LLM powered by <a href="https://github.com/ggml-org/llama.cpp">llama.cpp</a> (pinned as
  a git submodule); audio.cpp and stable-diffusion.cpp engines are planned as
  separate native libraries alongside it. Built with Jetpack Compose and
  Material Design 3.
</p>

> [!NOTE]
> **Status:** v1.0 — text chat with on-device GGUF models. Runs on real arm64
> devices; there is no x86_64/emulator build.

**Contents:** [Features](#features) · [Building](#building) ·
[Architecture](#architecture) · [Limitations / roadmap](#limitations--roadmap) ·
[Branding](#branding) · [License](#license)

## Features

- **Chat** — streaming token generation, stop/regenerate, copy replies,
  conversation history, measured tok/s per reply. Stick-to-bottom scrolling
  that releases while you scroll up during generation.
- **Markdown rendering** — assistant replies render GitHub-flavored Markdown
  (headings, lists, tables, fenced/inline code, links). Streaming replies use
  an incremental append-only parser so text renders as it arrives.
- **Attachments** — attach up to 5 files (25 MB each) per message:
  - text-like files (`.txt`, `.md`, `.json`, code, …) are extracted and
    injected into the prompt (8k chars/file, 16k total per prompt);
  - images are previewed in the conversation (the current text-only model
    cannot analyze them yet — see Limitations);
  - other files (incl. PDF) appear as chips that open in external apps.
- **Models** — download curated GGUF models (Llama 3.2 1B, Qwen2.5 1.5B/3B,
  SmolLM2 1.7B, all Q4_K_M) with resumable downloads, or import your own
  `.gguf` from device storage. Models live in app storage; the last active
  model reloads automatically.
- **Settings** — system prompt, temperature/top-P/top-K/repeat penalty,
  max tokens, context size (default 4096), inference threads, theme
  (system/light/dark + dynamic color).

## Building

Requirements:

- Android Studio (with NDK/CMake support), or JDK 25 + the Gradle wrapper
  (the daemon JVM toolchain is pinned to 25 in
  `gradle/gradle-daemon-jvm.properties`).
- Android SDK components pinned in `app/build.gradle.kts` — install with:

  ```bash
  sdkmanager "platforms;android-37.0" "build-tools;38.0.0-rc2" \
             "cmake;3.22.1" "ndk;28.2.13676358"
  ```

- A physical **arm64-v8a** Android device (minSdk 26) to run the app.

```bash
git clone --recurse-submodules https://github.com/LWWZH/EdgeMind.git
cd EdgeMind
./gradlew assembleDebug     # or open in Android Studio and Run
adb install app/build/outputs/apk/debug/app-debug.apk
```

On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`.
If you cloned without submodules: `git submodule update --init`.

The native build compiles the pinned llama.cpp submodule
(`third_party/llama.cpp`, currently b13849) plus the JNI wrapper in
`app/src/main/cpp/` into `libedgemind_llama.so`. To upgrade llama.cpp
deliberately: bump the submodule commit, rebuild, and re-test on a device —
the JNI layer targets the current `llama.h`/`common` APIs.

### Release signing (optional)

Unsigned release APKs are fine for sideloading tests. To sign, create
`keystore.properties` in the repo root (gitignored):

```properties
storeFile=/absolute/path/to/release.keystore
storePassword=...
keyAlias=...
keyPassword=...
```

then `./gradlew assembleRelease` produces a signed APK. For PKCS12
keystores (the JDK default), the key password must match the store password.

### Cutting a release

Releases are built by `.github/workflows/release.yml` when a `v*` tag is
pushed — there is no manual upload step. Tags are created manually by the
maintainer:

1. Bump `versionCode`/`versionName` in `app/build.gradle.kts` and commit.
2. Maintainer tags and pushes: `git tag v1.0.0 && git push origin v1.0.0`
   (tags containing `-`, e.g. `v1.0.0-rc1`, publish as prereleases).
3. The workflow runs tests + lint, builds the release APK, and creates a
   GitHub Release with `EdgeMind-<tag>-arm64-release.apk` and
   `SHA256SUMS.txt` attached.

To sign release-workflow APKs, configure these repository secrets
(**Settings → Secrets and variables → Actions**): `KEYSTORE_BASE64`
(base64-encoded `.keystore`), `KEYSTORE_PASSWORD`, `KEY_ALIAS`,
`KEY_PASSWORD`. Without them, release APKs are unsigned.

### Verification

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

## Architecture

Single `:app` module, layered packages under `com.lwwzh.edgemind`:

| Area | Contents |
|---|---|
| `core/inference` | `LlmEngine` interface and its JNI implementation (single-threaded dispatcher, `Flow<String>` token streaming) |
| `core/data` | DataStore settings; JSON-file chat/attachment persistence; attachment import |
| `core/models` | GGUF catalog, resumable downloader, sideload import |
| `ui/chat`, `ui/models`, `ui/settings` | Compose screens + ViewModels (Material 3) |
| `di` | Manual app-scope container (holds the loaded model across navigation) |

Design notes:

- Each message turn is stateless natively: the Kotlin side owns history,
  re-renders it with the model's own chat template (via llama.cpp `common`),
  prefills, and streams sampled tokens. This makes regenerate and session
  switching simple; prompt re-processing cost is acceptable at mobile chat
  lengths and history is trimmed to the context budget.
- Inference is CPU-only and portable (single-variant ggml build,
  `GGML_NATIVE=OFF`, OpenMP off) for maximum device compatibility.
- Future engines (audio.cpp for speech, stable-diffusion.cpp for images)
  must each ship as a **separate `.so` with ggml symbols hidden** — all of
  them vendor ggml, and two linked copies in one process collide.

## Limitations / roadmap

- Text models only: image attachments are displayed but not understood by
  the model (vision via llama.cpp mtmd + projector files is a planned
  follow-up); PDFs are stored/openable but not text-extracted.
- No x86_64 build — emulators are unsupported for now.
- CPU inference only; Vulkan/OpenCL acceleration and other ggml CPU
  dispatch variants are future experiments.
- Chat history is a JSON document (dependency-light v1); the data model
  maps onto Room tables if history grows large.

## Branding

Terminology: **Brand** = logo + name lockup (`branding/*_Brand_*.png`,
reversed = white on black, standard = black on white); **Logo** = the pure
mark only (`branding/*_Logo_*.png`).

- Launcher icons (`app/src/main/res/mipmap-*`) are generated from the pure
  Logo — the reversed mark on black, with a mark-shaped adaptive/monochrome
  foreground.
- In-app, the pure Logo appears in the chat empty state, and the full Brand
  lockup is shown in Settings → About (reversed on dark, standard on light).
- This README header always shows the Primary Brand (reversed).
- Downscaled in-app copies live in `res/drawable-nodpi/`
  (`logo_*.png`, `brand_*.png`).

## License

EdgeMind's own code is MIT-licensed (see [`LICENSE`](LICENSE), copyright
LWWZH). llama.cpp is also MIT-licensed (see
`third_party/llama.cpp/LICENSE`). Downloaded models keep their own licenses
(Llama 3.2 Community License, Apache-2.0 for Qwen2.5/SmolLM2).
