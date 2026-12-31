# Changelog

All notable changes to EdgeMind are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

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
