# AnhePlayer-Mobile 审查、合规复用与授权阻断清单

- 核对日期：2027-01-02
- 参考仓库：[raclen/AnhePlayer-Mobile](https://github.com/raclen/AnhePlayer-Mobile)
- 参考版本：`v2.1.35`（`main` 提交 `df8d0b7f08ca7a48d51bd33a956d45fcf5094831`，推送时间 `2027-01-02T02:43:52Z`）
- 参考许可证：GNU General Public License v3.0（GPL-3.0），衍生自 OuterTune / InnerTune
- 上游第三方声明：`app/src/main/assets/licenses/kugou-api-MIT.txt`（`Copyright (c) 2023 MakcRe`, MIT，来自 `KuGouMusicApi` / `MoeKoeMusic-Mobile`）
- 目标项目：ShangyinMusic Android（`feat/anhe-platform-integration`，基线 `main@8c667faa09e6ba151cedb669265fb2629215e9f1`，已按所有者授权采用 GPL-3.0）

## 一、上游实现核查结论（为什么不能直接照搬直连）

经逐文件审查 `AnhePlayer-Mobile@df8d0b7f`，其酷狗与汽水实现均为**非官方逆向/第三方客户端凭据方案**，并非向第三方独立播放器开放的官方授权接口：

| 平台 | 上游实际实现 | 合规风险 / 阻断原因 | 本轮处理 |
| --- | --- | --- | --- |
| **汽水音乐扫码** | `QishuiCarProtocol.kt` / `QishuiCarApi.kt` 内置比亚迪车机 `client_key`、`signature`、`app_identity = md5("com.luna.music.car")`、`channel=bydSong`、`LunaOpenSDK/1.0.10` 调用 `open.douyin.com` / `open.qishui.com` | 冒充第三方车机客户端身份（BYD 车机版），非授予商隐音乐的官方凭证；抖音公开开放平台默认不向第三方开放汽水个人歌单 | **严禁复制/内置车机私钥、签名与伪装参数**；仅复用无凭据的响应解析、分页校验、封面模板与错误分类逻辑 |
| **汽水音乐短信** | `QishuiAccountApi.kt` 伪装 `LunaPC/3.0.0(290101097)`，使用 `mix_mode=1`、`xor5Hex`、`x-ss-stub`、`msToken` 调用 `/passport/web/send_code/` 与 `/passport/web/sms_login/` | 伪装官方 PC 客户端协议指纹调用私有 passport 接口 | **严禁复制/内置私有 passport 伪装代码**；等待官方授权网关/SDK |
| **汽水音乐播放** | 上游本身不直连播放汽水音频，明确依赖用户导入洛雪 JS 脚本（且汽水部分流涉及 Spade/CENC 加密） | 无官方授权解码组件，禁止破解加密流 | 保留拒绝加密流 / 试听流 / 未授权流的严格校验 |
| **酷狗概念版账号与播放** | `KugouCrypto.kt` / `KugouLoginProtocol.kt` / `KugouConcept.kt` 内置从官方客户端提取的 `ANDROID_SALT`、`WEB_SALT`、RSA `PUBLIC_KEY`、多组登录 AES 密钥/IV、`streamKey` 盐值、`kg-rf`/`kg-thash`，并通过 `/risk/v2/r_register_dev` 注册 `dfid` | 依赖非官方提取的客户端签名私钥/盐值与风控设备注册；酷狗开放平台个人开发者不提供个人歌单/登录公开 API | **严禁复制/内置提取盐值、RSA/AES 密钥、设备风控注册与每日领 VIP 任务**；仅复用无凭据的歌单/曲目/歌词/播放响应解析、分页倒序校正、安全错误分类与 Keystore 存储设计 |
| **上游大型依赖** | Kotlin 2.3、Compose、Media3 定制模块、OkHttp/Ktor、QuickJS、FFmpeg 8.1.4 WMA 原生库（仓库 478 MB） | 严重违反商隐音乐轻量纯 Java 8 目标 | **完全不引入**；全部重写为纯 Java 8（零额外第三方 JAR / 原生 `.so`） |

## 二、逐文件合规复用对照表

以下纯 Java 8 逻辑移植并适配自 `AnhePlayer-Mobile@df8d0b7f`（GPL-3.0），均保留原作者/GPL-3.0 声明，且**不包含任何私有客户端凭据、签名盐值、密钥、风控注册或伪装请求头**：

| 商隐音乐文件 | 参考上游文件（`df8d0b7f`） | 复用内容 | 刻意剔除内容 |
| --- | --- | --- | --- |
| `provider/kugou/KugouResponseParser.java` | `source/kugou/KugouAccountPlaylists.kt`、`KugouAccountTracks.kt`、`KugouParser.kt`、`KugouLyricsProtocol.kt`、`KugouPlaybackProtocol.kt`、`KugouApi.kt`（错误分类） | 创建/收藏歌单判定（`list_create_gid` vs `global_collection_id`）、过滤专辑行、多字段 `songCount` 取最大值与批量 `detailCounts` 补全、SHA-256 分页指纹防死循环、`sort` 稳定排序与倒序页探测、`relate_goods` 同 hash 元数据配对、歌词 `status=200` 与严格 UTF-8 解码、媒体 URL 校验与试听/降档策略、`20028`/`ssa-code` 与登录失效脱敏分类 | 全部签名盐值、RSA/AES 密钥、`streamKey`、`/risk/v2/r_register_dev`、HTTP 请求客户端、VIP 自动领取 |
| `provider/qishui/QishuiResponseParser.java` | `source/qishui/QishuiAccountApi.kt`（`QishuiAccountResponses`）、`QishuiPlaylistDetail.kt`、`source/lx/QishuiTrackMapping.kt`、`QishuiCarApi.kt`（错误分类） | 账号资料嵌套解析、车机/PC 歌单 `base_info`/`resource_cnt`/`relation_info` 解析、`type=1` 我喜欢判定与 `isExplicitlyPublic`、19 位雪花 ID 文本保留、数字歌单 ID 校验、游标前进防死循环、正计数空结果告警、`bit_rates` 脱敏（剔除 `player_info` 播放凭据）、封面模板规范化、错误码脱敏分类 | 比亚迪 `client_key` / `signature` / `com.luna.music.car` / `bydSong` / `LunaOpenSDK`、`LunaPC` `xor5Hex` / `msToken`、`bd-ticket-guard` 凭据兑换、OkHttp/Ktor 请求 |
| `auth/AndroidPlatformSessionStore.java` | `source/kugou/KugouSessionStore.kt`、`source/qishui/QishuiAccountStore.kt`（思路对照既有 `AuthManager.java`） | Android Keystore `AES/GCM/NoPadding` 独立密钥别名加密保存、解密失败自动清除本地密文、会话 `accountScope` 代次隔离 | Kotlin `StateFlow`/`kotlinx.serialization` 与明文回退路径 |

## 三、获官方授权后的接入条件

要让酷狗音乐、汽水音乐在正式包中直接开放真实登录、歌单与授权播放，仓库所有者需提供**经对应平台正式签署或授权的凭据与服务端网关**（切勿提交至公开仓库）：

1. **酷狗音乐**：企业/合作方签发的酷狗开放平台（`developer.kugou.com`）接入凭据及合规 HTTPS 网关（`/v1/auth/qr/*`、`/v1/auth/sms/*`、`/v1/me/*`、`/v1/search`、`/v1/playlists/*`、`/v1/tracks/*`），确认曲目播放授权与试听边界。
2. **汽水音乐**：字节跳动/抖音或汽水官方签发、包含所需个人歌单权限的应用 `client_key` 及合规 HTTPS 网关（注意标准抖音开放平台默认不含汽水个人歌单权限）。如涉及加密音频流，须同步提供官方授权解码组件；否则本模块始终拒绝播放加密流。
3. 将对应 `KugouConfig` / `QishuiConfig` 与 `AndroidPlatformSessionStore` 通过 `PlatformHost` / `InstalledModules.create(...)` 注入即可启用；在此之前，`InstalledModules.create()` 继续只注册 `unconfigured()` 占位实例，界面不展示假登录入口。
