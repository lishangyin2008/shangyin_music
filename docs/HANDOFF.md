# 商隐音乐 Android 开发交接

## 2026-12-29 · 安卓界面预览（基于 0.13.0，未签发正式更新）

开发分支 `feat/v131-quiet-ui`，代码 [fe3ef84](https://github.com/lishangyin2008/shangyin_music/commit/fe3ef84eef061ccf9fa2c3f0fa1d63097cc6080e)。[构建与模拟器记录](https://github.com/lishangyin2008/shangyin_music/actions/runs/52470316147) 三项通过。README 顶部仍指向正式包 0.13.0。

- 点封面或「词」进入歌词，点小封面或返回键切回。播放中默认静置 2.2 秒进入沉浸，首击只唤醒。自动跟随与手势分开计时，逐曲读取校准。黑胶模式、音质、缓存、加入歌单、专辑收藏和歌词导入放在播放页右上角。
- 唱片架使用前后分层、封套侧脊和搁板反射，点封套抽出唱片后显示曲目。资料库支持本机头像和昵称、最近、本地、离线、二级工具、创建与收藏分类、平台筛选。搜索历史仅存本机，可清空。建议来自曲库。本地筛选停止新的在线查询。
- 调试构建使用独立包名 `studio.flow.music.preview131` 和名称「商隐音乐 · 预览」，与正式版数据隔离。构建产物 app-debug.apk 共 71,466,002 字节，SHA-256 为 `9e85a9e48d891a04bf93a0e9b8ba753b34d2d8ce5d438c7f87618a2244f9353b`。请勿用调试包替代正式包。
- 已运行 `bash tools/render.sh 0` 和 Gradle assembleDebug。安卓 15 在新预览包上验证了收藏与抽出黑胶、资料库、工具、搜索、封面切词、自动沉浸和返回，截图见 glass-check。安卓 9 升级测试仅覆盖现有正式包。flow-build 内的旧版 Java 动画不代表本次 Compose 界面。
- 正式签发前还需验证相册选择与重启持久化、真实账号歌单与搜索、长列表、连续多张唱片滑动、真机高刷帧率及同签名覆盖升级。保留原签名和下载约定。

## 0.13.0 正式发布记录（路线 B：Compose + Liquid Glass + Media3）

- 基于 `origin/main`（`2cc5e6d`，`0.12.0`）在 `feat/v130-compose-b` 构建混合 Jetpack Compose 界面层，复用全部现有 Java 业务层（`Library`、`Playback`、`AuthManager`、`Netease`、`QqMusic`、`DownloadService`、`AudioRack`、`AudioDsp`、`Backup`），升版 `versionCode 27` / `versionName 0.13.0`。
- 新增文件：`CoverPaletteCache.java`、`media/Media3Engine.kt`、`ui/{AppState,Components,HomeAndShelf,PlayerScreen,LibraryAndOverlays,ShangyinApp,MainComposeAdapter,MainComposeHost}.kt`、`docs/FUTURE_2_0.md`（路线 C 长期参考）。
- 修复：`PerceptualPalette` 灰阶/纯黑回退改为中性深炭灰，结合 `CoverPaletteCache` 提取真实封面像素主色，消除按歌名哈希变紫的问题。
- 说明：用户明确反馈偶发自动切歌怀疑为手机侧原因、指示暂不改动旧 `Playback` 逻辑，本版保留现有 `Playback` 服务作为稳定播放宿主，`Media3Engine.kt` 已封装完成待后续按需渐进切换。安装包因含 `material-icons-extended` 且 `minifyEnabled false` 为 `53.6 MiB`，后续 `0.13.1` 可精简图标或配置 R8 规则瘦身。
- 经 `ci/v130-gradle`（Run `52463026812`）组装 `app-release-unsigned.apk` 后，本机以原正式证书完成 v3 签名：`downloads/Flow-0.13.0.apk`（`56,184,620` B，SHA-256 `b1ea6ab9b7e05e9cefb6561f8e67d6c01a95be3eac036ccd4cd5ba9b24b4697a`）。
- 待真机与授权账号验证：三星 S23 Ultra 120Hz 下 `Modifier.blur(62.dp)` 模糊帧率与功耗、3D 专辑架与独立黑胶唱臂流畅度、双平台真实扫码登录与曲库/歌手详情加载、以及 `0.13.0` 与 `0.12.0` 的覆盖升级体验。

## 0.12.0 正式发布记录（含 0.9.9 / 0.10.0 / 0.10.1 / 0.12.0 与界面精简）

- 基于 `origin/main`（`156b841`，`0.9.8`）在 `feat/v120-unified` 完成全部四阶段开发与视觉精简重构，升版 `versionCode 26` / `versionName 0.12.0`。
- 经 `ci/v120-assemble`（Run `52455103912`）通过 `FlowTest` `1001` 项、`V120Test` `61` 项、`PlaybackMetricsTest` `136` 项、`SegmentCacheTest` `601` 项、`ResolverTest` `32` 项与交叉淡化测试后，本机使用 `apksigner.jar`（v3 签名）与原正式证书签发 `downloads/Flow-0.12.0.apk`（`8,811,673` B，SHA-256 `c6ccdfaa56af7f63653365e3c40183be6fcf47e1c1d6d5ee54f54c375cbedba2`）。
- 主要模块：`TrackMatcher`（词组 + 326 字对港台繁简/新字体归一）、`Library`（`MergeRecord` 撤销合并 + 疑似待确认队列 + `copyForMigration`）、`Backup`（`schema 2` 兼容 `v1`，支持 `UID`、专辑收藏与听歌时长）、`PerceptualPalette`、`AndroidBrush.Lens33`（圆角 SDF 折射 + 微色散 + 双边高光）、`ArtistInfo`（跨平台歌手合并、介绍优先级可调、双平台曲目去重展示）、`Lyrics.parseTtml`、`AudioDsp`（RBJ 双二阶 + AutoEq `.txt` + Headroom + Crossfeed + 旁路）与 `Studio`/`SoundPanel` 布局去重。
- 后续仍需在真机与授权账号中验证：双平台歌手检索/详情/简介接口实盘返回结构（网易云 `/api/v1/artist/{id}` 与 QQ `music.web_singer_info_svr`）、TTML 歌词实网加载、S23 Ultra 高刷下 SDF AGSL 着色器帧耗时与功耗、AutoEq 预设导入与实际听感、以及 `0.9.8` 遗留的冷热启动与蓝牙/USB DAC 对比测试。

## 0.9.8 正式发布记录（合入 G1 下载队列面板）

- 基于 `origin/dev/android-098`（`f4e3b5b`）合并 `feat/gemini-android-098`（`ae64684`），升级 `versionCode 25` / `versionName 0.9.8`（并同步设置页版本文字与 `tools/smoke-api28.sh` 中 `Flow-0.9.7.apk` 升级链）。
- 经 `ci/android-098-assemble`（Run `52447906579`）通过 `FlowTest` `1000` 项断言、`PlaybackMetricsTest` `136` 项、`SegmentCacheTest` `601` 项、`ResolverTest` `32` 项与交叉淡化测试后，本机使用 `apksigner.jar`（v3 签名）与原正式证书签发 `downloads/Flow-0.9.8.apk`（`8,775,008` B，SHA-256 `96bcd60035472a7a050b7342097a7df7b6736d7a695ce92a1d45db0f874c8a43`）。
- 下一阶段按 [ANDROID_STAGE.md](ANDROID_STAGE.md) 推进 `0.9.9`（统一曲库）、`0.10.0`（玻璃与动效）、`0.10.1`（黑胶专辑架与歌词）、`0.12.0`（音频处理），以及真机/真实账号首声与弱网对比数据采集。

## 0.9.8 开发记录

- 从 12b5515 开始。播放测量保留最近 128 次请求，区分解析、数据源就绪、解码准备、发出播放命令与可证实的首声。无音频时间戳时保留 -1。首批验证通过 955 项基线断言、136 项计时检查和 Android 35 编译。
- 分段临时缓存按账号、曲目、档位及资源校验信息隔离，需重新取得授权并验证 206。可随清理临时缓存删除。独立预算 96 MiB，保留至少 32 MiB 空间，未触碰用户离线文件。599 项合成检查通过。
- 同档调度、顺序队列两首预解析、下一首预备、缓存读取与接管已集成。听感面板增加 0–12 秒交叉淡化，默认 0。关闭预载、USB 直通、非顺序队列禁用双解码。新增 WAKE_LOCK 用于系统播放期间保持 CPU，锁屏状态区分缓冲和正在播放。

从 [README](../README.md) 下载当前版本。包名 `studio.flow.music`，入口 `studio.flow.Main`，0.9.7 正式版 versionCode 24，最低 API 28，目标 API 35。保留原正式证书与旧 APK。0.8 系列、0.9.0、0.9.2、0.9.6 与 0.9.6.1 同签名正式版直接升级，勿卸载。Gradle 和脚本继续排除 Ncm.java。

## 0.9.7 · 2026-12-29

- 从正式版 0.9.6.1 的 `fde25dd` 开发，沿用顶部导航坐标、包名和证书。原安装包保留在 downloads，API 28 的升级测试加入 0.9.6.1。
- `Studio.folderBar` 在外部曲目列表和在线搜索结果上方固定显示。目标按歌单 ID 存入 `quickFolder`。首次收藏按需创建「跨平台收藏」，不下载、不写回平台。单曲复用 `Library.addOnline`，批量仍由 `PlaylistMix.Plan` 预览并检查版本后追加。
- `MotionEditor` 保存三个模块的五项配置，选「均衡」可还原。旧系统保留半透明底，Android 12 起调整 Dock 和弹窗模糊，播放器调整柔光扩散。减少动态效果仍优先。横屏辅助栏在无操作 4 秒后淡出，隐藏的控件不响应点击。
- 本地 `bash tools/render.sh 1` 通过 955 项断言。双平台使用合成数据检查，仍请在登录设备验证跨平台切换、收藏后重启及合并预览。Windows 端未变更。

## 0.9.6.1 正式发布记录

- 基于 `feat/v097-playlist-merge`（`800b12d`）与 `feat/v0961-assemble`（Run `52335529078`）组装的 `unsigned.apk`，本机使用 `apksigner.jar`（v3 签名）与原正式证书（`21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`）签发 `downloads/Flow-0.9.6.1.apk`（`8,725,856` B，SHA-256 `efcd7bb905ea23f13aab9628330af3b27d2d138441b981a6d30bc012f5f788ac`）。
- 已同步更新 `app/build.gradle`、`app/src/main/AndroidManifest.xml` 为 `versionCode 23` / `versionName 0.9.6.1`，并在 `tools/smoke-api28.sh` 中将 `Flow-0.9.6.apk` 纳入升级链。

## `feat/v097-playlist-merge` 交接

- 基于 `main`（`b08c47a`，正式版 `0.9.6`）开发，未修改 `downloads/Flow-0.9.6.apk` 与 `README.md` 正式下载入口。
- 核心改动：`PlaylistMix` 整单整合与 CSV 导出、`Netease.addTracksToPlaylist` 自建歌单幂等写回（写前核对 `trackIds`，50 首/批）、`Library.dedupePlaylist`、`Main.saveRemote` 后台化、`Netease` 分页 + `vipOnly` + `gzip` 解压、`CoverLoader` 减少热滚动磁盘元数据写入。
- QQ 音乐写回接口受官方签名/会话限制，当前仅支持网易云自建歌单写回；QQ 曲目保留在本机整合歌单与导出的 UTF-8 CSV 中（绝不伪造成功）。
- 待用户本机授权账号实测：网易云自建歌单写回权限/风控码（如 301/403/502）、千首大歌单 `gzip` 与后台快照耗时、以及后续是否正式签发 `0.9.7`。

## 0.9.6 正式发布记录

- 基于 `origin/feat/android-096`（`02416f6`）与 CI `feat/v096-assemble`（Run `52313646975`）组装的 `unsigned.apk`，本机使用 `apksigner.jar`（v3 签名）与原正式证书（`21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`）签发 `downloads/Flow-0.9.6.apk`（`8,705,376` B，SHA-256 `aed1622bd987c35cbdb6473f66cdae2c6a755dc3cf916b93b6241d4e86ce7aff`）。
- 已同步更新 `app/build.gradle`、`app/src/main/AndroidManifest.xml` 为 `versionCode 22` / `versionName 0.9.6`，并按新唱片架布局更新 `tools/smoke-api28.sh`（补充 `0.9.2` 升级链与 `194,270` / `122,647` 点击坐标）。
- 本机未保存或上传 `.p12` 私钥与恢复口令，所有临时下载的 `JRE 21` 与未签名包产物验证后清理。

## Android 分批开发 · feat/android-096

基线为 main 的 2ff2ab5。保留正式版安装入口和签名，开发包使用独立包名。代码按下列顺序提交，先不做 0.9.5 远端写回。PC 由 Gemini 独立维护。

- [x] 0.9.3 推荐歌单收藏、手动刷新、本机快照。动态推荐无稳定 ID，只存本机曲目快照。Bookmarks 以平台和 ID 判重，BookmarkStore 持久化摘要，切换账号清空详情。本机收藏独立于平台账号，不修改平台订阅。906 项断言通过。
- [x] 0.9.4 跨歌单勾选、去重预览、新建或追加到本机歌单。外部歌单 → 多选 → 继续选歌 → 切平台 → 融合预览。PlaylistMix 在独立的资料库副本中匹配，确认时检查版本。选择仅在本次界面会话保留。916 项断言通过。修正安卓原生预览弹窗换行转义，纯 Java 测试不编译 Main，必须检查 Android 构建。
- [x] 在线播放初版。原问题为 Handoff.advance 串行解析，prepare 在主线程设置网络源，fallbackCacheAndPlay 等完整文件，preload 遇在线曲目直接返回。现在同档备用平台延迟 300 或 900 毫秒开始，网络源设置在后台，直连异常后用 AudioWindow 按 64 KiB 分段，内存上限 16 块。顺序播放末 18 秒内尝试预备下一首，可在听感设置关闭，可能增加流量。保留音质排序、仅本地模式、试听拦截和切歌取消。925 项断言通过，含合成字节随机定位与取消。未用真实账号、未测首声耗时；需验证弱网、蓝牙与 USB。
- [x] 0.9.6 唱片封套透视、滚动、抽碟与选曲。横划架子、点侧面或缩略图居中，点封套抽出唱片，再次点按收起。单专辑支持右拉。Android 画布使用四点透视，桌面图用分条近似，减弱动态时立即吸附。931 项断言通过。预览包 studio.flow.music.preview096，版本号 22，不覆盖正式包。

### 本次验收与续接

- [源码 9abe4dd](https://github.com/lishangyin2008/shangyin_music/commit/9abe4dd62a99a9163d991fbe661baec9e2984706) 的[构建与验证](https://github.com/lishangyin2008/shangyin_music/actions/runs/52307570790)三项通过。API 28 先验收旧正式包升级链，再安装独立预览版，验证播放、收藏专辑、抽碟和第二首媒体会话。API 35 运行预览版，检查底栏、点按及拖动开合。仅以模拟器和合成数据验证。
- [预览 APK](../downloads/ShangyinMusic-0.9.6-preview.apk) SHA-256 为 `30cb2f47186bc5be89517c89c6edc0ba2f3885343a3bca8063e7111c63722f99`。独立临时证书，仅作并行验证。正式版仍为 0.9.2，未合并到 main。开发包不继承正式版账号和数据。
- 下一轮用授权账号测冷启动、热启动、连续切歌、弱网与仅本地切换。分别记录请求到解析完成、准备完成、首声的耗时和发生卡顿次数。确认 CDN 不支持 Range 的完整文件回退，校验长歌单分页期间的快照、勾选与重启后持久化。禁止记录 Cookie 或播放地址。
- 预览打包脚本只为开发分支服务。正式发版时同步检查 tools/smoke-api28.sh 中专辑架第二首的点击位置（新布局 122,647），把预览验收改为正式签名包验收。平台写回仍留给 0.9.5，需单独确认可写范围。

每次续接先读本节与最近一次提交。执行 bash tools/render.sh 1 和 python3 tools/readme_apk.py --staged，另查 GitHub Actions 的 Android 编译与模拟器结果。禁止提交登录信息、临时播放地址及签名材料。

## Windows PC 桌面版交接（0.9.0-pc）

- 位置：`desktop/`（`server.mjs`、`ShangyinMusic.cmd`、`ShangyinMusic.vbs`、`README.md`、`public/{index.html,styles.css,lyrics.js,audio.js,app.js}`），零 npm 依赖，直接复用 `app/src/main/assets/{covers.png,s0.mp3..s3.mp3}` 与 `docs/ui/app-icon.png`。
- 安全约定：仅监听 `127.0.0.1`；所有非 GET 接口校验随机会话 `X-Shangyin-Token`（通过 `<meta name="shangyin-token">` 注入，配合 `script-src 'self'` CSP）；图片代理白名单限制为网易/QQ CDN；音频直链代理严禁透传账号 Cookie；数据写入独立目录 `%LOCALAPPDATA%\ShangyinMusic\`（原子写入 + `.bak`）。
- 延续 `0.9.0` 边界：不包含 `Ncm.java`；`listeningSeconds` 初始为空对象，仅统计真实播放时长；`favoriteAlbums` 默认指向 `Shangyin Studio::Shangyin 原声`。
- 启动与排查：双击 `desktop/ShangyinMusic.vbs` 或在 `desktop/` 下执行 `node server.mjs`。

## 0.9.0 交接

- 在 AndroidBrush 中按 API 隔离 RenderNode 和 RuntimeShader。绘制一次页面指令，复用在底部 158 dp 区域，镜片路径限制在两条圆角栏内。按宽度复用着色器，失败回退为模糊。弹层复用原磨砂途径，面板文字保持清晰。
- Studio 的绘制范围可以延伸到导航下方，命中区域止于小播放器。FlowView 的 TAB_DRAG 仅在松手时切页。上下拖动从当时的展开进度起算。CollectionView 管理抽出与取消，曲目来自资料库。
- Lyrics 二进制缓存以 -2 开头时包含逐字时间和 UTF-16 偏移。原正行数格式保持可读，老缓存已经丢失的标记需重新取词才会恢复。LyricStage 在换行排版时记录已测前缀宽度，逐帧只插值。
- 设计参考 [Apple 的材质演示](https://developer.apple.com/videos/play/wwdc2025/219/) 和 [Kyant0 的导航交互](https://github.com/Kyant0/AndroidLiquidGlass)。实现沿用本项目 Java Canvas，未引入 Compose 或第三方着色器依赖。
- CI 的 API 28 依次覆盖安装 0.8.0、0.8.2、0.8.3 和当前正式包。API 35 独立检查 AGSL 初始化与屏幕内容变化。两者均为一次性模拟器。

## 0.8.3 交接

- 网易云歌单按原始 ID 顺序立即提供已知前缀，最多 64 首。PageWindow 为歌单浏览安排最多 3 批同时在途的详情请求，每批最多 120 首，按顺序交给主线程。下载服务保持串行。最近 4096 条元数据只在当前账号会话的内存中复用，手动刷新时重置。
- NetworkGate.Scope 将取消信号传到分页线程，后台断开对应连接。离线切换仍会让上一代网络任务失效。切换账号以 AuthManager 的内存修订号为准。
- CoverLoader 分配两个 8 MiB 内存池，AndroidBrush 保留最多 4 MiB 可见小图。播放稳定后等待 1.8 秒，按顺序模式预读下一首封面和歌词。只在网络允许时发起，切歌和退出清理旧任务。
- CollectionView 管理唱片抽屉的弹簧、曲目与点击区域，FlowView 和桌面演示共用动画。重新归组时清空展开状态。专辑按歌手与专辑名归组，缺少专辑名的歌曲按单曲处理。
- tools/smoke-api28.sh 在该版本使用 0.8.0、0.8.2、0.8.3 三个正式包。tools/benchmark.sh 最后一项是固定延迟模拟，报告时应标明测试条件。

## 0.8.2 交接

- Main 独立调度推荐、歌单、搜索和分页。切账号、离线或退出时作废旧回调。网易云首批 64 条，其后每批最多 120 条。QQ 另查个人目录，视权限尝试读取我喜欢。
- Playback 独立加载歌词并检查切歌序号。AudioDownloads 按曲目管理任务，StreamCache 维护内存索引，校验音轨和时长后原子替换。任务可暂停并从头重试。第三方歌曲只处理账号允许的普通音频。
- Listening 按当地午夜分日。PlayLog 用单调时钟和媒体进度较小值采样，约每 5 秒持久化。意外终止时末尾少量进度可能丢失。专辑架、听歌记录、歌词偏好和离线文件不在原 JSON 歌单备份内。
- AndroidBrush 在 API 31 以上使用 RenderNode 和 RenderEffect 处理弹层后的画布。UsbOutput 把 API 34 专用调用隔离到内部类，按系统路由和格式申请偏好，暂停与释放时清除。
- Actions 验证仓库内 APK 并在空白 Android 9 模拟器上从 0.8.0 覆盖安装，核验收藏、安装身份与播放会话。另行构建的预览包使用一次性密钥，严禁将其复制到 downloads。

## 先跑起来

在项目根目录设置 ANDROID_HOME，安装 platform 35、Build Tools 35.0.0、JDK 17 或 21、Python 3、zip、unzip、Noto Sans CJK SC。动效录制还需 FFmpeg。以下命令处理本地工程，不需要平台账号。

```bash
bash tools/render.sh 2
bash tools/benchmark.sh
bash tools/motion.sh
bash tools/build.sh
bash tools/check-apk.sh
python3 tools/readme_apk.py --check
```

默认 build.sh 编译开发测试包。最后一条检查仓库内已发布的 APK。请用单独的模拟器测试自签开发包。导入用户资料前，先用应用内的 JSON 导出备份。

## 谁负责什么

所有 Android 源码都在 `app/src/main/java/studio/flow/`。使用 Java 自绘，桌面和 Android 共用几何布局。

| 文件 | 责任和关键约定 |
| --- | --- |
| Main、MusicDialogs | Activity、路由、系统文件选择器，账号、建单和歌单编辑弹窗。系统回调跨旋转保留目标歌曲索引 |
| Studio、FlowView、AndroidBrush | 页面与命中区、手势与 Choreographer、渐变着色器与排版。桌面渲染器在 tools/Preview.java |
| PlayerScene、WidePlayer | 竖屏封面和歌词过渡、横屏双栏。计算 seekStart、seekEnd，手势读取同一组坐标 |
| Lyrics、LyricStage | LRC 解析、偏移和时间定位，换行和翻译测量，跟随、拖动、惯性和回正，点击派发 lyric:毫秒 |
| Playback、Handoff | 前台服务、焦点、通知、锁屏，主播放器和唯一候补。切歌、暂停、拖动、播放错误及预载回调需防串曲 |
| QualityPlan | 共享三档排序与实际返回判定。全局仅本地优先于单曲来源。高档不足逐级往下，低档未找到时可保留原文件 |
| AudioRack、SoundPanel、SoundProfile | 会话内动态处理、参数限制、预设、输出路由。动态均衡采用压缩器，单峰曲线用频带近似，处理失败保留原声 |
| Library、CatalogDb、State、Backup | 按槽位稳定追加曲目，索引按需构建。SQLite 单写线程、事务、WAL。State 解码，Backup 负责可移植 JSON |
| DownloadQueue、Prefs、DownloadService | 可持久化任务和分批恢复。普通授权文件按原任务目录核对，失败重试从单首重新开始 |
| DeviceExport、MediaKind、Files | 用户授权的文档目录、普通音频头识别、本地 MP3 复制。可追加和改名的目录使用临时文件，恢复前比对前缀 |
| ReleaseCheck | 读取手动选择的 APK，对照本机应用包名、证书与版本。不会自动安装 |

## 改动时要保持的约定

- 音源获取由现有平台适配器负责。用户账号仅用于对应服务。没有可播放权限、仅短预览或链接失效时，要保留可用音源或明确失败。请勿提交 Cookie、下载直链、账号截图或受保护文件。
- 热切换给每次准备分配代次。候补准备好后按当前播放点重新校准。用户在准备中暂停时保持暂停。新请求取消旧候补，不替换已工作的主播放器。顺序本地预载与换音质共用候补，只有一条路径可以接管。
- 修改曲目持久字段后调用 `lib.mark(index)`。修改队列使用 `lib.setQueue` 或增加 queueVersion。资料库结构变化时调用 `media.store()`。正在播放时每 5 秒记录断点，暂停、拖动后及退出服务时也记录。
- 歌词展示只使用歌词时间标签。内置器乐使用听音导览测试交互。导入文件使用系统长期读取权限。云盘、被移动的文件或已撤销授权的目录可能需要重新选择。
- 本地模式下测试空账号启动、网络断开和远端未就绪的分支。官方授权变化需重做端到端测试，见 [QA](QA.md)。

## 发布与密钥

正式证书 SHA-256 为 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`。仓库只保存公钥指纹。发布者在可信机器从独立备份载入私钥与密码文件，将路径配置到 FLOW_KEYSTORE 和 FLOW_PASSWORD_FILE，口令放在密码文件第一行。避免把口令输入命令行参数、日志、提交或聊天消息。

1. 同步更新 AndroidManifest.xml 和 app/build.gradle 的版本，递增 versionCode。保证新安装包文件名未发布过。
2. 完成测试和预览后执行以下命令。release.sh 核查证书，构建、签名、检查包，更新 README 顶部和 downloads 文件。已发布的同版本文件不可覆盖。
3. 复核暂存文件、校验值、文档和安装入口，随后一并提交到私有仓库。每次推送后读回 README 和 APK 核对文件版本和内容。

```bash
bash tools/release.sh
python3 tools/readme_apk.py --check
git add README.md downloads/ app/ tools/ tests/ docs/ SYNC.md
git diff --cached --check
python3 tools/readme_apk.py --staged
```

GitHub Actions 只使用临时密钥编译预览包。Actions 的测试产物与 README 发布入口独立。不要用临时包替换正式包。本次没有向 GitHub 写入私钥或修改 Secrets。

[历史交接](https://github.com/lishangyin2008/shangyin_music/blob/2e4f9eabc9c1d1cd1c75d4fdb012a3c30dbfbd92/docs/HANDOFF.md)　·　[下一阶段](PLAN.md)
