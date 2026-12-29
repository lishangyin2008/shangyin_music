# 0.13.0 正式版验收记录（路线 B：Compose + Media3）

2026-12-29 · `versionCode 27` · `studio.flow.music` · Android 9 起 · 目标 API 35

- **云端 Gradle 组装与纯 Java 回归（`ci/v130-gradle`，Run `52460844864`）**：
  - `PASS 1001 assertions including five viewports`
  - `PASS PlaybackMetricsTest 136 checks`
  - `PASS crossfade bounds and constant power, 0–12s`
  - `SegmentCacheTest: 601 checks passed (synthetic byte streams)`
  - `ResolverTest passed 32 checks including 200 rapid cancellations`
  - `PASS V120Test 61 checks`
  - `:app:assembleRelease`（Gradle 8.9 + AGP 8.7.3 + Kotlin 2.0.21 + Compose BOM `2025.01.00` + Media3 `1.5.1`）编译成功。
- **正式签名与包校验**：`unsigned.apk` SHA-256 `941198bdc2a3c840ca4327864bedc255a8a7e6607b7fdf01d086e3cd47cac290` 核对一致；`apksigner.jar verify --verbose --print-certs` 通过（APK Signature Scheme v3 `true`，证书 `CN=ShangyinMusic, O=Shangyin Studio`，SHA-256 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`）；ZIP CRC、`classes.dex`、`ZIP_STORED` 音频与字节一致全部通过。
- **安装包体积说明**：`downloads/Flow-0.13.0.apk` 为 `56,168,236` 字节（`53.6 MiB`），系未开启 R8 混淆且全量引入 `material-icons-extended` 所致，后续可专项瘦身。
- **模拟器回归**：`tools/smoke-api28.sh` 已升级为 10 步签名覆盖升级链（`0.8.0 → … → 0.12.0 → 0.13.0`）并验证 `media_session` 播放状态与 Compose 界面零崩溃；`tools/smoke-glass.sh` 已切换至 Android 15 Compose 界面冒烟检查（不再依赖旧版 Canvas `AGSL ready` 日志与 `CheckGlass` 旧坐标）。待本分支 push 触发 `Build & Verify Flow` CI 结果核验。
- **待真机与授权账号实测**：三星 S23 Ultra 120Hz 下实时封面模糊帧时间与功耗、独立黑胶唱片唱臂过渡与 3D 专辑架手势体验、网易云/QQ 真实账号扫码登录与歌曲/歌单/歌手融合页加载、`0.12.0 → 0.13.0` 真机覆盖升级与数据保留、`Media3Engine` 后续切换实测。

---

# 0.12.0 正式版验收记录

2026-12-29 · `versionCode 26` · `studio.flow.music` · Android 9 起 · 目标 API 35

- **桌面回归与组装 CI（`ci/v120-assemble`，Run `52455103912`）**：
  - `PASS 1001 assertions including five viewports`（覆盖新版精简设置页、歌手融合页、`SoundPanel` 旁路/余量/交叉馈送控件与五种视口）
  - `PASS V120Test 61 checks`（词组/港台繁简/新字体归一含 `倫→伦`、撤销误合并与疑似匹配队列、`copyForMigration` 副本隔离、歌手合并与单/双边介绍优先级与曲目去重、TTML 逐字与翻译与畸形防护、RBJ Biquad Peak/LowShelf/HighShelf 幅频响应精度、AutoEq `.txt` 解析、旁路/余量/交叉馈送边界、`PerceptualPalette` 明度约束）
  - `PASS PlaybackMetricsTest 136 checks`
  - `PASS crossfade bounds and constant power, 0–12s`
  - `SegmentCacheTest: 601 checks passed (synthetic byte streams)`
  - `ResolverTest passed 32 checks including 200 rapid cancellations`
- **视觉截图逐页审查**：已拉取并审查新版 `home`、`library`、`playlists`、`search`、`settings`、`sound`、`downloads`、`playing` 共 8 页渲染图，确认无重叠裁切、设置页玻璃分段胶囊与歌单页「我的专辑 / 听歌日历」快捷栏排版清爽，并修正了「听歌日历」标准日历图标。
- **正式签名与包校验**：`unsigned.apk` SHA-256 `45e61bf02222346774cd3bfacb6cd0f9f1ee01d4a1dd39597faaa03f199d9524` 核对一致；`apksigner.jar verify` 通过（APK Signature Scheme v3 `true`，证书 SHA-256 等于 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`）；ZIP CRC、`classes.dex`、`ZIP_STORED` 音频与字节一致、二进制 `AndroidManifest.xml`（`studio.flow.music` / `0.12.0`，无 `preview` 泄漏）全部通过。
- **待真机与授权账号实测**：双平台歌手检索/详情/简介接口实网响应、TTML 歌词实网源、S23 Ultra 高刷下 SDF AGSL 着色器帧耗时与功耗、AutoEq 预设文件选择与听感、蓝牙/USB DAC 交叉淡化与热插拔、以及 `0.9.8` vs `0.12.0` 30 次冷热启动基准。

---

# 0.9.8 正式版验收记录

2026-12-29 · `versionCode 25` · `studio.flow.music` · Android 9 起 · 目标 API 35

- **桌面回归与组装 CI（`ci/android-098-assemble`，Run `52447906579`）**：
  - `PASS 1000 assertions including five viewports`（较 GPT 基线 `955` 新增 45 项 G1 下载任务队列断言：覆盖 `350×660` / `412×892` / `490×940`、空/单项/混合 6 状态/400 项、长中英文标题、进度 `0/62/100`、多冒号 ID、`Studio.at` 中心命中、顶部/底部裁剪、滚至第 400 项及「移除记录」文案）
  - `PASS PlaybackMetricsTest 136 checks`
  - `PASS crossfade bounds and constant power, 0–12s`
  - `SegmentCacheTest: 601 checks passed (synthetic byte streams)`
  - `ResolverTest passed 32 checks including 200 rapid cancellations`
- **正式签名与包校验**：`unsigned.apk` SHA-256 `2ddd7e8b78e85b889080c7a7424051b2c77474753ad10bbd8b16793dc60c3cc7` 一致；`apksigner.jar verify` 通过（APK Signature Scheme v3 `true`，证书 SHA-256 等于 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`）；ZIP CRC、`classes.dex`、`ZIP_STORED` 音频与字节一致、4 字节对齐、二进制 `AndroidManifest.xml`（`studio.flow.music` / `0.9.8`，无 `preview` 泄漏）全部通过。
- **模拟器升级链与 Android 15 回归**：由 `feat/v098-release` CI（`Build & Verify Flow`）执行八级覆盖升级（`0.8.0 → 0.8.2 → 0.8.3 → 0.9.0 → 0.9.2 → 0.9.6 → 0.9.6.1 → 0.9.7 → 0.9.8`）及 Android 15 验收。
- **待真机与授权账号实测**：S23 Ultra 同设备同网络对比 `0.9.7` 与 `0.9.8` 各 30 次冷启动/热缓存/预载切歌耗时与流量、弱网断连与无 Range 回退、蓝牙/USB DAC 交叉淡化与热插拔、真实网易云自建歌单写回接口。

---

# 0.9.6.1 正式版验收记录

2026-12-29 · `versionCode 23` · `studio.flow.music` · Android 9 起 · 目标 API 35

- `unsigned.apk`（Run `52335529078`）SHA-256 核对一致：`0dc97f317f529fd68c8add01a0ce9c2997d7562ca4ad1fc70352dae5f0de1bcf`。
- 官方 `apksigner.jar verify --verbose --print-certs` 通过：APK Signature Scheme v3 `true`，证书 `CN=ShangyinMusic, O=Shangyin Studio`，SHA-256 严格等于 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`。
- 产物 `downloads/Flow-0.9.6.1.apk`：`8,725,856` 字节（`8.3 MiB`），SHA-256 `efcd7bb905ea23f13aab9628330af3b27d2d138441b981a6d30bc012f5f788ac`。
- Python 包校验通过：ZIP CRC、`classes.dex`、`ZIP_STORED` 音频资源与字节一致性、4 字节对齐、二进制 `AndroidManifest.xml`（`studio.flow.music` / `0.9.6.1`，无 `preview` 泄漏）。
- 模拟器升级链（`0.8.0 → 0.8.2 → 0.8.3 → 0.9.0 → 0.9.2 → 0.9.6 → 0.9.6.1`）与 Android 15 回归由 `feat/v0961-release` CI（`Build & Verify Flow`）验证；真机 S23 Ultra 120 Hz 与网易云真实写回接口权限/返回码仍待实机实测。

---

# `feat/v097-playlist-merge` 验证记录

2026-12-28 · 分支 `feat/v097-playlist-merge`（基线 `0.9.6` / `b08c47a`）

- 新增单测断言于 `tests/EvolutionTest.java`：覆盖 `PlaylistMix.addAll` 计数、`crossMerged` 双源合并、`likelyCount` 疑似同曲提醒、CSV RFC-4180 转义、`neteaseIds()` 提取、`applyPlannedSongs` 防覆盖保护、`Library.dedupePlaylist` 歌单内去重及 `playlistView` 的 `syncLocal` 入口。
- Android 编译、全部桌面 Java 断言及模拟器回归由 GitHub Actions `Build & Verify Flow` 执行验证。
- 待真实账号验证：网易云自建歌单写回 API（`/api/playlist/manipulate/tracks`）实盘响应、大于 100 歌单账号分页拉取与千首大歌单 `gzip` 解析耗时。

---

# 0.9.6 正式版验收记录

2026-12-28 · `versionCode 22` · `studio.flow.music` · Android 9 起 · 目标 API 35

## 签名与包完整性检查

- `unsigned.apk`（来自 GitHub Actions Run `52313646975`）SHA-256 核对一致：`e5108fcdb134f452e2bbff75f0bdb8ed4408fe94b32ea532add41ea06163e8db`。
- 官方 `apksigner.jar verify --verbose --print-certs` 通过：APK Signature Scheme v3 `true`（与 `Flow-0.9.2.apk` 签名方案一致），`Signer #1 certificate DN: CN=ShangyinMusic, O=Shangyin Studio`，证书 SHA-256 严格等于 `tools/release-cert.sha256`（`21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`）。
- 产物 `downloads/Flow-0.9.6.apk`：`8,705,376` 字节（`8.3 MiB`），SHA-256 `aed1622bd987c35cbdb6473f66cdae2c6a755dc3cf916b93b6241d4e86ce7aff`。
- Python 包校验通过：ZIP CRC 完好、包含 `classes.dex`、`s0.mp3`–`s3.mp3` 为 `ZIP_STORED` 且与源码资源字节一致、所有未压缩条目 4 字节对齐、二进制 `AndroidManifest.xml` 确认为 `studio.flow.music` / `0.9.6`（无 `preview` 包名泄漏）。
- 模拟器升级链与 Android 15 回归由 `feat/v096-release` CI（`Build & Verify Flow`）执行验证；真机 S23 Ultra 120 Hz 帧率、真实双平台弱网首声耗时及 USB DAC 输出仍待实机验收。

---

# 0.9.0-pc 桌面版验收记录

2026-12-28 · Windows 10/11 · Node.js v24.18.0（零外部依赖） · Edge `--app`

## 已验证项目

- **静态与语法检查**：`node --check` 校验 `server.mjs`、`public/lyrics.js`、`public/audio.js`、`public/app.js` 全部通过；核对 `app.js` 引用的 95 个 DOM ID 全部存在于 `index.html`；CSS 花括号成对匹配（446 对）。
- **歌词解析单测**：验证 `[offset:500]`、双时间戳、`tlyric` 偏移继承对齐、`<mm:ss.xx>` 逐字时间解析与 4 套内置 `guide()` 引导词全部通过。
- **后端集成测试（隔离临时 `SHANGYIN_DATA_DIR`）**：
  - `/api/health`、`/api/state`、`/api/backup/export`（`schema: 1`）、`/assets/covers.png`、`/assets/app-icon.png` 返回 `200`；`/assets/s0.mp3` `Range` 返回 `206`；首页响应含 `script-src 'self'` CSP 且已完成令牌替换。
  - 无 `X-Shangyin-Token` 的 `POST /api/state` 返回 `403`；非白名单封面白名单域名请求返回 `403`。
  - `/api/local/upload` 上传本地 MP3 后 `/local/*` `Range` 返回 `206`；`/api/export/device` 首次复制 `copied=1`，二次执行自动跳过 `skipped=1`。
  - `/api/backup/import` 兼容合并 Android `schema: 1` 备份（新增条目 1、合并歌单 1）。
  - 切换 `globalSourceOrder=3`（仅本地离线）后，`/api/search` 返回 `offline: true`，`/api/stream` 返回 `403`。
- **浏览器初检（重启前 `1360×860`）与修复**：
  - 首屏加载全部资源 `200`/`206` 无网络报错，三栏布局与底部悬浮坞无横向溢出，焦点卡 `›` 切换可环回。
  - 根据初检发现并修复三处真实问题：① 焦点卡高度溢出遮挡 `.deck-dots`（改为固定 `deck-stage: 244px` + `deck-card: 234px` 且提升指示点层级）；② 首页单张专辑在双列网格留空（新增 `.is-single` 横向卡片布局）；③ 移除全屏 SVG `feTurbulence` 与 `blur(110px)` 及内层重复 `backdrop-filter`（改为纯径向渐变光晕 + 合理 `22–28px` 毛玻璃，消除软件渲染器卡顿与空截图）。

- **扫码登录验证（2026-12-28 补充）**：
  - `desktop/public/qr.js` 通过 ISO/IEC 18004 Reed-Solomon 校验向量（10 字节纠错码完全匹配）及 Version 4（33×33）定位角/时序线/暗点/SVG 输出校验。
  - 隔离目录启动后端实测 `/api/auth/qr/start` 与 `/api/auth/qr/poll`：网易云（`waiting`）、QQ 扫码（PNG data URI，`waiting`）、微信扫码（JPEG data URI，62339 B）、无 CSRF 令牌 `403` 及离线模式 `403` 全部通过。
  - 待用户本机实测：手机端扫码确认 → Cookie 落盘 → 昵称校验与自动同步外部歌单（尤其需实测 QQ 扫码 `check_sig` / OAuth 换取 `qqmusic_key` 与微信扫码 `wx_code` 换取 `musickey`）。

## 待人工实机复核

- 由于中途服务端重启后内置浏览器工具不再返回截图与 DOM HUD，本次未能完成修复后的截图复验、`正在播放` 展开/歌词浏览虚线/沉浸模式、唱片架抽碟动画、EQ 抽屉、设置与 `+` Bento 抽屉以及 `960×720` 窄屏视觉巡检。请在 Windows 本机双击 [ShangyinMusic.vbs](../desktop/ShangyinMusic.vbs) 实际体验验收。
- 真实网易云 / QQ 音乐 Cookie 登录、歌单同步、在线无损直链播放、离线缓存下载队列与外接 U 盘 / MP3 随身听目录复制仍需用户本机授权账号与实体设备实测。

---

# 0.9.0 验收记录

2026-12-28 · versionCode 16 · Android 9 起 · 目标 API 35

## 本地验证

- `bash tools/render.sh 2` 通过 793 项断言，覆盖五种手机视口。新增底栏定位、反向甩动、拖动取消、唱片展开与回收、首页命中区、旧歌词兼容、逐字时间和异常偏移测试。
- `bash tools/release.sh` 和 `python3 tools/readme_apk.py --check` 验证通过。正式证书 SHA-256 为 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`。
- `bash tools/benchmark.sh` 在 2181 首的固定等待模拟中复测，串行中位数 543 ms，三批并行 186 ms。只统计首批后的任务调度和模拟等待，未访问平台。
- 18 秒、60 fps 的无声演示使用 Java2D 模拟折射，照片和听歌记录为展示数据。移动设备用独立的 Android 渲染路径。

## 模拟器回归 · 0.9.0

[正式签名候选包与自动化记录](https://github.com/lishangyin2008/shangyin_music/actions/runs/52201608598)。两个模拟器均使用仓库内正式 APK，无用户账号。

- Android 9 从 0.8.0 依次覆盖安装 0.8.2、0.8.3、0.9.0。包身份与收藏保留，媒体会话确认进入播放状态，收藏专辑后从第二首播放。另检查菜单、设置和日历截图。
- Android 15 的加速画布成功创建 AGSL 效果。检查从首页横拖至资料库、从底部展开播放器、下滑返回资料库、再切回首页的四次画面变化。首次测试曾被系统设置程序弹窗打断，已在脚本中加入首屏图像就绪检查。824 × 1784、320 dpi 下横拖选中资料库和直接点按的画面一致，单独注入按下、移动和抬起事件也能看到选中区在中途跟手。模拟器使用 SwiftShader，未测物理 GPU 帧率。
- 待排查的边界情况包括在 412 × 892、160 dpi 下，从 x=66 或 68 向右拖动曾停留在首页，点按能进入资料库。独立触摸事件回放未复现。通过的配置也改变了起点和手势时间，仍需在真机检验靠近屏幕边缘时与系统返回手势的冲突。

<p>
<img src="ui/v090-android15-home.png" width="34%" alt="Android 15 模拟器首页">
<img src="ui/v090-android9-sleeve.png" width="39%" alt="Android 9 模拟器唱片架">
</p>

## 真机待验

S23 Ultra 需核查 120 Hz 帧耗时与长时间功耗、玻璃在浅色封面下的可读性、回弹和触觉、沉浸歌词唤醒、长歌单首次加载与封面闪烁、登录账号的可播率和缓存，以及 USB DAC 实际输出。Android 12 的模糊回退也需单独抽查。

# 0.8.3 验收记录

2026-12-28 · versionCode 15 · [候选包与自动化运行](https://github.com/lishangyin2008/shangyin_music/actions/runs/52191191885)

## 本地构建与桌面回归

- `bash tools/render.sh 2` 通过 731 项断言，包含五种手机视口。新增分批乱序返回、缺页、离线后重连、单独撤销、展开专辑、最后一首选曲、减少动态效果及重试入口测试。
- Java 8 源码和编译目标，Android SDK 35，最低 API 28。发布脚本检查包名、权限、证书、对齐、资源和版本。正式签名证书 SHA-256 为 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`。
- 16 秒、60 帧每秒无声演示和 README 截图来自桌面渲染。专辑及日期数据用于展示布局。

## 分批读取实验

执行 `bash tools/benchmark.sh`。模拟 2181 首，首批 64 首已就绪，后续每批最多 120 首，每批固定等待 30 毫秒，共 18 批。预热后分别运行七次，校验发布顺序及总数。

| 调度 | 第一轮中位数 | 复测中位数 |
| --- | ---: | ---: |
| 串行 | 543 ms | 542 ms |
| 最多三批并行 | 186 ms | 185 ms |

以上只计首批之后的模拟等待和任务调度，未连接音乐平台。实际响应还受登录状态、传输、平台限流与设备负载影响。

## 需要 S23 Ultra 和授权账号验证

在同一歌单下分别记录冷启动及重复进入时首屏出现、可播放、歌词首显、歌单完整载入的时间。核查 QQ 我喜欢、推荐、网易云可播放率、封面回退、断网缓存、沉浸歌词、120 Hz 帧时间、USB DAC 与系统回退。未在模拟器中测量以上项目。

## Android 9 模拟器

候选提交 `1434ef8` 的构建与升级任务全部通过。空白 x86_64 模拟器使用 412 × 892、160 dpi。

1. 安装 0.8.0，收藏内置《海风来信》，再依次覆盖安装正式 0.8.2、0.8.3。首次安装时间与应用 UID 保持不变。初装、收藏、两次升级后，迷你播放器爱心区域的红色采样点分别为 0、160、160、160。
2. 播放《海风来信》，在「音质与菜单」收藏当前专辑。点封套展开四首，选第二首《红色时差》。媒体会话确认曲名并报告 PLAYING，截图显示播放进度。可进入设置和听歌日历，崩溃缓冲区为空。
3. 本次只验证内置曲目。模拟器未输出音频，未连接真实音乐账号和 USB 声卡。CI 另外生成的临时签名预览 APK 不用于安装升级。

<img src="ui/v083-android9-sleeve.png" width="320" alt="Android 9 模拟器展开专辑后的实测截图">

---

# 0.8.2 验收记录

2026-12-28 · 版本号 14 · 原发布证书 SHA-256 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`。

## 工作区实测

- Java 8 源码和目标，SDK 35，D8 最低 API 28。桌面渲染通过 649 项断言，覆盖五个宽高组合。新增模拟 2181 首歌单首尾热区、点歌与菜单分离、离线删除、队列拖动入口、跨午夜累计和短试听过滤。此测试没有访问个人账号或计量网速。
- 1 万条模拟曲目微基准，重复筛选中位 184 ns，改变检索条件中位 1.50 ms，已有 ID 查找中位 109 ns。仅限本次桌面 JVM 的方法计时，不能推导手机帧率。
- 本地正式包通过证书、包名、版本、权限、对齐、资源及 README 检查。摘要及大小见 [同步记录](../SYNC.md)。

## Android 9 与 S23 Ultra

[候选分支 Actions 运行 52187546338](https://github.com/lishangyin2008/shangyin_music/actions/runs/52187546338) 的构建和升级两项通过。Android 9 模拟器使用 x86_64、412 × 892、160 dpi，在 0.8.0 正式包中收藏《海风来信》，用 `adb install -r` 覆盖为 0.8.2 正式包。

- 首次安装时间和应用 UID 保持不变。检查初装、收藏、升级三张截图，迷你播放器心形区域的红色采样点数依次为 0、160、160。验证了这一首内置曲目的收藏状态。
- 启动并播放《海风来信》，应用媒体会话报告 PLAYING，截图可见播放进度及「音质与菜单」，应用崩溃缓冲区无记录。模拟器没有音频输出，未测听感或平台内容。
- 首轮冒烟测试曾误点底部导航，已按实际显示位置更正坐标并用三张截图自动核对。设置及日历的补充截图仅用于人工检查。

S23 Ultra 待验收项目包括资料库和收藏保留、网易云完整可播率、QQ 喜欢及首页推荐、封面冷热加载与闪烁、歌词首显、断网缓存播放、暂停重试、2.2 秒沉浸、关闭回弹、系统 120 Hz 帧时间、USB DAC 实际输出及插拔。需要真实设备与平台账号。未把 CI 预览包当成正式包。

---

# 0.8.1 候选验收记录（`feat/v081`）

2026-12-27　·　基线 [0.8.0](https://github.com/lishangyin2008/shangyin_music/commit/6f5877243756712be9ed9c7590f2b9979024f543)　·　版本号 13　·　分支 `feat/v081`

- GitHub Actions Run `52093035987`（提交 `60fd1670c948ab56b81e8ada24cd99e7f34e773a`）构建并校验通过。
- `bash tools/render.sh 2` 通过 **599 项断言**（新增关闭回弹曲线下冲与稳态收敛、负回弹底栏缓冲、播放菜单三项快捷入口、歌词拖拽目标时间指示线与「回到当前」、沉浸全屏歌词点击唤醒、412×892 听感面板 5 个开关完整可见无裁切回归）。
- `tools/check-apk.sh` 通过：`package: name='studio.flow.music' versionCode='13' versionName='0.8.1'`，`minSdkVersion='28'`，`targetSdkVersion='35'`，APK 大小 `8,594,784` 字节，SHA-256 `5847eda6ecec6df057b26d6ffa9aa96225e28e10879295049b5b87fd978199b5`。
- 签名说明：CI 未配置 `0.8.0` 正式私钥 Secrets，本次产物使用 `CN=Flow Preview` 临时测试签名（`b88ca8dc...`），**未覆盖** `main` 分支 `downloads/Flow-0.8.0.apk` 与 `README.md` 正式入口。
- 视觉逐图审查完成（`home`、`playing`、`lyrics`、`lyrics-guide`、`lyrics-zen`、`quality`、`sound`、`online-action`、`playlists`、`settings`、`landscape`）：已消除封面下方纯黑硬边矩形及小封面下巴残留；弹层从初稿 70%/80% 调优至厚磨砂玻璃（`0xde/0xed`），消除背景文字重影并加大 `onlineAction` 分组间距。
- 待真机验收：网易云在线播放（恢复 `User-Agent`/`Referer` + 快速单档解析 + `online_stream_` 本地缓冲回退）、自动封面加载（`CoverLoader` 内存/磁盘 LRU）、播放菜单一键离线缓存（`StreamCache`）、4.2 秒无操作沉浸全屏歌词切换手感、关闭播放页回弹手感、S23 Ultra 120 Hz 帧时间。

---

# 0.8.0 验收记录

2026-12-27　·　基线 [0.5.0](https://github.com/lishangyin2008/shangyin_music/commit/2e4f9eabc9c1d1cd1c75d4fdb012a3c30dbfbd92)　·　发布版本 12

## 实际执行

- `bash tools/render.sh 2` 通过 591 项断言。覆盖五种竖屏尺寸、不同导航栏边距、横屏、来源排序、全局离线、索引、歌词时间与手势命中、EQ 控件、排版和任务队列。测试用例范围发生变化，不按断言数量判断性能。
- `bash tools/motion.sh` 生成 824 × 1784、60 fps、840 帧、14 秒的[无声演示](ui/motion.mp4)。使用产品共用布局和离线时钟，用于查看设计节奏。视频帧率不能作为手机运行帧率。
- Android 9 软件模拟器 448 × 960，正式证书候选包安装成功。抽查展开迷你播放器、点封面进入听音导览、点句和恢复播放。MediaSession 记录的定位是 13,500 ms，暂停时跳转仍暂停，恢复后实际进度继续前进。观察到顺序切入下一首内置器乐，重开后恢复到上次的歌曲和断点。
- 仅有 320 kbps MP3 的内置曲目在暂停时选择 Hi-Res，[音质页实测](ui/v08-android9-quality.png)显示偏好 Hi-Res、当前 HD、MP3、48 kHz、320 kbps。播放位置保留，未自动开始播放。
- 该模拟器无硬件加速，系统桌面在启动阶段出现过 System UI 无响应弹窗，等待后恢复。抽查结果仅用于功能判断，未用它估算真机性能。
- 正式 APK 使用 v3 签名，已按公钥指纹核对。check-apk.sh 核验入口、权限、资源、压缩方式、CRC、对齐和签名。SHA-256 见 [同步记录](../SYNC.md)。

<p>
<img src="ui/v08-android9-home.png" width="30%" alt="Android 9 主页">
<img src="ui/v08-android9-player.png" width="30%" alt="Android 9 播放页">
<img src="ui/v08-android9-lyrics.png" width="30%" alt="Android 9 听音导览">
</p>

## 1 万条模拟记录的对照测试

同一台 Linux 构建机、JDK 21，JVM 堆 256 至 512 MiB。两版均追加 10,000 条合成记录，保留四条内置记录。tools/Bench.java 对每项预热 6 批，再测 15 批。过滤每批 4 次，ID 命中每批 1,000 次。以下数值单位为每次操作的纳秒，分位数取批均值排序后的第 8 和第 14 项。两次结果校验和均为 210240768。

| 路径 | 0.5 中位数 | 0.8 中位数 | 0.5 P90 | 0.8 P90 |
| --- | ---: | ---: | ---: | ---: |
| 同一关键词重复取结果 | 13,451,164 | 192 | 19,994,241 | 219 |
| 切换关键词，复用已索引文本 | 12,058,547 | 1,195,658 | 13,934,574 | 1,510,636 |
| 已有平台 ID，再次传入相同元数据 | 21,590 | 117 | 25,582 | 944 |

第二行约 10.1 倍，第三行约 184.5 倍。第一行从重做全表过滤改为直接返回已有列表。它只衡量缓存命中，少量调用的计时容易受 JIT 和时钟精度影响。数值均不包含首次建索引、UI 绘制、SQLite 冷启动、音频解码或网络延迟，无法推导整机 100 倍提速。

用两个检出的源目录复测时，在 0.8 根目录分别执行，第一次将路径换成 0.5 下的同名目录。

```bash
bash tools/benchmark.sh /path/to/v05/app/src/main/java/studio/flow
bash tools/benchmark.sh
```

## 真机验收清单

| 场景 | 操作和预期 |
| --- | --- |
| 签名与数据 | 旧版先卸载。后续同证书更高版本覆盖，保留收藏、列表和当前断点 |
| 换档 | 用同一份自有录音的 MP3、FLAC、Hi-Res 版本，连续切换并暂停、拖动、切歌。只接管最后一次选择，检查实际播放点与可闻间隔 |
| 缺少版本 | 分别撤去最高档和无损，检查实际标注与回落提示。断网、过期、慢响应时原流能播就保留 |
| 翻看歌词 | 快速滑动、点句、拖进度、屏幕旋转、普通文本、撤销 LRC 权限。手动浏览期间避免强制拉回 |
| 真实账号 | 私密歌单、账号失效、权限缺失、短预览、QQ 音乐列表读取与跨来源切换。未联网拉取受保护音频 |
| 声音 | 耳机拔出暂停、蓝牙、USB DAC、音频焦点、音效不可用时回到原声。系统预载无法保证所有编码无缝 |
| 下载与传输 | 使用获准保存的普通音频，检查重启后按原目录续整批、目录授权失效、磁盘满、OTG 中断与提供方不支持追加 |
| 平滑度 | S23 Ultra 和 Xperia 5 III 实测帧时间、内存、功耗。尚无 120 Hz 实机结论 |

[历史验证记录](https://github.com/lishangyin2008/shangyin_music/blob/2e4f9eabc9c1d1cd1c75d4fdb012a3c30dbfbd92/docs/QA.md)
