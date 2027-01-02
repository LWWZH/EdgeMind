<div align="center">
  <img alt="EdgeMind" src="branding/EdgeMind_Primary_Brand_Reversed.png" width="380">
</div>

<h1 align="center">EdgeMind</h1>

<p align="center">
  <strong>Your AI, entirely on your phone.</strong><br>
  Chat, transcribe, listen, and create images — offline, with no account and no cloud.
</p>

<p align="center">
  <a href="https://github.com/LWWZH/EdgeMind/releases/latest"><img src="https://img.shields.io/github/v/release/LWWZH/EdgeMind?label=Latest%20release" alt="Latest release"></a>
  <a href="https://github.com/LWWZH/EdgeMind/actions/workflows/android.yml"><img src="https://github.com/LWWZH/EdgeMind/actions/workflows/android.yml/badge.svg" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow.svg" alt="License: MIT"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-brightgreen" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/Architecture-arm64--v8a-brightgreen" alt="arm64-v8a only">
</p>

EdgeMind is an AI workstation for Android that runs entirely on your device.
Download a model once, then everything else — chatting, reading files,
transcribing recordings, reading replies aloud, and generating images —
works in airplane mode. No sign-up, no server, and your chats, attachments,
and models never leave your phone.

> [!IMPORTANT]
> **Latest release: v0.1.0** (on-device LLM chat, including multimodal
> input). The current development version adds two more studios — Audio
> (speech-to-text and read-aloud) and Visual (text-to-image) — plus an
> in-app language setting. Those arrive with the next release, so
> [Get EdgeMind](#get-edgemind) spells out exactly what you get today.

**Contents:** [What you can do](#what-you-can-do) ·
[Get EdgeMind](#get-edgemind) · [Quick start](#quick-start) ·
[Which model should I pick?](#which-model-should-i-pick) ·
[Settings](#settings-in-plain-language) · [Privacy](#privacy) ·
[FAQ](#faq-and-troubleshooting) · [Limitations](#limitations-and-roadmap) ·
[For developers](#for-developers) · [License](#license-and-credits)

## What you can do

EdgeMind is organised as three studios, switched from the bottom bar. Each
studio picks its mode from the dropdown at the top, and each one remembers
the mode you left it in. Models and Settings are one tap away from the top
of every studio.

- **Text Studio — chat and ask** (Chat mode; *Agent Work* is coming soon)
  - Chat with a local language model. Replies stream in token by token,
    render as formatted Markdown (headings, lists, tables, code blocks),
    and show a measured speed (tok/s) when they finish.
  - Stop a reply, regenerate it, copy any reply one tap, and reopen past
    conversations from history. Scroll up freely while a reply is
    generating — the view only follows along while you are at the bottom.
  - Attach up to 5 files (25 MB each) to a message. Text and code files are
    read into the conversation so you can ask about them (long files are
    trimmed to fit the model's context). Photos, sampled video frames, and
    audio can go straight to a multimodal model with its vision projector
    downloaded. Other files, including PDFs, open in their usual apps.
  - Tap the speaker on any reply to hear it read aloud (Audio Studio
    engine). Tap *Transcribe* on an audio attachment to get a verbatim
    transcript in the chat — then even a text-only model can answer
    questions about your recording.
- **Audio Studio — listen and be heard** (Speech mode; *Music* coming soon)
  - Transcribe a picked audio file on-device, then copy the transcript or
    send it into your chat.
  - Type text and tap *Speak* to hear it read aloud.
- **Visual Studio — create pictures** (Image mode; *Video* coming soon)
  - Describe a picture and generate it on-device: prompt and negative
    prompt, size presets, and steps/CFG/sampler/seed controls, with live
    progress and cancel.
  - Save the result into the chat as an image message, or share it as a PNG.
    Generation is CPU-bound and takes minutes per image — see
    [FAQ](#faq-and-troubleshooting) before judging it.
- **Made for your phone, in your language** — interface in English and
  简体中文 (follow your system language, or override it in Settings), with
  light/dark themes and dynamic colour.

Only one heavy engine — chat, speech, or images — stays loaded at a time,
to keep memory use sane on mid-range phones. Switching studios never
disturbs work already running, and your last model in each studio reloads
on demand when you return.

## Get EdgeMind

EdgeMind is not on the Play Store yet; you install it directly from the
official GitHub release. That takes a couple of minutes:

1. **Check your phone.** You need Android 8.0 (API 26) or newer on a
   64-bit ARM (`arm64-v8a`) device — nearly every modern phone qualifies,
   but there is no emulator or Intel/AMD (x86_64) build. Budget free
   space for the app plus a model (from ~0.5 GB for your first chat model;
   see [Which model should I pick?](#which-model-should-i-pick)).
2. **Download the APK** from the
   [latest release](https://github.com/LWWZH/EdgeMind/releases/latest)
   (`EdgeMind-<version>-arm64-release.apk`). `SHA256SUMS.txt` next to it
   lets you verify the download if you like.
3. **Install it.** Tap the downloaded APK and allow installs from your
   browser or files app if Android asks. (Developers can use
   `adb install` instead — see [For developers](#for-developers).)
4. **Open EdgeMind and download a model** over Wi-Fi — this is the only
   step that needs the internet. Then load it and chat.

> [!NOTE]
> v0.1.0, the release available today, includes Text Studio chat with
> attachments and multimodal input. Audio Studio, Visual Studio, and the
> language setting land in the next release.

## Quick start

Your first chat takes about five minutes, most of it downloading:

1. **Open Models** — tap the memory icon at the top right (present in
   every studio).
2. **Download a starter model** — unsure? Start with **Qwen3.5 0.8B**
   (~0.5 GB, the fastest way to try EdgeMind) or **Qwen3.5 2B** (~1.3 GB)
   for everyday chat. Interrupted downloads resume where they left off.
   You can also tap *Import* in the Models top bar to use a model file
   you already have.
3. **Load it** — tap *Load* on the model card. The model pill at the top
   of the chat always shows what is loaded; tapping it jumps back to
   Models. EdgeMind reloads your last model automatically when you
   reopen the app.
4. **Say hello** — type a message and send it. Use the stop button to cut
   a reply short, *Regenerate* to redo the last one, and the copy button
   on any reply to grab its text. Past chats stay in history (history
   icon, top-left).
5. **Try an attachment** — the paperclip in the input bar adds up to 5
   files to your next message: ask about a text or code file, or (with a
   multimodal model and its projector) show the model a photo.

From there, explore Audio Studio → Speech to transcribe a recording or
hear text read aloud, and Visual Studio → Image to generate a picture.
Tune how the assistant behaves in Settings — next section.

Speed is shown after each reply (tok/s) and depends on your phone's chip,
the model size, and your thread setting. Smaller models answer fastest,
and everything keeps working in airplane mode once a model is downloaded.

## Which model should I pick?

EdgeMind runs open-weight models compressed to about a quarter of their
original size (Q4_K_M, roughly 4-bit weights), so they fit and run on a
phone while keeping most of the quality. The download size is what sits
on disk; loading a model also needs free RAM for its weights plus a
working cache for the conversation. Pick by the RAM your phone can spare:

| Your goal | Good starting point | Download | Needs roughly |
|---|---|---|---|
| Just try it / older phone | Qwen3.5 0.8B or MiniCPM5 1B | ~0.5–0.7 GB | any modern phone |
| Everyday chat | Qwen3.5 2B or MiniCPM5 2B | ~1.3–1.6 GB | a few GB free RAM |
| Smarter replies | Qwen3.5 4B, SmolLM3 3B, Llama 3.2 3B | ~1.9–2.7 GB | ~6 GB free RAM |
| Best effort | Qwen3.5 9B, Gemma 4 12B, Llama 3.2 11B Vision | ~5.7–7.1 GB | 12 GB+ RAM flagships |

The full in-app catalog, grouped by family (quants from Unsloth where
available, otherwise official or community conversions). In the app, the
Models screen splits the catalog by kind (**Text / Speech / Image**) and by
**On device** vs. **Discover**, with search, family/status/capability/size
filters and sorting, so the catalog stays browsable as it grows. Each card
shows size and capabilities up front with details one tap away; multimodal
models also show their optional vision projector with the combined size
before you download anything, and in-progress downloads stay pinned at the
top of the screen:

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

**Seeing and hearing (multimodal).** Qwen3.5, Gemma 4, and Llama 3.2 11B
Vision can also download a vision projector (~0.2–1.9 GB, from the model's
card in the app). With it loaded, the model can look at attached images
and sampled video frames, and hear audio where the model supports it.
Without it they simply run as text-only models, and other attachments
arrive with a short textual note instead.

**Speech models** (Audio Studio)

| Model | Download | What it does |
|---|---|---|
| Moonshine Streaming Small | ~0.3 GB | English transcription — small and fast |
| Parakeet-TDT 0.6B v3 | ~0.9 GB | Transcription in 25 European languages |
| PocketTTS Small 18M | ~0.1 GB | English read-aloud voice ("alba") |

**Image model** (Visual Studio)

| Model | Download | Notes |
|---|---|---|
| Stable Diffusion v1.5 | ~4.3 GB | Text-to-image at 512×512 on CPU; minutes per picture, keep the charger handy |

**Bring your own.** You can import any `.gguf` model from device storage
instead of downloading. If a model fails to load, free up RAM (close other
apps, unload the other studios' engines) or pick a smaller one — see
[FAQ](#faq-and-troubleshooting).

## Settings, in plain language

Open Settings from the gear icon at the top of any studio. The defaults
are sensible; change these when you want a different feel:

- **System prompt** — the assistant's standing instructions, applied to
  every chat (for example, "answer like a patient tutor, in short
  paragraphs").
- **Creativity controls** — temperature, top-P, top-K, and repeat penalty.
  Lower temperature means steadier, more predictable answers; higher
  means more varied ones. Leave the defaults unless replies feel too
  wild or too bland.
- **Reply length** — the maximum tokens per reply (default 1024; a token
  is roughly three quarters of a word).
- **Context size** — how much conversation the model can hold in mind at
  once (default 4096). Larger remembers more, but uses more RAM.
- **Threads** — how many CPU cores do the work. More threads usually
  means faster replies *and* more heat and battery drain; *Auto* is a
  good default.
- **Language and theme** — follow your system language or choose English /
  简体中文 for EdgeMind alone; pick system, light, or dark theme, with
  optional dynamic colour.

Context-size and thread changes take effect the next time you load a
model — reload it from Models after changing them.

## Privacy

EdgeMind is private by construction, not just by policy:

- **On-device inference.** Once a model is downloaded, chat, transcription,
  read-aloud, and image generation all run on your phone's CPU. There is
  no account, no companion server, and nothing to sign in to.
- **Your data stays on your phone.** Chats, attachments, settings, and
  downloaded models live in the app's storage on this device. Nothing is
  uploaded while you chat.
- **The network is only for downloads.** Model files come from their
  publishers (the in-app catalog points at Hugging Face). After that,
  EdgeMind works fully offline — airplane mode included.
- **One caution:** only load model files from sources you trust. See
  [SECURITY.md](SECURITY.md).

## FAQ and troubleshooting

### Does EdgeMind need the internet?

Only to download models (and the app itself). Everything after that —
chatting, transcribing, reading aloud, generating images — runs offline.

### Replies are slow, or my phone gets hot

That is normal for on-device AI: your phone's CPU is doing all the work.
To speed things up, pick a smaller model (0.8B–2B models are dramatically
faster than 9B–12B ones), shorten very long threads (history is trimmed
to the context size), and know that the thread setting trades speed for
heat and battery. Image generation is the heaviest task — minutes per
picture on CPU — so keep the charger handy for that one.

### A model will not load, or the app closes

Loading reserves the model's weights plus memory for the conversation
cache, so a large model can fail on a phone with little free RAM. Close
other apps, unload the other studios' engines, reduce the context size,
or switch to a smaller model. If you load a speech or image model, the
chat model unloads automatically (only one heavy engine stays resident at
a time) — your selection is remembered and reloads on demand.

### Can it read PDFs, photos, or recordings?

- **Text and code files:** yes — extracted into the prompt (up to 8k
  characters per file, 16k total per message, so long files are trimmed).
- **Photos and video:** yes, with a multimodal model *and* its downloaded
  projector. Video is sampled as a limited set of frames, not continuous
  motion. Text-only models receive a short note instead.
- **Audio:** multimodal models with a projector may hear it directly; any
  recording can instead be transcribed verbatim with a speech model, and
  the transcript becomes part of the chat for any model to discuss.
- **PDFs:** stored and openable in external apps, but not text-extracted —
  the chat will tell you it cannot read them rather than guessing.

### My download was interrupted

Downloads resume where they left off — just tap download again on the
same model card. Wi-Fi is recommended for the multi-gigabyte models.

### Can I use it on an emulator or an Intel-powered phone?

No. EdgeMind ships for `arm64-v8a` Android devices only (Android 8.0+),
so it needs a physical phone or tablet with a 64-bit ARM chip.

### Where do my files live, and how much space do they take?

Models live in the app's storage on your device (plus attachments and
chat history). Each catalog card shows its download size before you
commit; speech models are ~0.1–0.9 GB and the image model ~4.3 GB on top
of your chat model. Deleting a downloaded model from its card frees its
space.

### Something is broken — how do I report it?

Open a
[bug report](https://github.com/LWWZH/EdgeMind/issues/new?template=bug_report.md)
and include your phone model, Android version, EdgeMind version, the
studio and model you were using, and your settings. For security issues,
see [SECURITY.md](SECURITY.md) instead of opening a public issue.

## Limitations and roadmap

Honest edges of the current version:

- **Multimodal needs the right model *and* projector.** Text-only models
  (MiniCPM5, SmolLM3, Llama 3.2 1B/3B) and models without a projector get
  a textual note about media instead of seeing or hearing it. Audio input
  depends on model support; use transcription when in doubt.
- **Speech** uses fixed 30-second chunking rather than voice-activity
  detection, recordings are capped at 10 minutes by the audio decoder,
  and microphone dictation is not included yet.
- **Images** are text-to-image only (one SD v1.5-class checkpoint): no
  img2img, inpainting, ControlNet, or LoRA, and CPU generation takes
  minutes per image.
- **Coming soon:** Agent Work (Text Studio), Music (Audio Studio), and
  Video (Visual Studio) are placeholders today — they load no engine yet.
- **No x86_64 build** — emulators are unsupported for now.
- **CPU only.** GPU acceleration (Vulkan/OpenCL) and other CPU dispatch
  variants are future experiments, so speed varies a lot by phone.
- Chat history is stored as a single JSON document (lightweight for v1);
  the data model maps onto a database if histories grow large.

## For developers

Building from source, signing, releasing, and how EdgeMind works
internally live here so the guide above stays friendly. Maintainers and
agents should also read [AGENTS.md](AGENTS.md), which records the
non-obvious constraints (pinned toolchain, JNI naming, inset ownership).

<details>
<summary><b>Building the app</b></summary>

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
the first build therefore takes several minutes longer. It likewise builds
stable-diffusion.cpp as an isolated sub-build linked into
`libedgemind_sd.so`. To upgrade any engine deliberately: bump the submodule
commit, rebuild, and re-test on a device — the JNI layers target the current
`llama.h`/`common`, `audiocpp.h` (ABI 0.8.x), and stable-diffusion.cpp APIs.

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

</details>

<details>
<summary><b>Under the hood</b></summary>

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

</details>

## Contributing

Bug reports and feature ideas are welcome — see
[CONTRIBUTING.md](CONTRIBUTING.md) for setup and ground rules, and start
from the
[issue templates](https://github.com/LWWZH/EdgeMind/issues/new/choose).
Please do not edit the pinned submodules under `third_party/` directly.

## License and credits

EdgeMind's own code is MIT-licensed (see [`LICENSE`](LICENSE), copyright
LWWZH). The bundled engines keep their own licenses: llama.cpp (MIT, see
`third_party/llama.cpp/LICENSE`), audio.cpp (Apache-2.0), and
stable-diffusion.cpp (MIT). Downloaded models keep the licenses of their
respective publishers (for example the Llama Community License or
Apache-2.0) — check each model's card in the app or its Hugging Face page
before redistributing it.

<details>
<summary><b>Brand assets (maintainers)</b></summary>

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

</details>
