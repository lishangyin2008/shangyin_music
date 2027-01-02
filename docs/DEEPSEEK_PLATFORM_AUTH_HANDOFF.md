# 商隐音乐 · 酷狗 / 汽水官方账号接入自研实验交接

- 实验分支：`exp/deepseek-platform-auth`
- 基线：`main@8c667faa09e6ba151cedb669265fb2629215e9f1`（`0.20.1` / `versionCode 42`，拉取时远端最新）
- 代码提交：`5ec69ece6ae88ab7692ed2ec82a5083fd2689c84`
- 验证日期：2027-01-02（Asia/Shanghai）
- 未修改 `main`、`feat/anhe-platform-integration`、`exp/anhe-login-feasibility` 或 GPT / Gemini 分支；未改 `app/build.gradle`、`downloads/`、README 下载区、正式包名或正式签名。

## 一、先读交接与本轮结论

已读：

- `feat/anhe-platform-integration@301bf02adbcd204ef84a18e7fd38e6c8c697421a` 的 `docs/ANHE_HANDOFF.md`
- `exp/anhe-login-feasibility@8fbbefa597be963061c815fa0d1d6eedd21c9c14` 的 `docs/ANHE_LOGIN_FEASIBILITY.md`

两份交接的共同结论是：AnhePlayer-Mobile 的酷狗 / 汽水登录依赖提取的签名盐值、RSA/AES 密钥、设备风控注册，或比亚迪车机 / LunaPC 身份；基线只有解析器、会话存储和默认 `unconfigured()` 模块，没有真实登录入口。本轮未移植或调用这些登录实现。

**结论：本轮没有找到可由商隐音乐自己、无需合作方凭据即可完成“本人授权 → 回调 → 读取本人资料与歌单”的官方登录链路。因此没有开发假登录、没有将分享导入称为账号绑定。**

实际交付的是与账号登录严格分开的**酷狗公开歌单分享导入（仅元数据）**：用户在酷狗官方 App 主动分享歌单链接，经 Android 系统分享面板交给商隐音乐，仅保存歌名、歌手、专辑、时长与封面地址为本机不可播放歌单。该功能不建立会话、不读取账号资料、不读取账号歌单、不退出登录。

## 二、官方入口、开放授权与阻断证据

完整原始响应见 [auth-probes-2027-01-02.txt](evidence/auth-probes-2027-01-02.txt)。

| 平台 | 已核验的官方能力 | 本轮真实结果 | 阻断点 |
| --- | --- | --- | --- |
| 酷狗 | `www.kugou.com` 官方网页有登录、个人账号、退出登录；`open.kugou.com` 有酷狗小程序、曲库开放组件；公开歌单页提供分享按钮与内嵌歌曲列表 | 官网登录页可达；开放平台文档只公开曲库播放组件、小程序等接入；无凭据请求 `GET login-user.kugou.com/v2/qrcode` 返回 `20010`；`get_my_info` 返回 `20010`；`get_all_list` 返回 `20006` | 官网登录是酷狗自身站点的登录，不是面向第三方 App 的 OAuth 同意页；没有公开的第三方用户授权域、回调、换票接口。公开曲库 SDK 文档要求审核通过、应用上架、取得自有 `appid/appkey`，且只说明在线背景音乐播放。 |
| 汽水 | `www.qishui.com` 仅提供 PC / Android / iOS / 车载版下载与协议入口；`developer.open-douyin.com` 可查到抖音 OAuth 2.0 文档与汽水音乐 OpenAPI 文档 | 官网无网页登录、无个人歌单页；`api.qishui.com/luna/pc/me` 返回 `status_code=1000016`；`open.douyin.com/oauth/get_qrcode/` 返回缺少参数 `error_code=3`；`open.qishui.com` 的两个车机接入端点返回 `err_no=28035006`“应用不支持”；汽水 OpenAPI 导航只有“首页推荐”“相关歌曲推荐”，Scope 为 `luna.openapi.platform.play_core` | 抖音 OAuth 要审核应用自己的 `client_key/client_secret` 和已登记回调；汽水目前公开的只是推荐类内容接口，未列出获取用户本人资料 / 歌单 / 我喜欢的授权 Scope。没有自有 OpenAPI 应用与授权域，不能进行账号绑定。 |

**为什么不能复用官网登录 Cookie 继续做“绑定”**：酷狗官网登录后的页面能读取个人账号设置，但公众文档没有授予第三方使用该网页会话读取个人歌单的 OAuth 约束；现有个人歌单接口在无签名时返回 `20010/20006`。直接提取官网的 `appid=3287` 网页登录脚本、私有签名或 Cookie 后调用私有接口，会变成借用酷狗自家网页身份或私有凭据，不符合本轮要求。汽水即使取得抖音基础 `user_info`，也不等于取得汽水个人歌单权限。

## 三、本轮交付：酷狗分享导入（非账号绑定）

- 新文件 `KugouShare.java`：只接受 `kugou.com` 及其子域的官方 HTTPS 链接，拒绝内嵌账号、非 HTTPS、后缀伪装域名；只发送普通 `GET`，使用如实标识的 `ShangyinMusic-Experimental` UA，不带 Cookie、Authorization、设备注册、私有签名或播放请求。
- 公开分享页支持：桌面 `www.kugou.com/yy/special/single/<id>.html` 的 `var data` 公开歌曲清单；部分移动分享页 `m.kugou.com/plist/list/<shareId>/` 提供的数字 `specialid` 会再请求同一歌单的桌面公开页。不支持的分享页会明确失败，不伪造结果。
- `Main.java`：承接系统 `ACTION_SEND` + `text/plain`。读取元数据后先显示确认框，明确写明“仅元数据、非账号绑定、不含音频、不能播放或下载”；确认后才创建本机歌单。
- `Library.java`：新增 `KUGOU_SHARE` 来源位与“酷狗分享（仅元数据）”标签；导入行没有 `neteaseId`、`qqMid`、本地文件或音频流，`playable()` 为 `false`，不会变成在线播放音源。
- `KugouJson.java`：公开页解析上限由 2 MiB 调到 8 MiB，仍是纯 Java 8 零依赖解析器；`KugouShare` 对单次页面抓取也限制 8 MiB、最多 2000 首。
- 明确未做：任何登录 UI、OAuth 回调、Token/Cookie 存储、个人资料/个人歌单读取、官方退出重绑、音频取流、下载、解密、风控绕过。

## 四、真实验证结果

1. **离线单测**：`KugouShareTest` 三组通过——URL 安全（HTTPS、域名后缀、userinfo、伪协议）、公开页解析（标题、创建者、30/22 首中的通用字段、去重、缺标题跳过、非法域拒绝）、Library 仅元数据（新增两首均 `playable()==false`，不生成网易云/QQ ID）。命令：

   ```powershell
   javac --release 8 -encoding UTF-8 -d out/share-test `
     app/src/main/java/studio/flow/provider/MusicProvider.java `
     app/src/main/java/studio/flow/provider/kugou/KugouJson.java `
     app/src/main/java/studio/flow/provider/kugou/KugouShare.java `
     app/src/main/java/studio/flow/provider/OnlineTrack.java `
     app/src/main/java/studio/flow/match/TrackMatcher.java `
     app/src/main/java/studio/flow/Library.java `
     app/src/main/java/studio/flow/ShuffleHistory.java `
     app/src/main/java/studio/flow/QualityPlan.java tests/KugouShareTest.java
   java -ea -cp out/share-test studio.flow.KugouShareTest
   ```

2. **真实官方公开分享页联网**（不是 mock）：
   - `KugouShareTest --live https://www.kugou.com/yy/special/single/8452738.html`：成功，标题《【经典情怀】莫文蔚金曲收藏》，创建者 `lazyoung`，30 首，首曲《岁月里的花》/ 莫文蔚 / 254086ms。
   - `KugouShareTest --live "在酷狗分享了歌单 https://m.kugou.com/plist/list/cfu1a2/ 快来听"`：移动分享页解析出 `specialid=580393`，转桌面公开页成功，标题《请回听1989：三十年前的流行，今日的经典》，创建者 `黃小師`，22 首，首曲《一生不变》/ 李克勤 / 262065ms。
3. **全量 JVM 回归**：42 个已列入 `render.sh` 的套件中 41 个通过，包含 `FlowTest`、`PlatformModuleTest`、`KugouShareTest`、`ArchitectureBaselineTest`；唯一失败为 `SegmentCacheTest` 的 `corrupt block replaced`。已在不含本轮改动的 `main@8c667fa` 独立 worktree 复现同一失败，属于既有 Windows 基线问题，非本轮引入。
4. **APK 构建与检查**：`tools/build.sh` 退出 0；`tools/check-apk.sh out/android/Flow.apk` 通过签名、4 字节对齐、权限、资源和 MP3 无压缩检查；`aapt2 dump xmltree` 确认包内 `Main` 存在 `android.intent.action.SEND` + `text/plain` 分享过滤器和“导入酷狗分享歌单元数据”标签。
   - 独立预览包名：`studio.flow.music.exp.deepseek`（与正式版及旧预览并存）
   - 预览版本：`0.20.1-exp.deepseek.1` / `versionCode 4201`
   - 签名：临时预览密钥 `CN=Flow Preview`，SHA-256 `b8ba220d0a5ac1d24439d6b96a016fc59d5f4d0f0d4830511a630cc13663d867`
   - 本次本地 `Flow.apk` SHA-256：`ceee2f3b865b5022394c3e1ba13ec54c109081b912623d19c65acd118bcb1b0d`
   - 本地产物：`out/android/Flow.apk`（gitignored）；未替换 `downloads/Flow-0.20.1.apk`，未签发正式版。
   - GitHub Actions 手动云构建 [Run 53313260481](https://github.com/lishangyin2008/shangyin_music/actions/runs/53313260481)（`workflow_dispatch`，代码提交 `e81dea7ba3a02eb3eb56814872f5b72678d6f57d`）：`build` 成功（包含全量 `render.sh` 套件与独立预览包）、Android 15 `glass` 成功；Android 9 `upgrade` 停在 `Signed payload differs from current source build`，与本分支未改动正式 `downloads/Flow-0.20.1.apk`、未执行原证书签发一致，是当前实验源码与正式包载荷不同的预期结果。`flow-build` 产物（Artifact ID `18472195512`）中的 `Flow.apk` SHA-256 为 `de39a74ae8bcb0cb1d425160db72883a55978fe75a520a6c27a52439d7426627`，已复制为 `out/Flow-deepseek-platform-auth-0.20.1-exp.deepseek.1.apk`；其签名同样为临时预览证书。
   - CI 的 `build` 在 Linux 跑完所有套件（包括 `SegmentCacheTest`）并通过，因此第 3 条的唯一失败限于本机 Windows 文件系统行为。
5. **未执行**：没有真机或本机 ADB/模拟器，未在系统分享面板做人工点选；更重要的是，没有可用的官方账号授权链路，所以**未验证真实账号资料、本人云端歌单读取、退出登录与重新绑定**。分享导入的真实联网与解析已验证，但“从酷狗 App 分享到商隐音乐”这一步的端到端 Android UI 仍待有设备时复核。

## 五、阻断收敛与下一步

- 酷狗要继续登录开发，至少需要酷狗官方审核给本应用的自有 `appid/appkey` 及明确允许用户授权读取个人资料/歌单的 SDK 或网关文档；当前公开资料只有播放组件，没有可推断的个人歌单 OAuth。
- 汽水要继续登录开发，需要自有抖音开放平台应用 `client_key/client_secret`、审核通过的汽水个人资料/歌单 Scope 与 HTTPS 回调服务；当前公开文档只有推荐类接口。
- 拿到以上任一凭据之前，不再新增登录占位页或重复造存储/解析空框。可由 GPT 单独审查分享导入；若只合入该项，它应始终标注为“导入歌单（非账号绑定）”。
- 本实验没有音频取流、下载或绕过身份验证/风控的代码。
