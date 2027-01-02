# EdgeMind launch & traffic playbook

Ready-to-post assets and sequence for driving GitHub traffic, downloads,
and stars. Maintainers only — post as yourself (the maker), never as a
third party, and never ask for votes/stars/comments (that violates
Product Hunt, HN, and Reddit rules and gets posts removed).

## Baseline (2027-01-02, v0.2.0 launch day)

| Metric | Value |
|---|---|
| GitHub stars / forks | 1 / 0 |
| Release downloads (v0.1.0 + v0.2.0) | 15 |
| Repo age | 2 days |

Already done in-repo (2027-01-02): GitHub homepage now points to the
[live site](https://lwwzh.github.io/EdgeMind/) instead of releases;
keyword-rich description; 20 search topics (`edge-ai`, `on-device-llms`,
`offline-ai`, `gguf`, `hugging-face`, …); Discussions enabled (empty Wiki
disabled — the site is the docs); `docs/sitemap.xml` (submit it in Google
Search Console — a `robots.txt` only counts at the host root, and
`lwwzh.github.io` has no user-site repo to host one) + JSON-LD structured
data (no hard-coded fields that go stale); 1200×630 OG card
(`docs/assets/img/og-image.png`); README downloads/website badges,
⭐ Star link, and a comparison section ("How is EdgeMind different?").
**Social preview:** uploaded 2027-01-02 (verified
`usesCustomOpenGraphImage: true`). The file was regenerated the same day
with a real on-device chat capture — re-upload
`docs/readme/social-preview.png` when convenient (Settings → General →
Social preview; GitHub has no API for this).

## Sequence — don't burn every channel on one day

Stagger launches ~2 weeks apart so feedback from each wave can fix
issues (arm64-only questions, model sizes) before the next, bigger wave.
Post in the maker's local daytime and stay online to reply for hours.

| When | Channel | Why this order |
|---|---|---|
| Jan 2–3 (weekend) | Record the demo (below); submit awesome-list PRs + AlternativeTo | Long review queues — start them first, they simmer in the background |
| Tue Jan 5 | r/LocalLLaMA | Most technical, most forgiving audience; harvest bug reports early |
| Tue Jan 12 | Product Hunt (schedule ahead; Tue–Thu = most traffic) | Needs the demo video + gallery ready |
| Thu Jan 14 | Show HN (weekday morning ET) | Best scrutiny last, once rough edges are filed down |
| Following week | r/androidapps, r/fossdroid, r/privacy, X/LinkedIn thread, dev.to, 少数派/V2EX/酷安 | Reuse the demo + what you learned; tailor angle per audience |

## Gate asset: the demo (record before any big launch)

**Done 2027-01-02:** `docs/readme/demo.gif` (1.4 MB, embedded in both
READMEs) and `docs/assets/img/demo.mp4` (14 s) — recorded on a real
device with Llama 3.2 1B loaded and **airplane mode on** (the OS status
bar is cropped out of the shipped cut, matching the other studio
captures — the raw take stays local only, never published, since it
shows the phone's personal status bar):
prompt → live streaming → completed reply at 19.1 tok/s.
Chat segment only; add Audio/Visual segments when those models are on
the demo phone. Still to do for the full shot list above: the QS toggle
itself (skipped here to avoid exposing the phone's Wi-Fi SSID/carrier
on camera).

A 20–30s screen recording converts better than any screenshot. Shot list:

1. Pull down quick settings, tap **Airplane mode ON** (the whole point).
2. Text Studio: send a prompt → reply streams with tok/s readout.
3. Audio Studio: transcribe a short clip (or play the read-aloud result).
4. Visual Studio: generation progress bar (speed up footage, say so in caption).
5. End card: "EdgeMind — chat, speech & images, entirely on your phone."

Export: MP4 for Product Hunt; a <15 MB GIF cut for GitHub/Reddit.
Also capture one generated image to use in posts (proves Visual Studio works).

Reproduce the shipped demo (adb + ffmpeg; the first take is the keeper on
some OEMs — later `screenrecord` runs may truncate):

```bash
adb shell settings put global airplane_mode_on 1   # or QS tile; restore after
adb shell screenrecord --time-limit 30 --bit-rate 10000000 /sdcard/demo_raw.mp4
# ... new chat → tap a suggestion → let the reply finish ...
# crop=1272:2659:0:141 is this phone's geometry (141px status-bar inset at
# 1272-wide source) — adjust the crop values for a different device/resolution.
# Never ship the uncropped raw take: it contains the phone's personal status bar.
ffmpeg -ss 1.8 -i demo_raw.mp4 -t 14 -map 0:v:0 \
  -vf "crop=1272:2659:0:141,scale=720:-2,fps=24,format=yuv420p" -c:v libx264 -crf 26 -preset medium \
  -movflags +faststart docs/assets/img/demo.mp4
ffmpeg -i docs/assets/img/demo.mp4 -vf "fps=12,scale=420:-2:flags=lanczos,palettegen=stats_mode=diff" palette.png
ffmpeg -i docs/assets/img/demo.mp4 -i palette.png \
  -lavfi "fps=12,scale=420:-2:flags=lanczos[x];[x][1:v]paletteuse=dither=bayer:bayer_scale=3:diff_mode=rectangle" \
  -loop 0 docs/readme/demo.gif
# studio still: crop the OS status bar first (top 141px at 1272-wide source,
# so captures match the other studios), then resize the full remaining frame
python -c "from PIL import Image; im=Image.open('shot.png').convert('RGB'); im.crop((0,141,im.width,im.height)).resize((720,1506), Image.LANCZOS).save('docs/assets/img/text-studio.webp','WEBP',quality=82)"
python docs/readme/make-social-cards.py   # og-image.png + social-preview.png
```

Existing stills to reuse: `docs/readme/app-ui.svg` (all three studios),
`docs/assets/img/{text,audio,visual}-studio.webp`,
`docs/assets/img/og-image.png`, `branding/*_Primary_*_Reversed.png`.

## Copy blocks (edit dates/details, keep claims honest)

### Product Hunt

- **Name:** EdgeMind
- **Tagline (≤60 chars):** `Offline AI on Android: chat, speech & images, on-device`
- **Topics:** Artificial Intelligence · Android · Open Source · Privacy
- **Description:** EdgeMind is an AI workstation for Android that runs entirely on your phone. Download a model once (Qwen, Gemma, Llama GGUFs, speech and image models), then chat, transcribe recordings, hear replies read aloud, and generate images — in airplane mode. No account, no cloud, no server: inference runs on your CPU (llama.cpp, audio.cpp, stable-diffusion.cpp), MIT-licensed.
- **First comment (maker):** Hi PH — I built EdgeMind because cloud AI means sending your chats and files to someone else's server, and airplane mode shouldn't kill your assistant. v0.2.0 ships three studios: chat (incl. multimodal models), on-device speech (Moonshine/Parakeet ASR, PocketTTS), and text-to-image (SD v1.5) — only one engine stays loaded at a time to keep mid-range phones sane. Honest edges: arm64 Android only, CPU-only so images take minutes, and Agent Work/Music/Video are placeholders. Code is MIT; models download from their publishers. Happy to answer anything — especially model-pick and tok/s questions.
- **Gallery:** demo video first, then og-image, app-ui.svg, one screenshot per studio, one generated image.

### Show HN

- **Title:** `Show HN: EdgeMind – offline AI workstation for Android (LLM chat, speech, images)`
- **Body:** I built EdgeMind, an MIT-licensed Android app that does LLM chat, speech-to-text/read-aloud, and text-to-image entirely on-device — download a model once, then everything works in airplane mode, no account. Under the hood: llama.cpp (GGUF chat incl. multimodal projectors), audio.cpp (Moonshine/Parakeet ASR + PocketTTS), stable-diffusion.cpp, each shipped as its own .so with ggml symbols hidden because vendored ggml copies collide in one process. Only one heavy engine stays resident at a time. Limits shares upfront in the README: arm64-v8a only, CPU-only (images take minutes), fixed 30s speech chunks. Starts with Qwen3.5 0.8B (~0.5 GB) if you want a quick try. Feedback especially welcome on memory use and model picks.

### Reddit (one tailored angle each, stagger by days, disclose you're the dev)

- **r/LocalLLaMA** — Title: `EdgeMind: Android app running llama.cpp + audio.cpp + stable-diffusion.cpp fully on-device (chat/vision, ASR/TTS, txt2img)` — Lead with the engineering: separate .so per engine (ggml collision), one-engine-resident, stateless turns re-rendered via the model's chat template, tok/s readout. Ask for memory/perf feedback.
- **r/androidapps** — Title: `I built an offline AI app for Android that works in airplane mode — chat, transcription, read-aloud, image generation, no account` — Lead with the demo GIF/screenshots and the 5-minute setup (0.8B model).
- **r/fossdroid** — Title: `EdgeMind (MIT, no trackers/analytics) — on-device LLM chat, speech and image generation for Android` — FOSS angle: no analytics SDKs in source, models bring-your-own-license links on every card. Note: not on F-Droid yet (link the tracking issue if filed).
- **r/privacy** — Title: `No account, no server, nothing uploads: EdgeMind runs chat/speech/images 100% on your phone after a one-time download` — Lead with the threat model (airplane mode demo), not features.

### Chinese communities (bilingual is a genuine edge — don't duplicate the EN copy)

- **少数派 / V2EX / 酷安 / LINUX DO** — 标题：`EdgeMind：完全在本机运行的 Android AI 工作站——飞行模式下聊天、转写、朗读、生成图像` — 正文三点：① 下载一次模型后全程离线、无账号、无云服务（录屏时飞行模式已开启，状态栏在成片中已裁剪）；② 文枢台聊天（含多模态附件）、声创台转写/朗读、视界台图像生成，MIT 开源；③ 实话边界：仅 arm64 Android、CPU 推理较慢、图像生成每张数分钟，Agent/音乐/视频为占位。附官网与下载链接、真实截图。少数派偏长文评测角度，V2EX 在「分享创造」节点发短帖，酷安重截图与真机说明。

### X / LinkedIn (single thread, reuse demo)

1. Your AI, entirely on your phone. 📱✈️ EdgeMind runs LLM chat, speech-to-text, read-aloud & image generation 100% on-device — airplane mode included. No account, no cloud. (demo)
2. Three studios, one workstation: Text (llama.cpp/GGUF), Audio (Moonshine, Parakeet, PocketTTS), Visual (SD v1.5). Only one engine in memory at a time.
3. MIT-licensed, Android arm64. Start with a 0.5 GB model: lwwzh.github.io/EdgeMind — feedback & ⭐ welcome.

### dev.to / blog (technical story — the ggml-collision hook travels well)

Title: `Three AI engines, one phone: why EdgeMind ships each ggml engine in its own .so`
Outline: (1) the collision problem — three vendored ggml builds in one process; (2) isolation via separate .so + symbol hiding, one engine resident; (3) stateless turns over a persistent-KV design; (4) Android media decoding into mtmd (images→RGB, video→frames, audio→resampled F32); (5) honest numbers: model sizes/RAM, minutes-per-image. Link the repo once, mid-post, as "source".

## Listings (submit early, queues are long)

- **awesome-android-apps** (https://github.com/fiedri/awesome-android-apps): fork, branch named `EdgeMind`, run `python scripts/add.py`, pick the AI category. Entry description: "On-device AI workstation for Android: offline LLM chat (llama.cpp/GGUF), speech-to-text/read-aloud (audio.cpp) and text-to-image (stable-diffusion.cpp). No account, no cloud, MIT." Website: https://lwwzh.github.io/EdgeMind/
- **Awesome-Mobile-LLM-Running-Android-On-Device-AI** (https://github.com/ishandutta2007/Awesome-Mobile-LLM-Running-Android-On-Device-AI): niche-exact audience; same one-line entry via PR (check its README format first).
- **AlternativeTo** (https://alternativeto.net): user menu → "Suggest new application" — EdgeMind, Android, Free + Open Source (MIT), tags: offline ai, local llm, privacy, llama. Then on the ChatGPT page use "Suggest Alternatives" to list EdgeMind. Expect a review queue.
- **F-Droid** (P2, weeks not days): powerful but hard — inclusion requires a fully FLOSS build (native submodule builds are the obstacle) and downloaded models/licenses will draw scrutiny (NonFreeNet anti-feature risk). File an fdroiddata MR only after testing the build yourself; don't oversell the timeline in other posts.
- **GitHub Discussions seed posts** (enable → already on): Announcements: v0.2.0 roadmap; Show and tell: demo screenshot/GIF; Q&A: "Which model for your phone?". Optionally add a "Model recommendations" category in the UI (no API for it).

## Ongoing rhythm (traffic compounds)

- **Every release:** same-day short post (X + r/LocalLLaMA changelog summary) with the single most visual change.
- **Piggyback model waves:** when the catalog adds a newly released GGUF family, post the 0.8B/1B "try it in airplane mode" angle — search spikes follow model launches.
- **Reply fast** to issues/discussions (<24h); answer model-pick questions with RAM · size · tok/s numbers.
- **Monthly:** check the tables below; refresh the demo GIF when UI changes.

## Measure weekly (2 minutes)

GitHub repo → Insights → Traffic (top referrers tell you which launch worked):

| Week | Stars | Downloads (badge total) | Top referrer | Next action |
|---|---|---|---|---|
| 2027-01-02 baseline | 1 | 15 | — | record demo; submit listings |
| | | | | |

Tag outbound site links per channel (`https://lwwzh.github.io/EdgeMind/?ref=product-hunt`, `?ref=hn`, …) so referrer-less channels are still attributable in Insights.

## Never do

- Ask for upvotes/stars, buy engagement, or post as a fake third-party "user" — instant credibility loss on every platform above.
- Claim F-Droid/Google Play availability, GPU speed, or model quality you haven't measured on a real phone.
- Drop the same copy into multiple subreddits/communities on the same day.
