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

## 三、待 GPT 补齐的公共接口与宿主需求

1. **通用请求取消**：`PlatformModule` 目前只有账号挑战 `cancel(String handle)`，建议增加 `CancellationToken` 或请求级取消契约，供搜索/歌单/歌词/播放中断在途请求。
2. **安全存储与会话代次**：建议 `PlatformModule.Account` 增加 `SessionStore`（Android Keystore 加密存储桥接）与 `sessionEpoch()`，避免各平台各自维护内存会话。
3. **风控 / 图形验证码与扫码中间态**：建议 `PlatformModule.Status` 增加 `SCANNED`（已扫码待确认）及 `CAPTCHA_REQUIRED`（风控二次验证挑战），并定义统一挑战载荷。
4. **分页与总数**：`Search` 与 `Library.tracks()` / `playlists()` 缺少 `cursor` / `hasMore` / `totalCount`，难以支撑 2000+ 曲目增量加载。
5. **逐字歌词与译文**：`Lyrics.lrc(String)` 仅返回纯 LRC 字符串，建议扩展逐字时间轴与译文轨道模型。
6. **受权音频流元数据**：`MusicProvider.StreamSource` 缺少 `expiresAtMs`、`isPreview`、`requiresDrm`、`headers`、`licenseState` 字段。
7. **收藏写权限与幂等结果**：`Favorites` 缺少已收藏查询与歌单写权限枚举。
8. **结构化错误码**：建议定义统一错误枚举（未登录/过期/无权限/仅试听/加密流/限流/风控/断网/已取消），避免宿主依赖异常文案匹配。
9. **注册表枚举能力**：建议 `PlatformRegistry` 提供 `installedIds()` / `modules()`，便于 `PlatformDeck` 与 `SettingsPage` 动态读取已安装平台。
10. **可注入工厂**：建议 `InstalledModules.create(...)` 支持由宿主传入授权网关配置与安全存储上下文。
11. **模块测试脚手架**：`tools/test-modules.sh` 目前仅编译 `tests/PlatformModuleTest.java`，建议后续纳入 `tests/*ModuleTest.java` 或允许公共无依赖 JSON/HTTP 工具抽取至 `provider/internal/`。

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
