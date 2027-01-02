/* EdgeMind homepage — progressive enhancements. Page fully works without JS. */
(function () {
  'use strict';

  /* ---------------- i18n ---------------- */
  var ZH = {
    'meta.title': 'EdgeMind — 你的 AI，完全在手机上运行',
    'meta.socialTitle': 'EdgeMind — 你的 AI，完全在手机上运行',
    'brand.home': 'EdgeMind 主页',
    'nav.primaryLabel': '主导航',
    'aria.language': '语言',
    'aria.highlights': '亮点',
    'meta.description': 'EdgeMind 是一款完全在设备上运行的 Android AI 工作站：聊天、转写、朗读、生成图片 —— 离线、无需账号、没有云端。',
    'a11y.skip': '跳到主要内容',
    'nav.menuLabel': '打开或关闭导航菜单',
    'nav.studios': '工作室',
    'nav.features': '功能',
    'nav.models': '模型',
    'nav.privacy': '隐私',
    'nav.faq': '常见问题',
    'nav.download': '下载',
    'hero.eyebrow': 'v0.2.0 · 文本、音频与视觉工作室',
    'hero.title': '你的 AI，<span class="accent">完全在手机上运行。</span>',
    'hero.sub': 'EdgeMind 是一款完全在设备上运行的 Android AI 工作站。下载一次模型，之后聊天、转写、朗读、生成图片都能在飞行模式下完成 —— 无需账号，没有云端。',
    'hero.download': '下载 Android 版',
    'hero.pickModel': '挑选一个模型',
    'hero.proof1': '飞行模式下可用',
    'hero.proof2': '无需账号，什么都不上传',
    'hero.proof3': 'Android 8.0+ · arm64 · MIT',
    'hero.imgAlt': '手机上的 EdgeMind 三大工作室：文本工作室聊天、音频工作室语音、视觉工作室图像生成',
    'hero.caption': '界面由真实设备截图复刻 —— 下载一次，即可完全离线工作。',
    'proof.1t': '100% 设备端运行',
    'proof.1d': '聊天、语音与图像都运行在手机 CPU 上。',
    'proof.2t': '无需账号，没有服务器',
    'proof.2d': '聊天与文件不会离开手机。',
    'proof.3t': '飞行模式就绪',
    'proof.3d': '只有下载模型时才需要网络。',
    'proof.4t': '中英文双语',
    'proof.4d': '双语界面、深浅主题、动态取色。',
    'studios.eyebrow': '三大工作室，一个工作站',
    'studios.title': '写作、倾听、创作，都不需要离开手机',
    'studios.sub': '文本、音频、视觉三个工作室位于底部栏，各自记住所选模式。同一时间只驻留一个重型引擎，中端手机也能保持流畅。',
    'tab.text': '文枢台',
    'tab.audio': '声创台',
    'tab.visual': '视界台',
    'text.kicker': '文枢台 · 聊天与提问',
    'text.title': '流式输出、记住上下文、读懂你的文件',
    'text.body': '回复以 GitHub 风格 Markdown 逐字流式呈现，并显示实测的每秒 token 数。可以停止、重新生成、复制，或翻看历史 —— 每轮对话都用模型自带的聊天模板重新渲染。',
    'text.f1t': '每条消息最多附加 5 个文件（单个 25 MB）。',
    'text.f1d': '文本与代码会读入提示词；照片、视频采样帧与音频则交给支持多模态的模型。',
    'text.f2t': '点任意回复上的扬声器即可朗读，',
    'text.f2d': '点“转写”则把音频附件变成可以直接用于聊天的文字稿。',
    'text.f3t': '重新打开应用会自动重新加载上次的模型，',
    'text.f3d': '顶部药丸始终显示当前加载的模型。',
    'text.soon': 'Agent Work 即将推出 —— 目前是占位模式，不会加载任何引擎。',
    'text.caption': '文枢台 —— 聊天、Markdown 回复、附件',
    'text.imgAlt': '文枢台聊天界面：模型选择器与附件按钮',
    'audio.kicker': '声创台 · 聆听与发声',
    'audio.title': '录音变文字，文字变语音。',
    'audio.body': '第二个原生引擎（audio.cpp）在设备端转写录音、朗读文本 —— 在声创台独立使用，也能通过聊天里的同一组快捷操作调用。',
    'audio.f1t': '转写一段录音，',
    'audio.f1d': '然后复制它，或直接送进聊天 —— 纯文本模型也能用。',
    'audio.f2t': '输入文字，点“朗读”，',
    'audio.f2d': '即可用 “alba” 英文音色读出来。',
    'audio.f3t': '语音模型包括',
    'audio.f3d': 'Moonshine（英文 ASR）、Parakeet-TDT（25 种欧盟语言）与 PocketTTS。',
    'audio.soon': 'Music 即将推出。当前为固定的 30 秒分段、录音最长 10 分钟，且尚不支持麦克风听写。',
    'audio.caption': '声创台 —— 转写录音，把文字读出来',
    'audio.imgAlt': '声创台语音界面：转写音频与朗读卡片',
    'visual.kicker': '视界台 · 生成图像',
    'visual.title': '图像在你聊天的地方生成',
    'visual.body': '第三个原生引擎（stable-diffusion.cpp）在你的 CPU 上把提示词变成图片 —— 不上传、不排队、不用账号。',
    'visual.f1t': '提示词 + 负面提示词，',
    'visual.f1d': '尺寸预设，以及有界的步数 / CFG / 采样器 / 种子控制。',
    'visual.f2t': '实时进度与取消，',
    'visual.f2d': '生成后存入聊天作为图片消息，或分享为 PNG。',
    'visual.f3t': 'Stable Diffusion v1.5',
    'visual.f3d': '以单个模型包下载（约 4.3 GB，CPU 上 512×512）。',
    'visual.soon': 'Video 即将推出。CPU 上每张图要花几分钟 —— 记得带上充电器。',
    'visual.caption': '视界台 —— 文生图，生成参数齐全',
    'visual.imgAlt': '视界台图像界面：提示词输入框与尺寸预设',
    'features.eyebrow': '一个地方，全都齐备',
    'features.title': '是工作站，不只是聊天框',
    'features.sub': '本地模型、本地文件、本地设置 —— 整个闭环都留在你的口袋里。',
    'feat.markdown.t': '流式 Markdown',
    'feat.markdown.d': '回复逐 token 流式输出并增量渲染 —— 只解析新增部分，长回答也不会卡顿或重复。',
    'feat.attach.t': '真正有用的附件',
    'feat.attach.d': '每条消息最多 5 个文件（单个 25 MB）。文本/代码提取进提示词，受支持的媒体直接交给多模态模型。',
    'feat.catalog.t': '可对比的模型目录',
    'feat.catalog.d': '可搜索、可筛选的模型卡片，大小、量化、能力和许可证一目了然。下载可断点续传，也可以导入你已有的任意 `.gguf`。',
    'feat.settings.t': '真正重要的设置',
    'feat.settings.d': '系统提示、temperature/top-P/top-K、回复长度、上下文大小与 CPU 线程数 —— 默认值开箱即用，想调再调。',
    'feat.theme.t': '浅色、深色与双语',
    'feat.theme.d': '系统、浅色或深色主题加动态取色，并可单独设置应用语言：跟随系统、English 或简体中文。',
    'feat.memory.t': '一次只驻留一个引擎',
    'feat.memory.d': '聊天、语音、图像引擎不会同时占满内存。选择会被记住并按需重新加载，中端手机也用得舒服。',
    'gs.eyebrow': '快速开始',
    'gs.title': '大约五分钟，进入离线状态',
    'gs.sub': '其中大部分时间在下载。下完之后，网络接口就一直空着。',
    'gs.s1t': '检查你的手机',
    'gs.s1d': 'Android 8.0+（API 26）、64 位 ARM（`arm64-v8a`）设备。不支持模拟器或 x86_64。第一个模型预留约 0.5 GB。',
    'gs.s2t': '下载并安装',
    'gs.s2d': '从<a href="https://github.com/LWWZH/EdgeMind/releases/latest">最新发布</a>下载 APK —— 可用 `SHA256SUMS.txt` 校验 —— 然后侧载安装。',
    'gs.s3t': '下载一个入门模型',
    'gs.s3d': '在 Wi-Fi 下打开“模型”。拿不准？Qwen3.5 0.8B（约 0.5 GB）最快上手；Qwen3.5 2B（约 1.3 GB）适合日常聊天。下载中断可续传。',
    'gs.s4t': '加载它',
    'gs.s4d': '点卡片上的“加载”。模型药丸始终显示已加载的模型，重新打开应用时会自动重载上次的模型。',
    'gs.s5t': '开始聊天 —— 全程离线',
    'gs.s5d': '发送、停止、重新生成、复制。回形针把文件附加到下一条消息；历史记录在时钟图标后面。',
    'models.eyebrow': '模型',
    'models.title': '按你真正空闲的内存选',
    'models.sub': '开放权重模型压缩到约四分之一大小（Q4_K_M，约 4-bit）。下载大小是磁盘占用；加载时还需为权重与对话缓存预留内存。',
    'models.pickLabel': '你能腾出多少内存？',
    'models.tier0': '任何现代手机',
    'models.tier1': '空闲几 GB',
    'models.tier2': '空闲约 6 GB',
    'models.tier3': '12 GB+ 旗舰机',
    'models.recFor0': '从这里开始',
    'models.recFor1': '日常使用',
    'models.recFor2': '追求更聪明的回复',
    'models.recFor3': '不计成本的最佳效果',
    'models.recDesc0': '第一次下载最快的选择（约 0.5–0.7 GB）—— 老手机或第一次上手都合适。',
    'models.recDesc1': '聊天、写作、问答的均衡起点（约 1.3–1.6 GB），速度与质量兼得。',
    'models.recDesc2': '更强的推理与更长的上下文（约 1.9–2.7 GB），需要约 6 GB 空闲内存。',
    'models.recDesc3': '旗舰级效果（约 5.7–7.1 GB），需要 12 GB 以上的内存机型。',
    'models.recRam0': '任何现代手机',
    'models.recRam1': '空闲几 GB 内存',
    'models.recRam2': '约 6 GB 空闲内存',
    'models.recRam3': '12 GB+ 内存旗舰',
    'models.statDownload': '下载大小',
    'models.statRam': '约需内存',
    'models.thGoal': '你的目标',
    'models.thStart': '推荐的入门模型',
    'models.thDownload': '下载大小',
    'models.thRam': '约需内存',
    'models.row1g': '先试试 / 老手机',
    'models.row1r': '任何现代手机',
    'models.row2g': '日常聊天',
    'models.row2r': '空闲几 GB 内存',
    'models.row3g': '回复更聪明',
    'models.row3r': '约 6 GB 空闲内存',
    'models.row4g': '效果上限',
    'models.row4r': '12 GB+ 内存旗舰',
    'models.note': '多模态模型（Qwen3.5、Gemma 4、Llama 3.2 11B Vision）可另下视觉投影器（约 0.2–1.9 GB）来查看照片与视频帧，支持时也能听音频。没有投影器则纯文本运行。也可以自带 `.gguf` 从存储导入。语音与图像模型（约 0.1–4.3 GB）与聊天模型同在一个目录。',
    'privacy.eyebrow': '隐私',
    'privacy.title': '隐私源于构造，而不只是政策',
    'privacy.sub': '没有要你信任的配套服务器，也没有会丢的账号。模型下载完成后，推理就在手机 CPU 上进行 —— 就这么简单。',
    'privacy.c1t': '设备端推理',
    'privacy.c1d': '聊天、转写、朗读与图像生成都在本地进行。无需登录，工作时也不会向外发数据。',
    'privacy.c2t': '数据留在原地',
    'privacy.c2d': '聊天、附件、设置与模型都存在设备上的应用存储里。在卡片上删除模型即可立刻释放空间。',
    'privacy.c3t': '网络只用于下载',
    'privacy.c3d': '模型文件来自各自的发布方（目录指向 Hugging Face）。之后便是完全离线，飞行模式也一样。',
    'privacy.note': '只加载你信任来源的模型文件 —— 每张模型卡都会注明许可证与来源。参见',
    'privacy.security': 'SECURITY.md',
    'limits.eyebrow': '先说清楚',
    'limits.title': '当前版本的真实边界',
    'limits.l1t': '仅支持 arm64 Android',
    'limits.l1d': '需要 Android 8.0+ 的物理 64 位 ARM 手机或平板 —— 没有 x86_64 版本，不支持模拟器。',
    'limits.l2t': '纯 CPU，速度因机型而异',
    'limits.l2d': '所有计算都由你的处理器承担；图像要花几分钟。换小一档模型会快很多。',
    'limits.l3t': '多模态需要模型 + 投影器',
    'limits.l3d': '否则媒体只会以简短的文字说明进入对话。PDF 是存储并用外部应用打开，绝不会偷偷塞进提示词。',
    'limits.l4t': '部分工作室还是占位',
    'limits.l4d': 'Agent Work、Music 与 Video 目前是“即将推出”；v0.2.0 已上线的是聊天、语音与图像。',
    'faq.eyebrow': '常见问题',
    'faq.title': '直截了当的回答',
    'faq.q1': '需要联网吗？',
    'faq.a1': '只有下载应用和模型时需要。之后全部离线运行，飞行模式没问题。下载中断可以续传；多 GB 的模型请用 Wi-Fi。',
    'faq.q2': '回复很慢、手机发热，这是正常的吗？',
    'faq.a2': '是的。设备端 AI 用的是你的 CPU，发热和耗电是代价。0.8B–2B 模型比 9B–12B 快得多；长线程可缩短，并在设置里权衡线程数。图像通常每张几分钟 —— 记得带充电器。',
    'faq.q3': '模型加载失败，或应用直接退出，怎么办？',
    'faq.a3': '加载时会预留权重加对话缓存的内存，空闲内存不足时大模型可能失败。关掉其他应用、卸载其他工作室的引擎（同时只驻留一个重型引擎）、减小上下文，或换个小模型。',
    'faq.q4': '能读 PDF、照片或录音吗？',
    'faq.a4': '文本/代码文件会提取进提示词。照片与视频采样帧需要多模态模型加其投影器；音频可被支持的模型直接听取，或转写后交给任何模型。PDF 只存储并用外部应用打开 —— 聊天会如实说明，而不猜测。',
    'faq.q5': '模拟器或 Intel/AMD 手机能用吗？',
    'faq.a5': '不支持。EdgeMind 只面向 `arm64-v8a` 的 Android 8.0+，需要物理的 64 位 ARM 手机或平板。',
    'faq.q6': '文件存在哪里，占多少空间？',
    'faq.a6': '存在设备上的应用存储中。每张模型卡都先标明大小：语音模型约 0.1–0.9 GB，图像模型约 4.3 GB，在聊天模型之外。在卡片上删除模型即可释放。',
    'faq.q7': '如何报告 Bug 或安全问题？',
    'faq.a7': '提交 Bug 报告时请带上手机型号、Android 与 EdgeMind 版本，以及涉及的工作室/模型/设置。安全问题请按 SECURITY.md 处理，不要发公开 Issue。',
    'dev.eyebrow': '开发者',
    'dev.title': '开源，构建于锁定的引擎之上',
    'dev.sub': 'EdgeMind 代码采用 MIT 许可证。原生引擎由锁定的子模块构建 —— llama.cpp、audio.cpp、stable-diffusion.cpp 各自保留许可证 —— 且各引擎独立成库。',
    'dev.copy': '复制',
    'dev.copied': '已复制',
    'dev.copyFail': '复制失败，请手动选中',
    'dev.note': '要求：JDK 25 与 Gradle Wrapper、Android Studio（NDK/CMake）以及锁定的 SDK 组件。完整说明、签名与发布流程都在仓库里。',
    'dev.contributing': '贡献指南',
    'dev.agents': 'AGENTS.md',
    'cta.title': '你的 AI，<span class="accent">完全在手机上运行。</span>',
    'cta.sub': '下载 EdgeMind，选一个入门模型，然后把网络收起来。聊天、语音、图像 —— 全都在本地。',
    'cta.download': '下载 EdgeMind Android 版',
    'cta.github': '在 GitHub 查看',
    'cta.meta': '免费开源（MIT）· Android 8.0+ · arm64-v8a · 每个版本都附 SHA256SUMS.txt 供校验',
    'footer.tagline': 'Android 设备端 AI 工作站。聊天、转写、朗读、生成图像 —— 离线、无需账号、没有云端。',
    'footer.product': '产品',
    'footer.project': '项目',
    'footer.legal': '法律',
    'footer.getStarted': '快速开始',
    'footer.github': 'GitHub 仓库',
    'footer.releases': '最新版本',
    'footer.bug': '报告 Bug',
    'footer.contributing': '参与贡献',
    'footer.license': 'MIT 许可证（代码）',
    'footer.security': '安全政策',
    'footer.changelog': '更新日志',
    'footer.v020': 'v0.2.0',
    'footer.credits': '代码 MIT。llama.cpp（MIT）、audio.cpp（Apache-2.0）、stable-diffusion.cpp（MIT）。下载的模型保留发布方的许可证 —— 请查看每张模型卡。'
  };

  var TIERS = {
    en: [
      { name: 'Qwen3.5 0.8B · MiniCPM5 1B', size: '~0.5–0.7 GB' },
      { name: 'Qwen3.5 2B · MiniCPM5 2B', size: '~1.3–1.6 GB' },
      { name: 'Qwen3.5 4B · SmolLM3 3B · Llama 3.2 3B', size: '~1.9–2.7 GB' },
      { name: 'Qwen3.5 9B · Gemma 4 12B · Llama 3.2 11B Vision', size: '~5.7–7.1 GB' }
    ],
    'zh-CN': [
      { name: 'Qwen3.5 0.8B · MiniCPM5 1B', size: '约 0.5–0.7 GB' },
      { name: 'Qwen3.5 2B · MiniCPM5 2B', size: '约 1.3–1.6 GB' },
      { name: 'Qwen3.5 4B · SmolLM3 3B · Llama 3.2 3B', size: '约 1.9–2.7 GB' },
      { name: 'Qwen3.5 9B · Gemma 4 12B · Llama 3.2 11B Vision', size: '约 5.7–7.1 GB' }
    ]
  };

  var en = { text: {}, html: {}, alt: {}, aria: {}, content: {}, title: document.title };
  document.querySelectorAll('[data-i18n]').forEach(function (el) { en.text[el.dataset.i18n] = el.textContent; });
  document.querySelectorAll('[data-i18n-html]').forEach(function (el) { en.html[el.dataset.i18nHtml] = el.innerHTML; });
  document.querySelectorAll('[data-i18n-alt]').forEach(function (el) { en.alt[el.dataset.i18nAlt] = el.alt; });
  document.querySelectorAll('[data-i18n-aria]').forEach(function (el) { en.aria[el.dataset.i18nAria] = el.getAttribute('aria-label'); });
  document.querySelectorAll('[data-i18n-content]').forEach(function (el) { en.content[el.dataset.i18nContent] = el.getAttribute('content'); });

  var currentLang = 'en';
  var currentTier = 0;

  function t(key) { return currentLang === 'zh-CN' ? (ZH[key] || en.text[key] || key) : (en.text[key] || key); }

  var TIER_TEXT = {
    en: [
      { label: 'Start here', desc: 'The fastest first download (~0.5–0.7 GB) — ideal on an older phone or your very first run.', ram: 'Any modern phone' },
      { label: 'Everyday chat', desc: 'The balanced starting point for chat, writing, and Q&A (~1.3–1.6 GB) — speed and quality together.', ram: 'A few GB free RAM' },
      { label: 'Smarter replies', desc: 'Stronger reasoning and longer context (~1.9–2.7 GB), needing roughly 6 GB of free RAM.', ram: '~6 GB free RAM' },
      { label: 'Best effort', desc: 'Flagship quality (~5.7–7.1 GB) for phones with 12 GB+ of RAM to spare.', ram: '12 GB+ RAM flagships' }
    ],
    'zh-CN': TIERS['zh-CN'].map(function (_, i) {
      return { label: ZH['models.recFor' + i], desc: ZH['models.recDesc' + i], ram: ZH['models.recRam' + i] };
    })
  };

  function renderTier() {
    var tiers = TIERS[currentLang] || TIERS.en;
    var copy = (TIER_TEXT[currentLang] || TIER_TEXT.en)[currentTier];
    var set = function (id, value) { var el = document.getElementById(id); if (el) el.textContent = value; };
    set('rec-for', copy.label);
    set('rec-name', tiers[currentTier].name);
    set('rec-desc', copy.desc);
    set('rec-size', tiers[currentTier].size);
    set('rec-ram', copy.ram);
    var tier = currentTier;
    document.querySelectorAll('.picker-btn').forEach(function (btn) {
      var active = Number(btn.dataset.tier) === tier;
      btn.classList.toggle('is-active', active);
      btn.setAttribute('aria-pressed', String(active));
    });
  }

  function applyLang(lang) {
    currentLang = lang === 'zh-CN' ? 'zh-CN' : 'en';
    var zh = currentLang === 'zh-CN';
    document.documentElement.lang = zh ? 'zh-CN' : 'en';
    document.title = zh ? (ZH['meta.title'] || en.title) : en.title;
    document.querySelectorAll('[data-i18n]').forEach(function (el) {
      var k = el.dataset.i18n;
      el.textContent = zh ? (ZH[k] ?? en.text[k]) : en.text[k];
    });
    document.querySelectorAll('[data-i18n-html]').forEach(function (el) {
      var k = el.dataset.i18nHtml;
      el.innerHTML = zh ? (ZH[k] ?? en.html[k]) : en.html[k];
    });
    document.querySelectorAll('[data-i18n-alt]').forEach(function (el) {
      var k = el.dataset.i18nAlt;
      el.alt = zh ? (ZH[k] ?? en.alt[k]) : en.alt[k];
    });
    document.querySelectorAll('[data-i18n-aria]').forEach(function (el) {
      var k = el.dataset.i18nAria;
      el.setAttribute('aria-label', zh ? (ZH[k] ?? en.aria[k]) : en.aria[k]);
    });
    document.querySelectorAll('[data-i18n-content]').forEach(function (el) {
      var k = el.dataset.i18nContent;
      el.setAttribute('content', zh ? (ZH[k] ?? en.content[k]) : en.content[k]);
    });
    var hero = document.getElementById('hero-image');
    if (hero) hero.src = zh ? 'readme/app-ui.zh-CN.svg' : 'readme/app-ui.svg';
    document.querySelectorAll('.lang-btn').forEach(function (btn) {
      var active = btn.dataset.lang === currentLang;
      btn.setAttribute('aria-pressed', String(active));
    });
    try {
      localStorage.setItem('edgemind-lang', currentLang);
      var url = new URL(window.location.href);
      url.searchParams.set('lang', currentLang);
      history.replaceState(null, '', url.toString());
    } catch (e) { /* private mode — language still applies for this view */ }
    renderTier();
  }

  function pickInitialLang() {
    try {
      var q = new URLSearchParams(window.location.search).get('lang');
      if (q === 'zh-CN' || q === 'zh') return 'zh-CN';
      if (q === 'en') return 'en';
      var saved = localStorage.getItem('edgemind-lang');
      if (saved === 'zh-CN' || saved === 'en') return saved;
    } catch (e) { /* fall through */ }
    return /^zh/i.test(navigator.language || '') ? 'zh-CN' : 'en';
  }

  document.querySelectorAll('.lang-btn').forEach(function (btn) {
    btn.addEventListener('click', function () { applyLang(btn.dataset.lang); });
  });
  applyLang(pickInitialLang());

  /* ---------------- Model picker ---------------- */
  document.querySelectorAll('.picker-btn').forEach(function (btn) {
    btn.addEventListener('click', function () {
      currentTier = Number(btn.dataset.tier) || 0;
      renderTier();
    });
  });

  /* ---------------- Studio tabs ---------------- */
  var tabs = Array.prototype.slice.call(document.querySelectorAll('[role="tab"]'));
  function activateTab(tab, focus) {
    tabs.forEach(function (t) {
      var selected = t === tab;
      t.setAttribute('aria-selected', String(selected));
      t.tabIndex = selected ? 0 : -1;
      t.classList.toggle('is-active', selected);
      var panel = document.getElementById(t.getAttribute('aria-controls'));
      if (panel) panel.hidden = !selected;
    });
    if (focus) tab.focus();
  }
  tabs.forEach(function (tab, i) {
    tab.addEventListener('click', function () { activateTab(tab, false); });
    tab.addEventListener('keydown', function (e) {
      var j = null;
      if (e.key === 'ArrowRight') j = (i + 1) % tabs.length;
      else if (e.key === 'ArrowLeft') j = (i - 1 + tabs.length) % tabs.length;
      else if (e.key === 'Home') j = 0;
      else if (e.key === 'End') j = tabs.length - 1;
      if (j !== null) { e.preventDefault(); activateTab(tabs[j], true); }
    });
  });

  /* ---------------- Mobile nav ---------------- */
  var navToggle = document.getElementById('nav-toggle');
  var siteNav = document.getElementById('site-nav');
  function closeNav() {
    if (!siteNav) return;
    siteNav.classList.remove('is-open');
    navToggle.setAttribute('aria-expanded', 'false');
  }
  if (navToggle && siteNav) {
    navToggle.addEventListener('click', function () {
      var open = siteNav.classList.toggle('is-open');
      navToggle.setAttribute('aria-expanded', String(open));
    });
    siteNav.querySelectorAll('a').forEach(function (a) { a.addEventListener('click', closeNav); });
    document.addEventListener('keydown', function (e) {
      if (e.key === 'Escape' && siteNav.classList.contains('is-open')) { closeNav(); navToggle.focus(); }
    });
    window.matchMedia('(min-width: 881px)').addEventListener('change', function (e) { if (e.matches) closeNav(); });
  }

  /* ---------------- Header shadow on scroll ---------------- */
  var header = document.getElementById('site-header');
  function onScroll() { if (header) header.classList.toggle('is-scrolled', window.scrollY > 8); }
  window.addEventListener('scroll', onScroll, { passive: true });
  onScroll();

  /* ---------------- Reveal on scroll ---------------- */
  var revealEls = document.querySelectorAll('.reveal');
  var reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (reduced || !('IntersectionObserver' in window)) {
    revealEls.forEach(function (el) { el.classList.add('is-visible'); });
  } else {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (entry.isIntersecting) { entry.target.classList.add('is-visible'); io.unobserve(entry.target); }
      });
    }, { threshold: 0.1, rootMargin: '0px 0px -40px 0px' });
    revealEls.forEach(function (el) { io.observe(el); });
  }

  /* ---------------- Copy build commands ---------------- */
  var copyBtn = document.getElementById('copy-btn');
  var copyLabel = document.getElementById('copy-label');
  var codeEl = document.getElementById('build-code');
  if (copyBtn && codeEl) {
    var revertTimer = null;
    copyBtn.addEventListener('click', function () {
      var text = codeEl.textContent;
      function done(ok) {
        copyLabel.textContent = ok
          ? (currentLang === 'zh-CN' ? ZH['dev.copied'] : 'Copied')
          : (currentLang === 'zh-CN' ? ZH['dev.copyFail'] : 'Copy failed — select manually');
        clearTimeout(revertTimer);
        revertTimer = setTimeout(function () { copyLabel.textContent = t('dev.copy'); }, 2200);
      }
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(function () { done(true); }, function () { done(false); });
      } else {
        var ta = document.createElement('textarea');
        ta.value = text; ta.style.position = 'fixed'; ta.style.opacity = '0';
        document.body.appendChild(ta); ta.select();
        var ok = false;
        try { ok = document.execCommand('copy'); } catch (e) { ok = false; }
        document.body.removeChild(ta);
        done(ok);
      }
    });
  }

  /* ---------------- Footer year ---------------- */
  var yearEl = document.getElementById('year');
  if (yearEl) yearEl.textContent = String(new Date().getFullYear());
})();
