# 商隐音乐 · 流音 Flow

<!-- flow-apk:start -->
## [下载安卓安装包 · Flow-0.2.2.apk](https://github.com/lishangyin2008/shangyin_music/raw/refs/heads/main/downloads/Flow-0.2.2.apk)

Android 9 及以上　·　8.0 MiB　·　测试签名版　·　[打开文件页](downloads/Flow-0.2.2.apk)
<!-- SHA-256 cc349e35481f5f504d051ac6c7bdbcd2d5f8c98e24756888af52a49e3c9b8224 -->
<!-- flow-apk:end -->

私有仓库，请先登录有访问权限的 GitHub 账号。如果手机没有自动下载，打开上方文件页，点右上角的下载图标。

竖屏听歌、管理收藏、整理两份平台清单，再把能播放的本地 MP3 带到随身听。**0.2.2 彻底重构首页卡片为纳秒级 `Choreographer` vsync 连续物理动画（双向无缝跟手、甩动投影惯性、零 `clipPath` 性能优化、60 fps 动效视频），并升级网易云歌单下载支持 6 档音质 × 5 种输出格式（原格式 / MP3 / M4A / FLAC / WAV）、自动解密 NCM 及纯 Java MP3 真编码（含 UTF-16 中文标签）**。内置 4 首各约 32 秒的原创试听曲，首次打开即可试用。

<p align="center">
<img src="docs/ui/home.png" width="30%" alt="首页叠卡">
<img src="docs/ui/next.png" width="30%" alt="滑动到下一张卡片">
<img src="docs/ui/playing.png" width="30%" alt="全屏播放">
</p>

以上预览由同一套界面代码绘制。手机系统字体、状态栏和手势安全区会影响实际间距。 [模拟器实测首页](docs/ui/android9-home.png)　[全屏播放器](docs/ui/android9-player.png)

[观看 12 秒滑卡与播放页演示](docs/ui/motion.mp4)　·　静音，按界面代码离线生成。

## 手机安装

打开下载的 APK，按系统提示安装「流音」。这是测试签名版，签名冲突时请保留旧应用和里面的资料。[文件摘要和证书信息](docs/QA.md) 可用于核验。0.2.2 云编译预览包使用临时测试签名，不能直接覆盖安装旧版；全新安装不受影响。如需固定覆盖升级，请仓库所有者在 GitHub Secrets 中配置签名密钥。

如果想试双来源收藏，用 [两份模拟清单](examples/README.md) 就能体验完整匹配流程，无需提供账号信息。

## 先试这几件事

1. 左右滑动首页大卡片。留意播放栏和首页标签保持原位。点圆形播放键原地试听，点封面打开播放器。
2. 点首页右上角 **＋ → 本地音乐**，选择一首或多首歌直接加入卡片。再次点加号可自由勾选，至少保留一张。
3. 点底部播放栏展开，拖动进度条、左右滑动切歌、点爱心收藏。下滑收起。点右上角 **…** 查看真实文件参数，选择下一次播放时的音质偏好。
4. 进入 **资料库 → ＋** 导入音频或清单。在 **搜索** 中查歌名、歌手、专辑，或筛选网易云和 QQ 音乐来源。
5. 用 OTG 接入播放器，进入 **设备** 勾选 MP3，选播放器内的 Music 子文件夹并确认。第一次建议先传一首，在播放器上确认中文和排序方式。
6. 进入 **资料库 → 右上角 ＋ → 网易云歌单链接下载**：可一键粘贴歌单链接（支持分享文本和歌单 ID），可选填 `MUSIC_U=...` Cookie，自由选择 **音质**（标准 128k / 极高 320k / 无损 FLAC / Hi-Res / 高清臻音 / 超清母带）与 **输出格式**（原格式 / MP3 / M4A / FLAC / WAV），默认勾选“自动解密 NCM 并输出所选格式”。同一面板里的 **解密 NCM 文件** 也可单独多选本地 `.ncm` 解密输出。

## 目前能听哪些歌

- 可直接播放内置试听曲以及系统解码器支持、经你授权选择的本地音频。可在同一队列中混排，支持循环、单曲循环、随机播放和媒体按键。
- 网易云、QQ 音乐是导入清单的来源标记。歌名、歌手、版本和时长足够匹配时，两份清单可以合成一条，再关联本地录音。标有“仅清单”的项目可以收藏，未关联音频时不会入队。
- **0.2.0 已接入网易云歌单链接下载**：调用网易云公开接口读取歌单及歌曲播放地址，逐首下载为 MP3（优先 320 kbps，回退 128 kbps），写入用户通过系统文件选择器指定的文件夹，并加入资料库。仅返回试听片段的曲目会被跳过；已下架、无版权或当前账号无权完整播放的曲目会在结果报告中列出。可选填自己的 `MUSIC_U` Cookie 尝试更多会员曲目，Cookie 只保存在本次内存，不写入磁盘。QQ 音乐在线搜索、账号和会员串流仍未接入。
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
<img src="docs/ui/cards.png" width="23%" alt="管理首页卡片">
<img src="docs/ui/search.png" width="23%" alt="跨清单搜索">
<img src="docs/ui/library.png" width="23%" alt="资料库">
<img src="docs/ui/device.png" width="23%" alt="设备">
</p>
