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
