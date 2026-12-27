# ShangyinMusic（商隐音乐 · 原 Flow）

<!-- flow-apk:start -->
## [下载安卓安装包 · Flow-0.5.0.apk](https://github.com/lishangyin2008/shangyin_music/raw/refs/heads/main/downloads/Flow-0.5.0.apk)

Android 9 及以上　·　8.1 MiB　·　测试签名版　·　[打开文件页](downloads/Flow-0.5.0.apk)
<!-- SHA-256 7f2fd9e086a1d8a6fa7924f9c284be636f660122f6fba2f41a03399d01d4b282 -->
<!-- flow-apk:end -->

私有仓库，请先登录有访问权限的 GitHub 账号。如果手机没有自动下载，打开上方文件页，点右上角的下载图标。

<img src="docs/ui/app-icon.png" width="76" align="left" alt="ShangyinMusic 图标">

竖屏听歌、同步滚动歌词、管理收藏、统一查看本机自建 / 网易云创建与收藏 / QQ 音乐歌单，再把本地 MP3 带到随身听。**0.5.0 全面重构克制烟熏液态玻璃视觉（告别浮夸浅蓝高光，支持跟随当前封面动态取色 / 珊瑚红 / 极简银白）；去掉首页多余 `＋` 号改为零延迟长按主卡换卡；所有弹层重设计为 2×2 / 3-up Bento 网格与 Apple Inset Grouped 分组样式；新增完整「设置中心」、持久化「下载任务队列（暂停/继续/重试/进度条）」、播放页「同步 LRC 歌词」、单曲手动音源切换与 JSON 备份导入导出。**

<br clear="left"/>

<p align="center">
<img src="docs/ui/home.png" width="30%" alt="首页叠卡">
<img src="docs/ui/next.png" width="30%" alt="滑动到下一张卡片">
<img src="docs/ui/playing.png" width="30%" alt="全屏播放">
</p>

以上预览由同一套界面代码绘制。手机系统字体、状态栏和手势安全区会影响实际间距。 [模拟器实测首页](docs/ui/android9-home.png)　[全屏播放器](docs/ui/android9-player.png)

[观看 12 秒滑卡与播放页演示](docs/ui/motion.mp4)　·　静音，按界面代码离线生成。

## 手机安装

打开下载的 APK，按系统提示安装「ShangyinMusic」。这是测试签名版，签名冲突时请保留旧应用和里面的资料。[文件摘要和证书信息](docs/QA.md) 可用于核验。0.5.0 云编译预览包使用临时测试签名，不能直接覆盖安装旧版；全新安装不受影响。如需固定覆盖升级，请仓库所有者在 GitHub Secrets 中配置签名密钥。

如果想试双来源收藏，用 [两份模拟清单](examples/README.md) 就能体验完整匹配流程，无需提供账号信息。

## 先试这几件事

1. 左右滑动首页大卡片。留意播放栏和首页标签保持原位。点圆形播放键原地试听，点封面打开播放器。
2. 点首页右上角 **＋ → 本地音乐**，选择一首或多首歌直接加入卡片。再次点加号可自由勾选，至少保留一张。
3. 点底部播放栏展开，拖动进度条、左右滑动切歌、点爱心收藏。下滑收起。点右上角 **…** 查看真实文件参数，选择下一次播放时的音质偏好。
4. 进入 **资料库 → ＋** 导入音频或清单。在 **搜索** 中查歌名、歌手、专辑，或筛选网易云和 QQ 音乐来源。
5. 用 OTG 接入播放器，进入 **设备** 勾选 MP3，选播放器内的 Music 子文件夹并确认。第一次建议先传一首，在播放器上确认中文和排序方式。
6. 点击首页 / 搜索 / 资料库右上角的 **账号图标**（或在 **资料库 → ＋ → 绑定网易云 / QQ 音乐账号**）：点 **「扫码 / 手机号登录（推荐）」** 或 **「QQ / 微信扫码登录（推荐）」** 在内置官方网页中完成扫码或短信验证码登录（可随时切换桌面扫码版 / 移动版），完成后点右上角 **「完成绑定」** 即可自动读取登录态。下方仍保留手动粘贴 Cookie 备用入口；默认仅存本次内存，可选 Android Keystore 硬件加密记住本机。
7. 在 **搜索** 页输入关键词即可**同时搜索本地、网易云与 QQ 音乐**，自动合并同一录音；点击在线结果可立即播放（失败自动切换另一平台音源）、加入自建歌单或收藏。在 **资料库 → 歌单** 中可创建、重命名、删除并播放自建歌单。

## 目前能听哪些歌

- 可直接播放内置试听曲以及系统解码器支持、经你授权选择的本地音频。可在同一队列中混排，支持循环、单曲循环、随机播放和媒体按键。
- 网易云、QQ 音乐是导入清单的来源标记。歌名、歌手、版本和时长足够匹配时，两份清单可以合成一条，再关联本地录音。标有“仅清单”的项目可以收藏，未关联音频时不会入队。
- **0.3.0 / 0.3.1 双平台接口、内置网页登录与在线播放**：已建立 `LoginActivity`（官方网页扫码 / 手机号验证码登录）、`Netease.provider()`、`QqMusic.provider()`、`UnifiedSearch` 与 `AuthManager`（Keystore AES/GCM 可选加密保存）。搜索页并发检索网易云与 QQ 音乐并按 `TrackMatcher` 智能合并；播放时本地优先，无本地或失效时自动尝试网易云 → QQ 音乐完整直链（跳过试听、不向 CDN 发送 Cookie）。QQ 音乐会员加密直链受平台授权限制，无直链时自动回退并提示原因。
- **NCM 解密**：选择本地 `.ncm` 文件后，按 NCM 容器内的密钥和音频头解出原始 MP3/FLAC/M4A/OGG/WAV，写入所选文件夹并加入资料库。歌名、歌手、专辑和时长取自 NCM 元数据；不会向解密后的文件重写内嵌封面标签。
- HD、无损和 Hi-Res 是偏好。播放器按实际文件展示，缺档不会升采样。设备页只列出导入的标准 MP3，不导出内置曲或自动转码。

## 文档

| 要看什么 | 入口 |
| --- | --- |
| 交互和版本路线 | [产品策划书](docs/PLAN.md) |
| Listen 1、LX Music 调研，跨平台播放条件与设计 | [移植研究报告](docs/PORTING.md) |
| 工程目录、打包、同步、接手与回退 | [开发交接](docs/HANDOFF.md) |
| 测试结论与未验证项 | [验证报告](docs/QA.md) |
| 当前进度和下一项工作 | [同步记录](SYNC.md) |
| 清单格式和复现实例 | [双来源样例](examples/README.md) |
| 许可、素材、用户数据 | [来源声明](NOTICES.md) |

## 构建

将工程根目录导入 Android Studio。使用 JDK 17 或 21、SDK Platform 35 和 Build Tools 35.0.0。Android 9 及以上可安装。便携命令行构建不依赖 Gradle 在线下载。

~~~bash
export ANDROID_HOME=/path/to/android-sdk
bash tools/build.sh
bash tools/check-apk.sh
bash tools/render.sh 1
~~~

命令行 APK 位于 out/android/Flow.apk。请用同一把签名密钥覆盖升级。不要提交私钥、登录状态或个人歌单。

没有 Bash 时可以用 `python tools/check_apk.py out/android/Flow.apk` 做同样的离线检查（需要设置 `ANDROID_SDK_ROOT` 或 `ANDROID_HOME` 以及 `JAVA_HOME`）。

<p align="center">
<img src="docs/ui/settings.png" width="23%" alt="设置中心">
<img src="docs/ui/import.png" width="23%" alt="统一添加 Bento 面板">
<img src="docs/ui/downloads.png" width="23%" alt="下载任务队列">
<img src="docs/ui/lyrics.png" width="23%" alt="同步歌词视图">
</p>
