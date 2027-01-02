# 0.20.0 独立平台模块交接记录（酷狗音乐 / 汽水音乐）

- 分支：`feat/gemini-platforms-0200`（基线 `701f855`）
- 目标范围：`app/src/main/java/studio/flow/provider/kugou/`、`provider/qishui/`、`provider/InstalledModules.java`、`tests/KugouModuleTest.java`、`tests/QishuiModuleTest.java`、`tests/PlatformModuleTest.java`
- 未修改：`Netease.java`、`QqMusic.java`、`PlatformModule.java`、`PlatformRegistry.java`、`Studio.java`、`Main.java`、`FlowView.java`、`README.md`、`downloads/`

## 一、官方授权调研结论

| 平台 | 官方开放/授权现状 | 扫码登录 / 短信登录 | 搜索 / 歌单 / 收藏 / 歌词 | 授权播放 |
| --- | --- | --- | --- | --- |
| 酷狗音乐（`Id.KUGOU`） | 酷狗开放平台与曲库开放计划面向企业资质签约接入，仓库目前无官方凭证或商业许可 | 官方开放 SDK 不向未签约第三方公开个人扫码/短信通行证接口 | 须通过获授权网关/SDK 接入；严禁内置逆向签名参数 | 无授权时可能仅返回 30 秒试听或无直链；模块已拦截试听与未授权流 |
| 汽水音乐（`Id.QISHUI`） | 字节跳动系无面向个人开发者的通用公开 Web OpenAPI SDK | 个人扫码依赖抖音体系授权（如 `aweme://`），须官方合作接入 | 须通过获授权网关/SDK 接入；曲目/歌单存在 19 位雪花 ID 与前导零 | 现网部分流涉及 Spade/CENC 加密，无官方解码组件时模块拒绝播放 |

**合规策略**：正式包默认入口 `InstalledModules.create()` 仅注册 `KugouModule.unconfigured()` 与 `QishuiModule.unconfigured()`（只声明 `id()` 与 `displayName()`，零未授权能力、零模拟响应、零逆向接口）。当宿主后续取得官方授权 HTTPS 网关及安全存储后，可通过 `KugouModule.create(...)` / `QishuiModule.create(...)` 按真实授权位精准返回最小能力接口集合。

## 二、模块能力矩阵（`InstalledModules.create()` 默认态 vs 授权适配器）

| 能力接口 | 酷狗默认态 | 酷狗授权适配器 | 汽水默认态 | 汽水授权适配器 |
| --- | --- | --- | --- | --- |
| `PlatformModule` | 已注册 | 已注册 | 已注册 | 已注册 |
| `Search` | 未注册 | `allowSearch` | 未注册 | `allowSearch` |
| `Library` | 未注册 | `allowLibrary` | 未注册 | `allowLibrary` |
| `Qr` | 未注册 | `allowQr` | 未注册 | `allowQr` |
| `Sms` | 未注册 | `allowSms` | 未注册 | `allowSms` |
| `Favorites` | 未注册 | `allowFavorites` | 未注册 | `allowFavorites` |
| `Lyrics` | 未注册 | `allowLyrics` | 未注册 | `allowLyrics` |
| `Playback` | 未注册 | `allowPlayback`（额外校验 `authorized && !preview && https`） | 未注册 | `allowPlayback`（额外校验 `authorized && !encrypted && !preview && https`） |

核心安全与工程约束：
1. 纯 Java 8（`javac --release 8`），零外部依赖（不含 `org.json` 或 `android.*`），内置受深度与体积限制的轻量 RFC 8259 JSON 解析器，数字保留原始文本以防 19 位雪花 ID 及前导零失真。
2. 构造阶段零网络请求；所有阻塞调用须在工作线程执行。
3. 强制 `https://`、连接/读取超时、最大响应体上限、禁用自动重定向、实时取消标志透传（`snap.cancelFlag`）。
4. 仅返回 `kgc_` / `qsc_` 不透明随机挑战句柄；不暴露、不持久化、不记录手机号、验证码、二维码内容、Token 或真实歌单。
5. 单调递增 `epoch` 会话代次：退出登录、切号、取消或挑战过期后，在途返回结果自动丢弃，防止串号。
6. 结果按原始字符串 ID 去重并保留返回顺序；空查询直接返回空列表。

## 三、公共接口与宿主需求闭环状态（更新于 `feat/anhe-platform-integration`）

1. **通用请求取消**：已补齐 `PlatformModule.CancellationToken`，接入 `PagedSearch`、`PagedLibrary`、`GrantedPlayback` 及共享 `SafeHttp`。
2. **安全存储与会话代次**：已补齐 `PlatformModule.SessionStore` / `StoredSession`、`SafeSessionState`（UUID `accountScope` + 单调 `epoch`）与 `studio.flow.auth.AndroidPlatformSessionStore`（Android Keystore AES-256/GCM）。
3. **风控与扫码中间态**：已补齐 `PlatformModule.AuthState`（含 `SCANNED`、`RISK_REQUIRED`）与 `DetailedAccount.pollState(String)`，同时保留旧 `Status` 兼容。
4. **分页与总数**：已补齐 `Page<T>` 与 `PlaylistSummary`（`songCount=-1` 区分未知与真实空歌单 `0`），接入酷狗 `detailCounts` 补全与汽水游标防死循环。
5. **逐字歌词与译文**：基础 `Lyrics.lrc(String)` 保留不变；酷狗已补齐 HTTP `status=200` / Base64 严格 UTF-8 解码与 BOM 剔除。逐字时间轴/译文模型留待后续跨平台协议统一扩展。
6. **受权音频流元数据**：已补齐 `PlatformModule.StreamGrant`（`expiresAtMs`、`preview`、`encrypted`、`licenseNote`）与 `GrantedPlayback`。
7. **收藏写权限与幂等结果**：保留 `Favorites` 契约不变，写权限枚举留待官方接口落地后按实际能力补充。
8. **结构化错误码**：已补齐 `PlatformModule.ErrorCode` 与脱敏 `PlatformException`。
9. **注册表枚举能力**：已补齐 `PlatformRegistry.installedIds()`、`modules()`、`hasCapability(...)`、`capabilitiesOf(Id)`。
10. **可注入工厂**：已补齐 `InstalledModules.create(PlatformModule...)` 与 `studio.flow.auth.PlatformHost`（默认仍只注册 `unconfigured()`）。
11. **模块测试脚手架**：已抽取公共无依赖工具至 `provider/internal/`（`SafeJson`、`SafeHttp`、`SafeSessionState`），并将 `KugouProtocolParserTest` 与 `QishuiProtocolParserTest` 纳入 `tools/test-modules.sh` 与 `tools/render.sh`。

> 合规复用来源审查与官方授权阻断说明见 [docs/THIRD_PARTY_ANHE.md](THIRD_PARTY_ANHE.md) 与 [docs/ANHE_HANDOFF.md](ANHE_HANDOFF.md)。

## 四、测试范围与验证命令

- **已覆盖离线模拟测试**（伪造 Transport，绝不打入正式包）：未配置默认零能力、HTTPS 强校验、脱敏 `toString`、登录不等于播放权限、构造不发网、未登录拦截、空查询/空结果、重复 ID 去重、前导零与 19 位雪花 ID 保留、扫码/短信不透明句柄、取消、过期、切号丢弃在途结果、断网错误脱敏、试听流/未授权流/加密流拒绝、非法能力组合拦截。
- **未执行真机/线上授权测试**：因仓库暂无酷狗与汽水官方授权凭证及测试账号，未对真实线上账号、短信验证码、抖音扫码、完整受权播放或 Android 真机网络栈进行验证。

执行命令（JDK 17）：
```bash
bash tools/test-modules.sh

# 独立验证酷狗与汽水完整离线契约测试
tmp=$(mktemp -d)
javac --release 8 -encoding UTF-8 -d "$tmp" \
  $(find app/src/main/java/studio/flow/provider app/src/main/java/studio/flow/match -name '*.java' | sort) \
  tests/KugouModuleTest.java tests/QishuiModuleTest.java
java -ea -cp "$tmp" studio.flow.KugouModuleTest
java -ea -cp "$tmp" studio.flow.QishuiModuleTest
rm -rf "$tmp"
```
