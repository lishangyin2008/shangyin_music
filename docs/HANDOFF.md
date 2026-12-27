# 接手商隐音乐 0.8.0

请从 [README](../README.md) 下载当前版本。包名 `studio.flow.music`，入口 `studio.flow.Main`，versionCode 12。最低 API 28，目标 API 35。0.5 使用另一张证书，本次按用户选择全新安装。此后的同包名升级要沿用 0.8 的签名。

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
- 修改曲目持久字段后调用 `lib.mark(index)`。修改队列使用 `lib.setQueue` 或增加 queueVersion。资料库结构变化时调用 `media.store()`。正在播放时每 10 秒记录断点，暂停、拖动后及退出服务时也记录。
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

现有 GitHub Actions 在未配置对应密钥时可能使用临时签名。Actions 的测试产物与 README 发布入口独立。不要用临时包替换正式包。本次没有向 GitHub 写入私钥或修改 Secrets。

[历史交接](https://github.com/lishangyin2008/shangyin_music/blob/2e4f9eabc9c1d1cd1c75d4fdb012a3c30dbfbd92/docs/HANDOFF.md)　·　[下一阶段](PLAN.md)
