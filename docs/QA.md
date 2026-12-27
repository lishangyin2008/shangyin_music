# 验证报告

最新：Flow-0.5.0.apk（**ShangyinMusic**，`versionCode 11`，2026-12-27，GitHub Actions 云编译 Run `52076227979`）。0.3.3 及更早历史验证保留在下文。

## 0.5.0 全面视觉重构、设置中心、下载队列与歌词验证

| 检查 | 结果 |
| --- | --- |
| 源码基线 | `main` `020a41e` + 分支 `feat/0.5.0-luxury-settings-queue-lyrics`（`548e5a0`） |
| 构建环境 | GitHub Actions `ubuntu-latest`（Run `52076227979`）；Temurin JDK 21、Android SDK Platform 35、Build Tools 35.0.0、`fonts-noto-cjk`、`ffmpeg` |
| APK | 8,525,152 字节（`8.1 MiB`），应用名 `ShangyinMusic`，包名 `studio.flow.music`，`versionCode 11`，`versionName 0.5.0`，`minSdk 28`，`targetSdk 35`，零新增权限；`apksigner`、`zipalign -c 4`、`check-apk.sh` 全绿通过 |
| 核心交付 | 1) `Theme.java` 克制烟熏液态玻璃 + 封面自适应强调色（另提供珊瑚红 / 极简银白）；2) 去掉首页/搜索/设备多余 `＋` 号，恢复零拖拽延迟的 `460ms` 长按主卡更换卡片；3) `import`（2×2 Bento + 2-up CSV）、`onlineAction`（主按钮 + 3-up + 4 段音源条）、`quality`（3-up）、`pickPlaylist`（2 列网格）非单列设计；4) Apple Inset Grouped `settings` 设置中心 + `Prefs.java`；5) 持久化 `DownloadQueue` + `downloads` 队列面板（暂停/继续/重试/进度条/清已完成）+ `DownloadService` 集成；6) 同步 LRC 歌词 `Lyrics.java`（点封面或底部「词」切换）+ `Netease.fetchLyrics`；7) `Backup.java` JSON 导出与增量恢复；8) 修复 `Library.LOCAL` 位掩码与全局音源枚举数值 `2` 冲突 |
| 自动化测试 | `FlowTest` 报告 **558 个断言通过**（较 0.3.3 新增 160 项）：覆盖 `Theme`、`Lyrics`、`DownloadQueue` 状态机、首页无多余 `＋` 号、统一 `import` Bento、设置中心全区（含滚屏下半区备份入口）、下载队列控制与歌词视图 |
| 视觉目检 | 云端刷新 `docs/ui` **14 张 2x 预览图**与 60 fps `motion.mp4`；已逐张目检 `home`、`next`（红色封面自适应强调色联动）、`playing`、`lyrics`、`import`、`online-action`、`quality`、`settings`、`downloads`、`playlists`、`device`、`search`，均无裁切、无重叠、克制耐看 |
| 未验证 / 需人工或硬件 | 0.5.0 尚未在 Galaxy S23 Ultra 真机实测（120Hz 齿轮滑卡与长按换卡体感、LRC 歌词拉取、下载队列暂停/继续/重试、JSON 备份导出导入、真实 OTG MP3 拷歌、QQ 音乐受限曲目与固定签名 Secrets 托管均待真机/所有者配置） |

**Flow-0.5.0.apk SHA-256**

~~~
7f2fd9e086a1d8a6fa7924f9c284be636f660122f6fba2f41a03399d01d4b282
~~~

**0.5.0 云编译临时签名证书 SHA-256**

~~~
32e0c30940f6f3376ec202669c7a8a77dc01a8440a2e67e72f1db86639cccd41
~~~

该证书由云端临时生成，与旧版不同，不能直接覆盖安装；全新安装不受影响。如需固定签名持续覆盖升级，请在仓库 Secrets 配置 `FLOW_KEYSTORE_BASE64`、`FLOW_KEYSTORE_PASS`、`FLOW_KEY_ALIAS`、`FLOW_KEY_PASS`。

## 0.3.3 历史验证

| 检查 | 结果 |
| --- | --- |
| 真机缺陷反馈（来自 `0.3.2` 截图） | ① 网易云账号已成功绑定（右上角绿点）且搜出 15 首真歌，《烂泥》解析到 `320k` 进度走至 `1:07 / 2:29`，但用户反馈无声/播不了且封面为空白蓝底音符；② QQ 音乐搜索 `"草东"` 返回 `0 首`；③ 希望在歌单页看到网易云创建与收藏的外部歌单以及本机自建歌单；④ 在线歌曲点击后弹出的系统灰色 `AlertDialog` 无 UI 设计 |
| 改动摘要 | 1) `Playback.java`：在线播放补充 `User-Agent`+`Referer`、音轨校验、缓冲状态提示、媒体音量为 0 提醒、直连流异常自动**缓存单曲至私有临时文件本地解码播放**（不传 Cookie 给 CDN，切歌自动删除）；`fetchArt` 按 `neteaseId` 自动补抓封面。2) `Netease.java`：搜索优先走 `/api/cloudsearch/get/web` 获取 `al.picUrl`；新增 `fetchAccount`、`userPlaylists`（分离创建/收藏）、`playlistTracks`。3) `QqMusic.java`：`searchMusicu` 补齐 `comm` 字段并兼容 `name` 字段，空结果回退旧接口；新增 `downloadStream`（零 Cookie）与尽力读取 `userPlaylists`。4) `Studio.java` + `Main.java`：「资料库 → 歌单」三栏展示自建歌单、网易云创建/收藏歌单与 QQ 歌单；新增液态玻璃 `onlineAction`、`pickPlaylist`、`extPlaylist` 底部面板；其余输入框弹窗统一应用暗色圆角液态玻璃样式 |
| 构建与源码 | `main` `0e15118` + 分支 `feat/0.3.3-playback-playlists-ui`（`b72208d`）；GitHub Actions `ubuntu-latest`（Run `52068997016`），Temurin JDK 21、Android SDK 35 |
| APK | 8,492,384 字节（`8.1 MiB`），应用名 `ShangyinMusic`，包名 `studio.flow.music`，`versionCode 10`，`versionName 0.3.3`，`minSdk 28`，`targetSdk 35`，零新增权限；`apksigner`、`zipalign -c 4`、`check-apk.sh` 全绿通过 |
| 自动化测试与目检 | `FlowTest` 报告 **398 个断言通过**（较 0.3.2 新增 6 项）；已目检云端渲染的 `docs/ui/playlists.png`、`docs/ui/online-action.png` 与 `docs/ui/quality.png`，液态玻璃层次、圆角高光、按钮间距均干净无遮挡 |
| 未验证 | 0.3.3 尚未在 Galaxy S23 Ultra 真机复测；真机播放出声（请一并确认手机系统媒体音量非 0、蓝牙/静音状态）、封面实拉、`userPlaylists` 与 `extPlaylist` 在线同步、QQ 搜歌实际返回数量及 QQ 歌单接口隐私限制均待实测 |

**Flow-0.3.3.apk SHA-256**

~~~
cbcc12464a94d577156dd02b55f24bc9a0e6ecc22f11e67176f7f0de7f20d369
~~~

**0.3.3 云编译临时签名证书 SHA-256**

~~~
0539df8ad44f01394f3185cfed0841126ccc04dffdfddc6e9050a1310f096277
~~~

该证书由云端临时生成，与旧版不同，不能直接覆盖安装；全新安装不受影响。如需固定签名持续覆盖升级，请在仓库 Secrets 配置 `FLOW_KEYSTORE_BASE64`、`FLOW_KEYSTORE_PASS`、`FLOW_KEY_ALIAS`、`FLOW_KEY_PASS`。

## 0.3.2 历史验证

| 检查 | 结果 |
| --- | --- |
| 真机缺陷反馈 | 用户在真机安装 `0.3.1` 后反馈两张截图：① 首页向右滑卡松手后，前一张卡片《月落之前》冻结在左缘压住《海风来信》；② 全屏页左滑切歌至《去山野》播到 `0:03` 后，封面仍冻结在右侧约 40% 偏移位置 |
| 根因定位 | `FlowView.java` 的 `stepSprings()` 通过 `gesture != 1` / `!= 2` / `!= 4` / `!= 5`（以及 `syncTargets()` 的 `gesture != 1`）在拖动期间暂停对应弹簧，**但 `ACTION_UP` 和 `ACTION_CANCEL` 从未将 `gesture` 重置为 `0`**，导致松手后弹簧被永久跳过、画面死卡在抬手位置（含 `animateTrackSwitch` 预设的 `±0.62f` 起点）；同时 `pressedKey` 清理条件误写为 `gesture != 0` |
| 修复方案 | 引入显式 `touchDown` 状态；在 `ACTION_UP` 派发任何动作前及 `ACTION_CANCEL` / `onDetachedFromWindow` 中立即清空 `touchDown = false; gesture = 0; seeking = false;`；仅当 `touchDown && gesture == N` 时才暂挂对应弹簧；修正 `pressedKey` 在 `!touchDown && pressSpring.settled()` 时清理 |
| 构建与源码 | `main` `cdaf329` + 分支 `feat/0.3.2-fix-gesture-freeze`（`792f897`）；GitHub Actions `ubuntu-latest`（Run `52063857344`），Temurin JDK 21、Android SDK 35 |
| APK | 8,471,904 字节（`8.1 MiB`），应用名 `ShangyinMusic`，包名 `studio.flow.music`，`versionCode 9`，`versionName 0.3.2`，`minSdk 28`，`targetSdk 35`，零新增权限；`apksigner`、`zipalign -c 4`、`check-apk.sh` 全绿通过 |
| 自动化测试 | `FlowTest` 报告 **392 个断言通过**（较 0.3.1 新增 2 项：反向切卡 `-0.22→-1.0` 与切歌 `trackSlide` `0.62→0.0` 在 `0.40s` 内精确收敛） |
| 未验证 | 0.3.2 尚未在用户 Galaxy S23 Ultra 上复测；真机连滑手感、WebView 官方扫码/手机号登录、双平台在线播放与自动换源、Keystore 加密记住凭证及 OTG 复制仍待实测 |

**Flow-0.3.2.apk SHA-256**

~~~
35049e0500f5335fdfc4b31717718263805462c6b2e6fb9b7461d471a01c5333
~~~

**0.3.2 云编译临时签名证书 SHA-256**

~~~
f0678cdbb357e868c883acb932757af4db694d76589fe55e8a7ace75dd6fd56f
~~~

该证书由云端临时生成，与旧版不同，不能直接覆盖安装；全新安装不受影响。如需固定签名持续覆盖升级，请在仓库 Secrets 配置 `FLOW_KEYSTORE_BASE64`、`FLOW_KEYSTORE_PASS`、`FLOW_KEY_ALIAS`、`FLOW_KEY_PASS`。

## 0.3.1 历史验证

| 检查 | 结果 |
| --- | --- |
| 源码基线 | `main` `122088a` + 分支 `feat/0.3.1-login-gear`（`985c336`） |
| 构建环境 | GitHub Actions `ubuntu-latest`（Run `52061865807`）；Temurin JDK 21、Android SDK Platform 35、Build Tools 35.0.0、`fonts-noto-cjk`、`ffmpeg` |
| APK | 8,471,904 字节（`8.1 MiB`），应用名 `ShangyinMusic`，包名 `studio.flow.music`，`versionCode 8`，`versionName 0.3.1`，`minSdk 28`，`targetSdk 35`，入口 `studio.flow.Main`，登录页 `studio.flow.LoginActivity`（`exported=false`），自适应图标 `res/mipmap-anydpi-v26/ic_launcher.xml` |
| 权限与签名 | 仍为 `INTERNET`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`FOREGROUND_SERVICE_DATA_SYNC`、`POST_NOTIFICATIONS`（零新增权限）；`apksigner`、`zipalign -c 4`、`check-apk.sh` 全绿通过 |
| 逻辑与齿轮判定测试 | `FlowTest` 报告 **390 个断言通过**（较 0.3.0 新增 14 项）：覆盖 `Spring.gearStep` 左右轻拨距离/轻弹速度/微抖动归零判定、齿轮棘轮弹簧 0.40s 收敛、`deckPos` 负向/越界/回环及 `out >= 0.96` 飞出边界绘制、`trackSlide` 微小残差归零回归 |
| 预览与动效目检 | 云端刷新 `docs/ui` 8 张 2x 预览图及 **60 fps** 动效演示 `docs/ui/motion.mp4`（3,019,615 字节）；已抽取并目检 `t=0.80`（卡片滑出中）、`t=0.83`（飞出 50ms，左侧零残留）、`t=0.90`（锁位完成）、`t=3.15`（第 4 张回环至第 1 张）、`t=9.27/9.32`（齿轮切歌滑入与归中），全程无左侧边缘残留、无底栏抖动 |
| 关键修复 | 1) `FlowView` 拖动基准改为整数 `Math.round(deckPosSpring.target)`，杜绝连滑半途重抓偏移；2) `Studio.drawCard` 在 `out >= 0.96f` 直接跳过绘制并采用加速出画曲线 `w+96f`；3) `Spring.gearStep` 放宽轻拨阈值并注入最小飞出速度 `±3.6f`；4) `LoginActivity` 接入 API 30+ `systemBars | displayCutout` 避让、API 33+ `OnBackInvokedCallback`、禁用文件/内容访问，并修复 QQ Cookie 在 `y.qq.com` 与 `u.y.qq.com` 的独立探测与空值过滤 |
| 未验证 | 0.3.1 尚未在 Android 真机（Galaxy S23 Ultra）或模拟器安装实测；真机 120Hz 齿轮手感与 `CLOCK_TICK` 触觉、WebView 内真实网易云/QQ 官方页面扫码与短信登录流程（含风控与 Cookie 写入）、双平台在线播放与自动换源、Keystore 加密记住凭证及 OTG 复制均待实测 |

**Flow-0.3.1.apk SHA-256**

~~~
f770093a6ec4a37229b85c47451b0674a3e26b1c943f14c72a1d8be350392b69
~~~

**0.3.1 云编译临时签名证书 SHA-256**

~~~
9bc8c7c1468d490c8a6796d88fbf3b283ea66e2d8eaafa0f320816f2491a23ad
~~~

该证书由云端临时生成，与旧版不同，不能直接覆盖安装；全新安装不受影响。如需固定签名持续覆盖升级，请在仓库 Secrets 配置 `FLOW_KEYSTORE_BASE64`、`FLOW_KEYSTORE_PASS`、`FLOW_KEY_ALIAS`、`FLOW_KEY_PASS`。

## 0.3.0 历史验证

| 检查 | 结果 |
| --- | --- |
| 源码基线 | `main` `24fd9e6` + 分支 `feat/0.3.0-shangyin-music`（`dbe31e5`） |
| 构建环境 | GitHub Actions `ubuntu-latest`（Run `52060353807`）；Temurin JDK 21、Android SDK Platform 35、Build Tools 35.0.0、`fonts-noto-cjk`、`ffmpeg` |
| APK | 8,459,616 字节（`8.1 MiB`），应用名 `ShangyinMusic`，包名 `studio.flow.music`，`versionCode 7`，`versionName 0.3.0`，`minSdk 28`，`targetSdk 35`，入口 `studio.flow.Main`，自适应图标 `res/mipmap-anydpi-v26/ic_launcher.xml`（全密度 `mdpi`–`xxxhdpi` + 纯黑背景） |
| 权限与签名 | 仅保留 `INTERNET`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`FOREGROUND_SERVICE_DATA_SYNC`、`POST_NOTIFICATIONS`；`apksigner`、`zipalign -c 4`、`check-apk.sh` 全绿通过 |
| 逻辑、搜索与歌单测试 | `FlowTest` 报告 **376 个断言通过**（较 0.2.2 新增 20 项）：覆盖 `UnifiedSearch.merge` 双平台同曲合并保留双方 `neteaseId` + `qqMid` 且隔离 `Live`、在线条目可播放但不可作为本地 MP3 导出、自建歌单创建/加歌/移除/重命名/删除、账号按钮命中、跃入展开中间帧（`0.12/0.45/0.82`）与左滑换歌帧绘制零崩溃 |
| 预览与动效 | 云端刷新 `docs/ui` 8 张 2x 预览图及 **60 fps** 动效演示 `docs/ui/motion.mp4`（2,656,581 字节）；已目检 `home.png`、`search.png`、`library.png`、`mid-morph.png`（卡片跃入展开）、`mid-track.png`（左滑换歌滑入），排版清晰、无错位 |
| 未验证 | 0.3.0 尚未在 Android 真机（Galaxy S23 Ultra）或模拟器安装实测；真实网络下网易云与 QQ 音乐公开搜索接口风控/返回、在线直链播停及自动切换、Keystore 加密记住凭证、桌面 One UI 圆角遮罩下新图标实际观感及 120Hz 手感均待实测 |

**Flow-0.3.0.apk SHA-256**

~~~
0a4cd9251a1618a2ea23c69dccb214524a20fee744a9edb8eb4c11d733c70ee4
~~~

**0.3.0 云编译临时签名证书 SHA-256**

~~~
235782b2747bd8d2e633617b84e3a8e1f0b4d95b9570d995cee273a801b2ccb7
~~~

该证书由云端临时生成，与旧版不同，不能直接覆盖安装；全新安装不受影响。如需固定签名持续覆盖升级，请在仓库 Secrets 配置 `FLOW_KEYSTORE_BASE64`、`FLOW_KEYSTORE_PASS`、`FLOW_KEY_ALIAS`、`FLOW_KEY_PASS`。

## 0.2.2 历史验证

| 检查 | 结果 |
| --- | --- |
| 源码基线 | `main` `befab63` + 分支 `feat/0.2.2-fluid-options`（`28a082c`） |
| 构建环境 | GitHub Actions `ubuntu-latest`（Run `52056707616`）；Temurin JDK 21、Android SDK Platform 35、Build Tools 35.0.0、`fonts-noto-cjk`、`ffmpeg` |
| APK | 8,381,209 字节（`8.0 MiB`），`studio.flow.music`，`versionCode 6`，`versionName 0.2.2`，`minSdk 28`，`targetSdk 35`，入口 `studio.flow.Main` |
| 依赖与打包 | 集成官方 `de.sciss:jump3r:1.0.5`（LGPL，SHA-256 `89a5894e…f0054`），`tools/build.sh` 打包时仅纳入无 `javax.sound` 依赖的 `mp3/` 与 `mpg/` 核心类；`apksigner`、`zipalign -c 4`、`check-apk.sh` 全绿通过 |
| 权限 | 仍为 `INTERNET`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`FOREGROUND_SERVICE_DATA_SYNC`、`POST_NOTIFICATIONS`；无新增权限 |
| 逻辑、编码与连续动画 | `FlowTest` 报告 **356 个断言通过**（较 0.2.1 新增 17 项）：覆盖 `DownloadOptions` 6 档音质 × 5 种输出格式请求计划与去重键、ID3v2.3 UTF-16 中文标签头、**纯 Java `jump3r` 真实将 0.5 秒 44.1 kHz 立体声 PCM 编码为可识别 MP3**，以及连续 `deckPos`（`-0.4..3.85`）双向插值与背景色温实时融合 |
| 预览与动效 | 云端刷新 `docs/ui` 8 张 2x 预览图及 **60 fps** 动效演示 `docs/ui/motion.mp4`（3,198,314 字节）；已目检 `home.png`、`next.png` 及动效中帧（`mid-forward`、`mid-reverse`、`mid-tab`），无 `clipPath` 硬边、反向补位丝滑连续 |
| 动画优化根因 | 1) 将 `FlowView` 的 `uptimeMillis()` 替换为纳秒级 `Choreographer.FrameCallback` 对齐 vsync；2) 将 `index + drag + snap(0)` 重构为连续浮点游标 `deckPos` + `UIScrollView` 投影惯性；3) `AndroidBrush` 缓存 `BitmapShader`、主卡移除重型 `clipPath` 并缓存 `WindowInsets`；4) 去掉 `ACTION_MOVE` 同步抢画 `invalidate()`；5) `Walkthrough` 改为 60 fps 同一套连续弹簧 |
| 未验证 | 0.2.2 尚未在 Android 真机（Galaxy S23 Ultra）或模拟器安装实测；真机 120Hz 触控观感、在线无损/母带下载及 `MediaCodec`/`jump3r` 转码耗时与电量、M4A/WAV 输出、中文 ID3 标签在随身听上的显示仍待实测；QQ 音乐在线能力仍未接入 |

**Flow-0.2.2.apk SHA-256**

~~~
cc349e35481f5f504d051ac6c7bdbcd2d5f8c98e24756888af52a49e3c9b8224
~~~

**0.2.2 云编译临时签名证书 SHA-256**

~~~
9d9603d075148be4d2ad449aa6c6d80a3895857de8798a6b7acb73101ed23851
~~~

该证书由云端临时生成，与旧版不同，不能直接覆盖安装；全新安装不受影响。如需固定签名持续覆盖升级，请在仓库 Secrets 配置 `FLOW_KEYSTORE_BASE64`、`FLOW_KEYSTORE_PASS`、`FLOW_KEY_ALIAS`、`FLOW_KEY_PASS`。

## 0.2.1 历史验证

| 检查 | 结果 |
| --- | --- |
| 源码基线 | `main` `db49ddf` + 分支 `feat/0.2.1-polish-match`（`0d8b7e2`） |
| 构建环境 | GitHub Actions `ubuntu-latest`（Run `52053710288`）；Temurin JDK 21、Android SDK Platform 35、Build Tools 35.0.0、`fonts-noto-cjk`、`ffmpeg` |
| APK | 7,942,937 字节，`studio.flow.music`，`versionCode 5`，`versionName 0.2.1`，`minSdk 28`，`targetSdk 35`，入口 `studio.flow.Main` |
| 签名与打包 | `apksigner` 校验通过，临时测试签名（证书 SHA-256 见下），`zipalign -c 4` 通过；`tools/check-apk.sh` 验证 ZIP CRC、权限白名单、素材与 MP3 存储方式（未压缩） |
| 权限 | `INTERNET`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`FOREGROUND_SERVICE_DATA_SYNC`、`POST_NOTIFICATIONS`；无全盘存储权限 |
| 逻辑、匹配与版式 | `FlowTest` 报告 **339 个断言通过**（较 0.2.0 新增 31 项）：覆盖 `TrackMatcher` 多歌手分隔符、`feat.` 剥离、繁简归一化、Live/Cover/Inst/Remix/Acoustic/Remaster/Demo/Sped Up 版本冲突强守卫、副标题冲突、时长分级（0/1.5s/3.2s/5.5s）、专辑冲突、批量对账报告；覆盖 `Spring` 120Hz 收敛稳定性、`lerpColor`/`rubber`、`Library.adjacent` 与 `Song.fileAt` 防越界、动画中间帧绘制与 `quality` 越界保护 |
| 预览与动效 | 云端刷新 `docs/ui` 下 8 张 2x 预览图及 12 秒 30 fps 动效演示 `docs/ui/motion.mp4`（3,171,761 字节），已人工目检 `home.png`、`next.png`、`playing.png`、`library.png`、`search.png`、`cards.png`、`device.png`、`quality.png`，无硬直边或错位 |
| 缺陷修复 | `State` 写入前备份 `snapshot_backup`、异常不清空原数据；`Netease` 手动跟随重定向并在非 `music.163.com` 域剥离 `Cookie`；`DownloadService` 实现 Android 15 `onTimeout(int,int)`、`ExecutorService` 线程安全、通知“取消”动作与持久化曲目 ID 去重；`Playback` 判空与 `play(id, startPos)` 消除 `seek` 竞态；`Main` 保存 `pendingPlaylist`/`pendingNcm`（不含 Cookie）并适配 API 33+ 预测性返回；`FlowView` 接入 `VelocityTracker` 与 `getScaledTouchSlop()` |
| 未验证 | 0.2.1 尚未在 Android 真机（含 Galaxy S23 Ultra）或模拟器上安装运行；120Hz 触控手感、长按震动反馈、SAF 下载/NCM 解密、通知取消按钮、Android 15 `onTimeout` 与真实 OTG 设备仍待实测；QQ 音乐在线能力仍未接入 |

**Flow-0.2.1.apk SHA-256**

~~~
9b2c5dcced513dc8bb9b1cf7842ac9fec4f9680e4c7f576a3eb38ed7a364d481
~~~

**0.2.1 云编译临时签名证书 SHA-256**

~~~
c690cbce84e78cf22bb8e7ba37862a4a01ec44d76a4d53b45329f59eda5e57a5
~~~

该证书由云端临时生成，与 0.1.2 / 0.2.0 不同，不能直接覆盖安装旧版；全新安装不受影响。如需固定签名持续覆盖升级，请在仓库 Secrets 配置 `FLOW_KEYSTORE_BASE64`、`FLOW_KEYSTORE_PASS`、`FLOW_KEY_ALIAS`、`FLOW_KEY_PASS`。

## 0.2.0 历史验证

| 检查 | 结果 |
| --- | --- |
| 源码基线 | main 26b7dda + 0.2.0 工作树改动 |
| 构建环境 | Microsoft OpenJDK 17.0.21；Android SDK Platform 35；Build Tools 35.0.0。本机沙箱下 Git Bash 无法创建信号管道，改用等价的 PowerShell 流程（aapt2 / javac / d8 / zipalign / apksigner）生成 APK |
| APK | 7,910,145 字节，studio.flow.music，versionCode 4，versionName 0.2.0，minSdk 28，targetSdk 35，入口 studio.flow.Main |
| 签名与打包 | apksigner 验证 v3 通过，单个测试签名（证书 SHA-256 见下），zipalign 检查通过；tools/check_apk.py 验证 ZIP、权限、素材与 MP3 存储方式 |
| 权限 | INTERNET、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PLAYBACK、FOREGROUND_SERVICE_DATA_SYNC、POST_NOTIFICATIONS；没有全盘存储权限 |
| 逻辑与版式 | FlowTest 报告 308 个断言通过。新增 36 项：歌单链接、分享文本和纯 ID 解析，Cookie 归一化，合成 NCM 的元数据与 150 KB 音频逐字节解密，NCM 输出格式识别，以及五组尺寸下导入面板 5 个按钮的命中与边界 |
| NCM 真实样本 | 以 taurusxin/ncmdump 的 `test/test.ncm` 解密得到 FLAC；解出的 FLAC 音频帧 SHA-256 `34ce65c739782c39f4c597095ced4ed43bd7a7b0a5ff37634aee1486f25a4b2f` 与 `ncmdump-cli-2.0.1-windows-x64` 的输出音频帧一致，歌名、歌手、专辑和 4000 ms 元数据解析正常 |
| 网易云真实接口 | 2026-12-27 通过 Java 客户端读取歌单 3778678（热歌榜，200 首），解析 320 kbps exhigh 地址并实际下载 7,555,245 字节，识别为 MP3 |
| 未验证 | 本次没有 Android 真机或模拟器，没有实测 SAF 写入、前台服务通知、Android 13+ 通知授权、锁屏后长批量下载和断网恢复；QQ 音乐在线功能仍未接入 |

**Flow-0.2.0.apk SHA-256**

~~~
c7800172dedcc69ae38e8ba98f1b487d3b728e7d25dbf8bd43cab0fc873dbb84
~~~

**0.2.0 预览签名证书 SHA-256**

~~~
b8ba220d0a5ac1d24439d6b96a016fc59d5f4d0f0d4830511a630cc13663d867
~~~

该证书与 0.1.2 的 `39328548197d4ec76644bd7d26f0386f697a21ce6b5e6fe33c0621d2b514a291` 不同；没有原始私钥，0.2.0 不能覆盖安装 0.1.2，全新安装不受影响。发布前若需要覆盖升级，请用所有者保存的同一签名密钥重签。

## 0.1.2 历史验证

验证日期 2026-12-27　·　测试包 Flow-0.1.2.apk　·　版本号 3

### 0.1.2 构建证据

| 检查 | 结果 |
| --- | --- |
| 程序源码基线 | [189d3a4](https://github.com/lishangyin2008/shangyin_music/commit/189d3a4dbc79b73ba010f9c7613bbf495014bd1c) |
| 构建环境 | JDK 21，Android SDK Platform 35，Build Tools 35.0.0。命令行构建成功，有 Java 8 源级别和过时 API 警告 |
| APK | 7,877,401 字节，studio.flow.music，minSdk 28，targetSdk 35，入口 studio.flow.Main |
| 签名和打包 | apksigner 验证 v3 通过，单个测试签名，zipalign 检查通过。ZIP 校验通过，覆盖图片和四个 MP3 与工作树一致，音频无二次压缩 |
| 权限 | Manifest 仅申请前台服务和媒体播放前台服务权限，无 INTERNET 和全盘文件读取权限 |
| 内置音乐 | ffprobe 逐首检验，均为 MP3、48 kHz、320 kbps、约 32.04 秒。文件参数不代表耳机端输出 |
| 构建路径限制 | Gradle Wrapper 已纳入项目，未在此环境执行完整 Gradle 依赖下载及打包。实测包由 tools/build.sh 生成 |

**本次 APK 文件 SHA-256**

~~~
1e41be09ad95ffa24d3e63284692034eaf8dc689489f2bc8acbd761c02f15b32
~~~

**预览签名证书 SHA-256**

~~~
39328548197d4ec76644bd7d26f0386f697a21ce6b5e6fe33c0621d2b514a291
~~~

哈希只标识本次交付的文件。重新构建时密钥或打包时间变化都会导致文件哈希变化。

## 逻辑和布局检查

运行 bash tools/render.sh 1，[FlowTest](../tests/FlowTest.java) 报告 **272 个断言通过**。其中包括多次尺寸、控件和边界检查，不能据此推断已经在 272 台设备上试用。

| 范围 | 检查内容 |
| --- | --- |
| 清单 | 两份各 3 行合为 5 条。共同录音合并来源，现场版保留独立，歧义或时长不足时保持分离。验证带引号字段、BOM 和无效表头 |
| 关联 | 同一文档不重复，收藏关联本地文件后保留，按平台与文本联合筛选，MP3 列表排除试听和纯清单 |
| 播放 | 队列首尾循环、去重历史、偏好排序、缺失档回退、无损与 Hi-Res 标签判定 |
| 版式 | 350×650、360×800、384×854、412×892、448×998 五组逻辑尺寸。检查卡片翻动时底栏和当前曲稳定，弹层阻挡底栏触摸，搜索、进度条与队列能命中 |
| 安全区 | 顶部和底部三组输入分别为 24/48、36/16、46/26。验证系统区域无应用命中、四个导航目标仍可点击、播放器队列键跟随避让。此段只覆盖布局引擎，系统获取边距另做模拟器检查 |

[静音演示](ui/motion.mp4) 由界面代码按 30 fps 离线渲染，824×1784，12 秒。图片和视频用于复核视觉、手势方向与层级，帧率只描述视频本身。

## Android 模拟器实测

Android 9 测试环境使用 720×1560、280 dpi、三键导航的虚拟手机，采用软件模拟。首轮安装 0.1.1 成功。首次系统界面曾出现无响应提示，关闭提示后滑卡，首页由《海风来信》切到《红色时差》，底部当前曲未变。点击封面进入播放页，系统媒体会话显示《红色时差》且进入播放态。该轮观察到系统栏与应用控件重叠。0.1.2 已改为绘制前读取根窗口边距，并为早期系统增加可见区域和导航栏兜底。

**0.1.2 覆盖安装成功。** 在同一台模拟器上由 0.1.1 升级，系统包管理器读回 versionName=0.1.2。启动命令的等待阶段超时，随后系统焦点进入 Flow，首页实际完成绘制。状态栏与右上角加号、三键导航与底部四个标签均已分离。再次打开时，首页展示《海风来信》，底部保留上次的《去山野》。没有测量或承诺真机启动耗时。

在首页执行向左滑动，再点主卡封面。dumpsys media_session 读取到 studio.flow.music/Flow，歌曲《红色时差》，state=3、speed=1.0。随后在全屏播放画面观察到《去山野》的进度从 00:10 推进至 00:22，顶部控制与底部队列键均未被系统导航遮挡。

| 操作 | 系统媒体会话 | 屏幕观察 |
| --- | --- | --- |
| 滑到第二张卡并打开 | 《红色时差》，播放态 3，速度 1.0 | 随后进入《去山野》，进度持续更新 |
| 播放中发送下一首，键值 87 | 《月落之前》，播放态 3，速度 1.0 | 全屏封面、背景、标题和进度重置。为排除短曲自然结束的影响，另做暂停时切歌验证 |
| 发送暂停，键值 127 | 《月落之前》，暂停态 2，速度 0.0，位置 21297 ms | 界面显示 0:21，主按钮变为播放 |
| 暂停后再次发送下一首，键值 87 | 从第四首回到《海风来信》，播放态 3，速度 1.0 | 全屏标题、蓝色封面与背景匹配，截图显示 0:03。暂停时不存在上一曲自然结束，确认媒体键触发了切换 |

本次模拟器检查结束时，Android 崩溃日志缓冲区中没有匹配到流音进程的崩溃条目。这只覆盖上述操作。

使用 adb screencap 抓取的中途两帧为黑色，虚拟显示日志出现帧缓冲错误。换用模拟器自己的 screenrecord screenshot 接口取得下方正常的播放画面。下方三张图均为本次 Android 模拟器的原始截图。

<p>
<img src="ui/android9-home.png" width="30%" alt="Android 9 运行截图，顶部和三键导航均已避开">
<img src="ui/android9-player.png" width="30%" alt="Android 9 运行截图，全屏播放去山野">
<img src="ui/android9-pause.png" width="30%" alt="系统暂停后 月落之前 停在 0:21">
</p>

Android 11 的另一台软件模拟器出现系统服务重启，安装期间包管理器断开。先后尝试了流式和推送安装，未取得可靠运行结果。这一环境未计入通过项。

## 仍需真机验证

1. Galaxy S23 Ultra 或同类 Android 设备上的状态栏、返回手势、键盘、深色模式和 120 Hz 滑动。对长列表测试首帧和连续滚动，记录系统帧数据。
2. 连接耳机检查实际出声、声道、切歌、锁屏、通知、音频焦点、来电、断开设备及蓝牙切换。测试模拟器关闭了主机音频输出，无法据此判断音质。
3. 使用 [模拟清单和授权文件](../examples/README.md) 走完系统文件选择、合并、收藏、强停重启和失效重选。准备不同编码的本地文件，验证同一录音的首选文件打不开时能切换。
4. 检验真实 OTG 随身听能否以可写目录被系统选择。用独立空目录进行首次复制、同名跳过、容量不足、断连、中文文件名和顺序测试，比较目标与源文件哈希。当前仅筛选标准 MP3，硬件能否解码仍取决于具体规格。
5. 0.1.2 时两家平台在线登录、搜索、会员播放、清单链接和下载均未实现；0.2.0 的网易云歌单下载与 NCM 解密只完成了离线验证，仍需按上文真机验证。
