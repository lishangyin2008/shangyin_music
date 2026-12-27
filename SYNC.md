# 同步与接手记录

更新于 2026-12-27　·　Android 0.3.0（ShangyinMusic）　·　主分支 main

**接手入口**　[工程交接](docs/HANDOFF.md)　[验证报告](docs/QA.md)　[策划书](docs/PLAN.md)　[移植研究](docs/PORTING.md)　[清单样例](examples/README.md)　[素材与隐私](NOTICES.md)

## 这一版的状态

| 项目 | 现状 |
| --- | --- |
| 品牌与主包 | **ShangyinMusic**（原 Flow / 流音），全新猫耳耳机自适应图标；[从 README 下载](README.md) · Flow-0.3.0.apk，`studio.flow.music`，`versionCode 7`，Android 9 起，云编译临时测试签名 |
| 动效与手感 | **彻底移除长按选中/浮起**；按下轻缩、松手 Q 弹回弹、零等待直接滑动；底部播放器**卡片式跃入展开**（共享封面飞跃放大）、**左/右滑换歌连续横向动画**、**全按钮欠阻尼弹性动效**、60 fps 动效视频 |
| 接口、账号与歌单 | **新增双平台账号绑定页（`AuthManager` 支持 Keystore 加密记住或仅内存）、独立 `QqMusic.java` 与 `Netease.provider()`、`UnifiedSearch` 同时搜索网易云 & QQ 音乐并智能合并、自建歌单 CRUD（创建/重命名/删除/加歌/播放）与 `Playback` 自动音源切换** |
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
| [befab63](https://github.com/lishangyin2008/shangyin_music/commit/befab63) | **0.2.1** Bug 修复、苹果式阻尼动画、长按浮起滑卡、增强液态玻璃、`TrackMatcher` 引擎与 GitHub Actions 云编译 |
| [24fd9e6](https://github.com/lishangyin2008/shangyin_music/commit/24fd9e6) | **0.2.2** `Choreographer` 连续动画、6 档音质 × 5 种格式与自动 NCM 解密转码 |
| feat/0.3.0-shangyin-music | **0.3.0** 更名 **ShangyinMusic** & 新猫耳耳机图标、去长按弹性滑卡、卡片式跃入展开、左滑换歌动画、全按钮弹性、`AuthManager`、双平台同时搜索、自建歌单与自动换源播放 |

## 最近一次回归

0.3.0 云编译验证（GitHub Actions Run `52060353807`）：`FlowTest` **376 项断言通过**（含双平台搜索合并保留双 ID、自建歌单 CRUD、卡片跃入展开与左滑换歌帧绘制）；APK（8,459,616 字节）通过签名、对齐、权限、自适应图标与未压缩 MP3 检查；已刷新 8 张预览图、60 fps 动效视频并目检跃入展开与换歌中间帧。**0.3.0 尚未在 Android 真机或模拟器安装运行**。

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
