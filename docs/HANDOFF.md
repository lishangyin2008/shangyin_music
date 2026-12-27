# 工程交接手册

适用版本 0.5.0（ShangyinMusic）　·　Android　·　2026-12-27

接手先看 [SYNC.md](../SYNC.md) 与 [验证报告](QA.md)，再看 [策划书](PLAN.md) 和 [音源移植研究](PORTING.md)。请在现有项目上迭代，保持用户已有的收藏与首页布局。

## 取代码与回传

仓库为 [lishangyin2008/shangyin_music](https://github.com/lishangyin2008/shangyin_music)，主分支 main。首次使用已有权限的 GitHub 账号克隆。已有工程先检查工作区。如果有未提交的个人改动，单独保留，避免切换分支时覆盖。

~~~bash
git clone https://github.com/lishangyin2008/shangyin_music.git
cd shangyin_music
git status --short
git fetch origin
git log -5 --oneline
git pull --ff-only origin main
~~~

每次从最新 main 新开功能分支，提交时只暂存选定文件。检查差异、构建和回归后常规推送。多人更新导致快进失败时先核对两边差异，禁止用强推覆盖另一方。合并前把 SYNC.md 里的版本、实测设备、已知问题和下一步一起更新。

## 运行和打包

使用 JDK 21 开发，Java 源级别 8，API 28 起，compileSdk 和 targetSdk 均为 35。仓库包含 Gradle 8.9 Wrapper 和 AGP 8.7.3。Android Studio 打开根目录即可导入，首次使用在线 Gradle 构建需要对应依赖。Windows 可在 PowerShell 执行 ./gradlew.bat :app:assembleDebug。标准调试包在 app/build/outputs/apk/debug 下。

已验证的备用路径只使用安装好的 Android SDK、JDK、Bash、zip 和常用命令行工具。请把 ANDROID_HOME 指向有 platforms/android-35 和 build-tools/35.0.0 的 SDK 根目录。若同时设置 ANDROID_SDK_ROOT，脚本优先使用后者。0.2.1 起同时提供 **GitHub Actions 云编译工作流**（`.github/workflows/build.yml`），在 Ubuntu runner 上自动执行 `FlowTest`、刷新预览图与动效视频、构建 APK 并运行 `check-apk.sh`。

- 如需在云编译中使用固定签名覆盖升级，请在仓库 Secrets 中配置 `FLOW_KEYSTORE_BASE64`、`FLOW_KEYSTORE_PASS`、`FLOW_KEY_ALIAS`、`FLOW_KEY_PASS`，切勿把私钥提交进 Git。未配置时工作流使用临时测试签名。
- `tools/build.sh`、`tools/render.sh`、`tools/motion.sh` 已支持递归编译 `app/src/main/java` 下的子包（如 `studio/flow/match/`）。

~~~bash
export ANDROID_HOME="$HOME/Android/Sdk"
bash tools/build.sh
bash tools/check-apk.sh
bash tools/render.sh 1
bash tools/motion.sh
~~~

- build.sh 将未压缩 MP3 放进 APK，便于 AssetFileDescriptor 按偏移读取。它使用 aapt2、javac、d8、zipalign、apksigner，生成 out/android/Flow.apk。
- check-apk.sh 另需 Python 3。检查签名、对齐、包信息、权限白名单、资源内容与 MP3 的存储形式。发布时同步更新 Manifest 与 app/build.gradle 的版本。
- 没有可用的 Bash 时，`python tools/check_apk.py out/android/Flow.apk` 执行同样的离线检查；readme_apk.py 会优先调用它。两者都需要 `JAVA_HOME` 和 `ANDROID_SDK_ROOT`（或 `ANDROID_HOME`）。
- render.sh 运行 [FlowTest](../tests/FlowTest.java)，随后刷新 docs/ui 下的 8 张图。桌面需要 Noto Sans CJK SC。若字体环境不同，提交前逐张检视预览变化。
- motion.sh 通过 FFmpeg 和 libx264 输出 out/Flow-Motion.mp4。脚本模拟动作时序，不能用它判断真实帧率或响应时间。

## 每次提交保留下载入口

README 第一屏放置 GitHub 下载直链和相对文件链接。使用仓库登录态下载，链接里不要包含临时授权参数。更新应用时先按上节构建，运行 `python3 tools/readme_apk.py --update`。脚本校验 out/android/Flow.apk，复制到 downloads 下的版本文件，并刷新 README 的下载区。已发布的同名包若与新包内容不同，请递增版本号再构建。纯文档提交直接沿用已发布的包。

将本次变动连同 README 与新包一起暂存。每次提交前运行 `python3 tools/readme_apk.py --staged`，从 Git 暂存区核对链接、版本、文件大小和 SHA-256。推送后用有权限的账号核对远端 main 分支的 README 和对应 APK。安装包放在仓库里，签名密钥仍由所有者单独保存。

## 签名与版本

应用 ID 为 studio.flow.music，入口类 studio.flow.Main，服务 studio.flow.Playback。工程类在 studio.flow 包下，这是有意区分。

命令行构建使用 FLOW_DEBUG_KEY，默认位于用户主目录 .android/flow-debug.jks，缺失时会生成新的测试密钥。预览证书仅供测试，仓库不保存私钥。本次构建环境没有持久托管承诺。Android Studio 默认调试签名可能不同。要保留应用数据覆盖升级，须使用同一包名、相同签名和不降低的版本号。**请勿为了装包直接卸载有收藏的版本**。当前还没有一键导出收藏，优先保留原始音频和清单，正式测试前应加入数据备份并设立由仓库所有者管理的签名。

## 模块与数据路径

以下源文件均在 [app/src/main/java/studio/flow](../app/src/main/java/studio/flow) 内。

| 文件 | 责任 | 修改时优先检查 |
| --- | --- | --- |
| Main.java | Activity、绑定服务、输入法、系统文件选择与动作派发 | 导入回调晚到、旋转或进程重建、取消文件选择 |
| FlowView.java | 手势判定、动画、惯性滚动、系统安全区 | 左右滑卡与拖进度互斥，子视图延后挂载也能读根窗口边距 |
| Studio.java | 首页、底部播放栏、全屏、搜索、资料库、设备、弹层与点击区域 | 图形和点击区域同步变更，翻卡不改变 current 和 tab |
| Brush.java、AndroidBrush.java、Icons.java | 设备绘制、路径、封面与文字截断 | 桌面预览与手机画面保持一致，暗色图片上文字仍可辨认 |
| Library.java | 歌曲、来源、候选文件、匹配、CSV、收藏、队列和音质 | 版本歧义和仅清单状态，不能自动关联不确定录音 |
| Files.java | 文档授权、媒体元数据、封面缓存与复制 | 不取全盘权限，目标文件同名跳过，失败只清理本次新建的文件 |
| Playback.java | 前台服务、MediaSession、音频焦点和播放失败重试 | 旧回调不覆盖新曲，失焦、断开耳机、通知动作 |
| State.java | 快照保存、恢复及异常回退 | 索引完整性、迁移前备份、空队列与无效 URI |
| DownloadService.java | dataSync 前台服务：歌单逐首下载、NCM 多选解密、通知进度与结果汇总 | 后台线程、SAF 写入、失败跳过、完成前 running=false 的内存可见性 |
| Netease.java | 网易云公开接口客户端：歌单、详情补齐、播放地址、音频下载 | API 变化、`freeTrialInfo` 跳过、只把 Cookie 发往 music.163.com |
| Ncm.java | 纯 Java 流式 NCM 解密（AES-128-ECB 密钥/元数据、256 字节掩码） | 新容器字段、`metaLen=0`、异常长度上限、临时文件清理 |
| PlaylistLink.java | 歌单链接/分享文本/纯 ID 解析与 Cookie 归一化 | `playlist?id=`、`/playlist/`、用户分享文本 |
| Spring.java | 纯 Java 二阶阻尼弹簧、橡皮筋映射与 ARGB 混色 | 60/120Hz 子步长稳定性、静止停表、桌面预览兼容 |
| match/TrackMatcher.java | 双平台歌曲匹配引擎（繁简、分隔符、feat.、版本词约束、时长梯度、批量对账） | Live/Cover/Inst/Remix 不误合、歧义保留、`demo` 隔离 |
| DownloadOptions.java | 歌单下载 6 档音质、5 种输出格式与回退策略 | MP3 优先原生流、FLAC 不假升无损、格式维度去重键 |
| Mp3Encoder.java | 纯 Java MP3 编码（封装 `jump3r` `mp3/` + `mpg/`）与 UTF-16LE ID3v2.3 中文标签 | 剔除 `lowlevel/` 以兼容 Android、96kHz 自动降采样至 48kHz |
| AudioTranscoder.java | `MediaExtractor` + `MediaCodec` 解码并转码为 MP3 / M4A(AAC) / WAV(PCM) | 拒绝 DRM 保护流、支持取消与临时文件清理 |
| auth/AuthManager.java | 双平台账号绑定管理（内存模式 / Android Keystore AES-GCM 加密记住） | 脱敏显示、凭证不落日志、加密失败自动退回内存 |
| LoginActivity.java | 应用内官方网页登录页（网易云扫码/手机号、QQ/微信扫码，非导出 Activity） | Android 15 边到边安全区、预测性返回、禁用文件/内容访问、仅读目标域非空 Cookie |
| provider/OnlineTrack.java、MusicProvider.java、UnifiedSearch.java | 统一在线歌曲模型、平台接口契约与双平台并发搜索合并 | `TrackMatcher` 智能合并保留双方 ID、单端故障不阻塞另一端 |
| provider/RemotePlaylist.java | 外部平台歌单摘要模型（创建/收藏区分、曲目列表与下载链接） | 网易云 `/api/user/playlist` 拆分为我创建/我收藏，QQ 尽力读取 |
| Theme.java | 克制烟熏液态玻璃设计令牌与封面自适应强调色（跟随封面 / 珊瑚红 / 极简银白） | 对比度自动反色 `onAccent`，零浮夸蓝白渐变 |
| Lyrics.java | 纯 Java LRC 歌词解析、排序、多时间戳与译文合并 + 内存 LRU 缓存 | 二分定位毫秒索引，空/纯文本安全回退 |
| DownloadQueue.java | 纯 Java 下载任务队列状态机（零 `org.json` 依赖） | 排队/进行/暂停/完成/失败/取消、重试与清理已完成 |
| Prefs.java | 统一设置项与 `DownloadQueue` JSON 持久化 | 仅存非敏感偏好，账号凭证由 `AuthManager` 隔离管理 |
| Backup.java | 收藏与自建歌单增量 JSON 备份/恢复 | 绝不导出 Cookie/私钥/私密 URI，合并导入不清空原数据 |
| QqMusic.java | 独立 QQ 音乐接口模块（链接解析、Cookie 归一化、公开检索、`vkey` 直链尝试） | 无版权/受限诚实报错并交给自动换源，不泄露 Cookie |

### 0.2.0 下载与解密数据流

1. 资料库添加面板的“网易云歌单链接下载”打开 AlertDialog，输入链接和可选的 `MUSIC_U` Cookie；下一步用系统文件选择器选择输出文件夹，结果交给 `DownloadService`。
2. `Netease.playlist` 读取 `/api/v6/playlist/detail?id=…&n=1000`，用 `trackIds` 排序，缺失的曲目详情从 `/api/song/detail` 批量补齐；`Netease.resolve` 依次尝试 `exhigh` 和 `standard`，跳过带 `freeTrialInfo` 的试听地址。
3. 每首歌先下载到应用缓存，校验音频头，再通过 `Files.Tree` 写到用户选择的 SAF 文件夹；歌单文件名为 `0001 歌手 - 歌名.mp3`，同名已存在则跳过。可选的 `MUSIC_U` 只用于向 `music.163.com` 查接口，不发送给 CDN，也不落盘。
4. NCM 入口多选本地文件，`Ncm.decrypt` 流式写到缓存，识别 FLAC/MP3/M4A/OGG/WAV 后写入所选文件夹并加入资料库。NCM 元数据只用于资料库和文件名，不重写音频的内嵌标签/封面。
5. 成功后 `Main.finishDownload` 把 `DownloadService.results` 里的 Song 合并进 Library 并 `State.save`。`DownloadService.handled` 防止重复处理同一任务；下载服务进程死亡时未处理的进度与结果会丢，但已经写入文件夹的文件保留。

0.2.0 使用新的预览签名（证书与 0.1.2 不同）；当前环境没有 0.1.2 的原始签名私钥，因此 0.2.0 不能覆盖安装 0.1.2。真实 Android 设备上的下载/解密验证尚未完成，详见 QA.md。

可播放文件由系统文件选择器授予文档读取权。文件留在原位，应用持久化 content URI。外部移动文件或撤销授权可能使旧引用失效。应用私有 SharedPreferences 名为 library-v1，键为 snapshot。前四条是固定试听录音，其他录音按索引追加。deck、queue 和 history 引用索引，首版不支持直接删除、重排底层 songs 数组。最近播放最多 100 首。摄入大清单时需要评估界面线程上的索引与快照成本。

## 下一次开发的顺序

1. **持久化与迁移。** 用测试副本迁移至稳定录音 ID。先写新库并验证收藏、候选文件、首页、队列、历史的数量与关联，再切换读路径。旧快照暂存一版，崩溃重试要幂等。优先补收藏导入导出与用户主动解除误匹配。
2. **手机和随身听。** 通过 [样例](../examples/README.md) 跑清单到真实文件的路径。专建空测试文件夹，传一首、重复传、再多选。检查实际播放、曲序和文件哈希。增加批次进度、取消、写完校验与失败重试。
3. **可访问性和系统兼容。** 为自绘按钮补虚拟无障碍节点、焦点顺序、字体缩放和大触区，覆盖 Android 15/16、手势导航、三键导航及挖孔。锁屏播放按系统版本验证。
4. **平台适配。** 先核实双方可提供的 SDK、包名绑定和可用能力。分平台做独立测试，保留纯本地模式。接口或测试凭证不齐时，继续以模拟元数据覆盖队列和权限错误。不要把账号、私钥或服务密钥写进提交。

## 回退

代码使用 git revert 撤销具体提交并重新测试。已经发出的 Android 包如果要回滚功能，用相同签名和更高 versionCode 构建修复版。先确认旧代码可以读当前数据格式。保留旧快照，避免降级安装或清空应用数据。故障报告只保留 Android 版本、操作顺序、匿名错误类型和软件版本，移除完整 URI、用户歌名、账户和日志令牌。
