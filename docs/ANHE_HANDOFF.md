# 商隐音乐 · AnhePlayer-Mobile 合规参考与平台模块交接（`feat/anhe-platform-integration`）

- 基线分支与提交：`main@8c667faa09e6ba151cedb669265fb2629215e9f1`（正式版 `0.20.1` / `versionCode 42`）
- 开发分支：`feat/anhe-platform-integration`（未直接修改 `main`，未改动 `README.md` 下载区、`downloads/`、正式版本字段及原证书配置）
- 技术参考仓库：[raclen/AnhePlayer-Mobile](https://github.com/raclen/AnhePlayer-Mobile)（`v2.1.35`，`df8d0b7f08ca7a48d51bd33a956d45fcf5094831`，GPL-3.0）
- 许可证变更：经仓库所有者同意，已补齐根目录 [LICENSE](../LICENSE)（GNU GPL-3.0）、[NOTICES.md](../NOTICES.md) 依赖兼容性与可构建源码说明，以及 [docs/THIRD_PARTY_ANHE.md](THIRD_PARTY_ANHE.md) 逐文件复用对照清单。

## 一、实际完成内容（独立模块、零新增第三方运行时依赖）

1. **合规与开源许可证**：
   - 新增 GPL-3.0 `LICENSE`；更新 `NOTICES.md`（确认 `jump3r-1.0.5.jar` LGPL、Gradle Wrapper 8.9.0 Apache-2.0、历史排除文件 `Ncm.java` MIT 均与 GPL-3.0 兼容；保留上游 `kugou-api-MIT.txt` 版权声明 `Copyright (c) 2023 MakcRe`）。
   - 未引入 Kotlin、Compose、Media3 定制模块、OkHttp/Ktor、QuickJS 或 FFmpeg/WMA 原生 `.so`，保持纯 Java 8 轻量架构。
2. **公共平台 SPI 与安全存储契约（`studio.flow.provider` + `studio.flow.auth`）**：
   - 补齐 `PlatformModule.ErrorCode`、`PlatformException`、`CancellationToken`、`AuthState`（含 `SCANNED`、`RISK_REQUIRED`）、`AccountProfile`、`PlaylistSummary`（`songCount=-1` 区分未知与空歌单 `0`）、`Page<T>`、`StreamGrant`、`StoredSession`、`SessionStore` 及可选扩展接口（`DetailedAccount`、`AccountProfileReader`、`PagedSearch`、`PagedLibrary`、`GrantedPlayback`）。
   - 增强 `PlatformRegistry`（`installedIds()`、`modules()`、`hasCapability(...)`、`capabilitiesOf(Id)`）与 `InstalledModules.create(PlatformModule...)`（默认仍只注册 `KugouModule.unconfigured()` / `QishuiModule.unconfigured()`）。
   - 抽取共享纯 Java 8 工具 `provider/internal/SafeJson.java`、`SafeHttp.java`、`SafeSessionState.java`（强制 HTTPS、禁用自动重定向、响应上限、透明 gzip、UUID `accountScope` + 单调 `epoch` 切号失效）。
   - 新增 `auth/AndroidPlatformSessionStore.java`（Android Keystore `AES/GCM/NoPadding`，独立密钥别名 `shangyin_platform_session_v1`，解密失败自动清除密文，绝不明文落盘或写日志）。
3. **酷狗音乐增强解析与适配器（`provider/kugou/`）**：
   - 新增 `KugouResponseParser.java`（合规移植自 `AnhePlayer-Mobile@df8d0b7f`，不含任何签名盐值/密钥/风控注册/VIP 自动领取）：创建与收藏歌单判定（`list_create_gid` vs `global_collection_id`）、过滤专辑行、多字段 `songCount` 取最大值与批量 `detailCounts` 补全、SHA-256 分页指纹防死循环、`sort` 稳定排序与倒序探测、`relate_goods` 同 hash 配对、歌词 `status=200` + Base64 严格 UTF-8 解码、`http`/`https` 媒体链接校验与试听降档判断、`20028` 风控与登录失效脱敏分类。
   - 更新 `KugouClient.java` 与 `KugouModule.java`，接入 `SafeJson`、`SafeSessionState`、`SessionStore`、分 `accountScope` 歌单缓存清理、`/v1/playlists/counts` 按需补数及 `401` 自动注销清理。移除重复的 `KugouJson.java`、`KugouSession.java`。
4. **汽水音乐增强解析与适配器（`provider/qishui/`）**：
   - 新增 `QishuiResponseParser.java`（合规移植自 `AnhePlayer-Mobile@df8d0b7f`，不含比亚迪车机 `client_key`/`signature`/`com.luna.music.car`/`LunaPC` 伪装头/加密解密）：19 位雪花 ID 与前导零保留、数字歌单 ID 严格校验、账号资料嵌套解析、车机/混合收藏歌单 `base_info`/`resource_cnt`/`relation_info` 解析、`type=1` 我喜欢判定与 `isExplicitlyPublic`、`bit_rates` 脱敏（剔除 `player_info` 播放凭据）、游标前进防死循环、正计数空结果拦截、`28001003`/`1000016`/`7`/`2046`/`16` 错误脱敏分类。
   - 更新 `QishuiClient.java` 与 `QishuiModule.java`，接入 `SafeJson`、`SafeSessionState`、`SessionStore`、公开歌单省略个人 `Authorization` 头、分 `accountScope` 缓存清理及 `401` 自动注销清理。移除重复的 `QishuiJson.java`、`QishuiSession.java`。
5. **轻量宿主桥接与测试脚本**：
   - 新增 `auth/PlatformHost.java`（与既有网易云/QQ `AuthManager` 完全隔离，按真实注册能力返回状态文案，支持 `logoutAndClear(Id)` 与修订号通知）。
   - 将 `KugouProtocolParserTest` 与 `QishuiProtocolParserTest` 纳入 `tools/test-modules.sh` 与 `tools/render.sh`。

## 二、真实能力状态与授权阻断说明（不冒充完成）

| 能力 | 当前状态 | 说明 |
| --- | --- | --- |
| 酷狗 / 汽水协议解析、分页、去重、计数、脱敏错误分类、Keystore 存储、代次隔离、受权流校验 | **已完成并通过离线单测** | 全部为纯 Java 8，零第三方凭据、零模拟数据打入正式包 |
| 酷狗真实扫码 / 短信登录、账号资料、我喜欢、个人歌单与授权播放 | **待官方授权凭证与网关（已阻断）** | 上游 `AnhePlayer-Mobile` 使用非官方提取的客户端签名盐值、RSA/AES 密钥及 `/risk/v2/r_register_dev` 风控注册；本轮按合规边界严禁内置此类私有凭据与伪装参数。正式包继续保持 `unconfigured()` |
| 汽水真实抖音扫码 / 短信登录、账号资料、创建/收藏歌单 | **待官方授权凭证与网关（已阻断）** | 上游 `AnhePlayer-Mobile` 扫码冒充比亚迪车机 `client_key` / `com.luna.music.car` / `bydSong`，短信伪装 `LunaPC`；标准抖音开放平台默认不向第三方开放汽水个人歌单。本轮严禁伪造第三方客户端身份。正式包继续保持 `unconfigured()` |
| 汽水音频播放 | **明确不支持加密流** | 汽水部分流涉及 Spade/CENC 加密，上游亦依赖外部 JS 脚本且不解码加密音频；模块始终拒绝加密流 / 试听流 / 未授权流 |
| 网易云、QQ、本地播放、歌词、调音、现有 UI | **零修改，未受影响** | `Netease.java`、`QqMusic.java`、`AuthManager.java`、`Playback.java`、`FlowView.java`、`AudioDsp.java`、`SoundPanel.java`、`PlatformDeck.java`、`SettingsPage.java`、`Main.java`、`Studio.java` 均保持原状，避免与 GPT 修复冲突 |

## 四、验证结果记录

- **本地纯 Java 8 模块测试**：`PlatformModuleTest`、`KugouModuleTest`、`KugouProtocolParserTest`、`QishuiModuleTest`、`QishuiProtocolParserTest` 全部通过（`javac --release 8`）。
- **本地桌面回归（JDK 17）**：`FlowTest`（1524 项断言含五种视口）、`SettingsPageTest`、`SoundPanelTest`、`DownloadsPageTest`、`InteractionKitTest`、`PlatformDeckTest`、`SearchMotionTest`、`ArchitectureBaselineTest`（`bounds=19da7d35` 未变化）全部通过。
- **GitHub Actions 云编译（代码提交 `2efb41980499c5f195e55a4379adb33f5a4be268`，[Run 53282116692](https://github.com/lishangyin2008/shangyin_music/actions/runs/53282116692)）**：
  - `build`（JDK 21 + Android SDK 35 + Build Tools 35.0.0）：**通过**（2m13s）。全量 `render.sh 2`（含新增 `KugouProtocolParserTest` 与 `QishuiProtocolParserTest`、`ArchitectureBaselineTest bounds=19da7d35`、`PlaylistSheetTest bounds=7a2086ef`）、18 秒动效预览、独立预览 APK（`studio.flow.music.preview0201`，未签名预览 SHA-256 `8e5c5a234f875e2a4786bdc72678fc3e18c0b3da1c55422a20e053ddfe926af7`，临时签名 `Flow.apk` SHA-256 `06d806a97c0dc4b07ad9ee9c1ae45aab66d36bb1daef78e9fe86cec31b6f6d98`）及 `check-apk.sh` 全部通过。
  - `glass`（Android 15 / API 35 模拟器）：**通过**（3m22s），`PASS package, permissions, signing, alignment, resources and MP3 storage`、`PASS API 35 AGSL and four gesture transitions`。
  - `upgrade`（Android 9 / API 28 签名升级校验）：历史链 `0.14.6`/`0.14.7`/`0.16.0` 与 `ecj-3.37.0.jar` 编译校验均通过，最终停在 `Signed payload differs from current source build`。原因是本分支未修改正式 `downloads/Flow-0.20.1.apk` 且未执行原证书签发，与当前开发分支源码载荷不同属预期行为；待 GPT 合入 `main` 并用原证书签发后即可完整验收。
- **未执行验证**：真机实体设备、酷狗/汽水真实线上账号登录/歌单/播放（因缺少官方授权凭据与网关配置）。

## 五、未改动范围与合并建议（供 GPT 合并签发）

- **无冲突检查**：本分支仅改动 `LICENSE`、`NOTICES.md`、`docs/THIRD_PARTY_ANHE.md`、`docs/PLATFORMS_0200.md`、`docs/ANHE_HANDOFF.md`、`tools/test-modules.sh`、`tools/render.sh`、`app/src/main/java/studio/flow/provider/**`、`app/src/main/java/studio/flow/auth/{AndroidPlatformSessionStore,PlatformHost}.java`、`tests/{PlatformModule,KugouProtocolParser,QishuiProtocolParser}Test.java`。
- **签发前注意事项**：
  1. 确认并保留根目录 GPL-3.0 `LICENSE`、`NOTICES.md` 与 `docs/THIRD_PARTY_ANHE.md`。
  2. 核对 GitHub Actions 云编译（`build` + Android 15 `glass` + `upgrade`）结果；本分支 `InstalledModules.create()` 默认仍为 `unconfigured()`，界面不会出现假登录入口。
  3. 本轮未变更 `versionName` / `versionCode` / `downloads/` / `README.md` 下载区，请由 GPT 在合入 `main` 后按原证书流程统一升版签发。
  4. 如后续仓库所有者取得官方酷狗 / 抖音汽水授权凭据及 HTTPS 网关，只需构建对应 `KugouConfig` / `QishuiConfig` 与 `PlatformHost.get(ctx).configureAuthorized(...)` 即可按实际授权位动态启用，无需重写解析、分页、安全存储或授权校验层。
