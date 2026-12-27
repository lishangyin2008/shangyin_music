# 同步与接手记录

更新于 2026-12-27　·　Android 0.5.0（ShangyinMusic）　·　主分支 main

**接手入口**　[工程交接](docs/HANDOFF.md)　[验证报告](docs/QA.md)　[策划书](docs/PLAN.md)　[移植研究](docs/PORTING.md)　[清单样例](examples/README.md)　[素材与隐私](NOTICES.md)

## 这一版的状态

| 项目 | 现状 |
| --- | --- |
| 品牌与主包 | **ShangyinMusic**（原 Flow / 流音），猫耳耳机自适应图标；[从 README 下载](README.md) · Flow-0.5.0.apk，`studio.flow.music`，`versionCode 11`，Android 9 起，云编译临时测试签名 |
| 视觉与交互 | **0.5.0 克制烟熏液态玻璃重构（`Theme.java`）**：去除夸张蓝白高光、塑料角标与卡通随身听图形；支持**跟随当前封面动态取色** / 珊瑚红 / 极简银白；去掉首页多余 `＋` 号，改为零拖拽延迟长按主卡（`460ms`，滑动立即取消）弹出「更换首页卡片」；`import`（2×2 Bento）、`onlineAction`（主按钮 + 3-up + 4 段音源条）、`quality`（3-up 音质卡）、`pickPlaylist`（2 列网格）全面告别单调竖排按钮 |
| 设置、队列与歌词 | **新增统一「设置中心」（Apple Inset Grouped）与 `Prefs.java`**、**持久化下载队列 `DownloadQueue.java`（暂停/继续/失败重试/单曲进度/清理已完成）**、**全屏同步 LRC 歌词 `Lyrics.java`（点封面或底部「词」切换）**、**单曲手动音源偏好（消除位掩码冲突）**、**JSON 收藏与歌单增量备份/恢复 `Backup.java`**（绝不含账号凭证） |
| 歌单与在线播放 | **0.3.3 在「资料库 → 歌单」分栏展示自建歌单、网易云创建/收藏歌单与 QQ 歌单**（点开可看曲目/播放全部/下载整张）；`Playback` 补齐 `User-Agent`+`Referer`、音轨校验、音量为 0 提醒、缓冲状态与**单曲缓存本地解码回退**；`Netease.search` 改用 `cloudsearch` 并补抓封面；`QqMusic` 补齐 `comm` 与 `name` 字段解析 |
| 登录与账号 | **0.3.1 新增内置官方网页登录页 `LoginActivity`**（网易云扫码 / 手机号验证码登录，QQ 音乐 QQ / 微信扫码登录，支持桌面扫码版/移动版切换、Android 15 安全区避让与预测性返回），仅读取 `music.163.com` / `y.qq.com` / `u.y.qq.com` 登录 Cookie 交由 `AuthManager` 管理（默认仅内存、可选 Keystore AES/GCM 加密记住）；保留手动粘贴 Cookie 备用入口 |
| 接口、搜索与歌单 | 独立 `QqMusic.java`、`Netease.provider()`、`UnifiedSearch` 并发双平台检索与 `TrackMatcher` 智能合并、自建歌单 CRUD（创建/重命名/删除/加歌/播放）与 `Playback` 自动音源切换（本地 → 网易云 → QQ） |
| 双平台匹配 | 独立子包 `studio.flow.match.TrackMatcher`，支持多歌手分隔符、`feat.` 剥离、繁简对照、版本词强守卫、时长梯度分级与批量对账报告，已接入 `Library.add` 与 `Library.previewImport` |
| 音乐与下载 | 4 段原创试听、本地导入、混合队列、收藏（含 `snapshot_backup` 防清空备份）、6 档音质 × 5 种输出格式歌单批量下载（含 Android 15 `onTimeout`、取消动作、`platform:trackId:fmt:quality` 防重下、跨站重定向剥离 Cookie）、自动 NCM 解密与纯 Java `jump3r` MP3 编码 |
| 设备 | 选取目录后原样复制已导入的 MP3，跳过目标同名文件，不转码。真实 OTG 设备待测 |
| 尚未交付 / 待实测 | Galaxy S23 Ultra 真机实测（120Hz 齿轮手感、`LoginActivity` 扫码/短信登录风控、双平台在线检索与自动切换播停、Keystore 加密记住凭证、OTG 复制、6 档下载转码）、QQ 音乐受限加密直链正式授权、下载断点续传/暂停恢复、正式固定签名托管 |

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
| `122088a` | **0.3.0** 更名 **ShangyinMusic** & 新猫耳耳机图标、去长按弹性滑卡、卡片式跃入展开、左滑换歌动画、全按钮弹性、`AuthManager`、双平台同时搜索、自建歌单与自动换源播放 |
| `985c336` | **0.3.1** 内置官方网页登录页 `LoginActivity`（扫码 / 手机号验证码）、`Spring.gearStep` 无限循环齿轮棘轮切卡与切歌、零左侧残留修复与社区登录开源项目调研 |
| `792f897` | **0.3.2** 紧急修复 `FlowView` 在 `ACTION_UP`/`ACTION_CANCEL` 未重置 `gesture` 导致的卡片/切歌封面冻结半路 Bug，并修正 `pressedKey` 清理条件 |
| `b72208d` | **0.3.3** 在线播放缓存回退/封面补抓/音量为 0 提示、QQ 搜索 `comm`/`name` 修复、网易云创建与收藏外部歌单接入、液态玻璃 `onlineAction`/`pickPlaylist`/`extPlaylist` 面板与暗色玻璃弹窗 |
| `548e5a0` | **0.5.0** 烟熏液态玻璃视觉重构、封面自适应强调色、Bento 选项面板、长按换卡去多余 `＋`、Inset Grouped 设置中心、`DownloadQueue` 队列、`Lyrics` 同步歌词、`Backup` JSON 备份恢复与音源枚举冲突修复 |

## 最近一次回归

0.5.0 云编译验证（GitHub Actions Run `52076227979`）：`FlowTest` **558 项断言通过**（较 0.3.3 新增 160 项：涵盖 `Theme` 动态强调色与对比度、`Lyrics` 多时间戳/排序/二分查找/译文合并、`DownloadQueue` 入队/去重/暂停/继续/重试/清理已完成、极简首页无多余 `＋` 号、统一 `import` Bento、`settings` 全区滚动命中、`downloads` 队列控制与歌词视图绘制）；APK（8,525,152 字节）通过签名、对齐、权限白名单、自适应图标与未压缩 MP3 检查；已逐张目检 12 张核心预览图（`home`/`next`/`playing`/`lyrics`/`import`/`online-action`/`quality`/`settings`/`downloads`/`playlists`/`device`/`search`），确认无裁切、无重叠、视觉高级克制。**0.5.0 待用户 Galaxy S23 Ultra 真机复测**。

## 当前优先级

1. 在 Galaxy S23 Ultra（或测试机）上实测 0.3.1：重点体验无限循环齿轮切卡与迷你栏左/右滑切歌是否一格一格干净咬合、测试 `LoginActivity` 网易云扫码/手机号验证码与 QQ 音乐 QQ/微信扫码登录及 Android 15 顶部/底部安全区避让、验证双平台同时搜索与自动音源切换、短歌单下载转码与 OTG 复制。
2. 在 GitHub Repository Secrets 配置固定签名密钥（`FLOW_KEYSTORE_BASE64` 等），后续云编译自动使用同一签名实现覆盖升级。
3. 视真机实测结果继续完善下载队列暂停/继续/断点续传/失败重试与 QQ 音乐受限曲目说明；必要时评估原生扫码接口（需权衡 `weapi` / `ptlogin2` 风控维护成本）。
4. 补充无障碍虚拟节点与更多机型安全区回归；继续保留离线模式、首页叠卡与固定底栏。

## 交接时可直接使用的说明

> 从 main 读取 README、SYNC、docs/QA 和 docs/HANDOFF。保持首页叠卡独立于播放队列和固定底栏。复现两份 CSV 导入后 6 条合成 5 条的用例，确认爱心不丢。先保护现有数据，再迭代。每次交付分别记录已实测、仅设计和未验证部分。不要把账号、私钥或个人媒体放进 Git。

## 每轮同步

- 每次提交都要保留 README 顶部的 APK 直链和备用文件页。应用更新时一并提交对应安装包，纯文档修改沿用已验证版本。提交前运行 `python3 tools/readme_apk.py --staged`，推送后从远端核对文件。详见 [交接手册](docs/HANDOFF.md)。
- 记录原始分支、基线 SHA、目的和受影响文件。保留并核对其他人的提交。
- 运行构建、APK 检查和布局测试。改 UI 时更新预览并在模拟器或真机复测，写明设备型号和 Android 版本。
- 更新主包版本、测试包哈希、关键问题和下一步。核对文档中的相对链接和示例。普通提交后从远端读回验证。
- 此文件用于工程进度交接。应用不会把用户收藏或音乐同步到 GitHub。
