# 同步与接手记录

更新于 2026-12-27　·　Android 0.2.1　·　主分支 main

**接手入口**　[工程交接](docs/HANDOFF.md)　[验证报告](docs/QA.md)　[策划书](docs/PLAN.md)　[移植研究](docs/PORTING.md)　[清单样例](examples/README.md)　[素材与隐私](NOTICES.md)

## 这一版的状态

| 项目 | 现状 |
| --- | --- |
| 仓库 | lishangyin2008/shangyin_music，私有。主分支保留本代代码、图稿、动效、样例、GitHub Actions 云编译工作流与脚本 |
| 主包 | [从 README 下载](README.md) · Flow-0.2.1.apk，`studio.flow.music`，`versionCode 5`，Android 9 起，云编译临时测试签名（与 0.1.2 / 0.2.0 不同，全新安装不受影响）。文件摘要见验证报告 |
| 产品形态 | 竖屏原生 Java + Android Canvas，前台媒体服务。离线播放与管理；0.2.0 起可联网下载网易云歌单、解密本地 NCM（已移除文档中“不移植加密文件处理”限制）；0.2.1 升级苹果式弹簧动画、长按浮起滑卡与增强液态玻璃 |
| 交互与视觉 | `Spring.java` 物理阻尼引擎驱动卡片按压弹性、长按浮起拖拽切卡、甩动动量结算、底栏液态胶囊滑动、分段条滑块、弹层/全屏播放器圆角转场、播放态封面呼吸与主题色温平滑过渡；静止自动停表 |
| 双平台匹配 | 新增独立子包 `studio.flow.match.TrackMatcher`，支持多歌手分隔符、`feat.` 剥离、繁简对照、版本词强守卫、时长梯度分级与批量对账报告，已接入 `Library.add` 与 `Library.previewImport` |
| 音乐与下载 | 4 段原创试听、本地导入、混合队列、收藏（含 `snapshot_backup` 防清空备份）、音质偏好；网易云歌单批量下载（含 Android 15 `onTimeout`、取消动作、`platform:trackId` 防重下、跨站重定向剥离 Cookie）与 NCM 解密 |
| 设备 | 选取目录后原样复制已导入的 MP3，跳过目标同名文件，不转码。真实 OTG 设备待测 |
| 尚未交付 | 独立 `provider`（网易云/QQ）模块化封装、QQ 音乐在线能力、统一播放跨平台自动换源、账号授权管理、断点续传/并发下载、MP3 转码、真机（S23 Ultra）验证、正式固定签名托管 |

## 关键提交

| 提交 | 作用 |
| --- | --- |
| [417a35e](https://github.com/lishangyin2008/shangyin_music/commit/417a35ecca4436ff45e7cb3723791db24062c843) | 封面、试听曲、可复用界面和预览 |
| [a5dab0a](https://github.com/lishangyin2008/shangyin_music/commit/a5dab0aa01be0d35138868d7db88e2cfbdbd5e45) | Android 工程与本地数据 |
| [c4b2307](https://github.com/lishangyin2008/shangyin_music/commit/c4b23079242050a57a0888edee172875e02cf4c0) | 手势、播放与系统接入 |
| [907363d](https://github.com/lishangyin2008/shangyin_music/commit/907363db0b960c02d252ae5148e2939a8532e1e3) | 0.1.1 的卡片添加、搜索与回归用例 |
| [189d3a4](https://github.com/lishangyin2008/shangyin_music/commit/189d3a4dbc79b73ba010f9c7613bbf495014bd1c) | **0.1.2 安装包源码基线**，修正系统安全区并增强测试 |
| [4755e82](https://github.com/lishangyin2008/shangyin_music/commit/4755e82c9cffdd384a8adb90f438b12c2ceb65f2) | 交接、策划、开源调研、来源声明与预览视频 |
| [26b7dda](https://github.com/lishangyin2008/shangyin_music/commit/26b7dda) | 0.1.2 README 下载入口与发布；0.2.0 改动基线 |
| [db49ddf](https://github.com/lishangyin2008/shangyin_music/commit/db49ddf) | **0.2.0 安装包源码基线**：网易云歌单下载与 NCM 解密 |
| feat/0.2.1-polish-match | **0.2.1** Bug 修复、苹果式阻尼动画、长按浮起滑卡、增强液态玻璃、`TrackMatcher` 引擎与 GitHub Actions 云编译 |

0.2.1 新增 `.github/workflows/build.yml`、`Spring.java`、`match/TrackMatcher.java`；升级 `Brush`/`AndroidBrush`/`Preview`/`Studio`/`FlowView`/`Walkthrough`、`Library`/`State`/`Playback`/`DownloadService`/`Netease`/`Main`、`tools/build.sh`/`render.sh`/`motion.sh` 与 `FlowTest.java`；删去 `PORTING.md` 中“不移植加密文件处理”限制。

## 最近一次回归

0.2.1 云编译验证（GitHub Actions Run `52053710288`）：`FlowTest` **339 项逻辑、匹配引擎与版式/动画中间帧断言通过**；APK（7,942,937 字节）通过签名、对齐、权限、素材与未压缩 MP3 存储检查；已刷新 8 张 UI 预览图与 12 秒动效视频并目检。**0.2.1 尚未在 Android 真机或模拟器上安装运行**，S23 Ultra 120Hz 触控/长按震动手感、SAF 下载/解密、通知取消、Android 15 `onTimeout` 与真实 OTG 设备仍待实测。

## 当前优先级

1. 在 Galaxy S23 Ultra（或测试机）上实测 0.2.1：检查长按卡片浮起拖拽、按压弹性、全屏/弹层转场、底栏液态胶囊滑动流畅度与震动反馈，并验证短歌单下载、取消按钮、NCM 解密与 OTG 复制。
2. 在 GitHub Repository Secrets 配置固定签名密钥（`FLOW_KEYSTORE_BASE64` 等），后续云编译自动使用同一签名实现覆盖升级。
3. 推进 `0.3.0` 模块化架构：建立 `provider.netease` / `provider.qq` 独立接口、统一搜索与自动音源切换（`QueueCoordinator` + `PlaybackAdapter`）、账号授权管理、断点续传/并发下载与 MP3 转换导出。
4. 补充无障碍虚拟节点与更多机型安全区回归；继续保留离线模式、首页叠卡与固定底栏。

## 交接时可直接使用的说明

> 从 main 读取 README、SYNC、docs/QA 和 docs/HANDOFF。保持首页叠卡独立于播放队列和固定底栏。复现两份 CSV 导入后 6 条合成 5 条的用例，确认爱心不丢。先保护现有数据，再迭代。每次交付分别记录已实测、仅设计和未验证部分。不要把账号、私钥或个人媒体放进 Git。

## 每轮同步

- 每次提交都要保留 README 顶部的 APK 直链和备用文件页。应用更新时一并提交对应安装包，纯文档修改沿用已验证版本。提交前运行 `python3 tools/readme_apk.py --staged`，推送后从远端核对文件。详见 [交接手册](docs/HANDOFF.md)。
- 记录原始分支、基线 SHA、目的和受影响文件。保留并核对其他人的提交。
- 运行构建、APK 检查和布局测试。改 UI 时更新预览并在模拟器或真机复测，写明设备型号和 Android 版本。
- 更新主包版本、测试包哈希、关键问题和下一步。核对文档中的相对链接和示例。普通提交后从远端读回验证。
- 此文件用于工程进度交接。应用不会把用户收藏或音乐同步到 GitHub。
