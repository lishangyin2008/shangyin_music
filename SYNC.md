# 商隐音乐同步记录

## 2027-01-02 · GPL-3.0 开源文档与 README 整理

项目所有者选择 GPL-3.0 与商隐工作室署名。完善许可证、版权范围、贡献记录及第三方对应源码；主页精简，完整历史与使用说明移至独立文档。仅文档和第三方源码交付，不改变0.21.0 APK、版本码或正式签名。

## 2027-01-02 · 0.21.0 / 43

基线 8c667fa。826cfea 分离下载与本地导出，离线文件回执在目录数据库事务提交后清理。51dfe5c 桌面歌词复用 Playback 和已有时间轴。4f9075c 补充音频与 DRM 检查、断网重试及两行进度。Android 35 ECJ 编译、原证书签名、未签名包逐项比对、桌面回归与原创合成样例通过。[正式候选检查 #194](https://github.com/lishangyin2008/shangyin_music/actions/runs/53288689375) 通过 Android 9 同签名覆盖、重启、收藏和第二首播放。Android 15 [隔离预览 #196](https://github.com/lishangyin2008/shangyin_music/actions/runs/53289810886/job/165031471196) 通过原创 WAV 离线入库、重启播放和切歌、暂停、跳转、拖动、锁定、关闭、空歌词、横竖屏、撤权、重新授权与退出。正式 APK 未包含测试探针。#195 将终止服务与重新播放放在同一回调，4 秒后未通过第二首播放断言，尚未定位，此路径与正常切歌分开记录。下载解析与传输用模拟响应验证，未实测平台到系统目录端到端。无三星、华为真机及真实账号授权下载验证。酷狗、汽水未开放。

## 2027-01-02 · 0.20.1 / 42 原证书签发
修复 EQ 连线和 QQ 歌单计数，升级检查延伸至 0.20.0 → 0.20.1。桌面回归、曲线连续性像素检查、Android 编译、原证书和未签名构建内容比对通过。未实测 QQ 账号与实体手机。SHA-256 699de1a2f8d8fa75caa5d5b6f339f6fcfba523bb621a48e4d0b85d3f20ab5e8b。

## 2027-01-02 · 0.20.0 / 41 原证书签发
基于 76669f4，Android 35 工具链与 ECJ Java 8 编译，正式包 studio.flow.music。包名、权限、对齐、资源及签名检查通过，证书指纹与 0.18.1 一致。SHA-256 dc7b9c57e79edeabe66cd08b171ba2944920685692e60e2bf67c82f68a0401cd。未实测覆盖升级、真机马达或新平台授权。未手动启动 Android 9 模拟器。

## 2027-01-02 · 触觉与按压反馈 93a4fa8
小控件高光、滚动取消、减少动态效果、重复选择去震、EQ 与声道过零反馈。Android 35 Java 编译和桌面回归通过，新增按压像素检查单独通过。未实测实体马达，未手动启动 Android 9 模拟器。main 同步源码，不替换 0.18.1 正式下载；0.20.0 未签发，酷狗和汽水仍待授权配置。

## 2027-01-02 · Gemini 合入与歌单、搜索首轮优化
dev/android-0200 的 bc57412 合并 5e85399 和 90dd402，5252aad 接入 5 个模块与界面测试、歌单操作图标、搜索选中动画、行高光及触觉。预览 docs/ui/search-playlist-0200.jpg。Android 35 Java 编译、独立模块与桌面回归通过；删除重复搜索提示后补跑搜索套件。Android 9 模拟器按要求暂缓，未构建签发 APK。酷狗、汽水仅未配置模块，真实网关、凭证存储和宿主登录尚未接通，勿显示可登录。后续实机核对拖动与触觉，继续歌单封面和搜索结果设计。

## 2027-01-02 · D 方案首版 e57d13b
我的 → 歌单采用左右循环卡片，支持两侧点按、横滑吸附、上滑压缩和会话内分平台位置恢复。当前仅全部、本机、网易云、QQ，待新模块接入后扩展。未修改 Gemini 负责文件。Android 35 Java 源码编译通过；桌面回归分段通过，新增 PlatformDeckTest 覆盖 2200 个歌单、四种宽度和取消手势。APK、真机手势及震动未验收。下次接手先核对两个 feat/gemini-*-0200 分支。

## 2027-01-02 · 0.20.0 开发底座
dev/android-0200 从 564a5d2 建立。fc447ba 平台能力与模拟验证，77191b4 下载页分离及交互组件。平台卡片采用 D 方案，尚未实装。真实登录和旧模型桥接待完成。Java 回归通过，Android APK 未构建。协作边界见 docs/GEMINI_0200.md。正式下载仍为 0.18.1。


## 2026-12-31 · 0.14.7 / 36 已正式发布

- 原证书签发的 [a7f6d63](https://github.com/lishangyin2008/shangyin_music/commit/a7f6d63df26dbd0add5421a39d94e6c60c13b221) 已快进至 main。包名 studio.flow.music，固定随机队列已交付。README 与 downloads/Flow-0.14.7.apk 回读一致，8,947,016 字节，SHA-256 为 `48dd7496aad3466d755a092424310fbe6457128e189747e9eaccae47fc756ff1`。
- [正式 CI 三项通过](https://github.com/lishangyin2008/shangyin_music/actions/runs/52953157646)。[Android 9 升级](https://github.com/lishangyin2008/shangyin_music/actions/runs/52953157646/job/163947516283) 已实装 35 → 36，核对安装文件及应用身份、重启后收藏保留、第二首手动播放。以下旧候选记录保留为过程证据。真机自动切歌原因仍未确认。

## 2026-12-29 · 0.14.3 正式签名包（合入 `dev/android-014` + `ci/v0143-assemble`）

基于 `origin/main`（`bd675ff`，`0.13.1`），fast-forward 合入 `origin/dev/android-014`（`e2f97d7`）并采纳 `origin/ci/v0143-assemble`（`76ef534`）的三处版本号变更（保留正式 `.github/workflows/build.yml` 与 `tools/build.sh`），升版至 `0.14.3`（`versionCode 32`）。使用 GPT 云端任务 `52536539575`（`unsigned-143`）生成的 `unsigned.apk`（`8,836,225` B，SHA-256 `496b24aacbcc1e04a88a67560507324ef9f957860e776429704e9a933aa65457`），经本机原正式证书（SHA-256 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`，`CN=ShangyinMusic, O=Shangyin Studio`）使用 `apksigner.jar` 执行 APK Signature Scheme v3 签名发布。

- 安装包：`downloads/Flow-0.14.3.apk`，`8,848,537` 字节（`8.4 MiB`），SHA-256 为 `8dbfafb8e7ce9ad25028103042a6a18a669adfd2b90ef9f820bedf1dc852f0c7`。
- 校验：`FlowTest` `1181` 项断言及播放指标、交叉淡化、分段缓存、解析、`V120Test` 全部通过；`AndroidManifest.xml` 无 `preview` 泄漏，MP3 `ZIP_STORED` 与资源字节校验一致。
- 升级链与 CI：`tools/smoke-api28.sh` 新增 `Flow-0.13.1.apk`（十二步升级链 `0.8.0 → 0.8.2 → 0.8.3 → 0.9.0 → 0.9.2 → 0.9.6 → 0.9.6.1 → 0.9.7 → 0.9.8 → 0.12.0 → 0.13.0 → 0.13.1 → 0.14.3`）；`tools/smoke-glass.sh` 补充 Android 15 模拟器 `nexuslauncher` ANR 弹窗清理。

## 0.14.3-preview1 · 交付

- 开发分支 `dev/android-014`，源码 `c5d346b`。[独立安装包](downloads/ShangyinMusic-0.14.3-preview1.apk)，版本码 31，8,844,640 字节。SHA-256 `f0d7539e22513e49cb16c01a9c99b17d870abf436d2455342df5101a279147c2`。
- [交接和待办](docs/HANDOFF.md) · [构建记录](https://github.com/lishangyin2008/shangyin_music/actions/runs/52525270226)。保留正式版和历史预览。

## 0.14.3 · 我的与歌单管理检查点

接续 3c2a40e。工具箱收纳听歌日历、设备、账号、首页卡片。四项添加入口，链接和 CSV 放在导入歌单里。分平台一键折叠。1,181 项主断言通过。独立预览与 Android 15 冷启动测试从 feat/v0143-profile-preview 构建。

## 0.14.3 · 个人主页检查点

基于 2e41f9b，开发分支 dev/android-014。我的左上角进入个人主页，可改昵称、头像、背景。独立本地文件与偏好，不写入账号和备份。五种屏幕的主页交互测试通过，下一步收纳工具和导入入口。当时下载仍为上一版。

## 0.14.2-preview1 · 交付

- 分支 `dev/android-014`，源码 `8487e62`。[独立安装包](downloads/ShangyinMusic-0.14.2-preview1.apk)，版本码 30，8,832,352 字节。SHA-256 `6681e8f33f2b676d12f0b4a9208dbe1fe72f266cfb079aee9d7af7371b90c385`。
- [交接、复核路径和待办](docs/HANDOFF.md) · [构建](https://github.com/lishangyin2008/shangyin_music/actions/runs/52523344957)。原正式版及历史预览文件均保留。

## 0.14.2 · 设置与唱片架检查点

已接续 0f81ba8。全屏五分类目录与二级页，修复默认下载偏好错误打开歌单链接的问题，清空历史前确认，CD 盒细节和陈列抬升过渡。独立包名 preview0142 避免与前一版临时签名冲突。由 feat/v0142-settings-preview 验证后上传。

## 0.14.1 · 开发检查点

从 4b6f6b8 继续，分支 `dev/android-014`。搜索列表避让键盘与底栏，修复清空按钮被输入框覆盖，资料库按分类保留位置，下载结束保留当前页面。五种尺寸通过，下一步分级设置。此检查点沿用上版 APK，待合并体验测试。

## 2026-12-29 · 0.14.0-preview1 独立测试

- 开发分支 `dev/android-014`，构建分支 `feat/v014-shelf-preview`。从 `main@bd675ff` 分出，正式版仍为 0.13.1。导航提取 `b4899de`，唱片架与三栏导航 `309054d`，搜索历史 `454771b`，小屏修复及回归 `2301050`。
- [构建 52517176490](https://github.com/lishangyin2008/shangyin_music/actions/runs/52517176490) 的 flow-build 产物已核对包名、权限、签名、对齐、资源及 SHA-256。[独立预览包](downloads/ShangyinMusic-0.14.0-preview1.apk) 为 `studio.flow.music.preview014`，版本码 29，8,828,256 字节，SHA-256 `ffd3fb69dfee323e13086fc110317b7d5276b367f42722a6a2af614ebfc6b84f`。
- [交接与待测项](docs/HANDOFF.md) · [桌面渲染预览](docs/ui/Shelf-014.jpg)。正式版升级测试与独立包分开，预览账号和数据不自动迁移。

## 2026-12-29 · 0.12.0 正式签名包（合入 0.9.9 / 0.10.0 / 0.10.1 / 0.12.0 与布局精简）

基于 `origin/main`（`156b841`，`0.9.8`），在 `feat/v120-unified` 完成 `0.9.9` 统一曲库、`0.10.0` 液态玻璃 SDF 与布局精简、`0.10.1` 跨平台歌手融合与 TTML 歌词、`0.12.0` RBJ 双二阶 DSP 与 AutoEq 预设，升版至 `0.12.0`（`versionCode 26`）。由云端任务 `52455103912`（`ci/v120-assemble`，`ec3a85e`）通过全部测试并生成 `unsigned.apk`（SHA-256 `45e61bf02222346774cd3bfacb6cd0f9f1ee01d4a1dd39597faaa03f199d9524`），经本机原正式证书（SHA-256 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`，`CN=ShangyinMusic, O=Shangyin Studio`）使用 `apksigner.jar` 执行 APK Signature Scheme v3 签名发布。

- 版本：`0.12.0`（`versionCode 26`），包名 `studio.flow.music`，最低 Android 9，目标 API 35，保留 `downloads/Flow-0.9.8.apk` 等全部历史正式包。
- 安装包：`downloads/Flow-0.12.0.apk`，`8,811,673` 字节（`8.4 MiB`），SHA-256 为 `c6ccdfaa56af7f63653365e3c40183be6fcf47e1c1d6d5ee54f54c375cbedba2`。
- 升级链：已更新 `tools/smoke-api28.sh`，纳入 `Flow-0.9.8.apk`（九步链 `0.8.0 → 0.8.2 → 0.8.3 → 0.9.0 → 0.9.2 → 0.9.6 → 0.9.6.1 → 0.9.7 → 0.9.8 → 0.12.0`），并同步更新设置页 `动效与玻璃` 与歌单页 `听歌日历` 点击坐标。
- 测试基线与待真机复核项见 [测试报告](docs/QA.md) 与 [Android 交接](docs/HANDOFF.md)。

## 2026-12-29 · 0.9.8 正式签名包（合入 Codex `dev/android-098` + Gemini G1）

基于 Codex 未发布的 `origin/dev/android-098`（`f4e3b5b`）与 Gemini 完成的 G1 任务分支 `origin/feat/gemini-android-098`（`ae64684`），在 `feat/v098-release` 合并并升版至 `0.9.8`（`versionCode 25`）。由云端构建任务 `52447906579`（`ci/android-098-assemble`，`05ba98a`）完成测试并生成 `unsigned.apk`（SHA-256 `2ddd7e8b78e85b889080c7a7424051b2c77474753ad10bbd8b16793dc60c3cc7`），经本机原正式发布证书（SHA-256 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`，`CN=ShangyinMusic, O=Shangyin Studio`）使用 `apksigner.jar` 执行 APK Signature Scheme v3 签名后发布。

- 版本：`0.9.8`（`versionCode 25`），包名 `studio.flow.music`，最低 Android 9，目标 API 35，保留 `downloads/Flow-0.9.7.apk` 等全部历史正式包。
- 安装包：`downloads/Flow-0.9.8.apk`，`8,775,008` 字节（`8.4 MiB`），SHA-256 为 `96bcd60035472a7a050b7342097a7df7b6736d7a695ce92a1d45db0f874c8a43`。
- 主要合入：播放器启动/缓冲指标采样、96 MiB 分段临时缓存、双平台时延调度、双解码器 0–12 秒等功率淡入淡出、`WAKE_LOCK` 与音频焦点恢复、队列/账号变更预载校正，以及 G1 下载任务队列面板（状态分组摘要、未知进度不画空条、失败/取消原因独立行、动作胶囊防遮挡与 400 条列表可见区命中优化）。
- 同步更新 `tools/smoke-api28.sh`，将 `Flow-0.9.7.apk` 纳入升级链（`0.8.0 → 0.8.2 → 0.8.3 → 0.9.0 → 0.9.2 → 0.9.6 → 0.9.6.1 → 0.9.7 → 0.9.8`）。具体测试结果与待真机复核项见 [测试报告](docs/QA.md) 与 [Android 交接](docs/HANDOFF.md)。

## 2026-12-29 · 0.9.7 正式签名包

基于 `dev/android-097` 的 `db487da`，由构建任务 `52405699579` 生成未签名包。经本地原证书签名后发布 `downloads/Flow-0.9.7.apk`，包名 `studio.flow.music`，版本码 24，大小 8,738,144 字节。SHA-256 为 `7bc046a0c1d5ec51b82655c373a3c90313f05be6876e3925dcf9acccca8b771a`。具体变更和测试入口见 [Android 交接](docs/HANDOFF.md)。

## 2026-12-29 · 0.9.6.1 正式签名包

基于 `feat/v097-playlist-merge`（`800b12d`）与 `feat/v0961-assemble`（Run `52335529078`）编译的 `unsigned.apk`（SHA-256 `0dc97f317f529fd68c8add01a0ce9c2997d7562ca4ad1fc70352dae5f0de1bcf`），在本机使用原正式发布证书（SHA-256 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`，`CN=ShangyinMusic, O=Shangyin Studio`）经官方 `apksigner.jar` 执行 APK Signature Scheme v3 签名发布。

- 版本：`0.9.6.1`（`versionCode 23`），包名 `studio.flow.music`，最低 Android 9，目标 API 35，保留 `downloads/Flow-0.9.6.apk` 等全部历史正式包。
- 安装包：`downloads/Flow-0.9.6.1.apk`，`8,725,856` 字节（`8.3 MiB`），SHA-256 为 `efcd7bb905ea23f13aab9628330af3b27d2d138441b981a6d30bc012f5f788ac`。
- 同步更新 `tools/smoke-api28.sh`，将 `Flow-0.9.6.apk` 纳入升级链（`0.8.0 → 0.8.2 → 0.8.3 → 0.9.0 → 0.9.2 → 0.9.6 → 0.9.6.1`）。

## 2026-12-28 · `feat/v097-playlist-merge`（歌单整合 + Bug 修复 + 效率优化）

基于已正式签名的 `main`（`b08c47a`，`0.9.6` / `versionCode 22`），本分支仅聚焦 Android 端，不改动 `desktop/` 与 `downloads/Flow-0.9.6.apk` 正式入口：

- **歌单整合落地（含 `0.9.5` 写回与本机维护）**：
  - `PlaylistMix.java`：新增 `addAll`（统计新增 / 已勾选 / 缺 ID）、`fromSongs`、`exportCsv`（UTF-8 BOM + RFC-4180 转义）、`neteaseIds()`、跨平台双源合并计数 `crossMerged` 与 `O(1)` 标题桶疑似同曲检测 `likelyCount`（保留未误合并，严格保护 Live / 翻唱 / Remix 版本差异）。
  - `Netease.java`：新增 `filterWriteIds`、`fetchPlaylistTrackIds`、`addTracksToPlaylist`（仅限用户自建 `!subscribed` 歌单，写前拉取既有 `trackIds` 去重，50 首/批，带 `__csrf` 参数与严格 `music.163.com` 域名 Cookie 隔离，失败如实返回并保留本机结果）。
  - `Main.java` / `Studio.java`：`reviewMix` 整合为「新建/追加本机歌单 · 写回网易云自建歌单（二次确认预览） · 导出 UTF-8 CSV（`code=14`）」；本机歌单页新增「整合同步」按钮（歌单内精确去重 / 写回网易云 / 导出 CSV）。
- **Bug 修复**：
  - `Netease.Track` 补解析 `vipOnly = (fee == 1)` 并贯通 `playlistTracks`、`playlist`、`discover`，修复融合预览中网易云会员曲目计数恒为 0 的问题。
  - `Netease.userPlaylists` 改为分页循环（最多 500 条），修复超过 100 个歌单被静默截断的问题。
  - `Library.applyPlannedSongs` 改为仅在原有字段缺失时补填 `neteaseId`/`qqMid`/`coverUrl`/`album`/`time`，防止覆盖已有非空标识。
- **效率优化**：
  - `Main.java` `saveRemote`（存为快照）移至后台 `lists` 线程通过 `PlaylistMix.snapshotTracks` 执行，消除大歌单保存时主线程卡顿 / ANR 风险。
  - `Netease.java` `json()` 与 `postForm()` 启用 `gzip` 压缩传输并通过 `decodeTextStream` 透明解压（音频下载仍保持 `identity` 以精确校验字节数），显著降低千首大歌单流量与耗时。
  - `CoverLoader.readDisk` 仅在文件时间戳早于 1 小时前才调用 `setLastModified`，避免列表热滚动时频繁写入闪存元数据。

## 2026-12-28 · 0.9.6 正式签名包

基于 `origin/feat/android-096`（`02416f6`）与 `feat/v096-assemble`（Run `52313646975`）编译的 `unsigned.apk`（SHA-256 `e5108fcdb134f452e2bbff75f0bdb8ed4408fe94b32ea532add41ea06163e8db`），在本机使用原正式发布证书（SHA-256 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`，`CN=ShangyinMusic, O=Shangyin Studio`）经官方 `apksigner.jar` 执行 APK Signature Scheme v3 签名发布。

- 版本：`0.9.6`（`versionCode 22`），包名 `studio.flow.music`，最低 Android 9，目标 API 35，保留 `downloads/Flow-0.9.2.apk` 等全部历史正式包。
- 安装包：`downloads/Flow-0.9.6.apk`，`8,705,376` 字节（`8.3 MiB`），SHA-256 为 `aed1622bd987c35cbdb6473f66cdae2c6a755dc3cf916b93b6241d4e86ce7aff`。
- 内容：完整合入 0.9.3（推荐歌单收藏与本机快照）、0.9.4（跨平台选歌去重融合至本机歌单）、在线同档延迟并行解析与 64 KiB 分段缓冲、下一首预准备及 0.9.6（3D 透视唱片架、居中吸附、缩略导航与抽碟选曲）。
- 同步更新 `tools/smoke-api28.sh`，将 `Flow-0.9.2.apk` 纳入升级链并适配 0.9.6 新唱片架点击坐标（`194, 270` / `122, 647`）。

## 2026-12-28 · Windows PC 桌面版补充官方扫码登录

基于 `c1c9fed` 新增零依赖扫码登录（设置 → 账号卡片，并保留手动 Cookie 粘贴折叠备用）：
- **网易云音乐扫码**：直连 `music.163.com/api/login/qrcode/*`，由本机纯 JS `desktop/public/qr.js` 生成矢量 SVG 二维码（不经任何第三方二维码服务）。
- **QQ 音乐扫码**：同时支持 **QQ 扫码**（`ptqrshow` / `ptqrlogin` + `check_sig` → OAuth `authorize` → `music.login.LoginServer.Login`）与 **微信扫码**（`open.weixin.qq.com` → `wx_code` → `LoginServer.Login`），官方二维码图片以 `data:` URI 内联返回。
- **验证**：`qr.js` 通过 ISO/IEC 18004 Reed-Solomon 标准向量与矩阵结构校验；隔离后端实测三路二维码生成、状态轮询（`waiting`）、CSRF `403` 与离线模式 `403` 全部通过。真实手机扫码确认与凭据换取待用户本机实测。

## 2026-12-28 · Windows PC 桌面版（0.9.0-pc）

基于已正式签名的 `main` 基线 `5b2b958`（未改动 `downloads/Flow-0.9.0.apk` 与 `README.md` 顶部安装块），新增 `desktop/` 零依赖 Windows 桌面客户端（Node.js 本地服务 + Edge `--app` 宽屏窗口）。

- 界面与动效：烟熏液态玻璃三栏布局、封面自适应氛围光、无限循环 3D 堆叠焦点卡片、`接着听` + 迷你听歌日历、黑胶封套抽碟动画、全屏双栏播放与歌词（含浏览虚线、右侧 `▶ mm:ss` 跳转胶囊、底部虚线预览进度条与自动沉浸模式）、温和回弹收起动画。
- 功能对齐：双平台并发搜索与同曲合并、歌单链接解析、自建 + 网易云 + QQ 音乐三区歌单（真实封面）、本地音频/LRC/CSV 导入、下载队列（暂停/继续/重试）、离线音频缓存、真实听歌日历、本地 MP3 批量复制导出、`schema: 1` JSON 备份互通、Web Audio 10 段 EQ + 单峰 PEQ + 黑胶暖声 + 自动响度均衡 + 左右声道平衡 + SMTC 媒体键。
- 验证状态：语法校验、95 个 DOM ID 核对、CSS 花括号检查、歌词解析单测及隔离目录后端集成测试全部通过；浏览器验收记录与待人工实机复核项见 [QA](docs/QA.md)。

## 2026-12-28 · 0.9.0 正式签名包

基线 `aecef95`，发布分支 `feat/v090`，versionCode 16，包名 `studio.flow.music`。沿用正式证书，保留旧 APK。新包 `downloads/Flow-0.9.0.apk` 共 8,664,416 字节，SHA-256 为 `37a87189ef391ba695c941360d950769ead658ce149afae742f56967e201d5ec`。

本版更新玻璃底栏、上下滑动播放器、最近播放、唱片抽拉和逐字歌词缓存。预览图和 18 秒无声视频来自桌面渲染。验证范围见 [QA](docs/QA.md)。

## 2026-12-28 · 0.8.3 正式签名包

基础提交为 `f7e8674`，版本号升至 15。保留 0.8.0 与 0.8.2 的正式包、应用标识和签发证书。新包为 `downloads/Flow-0.8.3.apk`，8,660,320 字节，SHA-256 为 `c7762a69b3d3a65961d7d6d195f08d3faf7878ffe13a21abf87aca9c6ec38fb7`。

歌单加载支持有序并发与重试，歌词和封面按当前曲目调度。专辑架可展开选曲。见[使用说明](README.md)和[验收记录](docs/QA.md)。

## 2026-12-28 · 0.8.2 正式签名包

沿用 0.8.0 的包名、发布证书和资料库，合入 0.8.1 候选 bb0f349，直接升至版本号 14。未发布中间测试签名包。下载入口与 APK 一起更新。

- 安装包为 `downloads/Flow-0.8.2.apk`，8,643,936 字节，SHA-256 为 `18870615a4f75051ee40a88b25beb430750cd87d9102cd2c749e13057d9eb09e`。
- 完成分批歌单、点歌即播、歌词独立加载与缓存、离线管理、双平台推荐入口、日历、专辑架、播放交互和 USB 输出偏好。能力边界见 [README](README.md)。
- [候选分支验证](https://github.com/lishangyin2008/shangyin_music/actions/runs/52187546338) 通过 649 项桌面断言、正式包校验及 Android 9 模拟器升级测试，保留了一首内置曲目的收藏。真机待测项目见 [QA](docs/QA.md)。

## 发布前历史记录

2026-12-27　·　主分支 `main` 仍为正式签名 **0.8.0**（`versionCode 12`）　·　开发分支 `feat/v081` 为 **0.8.1** 候选（`versionCode 13`）

## 0.8.1 候选分支（`feat/v081`）

- 提交：`60fd1670c948ab56b81e8ada24cd99e7f34e773a`（代码与打磨），GitHub Actions Run `52093035987` 全绿通过（`599` 项断言）。
- 产物：CI `flow-build`（`8,594,784` B，SHA-256 `5847eda6ecec6df057b26d6ffa9aa96225e28e10879295049b5b87fd978199b5`，临时测试签名 `CN=Flow Preview`，未替换 `main` 正式签名包 `Flow-0.8.0.apk`）。
- 本次变更：
  - 修复点击迷你播放器展开瞬间封面下方出现纯黑硬边矩形及歌词模式小封面暗块残留（改用多层柔和环境色弥散阴影，统一过渡与终态公式）。
  - 修复关闭播放页回弹僵硬（关闭改用 `damping=0.72` 轻微欠阻尼回弹，底栏吸收负向回弹缓冲）。
  - 修复网易云多项能播歌曲误报「没音源」（恢复 `User-Agent`/`Referer` 请求头、避免 `Handoff` 重复 4×3 请求触发超时、放宽正常元数据时长差、保留可用 128k 音源、新增 `online_stream_` 本地缓冲回退、透传真实失败原因）。
  - 新增 `CoverLoader` 异步封面加载与磁盘缓存（歌单、在线搜索、外部歌单与资料库歌曲无需播放即可显示封面）。
  - 新增 `StreamCache` 与播放页 `…` 菜单「下载缓存 / 加入歌单 / 导入歌词」及搜索结果页「缓存此曲」（不切换当前播放曲目）。
  - 新增歌词 4.2 秒无操作自动进入全屏沉浸模式（点击即唤醒）与拖拽浏览时的淡虚线时间指示线、侧边时间跳转胶囊及底部进度条淡化/虚线预览。
  - 参考用户提供的设计规范与已安装的 UI/动效 Skill，提升悬浮栏液态玻璃通透度、弹层厚磨砂可读性、嵌套圆角公式与选中态视觉反馈，修复 `sound` 面板底部「减少动态效果」裁切。

---

# 0.8.0 正式发布基线

2026-12-27　·　Android 0.8.0　·　版本号 12　·　主分支 main

[安装包及预览](README.md)　·　[接手指南](docs/HANDOFF.md)　·　[验证与已知边界](docs/QA.md)　·　[产品计划](docs/PLAN.md)

| 交付 | 当前状态 |
| --- | --- |
| 发布 | 包名 studio.flow.music，最低 Android 9。自本版起使用固定发布证书，0.5 的临时签名安装需先卸载 |
| 安装包 | [Flow-0.8.0.apk](downloads/Flow-0.8.0.apk)，SHA-256 为 `b85c33f022b457f62b414aba05a896907e637fa93daf4887c0c48b09efa1bc77` |
| 安装校验 | 构建后核验包名、版本、权限、对齐、资源和签名，README 链接跟 APK 同一次提交。公钥指纹见 tools/release-cert.sha256 |
| 播放 | 同曲音质切换、顺序降档、切换失败保留原流、仅本地优先级、断点与本地预载 |
| 界面 | 封面与歌词过渡、点句跳转、进度条预览、横屏、听感面板、动态效果开关 |
| 数据 | 资料库增量持久化，队列按批重试，普通音频文件传输，账号不进入 JSON 备份 |
| 验证 | Java 桌面 591 项断言，Android 9 模拟器交互抽查。手机帧率、真实平台账号、蓝牙和外接声卡仍需现场验证 |

## 下一位开发者

先从 main 取得最新提交和 README 对应的包，确认工作树无本地签名文件。继续开发可使用自行生成的测试签名和独立模拟器。正式包由仓库所有者保管的签名环境发布，任何交接都只需要公钥指纹和代码。不要把私钥、口令、Cookie 或带临时凭据的 URL 发给其他开发者。

历史基线为 [0.5.0 的同步记录](https://github.com/lishangyin2008/shangyin_music/blob/2e4f9eabc9c1d1cd1c75d4fdb012a3c30dbfbd92/SYNC.md)。本次从该基线直接升级到 0.8.0，未单独发布中间版本。
