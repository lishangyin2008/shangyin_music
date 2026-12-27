# 同步与接手记录

更新于 2026-12-27　·　Android 0.2.0　·　主分支 main

**接手入口**　[工程交接](docs/HANDOFF.md)　[验证报告](docs/QA.md)　[策划书](docs/PLAN.md)　[移植研究](docs/PORTING.md)　[清单样例](examples/README.md)　[素材与隐私](NOTICES.md)

## 这一版的状态

| 项目 | 现状 |
| --- | --- |
| 仓库 | lishangyin2008/shangyin_music，私有。主分支保留本代代码、图稿、动效、样例和脚本 |
| 主包 | [从 README 下载](README.md) · Flow-0.2.0.apk，studio.flow.music，versionCode 4，Android 9 起，测试签名（新预览证书，不能覆盖 0.1.2）。文件摘要见验证报告 |
| 产品形态 | 竖屏原生 Java + Android Canvas，前台媒体服务。离线播放与管理；0.2.0 起可联网下载网易云歌单、解密本地 NCM。Cookie 只存在本次内存 |
| 音乐 | 四段原创试听、系统文件选择、混合队列、最近播放、收藏、音质偏好、本地文件候选重试；0.2.0 增加网易云歌单批量下载与 NCM 解密 |
| 资料库 | 网易云和 QQ 音乐两份 CSV 的来源筛选与本地搜索，同一录音保留一份收藏。下载和解密结果按元数据关联后加入资料库；仅清单项目不能播放 |
| 设备 | 选取目录后原样复制已导入的 MP3，跳过目标同名文件，不转码。真实 OTG 设备待测 |
| 尚未交付 | 网易云在线搜索、QQ 音乐在线能力、账号登录界面、断点续传/并发下载、真机下载与解密验证、正式签名 |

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

0.2.0 新增 `DownloadService.java`（dataSync 前台服务）、`Netease.java`（歌单/播放地址/下载）、`Ncm.java`（NCM 容器解密）、`PlaylistLink.java`（链接与 Cookie 归一化）；扩展 `Main.java`、`Files.java`、`Studio.java`、`FlowTest.java` 与检查脚本。NCM 算法来源和许可证见 NOTICES。

## 最近一次回归

0.2.0 离线验证：FlowTest 308 项逻辑与版式断言通过；APK 通过签名、对齐、权限、素材和存储方式检查。真实 NCM 样本的解密音频帧与 taurusxin ncmdump 2.0.1 输出逐字节一致；用 Java 客户端真实读取了热歌榜 200 首并下载了一首 320 kbps MP3。**0.2.0 尚未在 Android 设备或模拟器上运行**，SAF 写入、通知、后台保活和失败恢复等待真机验证。0.1.2 的 Android 9 模拟器回归记录保留在 docs/QA.md 历史段。

## 当前优先级

1. 在测试手机或模拟器上先装 0.2.0：用短歌单验证粘贴链接、Cookie 可选、选择文件夹、通知权限、前台服务、下载完成加入资料库、重复下载跳过、失败报告和本地 NCM 多选解密。再测锁屏、断网、切后台、取消和空目录。
2. 找回 0.1.2 的原始测试私钥。若找不到，0.2.0 只能全新安装，先给用户备份收藏和资料库；之后再安排签名托管与数据迁移。
3. 在真实设备上验证 0.2.0 后，再评估并发下载、断点续传、失败重试、音质选项、NCM 内嵌标签/封面写回。QQ 音乐在线能力仍未接入。
4. 继续保留离线模式、首页叠卡与固定底栏；补充系统无障碍和更多设备的布局回归。

## 交接时可直接使用的说明

> 从 main 读取 README、SYNC、docs/QA 和 docs/HANDOFF。保持首页叠卡独立于播放队列和固定底栏。复现两份 CSV 导入后 6 条合成 5 条的用例，确认爱心不丢。先保护现有数据，再迭代。每次交付分别记录已实测、仅设计和未验证部分。不要把账号、私钥或个人媒体放进 Git。

## 每轮同步

- 每次提交都要保留 README 顶部的 APK 直链和备用文件页。应用更新时一并提交对应安装包，纯文档修改沿用已验证版本。提交前运行 `python3 tools/readme_apk.py --staged`，推送后从远端核对文件。详见 [交接手册](docs/HANDOFF.md)。
- 记录原始分支、基线 SHA、目的和受影响文件。保留并核对其他人的提交。
- 运行构建、APK 检查和布局测试。改 UI 时更新预览并在模拟器或真机复测，写明设备型号和 Android 版本。
- 更新主包版本、测试包哈希、关键问题和下一步。核对文档中的相对链接和示例。普通提交后从远端读回验证。
- 此文件用于工程进度交接。应用不会把用户收藏或音乐同步到 GitHub。
