<div align="center">
  <img alt="EdgeMind" src="docs/readme/brand-light.png?v=2#gh-light-mode-only" width="360">
  <img alt="EdgeMind" src="docs/readme/brand-dark.png#gh-dark-mode-only" width="360">
</div>

<h1 align="center">EdgeMind</h1>

<p align="center">
  <strong>Your AI, entirely on your phone.</strong><br>
  Chat, transcribe, listen, and create images — offline, no account, no cloud.
</p>

<p align="center">
  <a href="https://github.com/LWWZH/EdgeMind/releases/latest"><img src="https://img.shields.io/github/v/release/LWWZH/EdgeMind?label=Latest%20release" alt="Latest release"></a>
  <a href="https://github.com/LWWZH/EdgeMind/actions/workflows/android.yml"><img src="https://github.com/LWWZH/EdgeMind/actions/workflows/android.yml/badge.svg" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow.svg" alt="License: MIT"></a>
  <a href="https://github.com/LWWZH/EdgeMind/releases/latest"><img src="https://img.shields.io/github/downloads/LWWZH/EdgeMind/total" alt="Total downloads"></a>
  <a href="https://lwwzh.github.io/EdgeMind/"><img src="https://img.shields.io/website?url=https%3A%2F%2Flwwzh.github.io%2FEdgeMind%2F&label=Website" alt="Website"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-brightgreen" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/Architecture-arm64--v8a-brightgreen" alt="arm64-v8a only">
</p>

<p align="center">
  <a href="https://github.com/LWWZH/EdgeMind/releases/latest"><strong>Download EdgeMind for Android</strong></a>
  · <a href="#which-model-should-i-pick">Pick a model</a>
  · <a href="#for-developers">Build from source</a>
  · <a href="https://github.com/LWWZH/EdgeMind/stargazers">⭐ Star on GitHub</a>
</p>

<p align="center">
  <strong>English</strong> | <a href="README.zh-CN.md">简体中文</a>
</p>

**EdgeMind is an AI workstation for Android that runs entirely on your
device.** Download a model once, then everything — chatting, reading files,
transcribing recordings, reading replies aloud, generating images — works in
airplane mode. Your chats, attachments, and models never leave your phone.

<p align="center">
  <img src="docs/readme/app-ui.svg" alt="EdgeMind's three studios on a phone, recreated from real device captures: Text Studio chat with no model loaded, Audio Studio speech with transcription and read-aloud cards, and Visual Studio image generation with prompts and size presets" width="1000">
</p>

<p align="center">
  <img src="docs/readme/studios.svg" alt="Three studios — Text, Audio, and Visual — running entirely on-device; download a model once, then work in airplane mode" width="900">
</p>

<p align="center">
  <a href="https://lwwzh.github.io/EdgeMind/"><img src="docs/readme/demo.gif" alt="Screen recording with airplane mode on (airplane icon top-right): Llama 3.2 1B loaded in Text Studio, a question is sent, and the reply streams in entirely on-device, finishing at 19.1 tokens per second" width="300"></a><br>
  <em>Airplane mode on (✈️ top-right) — Llama 3.2 1B answers live, entirely on-device. <a href="docs/assets/img/demo.mp4">MP4</a></em>
</p>

> [!IMPORTANT]
> **v0.2.0 today:** Text Studio chat (including multimodal input), Audio
> Studio speech, Visual Studio image generation, and the in-app language
> setting. Agent Work, Music, and Video are placeholders for now — see
> [Get started](#get-started) for exactly what you get.

| **100% on-device** | **No account, no server** | **Airplane-mode ready** | **English / 简体中文** |
|---|---|---|---|
| Chat, speech & images on your CPU | Chats & files never leave the phone | Only model downloads need the network | Light/dark themes, dynamic colour |

**Contents:** [Studios](#studios) · [Get started](#get-started) ·
[Models](#which-model-should-i-pick) · [Settings](#settings) ·
[Privacy](#privacy) · [FAQ](#faq) · [Comparison](#comparison) · [Limitations](#limitations) ·
[Developers](#for-developers) · [License](#license)

<a id="what-you-can-do"></a>

## Studios

Three studios in the bottom bar, each remembering its mode; Models and
Settings sit at the top of every studio. Only one heavy engine stays loaded
at a time, so memory stays sane on mid-range phones.

| **Text Studio** — chat & ask | **Audio Studio** — listen & be heard | **Visual Studio** — create pictures |
|---|---|---|
| Streaming Markdown replies with tok/s speed; stop, regenerate, copy, history | Transcribe a recording on-device; copy it or send it into chat | Text-to-image: prompt + negative prompt, size presets, steps/CFG/sampler/seed |
| Attach up to 5 files (25 MB each): text/code read into the prompt; photos, sampled video frames & audio go to multimodal models that support them | Type text, tap *Speak*, hear it read aloud | Live progress & cancel; save to chat as an image, or share as PNG |
| Speaker on any reply reads it aloud · *Transcribe* on audio gets a chat-ready transcript | Shares its engine with the in-chat shortcuts | CPU-bound: minutes per image, charger handy |
| **In v0.2.0** *(Agent Work coming soon)* | **In v0.2.0** *(Music coming soon)* | **In v0.2.0** *(Video coming soon)* |

<a id="get-edgemind"></a>
<a id="quick-start"></a>

## Get started

About five minutes, most of it downloading:

1. **Check your phone** — Android 8.0+ (API 26) on a 64-bit ARM
   (`arm64-v8a`) device. No emulator or x86_64 build. Budget ~0.5 GB+ for
   your first model (see [models](#which-model-should-i-pick)).
2. **Download & install** the APK from the
   [latest release](https://github.com/LWWZH/EdgeMind/releases/latest)
   (`EdgeMind-<version>-arm64-release.apk`, optionally verified against
   `SHA256SUMS.txt`). Allow installs from your browser/files app if asked.
3. **Open Models** (memory icon, top right) → **download a starter model**
   over Wi-Fi — unsure? **Qwen3.5 0.8B** (~0.5 GB, fastest try) or
   **Qwen3.5 2B** (~1.3 GB, everyday chat). Interrupted downloads resume;
   *Import* also accepts a model file you already have.
4. **Load it** — tap *Load* on its card. The model pill always shows what's
   loaded; your last model reloads automatically on reopen.
5. **Chat** — send, stop, regenerate, copy. Paperclip attaches files to
   your next message; history lives behind the top-left clock icon.

## Which model should I pick?

Open-weight models, compressed to ~¼ size (Q4_K_M, ~4-bit). Download size =
disk; loading also needs RAM for weights + conversation cache. Pick by free RAM:

| Your goal | Good starting point | Download | Needs roughly |
|---|---|---|---|
| Just try it / older phone | Qwen3.5 0.8B, MiniCPM5 1B | ~0.5–0.7 GB | Any modern phone |
| Everyday chat | Qwen3.5 2B, MiniCPM5 2B | ~1.3–1.6 GB | A few GB free RAM |
| Smarter replies | Qwen3.5 4B, SmolLM3 3B, Llama 3.2 3B | ~1.9–2.7 GB | ~6 GB free RAM |
| Best effort | Qwen3.5 9B, Gemma 4 12B, Llama 3.2 11B Vision | ~5.7–7.1 GB | 12 GB+ RAM flagships |

**Multimodal:** Qwen3.5, Gemma 4, and Llama 3.2 11B Vision can download a
vision projector (~0.2–1.9 GB, from the model card) to see photos/video
frames and — where the model supports it — hear audio. Without a projector,
or for media the model can't consume, they run text-only and media arrives
as a short textual note. **Bring your own:** import any `.gguf` from storage.

<details>
<summary><b>Full catalog</b> (in-app: search, filters, sorting, combined projector sizes)</summary>

- **Qwen3.5** (Unsloth) — 0.8B ~0.5 GB · 2B ~1.3 GB · 4B ~2.7 GB (~6 GB RAM) · 9B ~5.7 GB (flagship)
- **Gemma 4** (Unsloth) — E2B ~3.1 GB (efficient, vision weights included) · E4B ~5.0 GB (~8 GB RAM) · 12B ~7.1 GB (flagship)
- **MiniCPM5** (official OpenBMB) — 1B ~0.7 GB · 2B ~1.6 GB
- **SmolLM3** (Unsloth) — 3B ~1.9 GB (strong reasoning for its size, ~6 GB RAM)
- **Llama 3.2** (Unsloth; 11B community) — 1B ~0.8 GB · 3B ~2.0 GB (~6 GB RAM) · 11B Vision ~6.0 GB (text mode, flagship)
- **Speech** — Moonshine Streaming Small ~0.3 GB (English ASR) · Parakeet-TDT 0.6B v3 ~0.9 GB (25 EU languages) · PocketTTS Small 18M ~0.1 GB (English read-aloud, "alba")
- **Image** — Stable Diffusion v1.5 ~4.3 GB (512×512 on CPU, minutes per picture)

Quants from Unsloth where available, otherwise official/community conversions.
Models fail to load on tight RAM — close other apps, unload other studios'
engines, shrink context, or pick smaller (see [FAQ](#faq)).

</details>

<a id="settings-in-plain-language"></a>

## Settings

Gear icon, top of any studio. Defaults are sensible — tune when:

| Setting | What it does |
|---|---|
| System prompt | Standing instructions for every chat ("answer like a patient tutor…") |
| Temperature / top-P / top-K / repeat penalty | Creativity vs. predictability — leave defaults unless replies feel wild or bland |
| Reply length | Max tokens per reply (default 1024; ~1 token ≈ ¾ word) |
| Context size | How much conversation fits in mind (default 4096; larger = more RAM) |
| Threads | CPU cores per reply — more = faster, hotter, thirstier; *Auto* is a good default |
| Language & theme | System / English / 简体中文； system, light, or dark + dynamic colour |

Context-size and thread changes apply the next time you load a model.

## Privacy

Private by construction, not just policy:

- **On-device inference** — once downloaded, chat, transcription,
  read-aloud, and image generation run on your phone's CPU. No account,
  no companion server, nothing to sign in to.
- **Data stays put** — chats, attachments, settings, and models live in
  app storage on this device; nothing uploads while you chat.
- **Network is for downloads only** — model files come from their
  publishers (catalog points at Hugging Face); after that, fully offline.
- Only load model files from sources you trust — see [SECURITY.md](SECURITY.md).

<a id="faq-and-troubleshooting"></a>

## FAQ

<details>
<summary><b>Internet, speed, loading, files & more</b></summary>

**Does it need the internet?** Only to download the app and models.
Everything after that runs offline, airplane mode included.

**Replies are slow / phone gets hot?** Normal for on-device AI — your CPU
does all the work. Pick a smaller model (0.8B–2B ≫ faster than 9B–12B),
shorten long threads, and trade threads against heat/battery in Settings.
Image generation takes minutes per picture — keep the charger handy.

**A model won't load, or the app closes?** Loading reserves weights +
conversation cache, so large models can fail with little free RAM. Close
other apps, unload other studios' engines (only one heavy engine stays
resident; selections are remembered and reload on demand), reduce context
size, or switch smaller.

**Can it read PDFs, photos, or recordings?**

- *Text/code:* yes — extracted into the prompt (8k chars/file, 16k/message, then trimmed).
- *Photos/video:* yes, with a multimodal model **and** its projector. Video is sampled frames, not motion.
- *Audio:* projector models may hear it directly; otherwise transcribe it and any model can discuss the transcript.
- *PDFs:* stored and opened in external apps, **not** text-extracted — the chat says so rather than guessing.

**My download was interrupted?** Downloads resume — tap download again on
the same card. Use Wi-Fi for multi-GB models.

**Emulator or Intel/AMD phone?** No — `arm64-v8a` Android 8.0+ only;
needs a physical 64-bit ARM phone or tablet.

**Where do files live / how much space?** App storage on-device (models,
attachments, history). Each card shows its size first; speech ~0.1–0.9 GB,
image ~4.3 GB on top of chat. Deleting a model from its card frees it.

**Report a bug?** Open a
[bug report](https://github.com/LWWZH/EdgeMind/issues/new?template=bug_report.md)
with phone model, Android + EdgeMind versions, studio/model, and settings.
Security issues: [SECURITY.md](SECURITY.md), not a public issue.

</details>

<a id="comparison"></a>

## How is EdgeMind different?

Looking for a private, offline alternative to cloud AI chatbots on Android —
a local LLM / edge AI app you can run in airplane mode? The trade is where
the work happens:

| | **EdgeMind** | **Typical cloud AI services** | **Chat-only local apps** |
|---|---|---|---|
| Works in airplane mode | ✅ after model download | ❌ | Usually ✅ |
| Account needed | ❌ none | ✅ sign-in | Varies |
| Inference runs on | Your phone's CPU | Provider servers | Your phone |
| Speech + image generation | ✅ built in (Audio / Visual Studios) | Varies | Usually chat only |
| Open source | ✅ MIT | ❌ | Varies |

The cost, honestly: your phone's CPU does all the work, so replies are
slower than the cloud and image generation takes minutes — see
[Limitations](#limitations).

<a id="limitations-and-roadmap"></a>

## Limitations

Honest edges of the current version:

- **Multimodal needs model + projector** — text-only models (MiniCPM5,
  SmolLM3, Llama 3.2 1B/3B) or projector-less models get a text note about
  media instead. Audio depends on model support; transcription is the fallback.
- **Speech** — fixed 30-second chunks (no voice-activity detection),
  recordings capped at 10 minutes, no mic dictation yet.
- **Images** — text-to-image only (one SD v1.5 checkpoint): no img2img,
  inpainting, ControlNet, or LoRA; minutes per picture on CPU.
- **Coming soon** — Agent Work, Music, and Video are placeholders; no engine loads.
- **No x86_64 build, CPU only** — emulators unsupported; GPU (Vulkan/OpenCL)
  acceleration is a future experiment, so speed varies a lot by phone.
- Chat history is one JSON document (lightweight for v1); the model maps
  onto a database if histories grow large.

## For developers

Maintainers and agents: also read [AGENTS.md](AGENTS.md) — pinned toolchain,
JNI naming, inset ownership, and other non-obvious constraints.

<details>
<summary><b>Building</b></summary>

Requirements: Android Studio (NDK/CMake), or JDK 25 + the Gradle wrapper
(daemon JVM pinned in `gradle/gradle-daemon-jvm.properties`); an
**arm64-v8a** device (minSdk 26) to run it; and the pinned SDK components:

```bash
sdkmanager "platforms;android-37.0" "build-tools;38.0.0-rc2" \
           "cmake;3.22.1" "ndk;28.2.13676358"

git clone --recurse-submodules https://github.com/LWWZH/EdgeMind.git
cd EdgeMind
./gradlew assembleDebug     # Windows PowerShell: .\gradlew.bat
adb install app/build/outputs/apk/debug/app-debug.apk
# cloned without submodules? git submodule update --init
```

Native engines build from pinned submodules in `third_party/`: llama.cpp
(b13849) + JNI → `libedgemind_llama.so`; audio.cpp (`4b3ff2cc39a4`, isolated
CMake sub-build: Moonshine/Parakeet ASR, PocketTTS TTS) →
`libedgemind_audio.so`; stable-diffusion.cpp (isolated sub-build) →
`libedgemind_sd.so`. First build takes several extra minutes. To upgrade an
engine, bump its submodule deliberately, rebuild, and re-test on device —
the JNI layers target the current APIs (llama.h/`common`, audiocpp.h ABI
0.8.x, stable-diffusion.cpp).

**Signing (optional):** unsigned release APKs sideload fine. To sign,
create gitignored `keystore.properties` at the repo root
(`storeFile`/`storePassword`/`keyAlias`/`keyPassword`; for PKCS12 stores
the key password must match the store password), then `./gradlew assembleRelease`.

**Releases:** pushing a `v*` tag runs `.github/workflows/release.yml`
(tests → lint → release APK → GitHub Release with `SHA256SUMS.txt`); `-`
tags are prereleases. Bump `versionCode`/`versionName` in
`app/build.gradle.kts`, add the matching `## [x.y.z]` section to
`CHANGELOG.md` (it becomes the release notes; the workflow fails without
it), and the maintainer tags manually — agents never tag. Sign workflow
APKs via repo secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`,
`KEY_PASSWORD`.

**Verify:**

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

</details>

<details>
<summary><b>Under the hood</b></summary>

Single `:app` module (`com.lwwzh.edgemind`):

| Area | Contents |
|---|---|
| `core/inference` | `LlmEngine`/`AudioEngine`/`SdEngine` + JNI impls (single-threaded dispatchers; token streaming, PCM buffers, RGB frames) |
| `core/data` | DataStore settings; JSON chat/attachment persistence; attachment import |
| `core/models` | GGUF catalog, resumable downloader, sideload import |
| `ui/chat`, `ui/create`, `ui/models`, `ui/settings`, `ui/audio` | Compose + Material 3 screens/ViewModels; `ui/EdgeMindNav` hosts the three studios |
| `di` | Manual app-scope container (model survives navigation) |

- **Stateless turns:** Kotlin owns history, re-renders it with the model's
  chat template (llama.cpp `common`), prefills, streams tokens — simple
  regenerate/session-switching, trimmed to the context budget.
- **Portable CPU build:** single-variant ggml (`GGML_NATIVE=OFF`, OpenMP off).
- **Separate `.so` per engine, ggml symbols hidden** — all vendor ggml and
  linked copies collide in one process (version scripts / `--exclude-libs,ALL`
  per engine; stable-diffusion.cpp sub-build targets android-28 upstream, the
  wrapper links at API 26 with ENOSYS `posix_spawn` shims).
- **One heavy engine resident** at a time; loading one unloads the others,
  selections persist and reload on demand.

</details>

## Contributing

Bugs and ideas welcome — see [CONTRIBUTING.md](CONTRIBUTING.md) and the
[issue templates](https://github.com/LWWZH/EdgeMind/issues/new/choose).
Please don't edit the pinned submodules under `third_party/` directly.

<a id="license-and-credits"></a>

## License

EdgeMind's code is MIT-licensed ([`LICENSE`](LICENSE), LWWZH). Bundled
engines keep their own licenses: llama.cpp (MIT), audio.cpp (Apache-2.0),
stable-diffusion.cpp (MIT). Downloaded models keep their publishers'
licenses (e.g. Llama Community License, Apache-2.0) — check each model's
card or Hugging Face page before redistributing.

<details>
<summary><b>Brand assets (maintainers)</b></summary>

**Brand** = logo + name lockup (`branding/*_Brand_*.png`); **Logo** = pure
mark (`branding/*_Logo_*.png`). Launcher icons (`res/mipmap-*`) derive from
the Logo; in-app, the Logo is the chat empty state and the Brand lockup is
Settings → About (reversed on dark, standard on light). This README's
header uses tight crops in `docs/readme/` — Primary (Reversed) on GitHub
dark, Secondary (Standard) on light — following the rule in `AGENTS.md`:
Primary first for single-asset surfaces, Primary+Secondary pairs where a
surface has light/dark variants (`brand-dark.png` showing on GitHub dark,
`brand-light.png` on light, via
the `#gh-dark-mode-only` / `#gh-light-mode-only` fragments — off GitHub,
both stack; that's the accepted tradeoff) — regenerate them from
`branding/` if the sources change.

</details>
