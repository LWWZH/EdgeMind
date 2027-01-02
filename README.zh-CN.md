<div align="center">
  <img alt="EdgeMind" src="docs/readme/brand-light.png?v=2#gh-light-mode-only" width="360">
  <img alt="EdgeMind" src="docs/readme/brand-dark.png#gh-dark-mode-only" width="360">
</div>

<h1 align="center">EdgeMind</h1>

<p align="center">
  <strong>你的 AI，完全运行在你的手机上。</strong><br>
  聊天、转写、朗读、生成图像——离线运行，无需账号，无需云服务。
</p>

<p align="center">
  <a href="https://github.com/LWWZH/EdgeMind/releases/latest"><img src="https://img.shields.io/github/v/release/LWWZH/EdgeMind?label=%E6%9C%80%E6%96%B0%E7%89%88%E6%9C%AC" alt="最新版本"></a>
  <a href="https://github.com/LWWZH/EdgeMind/actions/workflows/android.yml"><img src="https://github.com/LWWZH/EdgeMind/actions/workflows/android.yml/badge.svg" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/%E8%AE%B8%E5%8F%AF%E8%AF%81-MIT-yellow.svg" alt="许可证：MIT"></a>
  <a href="https://github.com/LWWZH/EdgeMind/releases/latest"><img src="https://img.shields.io/github/downloads/LWWZH/EdgeMind/total?label=%E4%B8%8B%E8%BD%BD%E6%AC%A1%E6%95%B0" alt="下载次数"></a>
  <a href="https://lwwzh.github.io/EdgeMind/"><img src="https://img.shields.io/website?url=https%3A%2F%2Flwwzh.github.io%2FEdgeMind%2F&label=%E5%AE%98%E7%BD%91" alt="官网"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-brightgreen" alt="Android 8.0 或更高版本">
  <img src="https://img.shields.io/badge/%E6%9E%B6%E6%9E%84-arm64--v8a-brightgreen" alt="仅支持 arm64-v8a">
</p>

<p align="center">
  <a href="https://github.com/LWWZH/EdgeMind/releases/latest"><strong>下载适用于 Android 的 EdgeMind</strong></a>
  · <a href="#which-model-should-i-pick">选择模型</a>
  · <a href="#for-developers">从源码构建</a>
  · <a href="https://github.com/LWWZH/EdgeMind/stargazers">⭐ 在 GitHub 上 Star</a>
</p>

<p align="center">
  <a href="README.md">English</a> | <strong>简体中文</strong>
</p>

**EdgeMind 是适用于 Android 的 AI 工作站，完全运行在你的设备上。**
下载一次模型之后，聊天、读取文件、转写录音、
朗读回复和生成图像等一切功能都可以在飞行模式下运行。你的聊天、
附件和模型都不会离开你的手机。

<p align="center">
  <img src="docs/readme/app-ui.zh-CN.svg" alt="在手机上复刻的 EdgeMind 三个工作室真实界面：文枢台聊天（未加载模型）、声创台语音（转写与朗读卡片）和视界台图像生成（提示词与尺寸预设）" width="1000">
</p>

<p align="center">
  <img src="docs/readme/studios.zh-CN.svg" alt="三个工作室——文枢台、声创台和视界台——完全在本机运行；下载一次模型，即可在飞行模式下使用" width="900">
</p>

<p align="center">
  <a href="https://lwwzh.github.io/EdgeMind/"><img src="docs/readme/demo.gif" alt="录屏（飞行模式已开启，右上角飞机图标）：文枢台已加载 Llama 3.2 1B，发送问题后回复完全在本机流式生成，最后显示 19.1 tokens/秒" width="300"></a><br>
  <em>飞行模式已开启（右上角 ✈️）——Llama 3.2 1B 实时回复，完全在本机完成。<a href="docs/assets/img/demo.mp4">MP4</a></em>
</p>

> [!IMPORTANT]
> **今日的 v0.2.0 版本：** 文枢台聊天（包括多模态输入）、声创台语音、
> 视界台图像生成，以及应用内语言设置。Agent 工作、音乐与视频目前仍是
> 占位功能——请参阅[快速上手](#get-started)，了解当前版本的具体功能。

| **100% 本机运行** | **无账号、无服务器** | **可离线（飞行模式）使用** | **English / 简体中文** |
|---|---|---|---|
| 在你的 CPU 上运行聊天、语音与图像 | 聊天和文件不会离开手机 | 只有下载模型时需要网络 | 深色/浅色主题、动态取色 |

**目录：** [工作室](#studios) · [快速上手](#get-started) · [模型](#which-model-should-i-pick) ·
[设置](#settings) · [隐私](#privacy) · [常见问题](#faq) · [有何不同](#comparison) · [局限性](#limitations) ·
[开发者](#for-developers) · [许可证](#license)

<a id="what-you-can-do"></a>
<a id="studios"></a>

## 工作室

底部栏中有三个工作室，每个工作室都会记住自己的模式；
“模型”和“设置”位于每个工作室顶部。同一时间只保留一个重型引擎已加载，
因此中端手机上的内存占用也能保持合理。

| **文枢台 Text Studio** — 聊天与提问 | **声创台 Audio Studio** — 收听与发声 | **视界台 Visual Studio** — 创作图片 |
|---|---|---|
| 带 tok/s 速度显示的流式 Markdown 回复；停止、重新生成、复制、历史记录 | 在本机转写录音；复制转写稿，或将其发送到聊天中 | 文生图：提示词 + 负面提示词、尺寸预设、步数/CFG/采样器/种子 |
| 最多附加 5 个文件（每个 25 MB）：文本/代码会读取到提示词中；照片、抽样视频帧和音频会发送到支持这些输入的多模态模型 | 输入文本，点击*朗读*即可听到朗读 | 实时进度与取消；将图像保存到聊天，或以 PNG 分享 |
| 点击任意回复上的扬声器图标即可朗读该回复 · 音频上的*转写*可生成适合发送到聊天中的转写稿 | 与聊天内的快捷操作共享同一引擎 | 受 CPU 性能限制：每张图像需要数分钟，请备好充电器 |
| **v0.2.0 版已包含** *（Agent 工作模式即将推出）* | **v0.2.0 版已包含** *（音乐即将推出）* | **v0.2.0 版已包含** *（视频即将推出）* |

<a id="get-edgemind"></a>
<a id="quick-start"></a>
<a id="get-started"></a>

## 快速上手

约需五分钟，其中大部分时间用于下载：

1. **确认你的手机** — Android 8.0+（API 26）、64 位 ARM（`arm64-v8a`）设备。
   不支持模拟器或 x86_64 构建。首次使用的模型请预留约 0.5 GB 以上空间（见
   [模型](#which-model-should-i-pick)）。
2. **下载并安装**[最新版本](https://github.com/LWWZH/EdgeMind/releases/latest)中的 APK
   （`EdgeMind-<version>-arm64-release.apk`，可对照 `SHA256SUMS.txt` 校验）。
   如果系统询问，请允许从你的浏览器/文件应用安装。
3. **打开“模型”**（右上角内存图标）→ 通过 Wi-Fi **下载一个入门模型**——
   不确定选哪个？**Qwen3.5 0.8B**（约 0.5 GB，快速上手）
   或 **Qwen3.5 2B**（约 1.3 GB，日常聊天）。下载中断后可续传；
   也可以通过*导入*使用你已有的模型文件。
4. **加载它** — 点击其卡片上的*加载*。
   模型状态胶囊会始终显示当前已加载的模型；
   重新打开应用时会自动重新加载上次使用的模型。
5. **开始聊天** — 发送、停止、重新生成、复制。
   回形针图标可将文件附加到你的下一条消息；聊天历史位于左上角时钟图标之后。

<a id="which-model-should-i-pick"></a>

## 我应该选哪个模型？

开放权重模型，经压缩后体积约为原来的四分之一（Q4_K_M，约 4-bit）。
下载大小即磁盘占用；加载时还需要为权重和对话缓存预留内存。
请根据空闲内存选择：

| 你的目标 | 建议入手 | 下载大小 | 大约所需 |
|---|---|---|---|
| 只想试一试 / 较旧的手机 | Qwen3.5 0.8B、MiniCPM5 1B | ~0.5–0.7 GB | 任何现代手机 |
| 日常聊天 | Qwen3.5 2B、MiniCPM5 2B | ~1.3–1.6 GB | 数 GB 空闲内存 |
| 更聪明的回复 | Qwen3.5 4B、SmolLM3 3B、Llama 3.2 3B | ~1.9–2.7 GB | ~6 GB 空闲内存 |
| 尽力而为 | Qwen3.5 9B、Gemma 4 12B、Llama 3.2 11B Vision | ~5.7–7.1 GB | 12 GB+ 内存旗舰机 |

**多模态：** Qwen3.5、Gemma 4 和 Llama 3.2 11B Vision 可下载视觉投影器（约
0.2–1.9 GB，从模型卡片下载），以查看照片/视频帧，
并在模型支持的情况下收听音频。没有投影器，或模型无法处理某类媒体时，
它们会以纯文本模式运行，媒体只会以简短的文字说明形式传入。
**自带模型：** 可从存储中导入任意 `.gguf` 文件。

<details>
<summary><b>完整目录</b>（应用内：搜索、筛选、排序、投影器合计大小）</summary>

- **Qwen3.5**（Unsloth）— 0.8B ~0.5 GB · 2B ~1.3 GB · 4B ~2.7 GB（~6 GB
  内存）· 9B ~5.7 GB（旗舰机）
- **Gemma 4**（Unsloth）— E2B ~3.1 GB（高效，含视觉权重）· E4B ~5.0 GB（~8
  GB 内存）· 12B ~7.1 GB（旗舰机）
- **MiniCPM5**（官方 OpenBMB）— 1B ~0.7 GB · 2B ~1.6 GB
- **SmolLM3**（Unsloth）— 3B ~1.9 GB（以其体积而言推理能力强，~6 GB 内存）
- **Llama 3.2**（Unsloth；11B 为社区版）— 1B ~0.8 GB · 3B ~2.0 GB（~6 GB
  内存）· 11B Vision ~6.0 GB（文本模式，旗舰机）
- **语音** — Moonshine Streaming Small ~0.3 GB（英语语音识别）·
  Parakeet-TDT 0.6B v3 ~0.9 GB（25 种欧洲语言）· PocketTTS Small 18M ~0.1 GB
  （英语朗读，音色 "alba"）
- **图像** — Stable Diffusion v1.5 ~4.3 GB（CPU 上 512×512，每张图需数分钟）

量化版本优先采用 Unsloth 的，无可用时采用官方/社区转换版。
内存紧张时模型可能加载失败——请关闭其他应用、卸载其他工作室的引擎、
减小上下文大小，或改选更小的模型（见[常见问题](#faq)）。

</details>

<a id="settings-in-plain-language"></a>
<a id="settings"></a>

## 设置

任一工作室顶部的齿轮图标。默认设置已经比较合理——在以下情况下再调整：

| 设置项 | 作用 |
|---|---|
| 系统提示词 | 每次聊天都生效的固定指令（例如“像耐心导师一样回答……”） |
| 温度 / Top P / Top K / 重复惩罚 | 创造性与可预测性之间的权衡——除非回复显得过于狂野或平淡，否则保持默认 |
| 回复长度 | 每条回复的最大 token 数（默认 1024；约 1 token ≈ ¾ 个单词） |
| 上下文大小 | 对话可保留在“记忆”中的长度（默认 4096；越大占用内存越多） |
| 线程数 | 每条回复使用的 CPU 核心数——越多越快，但越热、越耗电；*自动* 是不错的默认选择 |
| 语言与主题 | 跟随系统 / English / 简体中文；跟随系统、浅色或深色 + 动态取色 |

上下文大小和线程数的修改将在下次加载模型时生效。

<a id="privacy"></a>

## 隐私

隐私靠架构保证，而不只是靠政策：

- **本机推理** — 下载完成后，聊天、转写、朗读和图像生成都在你的手机 CPU
  上运行。无需账号，无需配套服务器，也无需登录任何服务。
- **数据不出设备** — 聊天、附件、设置和模型都存放在本机应用存储中；
  聊天时不会上传任何内容。
- **网络仅用于下载** — 模型文件来自各自的发布方（目录指向 Hugging Face）；
  下载完成后即可完全离线使用。
- 只从可信来源加载模型文件——见 [SECURITY.md](SECURITY.md)。

<a id="faq-and-troubleshooting"></a>
<a id="faq"></a>

## 常见问题

<details>
<summary><b>网络、速度、加载、文件等常见问题</b></summary>

**需要联网吗？** 只在下载应用和模型时需要。之后的一切都离线运行，
包括飞行模式。

**回复很慢 / 手机发热？** 这是端侧 AI 的常态——所有工作都由你的 CPU 完成。
请选择更小的模型（0.8B–2B 远快于 9B–12B）、缩短长对话，
并在设置中权衡线程数与发热/耗电。图像生成每张需要数分钟——请备好充电器。

**模型无法加载，或应用被关闭？** 加载时会为权重 + 对话缓存预留内存，
因此空闲内存不足时大模型可能加载失败。请关闭其他应用、
卸载其他工作室的引擎（同一时间只保留一个重型引擎，
模型选择会被记住并按需重新加载）、减小上下文大小，或改用更小的模型。

**能读取 PDF、照片或录音吗？**

- *文本/代码：* 可以——会提取到提示词中（每个文件 8k 字符、每条消息 16k
  字符，超出部分会被裁剪）。
- *照片/视频：* 可以，但需要多模态模型**及其**投影器。视频使用的是抽样帧，
  而非运动。
- *音频：* 投影器模型可能可以直接收听；否则请先转写，
  任何模型都可以讨论转写文本。
- *PDF：* 会保存并在外部应用中打开，**不会**提取文本——
  聊天界面会明确说明这一点，而不是猜测。

**下载被中断了？** 下载支持续传——再次点击同一卡片上的下载按钮即可。
大模型请使用 Wi-Fi。

**模拟器或 Intel/AMD 手机？** 不支持——仅支持 Android 8.0+ 的 `arm64-v8a`
设备；需要实体 64 位 ARM 手机或平板。

**文件存放在哪里 / 占用多少空间？** 应用在本机存储中的文件（模型、附件、
历史记录）。每张卡片先显示大小；语音约 0.1–0.9 GB，图像约 4.3 GB
（在聊天模型之外）。从卡片上删除模型即可释放空间。

**如何反馈 bug？** 请提交[缺陷报告](https://github.com/LWWZH/EdgeMind/issues/new?template=bug_report.md)，并附上手机型号、Android +
EdgeMind 版本、工作室/模型和设置信息。安全问题请看 [SECURITY.md](SECURITY.md)，
不要公开提交。

</details>

<a id="comparison"></a>

## EdgeMind 有何不同？

想在 Android 上找一个私密、离线、不用云服务的 AI 聊天替代品——可以开飞行模式用的本地 LLM / 边缘 AI 应用？差别在于工作在哪里完成：

| | **EdgeMind** | **典型云端 AI 服务** | **纯聊天类本地应用** |
|---|---|---|---|
| 可开飞行模式使用 | ✅ 下载模型后 | ❌ | 通常 ✅ |
| 需要账号 | ❌ 不需要 | ✅ 需登录 | 视应用而定 |
| 推理运行位置 | 你的手机 CPU | 服务商服务器 | 你的手机 |
| 语音 + 图像生成 | ✅ 内置（语音台 / 视界台） | 视服务而定 | 通常只有聊天 |
| 开源 | ✅ MIT | ❌ | 视应用而定 |

代价也要说清楚：手机 CPU 独自干活，回复比云端慢，生成一张图要数分钟——见[局限性](#limitations)。

<a id="limitations-and-roadmap"></a>
<a id="limitations"></a>

## 局限性

当前版本的真实边界：

- **多模态需要模型 + 投影器** — 纯文本模型（MiniCPM5、SmolLM3、Llama 3.2
  1B/3B）或未下载投影器的模型只会收到关于媒体的简短文字说明。
  音频是否支持取决于模型；转写是备用方案。
- **语音** — 固定 30 秒分块（无语音活动检测）、录音上限 10 分钟，
  暂不支持麦克风听写。
- **图像** — 仅支持文生图（单个 SD v1.5 检查点）：没有图生图、局部重绘、
  ControlNet 或 LoRA；CPU 每张图需数分钟。
- **即将推出** — Agent 工作模式、音乐和视频目前只是占位，不会加载任何引擎。
- **无 x86_64 构建，仅 CPU** — 不支持模拟器；GPU（Vulkan/OpenCL）
  加速是未来的实验方向，因此速度因手机差异很大。
- 聊天历史保存在一份 JSON 文档中（v1 的轻量做法）；如果历史记录变大，
  会迁移到数据库。

<a id="for-developers"></a>

## 面向开发者

维护者和智能代理：请同时阅读 [AGENTS.md](AGENTS.md)——其中记录了固定工具链、JNI
命名、窗口内边距归属等不显而易见的约束。

<details>
<summary><b>构建</b></summary>

要求：Android Studio（NDK/CMake），或 JDK 25 + Gradle wrapper（守护进程 JVM
在 `gradle/gradle-daemon-jvm.properties` 中固定）；运行需要 **arm64-v8a**
设备（minSdk 26）；以及固定的 SDK 组件：

```bash
sdkmanager "platforms;android-37.0" "build-tools;38.0.0-rc2" \
           "cmake;3.22.1" "ndk;28.2.13676358"

git clone --recurse-submodules https://github.com/LWWZH/EdgeMind.git
cd EdgeMind
./gradlew assembleDebug     # Windows PowerShell: .\gradlew.bat
adb install app/build/outputs/apk/debug/app-debug.apk
# cloned without submodules? git submodule update --init
```

原生引擎由 `third_party/` 中固定的子模块构建：llama.cpp（b13849）+ JNI →
`libedgemind_llama.so`；audio.cpp（`4b3ff2cc39a4`，独立 CMake 子构建：
Moonshine/Parakeet 语音识别、PocketTTS 语音合成）→`libedgemind_audio.so`；
stable-diffusion.cpp（独立子构建）→`libedgemind_sd.so`。
首次构建会多花几分钟。若要升级某个引擎，请明确更新其子模块固定版本，
重新构建，并在真机上重新测试——JNI 层针对当前 API（llama.h/`common`、
audiocpp.h ABI 0.8.x、stable-diffusion.cpp）。

**签名（可选）：** 未签名的 release APK 可直接侧载。要签名，
请在仓库根目录创建被 git 忽略的 `keystore.properties`
（`storeFile`/`storePassword`/`keyAlias`/`keyPassword`；使用 PKCS12 时，
密钥密码必须与存储密码相同），然后运行 `./gradlew assembleRelease`。

**发布：** 推送 `v*` 标签会运行 `.github/workflows/release.yml`（测试 →
lint → release APK → 带 `SHA256SUMS.txt` 的 GitHub Release）；带 `-`
的标签为预发布。请在 `app/build.gradle.kts` 中更新
`versionCode`/`versionName`，并在 `CHANGELOG.md` 中添加对应的 `## [x.y.z]`
章节（该章节将成为发布说明；缺少它时工作流会失败），标签由维护者手动创建——
智能代理绝不创建标签。通过仓库机密 `KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、
`KEY_ALIAS`、`KEY_PASSWORD` 为工作流生成的 APK 签名。

**验证：**

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

</details>

<details>
<summary><b>底层实现</b></summary>

单个 `:app` 模块（`com.lwwzh.edgemind`）：

| 区域 | 内容 |
|---|---|
| `core/inference` | `LlmEngine`/`AudioEngine`/`SdEngine` + JNI 实现（单线程调度器；token 流、PCM 缓冲区、RGB 帧） |
| `core/data` | DataStore 设置；JSON 聊天/附件持久化；附件导入 |
| `core/models` | GGUF 目录、可续传下载器、侧载导入 |
| `ui/chat`、`ui/create`、`ui/models`、`ui/settings`、`ui/audio` | Compose + Material 3 界面/视图模型；`ui/EdgeMindNav` 托管三个工作室 |
| `di` | 手动应用级容器（模型在导航时不卸载） |

- **无状态回合：** Kotlin 负责历史记录，用模型的聊天模板（llama.cpp
  `common`）重新渲染，预填充并流式输出 token——重新生成/切换会话很简单，
  并按上下文预算裁剪。
- **可移植 CPU 构建：** 单变种 ggml（`GGML_NATIVE=OFF`，关闭 OpenMP）。
- **每个引擎独立 `.so`，ggml 符号隐藏** — 各厂商 ggml
  及链接副本在同一进程中会冲突（版本脚本 / 每个引擎的 `--exclude-libs,ALL`；
  stable-diffusion.cpp 的子构建上游面向 android-28，封装层以 API 26 链接，
  并提供 ENOSYS `posix_spawn` 兼容层）。
- **同一时间只保留一个重型引擎**；加载一个会卸载其他引擎，
  选择会被保存并按需重新加载。

</details>

## 贡献

欢迎反馈 bug 和想法——见 [CONTRIBUTING.md](CONTRIBUTING.md) 和[问题模板](https://github.com/LWWZH/EdgeMind/issues/new/choose)。
请不要直接编辑 `third_party/` 下固定的子模块。

<a id="license-and-credits"></a>
<a id="license"></a>

## 许可证

EdgeMind 的代码采用 MIT 许可证（[`LICENSE`](LICENSE)，LWWZH）。
内置引擎保留各自的许可证：llama.cpp（MIT）、audio.cpp（Apache-2.0）、
stable-diffusion.cpp（MIT）。下载的模型保留其发布方的许可证（例如 Llama
Community License、Apache-2.0）——再分发前，请查看每个模型卡片或其 Hugging
Face 页面。

<details>
<summary><b>品牌素材（维护者）</b></summary>

**品牌（Brand）** = 标志 + 名称组合（`branding/*_Brand_*.png`）；
**标志（Logo）** = 纯标记（`branding/*_Logo_*.png`）。启动器图标
（`res/mipmap-*`）由 Logo 派生；在应用内，Logo 用于聊天空状态，品牌组合
用于“设置 → 关于”（深色用反色版，浅色用标准版）。本文档头部在
`docs/readme/` 中使用紧裁图片——GitHub 深色模式用 Primary（Reversed），
浅色模式用 Secondary（Standard）——遵循 `AGENTS.md` 的规则：
单一素材界面优先用 Primary；有深/浅变体的界面用 Primary+Secondary
配对（通过 `#gh-dark-mode-only` / `#gh-light-mode-only` 片段，让
`brand-dark.png` 在 GitHub 深色、`brand-light.png` 在浅色显示——
在 GitHub 之外，两者会上下堆叠；这是可接受的取舍）——源文件若有
变更，请从 `branding/` 重新生成。

</details>
