# Contributing to EdgeMind

Thanks for your interest. EdgeMind is a single-module Android app
(Jetpack Compose + Material 3) with a JNI llama.cpp engine — please read
`AGENTS.md` first; it records the non-obvious constraints (pinned
NDK/CMake, AGP 9 built-in Kotlin, arm64-only builds, JNI naming, scaffold
inset ownership) that are easy to break unknowingly.

## Setup

See the **Building** section in `README.md`. In short: clone with
submodules, install the pinned SDK components (platform 37, NDK
28.2.13676358, CMake 3.22.1), and have a physical arm64 device for
on-device verification.

## Before opening a PR

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

- CI runs the same checks plus `assembleRelease` (`.github/workflows/android.yml`).
- UI/behaviour changes need on-device testing — there is no emulator build.
  Describe the device and what you exercised in the PR.
- Keep pure helpers in companion objects where possible so they stay
  JVM-unit-testable (see `ChatViewModelTest`).

## Rules of the road

- **Do not edit `third_party/llama.cpp`.** It is a pinned submodule;
  upgrading means deliberately moving the gitlink and retesting on device.
- Keep the windowing single-source: only the root scaffold in
  `EdgeMindNav` applies window insets (see `AGENTS.md`).
- New native engines must ship as separate `.so`s with ggml symbols
  hidden, like the existing llama.cpp / audio.cpp / stable-diffusion.cpp
  engines.
- Don't commit secrets: `keystore.properties`, `*.jks`, `*.keystore`,
  and `local.properties` are gitignored — keep it that way.
- Prefer small, focused PRs. Note submodule pin or signing changes
  explicitly in the PR description.

## Reporting bugs

Use the bug report template and include device model/SoC, Android
version, model + inference settings, and logcat output (tag
`EdgeMindLLM` for native logs).
