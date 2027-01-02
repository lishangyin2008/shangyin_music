# AnhePlayer-Mobile 登录专项可行性验证报告（`exp/anhe-login-feasibility`）

- 验证日期：2027-01-02
- 实验分支：`exp/anhe-login-feasibility`（基于 `feat/anhe-platform-integration@301bf02adbcd204ef84a18e7fd38e6c8c697421a`，未修改 `main`）
- 核对上游：[raclen/AnhePlayer-Mobile](https://github.com/raclen/AnhePlayer-Mobile) 最新 `main` = `v2.1.35`（`df8d0b7f08ca7a48d51bd33a956d45fcf5094831`，推送时间 `2027-01-02T02:43:52Z`，无更新提交）
- 许可证与署名：
  - 上游整体遵循 **GNU General Public License v3.0 (GPL-3.0)**（衍生自 OuterTune / InnerTune）。
  - 酷狗协议字段约定同时保留上游 `app/src/main/assets/licenses/kugou-api-MIT.txt` 版权声明：`Copyright (c) 2023 MakcRe`（MIT，来自 `KuGouMusicApi` / `MoeKoeMusic-Mobile`）。
  - 本仓库完整 GPL-3.0 文本、依赖兼容性与合规复用明细见 [LICENSE](../LICENSE)、[NOTICES.md](../NOTICES.md) 与 [docs/THIRD_PARTY_ANHE.md](THIRD_PARTY_ANHE.md)。
- 范围边界：仅核查真实登录、账号资料与个人歌单读取；**不做播放、下载、音频解密**；**不复用其他应用私有凭据、不伪造合作方身份、不绕过安全验证、不重复生成空框架**。

---

## 一、上游最新版账号模块代码核查

| 上游文件（`df8d0b7f`） | 实际作用 | 能否直接接入商隐 `PlatformHost` |
| --- | --- | --- |
| `ui/screens/online/MusicWebLoginPane.kt`（经 GitHub 代码检索确认仅由 `QqMusicScreen.kt`、`NeteaseLoginDialog.kt` 调用） | 内嵌官方网页登录并提取 Cookie | **不覆盖酷狗与汽水**：上游本身也未对酷狗或汽水使用官方网页 WebView 登录 |
| `source/qishui/QishuiCarProtocol.kt`、`QishuiCarApi.kt`、`ui/screens/online/QishuiMusicScreen.kt` | 汽水车机扫码 OAuth + `bd-ticket-guard` + 账号资料/歌单 | **不可复用请求与身份层**：硬编码第三方车机合作方 `client_key`、固定 `signature`、`md5("com.luna.music.car")`、`channel=bydSong`、`vehicle_type=BYD` 与 `LunaOpenSDK/1.0.10`（具体字面量已刻意剔除，不录入本仓库）。仅响应解析/分页/ID 校验逻辑合规可复用 |
| `source/qishui/QishuiAccountApi.kt` | 汽水 PC 短信登录与资料/歌单 | **不可复用登录请求层**：伪装 `LunaPC/3.0.0` 客户端及 `mix_mode=1`、`xor5Hex`、`x-ss-stub`、`msToken` 调用私有 passport 接口 |
| `source/kugou/KugouCrypto.kt`、`KugouLoginProtocol.kt`、`KugouApi.kt`、`KugouConcept.kt`、`ui/screens/kugou/KugouAccountScreen.kt` | 酷狗概念版扫码/短信/续期/资料/歌单 | **不可复用签名与风控注册层**：内置提取的 `ANDROID_SALT`、`WEB_SALT`、RSA 公钥、登录 AES 密钥/IV、`streamKey` 盐值、`kg-rf`/`kg-thash`，并调用 `/risk/v2/r_register_dev` 设备风控注册（另含每日领 VIP 任务）。仅响应解析、计数补全、分页排序、错误分类合规可复用 |
| `source/kugou/KugouSessionStore.kt`、`source/qishui/QishuiAccountStore.kt` | Android Keystore AES/GCM 加密会话与 `accountScope` 代次隔离 | **已合规复用设计**，对应基线分支 `auth/AndroidPlatformSessionStore.java` 与 `provider/internal/SafeSessionState.java` |

---

## 二、官方无伪装实时探查结果（2027-01-02 10:24–10:25 UTC）

以下请求均**不携带**任何第三方私有 `client_key`、硬编码签名盐值、伪造 `User-Agent` 或账号凭据，仅核验官方公开页面及接口在无私有签名/合作方身份时的真实响应：

### 1. 汽水音乐 / 抖音

| 探查地址 | HTTP / 响应结果 | 结论 |
| --- | --- | --- |
| `GET https://www.qishui.com/` | `200 OK`；页面标题 `汽水音乐 - 抖音音乐版，随时随地懂你想听`，正文仅含 Windows / Android / iOS / 车载版下载按钮及「用户协议 / 隐私政策 / 音乐人入驻 / 发布视频」链接 | **无网页版听歌、无网页登录、无个人歌单页** |
| `HEAD https://music.douyin.com/` | `200 OK`（`X-Root-Ssr: pass:guest`） | 仅面向音乐人/创作者入驻与宣推，不是个人歌单页面 |
| `GET https://api.qishui.com/luna/pc/me` | `{"status_code":1000016,"status_info":{"status_msg":"登录状态已失效，请重新登录"}}` | 依赖 PC/移动端私有 `sessionid` 会话，无公开官方网页登录入口 |
| `GET https://open.douyin.com/oauth/get_qrcode/` | `{"data":{"captcha":"","desc_url":"","description":"缺少参数","error_code":3},"message":"error"}` | 强制要求已申请的 `client_key` 与合作参数 |
| `GET https://open.qishui.com/api/luna/v1/platform/access/code/get/` | `{"err_msg":"应用不支持","err_no":28035006}` | 无授权车机/合作方应用标识即直接拒绝 |
| `GET https://open.qishui.com/api/luna/v1/platform/client/token/get/` | `{"err_msg":"应用不支持","err_no":28035006}` | 同上，非公开免凭据接口 |
| `HEAD https://developer.open-douyin.com/` | `200 OK` | 公开移动应用可申请基础 `user_info`（昵称/头像/`open_id`），但不含汽水个人歌单权限（`luna.openapi.platform.me_tab` 等属合作方定向权限） |

### 2. 酷狗音乐

| 探查地址 | HTTP / 响应结果 | 结论 |
| --- | --- | --- |
| `GET https://open.kugou.com/` | `200 OK`；页面描述明确为「现已支持酷狗小程序、酷狗曲库开放组件等接入」（自身加载 `kguser.v2.min.js?appid=3287` 与 `infSign.min.js`） | 无公开面向个人第三方 Android 播放器的用户歌单 OAuth 文档 |
| `HEAD https://developer.kugou.com/` | `schannel: failed to receive handshake, SSL/TLS connection failed` | 当前环境 TLS 握手失败，未从该域名读到额外文档 |
| `HEAD https://www.kugou.com/` | `200 OK`；首页含 `_login` 登录入口与公开歌单链接 | 存在官方网页登录，但仅登录后读取 Cookie 仍无法绕过后端接口签名校验（见下两行） |
| `HEAD https://www.kugou.com/newuc/user/uc/` | `302 Moved Temporarily` → `http://www.kugou.com` | 未登录跳转明文 HTTP 首页，非标准 OAuth 回调 |
| `GET https://login-user.kugou.com/v2/qrcode` | `{"data":null,"status":0,"error_code":20010}` | 无私有 `appid`/签名参数即拒绝出码 |
| `POST https://gateway.kugou.com/v3/get_my_info`（仅 `x-router: usercenter.kugou.com`） | `{"error_code":20010,"status":0,"data":null}` | 无私有签名/参数即拒绝 |
| `POST https://gateway.kugou.com/v8/get_all_list?plat=1`（仅 `x-router: cloudlist.service.kugou.com`） | `{"status":0,"error_code":20006}` | 无私有签名/参数即拒绝 |

---

## 三、分平台专项验证结论（严禁冒充成功）

| 验证项 | 汽水音乐 | 酷狗音乐 |
| --- | --- | --- |
| 真实官方授权扫码 / 验证码登录 | **阻断（未通过）** | **阻断（未通过）** |
| 真实账号资料读取 | **阻断（未通过）** | **阻断（未通过）** |
| 退出登录与重新登录 | **阻断（未通过）** | **阻断（未通过）** |
| 真实个人歌单读取（创建 / 收藏） | **阻断（未通过）** | **阻断（未通过）** |
| **具体阻断点** | 1. 无官方网页登录与个人歌单页；2. 抖音开放平台无公开可申请的汽水个人歌单 scope；3. 本仓库无自有 `client_key` / 服务端 `client_secret` / HTTPS 回调网关；4. 禁止冒充 BYD 车机或 `LunaPC` 身份 | 1. 开放平台仅面向小程序/企业曲库 SDK 合作，无个人第三方歌单 OAuth；2. 不带提取的 `ANDROID_SALT`/`WEB_SALT` 签名时，出码/资料/歌单接口直接返回 `20010` / `20006`；3. 禁止在 APK 内置私有签名盐值、RSA/AES 密钥或风控注册 |

### 已合规接入 `PlatformHost` 的基础代码（沿用基线，未重复造轮子）

- `app/src/main/java/studio/flow/auth/PlatformHost.java`（默认仅注册 `unconfigured()` 占位，避免虚假入口）
- `app/src/main/java/studio/flow/auth/AndroidPlatformSessionStore.java`（Android Keystore `AES/GCM/NoPadding` 独立密钥别名，解密失败即删坏密文，零日志泄露）
- `app/src/main/java/studio/flow/provider/kugou/KugouResponseParser.java`（GPL-3.0 适配 + MIT `MakcRe` 署名，无任何私密盐值/密钥/风控注册）
- `app/src/main/java/studio/flow/provider/qishui/QishuiResponseParser.java`（GPL-3.0 适配，无任何车机/PC 伪装凭据）

---

## 四、独立预览 APK 链接与重要说明

本实验分支仅新增本可行性验证报告（无功能代码变动，避免重复消耗 CI 构造相同 APK）。基线最近一次可安装的独立预览 APK 如下：

- **GitHub Actions 构建**：[Run 53282116692](https://github.com/lishangyin2008/shangyin_music/actions/runs/53282116692)（代码提交 `2efb41980499c5f195e55a4379adb33f5a4be268`，产物 `flow-build`，Artifact ID `18459915236`，包名 `studio.flow.music.preview0201`，可与正式版并存，不签发正式版）
- **预览包哈希**：
  - `preview-unsigned.apk`：`8e5c5a234f875e2a4786bdc72678fc3e18c0b3da1c55422a20e053ddfe926af7`
  - 临时签名 `Flow.apk`（`CN=Flow Preview`）：`06d806a97c0dc4b07ad9ee9c1ae45aab66d36bb1daef78e9fe86cec31b6f6d98`
- **重要限制**：因上述官方授权阻断，该预览包**不包含**酷狗 / 汽水真实登录入口，不可用于验证两平台真实账号绑定；**不签发正式版**。

## 五、何时可重新启动真实登录验证

仅在以下任一条件具备后，才继续开发登录界面与端到端实测：
1. 项目所有者通过 [抖音开放平台](https://developer.open-douyin.com/) / 汽水商务合作拿到自有 `client_key`、`client_secret`（仅存服务端）及获批的汽水歌单 scope 与 HTTPS 回调网关；或
2. 项目所有者通过 [酷狗开放平台](https://open.kugou.com/)（`copyrights@kugou.com`）取得正式合作凭据、SDK 或获授权 HTTPS 网关文档。
3. （仅限基础身份、**不含**汽水歌单）若只需抖音账号 `user_info` 昵称/头像登录，可先在抖音开放平台申请移动应用并提供服务端令牌交换 HTTPS 地址后单独接入。
