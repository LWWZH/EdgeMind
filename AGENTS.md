# EdgeMind — notes for coding agents

Single-module Android app (`:app`, package `com.lwwzh.edgemind`): on-device AI
workstation, LLM-first via a pinned llama.cpp submodule + JNI. Jetpack Compose
+ Material 3. Entry chain: `MainActivity` → `EdgeMindApplication.container`
(manual DI, **no Hilt**) → `ui/EdgeMindNav` (manual saveable tab state, **no
navigation-compose**).

## Commands (verified, Windows PowerShell)

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease            # unsigned unless keystore.properties exists (see Signing)
.\gradlew.bat testDebugUnitTest
.\gradlew.bat :app:testDebugUnitTest --tests "com.lwwzh.edgemind.ChatViewModelTest.trim_keepsNewestMessagesWithinBudget"
.\gradlew.bat lintDebug
```

- No CI, no ktlint/detekt, no remote configured — verify locally with the above.
  First native build takes minutes (CMake cross-compile); incremental builds are fast.
- `adb` is **not on PATH** on this machine:
  `& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices`
- Instrumented tests (`:app:connectedDebugAndroidTest`) need a real arm64 device.

## Toolchain traps — do not "fix" these

- **AGP 9.5.3 has built-in Kotlin (2.4.20).** Never re-add
  `org.jetbrains.kotlin.android` — the build rejects it. Only
  `org.jetbrains.kotlin.plugin.compose` is applied; versions live in
  `gradle/libs.versions.toml`.
- **Exact native toolchain pins** in `app/build.gradle.kts`: NDK
  `28.2.13676358`, CMake `3.22.1`. Both must match installed SDK packages
  (`sdkmanager --list_installed`) or configuration fails.
- **arm64-v8a only** (`abiFilters`). The APK will not install on x86_64
  emulators — device verification is physical-device only.
- Markdown lib is pinned to `multiplatform-markdown-renderer-m3:0.45.0`
  (built with Kotlin 2.4.x). 0.47.0 needs Kotlin 2.5 and will not resolve
  against this toolchain.
- Gradle daemon JVM 25 (`gradle/gradle-daemon-jvm.properties`); app bytecode
  target is Java 17.
- **Release startup crash (R8 repackaging):** `app/src/main/keepRules/rules.keep`
  must keep `-dontrepackage`. AGP 9's default repackaging moved a `kotlin.text`
  facade subclass to the root package while its package-private superclass
  stayed in `kotlin.text` → `IllegalAccessError` via OkHttp at
  `EdgeMindApplication.onCreate` (release-only; debug fine). Also keeps
  `JniLlamaEngine` unobfuscated (JNI names are load-bearing, above).

## Native / llama.cpp

- `third_party/llama.cpp` is a depth-1 submodule pinned at b13849
  (`43f93ee`). **Never edit or commit inside it** (its own `AGENTS.md` applies
  upstream, not here). Upgrade = move the gitlink pin deliberately, rebuild,
  retest on device.
- Build flags are in `app/build.gradle.kts` `externalNativeBuild` args plus
  `app/src/main/cpp/CMakeLists.txt`: portable single-variant CPU build
  (`GGML_NATIVE=OFF`, `GGML_BACKEND_DL=OFF`, `GGML_OPENMP=OFF`,
  `GGML_LLAMAFILE=OFF`, `LLAMA_OPENSSL=OFF`, common lib ON). Packaging uses
  `useLegacyPackaging = true` so all llama/ggml `.so`s ship.
- **JNI names are load-bearing:** exported symbols are
  `Java_com_lwwzh_edgemind_core_inference_JniLlamaEngine_native*`. Renaming
  the Kotlin class/methods or the C++ functions breaks linking *at runtime*,
  not compile time. After JNI changes, verify symbols in the built `.so`
  (`llvm-nm -D`) and that the class name survives R8 in release.
- Generation is **stateless per turn**: `nativePrepare` clears the KV cache,
  re-formats the whole conversation with the model's chat template, prefills,
  then `nativeNextToken` streams. There is no persistent KV/system-prompt
  state like upstream's `llama.android` example — don't assume one.
- All native calls run on `Dispatchers.IO.limitedParallelism(1)` in
  `JniLlamaEngine` (llama contexts are not thread-safe). Context size/thread
  changes only apply on unload→load.
- Multimodal: `LLAMA_BUILD_MTMD=ON`, `MTMD_VIDEO=OFF` (ffmpeg path unused —
  Android decodes media itself in `MediaDecoder`: images to RGB bytes,
  video to sampled frames, audio to mono F32 resampled to
  `mtmd_get_audio_sample_rate`). `nativePrepare` splits the templated
  prompt on `mtmd_default_marker()` (`<__media__>`), then
  `mtmd_tokenize_from_parts` + `mtmd_helper_eval_chunks`. The projector
  (mmproj) is resolved at load time via
  `ModelRepository.projectorForPath`; catalog `mmproj*` fields are
  separately downloadable. Media the loaded model can't consume becomes
  a text placeholder in `JniLlamaEngine.generate` — keep both branches.
- Future engines (audio.cpp, stable-diffusion.cpp) must be separate `.so`s
  with ggml symbols hidden — shared ggml copies collide in one process.
- **Model quant source priority:** when choosing, cataloguing, or recommending
  GGUF quants, prefer Unsloth's first, then the model author's official
  quants, then community quants.

## Architecture facts that are not obvious

- Persistence has **no Room**: DataStore preferences (`SettingsRepository`),
  a single JSON document `chats.json` via `org.json` (`ChatRepository`),
  attachments in `filesDir/attachments/`, models in
  `getExternalFilesDir()/models/`.
- Stored `ChatMessage.content` excludes attachment text. The prompt copy is
  built by `ChatViewModel.withAttachmentsForPrompt` (pure, in the companion
  object so JVM tests can call it — keep pure helpers there).
- `LlmEngine` is application-scoped via `AppContainer`, so navigation/rotation
  never reloads the model. PDF/image attachments cannot be read by the
  text-only model; the prompt says so explicitly — don't silently embed them.

## Compose pitfalls already paid for

- **Window insets are owned by the root scaffold only.** `EdgeMindNav`'s
  Scaffold applies them once; every inner screen Scaffold **and** its
  `TopAppBar` must keep `WindowInsets(0, 0, 0, 0)`, otherwise the status-bar
  area multiplies into a large blank band at the top. Chat input keeps
  `imePadding()` only (no `navigationBarsPadding()` — same double-count).
- Chat auto-scroll is stick-to-bottom logic in `ChatScreen`: detach on
  `DragInteraction.Start`, re-evaluate when a *user* scroll settles
  (`autoscrolling` flag distinguishes programmatic scrolls). Keep the pieces
  together when editing.
- Streaming Markdown (`StreamingMarkdownMessage`) appends only the new suffix
  under `NonCancellable` and advances the offset first; otherwise a token
  arriving mid-parse duplicates/loses a chunk. Completed messages use the
  static `Markdown(content)`.

## Branding: Brand ≠ Logo

- **Use Primary first.** If a surface has only one asset slot (no light/dark
  variants), use the Primary Brand/Logo (`*_Primary_*_Reversed.png`). If a
  surface accepts light and dark variants, pair them: Primary (Reversed) for
  dark, Secondary (Standard) for light.
- **Brand** = logo + name lockup (`branding/*_Brand_*.png`): use in-app only
  (Settings → About, reversed on dark / standard on light).
- **Logo** = pure mark (`branding/*_Logo_*.png`): use for launcher icons and
  the chat empty state. Source PNGs have **opaque baked-in backgrounds** —
  derive alpha from luminance (mark opaque, background transparent) or
  adaptive/monochrome icons become solid squares. Icons in `mipmap-*` and
  downscaled copies in `drawable-nodpi/` are generated from these; regenerate
  all densities together. The README header crops (`docs/readme/brand-*.png`,
  tight crops of the Primary and Secondary Brands) regenerate from
  `branding/` the same way.

## Releases

Pushing a `v*` tag triggers `.github/workflows/release.yml` (tests → lint →
release APK → GitHub Release with checksums; `-` tags are prereleases).
Release notes are **not** auto-generated from commits: the workflow extracts
the matching `## [x.y.z]` section from `CHANGELOG.md` and fails fast if it
is missing — always add the section when bumping the version. Commit
messages use Conventional Commits (`chore:`, `docs:`, `feat:`, …).
Agents may commit changes (including release-prep version bumps) when the
maintainer asks, but **tags are always created manually by the maintainer —
agents must never create or push tags.** SDK setup for both
workflows lives in `.github/actions/setup-android-sdk` — keep pins there
and in `app/build.gradle.kts` in sync.

## Signing

Release signing is opt-in: root `keystore.properties` (gitignored) with
`storeFile/storePassword/keyAlias/keyPassword` wires `signingConfigs.release`
in `app/build.gradle.kts`. Never commit it or any `*.jks`/`*.keystore`.
