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
  a git submodule), plus on-device speech (transcription and read-aloud) powered
  by <a href="https://github.com/0xShug0/audio.cpp">audio.cpp</a> and on-device image
  generation powered by <a href="https://github.com/leejet/stable-diffusion.cpp">stable-diffusion.cpp</a>,
  each as its own separate native library.
  Built with Jetpack Compose and Material Design 3.
</p>

> [!NOTE]
> **Status:** v0.1.0 — on-device LLM chat (text + multimodal input) with
> GGUF models. Runs on real arm64 devices; there is no x86_64/emulator build.

**Contents:** [Features](#features) · [Models](#models) ·
[Using EdgeMind](#using-edgemind) · [Building](#building) ·
[Under the hood](#under-the-hood) · [Limitations / roadmap](#limitations--roadmap) ·
[Branding](#branding) · [License](#license)

## Features

- **Three studios** — the bottom bar switches between **Text Studio**
  (文枢台), **Audio Studio** (声创台) and **Visual Studio** (视界台); each
  studio picks its mode from the dropdown at the top (Chat/Agent Work,
  Speech/Music, Image/Video). Agent Work, Music and Video are marked
  "Coming soon" placeholders for now. Models and Settings open from the
  icons at the top of every studio, and each studio's model buttons jump
  to the matching Models section.
- **Chat** — streaming token generation, stop/regenerate, copy replies,
  conversation history, measured tok/s per reply. Stick-to-bottom scrolling
  that releases while you scroll up during generation.
- **Markdown rendering** — assistant replies render GitHub-flavored Markdown
  (headings, lists, tables, fenced/inline code, links). Streaming replies use
  an incremental append-only parser so text renders as it arrives.
- **Attachments** — attach up to 5 files (25 MB each) per message:
  - text-like files (`.txt`, `.md`, `.json`, code, …) are extracted and
    injected into the prompt (8k chars/file, 16k total per prompt);
  - images, video, and audio are understood directly by multimodal
    models when their vision projector is downloaded (see Models);
  - audio can also be **transcribed verbatim** with the audio.cpp speech
    engine (tap Transcribe on an audio attachment), and that transcript
    joins the chat so any text model can answer questions about it;
  - other files (incl. PDF) appear as chips that open in external apps.
- **Read aloud / transcribe** — the speaker button on any assistant reply
  speaks it with the on-device PocketTTS voice (audio.cpp); tap again to
  stop. The standalone **Audio Studio → Speech** mode transcribes a picked
  audio file (copy the transcript or send it into the Text Studio chat) and
  reads typed text aloud.
- **Create images** — Visual Studio's Image mode generates pictures on-device with
  stable-diffusion.cpp (SD v1.5 in v1): prompt + negative prompt, size presets,
  steps/CFG/sampler/seed controls, live progress and cancel. Results can be
  saved into the chat as an assistant image message or shared as a PNG.
  Generation is CPU-bound and takes minutes per image.
- **Models** — download curated GGUF models from five families (Qwen3.5,
  Gemma 4, MiniCPM5, SmolLM3, Llama 3.2 — 0.8B to 12B, all Q4_K_M) with
  resumable downloads, or import your own `.gguf` from device storage.
  Models live in app storage; the last active model reloads automatically.
- **Settings** — system prompt, temperature/top-P/top-K/repeat penalty,
  max tokens, context size (default 4096), inference threads, theme
  (system/light/dark + dynamic color).
- **Fully on-device** — after downloading a model, chatting needs no
  network, account, or server: inference runs on your phone's CPU, and
  chats, attachments, and models never leave the device.
- **Resumable model downloads** — interrupted downloads continue where
  they left off; the last used model reloads automatically when you
  reopen the app.

## Models

EdgeMind runs open-weight GGUF models quantized to Q4_K_M (roughly
4-bit weights — about a quarter of the original size, with most of the
quality retained). The in-app catalog is grouped by family; quants are
from Unsloth where available, otherwise official or community
conversions:

**Qwen3.5** (Unsloth)

| Model | Download | Notes |
|---|---|---|
| 0.8B | ~0.5 GB | Fastest; any modern phone |
| 2B | ~1.3 GB | Good everyday balance |
| 4B | ~2.7 GB | Smarter; ~6 GB free RAM |
| 9B | ~5.7 GB | Flagship only (12 GB+ RAM) |

**Gemma 4** (Unsloth)

| Model | Download | Notes |
|---|---|---|
| E2B | ~3.1 GB | Efficient (~2.3B effective); file includes vision weights |
| E4B | ~5.0 GB | ~8 GB free RAM |
| 12B | ~7.1 GB | 12 GB+ RAM flagships only |

**MiniCPM5** (official OpenBMB)

| Model | Download | Notes |
|---|---|---|
| 1B | ~0.7 GB | Fastest MiniCPM; low-RAM phones |
| 2B | ~1.6 GB | Strong small-model chat |

**SmolLM3** (Unsloth)

| Model | Download | Notes |
|---|---|---|
| 3B | ~1.9 GB | Good reasoning for its size; ~6 GB free RAM |

**Llama 3.2** (Unsloth; 11B is a community conversion)

| Model | Download | Notes |
|---|---|---|
| 1B Instruct | ~0.8 GB | Quick try-out |
| 3B Instruct | ~2.0 GB | ~6 GB free RAM |
| 11B Vision Instruct | ~6.0 GB | Vision model run in text mode; 12 GB+ RAM |

Multimodal models (Qwen3.5, Gemma 4, Llama 3.2 11B) can additionally
download a **vision projector** (~0.2–1.9 GB, from the model's card in
the app). With the projector loaded, the model can see attached images
and sampled video frames, and hear audio where the model supports it.
Without the projector they simply run as text-only models.

You can also import any `.gguf` model from your device storage instead
of downloading. Loading a model reserves its weights plus a KV cache
for the conversation context in RAM, which is why larger models need
more free memory — if a model fails to load, unload it, close other
apps, or pick a smaller one.

## Using EdgeMind

1. **Get a model** — tap the memory icon at the top right (available in
   every studio) to open **Models**, and download one from the catalog
   (Wi-Fi recommended for the larger ones), or tap
   *Import .gguf from device* to use a file you already have.
2. **Load it** — tap *Load* on the model. The model pill at the top of
   the chat always shows what is loaded; tapping it jumps back to Models.
3. **Chat** — type your message and send. Replies stream in token by
   token and render as formatted Markdown (headings, lists, tables,
   code blocks). Scroll up freely while a reply is generating — the view
   only follows along while you're at the bottom. Use the stop button
   to cut a reply short, *Regenerate* to redo the last one, and the
   copy button on any reply to grab its text. Past chats stay in
   history (history icon, top-left).
4. **Attach files** — the paperclip in the input bar attaches up to
   5 files (25 MB each) to your next message: text and code files are
   read into the conversation so you can ask about them; images,
   sampled video frames, and audio are understood by multimodal models
   with their projector downloaded; other files (including PDFs) open
   in their usual apps.
5. **Speech & images** — in **Audio Studio → Speech**, pick an audio file
   to transcribe it, or type text and tap *Speak* to hear it read aloud;
   a transcript can be copied or sent into the active chat. In
   **Visual Studio → Image**, describe a picture and tap *Generate*, then
   save the result into the chat or share it as a PNG.
6. **Tune it** — in **Settings** (gear icon, top right of every studio),
   set a system prompt (the assistant's
   standing instructions), adjust creativity (temperature/top-P/top-K),
   reply length, context size (longer memory vs. more RAM), and CPU
   threads (more threads = faster replies, more battery/heat). Context
   and thread changes apply the next time you load a model.

Speed is shown after each reply (tok/s) and depends on your phone's
chip, the model size, and the thread setting — smaller models on more
threads respond fastest. Everything keeps working in airplane mode
once a model is downloaded.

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
`app/src/main/cpp/` into `libedgemind_llama.so`. It also builds the pinned
audio.cpp submodule (`third_party/audio.cpp`, currently `4b3ff2cc39a4`) as an
isolated CMake sub-build — a custom composite of the shipped ASR/TTS families
— into `libaudiocpp.so`, linked by the `libedgemind_audio.so` JNI wrapper;
the first build therefore takes several minutes longer. To upgrade either
engine deliberately: bump the submodule commit, rebuild, and re-test on a
device — the JNI layers target the current `llama.h`/`common` and
`audiocpp.h` (ABI 0.8.x) APIs.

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

1. Bump `versionCode`/`versionName` in `app/build.gradle.kts`, add a
   matching `## [x.y.z]` section to `CHANGELOG.md` (it becomes the GitHub
   Release notes; the workflow fails if it is missing), and commit.
2. Maintainer tags and pushes: `git tag v0.1.0 && git push origin v0.1.0`
   (tags containing `-`, e.g. `v0.1.0-rc1`, publish as prereleases).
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

## Under the hood

Single `:app` module, layered packages under `com.lwwzh.edgemind`:

| Area | Contents |
|---|---|
| `core/inference` | `LlmEngine` / `AudioEngine` / `SdEngine` interfaces and their JNI implementations (single-threaded dispatchers; token streaming for chat, PCM buffers for speech, RGB frames for images) |
| `core/data` | DataStore settings; JSON-file chat/attachment persistence; attachment import |
| `core/models` | GGUF catalog, resumable downloader, sideload import |
| `ui/chat`, `ui/create`, `ui/models`, `ui/settings`, `ui/audio` | Compose screens + ViewModels (Material 3); `ui/EdgeMindNav` hosts the three studios (Text/Audio/Visual) with per-studio mode dropdowns and Models/Settings overlays |
| `di` | Manual app-scope container (holds the loaded model across navigation) |

Design notes:

- Each message turn is stateless natively: the Kotlin side owns history,
  re-renders it with the model's own chat template (via llama.cpp `common`),
  prefills, and streams sampled tokens. This makes regenerate and session
  switching simple; prompt re-processing cost is acceptable at mobile chat
  lengths and history is trimmed to the context budget.
- Inference is CPU-only and portable (single-variant ggml build,
  `GGML_NATIVE=OFF`, OpenMP off) for maximum device compatibility.
- Each engine ships as a **separate `.so` with ggml symbols hidden** — all of
  them vendor ggml, and two linked copies in one process collide. audio.cpp is
  built as an isolated CMake sub-build (its targets would clash with
  llama.cpp's); upstream's version script restricts `libaudiocpp.so` to
  `audiocpp_*` exports and the JNI wrapper (`jni_audio.map`) to its own
  symbols. A custom composite compiles only the shipped families
  (Moonshine ASR, Parakeet-TDT ASR, PocketTTS TTS). stable-diffusion.cpp
  follows the same pattern: an isolated static sub-build linked into
  `libedgemind_sd.so` with `jni_sd.map` + `--exclude-libs,ALL` (its sub-build
  targets android-28 because upstream uses `posix_spawn` unconditionally;
  the wrapper links at minSdk API 26 with local ENOSYS `posix_spawn` shims,
  so only upstream's unused-by-txt2img ffmpeg subprocess path is disabled).
- Only one heavy engine (LLM, speech or images) stays resident at a time:
  loading one unloads the others (their persisted selections are kept, so
  they reload on demand) to bound peak memory on mid-range phones.

## Limitations / roadmap

- Multimodal input needs both a supporting model *and* its downloaded
  projector; text-only models (MiniCPM5, SmolLM3, Llama 3.2 1B/3B) and
  models without the projector receive a textual note instead. Video is
  sampled as a limited number of frames rather than continuous motion,
  and audio input depends on model support — though any attached recording
  can be transcribed verbatim with a speech model (see Models). PDFs are
  stored/openable but not text-extracted.
- Speech transcription uses fixed 30-second chunking rather than VAD; very
  long recordings are capped at 10 minutes by the audio decoder. Microphone
  dictation is not included yet.
- Image generation (Visual Studio → Image) is text-to-image only, with one SD v1.5-class
  checkpoint in the catalog; no img2img/inpainting/ControlNet/LoRA, and CPU
  generation takes minutes per image.
- Agent Work (Text Studio), Music (Audio Studio) and Video (Visual Studio)
  are placeholders only — they show a "Coming soon" state and load no engine
  until their engines land.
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
