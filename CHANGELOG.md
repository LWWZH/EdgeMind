# Changelog

All notable changes to EdgeMind are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- **In-app language override** — Settings gains a Language section
  (System / English / 简体中文） on top of #3's system-locale bilingual UI.
  The choice uses AndroidX per-app locales (API 26+, persisted by the
  platform and synced with Android Settings on API 33+) and applies
  immediately; System follows the device language.
- **Three-studio navigation** — the four flat tabs become Text Studio
  (文枢台), Audio Studio (声创台) and Visual Studio (视界台), each with a
  mode dropdown at the top (Chat/Agent Work, Speech/Music, Image/Video;
  Agent Work, Music and Video are "Coming soon" placeholders). Models and
  Settings open from the header of every studio, model buttons jump to the
  matching Models section, and each studio remembers its selected mode.
  Audio Studio gains a standalone **Speech** mode (file transcription with
  copy/send-to-chat, typed read-aloud) sharing its engine logic with the
  in-Chat Transcribe/read-aloud shortcuts. Switching studios never loads
  or unloads an engine by itself, and in-flight chat/image/speech work
  continues in the background.
- **On-device image generation (stable-diffusion.cpp)** — a third native
  engine (`libedgemind_sd`, pinned upstream submodule, ggml symbols hidden)
  behind **Visual Studio → Image**: text-to-image with prompt/negative prompt,
  size presets, bounded steps/CFG/sampler/seed controls, live progress and
  cancel. SD v1.5 downloads as a catalog package from the Models tab
  (CreativeML Open RAIL-M); results save into chat as assistant image
  messages or share as PNGs. Only one heavy engine (chat, speech or images)
  stays resident at a time.
- **On-device speech (audio.cpp)** — a second native engine (`libedgemind_audio`)
  alongside llama.cpp, with ggml symbols hidden so the two engines coexist in
  one process. Attach an audio recording and tap Transcribe to get a verbatim
  transcript inserted into the chat (works with text-only LLMs), and tap the
  speaker on any assistant reply to hear it read aloud — or use the
  standalone Audio Studio → Speech mode. Speech models
  (Moonshine/Parakeet ASR, PocketTTS TTS) download as multi-file packages from
  the Models tab with license metadata; only one heavy engine stays resident
  at a time to bound memory use.

## [0.1.0] - 2027-01-01

Initial release: a fully on-device AI workstation for Android (arm64-v8a,
Android 8.0/API 26+), powered by a pinned llama.cpp submodule.

### Added

- **On-device LLM chat** — streaming token generation with stop/regenerate,
  copy, conversation history, and measured tok/s per reply. Each turn
  re-renders history with the model's own chat template, so no network,
  account, or server is needed once a model is downloaded.
- **Model catalog and downloads** — curated GGUF models (Q4_K_M) from five
  families (Qwen3.5, Gemma 4, MiniCPM5, SmolLM3, Llama 3.2, 0.8B–12B) with
  resumable downloads, or import any `.gguf` from device storage. The last
  active model reloads automatically on launch.
- **Multimodal input** — images, sampled video frames, and audio are fed
  directly to supporting models via their downloaded vision projector
  (llama.cpp mtmd); models without a projector receive a text placeholder.
- **Attachments** — up to 5 files (25 MB each) per message: text/code files
  are extracted into the prompt, supported media goes to the model, and
  other files (incl. PDF) open in external apps.
- **Markdown rendering** — GitHub-flavored Markdown in assistant replies,
  with an incremental append-only parser for streaming replies.
- **Settings** — system prompt, temperature/top-P/top-K/repeat penalty, max
  tokens, context size, inference threads, and theme (system/light/dark
  plus dynamic color).

[Unreleased]: https://github.com/LWWZH/EdgeMind/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/LWWZH/EdgeMind/releases/tag/v0.1.0
