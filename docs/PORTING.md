# 0.8 音源与移植现状

当前代码由 Library 维护曲目身份，QualityPlan 排序候选版本，Handoff 管理候补解码器。搜索来源、账号可用性和当前音频档位分别展示。双平台真实音频的可用性受许可和接口状态限制。QQ 音乐歌单链接目前用于尝试读取曲目信息和加入本机歌单。随身听导出仅处理用户可读的普通 MP3。0.8 不编译旧版受保护缓存解密文件。

以下为前期调研的历史记录。当前交付以 [交接](HANDOFF.md) 和 [验收](QA.md) 为准。

# 移植研究报告　｜　一个收藏夹，多个来源

记录时间 2026-12-27。本文核对了公开仓库中的实现和许可证，未在用户账号上试播平台曲库。

## 先区分两个动作

**跨曲切换**发生在上一首结束或按下一首时。例如 A 曲来自网易云，B 曲来自 QQ 音乐。队列只前进一步，播放器为 B 曲选择可用的播放实现。在此过程中首页卡片、底栏、锁屏会话和用户收藏应保持连续。

**同曲换源**发生在 A 曲有多个可播放版本时。当前版本出错，只允许在这条录音的已授权候选中尝试另一项，歌手、版本或时长不可靠就保留两条。第一代已实现多个本地文档之间的选择与失败重试，尚未接入平台在线候选。它不保证跨解码器无缝播放或故障后从同一毫秒恢复。

## 代码抽查

| 项目与快照 | 查阅处 | 观察及应用 |
| --- | --- | --- |
| Listen 1 Mobile · 01ddf8b | [歌单状态管理](https://github.com/listen1/listen1_mobile/blob/01ddf8ba1f39fda44320e777f39c83861a0a8dd2/src/redux/myplaylist.reducer.js#L136-L197) | 自建列表、收藏和恢复分别处理。Flow 将收藏绑定到录音，重选文件不创建新收藏。 |
| Listen 1 浏览器版 · 3f24efa | [候选匹配](https://github.com/listen1/listen1_chrome_extension/blob/3f24efa045125875a609dcb0f3f3f0be4edb8b37/js/loweb.js#L342-L379) | 有自动选择开关、平台顺序与标题歌手匹配。这里明确是浏览器版。不能据此推断旧移动版也有相同能力。首版在标题和歌手外加了时长与专辑约束。 |
| LX Music Mobile · c7ea485 | [候选信息缓存](https://github.com/lyswhut/lx-music-mobile/blob/c7ea485b7c4009fb708c043b4003269ddbe1b54f/src/core/music/utils.ts#L18-L71) · [变更记录](https://github.com/lyswhut/lx-music-mobile/blob/c7ea485b7c4009fb708c043b4003269ddbe1b54f/CHANGELOG.md) | 候选集合与当前曲目分开，缓存条数有限，变更记录也提到手动换源。首版用录音关联文件列表，手动绑定和撤销留给数据库版本。 |
| Netease-Playlist-Exporter | [文档及导出列](https://github.com/LwhJesse/Netease-Playlist-Exporter#readme) | 复用 master.csv 字段约定。读取元数据，不复制其依赖，也不调用音频接口。 |
| 163MusicTools | [项目说明](https://github.com/2540709491/163MusicTools#readme) | 用户指定的桌面批处理参考。可借鉴一次选多首、批量读标签和显示结果的流程。该项目没有提供可在本产品使用的双平台播放 SDK。工程已在 Android 文件选择器中实现多选，并在 0.2.0 起集成纯 Java `.ncm` 本地容器解密工具（[Ncm.java](../app/src/main/java/studio/flow/Ncm.java)，MIT 许可算法来源见 [NOTICES.md](../NOTICES.md)）。 |

以上是架构研究。仓库源码从零编写，没有复制上游 JavaScript、React Native 框架、插件、账号数据、请求签名实现或在线音源。直接将移动端 JS 源码塞进原生界面将引入第二套运行时和生命周期，增加音频焦点、内存与通知竞争。第一代采用 Java + Android 原生 Canvas、MediaPlayer 与 MediaSession，配套一个共用布局的桌面预览器。后续如迁移至 Kotlin / Media3，应保持资料库标识与队列语义兼容。

## 已落地的数据路径

1. 用户选择 CSV、网易云歌单链接下载或本地 `.ncm` 解密入口，记录来源位。内置试听、本地、网易云、QQ 音乐分别使用 1、2、4、8，能够组合。来源标签不代表正式授权播放许可。
2. 0.2.1 起引入独立双平台歌曲匹配引擎 [TrackMatcher.java](../app/src/main/java/studio/flow/match/TrackMatcher.java)（包 `studio.flow.match`）：按 NFKC + 常用繁简对照 + 剥离 `feat.` 的核心标题建索引召回候选，保留 Live/翻唱/伴奏/混音/不插电/重制/Demo/变速/TV 版等版本特征词强约束；多歌手支持 `/`、`、`、`,`、`&`、`×`、`feat.` 集合比对；双方均有专辑时要求一致；时长差 `≤ 2000 ms` 允许 `EXACT` 自动合并，`2001–4000 ms` 降为 `LIKELY` 建议人工核对，`> 4000 ms` 排除，缺失时长或专辑冲突判为 `AMBIGUOUS`。两个以上 `EXACT` 候选并列时不自动合并。文档 URI 用于防止同一文件重复添加。
3. 纯清单可收藏、可搜索，不进入播放队列。导入已授权本地文件时，合并到原有条目且保留爱心。内置试听不参与外部录音合并。
4. 按用户指定档位稳定排序，档位缺失时保留其他版本的导入顺序。单个文件失败会顺序尝试同一条目的下一个文件，全部失败停止并提示。每次切换都会销毁旧播放器，异步回调要核对实例。
5. USB 复制只处理用户选择的标准 MP3。写入权与播放权分开。播放清单、内置试听和外部服务临时播放数据均不能作为传歌输入。
6. 加密音频处理说明：已移除早期“不移植加密文件处理”的文档限制；当前保留 0.2.0 落地的本地 `.ncm` 流式解密能力（仅处理用户本机主动选择的 `.ncm` 文件，不上传云端），并已修复 `Netease.java` 跨域名重定向剥离 `Cookie` 的安全问题。QQ 音乐线上加密协议暂未接入。

## 跨平台正式接入的路线

| 事项 | 需要验证的资料或行为 | 未通过时 |
| --- | --- | --- |
| 业务准入 | 双方分别提供面向独立 Android 应用的开发者合同、包名及签名登记、测试身份与 SDK 版本 | 保持 CSV 和本地模式 |
| 搜索与展示 | 可检索范围、平台标识展示、封面和歌词授权、缓存期限、混排约定 | 关闭对应数据能力 |
| 播放 | 授权是否允许完整曲目在自有播放页内播放、后台播放、媒体按键；首次登录是否允许原生授权页 | 不把跳转或 30 秒预览当完整播放 |
| 音质 | 读取账号、歌曲和地区实际开放的档位与编码参数 | 没有参数则只显示来源 |
| 离线与外部导出 | 核对两项是否单列许可、有效期和设备限制 | 不开放平台导出 |

腾讯的[物联网音乐服务文档](https://cloud.tencent.com.cn/document/product/1081/67456)介绍的是特定设备和面板接入场景，不能证明本包已获独立播放许可。网易云移动应用侧也未在本次工作中验证同等能力。开发者授权文件尚未接入本工程。任何密钥只放到受控后端或平台指定的安全配置中，不写入仓库、示例或日志。

### 粘贴歌单链接的体验设计

接入获准的清单 API 后，在资料库的添加面板提供粘贴链接入口，同时允许接收系统分享的文本。先在本机识别来源并提取清单标识，显示平台和清单标题。仅向该平台的受信服务发起查询。首次导入展示总数、已收藏的重复项和需要手选的冲突项。用户确认后按原始顺序批量加入，支持一键撤销该批次。保留该歌单的来源标识与快照时间，再次导入时仅更新差异。未授权的列表显示原因，保留文件导入入口。

清单同步、应用内播放、平台离线缓存和把文件送往 MP3 播放器是四个独立开关。接口只提供元数据时，用户仍然可以从清单中挑歌和匹配本地文件。0.2.0 已接入网易云歌单链接下载与本地 `.ncm` 解密入口；仅导入元数据预览、差异确认、批次撤销及 QQ 音乐歌单链接导入将在后续版本补齐。

### 建议的开发边界

- CatalogProvider 接收检索词，返回平台曲目 ID、录音元数据与可展示能力。搜索有新输入时取消上一次请求，清单结果始终可离线浏览。
- PlaybackAdapter 按各家 SDK 接口准备、播放、暂停、定位和释放。在 SDK 只允许内部解码时不导出地址。每次选择生成新的播放序号，过期回调只能释放资源。
- QueueCoordinator 是唯一的媒体按键入口。先确认下一首的可播放状态，再移交音频焦点，界面只订阅统一状态。不得同时播放两个 SDK 的声音。授权过期与网络超时分开显示。
- 若 SDK 支持接入统一播放器，优先评估 [Media3 后台播放](https://developer.android.com/media/media3/session/background-playback)。独立播放器仍需遵守 [Android 音频焦点](https://developer.android.com/media/optimize/audio-focus) 和 [系统文档选择](https://developer.android.com/training/data-storage/shared/documents-files) 约束。

### 扫码与手机号登录开源项目调研（0.3.1）

为消除手动抓包粘贴 Cookie 的门槛，0.3.1 调研了社区常见扫码/手机号登录开源项目与协议要点（均仅作协议研究，未复制上游代码或引入私有签名库）：

| 平台 | 开源参考项目 | 协议机制摘要 | 风控与维护风险 |
| --- | --- | --- | --- |
| 网易云音乐（扫码） | `Binaryify/NeteaseCloudMusicApi`（`login_qr_key.js` / `login_qr_check.js`）、`NeteaseCloudMusicApiEnhanced/api-enhanced`、`chaunsin/netease-cloud-music`（Go）、`SPlayer-Dev/ncm-api-rs`（Rust） | 调用 `weapi/login/qrcode/unikey` 获取 `unikey` → 生成二维码 `https://music.163.com/login?codekey=<unikey>` → 轮询 `weapi/login/qrcode/client/login`（`800` 过期、`801` 待扫、`802` 待确认、`803` 成功返回 `MUSIC_U`） | 需实现 `weapi`（AES-128-CBC + RSA-2048）加密；跨 IP/新设备偶发 `-462` / `8821` 校验 |
| 网易云音乐（手机号验证码） | 同上开源项目（`/captcha/sent`、`/login/cellphone`） | 传入手机号触发短信验证码，再以手机号 + 验证码换取 `MUSIC_U` | 频次与风控极严，频繁触发 `-462` 滑动验证或 `503` 拦截 |
| QQ 音乐（QQ / 微信扫码） | `yakult-green-tea/qq-music-api`（`Rain120/qq-music-api` 分支）、`ylw1997/qqmusic-api` | 访问 `https://ssl.ptlogin2.qq.com/ptqrshow?appid=716027609&...` 获取二维码与 `qrsig` → 计算 `ptqrtoken = hash33(qrsig)`（`e += (e << 5) + ord(c); e & 2147483647`）→ 轮询 `ptqrlogin`（`65` 待扫、`67` 待确认、`0` 成功返回跳转链接）→ 跟随 302 提取 `uin`、`qqmusic_key`、`qm_keyst` | 腾讯风控与跳转链路会不定期调整，脱离官方网页容易失效 |

**本版选型（`LoginActivity`）**：0.3.1 优先采用**应用内官方网页登录页**（[LoginActivity.java](../app/src/main/java/studio/flow/LoginActivity.java)），默认桌面 UA 以完整呈现网易云扫码/手机号验证码入口及 QQ 音乐 QQ/微信扫码入口，并保留切换移动版按钮。用户直接在官方页面内完成人机校验与扫码，免除维护逆向加密协议的脆弱性；登录成功后仅读取 `music.163.com`、`y.qq.com` / `u.y.qq.com` 的目标 Cookie 交由 `AuthManager` 管理（默认仅内存保存，可选 Android Keystore AES/GCM 加密持久化）。手动粘贴 Cookie 保留为备用入口。

### 验收清单

测试账号各选择一首获准播放的录音和一首两边都有的录音。按 A → B → A 播放，再从锁屏和蓝牙耳机各做一轮。检查系统活动页没有拉起另一音乐应用，通知保持单一，曲目标题、进度与实际档位一致。然后测一个平台退出登录、网络中断、版本冲突、单端返回试听、连续快速切歌和用户取消授权。只有全部通过并保存实测记录后，才可将对应能力标为已接入。
