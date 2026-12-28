# ShangyinMusic（商隐音乐 · 原 Flow）

## [下载安卓 0.9.2 预览版](https://github.com/lishangyin2008/shangyin_music/raw/refs/heads/main/downloads/ShangyinMusic-0.9.2-preview.apk) · [文件页](downloads/ShangyinMusic-0.9.2-preview.apk)
<!-- flow-apk:start -->
## [下载安卓安装包 · Flow-0.9.0.apk](https://github.com/lishangyin2008/shangyin_music/raw/refs/heads/main/downloads/Flow-0.9.0.apk)

Android 9 及以上　·　8.3 MiB　·　正式签名版　·　[打开文件页](downloads/Flow-0.9.0.apk)
<!-- SHA-256 37a87189ef391ba695c941360d950769ead658ce149afae742f56967e201d5ec -->
<!-- flow-apk:end -->

**0.9.2 预览版可与正式版同时安装，请保留原应用。** Android 9 及以上，8.3 MiB。使用临时签名和独立包名 `studio.flow.music.preview`，账号、歌单和缓存分开存放。已装 0.8 系列同签名正式版的用户可以用 0.9.0 正式包覆盖升级。

**0.9.2 更新**　首页卡片松手平缓减速，播放条开合更柔和，改善切换时的闪黑。资料库歌单页可直接切换本机、网易云和 QQ 音乐，分别折叠创建与收藏分组。补充 QQ 封面字段识别和曲目图片回退。

[7 秒动效](docs/ui/preview-0.9.2.mp4)　·　[歌单界面](docs/ui/playlists-0.9.2.png)　·　[安卓预览源码](https://github.com/lishangyin2008/shangyin_music/tree/b683a9f8ece2c26a19e1fdc298b6a424523a81ee)　·　[构建记录](https://github.com/lishangyin2008/shangyin_music/actions/runs/52251009033)

<details><summary>0.9.2 预览包 SHA-256</summary>

`b1b770340c32db3d340f0d8e4a00703032409dc56bdf4d3d1721436f03b2c3e4`

</details>

**Windows PC 开发**　[Gemini 工作分支](https://github.com/lishangyin2008/shangyin_music/tree/pc/gemini)　·　[交接说明与任务清单](https://github.com/lishangyin2008/shangyin_music/blob/pc/gemini/GEMINI.md)

## 正式版 0.9.0

<img src="docs/ui/app-icon.png" width="72" align="left" alt="商隐音乐">

**商隐音乐 0.9.0**　把本机歌曲和可用的平台曲目收进同一份收藏。点一句歌词就能从那里听，横过手机可以同时看封面和歌词。

[查看 18 秒无声动效演示](docs/ui/motion.mp4)　·　[验收与性能](docs/QA.md)　·　[开发交接](docs/HANDOFF.md)　·　[路线图](docs/PLAN.md)　·　[同步记录](SYNC.md)

<p>
<img src="docs/ui/home.png" width="24%" alt="卡片主页">
<img src="docs/ui/playing.png" width="24%" alt="播放">
<img src="docs/ui/lyrics.png" width="24%" alt="听音导览">
<img src="docs/ui/sound.png" width="24%" alt="听感与输出">
</p>

## 0.9.0 · 从底栏滑进播放页

- **拖动底栏**　按住一个标签左右划，选中区域会沿着手指拉长、收拢，松手切换页面。Android 13 及以上的硬件加速画布可看到边缘折射，Android 12 支持局部模糊，旧系统使用渐变和高光。
- **上滑展开**　从小播放器上滑，封面会沿弧线展开。反向拖回可以收起，横划仍然切歌。播放键保留纯图形和按压反馈。
- **接着听**　首页优先显示最近听过的三首歌，空位由内置曲目补齐。「我的专辑」可直接打开唱片架。往下滚动可看平台返回的推荐和本机听歌日历。
- **逐字歌词**　带逐字时间的歌词按实际字宽推进，重新打开应用仍能从新缓存恢复。普通 LRC 保持整行高亮。

### 从唱片架选一首歌

播放页点「… → 我的专辑」收藏专辑。打开资料库右上角的唱片架，点封套抽出黑胶，查看本机已有曲目。点曲名从这一首开始，点播放按钮从第一首开始。也可以向右拖出、向左推回，或再点封套收起。

<p>
<img src="docs/ui/records.png" width="32%" alt="叠放的唱片">
<img src="docs/ui/sleeve.png" width="32%" alt="抽出唱片并展开曲目">
</p>

- **大型歌单**　网易云先显示已返回的曲目，缺少的详情最多三批并行获取，按歌单原顺序显示。QQ 歌单无总数时继续翻页。加载中断可以在原面板点「重试」。
- **封面**　分开存放小图和大图，大图加载时优先保留小图。为屏幕上的歌单封面保留独立缓存，减少滚动时回到默认图的机会。
- **歌词**　快速切歌时撤销旧请求。顺序播放稳定 1.8 秒后尝试预读下一首歌的封面和歌词。当前歌曲没取到歌词时可手动重新加载。仅本地模式停用在线预读和重试。

## 常用功能

- **点歌更快**　首次点在线歌曲可选音源，之后点歌名直接播放。右侧「…」照常打开操作面板。「设置 → 播放与歌词」可改回每次询问。大歌单分批出现，首批就能播，队列右侧可以拖动排序。
- **首页推荐**　绑定账号并开启自动同步，或在资料库刷新歌单，尝试加载网易云每日推荐、QQ 猜你喜欢和平台歌单。QQ 的「我喜欢」有独立入口。依赖平台登录、授权和实际返回，未获取推荐时显示本地卡片。
- **播放和歌词**　点击封面进入歌词，播放中静置 2.2 秒自动沉浸，轻点唤醒。支持调整等待时间、字号、翻译和单曲时间偏移。播放键去掉圆底。Android 12 及以上硬件加速画布使用模糊背景，旧系统保持文字对比度。
- **离线和输出**　播放菜单可缓存获准的完整音频。「资料库 → 离线」可查看或移除。「播放与歌词」可调容量上限、申请 USB Bit-Perfect。仅 Android 14 及以上且设备支持时尝试，请先调低耳放音量。系统接受偏好也不保证独占硬件。
- **听歌日历和黑胶架**　设置或首页下方可查本机日、周、月时长，颜色从暗灰到薄荷绿表示时长递增。统计沿用本机已有记录。播放菜单里收藏当前专辑，点资料库右上唱片图标翻看。按歌手和专辑名归组，只播放已收进本机资料库的歌曲。

<p>
<img src="docs/ui/quality.png" width="31%" alt="播放菜单">
<img src="docs/ui/calendar.png" width="31%" alt="听歌日历示例">
<img src="docs/ui/playOptions.png" width="31%" alt="播放与歌词设置">
</p>

预览图与动效使用桌面渲染和示例数据。实际性能、账号内容及 USB 路由以设备为准。

## 装好后试这几步

1. 点首页卡片播放内置器乐，再点底部播放器展开。点封面或「词」打开听音导览。长按首页卡片可更换内容。
2. 点任意一句跳转。滑动歌词可以先看别处，点「回到当前」恢复跟随。拖动进度条时先预览，松手才跳转。暂停时跳转会保持暂停。
3. 在资料库点「＋」导入本地音频。选中要听的歌曲，再通过「＋ → 导入歌词」关联 UTF-8 LRC。支持多时间戳、偏移、同时间双语和带词级时间的增强 LRC。普通文本可滚动阅读。
4. 点音质文字或右上角「…」选 HD、无损或 Hi-Res。目标档缺失先逐级向下，保留可用原档。切换时原音源尽量继续播放，备用解码器准备好并对齐后才接替。按实际响应标注，网络、设备和权限都会影响等待时间。
5. 点底部声波图标调节 10 段 EQ、单峰参数、左右平衡、动态音量、切歌淡入、本地连播预载、黑胶和减少动态效果。输出类型随系统路由变化。

<img src="docs/ui/landscape.png" width="78%" alt="横屏播放与歌词">

## 资料库、账号与随身听

- 搜索结果显示来源，收藏和播放队列由本机维护。可选来源依赖对应账号、地区、歌曲权限和接口返回。仅有歌曲信息时不保证能播。设为「仅本地离线」可停用在线搜索、后台歌单同步、在线封面与歌词请求和在线候选。
- 粘贴带 ID 的 QQ 音乐歌单链接可以尝试读取公开列表、保存曲目信息。网易云歌单保留原有授权下载路径。请仅操作有权获取、保存和转码的普通音频。没有 QQ 整单音频下载，不提供受保护缓存解密。
- 随身听只认 MP3 时，打开「设备」，勾选本地 MP3，选中通过 OTG 接入的目标目录。已有同名文件跳过。支持追加和改名的目录可尝试从中断位置继续，重试时保持歌曲选择和顺序一致。
- 设置可导出与合并收藏、歌单 JSON，备份不含音频、私钥或账号令牌。可从设置打开仓库，并检查选定 APK 的包名、签名和版本。
- 资料库采用 SQLite 增量写入。性能对照仅针对独立方法，见[测试条件和原始中位数](docs/QA.md)。

## Windows PC 桌面版（0.9.0-pc）

仓库 `desktop/` 目录新增零外部依赖的 Windows 桌面版（Node.js v20+ 本地后端 + Microsoft Edge 独立应用窗口），沿用与安卓版一致的烟熏液态玻璃、封面自适应氛围光、同心圆角与柔光阴影设计语言，并针对宽屏重新设计三栏布局、快捷键和 Web Audio 实时 10 段 + 单峰参数 EQ。

- 双击启动：[desktop/ShangyinMusic.vbs](desktop/ShangyinMusic.vbs)（静默拉起服务与无边框桌面窗口）或 [desktop/ShangyinMusic.cmd](desktop/ShangyinMusic.cmd)（保留控制台日志）
- 详细说明、快捷键与数据目录见 [desktop/README.md](desktop/README.md)
- 与 Android `schema: 1` JSON 备份完全互通；Cookie 仅存本机 `%LOCALAPPDATA%\ShangyinMusic\auth.json`，严禁发送给音频/图片 CDN；默认仅监听 `127.0.0.1` 并强制校验 `X-Shangyin-Token` 和 CSP。

## 开发

使用 Android SDK 35、Build Tools 35.0.0、JDK 17 或 21。开发验证可运行 `bash tools/render.sh 2`、`bash tools/build.sh`、`bash tools/check-apk.sh`。仓库发布包只能通过固定证书校验后更新。具体见[发布流程](docs/HANDOFF.md)。

[音源接口边界](docs/PORTING.md)　·　[素材与隐私](NOTICES.md)　·　[清单示例](examples/README.md)
