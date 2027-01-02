
## 2027-01-02 · 0.21.0 / 43

基线 8c667fa。826cfea 分离下载与本地导出，离线文件回执在目录数据库事务提交后清理。51dfe5c 桌面歌词复用 Playback 和已有时间轴。4f9075c 补充音频与 DRM 检查、断网重试及两行进度。Android 35 ECJ 编译、原证书签名、未签名包逐项比对、桌面回归与原创合成样例通过。[正式候选检查 #194](https://github.com/lishangyin2008/shangyin_music/actions/runs/53288689375) 通过 Android 9 同签名覆盖、重启、收藏和第二首播放。Android 15 [隔离预览 #196](https://github.com/lishangyin2008/shangyin_music/actions/runs/53289810886/job/165031471196) 通过原创 WAV 离线入库、重启播放和切歌、暂停、跳转、拖动、锁定、关闭、空歌词、横竖屏、撤权、重新授权与退出。正式 APK 未包含测试探针。#195 将终止服务与重新播放放在同一回调，4 秒后未通过第二首播放断言，尚未定位，此路径与正常切歌分开记录。下载解析与传输用模拟响应验证，未实测平台到系统目录端到端。无三星、华为真机及真实账号授权下载验证。酷狗、汽水未开放。

## 2027-01-02 · 0.20.1 / 42 原证书签发
修复 EQ 连线和 QQ 歌单计数，升级检查延伸至 0.20.0 → 0.20.1。桌面回归、曲线连续性像素检查、Android 编译、原证书和未签名构建内容比对通过。未实测 QQ 账号与实体手机。SHA-256 699de1a2f8d8fa75caa5d5b6f339f6fcfba523bb621a48e4d0b85d3f20ab5e8b。

## 2027-01-02 · 0.20.0 / 41 原证书签发
基于 76669f4，Android 35 工具链与 ECJ Java 8 编译，正式包 studio.flow.music。包名、权限、对齐、资源及签名检查通过，证书指纹与 0.18.1 一致。SHA-256 dc7b9c57e79edeabe66cd08b171ba2944920685692e60e2bf67c82f68a0401cd。未实测覆盖升级、真机马达或新平台授权。未手动启动 Android 9 模拟器。

## 2027-01-02 · 触觉与按压反馈 93a4fa8
小控件高光、滚动取消、减少动态效果、重复选择去震、EQ 与声道过零反馈。Android 35 Java 编译和桌面回归通过，新增按压像素检查单独通过。未实测实体马达，未手动启动 Android 9 模拟器。main 同步源码，不替换 0.18.1 正式下载；0.20.0 未签发，酷狗和汽水仍待授权配置。

## 2027-01-02 · Gemini 合入与歌单、搜索首轮优化
dev/android-0200 的 bc57412 合并 5e85399 和 90dd402，5252aad 接入 5 个模块与界面测试、歌单操作图标、搜索选中动画、行高光及触觉。预览 docs/ui/search-playlist-0200.jpg。Android 35 Java 编译、独立模块与桌面回归通过；删除重复搜索提示后补跑搜索套件。Android 9 模拟器按要求暂缓，未构建签发 APK。酷狗、汽水仅未配置模块，真实网关、凭证存储和宿主登录尚未接通，勿显示可登录。后续实机核对拖动与触觉，继续歌单封面和搜索结果设计。

## 2027-01-02 · D 方案首版 e57d13b
我的 → 歌单采用左右循环卡片，支持两侧点按、横滑吸附、上滑压缩和会话内分平台位置恢复。当前仅全部、本机、网易云、QQ，待新模块接入后扩展。未修改 Gemini 负责文件。Android 35 Java 源码编译通过；桌面回归分段通过，新增 PlatformDeckTest 覆盖 2200 个歌单、四种宽度和取消手势。APK、真机手势及震动未验收。下次接手先核对两个 feat/gemini-*-0200 分支。

## 2027-01-02 · 0.20.0 开发底座
dev/android-0200 从 564a5d2 建立。fc447ba 平台能力与模拟验证，77191b4 下载页分离及交互组件。平台卡片采用 D 方案，尚未实装。真实登录和旧模型桥接待完成。Java 回归通过，Android APK 未构建。协作边界见 docs/GEMINI_0200.md。正式下载仍为 0.18.1。

## 2027-01-01 · 0.18.1 / 40 正式发布

已按用户 15:13 明确指示「别测了，直接推main」将原签名发布提交 c6ff276 快进至 main。签名覆盖升级 [53103765830 / API 28](https://github.com/lishangyin2008/shangyin_music/actions/runs/53103765830/job/164442291453) 验证 39→40 同包名、同证书、安装字节、收藏重启及第二首播放全部通过；build 成功。此前候选三项 CI 通过；签发 CI 的 Android 15 一起听历史对齐偶发超时（300 ms），单项已重跑，用户要求不等待结果，因此未宣称签发 CI 三项全绿。实际 One UI 玻璃、实体耳机、安全锁屏与 AOD 待真机验证。正式下载 Flow-0.18.1.apk；原包名 studio.flow.music / 40；SHA-256 `79f61185eb819b45f3c27b0ef6c452144d6254788e09b7e0c301de172daebda4`。本轮到此停止，不继续开发。

## 0.18.1 原签名候选 · 2027-01-01

授权直接签发，候选源码 a2b15c8，交接 48fe190。原证书摘要与正式版一致；签名 APK SHA-256 `79f61185eb819b45f3c27b0ef6c452144d6254788e09b7e0c301de172daebda4`，非签名载荷与候选一致。待本次实际 39→40 覆盖升级 CI 验收后合并 main；不另开后续版本。

# 商隐音乐 Android 开发交接

## 2027-01-01 · 0.18.1 / 40 候选就绪，未签发

[源码 a2b15c8](https://github.com/lishangyin2008/shangyin_music/commit/a2b15c873c7dcd92fd5c60e846803530c9ad0b86) 的 [CI 53101959099](https://github.com/lishangyin2008/shangyin_music/actions/runs/53101959099) 三项通过。详见[安装、截图索引、哈希与签发交接](ANDROID_0181.md)。保留正式 0.18.0 / 39。当前只交付独立预览与未签名候选，等待用户指示。

两系统模拟器使用 Android 测试宿主绑定三个音乐日历实例，检查尺寸、重启恢复和点按。Android 15 实际点按媒体面板，Android 9 调用通知动作。两者均确认熄屏媒体键事件、停止会话及移除通知。手动拖拽、三星与 Xperia、真实锁屏和实体耳机待验。原签 39→40 尚未执行。

## 0.18.1 · 媒体停止与签发后升级入口

- ef5ee8a 的 Android 15 测试宿主验证三实例、空态、往返缩放、重启、六行月份和点击统计页。亮暗背景截图确认日历显示正常，原猫图标安全边距过大，本步只在卡片使用相同路径的紧凑视口。
- 该次媒体回归再次复现连续切歌后停止清理超时。停止时先结束会话并移除前台通知，避免发送新暂停通知与清除竞争。断言拆开检查停用与移除。延长第一张媒体截图的等待以便系统完成取色，不改实际播放速度。
- 39 基线下用 --upgrade-0181 传入正式签发包。日后正式工作树已标为 40 时默认验收同一升级链。纯逻辑和脚本检查通过，两系统完整结果待 CI。

## 0.18.1 · 小组件宿主回归入口

一次性模拟器安装独立预览后执行 bash tools/probe-playback.sh --calendar28 或 --calendar35。仅在该模拟器给预览测试宿主临时绑定许可，退出时撤销。两次 instrumentation 按原 ID 重连，检查三档、空态、90 分钟汇总、缩放和整卡触控。另用合成六行月份和两种背景检查文字与边界。测试宿主不是厂商 Launcher。CI 与截屏待回读。

## 0.18.1 / 40 · 音乐日历（开发分支）

桌面添加「音乐日历」，一个原生提供程序按可用空间在紧凑、月历、月历＋今日和近七天之间切换，整卡直达原听歌日历。只读 listening-days，未启用逐曲记录，不采集壁纸，不含播放按钮。银白文字、轻高光透明底，实际合成由宿主负责。Android 12+ RemoteViews 尺寸映射，旧系统使用横竖尺寸。无位图传输，按日历变化跳过重复推送，播放中每五分钟至多检查一次，停止时补查，系统每小时校正。没有组件时不启动服务。

本地 bash tools/render.sh --test-only 含 480 个月、跨月、闰年及空态。下一步补系统宿主、多实例和点击检查，正式签发与真机待验。

## 2027-01-01 · 0.18.1 / 40 范围更正

- 最新要求以小版本 0.18.1 / 40 交付。自 b218789 继续至 feat/android-0181-system-media，保留旧开发检查点。旧 0.19 开发标记及其产物全部停用。仅系统媒体与音乐日历三种响应式展示，不含播放按钮。
- 正式 main 26e10fa / 0.18.0 不动。独立预览 studio.flow.music.preview01811（0.18.1-dev1），脚本更正为 --rc-0181、--upgrade-0181。临时树版本印记与脚本语法已验证。

## 2027-01-01 · 0.19 方向确认及测试诊断

- [f85825d](https://github.com/lishangyin2008/shangyin_music/actions/runs/53099704075) 构建通过，Android 9 已起播，前台通知复合断言失败。本步分别检查打开和关闭意图，并直接核对系统 ActivityManager 的本应用 Playback 前台记录，记录返回的 notification flags。不凭界面或本地状态判断。
- 新确认桌面小组件范围为高透明音乐日历，紧凑、标准、大卡三种尺寸，均不含播放控件。只复用原有每日聚合，整卡进入已有日历，不打开逐曲记录。

## 2027-01-01 · 0.19 系统媒体 · 端到端验收入口

- 5f8c300 播放服务变更已回读。独立测试 APK 只用于空白 API 28/35 模拟器，复用原有内置试听。首页实际触摸 deckPlay，从通知里的 MediaSession.Token 连接系统控制器。检查标题、歌手、专辑、封面、时长、暂停拖动、过期按钮幂等、屏幕关闭后媒体键下一首和耳机键暂停/恢复，通知上一首/下一首及会话停止清理。
- 保留系统面板、暂停、唤醒和换曲截图。原生暂停按钮可定位时测试直接点按，否则调用通知动作并在结果中区分。没有增加应用无障碍或悬浮权限。脚本检查通过，待 CI 实测。

## 2027-01-01 · 0.19 系统媒体 · 服务侧适配

- 71e3ffa 验收脚本已回读。SystemMedia 从 Playback 当前解码状态同步会话、通知、封面、歌名、歌手与专辑。封面限制长边 320 px，在封面或元数据变化时才重发，进度不反复重建通知。用已有心跳纠偏，拖动完成用解码器实际位置校正，等待与暂停不推进。保留系统标准上一首、播放/暂停、下一首，使用显式不可变、分开的播放和暂停意图。停止清理会话，不加悬浮权限。
- 原 mediaPlayback 前台声明不变，提升失败不再请求音频焦点。POST_NOTIFICATIONS 不作为媒体会话前置条件。离线全量回归及时间轴边界测试通过。两系统界面及通知行为仍需模拟器验证，三星私有面板未验。

## 2027-01-01 · 0.19 系统媒体 · 隔离开发基线

- 从 main 26e10fa（0.18.0 / 39）建立 feat/android-019-system-media。当前只做系统 MediaSession / MediaStyle 适配。用户已取消带播放控件的桌面小组件，信息展示方向待说明。应用内播放器、歌词、底栏、智能库与正式下载保持不变。
- 基线 render.sh --test-only 通过。独立沙盒 studio.flow.music.preview0191 / 0.19.0-dev1 / 40。脚本语法和 CheckFavorite 编译通过。新增 --rc-0190 未签名归档重建和 --upgrade-0190 授权签发后验收入口，开发分支 CI 只验历史正式链至 39 与拒绝错误候选。无签发、未验证 39→40。

## 2027-01-01 · 0.18.0 / 39 已正式发布

- 已用原证书签发并非强制快进 main：[正式提交 c730ea6](https://github.com/lishangyin2008/shangyin_music/commit/c730ea6df192e163e4da10f2f1cc30360d064a6e)，[下载 Flow-0.18.0.apk](https://github.com/lishangyin2008/shangyin_music/raw/refs/heads/main/downloads/Flow-0.18.0.apk)，8,983,857 字节，SHA-256 `1abb2f460211c5a5ec0028e9c3bab9b41eca0e6d6b3f4827138d606c01729c40`。远端 README、Manifest 与 APK blob 回读一致，包名 studio.flow.music、0.18.0 / 39。
- [正式签发 CI 53081289524](https://github.com/lishangyin2008/shangyin_music/actions/runs/53081289524) 三项全绿；[API28 升级日志](https://github.com/lishangyin2008/shangyin_music/actions/runs/53081289524/job/164371399036) 确认 38→39 原签名覆盖、安装字节、身份、收藏重启和第二首播放。签后全部非签名载荷与干净重建一致。
- 本版交付智能音乐库索引、保守可逆去重、四维虚拟分类、默认关闭的逐曲本地记录和五类智能歌单；原收藏及歌单保留，主播放器、歌词控件和底部导航不增项。平台元数据可整理，智能歌单播放仅限已有合法本地音频。候选一起听间歇超限与真机表现仍待复核。不开始后续版本。

## 2027-01-01 · 0.18.0 / 39 · 原证书已签发候选

- 小李 11:16 授权正式推 main。沿用已验收未签名候选 SHA-256 `7fa9b4047a794a380154143324e3e6296a9d75b73539c684ab70c1f80a268a7d`；原证书 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`、包名 studio.flow.music、版本 0.18.0 / 39、签后完整载荷和对齐已核对。候选 `downloads/Flow-0.18.0.apk` 8,983,857 字节，SHA-256 `1abb2f460211c5a5ec0028e9c3bab9b41eca0e6d6b3f4827138d606c01729c40`。临时签名材料已移除。
- 无应用代码改动（仅正式版本印记）；CI 默认识别正式版本 39 并执行 38→39 实际覆盖验收，不能以此前候选三项通过代替正式安装测试。README 及下载更新。待正式候选 CI 全绿、原证书升级与收藏重启、第二首播放通过，才快进 main。主播放器和底部导航控件未增加；记录默认关闭，智能歌单实际播放限已授权本地文件。

## 2027-01-01 · 0.18 三阶段验收完成 · 待授权签发

- [验收与使用说明](ANDROID_018.md) · [源码 0e160d6](https://github.com/lishangyin2008/shangyin_music/commit/0e160d63860b7bdd51d198a1201d50d540335cbb) · [CI 53072765605 最终三项通过](https://github.com/lishangyin2008/shangyin_music/actions/runs/53072765605)。Android 9/15 各 1504 条合成来源，五类歌单、暂停拖动、后台循环、重启推荐、关闭与清除、原收藏及歌单保留通过。Android 15 一起听首次 121 ms 超限，同提交重跑 98 ms。保留 120 ms 门槛，待真机复核。
- 独立预览 dev2、0.18.0 / 39 未签名候选及两组模拟器截图已留存。候选 SHA-256 `7fa9b4047a794a380154143324e3e6296a9d75b73539c684ab70c1f80a268a7d`，工作树、独立归档及第二 Runner 一致。旧阶段产物不作为本轮签发输入。
- 本次仅文档。正式 main 仍 0.17.0 / 38，不签发、不合并。真实原签名 38→39 未验。收到正式发布指令后再按报告核验，当前阶段到此停止。

## 2027-01-01 · 0.18 完整探针及动效构建修复

- [d621729](https://github.com/lishangyin2008/shangyin_music/actions/runs/53071453516) 两系统模拟器均通过。各观察到 2 次达标、2 次结束、1 次早跳、1 次后台单曲重复，重启推荐命中，关闭保留、清除后再重启为空，收藏和原歌单保留。旧包、预览、未签名与缺失文件被拒。独立 build 的动效脚本漏列新模型，导致该次总结果失败。
- 本步不改应用。补齐独立动效渲染清单，本地完整渲染 824×1784、18 秒、1080 帧。另在隔离预览中添加 45 天前的独立合成日记录，验证久别收藏所选 UID 和理由，不写入产品或从旧历史推算。全套 CI 重新执行。

## 2027-01-01 · 0.18 候选验收入口（不签发）

- 995618b 已回读。本步仅扩展签发方验收脚本。干净开发分支、JDK 21、Android 35 / build-tools 35.0.0，运行 `bash tools/rebuild-0160.sh --rc-0180` 比对工作树与归档的未签名包。未授权发布前不要修改版本印记与正式下载。
- 待明确授权并由原证书持有人独立签发后，仍在该开发分支原始检出，用空白 API 28 模拟器运行 `bash tools/smoke-api28.sh --upgrade-0180 /path/to/signed.apk`。锁定旧包至 0.17.0，核对 39 身份、原证书、重建载荷与安装字节，38 写入收藏，覆盖后验重启保留及播放。默认分支 CI 只做负向拒绝和历史链，不能据此声称 38→39 已通过。
- 脚本语法、Java 编译、参数入口已通过。此提交包含上一步智能歌单完整测试，待回读 CI。

## 2027-01-01 · 0.18 第三阶段 · 今天听点啥

- [10789ad 三项通过](https://github.com/lishangyin2008/shangyin_music/actions/runs/53070300613)。含计量与五类模型。Android 9/15 均从智能音乐库开启逐曲记录，进程重启，播放合成 WAV，系统暂停并拖到 18 秒，暂停时未累计，继续播放约 1.5 秒，记录由 1530→2954、1569→2999 ms。旧歌单与收藏、一起听回归通过。5e08836 早期运行被同分支新提交取代。
- 唱片架 → 今天听点啥 → 切换歌单。后台读取近 365 天聚合与纠错信息，提供最近常听、久别的收藏、同曲风收藏、同年代收藏、跨平台混听及每日精选。可从这里管理记录。只匹配有本地音频的现存 UID，播放时沿用本地队列。每日精选增加喜欢的本地曲目回退，不添加首页入口。
- 离线全量回归通过。扩展 Android 9/15 合成探针，含系统切歌、退到后台单曲循环、进程重启、关闭与清除。下一步核对完整 CI。

## 2027-01-01 · 0.18 第三阶段 · 本地歌单规则

- 5e08836 逐曲记录已回读。[验收](https://github.com/lishangyin2008/shangyin_music/actions/runs/53070049908) 进行中。
- SmartMix 使用统一录音分组与纠错信息。每个 UID 的计数只随其首个来源归属一次。最近常听要求 30 天内两次达标，久别收藏须有实际记录且至少 30 天未听，缺记录不推断。其余按明确曲风、年代及可匹配的不同来源生成，逐曲保留理由。仅输出有本地文件的候选。
- 1800 首合成曲目与 5004 来源回归通过，含拆分后不重复计数、冷启动、现场版、未知项及日期边界。下一步在原「今天听点啥」接入。

## 2027-01-01 · 0.18 第三阶段 · 本机逐曲记录

- a5dc4c9 已回读。本步接入播放服务、缓冲/拖动/暂停/跨解码器切换、结束及手动换曲。我的 → 工具箱 → 智能音乐库 → 听歌记录，默认关闭，单独开启、关闭或清除。仅在本机按 UID 摘要及自然日聚合，无歌名、地址、账号。每约 20 秒批量异步写入，暂停与销毁提交，进程突杀可能损失最后一批。写入时清理 365 天之前的日记录。未改旧历史与统计。
- 离线 render.sh --test-only 全过。独立预览改为 0.18.0-dev2 / studio.flow.music.preview0182，新增两系统实际入口开关、重启、合成音频暂停与拖动校验，待 Actions。

## 2027-01-01 · 0.18 第三阶段 · 计量规则

- 纯 Java 逐曲计量与合成时钟用例通过，尚未接入播放器。真实进度与单调时钟取小值，跳变不计。听满 30 秒或短曲一半计一次。自然到达尾端且已达标计结束，单曲重复后再次达标计循环。至少听 1 秒但未达标时主动换曲才计早跳。
- 暂停、缓冲、拖动或同曲更换解码器只重新锚定进度。下一步接入默认关闭的本机存储和清除入口。

## 2027-01-01 · 0.18 前两阶段验收通过 · 独立预览，未发布

- 基于 main 30c410e（正式 0.17.0 / 38），开发分支 feat/android-018-recordings。入口「我的 → 工具箱 → 智能音乐库」。[第一阶段 d9094e7](https://github.com/lishangyin2008/shangyin_music/actions/runs/53064364073) 和 [第二阶段 2233aa4](https://github.com/lishangyin2008/shangyin_music/actions/runs/53068012735) 各三项通过。后者 build 164328626081、upgrade 164328625670、glass 164328625914。
- 5004 来源模型测试。Android 9/15 模拟器各新增 1504 条合成来源，从界面验证中文与空搜索、现场版分开、按来源拆分及重启后恢复、收藏与原歌单保留。无变更写 0 条，改 1 条写 1 条。四维分类、未知曲风、中文筛选、虚拟歌单合成 WAV 本地播放和系统暂停通过。未加入外部请求，平台临时记录仍受原加载周期限制。
- 一起听原门槛通过，先前偶发超限原因未定。Android 15 播放页三轮含提前返回，25 次采样未见全黑。软件模拟器 95 帧中位 216 ms、p95 550 ms，不代表手机帧率。待真机核实大库、动效和音频对齐。
- 独立预览 studio.flow.music.preview0181 / 0.18.0-dev1 / 39 见下方 af3c52e 摘要。2233aa4 仅调整测试隔离，前后未签名预览 SHA-256 同为 `4314b0d2271fb06ffd1b56992d19b0784c655490d3a500498140ee1d6f8a8c71`。
- 候选 studio.flow.music / 0.18.0 / 39。JDK 21、SDK 35、build-tools 35.0.0 在干净检出运行 `bash tools/rebuild-0160.sh --rc-0180`。工作树、git archive、另一 Runner 产物 Flow-0.18.0-unsigned.apk SHA-256 均为 `f78bb96e8d13a1a3e2a769f766236bfdbd936e7c28d84c3e202b40112893b15f`。签名升级仅验至 38，39 未签发。待明确发布授权后另验原证书、安装字节、38→39 保留数据与重启播放。
- 第三阶段尚未启动。Library.remember 只保留去重的最近 100 首，PlayLog 只记按天总时长。后续先做可关闭和清除的本地逐曲记录，验证真实播放、跳过、循环、暂停恢复与后台切歌，再整合「今天听点啥」。无可靠记录时沿用现有收藏回退，不反推历史。

## 2027-01-01 · 0.18 第二阶段 · 测试隔离

- [af3c52e 验收](https://github.com/lishangyin2008/shangyin_music/actions/runs/53065926247)：构建和 Android 9 通过。Android 15 两次均通过智能库、重启、四维虚拟歌单、合成 WAV 真实本地播放和界面回归，但随后一起听对齐误差 123 和 295 ms，超过 120 ms。尚不能认定原因。
- 新探针在返回之前用系统媒体控制暂停合成 WAV，同时确认播放请求和解码器均停下，避免下一探针替换测试提供方时仍在播放。保留一起听门槛。此提交只改探针，未改任何应用代码。离线分组用例再次通过。
- 预览 0.18.0-dev1 / 39 SHA-256 `9a6a1887a6ad6b32741338d484b580649b35924a2856257cef03cefd09a63e54`，仅对应 af3c52e 构建机独立预览。未签名正式候选 `f78bb96e8d13a1a3e2a769f766236bfdbd936e7c28d84c3e202b40112893b15f` 已由三次构建核对。

## 2027-01-01 · 0.18 第二阶段 · 分类与本机播放

- 1cad88e 分组模型已回读，接入「我的 → 工具箱 → 智能音乐库 → 分类」。可选歌手、专辑、年代、曲风，检索歌单或歌单内曲目，未知信息明确标出。虚拟分类独立显示，不写回本机或外部歌单。
- 用户点「播放本地」后按当前结果、有效文件和现有 UID 重新取本地队列，按录音去重，跳过纯平台条目。复用 localQueue，不新增播放权限、网络请求或外部服务。
- 5004 来源及虚拟分组逻辑回归通过，新增 Android 9/15 重启后按四维度筛选，打开曲风歌单，检查未知项，用独立测试应用的合成 WAV 实测播放状态、进度和收藏。正式 0.17.0 不动。

## 2027-01-01 · 0.18 第二阶段 · 可选标签与虚拟分组

- 第一阶段 [d9094e7 三项通过](https://github.com/lishangyin2008/shangyin_music/actions/runs/53064364073)。Android 9/15 均通过真实入口、1504 条合成来源、进程重启、收藏与歌单、分开/恢复、未改零写、改一条写一条，以及一起听回归。历史签名链验证到 38。第一阶段未签名包 SHA-256 `3a8b31f5ff6a5ef1277fc2c7e26f9a24b796465b845f51dc41cfdf74039e3e27`，仅对应第一阶段。
- 本步使用合法本地导入标签、CSV 与既有平台响应中明确给出的字段，补全 ISRC、发行年份和曲风的可选保存及备份。无新请求。按歌手、专辑与艺人、年代、曲风产生只读分组，缺失与矛盾单列未知。不扫描旧文件，旧数据读到缺失项时不推断。
- render.sh --test-only 全过。新增大库虚拟分类守恒、同名专辑、日期、曲风、矛盾信息及仅本地队列测试。下一步接入分类页面。

## 2027-01-01 · 0.18 第一阶段 · 独立验收与候选

- [8bff05a 验收](https://github.com/lishangyin2008/shangyin_music/actions/runs/53063213853)：build 和 Android 15 通过。真实入口确认 1504 条合成来源、空搜索、中文、现场版本、分开、重启后恢复、原收藏歌单及不变记录零写入。Android 9 在此前的一起听验收对齐 189ms 超出 120ms，未跑到音乐库。现将音乐库探针前移，增加只改一首只写一条验证，保留一起听全部门槛。
- 新增开发分支 JDK 21 + SDK 35 的 `bash tools/rebuild-0160.sh --rc-0180`，按工作树与 git archive 比对 0.18.0 / 39 未签名包。另一 Runner 独立生成 api28-check/Flow-0.18.0-unsigned.apk。临时树版本与脚本语法检查通过。未变更 app 正式版本、证书、下载，尚无 38→39 正式升级验证。

## 2027-01-01 · 0.18 第一阶段 · 入口、持久化与双系统探针

- 核心 0955090 已远端回读。我的 → 工具箱 → 智能音乐库，全部、重复项、已分开及搜索。点记录查看平台、标识、原歌单及收藏状态，按来源分开或恢复自动匹配。只改变展示，原歌单及队列不动。
- 资料库仍由现有 CatalogDb 保存。独立 recordings.db 在首次打开时生成，之后按来源比较，增量替换或清理变化项。后台单线程，原生回收列表。平台临时歌单仅取当前已加载记录，未入资料库的会话内容不额外落盘，重启后取决于原有歌单是否已加载。无外部请求。0.17 旧数据缺 ISRC 可直接读取。
- 本地 render.sh --test-only 通过。新增一次性预览限定 API 28/35 探针，1,504 条合成来源、搜索、拆分、重启后还原与原歌单收藏校验，截图 recordings-*.png。CI 结果单独记录。

## 2027-01-01 · 0.18 第一阶段 · 只读录音归组核心

- 从 30c410e（正式 0.17.0 / 38）另开 feat/android-018-recordings，保留图标、动效和正式下载。独立预览 studio.flow.music.preview0181 / 0.18.0-dev1 / 39。开发分支单独核对历史 38 原签名与整包摘要，显式升级验证仍需独立重建。
- RecordingIndex 从资料库、已加载且可见的各平台歌单和本机收藏快照取元数据，忽略内置演示。按平台 ID、资料库 UID 和文件位置追溯，保留原歌单和收藏。兼容 CSV 的 ISRC、isrc、录音编码列与旧 SQLite JSON。缺 ISRC 要求完整歌名、歌手、专辑和相近时长，保留版本标识，同一平台多个候选不推断。带 ISRC 的新记录保留独立来源。
- 基线及改动后 tools/render.sh --test-only 均通过，新增 5004 来源的冲突、版本、解绑、拆分与恢复等测试。此提交仅含模型，下一步接离线索引、用户入口与双系统验收。

## 2027-01-01 · 0.17.0 / 38 已正式发布

- 已将原证书签发提交 [1a9c64e](https://github.com/lishangyin2008/shangyin_music/commit/1a9c64e37e77383d1e5f52b888b6f620ebd3acde) 非强制快进 main；[正式下载](https://github.com/lishangyin2008/shangyin_music/raw/refs/heads/main/downloads/Flow-0.17.0.apk)，8,938,801 字节，SHA-256 `9ceaaeaed4cff9274248bf6dc222c2dc0bb434ec1c6f2f3903abc5016b2ddec0`，包名 studio.flow.music、版本 0.17.0 / 38；远端 README、Manifest 和 APK blob 已回读。沿用原证书及已验候选的全部非签名载荷。
- [正式签发 CI 53059578940](https://github.com/lishangyin2008/shangyin_music/actions/runs/53059578940) 三项通过。[API28 升级日志](https://github.com/lishangyin2008/shangyin_music/actions/runs/53059578940/job/164301011207) 明确 37→38 同身份覆盖升级、安装字节、收藏重启与第二首播放通过。
- 本版交付全局帧同步及可逆动效、系统触觉反馈、用户提供的新猫耳声波图标、非阻塞冷启动描线与眨眼。真机高刷新率、振感和完整眨眼仍待确认；候选 API28 一起听曾对齐超时、同门槛复测通过，未宣称消除间歇问题。智能音乐库按最新指示暂缓，本版本不含相关代码；正式发布后暂停开发。

## 2027-01-01 · 0.17.0 / 38 · 原证书已签发候选

- 未签名输入 SHA-256 `594b07bec29fabea1a09a3ab6859d20e32fb651f715517116ca7d076c5f4930c` 与候选 CI 53057328860 一致；原证书 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`、包名 studio.flow.music、版本 0.17.0 / 38、APK对齐与签后全部非签名载荷已核对。正式候选 `downloads/Flow-0.17.0.apk` 8,938,801 字节，SHA-256 `9ceaaeaed4cff9274248bf6dc222c2dc0bb434ec1c6f2f3903abc5016b2ddec0`。临时签名材料已移除。
- 仍须正式候选 CI 实际验证 37→38 同签名升级、安装字节与身份、收藏重启和第二首播放；三项通过才快进 main。真机高刷、振动、完整启动眨眼及实际性能仍待确认；API28 一起听首次对齐失败后同门槛复测通过，不宣称已完全解决间歇问题。智能库暂缓。

## 2027-01-01 · 0.17.0 / 38 候选实测 · 待原证书签发

- 以 main 9ed75fe（正式 0.16.0 / 37）为基线，图标 55aadf6、动效 dbfd999、入口探针 cd5bbdd、[候选源码 e9e974c](https://github.com/lishangyin2008/shangyin_music/commit/e9e974c6385bff9201821aa20e95c3b1700ce70b) 均已回读。本条仅更新交接。未引入智能音乐库，未改播放引擎、数据键、下载和正式 README。
- [Actions 53057328860](https://github.com/lishangyin2008/shangyin_music/actions/runs/53057328860) 三项通过。构建 164293658892 含 1524 条基础断言、四档动效与 60/90/120/144 Hz 逻辑回归。独立预览 studio.flow.music.preview0171 / 0.17.0-dev1 / 38，flow-build 的 out/android/Flow.apk，SHA-256 `6f4ec0731b65597ff6eb26eb52422ec4a83ace6dfcfb0858b70293ae87cc4575`。
- 未签名 studio.flow.music 0.17.0 / 38，8,924,374 字节，SHA-256 `594b07bec29fabea1a09a3ab6859d20e32fb651f715517116ca7d076c5f4930c`。api28-check 的 Flow-0.17.0-unsigned.apk。API 35 工作树与独立 git archive、API 28 两次构建相同。错版、预览、未签名和缺文件均被签发检查拒绝。
- API 28 / 35 的 MAIN + LAUNCHER、PackageManager 图标、同一渲染代码定时采样、减少动效冷启跳过、热重入、前台系统触觉请求、禁用 View 反馈、快速切页、迷你栏拖至 0.432 又反向到 0.040 后回原位、横竖屏、歌词多色虚化与缺图、玻璃穿透均通过。两台约 60 Hz 模拟器，冷启动调用到就绪约 1861 / 2446 ms，开场计时段含退出检查 9 次 493 ms / 2 次 1432 ms。API 35 负载下可跳过中间画面。图版定时采样不能代表每帧都展示。迷你播放器首个变化到展开实测约 400 / 978 ms。
- Android 15 首轮 164293658934 三轮开合含提前返回，25 次抽样最低亮区 5503/10152，未见整帧黑屏。92 个窗口帧中位 234 ms、P95 562 ms，不推断真机流畅度。151 项唱片架、导出、缓存、本地播放与一起听合成左右声道回归通过。Android 9 首轮 164293658572 一起听第二次切换对齐失败 181 ms。相同源码和 120 ms 上限复验 164296642115 通过，首次 15 ms、再次 27 ms、还原 0 ms。此处存在波动，真机需复核，未改音频逻辑。
- 已验历史 36→37 及其收藏、重启、第二首播放。未验新包 37→38。按下节原签名步骤在独立发布树完成升级、签发和回读后才可更新 main。待真机检查首次启动路径与眨眼、实际高刷、触觉开关和强度、一起听连续切换、低端设备与系统启动遮罩。

## 2027-01-01 · 0.17.0 / 38 候选构建与实测门槛

- cd5bbdd 的 [CI](https://github.com/lishangyin2008/shangyin_music/actions/runs/53056336133) 构建与 Android 9 通过，Android 15 通过玻璃、冷启动、旋转、热重入、减动效、快速切页和播放器三轮开合，末段一起听第二首对齐超时。上次首屏时间戳过早，9/15 含退出只记录 2/4 次绘制。本提交改为首页首次提交后按下一帧起算，保留触摸中止和并行绑定，增加迷你栏中途反拖验收。对齐门槛、音频及数据逻辑不动。
- 本地临时树两次写入 0.17.0 / 38 均通过，未触碰正式包。JDK 21、SDK 35、Build Tools 35.0.0，运行 `bash tools/rebuild-0160.sh --rc-0170`，核对工作树及独立 git archive 的 out/Flow-0.17.0-unsigned.apk。独立预览仅用于功能验证。CI 中 37→38 缺正式签名时明确跳过。
- 仅授权发布方对校验后的未签名文件用原证书签发。一次性全新 API 28 模拟器运行 `bash tools/smoke-api28.sh --upgrade-0170 /path/to/signed.apk`，检查原签名、独立重建的全部非签名载荷、同包名、版本、安装字节、身份、收藏重启和第二首播放。通过后在独立发布树执行 `python3 tools/prepare-0147.py --rc-0170 --stage-release`，将同一已验签发件放到 out/android/Flow.apk，再运行 `python3 tools/readme_apk.py --update`。按 AGENTS.md 检查发布提交与正式 CI，确认无并行变更才快进 main。

## 2027-01-01 · 0.17 双系统入口验收

- dbfd999 动效提交已回读。DockProbe 在一次性 Android 9/15 模拟器的独立预览上新增 MAIN + LAUNCHER 冷启动、桌面图标自适应资源、快速切页、关闭 View 触觉、横竖屏、返回、热重入和减少动效重启。测试只在模拟器内暂开动画，退出还原。
- launch.txt 记录实际首绘到退出及绘制次数，icon.png 来自 PackageManager，t*.png 是同一绘制方法的固定时刻抽样，不代表设备帧率。脚本语法和暂存检查通过，真实运行看对应 Actions。

## 2027-01-01 · 0.17 动效与触觉 · 开发分支

- FlowView 使用显示器首帧周期及 Choreographer 时间戳，长帧限 64ms，短暂停顿有界追帧。Android 12+ 只请求同模式支持的无缝高刷，系统决定实际刷新率，触摸结束后约 750ms 或暂停释放。旧系统遵循当前显示节拍。
- 首页、唱片架、我的共用有界入场偏移，绘制与点击同移，复用底栏采样和导航形变。歌词跟随降低过冲，手动预览不做行间波动。播放器沿现有连续反向路径和落位回弹，不改 0.16 的空间虚化。
- 触觉收口到前台交互，走 View 系统接口，不强制振动，遵守开关、减少动效和间隔。bash tools/render.sh --test-only 全过，含 60/90/120/144 Hz、连续反向、42ms 卡帧、减动效与点击回归。这些为仿真时钟。
- 前一步 55aadf6 构建及 API28 玻璃、歌词、缓存通过，API28 一起听第二首对齐超时（260ms），保留门槛在候选上重跑。待实测启动、旋转、完整 CI 与原签名升级。

## 2027-01-01 · 0.17.0-dev1 · 图标与冷启动

- 从正式 9ed75fe 独立开 feat/android-017-motion。按小李最新要求只做动效、系统触觉、启动和图标。智能库暂缓，本分支无相关改动。
- 从授权原图提取白色轮廓，1254 像素原尺寸二值交并比 99.54%，前景通过 66 dp 圆形安全区，覆盖传统、圆形、自适应和单色图标。只提交矢量轮廓。非阻塞启动层使用相同轮廓，首次桌面启动描线、双眼出现、眨一次、淡入首页，设计周期 460 ms。触摸、后台、恢复、系统停用动画或应用减少动效时跳过。
- 隔离包 studio.flow.music.preview0171，0.17.0-dev1 / 38。资源 XML、脚本及正式包核对通过。待双端实际装机探针。历史 0.16.0 正式包用原摘要和证书校验，显式升级候选仍须与实际源码载荷一致。

## 2027-01-01 · 0.16.0 / 37 已正式发布

- 原证书签发提交 [55a75db](https://github.com/lishangyin2008/shangyin_music/commit/55a75db67314b961c16b48ee83656d990ac157fb) 已非强制快进 main，原包名 studio.flow.music。正式 APK [Flow-0.16.0.apk](https://github.com/lishangyin2008/shangyin_music/raw/refs/heads/main/downloads/Flow-0.16.0.apk)，8,955,208 字节，SHA-256 d5ae9e7335dc0b614e3a8b98d92060f7172e6f4ae4a2c3db254e063316858623。远端 main、README、版本及 APK Git blob 已回读。
- [正式签发 CI 53009597970](https://github.com/lishangyin2008/shangyin_music/actions/runs/53009597970) 三项全部通过。[Android 9 升级日志](https://github.com/lishangyin2008/shangyin_music/actions/runs/53009597970/job/164135788236) 明确 36→37 同身份覆盖升级、安装字节、收藏重启保留及第二首播放均通过。原证书、签后非签名载荷与可复现未签名包一致。
- 本版含 0.15 两轮分段缓存及预读取消修复、0.16 封面空间色块重度柔焦、透明玻璃与展开 340→289 ms 参数、收起回弹峰值约增加 15%。屏幕真实帧率、首声、实体耳机、真实锁屏及网络仍待真机验证；不把模拟器参数变化当作真机提速。按用户授权到此发布并暂停，不开启后续版本。

## 2027-01-01 · 0.16.0 / 37 · 原正式证书已签发候选，等待完整 CI

- 签发输入 SHA-256 `6fadc257de22c74634e0ea946dd481bcd81658eead0f12176b677ffbb5e89f9a` 与已通过三项 CI 的未签名候选精确匹配；已验原证书 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`、签后所有非签名载荷、包名 `studio.flow.music`、版本 0.16.0 / 37、APK 对齐和完整性。正式候选 `downloads/Flow-0.16.0.apk` 大小 8,955,208 字节，SHA-256 `d5ae9e7335dc0b614e3a8b98d92060f7172e6f4ae4a2c3db254e063316858623`，README 与三处正式版本字段一致。临时签名材料已清除。
- 正式 main 仍为 0.14.7/36，待 GitHub Actions 真正验证 36→37 同签名覆盖、安装字节和身份、重启收藏及第二首播放，以及 build/glass 成功才非强制快进 main。真机高刷、弱网首声、物理耳机及真实锁屏仍未验；340→289ms 是动画时长参数，不是已证明的手机速度提升。

## 2027-01-01 · 0.16.0 / 37 · 已验证未签名候选，等待原证书验收

- 源码 `c9b9df112289f2d8e9b67976307ed06da61249a2`，[CI 53007643546](https://github.com/lishangyin2008/shangyin_music/actions/runs/53007643546) 三项通过。包名 `studio.flow.music`，签发输入 [api28-check](https://github.com/lishangyin2008/shangyin_music/actions/runs/53007643546/artifacts/18346938914) 中的 `Flow-0.16.0-unsigned.apk`，8,941,445 字节，SHA-256 `6fadc257de22c74634e0ea946dd481bcd81658eead0f12176b677ffbb5e89f9a`。Android 9 构建、Android 15 构建及独立 git archive 重建三份一致。下载的 ZIP 与 APK 已回验，DEX、Manifest、资源表、内置素材均核对。flow-build 属独立临时签名预览，不能用于正式签发。
- 1524 项断言，分段缓存 634 项、固定随机、一起听、搜索与 151 歌单回归通过。两端实际点迷你栏 → 封面 → 合成歌词，包括四色拼贴、灰度及无图。背景换图时迷你栏 / 导航的像素差，Android 9 从 18 / 8 到 32 / 19，Android 15 从 44 / 30 到 57 / 49。稳定重绘每组 36 帧，渐变缓存槽均无替换。
- 按相同默认预设模拟 60 Hz 展开从 21 帧到 18 帧、120 Hz 从 41 到 35 帧。收起下移峰值约 1.37 → 1.58 dp 后归零。实际软件模拟器各 12 次绘制，首次变化至全开约 861 / 1745 ms。Android 15 三轮含提前返回，25 个亮度样本均未全黑。尚无手机端实测，不作实机提速或无掉帧承诺。
- 拒绝旧正式包、预览包、未签名包与缺包的四个安装前检查通过。历史正式升级仅验证至 0.14.7 / 36，**尚未验证 36 → 37**。不改 main 或正式下载。下方操作只交给已授权签发方，在干净工作区和空白一次性模拟器上执行。

### 签发方复现与验收

使用 JDK 21、Android SDK 35、Build Tools 35.0.0。可在候选提交的独立工作区直接运行以下步骤。签名环境沿用已有受保护变量，别在日志输出变量内容。若由独立签名服务处理，只交付摘要核对通过的原始未签名包，并将返回文件放到 out/Flow-0.16.0-signed.apk，跳过本地签名行。

```bash
set -eu
bash tools/rebuild-0160.sh
echo '6fadc257de22c74634e0ea946dd481bcd81658eead0f12176b677ffbb5e89f9a  out/Flow-0.16.0-unsigned.apk' | sha256sum -c -
bt="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?}}/build-tools/35.0.0"
test -f "${FLOW_DEBUG_KEY:?}" && test "${FLOW_KEY_ALIAS:?}" != androiddebugkey || exit 1
"$bt/apksigner" sign --ks "$FLOW_DEBUG_KEY" --ks-key-alias "$FLOW_KEY_ALIAS" \
  --ks-pass env:FLOW_STORE_PASS --key-pass env:FLOW_KEY_PASS \
  --out out/Flow-0.16.0-signed.apk out/Flow-0.16.0-unsigned.apk
python3 tools/verify-0146.py --candidate downloads/Flow-0.14.6.apk \
  --successor downloads/Flow-0.14.7.apk --release-0160 out/Flow-0.16.0-signed.apk \
  --against out/Flow-0.16.0-unsigned.apk
bash tools/smoke-api28.sh --upgrade-0160 out/Flow-0.16.0-signed.apk
```

如使用独立签发环境，验收命令可在独立测试环境执行，无需签名密钥。只有确认 36 → 37 升级、安装字节、身份、收藏重启、第二首播放均通过，才准备正式分支的版本与下载区。仅在测试环境运行下列命令，不携带签名凭据。

```bash
set -eu
python3 tools/prepare-0147.py --rc-0160 --stage-release
mkdir -p out/android
cp out/Flow-0.16.0-signed.apk out/android/Flow.apk
FLOW_KEY_ALIAS=release python3 tools/readme_apk.py --update
git add app/build.gradle app/src/main/AndroidManifest.xml app/src/main/java/studio/flow/Studio.java README.md downloads/Flow-0.16.0.apk
python3 tools/readme_apk.py --staged
```

签发方再复核正式分支完整 CI、原证书、无并行发布、最新 main 与签发包摘要，最后非强制快进。

## 2027-01-01 · 0.16.0 / 37 · 正式候选与升级验收入口

- [6cdc126 三项通过](https://github.com/lishangyin2008/shangyin_music/actions/runs/53002566768)。实点迷你栏，从首次变化到全开，Android 9 / 15 各 12 次绘制，用时 899 / 3257 ms。动画步长上限 25 ms，低帧率下会拉长。289 ms 是默认参数，未证实真机加快 15%。Android 15 三次开合含提前返回，25 个采样窗口未全黑。原截图显示内置导览，本步改在隔离播放服务注入合成测试文字，并检查真实歌词、四色拼贴与无图。
- 运行 `bash tools/rebuild-0160.sh` 从工作区及 git archive 独立构建相同版本。Android 9 产物 api28-check 含正式未签名 APK，Android 15 比较 archive 并保留摘要。隔离版本字段已在本地重复验证，待候选 CI。
- 签发方仅对核验过的未签名产物使用原证书。空白 Android 9 模拟器执行 `bash tools/smoke-api28.sh --upgrade-0160 /绝对路径/已签名.apk`，安装前校验原证书、包名、版本和当前源码非签名载荷，写入 36 收藏，再核验安装字节、身份、37 重启收藏和第二首播放。无签名时只测历史正式版到 36，不能当作 37 升级通过。通过后再在独立正式工作区运行 `python3 tools/prepare-0147.py --rc-0160 --stage-release`，已验证正式包放到 out/android/Flow.apk 后执行 `FLOW_KEY_ALIAS=release python3 tools/readme_apk.py --update` 同步 README 和 downloads。本分支不动正式下载。

## 2027-01-01 · 0.16.0-dev2 · 玻璃和开合动效

- 71a6868 的隔离包成功构建安装，探针仅允许数字后缀，已修正为 studio.flow.music.preview0162 并复查原包名约束，未放宽防护。
- 保留两块真实后景及原裁切，移除镜片内叠加的投影与双重暗底。支持折射时限制亮部，降级时保留较强遮罩。展开默认时长 340 → 289 ms，关闭仍为 300 ms，落位幅度参数约 +15%，150 ms 尾段及减少动效保持。
- Java 全回归通过，四刷新率、四预设、反向中断、热区、末行可滚达及玻璃采样均通过。30 帧热区摘要仍为 19da7d35。新增窗口实际绘制计时，参数变化不等于真机提速。等待模拟器与 0.16.0/37 候选验收。

## 2027-01-01 · 0.16.0-dev2 · 全屏封面柔焦

- 从 7266e14 接续。全屏播放器和歌词共用封面完整色彩分布，后台 24×24 采样、三轮双向柔焦、放大与暗层。8 个弱引用来源缓存，常驻纹理像素合计约 18 KiB，队列最多 1 个待办，旧结果丢弃。切歌支持中断、无图回落 dev1、减少动效立即切换。独立包 studio.flow.music.preview016b，保留 dev1 安装。
- Java 全回归通过，新增空间分布、高频抑制、8 类对比度、60/90/120 Hz 过渡与缺图测试，30 帧点击区域摘要 19da7d35。两端新增迷你条 → 点击封面 → 合成测试文字与四图的窗口探针，等待 CI。后续还需通透玻璃、展开约缩短 15%、收起轻回弹与正式候选 36 → 37 验证。

## 2026-12-31 · 0.16.0-dev1 / 37 · 视觉首步验收

- 从 dev2 交接 1aa8ac2 接续。[基线](https://github.com/lishangyin2008/shangyin_music/actions/runs/52990785000)、[预览源码 a1a0370](https://github.com/lishangyin2008/shangyin_music/actions/runs/52991994043)、[复测 a680aa6](https://github.com/lishangyin2008/shangyin_music/actions/runs/52993378786) 最终均为三项通过。复测仅改探针与交接。Android 15 首次复测在视觉测试通过后，ProfileProbe.search 第 424 行遇到输入事件目标窗口不属于应用，原提交单独重跑失败任务通过，未放宽检查。
- Android 9、15 使用四张合成封面，走首页点迷你条展开、切换封面、返回。海景首页和播放页收敛为 #1C3D46 和光晕 #2B6574，灰图回到 #202A3A。对照图与原窗口在交付测试包，覆盖两端玻璃效果及降级。另回归 151 张合成歌单、离线中文搜索、播放模式提示、提前返回、一起听与缓存定位。横屏和减少动效由 Java 测试覆盖。
- 每组预热 6 帧后测 36 帧，首页、播放页渐变槽替换由 144、72 次降到收敛后每组 0 次，两端各两组且 Android 15 重跑一致。DRAW_DURATION 中位值（微秒，首页 / 播放页）Android 9 基线 475 / 323，复测 589 / 399、567 / 382，首页 p95 最差 6095。Android 15 基线 443 / 259，复测 474 / 263、466 / 289，重跑 437 / 264、424 / 258。缓存复用已证实，绘制耗时未一致下降。不同宿主、短样本、静止重绘无法证明真机掉帧减少。待同机验证低端 Android 9、高刷连续拖动、换曲、玻璃与横屏，以及本地真实导入后封面加载。
- 独立预览 `studio.flow.music.preview016` 使用 [flow-build](https://github.com/lishangyin2008/shangyin_music/actions/runs/52991994043/artifacts/18341415836) 中的 `out/android/Flow.apk`，8,947,016 字节，SHA-256 `6e1c44440f55d29bae533175e5917dd49edba52c3d46e675dfc03596b22616ee`。JDK 21 + Android SDK 35 + Build Tools 35.0.0 下运行 `bash tools/render.sh --test-only` 和 `bash tools/build.sh --preview-unsigned`，预览未签名 SHA-256 `a5a98f9897ae701ac486afa2a77f4468f23e784628b1c30a7b6789167599660a`，两轮构建及模拟器一致。CI 临时签名不同。历史正式包 35 → 36 回归通过，未验证 36 → 37 正式升级。未使用原证书，main、下载及播放引擎均未改。到此停在独立预览。

## 2026-12-31 · 0.16.0-dev1 · 收敛后复测

- [源码 a1a0370，CI 52991994043](https://github.com/lishangyin2008/shangyin_music/actions/runs/52991994043) 三项通过。预览 APK 8,947,016 字节，比 dev2 增加 4 KiB。Android 9 首页/播放器渐变槽替换 0/0 次，Android 15 为 3/0 次。但 Android 15 首页共绘制 44 次（预期 42），首张截图仍偏蓝，绘制 p95 达 11,979 微秒。帧步长受限，固定等待不能确保颜色已收敛。不能据此认定真机掉帧改善。
- 本步只改模拟器探针，截图前断言过渡已结束且环境色及光晕与注入封面的采样一致。首页、播放页各重复测两组，保留首次测量。Java 全回归及脚本语法已通过，等待两端复验。

## 2026-12-31 · 0.16.0-dev1 · 封面环境色与渐变复用

- [基线 e637ccb](https://github.com/lishangyin2008/shangyin_music/actions/runs/52990785000) 三项通过。Android 9 / 15 合成海景封面进入首页、点迷你栏展开再返回，稳定重绘各 36 帧，两端首页均替换渐变槽 144 次、播放页 72 次。
- 改为解码侧对封面中心裁剪区采样 9×9，按邻近色相加权，限制亮度，低彩度或缺图回深蓝黑。首页唱片滑动、迷你栏和导航玻璃、横竖屏播放背景衔接，复用动效设置，保留玻璃透明度、银白控件、布局与交互。渐变缓存限探四槽，容量不变。
- tools/render.sh --test-only 通过，合成偏色、360 色相亮度及对比度、60/90/120 Hz 模拟衔接、减少动效等已覆盖，30 帧点击区域摘要仍为 19da7d35。待双端候选 CI、窗口对照与真机帧时。

## 2026-12-31 · 0.16 视觉基线 · 封面与玻璃

- 独立分支 `feat/android-016-cover-light` 从已验收的 0.15.0-dev2 交接 1aa8ac2 建立，保留分段预读两步修复。本步不改应用源码。原版样本中青蓝山景上的小红日能使整个播放器偏红，首页、竖屏、横屏取色来源不同。
- 新增四张程序生成的合成封面。隔离包 `studio.flow.music.preview016`，开发预览 0.16.0-dev1 / 37。Android 9、15 DockProbe 通过缓存置入合成图，实点迷你条、切换封面并返回，记录窗口截图和静态重绘 6 帧预热后 36 帧 DRAW_DURATION 以及着色器缓存槽换入次数。只用于同脚本对照，不等于真机性能。保留原有触控及真实玻璃检查。
- 本地 `bash tools/render.sh --test-only` 基线通过，30 帧操作区域摘要 19da7d35。仅供后续前后对照，未签发，正式 main 不变。

## 2026-12-31 · 0.15.0-dev2 验收完成 · 独立预览

- 从 dev1 的 1dc9a5a 接续，分支 `feat/android-015-playback-cache`。应用改动仅 [AudioWindow 879b2ac](https://github.com/lishangyin2008/shangyin_music/commit/879b2ac5f5d9aea87694026034e7c27646d0ca08)，候选源码及探针 [61156a7](https://github.com/lishangyin2008/shangyin_music/commit/61156a7e4328a2dc4a1dbcecd082658c9648f8b6)。[最终 CI 三项成功](https://github.com/lishangyin2008/shangyin_music/actions/runs/52964785801)。本次交接只改文档。
- [下载 flow-build](https://github.com/lishangyin2008/shangyin_music/actions/runs/52964785801/artifacts/18330345849)（14 天），Flow.apk 为临时签名独立预览 `studio.flow.music.preview015`、0.15.0-dev2 / 37，SHA-256 `fbb9ebadc9c479be04ffef332ac4225ca06f21c66a52487e1bad87712a3f5a01`。不要卸载正式版。不同 CI 的预览证书可能不同，请使用空模拟器。按下节重建未签名预览，build、Android 9、Android 15 和 Android 9 二次复建均为 `813b74360fb20a70863240f0d317088f45bfb8202e28c7bf9dbb112320b1f409`。
- [Android 9](https://github.com/lishangyin2008/shangyin_music/actions/runs/52964785801/job/163986126360) 和 [Android 15](https://github.com/lishangyin2008/shangyin_music/actions/runs/52964785801/job/163986126186) 均经安装包的 SegmentSource.readAt 证实在预读正文仍受阻时命中另一已缓存分段，换账号、no-store、坏 CRC 均正确回退，无重试。复现用干净模拟器，令 GITHUB_REF_NAME 为本分支名，分别执行 `bash tools/smoke-api28.sh`、`bash tools/smoke-glass.sh`，查看 cached-seek.txt。
- 已测本地播放、快速切歌、固定随机往返及恢复、起播失败、一起听及熄屏控制。Android 15 首页播放暂停、搜索本地播放、歌单和导出通过。一起听再次开启偏差 15 / 23 ms，恢复 0 / 8 ms。前一轮 Android 15 同应用代码 290 ms 失败仍记为偶发风险，不作已修复结论。
- Android 9 正式历史 35 → 36 同签名升级、安装字节与身份、收藏重启和第二首播放通过。未签发或验证 36 → 新正式版。未测实体耳机、真实锁屏、移动网络首声或功耗。仅解决可验证的不同块磁盘命中排队，未命中仍可能等候网络。没有推断手机自动切歌原因，本阶段停止。

## 2026-12-31 · dev2 分段入口探针与预览构建复核

- 应用代码 [879b2ac](https://github.com/lishangyin2008/shangyin_music/commit/879b2ac5f5d9aea87694026034e7c27646d0ca08) 回读一致。[首轮 CI](https://github.com/lishangyin2008/shangyin_music/actions/runs/52963564448) 构建、Android 9 通过，历史 35 → 36 安装字节、重启收藏、第二首播放通过。Android 15 随机队列等用例通过后，[一起听本地合成音频再开](https://github.com/lishangyin2008/shangyin_music/actions/runs/52963564448/job/163982053286) 四次对齐后仍差 290 ms，保持立体声，任务失败。该用例不经分段源。未改混音或 120 ms 上限，继续用同一应用代码复测。
- 局部分段回归加跑 10 轮，每轮 634 项通过。新增 CachedSeekProbe，仅限隔离模拟器的独立测试进程，在内存中提供合成 Range 响应，实际走 SegmentSource.readAt、预读线程和磁盘。换账号、中途禁止存储、CRC 损坏均须回到串行读取，校验字节、开段次数、重试和计数。JVM 用 Android 接口替身执行同一探针，dev1 命中用例超时，dev2 连续三次通过。模拟器日志待回读。
- JDK 21、SDK 35、Build Tools 35.0.0，通过 `bash tools/build.sh --preview-unsigned` 单独生成 out/android/preview-unsigned.apk，固定打包时间。普通 `bash tools/build.sh` 输出同一预览的签名前哈希和可安装的临时签名 Flow.apk。Android 9 另做一次无签名重建对照。仅为独立预览，不改正式签名或版本。

## 2026-12-31 · 0.15.0-dev2 · 已验证的磁盘命中不再等待预读正文

- 从 `feat/android-015-playback-cache` 的 1dc9a5a 接续。dev1 读窗在预读正文时持有 io 锁，前台跳到磁盘已存的另一分段仍需排队。合成分段延迟 150 ms，dev1 提前完成 0/30，P50 151.092 ms、P95 153.098 ms。修改后 30/30，P50 0.289 ms、P95 1.253 ms。仅为本机 JVM 前台取块耗时，不是首声或手机网络实测。
- 只在授权且允许落盘的预读正文读取期间，前台可复用同一读窗的 SegmentCache 命中。仍按账号、曲目、资源、强 ETag、长度隔离，检查代次、有效期和 CRC。命中后复核取消、窗口和读取状态，同块只入内存与计数一次。未命中、同块、策略改变或读取已结束走原串行路径。没有增加连接或重试，也不从前台关闭后台正在使用的流。
- 新增 SegmentCacheTest.diskDuringPrefetch。旧版闩锁测试超时，修改后四个读者在解除停顿前取到正确字节，后续缺块恢复正常。JDK 21 `bash tools/render.sh --test-only` 全通过，主断言 1,471、分段 634、另有 4 项指标解析测试。dev1 延迟开段的取消和跳转仍为 0 字节。仅隔离预览改为 0.15.0-dev2 / 37。Android CI 和分段入口复核待回读，正式 main 与下载不变。

## 2026-12-31 · 0.15.0-dev1 分段预读验收 · 独立预览

- 分支 `feat/android-015-playback-cache`，[源码 440f6a3](https://github.com/lishangyin2008/shangyin_music/commit/440f6a36b8132ab22197ecd6cc45d2d4d4081495)，[CI 52955480175](https://github.com/lishangyin2008/shangyin_music/actions/runs/52955480175) 的 build、upgrade、glass 首轮均成功。Actions 的 [flow-build](https://github.com/lishangyin2008/shangyin_music/actions/runs/52955480175/artifacts/18324454648) 保留期 14 天，Flow.apk 为隔离包 `studio.flow.music.preview015`，0.15.0-dev1 / 37，SHA-256 `e02ad13b5442ccf81908121dabf03eb49596e842ebd6009b0b95b7cf2880f67c`。哈希仅标识本次临时签名产物。
- 本地和 CI 均通过下节的延迟开段测试。另以本地临时 JVM 测具替代 Android MediaDataSource 抽象基类和 HTTP 传输，调用实际 SegmentSource.readAt 与后台调度，内存中返回分段。旧版跳转、取消各 20 次分别多读 1,310,720 字节，延迟 2.7 秒超时一次多读 65,536 字节，修改后三组均为 0，均无重试。仓库长期回归用 SegmentCacheTest.delayedOpen 的确定性闩锁用例。
- 两个干净模拟器均安装新预览。本地播放、固定随机及重启、一起听通过。Android 15 实点首页下一首和播放暂停、中文离线检索与本地点歌、关于页版本及导出等通过。Android 9 另验证**历史正式包** 35 → 36，安装字节、身份、重启收藏及第二首播放通过。用本分支名设置 GITHUB_REF_NAME，分别在 API 28 和 35 执行 `bash tools/smoke-api28.sh` 和 `bash tools/smoke-glass.sh`。
- 未测真实移动网络中的耗时、流量和耗电，未测实体耳机、真机锁屏或新版本覆盖升级。后续可用获授权的可控弱网素材复核。正式 main 仍为 a7f6d63，不改下载、数据、账号或签发环境。

## 2026-12-31 · 0.15 播放稳定性第一步 · 延迟开段后放弃过期预读

- 从正式 a7f6d63 建 `feat/android-015-playback-cache`。审查 Handoff 预加载、SegmentSource 调度、AudioWindow 读窗和 SegmentCache 后，只改读窗。原先发起新分段时检查了需求，连接返回后直接读正文。现仅在新连接返回后补查取消、原有时限及预读距离，再沿现有异常路径关流。缓存命中、正常两块预读、前台重试及播放引擎均沿用。
- 合成对照用闩锁卡住第二段打开，期间前台跳到内存中第 8 块或取消作用域。旧版两者都额外读 65,536 字节，修复后均为 0，关流一次，后续前台读逐字节一致。正常预读均 131,072 字节，三组重试均 0。只计应用读取的响应正文，不代表网络实际节流或首声耗时。未解决已阻塞在 read 内的等待，未推断真机自动切歌原因。
- JDK 21 下 `bash tools/render.sh --test-only` 全过，主断言 1,471，分段 623 项另复跑三次，指标解析 4 项通过。SDK 35、Build Tools 35.0.0，`bash tools/build.sh && bash tools/check-apk.sh` 构建独立预览 `studio.flow.music.preview015`、0.15.0-dev1 / 37，仅供测试。模拟器结果待回读。历史升级以已发布 36 整包哈希、原签名和安装字节验收，显式候选仍须比对当次源码重建内容。未签发新版。

## 2026-12-31 · 0.14.7 / 36 已正式发布

- 原证书签发的 [a7f6d63](https://github.com/lishangyin2008/shangyin_music/commit/a7f6d63df26dbd0add5421a39d94e6c60c13b221) 已快进至 main。包名 studio.flow.music，固定随机队列已交付。README 与 downloads/Flow-0.14.7.apk 回读一致，8,947,016 字节，SHA-256 为 `48dd7496aad3466d755a092424310fbe6457128e189747e9eaccae47fc756ff1`。
- [正式 CI 三项通过](https://github.com/lishangyin2008/shangyin_music/actions/runs/52953157646)。[Android 9 升级](https://github.com/lishangyin2008/shangyin_music/actions/runs/52953157646/job/163947516283) 已实装 35 → 36，核对安装文件及应用身份、重启后收藏保留、第二首手动播放。以下旧候选记录保留为过程证据。真机自动切歌原因仍未确认。

## 2026-12-31 · 0.14.7 / 36 原证书签发候选

- 基于已通过三项 CI 的候选 ef97cab，原证书签发、包名和版本、对齐、APK 所有非签名条目与已经验收的未签名构建完全一致；SHA-256 48dd7496aad3466d755a092424310fbe6457128e189747e9eaccae47fc756ff1，8,947,016 字节。旧 0.14.6 的摘要也已核实。
- README 与 APK 同步，本提交待三项 CI 验证，尤其实际 35→36 覆盖升级、数据保留和第二首播放；通过才合入 main，不提前宣称已正式发布。

## 2026-12-31 · 0.14.7 / 36 固定随机队列验收 · 停在候选

- 分支 `feat/android-0147-fixed-shuffle`，候选源码 [b610089f89cf102d0a5ab8ab1c122c4c07c1bd8e](https://github.com/lishangyin2008/shangyin_music/commit/b610089f89cf102d0a5ab8ab1c122c4c07c1bd8e)。[三项 CI](https://github.com/lishangyin2008/shangyin_music/actions/runs/52927436248) 最终均成功。本条只更新交接。未改 main、正式下载、账号授权和 PC。
- [Android 9](https://github.com/lishangyin2008/shangyin_music/actions/runs/52927436248/job/163864767599) 以 0→1→3→2 为一轮，耳机媒体按键从 2 退到 3、1、0，再进到 1、3、2、0。[Android 15](https://github.com/lishangyin2008/shangyin_music/actions/runs/52927436248/job/163861831602) 同一用例得到另一固定轮 0→3→1→2。两端均从重启恢复后实点播放器队列、手选、上一首和下一首，通过临近尾端后自然播完、循环、缺失文件解码失败保持游标与排列、修复后重试同一首、队列删加和熄屏控制。媒体按键由 MediaController 派发，熄屏时 keyguard=false。未测试真机锁屏面板、实体耳机或真实账号。原歌单与编辑列表保持源顺序。
- Android 9 [首次运行](https://github.com/lishangyin2008/shangyin_music/actions/runs/52927436248/job/163861831240) 随机专项已通过，之后既有「一起听」恢复再开偏差 190 ms，按 120 ms 上限拒绝。同提交仅重跑失败任务，再开偏差 1 ms，保留偶发现象，未改混音实现或阈值。Android 15 歌单、检索、导出、个人主页、合并和一起听通过。0.14.6 原包经修正后的手动点歌检查通过，不据此判断手机自动切歌根因。
- JDK 21、SDK 35、Build Tools 35.0.0。运行 `bash tools/render.sh --test-only` 和 `python3 tools/prepare-0147.py --unsigned`。本地、独立 git archive 后临时升版构建和 CI 的 `studio.flow.music` 未签名 APK SHA-256 均为 `2905b5c974e16fdac235c1d51956e451f037f0d3ee7baf06c9a0098b1bbb7b72`。交互实测为隔离包 preview0147，关于页 0.14.7-rc1 / 36。
- **没有签发或发布。** 正式链测到 0.14.6 / 35，35 → 36 明确跳过。签发方后续在独立干净工作树用 `python3 tools/prepare-0147.py --stage-release` 和 `bash tools/build.sh --unsigned`，按原证书安全流程签发。用干净 API 28 模拟器运行 `bash tools/smoke-api28.sh --upgrade-0147 /绝对路径/Flow-0.14.7.apk`。验证固定旧包、同证书、非签名内容、版本、安装文件、UID、首次安装时间、重启收藏及第二首播放。另复核旧历史迁移、偏好及歌单保留后再决定发布。

## 2026-12-31 · 固定随机队列 ④ 同一来源手选与双系统播放测试

- [1d8167f CI](https://github.com/lishangyin2008/shangyin_music/actions/runs/52926494859) 三项通过。Android 9 确认随机重启和回退前进、正式包专辑第二首手选。0.14.7 尚未原签名，升级 35 → 36 明确 SKIP。
- 同一分批歌单内手选时避免先缩小到单曲再重建，保留平台、歌单身份及队列版本检查。账号变更沿用既有清理逻辑。文件可用性变动时同步当前有效成员。恢复时按曲库规模校验已存排列，允许已移除成员。
- 两版隔离模拟器增加播放队列点按、媒体按键、自然结束、缺失合成文件、重试、增删和熄屏传输探针。全套 Java、播放基准解析 4 例、独立测试包与两个探针构建通过。未签名候选本机摘要 2905b5c9，待新 CI 复核。

## 2026-12-31 · 固定随机队列 ③ 0.14.7 / 36 候选

- 随机模式按唯一可播放 UID 洗牌一次，首尾双向循环。进入模式以当前曲为起点，资料库「随机播放」或退出后重进会重洗。原歌单及队列编辑顺序不改。手选成功仅定位，不截断后续。成员替换后保留交集相对顺序，新增者洗牌后追加，无交集重建。单曲回自身，空队列不切歌。顺序和单曲循环沿用旧逻辑。
- 连按沿待播位置推进，解码器启动才提交游标，失败取消待播移动。「跳过无法播放」启用时按固定顺序找下一可用项。持久化沿用 shuffle 与 shuffleCursor，排列按修订号单独写入同一事务。旧历史去重后补齐，未成功切歌即中断时恢复已提交项。
- 20 轮 A→D→B→E→C 及反向、手选、快速连按、失败、重排、空项、旧历史和 15000 首无重复及换槽恢复通过。完整 Java、1471 主断言、Android 独立包和探针验包通过。正式 0.14.6 字节固定。构建候选用 python3 tools/prepare-0147.py --unsigned。升级入口改为 bash tools/smoke-api28.sh --upgrade-0147 /绝对路径/Flow-0.14.7.apk，须原证书及与源码一致的完整内容。拒绝旧包、预览、未签名与缺失包通过。
- [32d88df 正式基线三项通过](https://github.com/lishangyin2008/shangyin_music/actions/runs/52925814582)。Android 9 复跑旧版覆盖和手动播放第二首成功。

## 2026-12-31 · 固定随机队列 ② 分离旧版 Android 9 验收

- 原应用源码未改。412 × 892 mdpi 实际布局下原坐标 (202,737) 命中 audioSkip。修正到 (202,801) 命中 saveAlbum，并断言封套和 albumSong:1。保留签名、内容、升级、冷启动及媒体会话验收。主基线 1471 项和合成热区测试通过，待原包模拟器复验。手动点歌测试误点不能用来解释手机自动跳曲。

## 2026-12-31 · 固定随机队列 ① 正式基线

- 从 main 的 7cc5e10 新建 feat/android-0147-fixed-shuffle。0.14.6 / 35 原包 SHA-256 为 a92b65ff47417d2d621c393724aa8909a9578e190fe09372629b7f07bdcf88cd。README 当前版本码与 ROADMAP 一起听状态已更正，保留 0.14.5 历史条目的 34。
- 旧 ShuffleHistory 在轨迹末端重抽。下一步按稳定 UID 固定整轮排列，并独立复核 Android 9 手动点第二首的旧检查。

## 2026-12-30 · 0.14.6 正式发布与暂停

- 16:55（北京时间）按用户明确要求将原签名候选 `3510647` 非强制快进 main，README 和正式 APK 已回读。实际 0.14.5/34 → 0.14.6/35 同签名覆盖安装成功，安装包字节、收藏保留及重启验证通过。签发候选 [CI 52714447155](https://github.com/lishangyin2008/shangyin_music/actions/runs/52714447155) 首次 build/glass 成功；Android 9 最后第二首播放检查未通过，用户知悉后明确要求不继续等待复验直接发布，故不声称所有签发验收通过。保留该测试记录与实际限制。
- 一起听仅支持普通授权本地音频，真实有线/蓝牙耳机、高刷与在线设备仍待核实。此次架构重构、播放页银灰亮白及撤销模式弹窗已交付；用户明确要求暂停，不继续 0.15 或自动开发。

## 2026-12-30 · 0.14.6 原证书签发候选（待 CI 验收）

- 基于 523c30f 签发与已通过双系统候选测试相同的未签名 APK（SHA-256 d19ea08deb84dfb574693a57f756c51eb85a6b5ab909d71cf5eded455921a01f）。原证书验签、包名 studio.flow.music、0.14.6 / 35、对齐、签名包与未签名包全部非签名内容一致已核验。候选 SHA-256 a92b65ff47417d2d621c393724aa8909a9578e190fe09372629b7f07bdcf88cd，8,942,920 bytes。
- 同步版本字段、README 与 downloads/Flow-0.14.6.apk。待此提交三项 CI（包括实际 0.14.5 / 34 → 0.14.6 / 35 原签名覆盖安装、安装文件回读及收藏保留）通过后方可合并 main。当前 main 仍为 0.14.5。一起听仅支持普通授权本地音频；真实耳机听感、高刷及实际在线设备待用户真机核验，不声称已测。

## 2026-12-30 · 0.14.6 / 35 验收清单 · 待原证书签发

候选源码为 [6fc02deadb53ce05523a14980185ccd948258825](https://github.com/lishangyin2008/shangyin_music/commit/6fc02deadb53ce05523a14980185ccd948258825)，分支 `feat/android-0146-rc`。[三项 CI 均成功](https://github.com/lishangyin2008/shangyin_music/actions/runs/52712849138)。本条只写交接，Markdown 不触发构建。正式 main 仍为 f6e19b2，README、下载、账号授权、偏好文件和 PC 未动。停止于维护版候选。

| 范围 | 已有证据 | 仍需核实 |
| --- | --- | --- |
| P0 可复现性与脱敏 | [构建](https://github.com/lishangyin2008/shangyin_music/actions/runs/52712849138/job/163139106731) 和本地 Java 通过 1471 项主断言、10 万次诊断并发、50 帧热区基线 19da7d35 与 7a2086ef。关于页打开关闭、复制回调均保持播放。完成位置、时长、循环、seek、未知时长、错误与恢复失败合成回归通过。 | 提前结束尚无真机根因，未按观察阈值改变重试、播放和历史。没有回读剪贴板。 |
| P1 边界 | 复用 SearchPage、SearchController、HomeDeckPage、PlaylistSheet 和已有场景。ExternalPlaylistSync 管刷新分页和账号失效，PlaylistMixController 管快照和确认，MainRouter 解码动作并强类型路由播放与合并，NowPlayingPage 共用双方向控件。Main 从 1644 行到 1407 行，Studio 从 1551 到 1364 行。 | 保留其余旧动作分派和页面调度。未为行数指标迁移所有字符串或改写引擎。双平台失败、账号变化与 100 轮请求竞态用合成响应，未登录或写回真实平台。 |
| 界面与资料库 | [Android 15](https://github.com/lishangyin2008/shangyin_music/actions/runs/52712849138/job/163139106202) 通过三次模式切换保留重要提示、播放页往返、个人主页双平台入口、关于版本、末行系统选择器和返回。151 个歌单、离线中文输入与分类、合并去重及源保留、今天听点啥、导出选择/取消/重试/撤权通过。Java 覆盖 15000 首、三种强调色、横竖屏柔白进度像素、48 单位模式和一起听热区及菜单末行。 | TalkBack、大字、亮度、减少动效实机体验和帧率待验。模拟器窗口帧中位 265 ms，P95 416 ms，不能推断真机流畅度。 |
| 播放与一起听 | [Android 9](https://github.com/lishangyin2008/shangyin_music/actions/runs/52712849138/job/163139107075) 通过自然接续、交叠、连切 20 次、随机历史和重启。两版点开播放器更多 → 一起听，检查 MediaPlayer 的接管、暂停、恢复、换曲、前后台、拔线接收器和熄屏媒体会话。首次开启 / 暂停关闭 / 恢复再开的两路位置差分别为 86 / 0 / 16 ms 和 1 / 0 / 49 ms，均在 120 ms 内。 | 两端均为 `keyguard=false`，未点按真实锁屏 UI。拔线测试为接收器注入，待有线、蓝牙耳机与路由切换实测。 |
| 音频证据 | 合成 431/967 Hz 加单侧脉冲，MP3 解码混音后检查双通道相等且两频保留。44.1 kHz WAV 逐帧比较原始、混音描述符和关闭后的原始源，每次 1323000 帧。另测 PCM16 满幅、单声道和输入不变。 | 验证至送入播放器的 PCM 与原始源，模拟器使用 -noaudio，未采集扬声器或耳机端波形。请实测音量过渡、爆音、声像恢复和连续性。仅限授权本地普通音频及内置试听，文件过大、直通、平台缓存、在线或受保护来源不做混音。 |

### 构建与发布门槛

1. JDK 21、Android SDK 35 和 Build Tools 35.0.0。运行 `bash tools/render.sh --test-only`、`python3 -B tools/playback-bench-test.py`（4 个合成解析用例）及 `python3 tools/prepare-0146.py --unsigned`。本机、从 Git 提交单独导出的版本准备构建、API 28 CI 的完整未签名包 SHA-256 均为 `d19ea08deb84dfb574693a57f756c51eb85a6b5ab909d71cf5eded455921a01f`，DEX 为 `ea99aafc12583cd51da54dd69cc82a75001391e8b4e7cc76b1a5083a9c4d0912`。包名 studio.flow.music，0.14.6 / 35，入口 studio.flow.Main。模拟器交互包为独立 preview0146，版本 0.14.6-rc1。
2. **尚未正式签发。** API 28 正式链实际只到 0.14.5 / 34，安装回读一致，收藏像素 160 → 0 → 重启后 160。34 → 35 明确 SKIP。拒绝旧包、预览、未签名和缺失文件均通过。
3. 后续由原证书持有方在独立、干净、安全的签发工作树运行 `python3 tools/prepare-0146.py --stage-release`、`bash tools/build.sh --unsigned`，按既有流程原证书签发。用干净 API 28 模拟器运行 `bash tools/smoke-api28.sh --upgrade-0146 /绝对路径/Flow-0.14.6.apk`。核对签名、所有非签名条目、包名、版本递增、安装文件、UID 和首次安装时间、收藏、冷启动和第二首播放。另用合成歌单、偏好、播放历史和账号隔离复核保留。未通过前保持下载与 main 不变，签发后仍须确认无并行发布者。

## 2026-12-30 · 0.14.6 一起听 · 恢复播放

- [529eb00 构建和 API 35 成功](https://github.com/lishangyin2008/shangyin_music/actions/runs/52711727744)，Android 15 首次开启、暂停关闭、恢复后再开的位置差分别为 50、0、73 ms，异频和脉冲、按键、熄屏媒体控制通过。Android 9 首次开启 6 ms、关闭 0 ms，但立即重开时 177 ms 被拒绝。两端的耳机测试均调用应用接收器，未模拟物理插拔。
- 处理恢复播放后立即开启的边界，播放未满 1 秒时保留原声等待时钟稳定，短于 2 秒的素材不等待。保留重试和阈值，增加单次切换的有符号时差序列。Java 全套、探针、独立包、无效升级输入及未签名包通过（摘要 d19ea08d），待双端回读。

## 2026-12-30 · 0.14.6 一起听 · 偏差补偿

- [c612efb 双系统](https://github.com/lishangyin2008/shangyin_music/actions/runs/52710610039) 观察到首次切换相差 51 / 96 ms，暂停、切歌和恢复后再次启用时相差 143 / 145 ms。两版均正确拒绝超出上限的切换，但未完成用户操作。
- 新的校正限定在本次切换，先让静音的备用时钟稳定，再把测得的有符号偏差计入下一次定位，最多 3 次定位且仍须相差不超过 120 ms。没有放宽阈值。合成延迟 51/143/260 ms、反向领先、暂停、首尾夹取和重置回归通过。全量 Java、Android 独立包、测试探针、验包与升级拒绝测试通过。未签名包摘要 ec80ebef。

## 2026-12-30 · 0.14.6 一起听 · 静音预对齐

- [7ddf586 回归](https://github.com/lishangyin2008/shangyin_music/actions/runs/52709165084) 构建与 API 28 成功。Android 9 验证两种音频、实际点按、暂停恢复、切歌、断开接收器和熄屏传输，采样时 keyguard=false。API 35 样本检查成功，播放中首次切换未接管，等待超时。该次没有切换位置记录，不能断言具体根因。
- 消除备用解码器暂停等待主线程回调时的时间差。只在播放中、持有焦点时静音起跑，最多三次对齐，保留 120 ms 硬上限，失败仍用原声。探针记录阶段与位置差、等待锁屏稳定。全量 Java、预览与两类探针、四个拒绝用例、0.14.6/35 未签名包重新验证，包摘要 dd1933a5，待新双系统 CI。

## 2026-12-30 · 0.14.6 一起听 · 本地候选

- [df1208b 播放反馈](https://github.com/lishangyin2008/shangyin_music/actions/runs/52708258660) 三项通过。API 35 连续点按三种模式均保留原重要提示。
- 更多 → 一起听，默认关闭，随本次播放服务，不写偏好。仅普通本地文件及内置试听，沿用 MediaPlayer 和预载队列。不处理平台缓存、在线流、受保护内容或 USB 直通。个人平衡不改写，启用时左右增益一致。以 32 位求左右均值，再输出两份相同 PCM16。切换沿用原播放位置和音频会话，播放中对齐后做 100 ms 互补音量过渡，取消或失败保留原播放。
- 本地解码有准备时间，使用先解除文件名关联的私有临时描述符，每首上限 128 MiB、至少预留 32 MiB，单声道或双声道。对不支持的后续文件提示并回退原声。未改系统辅助设置、账号、网络获取、签名或 PC。
- 本机全套 Java 回归（含 144000 帧左右异频、脉冲、极值与输入完整性）、横竖屏更多菜单及末行、独立预览和探针验包通过。未签名 0.14.6/35 摘要 12ee0c2b，原证书覆盖尚未执行。已接入两版模拟器的合成音频、实际开关、媒体会话、熄屏、拔线广播接收器测试，结果待回读。模拟器无法确认物理耳机输出及听感。

## 2026-12-30 · 0.14.6 架构 ⑦ 播放页与播放反馈

- [d98e3e4 三项 CI](https://github.com/lishangyin2008/shangyin_music/actions/runs/52707303101) 通过。API 35 从多选到预览、确认，本地合并 2 首，未改 3 行源记录，未触发播放。个人主页、设置、关于和离线检索入口通过。
- NowPlayingPage 共用横竖屏进度与模式反馈。实际进度、歌词指示为 #F2F2F2，预估段为银灰虚线。保留背景取色和玻璃，底部银灰、选中白点，移除仅模式切换的提示。独立按钮探针检查重要提醒仍在。CompletionEvidence 只记录位置、时长、手动 seek、循环、失败等有限摘要。超过 15 秒且距尾大于 3 秒标注 GAP 是观察假设，未据此改变播放。
- 1471 项主断言、三种强调色横竖屏取样、播放结束分类、全量 Java 回归和共 50 帧基线通过（30+20，点击区域 19da7d35、7a2086ef 不变）。Android 独立包与入口探针编译通过。真实设备亮度及耳机待核。

## 2026-12-30 · 0.14.6 架构 ⑥ 合并与动作路由

- [17903ba 三项回归](https://github.com/lishangyin2008/shangyin_music/actions/runs/52706442560) 成功。PlaylistMixController 接管预览、确认、导出分派和保存快照，旧账号的异步交付和确认失效。MainRouter 按类型路由播放与合并动作，保留原字符串键及余下入口。
- 合成路由、同步竞态、1471 项主断言及 50 帧通过。独立预览及探针编译、验包通过。追加 API 35 本地合并实点验收，远端结果待回读。没有操作真实账号。

## 2026-12-30 · 0.14.6 架构 ⑤ 外部歌单请求

- [aeac0f8 三项 CI](https://github.com/lishangyin2008/shangyin_music/actions/runs/52705459109) 已通过。JDK 21.0.13.1 的本地与 API 28 任务 DEX 和完整未签名包 SHA-256 均一致（7fda7c9a、3fe25018）。升级路径的校验不变。
- ExternalPlaylistSync 管理歌单刷新及推荐、分页、取消和 UI 交付。原账号绑定及音源接口不动，队列、收藏和导出仍由原入口接收。换账号、切页、断开服务和销毁时旧回调失效。合成调度器覆盖双平台、重复刷新、旧代、换账号、分页快照、部分失败与重试、离线阻断。Java 全套及 50 帧通过，Android 编译和探针验包通过。未访问真实平台。

## 2026-12-30 · 0.14.6 准备 ④ 模拟器对齐 JDK 21

- [7c8a360 CI](https://github.com/lishangyin2008/shangyin_music/actions/runs/52673163441) 三项成功。API 28 回读原包哈希，已安装 0.14.5 / 34，收藏红心像素 160 → 0 → 重启后 160。34 → 35 明确跳过。该次模拟器 JDK 25 的 DEX 摘要 50a36724 与本机 JDK 21 的 7fda7c9a 不同。
- 两个模拟器入口选择 JDK 21 并检查实际版本，保持签名和全部内容校验。JDK 21 本地重建未签名 0.14.6 / 35 的 SHA-256 仍为 3fe250180d66262fa50a492c6178daa2fbbad10aebe77f5b3020f9151b9ac35d。独立包、探针、4 个无效输入、1471 项主断言和 50 帧基线通过。

## 2026-12-30 · 0.14.6 准备 ③ 真正的签名覆盖验收入口

- [e189c76 构建及模拟器](https://github.com/lishangyin2008/shangyin_music/actions/runs/52672084904) 三项通过。API 35 确认关于页显示 0.14.6-rc1，安装码 35，歌单定位和返回、离线分类搜索、本地播放、复制时播放连续通过。API 28 的历史升级仅到 0.14.5。CI 和本机未签名包原始摘要不同，增加工具链与组件摘要供核对。不要把任何未签名摘要当作签发摘要。
- 在仓库根目录、干净 API 28 模拟器，原证书签发后运行 `bash tools/smoke-api28.sh --upgrade-0146 /绝对路径/Flow-0.14.6.apk`。先验证上版固定 SHA-256、两包原签名、包名和准确版本，再重建未签名候选比对所有非签名条目的名称、内容与压缩方式。工具链产生不同的程序内容时停止，核对源码和编译环境后再验。
- 每次先沿历史链安装到确切的 0.14.5 / 34，回读已安装 APK 并比对原文件，实际切换收藏再恢复和冷启动。提供合格候选时才会继续 `adb install -r` 到 0.14.6 / 35，核对 UID、首次安装时间、包管理器版本、安装文件完整哈希、收藏与重启后状态、第二首播放。若检出版本已正式升为 0.14.6，则默认要求仓库中对应的签名 APK。当前不提供候选时显式 SKIP 新升级。
- 本地全量合成回归和校验器测试通过。用真实验收入口确认旧包、隔离测试包、未签名包和缺失包全部在访问设备前失败。未持有新原签名包，暂未执行 34 → 35。收藏外的合成歌单、偏好、历史及账号隔离仍需签发后单独验收。

## 2026-12-30 · 0.14.6 准备 ② 独立候选构建

- [c43f431 歌单弹层 CI](https://github.com/lishangyin2008/shangyin_music/actions/runs/52671235411) 三项通过，新增 20 帧与迁移前基线一致。
- 仓库交付规则让 Gradle、Manifest、README 与已签下载始终匹配。签发前保留检出时的正式字段 0.14.5 / 34。运行 `python3 tools/prepare-0146.py --unsigned` 在临时目录同时更新 Gradle、Manifest、关于页默认值，生成 `out/Flow-0.14.6-unsigned.apk`。包名 studio.flow.music，0.14.6 / 35，不读签名材料、不安装。后续签发环境在独立干净工作树用 `python3 tools/prepare-0146.py --stage-release` 写入完全相同的三个版本字段，待正式签发及升级验收后再同步 APK 和 README。
- 普通构建仅用于独立测试包 studio.flow.music.preview0146 / 0.14.6-rc1 / 35。探针核对实际版本与界面。缺少已配置的正式密钥库时不再为非调试别名自动建库。未签名包固定 DEX 的 ZIP 时间，本机连续两次构建一致，SHA-256 3fe250180d66262fa50a492c6178daa2fbbad10aebe77f5b3020f9151b9ac35d，仅用于这份未签名产物。已验 DEX、内置资源、对齐、签名缺失、临时工作树版本生成及更高版本拒绝。全量 Java 回归、独立包和三种探针编译通过。

## 2026-12-30 · 0.14.6 准备 ① 歌单弹层

- 从已验收的 cd5030f 建立独立分支 feat/android-0146-rc，保留原架构分支和 main。新增无状态 PlaylistSheet，仅接手本地歌单、添加选择器与外部歌单内容绘制。Studio 继续管理公共标题、动画、滚动与操作分发。未改账号、网络、数据键和播放。
- 迁移前后运行同一组 20 帧合成页面，含两种尺寸、151 份歌单、空态、长列表末行、载入与重试、多选、今日快照。热区 CRC32 7a2086ef、像素 940a43e2 均相同。原 30 帧基线不变。全量 Java 回归、SDK 35 和探针编译验包通过，模拟器脚本已纳入新分支。此步沿用旧测试版本，尚未生成 0.14.6 包。

## 2026-12-30 · Android 第一阶段架构检查点（未发布）

- 接续分支 `feat/android-0145-architecture`，基于正式 `main@f6e19b2`。按顺序为 [回归基线](https://github.com/lishangyin2008/shangyin_music/commit/0cd9f666ae97328cc2f62b8be50a694d0e0761a1)、[搜索控制器](https://github.com/lishangyin2008/shangyin_music/commit/1c3b7ffc2416baca5dac31061dab7934d6eb29f8)、[首页卡片绘制](https://github.com/lishangyin2008/shangyin_music/commit/55b9199c6be1a732461ab87b1640d2d878384846)、[脱敏计数](https://github.com/lishangyin2008/shangyin_music/commit/5d4f556fc02336dc6cf0de45ce918bd4644e5cfb)、[关于页入口](https://github.com/lishangyin2008/shangyin_music/commit/fda148cbaa41dbe0eeda644ca4d661aad7c271f1)、[探针回调修正](https://github.com/lishangyin2008/shangyin_music/commit/40449640b700c53715f0618937abb3bca7dafa9d)。最后一项只改测试和交接，后续本条为文档提交。
- [4044964 最终 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52669613572) 三项通过。JDK 21 仓库根目录 `bash tools/render.sh --test-only`、`python3 -B tools/playback-bench-test.py` 可复跑。1471 主断言以及 100 轮双源延迟、10 万次诊断并发、1.5 万首合成搜索、151 歌单、播放、导出等专项通过。30 帧原热区 19da7d35、当前像素 d48fb087 在本机和 CI 一致，像素跨字体无硬性阈值。
- [API 35](https://github.com/lishangyin2008/shangyin_music/actions/runs/52669613572/job/162997413682) 隔离测试包实测首页切卡与播放、唱片架、我的、个人主页、设置、备份与关于、末行触发文件选择并拦截取消。脱敏诊断开关及复制提示通过，同一首继续播放。只核对写入回调及页面状态，不回读系统剪贴板。右上角搜索实测中文输入、离线筛选、清空、历史、分类、详情返回和本地播放。播放页往返三轮，25 个采样中最低亮像素 5680/10152。模拟器窗口 89 帧中位 269 ms、P95 502 ms，不能推断真机帧率。
- [API 28](https://github.com/lishangyin2008/shangyin_music/actions/runs/52669613572/job/162997413813) 既有正式包升级链截至 0.14.5，确认收藏保留、第二首播放。开发源码另走隔离包。未登录真实平台，在线异常和取消只使用合成响应。原签名环境和 0.14.5 到新版本的覆盖升级尚未验证。main、旧分支、版本、配置、正式 APK、桌面端均保持原状。
- 建议本阶段保留开发检查点。若另行安排维护候选，可考虑 0.14.6 / 35，先重新核实最新版本与发布者。要求原包名和原证书，完整候选 CI、0.14.5 同签名覆盖安装，验证资料库、歌单、收藏、偏好、历史和账号隔离。真机复核输入法、弱网切换、后台恢复、音频连续性与高刷。未获提前结束原因的证据前不调整播放引擎。

## 2026-12-30 · 架构 ⑤ 补充 Android 对话框回调测试

- [fda148c 首次模拟器运行](https://github.com/lishangyin2008/shangyin_music/actions/runs/52668637081) 构建和 API 28 通过，API 35 在复制断言失败。探针在同一主线程回调内调用 performClick 后立即读取提示，早于 AlertDialog 的消息分发。改为退出该回调并等待确认，显式的剪贴板不可用及写入失败仍会失败，继续核对返回页面与播放状态。没有读取剪贴板，应用源码保持不变。
- 本地全量合成回归、Android 应用和探针编译验包通过。前五步按序重放补丁均与各自远端树一致，逆向补丁还原正式基线。远端源码在无旧编译缓存的独立目录重跑通过，需包含仓库 examples 下的两个演示 CSV 与 assets/covers.png。待新一轮 CI。

## 2026-12-30 · 架构 ⑤ 查看与复制脱敏计数

- [5d4f556 计数器 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52667862102) 三项通过，API 35 确认服务输出 FlowDiagnostics v1，构建确认双源并发回归和 30 帧基线，API 28 确认历史升级收藏保留与第二首播放。
- 我的 → 设置与账号 → 备份与关于 → 右上角「脱敏诊断」。新入口 84 × 48，点「复制摘要」才向系统剪贴板写入当前显示的快照。不读剪贴板，不上传，不增加持久化字段。关闭和复制均保留原页面。导航探针在隔离模拟器上恢复播放，再测试两个按钮及返回后的播放状态。
- SDK 35 和全量合成测试通过。对比上一步的 300、320、350、384、448、640 宽度合成画面，逐像素差异只在新入口内，横屏滚到底仍能点完整末行。原有点击区校验值 19da7d35 不变，新按钮独立断言。当前环境的 30 帧像素值因新增文字变为 d48fb087。300 宽下「在 GitHub 查看更新」仍沿用原有省略显示。待远端确认弹窗与播放并行回归，继续保持正式版不变。

## 2026-12-30 · 架构 ④ 进程内脱敏诊断

- [55b9199 首页绘制 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52667001130) 三项通过。API 35 导航结果已确认卡片切换、播放和暂停，并覆盖设置返回与搜索本地播放。
- Diagnostics 只留 6 个部位 × 7 类原因的次数和最近发生的相对秒数。不保存异常对象、文本、响应、歌曲、路径、URL 或账号，不写入磁盘或联网。仅在既有搜索、音源、封面、播放错误和下载队列失败或取消处计数。未替换引擎、恢复逻辑、缓存策略及账号绑定，正常搜索切换与缓存未命中不记故障。
- 合成回归、SDK 35 编译与验包、4 项播放性能解析测试通过。新增 10 万次并发计数、42 项容量、异常脱敏/嵌套/循环和实际 UnifiedSearch 线程池 100 轮 A/B 回归，只有 B 到达，计数恰为 B 的 100 次单源失败。30 帧与热区签名不变。新增服务 dump 分类行，模拟器将检查输出头。下一步接入用户主动查看与复制。

## 2026-12-30 · 架构 ③ 首页卡片绘制

- [1c3b7ff 搜索控制器 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52666176087) 构建、API 28 升级与 API 35 冒烟全部通过。
- 新增 HomeDeckPage，只迁移首页卡片、指示器和最近播放绘制。Studio 保留状态和调度，FlowView 仍负责手势。补齐渲染、动效与基准脚本的源码列表。导航探针加上切卡不误播、从卡片按钮开始播放和暂停。
- 合成回归全过，原 30 帧热区和同环境像素摘要均相同。SDK 35 构建、探针编译、benchmark.sh、动效源码编译和 4 个播放性能解析测试通过。待模拟器确认新增操作。下一步仅在明确的失败边界接入有界脱敏计数。

## 2026-12-30 · 架构 ② 搜索请求生命周期

- [0cd9f66 基线 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52665186944) 三项成功。API 35 确认导航到备份与关于、读到 0.14.5-preview1、末行触发文件选择后取消并逐级返回。API 28 预览与正式历史升级链通过。后者只到已发布 0.14.5。
- Main 保留原有输入、历史键、路由、账号与平台绑定。新增纯 Java SearchController 协调 350ms 防抖、输入法立即提交、任务及 HTTP 范围取消、旧代隔离、结果交付与销毁。账号切换仍取消，额外拦截网络代变化、服务断开和过期回调。歌手详情继续共用原线程池，控制器不关闭共享线程。SearchPage 和 UnifiedSearch 未动。
- `bash tools/render.sh --test-only` 通过。SearchControllerTest 用手动调度覆盖延迟 A/B、同词不同代、切音源与类型、单源异常、取消、清空、返回、离线重连、账号失效、本地搜索与销毁。另用临时合成响应在实际双线程 UnifiedSearch 上重复 100 轮延迟取消及部分失败，均只交付 B。无账号及外网取歌。SDK 35 编译和探针验包通过，30 帧与热区校验值保持一致。待远端回读与首页职责拆分。

## 2026-12-30 · 架构 ① 0.14.5 回归基线与语义导航

- 从正式 main@f6e19b2 新建 feat/android-0145-architecture。正式 APK 的版本、证书摘要、README 和文件哈希均与上条发布记录相符。旧开发分支不参与。开始前 Main 1644 行、Studio 1551 行。本步只改测试与脚本。
- 在仓库根目录用 JDK 21 运行 `bash tools/render.sh --test-only`，跳过写入预览图片。原始基线和新增测试均通过，含 1471 项断言和播放、导出、唱片架、搜索、转场专项。三种尺寸 30 帧的合成卡片、历史、搜索、导航和设置，热区 CRC32 为 19da7d35，开发机像素 CRC32 为 b3896c81。热区变更会失败，像素仅同 JVM 和字体环境对照。
- Android 9 与 15 冒烟脚本在新分支也编译独立测试包，避免只验证仓库内的正式 APK。API 35 按实际可点击目标走首页、唱片架、我的、个人主页、设置、备份与关于，核对运行版本和末行，测试拦截文件选择并返回取消。搜索探针改查可见结果和加载状态，消除对 Main 私有任务字段的依赖。SDK 35 独立编译、验包与探针构建通过，待远端模拟器。下一步仅提取搜索生命周期。

## 2026-12-30 · 0.14.5 原证书正式发布（已合并 main）

- 从 4c7b84e 接续，正式版本号统一为 `0.14.5` / `34`，包名 `studio.flow.music`，仅更新发布配置和版本标记。原证书 SHA-256 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1` 已本地验签，v3 签名有效；候选 APK `downloads/Flow-0.14.5.apk`，8,914,272 字节，SHA-256 `1c1d3305e2401cf461bf1af84f23955d9bce414759c2bf5361ae7cfd1e368b0c`。编译、APK 校验、README 下载区校验通过。
- 更新 API 28 升级探针显式经过 0.14.3，再安装 0.14.5，保留原身份、收藏与播放检查。[候选三项 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52633220479) 全部通过，API 28 升级日志确认收藏保留及第二首播放，构建验签与 1471 项断言通过。北京时间 07:10 快进 main 至 `30fe11eae70e68bb9ad92008fec369cd9c87bbff`，回读下载文件 Git blob `68619ce781a7c44ef2cf6336ff16ba0e9c2d85d5`、README 与版本配置一致。未提交任何密钥或口令。真机高刷仍需验证。

## 2026-12-30 · 搜索与播放页验收（独立预览，未发布）

- 分支 feat/android-p0-1229-history-export，基线 2d86c2b。依次完成 [搜索历史及去重](https://github.com/lishangyin2008/shangyin_music/commit/3a878a805a19940b9e8bed57781ef2154324ff63)、[分类与筛选](https://github.com/lishangyin2008/shangyin_music/commit/a25b9946a0d517fc4e835aed4c551d62349f2296)、[开合与迷你栏回弹](https://github.com/lishangyin2008/shangyin_music/commit/4a8bdf55f3e175257b7704e2ae3f4af560162853)。本提交仅更新交接。
- [搜索 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52629813807) 与 [转场 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52630750283) 各三项通过。[最终构建](https://github.com/lishangyin2008/shangyin_music/actions/runs/52630750283/job/162868217644) 通过 1471 项断言及搜索 15000 首、五档键盘视口、转场、随机、导出、定位和每日列表专项。另在本地用内存合成响应测 200 次事先取消、双源途中取消和单源异常，未连接真实平台。
- [Android 15](https://github.com/lishangyin2008/shangyin_music/actions/runs/52630750283/job/162868217122) 从唱片架右上角进入，使用输入连接提交中文，验证离线、连续换词、清空、历史、音源、歌手和专辑详情、已有歌单、返回及本地播放。AGSL 与四组手势、导出、个人页、151 个合成歌单和每日列表回归均通过。
- 同一模拟器三次开合含一次提前返回，25 次 PixelCopy 采样每次至少 5879/10152 个亮点，未见全黑采样。SwiftShader 环境含取样的 88 个窗口帧耗时中位数 350ms、P95 678ms，帧耗时高，不能据此判断真机流畅。模拟器曾在转场探针开始前两次报告无效 ColorBuffer，未见该阶段应用崩溃。需真机同机录屏、单独测不取样时的帧耗时、高刷反向手势、第三方输入法、首次大库检索和授权在线结果。未声称完全排除闪黑。
- [Android 9](https://github.com/lishangyin2008/shangyin_music/actions/runs/52630750283/job/162868217883) 预览播放、重启、随机、底栏及历史正式包升级至 0.14.3 收藏保留与第二首播放通过。两份本地独立预览分别为 0.14.4-preview1（SHA-256 0b529dbbe5ac8011475dd17a676b7485255cd93514a9621b797e7d88986f7e5b）、0.14.5-preview1（含搜索，SHA-256 f81263ff0e20d0e21b52207f7ee888faf96174cd6c3d03fa97789e1a6db757bb）。CI 临时签名的文件与本地预览字节不同。
- 未动 main、正式包、正式版本或 README。缺安全签发环境，未验证新正式包的原签名、原包名、递增版本码、从 0.14.3 覆盖升级保留数据及独占发布。未进入 0.15。

## 2026-12-30 · 0.14.5 播放页 ① 开合衔接与回弹（预览）

- 接续 [a25b994 搜索](https://github.com/lishangyin2008/shangyin_music/commit/a25b9946a0d517fc4e835aed4c551d62349f2296)。15000 首合成曲目在开发机首次建索引查询约 145ms，随后 500 次交替关键词结果全部正确，P50 0.63ms、P95 4.03ms。未在真机复现该耗时。
- 原曲线不越过零点，依赖负进度的回弹不会触发。保留有界展开进度与原手势，细调开合曲线，收起后独立驱动约 150ms 的小幅下压与回稳，减弱动效时关闭，重新拉起时中止。过渡中屏蔽错位按钮热区，全屏切换底图时保留不透明底色。唱片架与播放引擎不变。
- 本地 1471 项断言、搜索与 P0/P1 回归通过。补充 60/90/120/144Hz × 四预设、连续反向、贴底释放、减弱动效、触控隔离测试。相同主机 360×800 合成场景各 64 帧均未出现黑帧，最低平均亮度均为 60/255。桌面渲染耗时中位数与 P95 分别 46/86ms 和 54/75ms，不代表 Android 帧率或提速。新增 API 35 三次开合含提前返回、25 次内存取样与窗口帧耗时探针，待回读。
- SDK 35 编译、探针构建、验包通过。studio.flow.music.preview0145、0.14.5-preview1、code 34 与搜索预览和正式版分开。无真机同机录屏或新正式签发验证。

## 2026-12-30 · 0.14.4 搜索 ② 分类、筛选与请求取消（预览）

- [3a878a8 的三项 Actions 已通过](https://github.com/lishangyin2008/shangyin_music/actions/runs/52628692520)。本步保留右上角搜索，空输入展示历史和根据已有元数据生成的建议，不复制资料库。分类为单曲、歌手、库内专辑、已有歌单，右上角筛选音源。歌手和专辑点进曲目后保留列表位置，按选中组播放。歌单复用原详情入口。
- 歌曲和歌手分开查询，按所选音源请求。清空、切词、切类型、退出、账号变动或改为离线都会取消旧任务并拒收迟到结果。专辑与歌单搜索、本地与离线检索不发请求。未新增下载、账号或凭据入口。
- 5 种尺寸和 15000 首合成曲目通过。首次增加当前歌曲建议触发小屏键盘末行回归，已限制紧凑高度建议区、补充 48dp 完整末行断言，1471 项断言、随机、导出、底栏、定位及每日列表复跑全部通过。独立预览 studio.flow.music.preview0144，0.14.4-preview1，code 33，SDK 35 编译、签名及三项探针构建已核对。Android 15 新增离线中文输入、清空、分类、歌单、返回与本地播放点按，待 Actions 回读。未验证真实平台、高刷或新正式签发。

## 2026-12-30 · 0.14.4 搜索 ① 历史与曲目身份（仅开发分支）

- 接续 2d86c2b。沿用最近六条与原偏好键，输入和旧记录按 NFKC、空白及大小写去重，保留最新显示文字。在线行、更多和点按共用一个列表，仅隐藏当前资料库结果已显示的相同平台 ID，不按同名合并，不写入资料库。
- 本地 SDK 35 独立预览编译与验包、1471 项断言及专项回归通过，含 15000 首合成曲目、中文全角检索、来源与离线、随机历史、合成导出、底栏与唱片架。下一步做分类、建议与请求取消，入口与模拟器待复核。未动 main、正式包与发布版本。

## 2026-12-30 · 唱片架 P1 验收与续接（独立预览，未发布）

- 分支 `feat/android-p0-1229-history-export`，从 `4c4cac1` 起含 [定位](https://github.com/lishangyin2008/shangyin_music/commit/a5c833c3110014ec5b37f2dc6360269ef7b35b76)、[组内查找](https://github.com/lishangyin2008/shangyin_music/commit/f8d2f194c6be867390ec0040381d2dfe18a97265)、[模拟器入口](https://github.com/lishangyin2008/shangyin_music/commit/ee36941db919c623bb576e5941954b8cae1fef34)、[CD 盒层次](https://github.com/lishangyin2008/shangyin_music/commit/2b4004211c2bbadec78b8013355e7b462e4dd96f)、[每日抽样](https://github.com/lishangyin2008/shangyin_music/commit/fe52b9cc64d6cf012149543b3cd00dee33bec2bd) 与 [今天听点啥](https://github.com/lishangyin2008/shangyin_music/commit/6a962d1a998b6fe9c8b7b3f8c4d83e3f3a529ee9)。此提交仅更新交接。
- [6a962d1 的 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52626235841) 三项最终成功。构建通过 1471 项断言、定位与每日列表等专项测试，保留 P0 与前两项 P1 回归。Android 15 预览实测 151 个合成歌单的分组定位、拖动、检索、打开返回、三模式与露出侧脊，验证每日曲目去重、换组、返回、本地播放和队列隔离。全程使用合成记录与项目内置示例，无真实账号或用户媒体。
- Android 9 预览随机历史、重启和底栏通过。第一次运行在旧正式包的定点点击第二首后未读到预期曲名，保留原有断言，[仅复跑失败任务](https://github.com/lishangyin2008/shangyin_music/actions/runs/52626235841/job/162855723906) 通过，确认历史升级保留收藏及第二首播放。未据此认定真实设备问题已排除。
- 可并排安装 `studio.flow.music.preview01432`，本地 `0.14.3-p1-preview2` APK 的 SHA-256 为 `1f82622d9bb7243d5641e65f4ceeb8ec28e9a19e9c0eb39dee8407a324581caf`。只在已有歌单曲目上选取匹配的本地文件，平台仅有歌单摘要或无本地音频时不自动取歌。真机高刷、真实平台授权、超大歌单首次进入耗时尚待实机复核。
- main、正式 README 与 APK 保持原样。历史升级只验证到原 0.14.3，未验证新正式包的原签名、递增版本码、覆盖升级与数据保留，也无安全签发环境和独占发布确认。未开始新版本开发。

## 2026-12-30 · P1 今天听点啥 ② 页面与临时播放队列

- [fe52b9c 抽样模块的 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52625390379) 三项已通过。唱片架第三项改为“今天听点啥”，取消磁带，显示设备本地日期、最多四张实际封面、播放全部、换一组及原歌单来源。无匹配时引导查看歌单，不从全库凑数。首页推荐保持原有逻辑。
- 每日队列只走本地文件，屏蔽该队列的在线候选与回退。单独保存队列标记，旧状态默认为普通队列，下一次打开其他列表会恢复正常策略。刷新只更换页面顺序，不改正在播放的队列。当天轮次只存日期与序号。变动后返回会重新核对当前歌单。无新音频下载、登录或写回。
- 本地通过 1471 项断言及播放、随机历史、合成导出、定位、底栏、每日抽样和来源回归。另以 160 个合成歌单、10240 条记录、10 万次定位更新和四种屏高测位置与末行。换组复用已生成的顺序，不重新扫描所有曲目。该压力检查不代表真机帧率。
- 新独立预览 `studio.flow.music.preview01432`、`0.14.3-p1-preview2`、code 32，不覆盖 P0、上一预览或正式版。SDK 35 预览及三类受包名影响的探针编译与签名检查通过。新增 API 35 点击换组、返回、全部播放和播放中换组测试，待回读。

## 2026-12-30 · P1 今天听点啥 ① 只读抽样

- [2b40042 的 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52624564607) 三项成功。Android 15 复核 151 个歌单，从定位、检索到打开返回、三模式保留位置、点击两侧露出的 CD 侧脊，未误开歌单或播放。
- 独立 DailyMix 只读本机歌单与已在内存中的网易云、QQ 创建/收藏歌单明细，按平台标识或唯一的同名、同歌手、时长相近的本地文件匹配，拒绝歧义。平台歌单只有标题时不会联网补曲。内置示例仅当已加入本机歌单时可选。按日期打乱各来源并交错，文件和曲目去重，最多 15 首，换组不写回。
- 本地合成测试覆盖空态、三种来源、模糊冲突、跨日与同日稳定、换组及歌单、曲库与队列不变。本提交保存独立逻辑和编译清单，下一步接入页面与本地队列。

## 2026-12-30 · P1 唱片架 ④ 经典与陈列 CD 层次

- [ee36941 的 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52623386175) 三项成功。API 35 仪器测试已实际点按分组、首尾并拖动，检索第 138 项，打开和返回保留位置，途中未误播放。
- 两种歌单视图按远近叠画。Android 复用四点投影矩阵，侧盒缩窄且外缘内收，叠加透明壳、侧脊与底边厚度。陈列保留竖排名称，选中项抬升。点侧面弹簧居中，点最前盒才打开。平面仍为独立网格，专辑原布局与抽出逻辑不变。
- 本地 151 项测试通过，检查三种模式、侧盒实际重叠与抬升、中心遮住侧盒时的点击归属以及网格不重叠。桌面合成对比图只用于本地复核，SDK 35 独立预览及探针编译签名通过。已扩展模拟器切换视图和点击露出侧脊的测试，待回读。

## 2026-12-30 · P1 唱片架 ③ 模拟器入口测试

- 已核对 [f8d2f19 的三项 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52579994526) 全部成功，接续工作区中断前尚未提交的预览测试，不重复功能改动。
- 在 API 35 独立模拟器预览新增 151 个合成歌单。点唱片架、歌单和自建分组，测首尾、横拖、混合大小写查找、明确点击后打开与返回，检查拖动不误播放。探针 APK 本地编译和签名通过，实际运行待回读。

## 2026-12-29 · P1 唱片架 ② 当前分组内查找

- 在 [定位条](https://github.com/lishangyin2008/shangyin_music/commit/a5c833c3110014ec5b37f2dc6360269ef7b35b76) 上接续。唱片架 → 歌单 → 查找，按当前分组内已有名称匹配，忽略首尾空白与大小写，无网络查询。点结果按分组与歌单标识定位，列表重排仍指向原歌单，失效时提示重查，不直接播放或打开。网格滚动使原选中项离屏后按可见行更新位置。修正歌单侧盒复用专辑数量上限导致无法定位的问题。
- 本地完整回归通过，含 1466 项断言、151 项定位测试、中文与混合大小写、分组隔离、失效与插入、三种模式、玻璃与 P0 合成回归。SDK 35 预览编译与签名检查通过。待验证实际模拟器点按、拖动与检索。未改正式版。

## 2026-12-29 · P1 唱片架 ① 快捷定位（独立检查点）

- 接续 `4c4cac1`。唱片架 → 歌单，当前分组超过 1 项时显示首尾按钮、名称、序号和定位条。点中间或拖动预览，松手才定位到当前分组的对应项。拖动只读名称与缓存缩略图，未命中用音符，不沿途打开歌单、切歌或发起封面请求。取消或松手垂直离开过远时保持原位。
- 本地 ShelfSeekTest 通过，151 个合成歌单，空/单项、长标题、三尺寸三模式、首中尾、取消、筛选与搜索返回。SDK 35 预览编译、签名与包名检查通过。未动正式版。下一步是组内名称查找、网格手滚后位置与模拟器复核，CD 层次待后续。

## 2026-12-29 · P1 两项验收完成（独立预览，未发布）

- `feat/android-p0-1229-history-export` 基于 P0 `8c22abb`，应用改动见 [悬浮栏](https://github.com/lishangyin2008/shangyin_music/commit/009e11f7eabe33a73b24ede9cc65cfeaadb30c8e)、[个人主页](https://github.com/lishangyin2008/shangyin_music/commit/2a099233350c869c66960dc6c8e0fee1698bc723)。测试到 [2ea1aa8](https://github.com/lishangyin2008/shangyin_music/commit/2ea1aa880add9989c06f38ec3677e0006c99a7e1)，[Actions 构建、Android 9、Android 15 全部成功](https://github.com/lishangyin2008/shangyin_music/actions/runs/52578126278)。此条仅更新交接。
- [构建](https://github.com/lishangyin2008/shangyin_music/actions/runs/52578126278/job/162687629257) 包含 1466 项断言、三主题与两种留白、模糊开关、末行与热区、P0 随机历史与合成导出等。另做本地 360 组滚动边界检查，覆盖资料库、搜索与设备页。
- [API 28](https://github.com/lishangyin2008/shangyin_music/actions/runs/52578126278/job/162687629795) 与 [API 35](https://github.com/lishangyin2008/shangyin_music/actions/runs/52578126278/job/162687629909) 用内置封面切换，窗口采样按上缘、迷你栏、间隙、导航分别得到 RGB 绝对差均值 389/17/264/9 与 393/44/267/30。两者均验证末行、点“我的”和迷你栏。API 28 通过随机历史、媒体会话和冷启动。API 35 通过 AGSL、手势、导出取消重试及目录撤权。
- API 35 点“我的”→ 头像 → 网易云音乐 / QQ 音乐，核对管理窗口及解绑入口隔离，关闭留在个人主页。合成头像、背景和昵称冷启动保留，复测仅本地模式。双平台等绑定组合由本地合成状态验证，未连接真实账号、执行登录、实际解绑或模拟网络中断。
- `0.14.3-p1-preview1` 用独立包名和预览证书。未改 main、README 或正式包。待真机复核手势与三键、高刷和 Android 12 模糊降级。API 28 历史升级测试止于已发布的 0.14.3，尚无新正式版同签名升级与数据保留验证。没有授权正式签发环境和发布独占确认，不得将预览替作正式升级。本轮至此，未扩展其他 P1 或版本工作。

## 2026-12-29 · P1 模拟器复跑与个人主页探针

- [2a09923 的 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52577186879) 构建、Android 9 通过。API 28 采样差值 389、17、264、9，API 35 为 393、44、267、30。两个系统的末行与触控检查通过，Android 15 的 AGSL、四组手势和导出通过。另在本地运行 360 组资料库、搜索、设备页滚动与触控检查。
- Android 15 个人主页探针在接收合成照片后尝试点击被个人主页遮住的“我的”。调整为先点击“我的”与头像再接收图片，保留两个平台管理与关闭、资料不变、冷启动回读等断言。此提交仅修正测试操作顺序，预览应用内容与 `2a09923` 一致。

## 2026-12-29 · P1 ② 个人主页与平台账号（独立预览，未发布）

- 我的 → 头像或昵称 → 个人主页。在本机资料下方的“连接平台”分别查看网易云音乐、QQ 音乐绑定状态，点选后仅展示对应平台的既有管理与解绑控件，关闭后留在个人主页。仅本地模式标注状态，该入口禁用登录与保存，仍可管理已有绑定。工具箱移除重复入口，设置与歌单提示仍能进入原管理窗口。
- 本机资料与授权仍独立，主页仅看本机绑定标志，不发起授权或联网校验，不显示平台账号标识。五尺寸、空账号/单平台/双平台与仅本地组合通过。共 1466 项界面与业务断言，另有底栏、播放和导出等回归。SDK 35 预览及探针独立编译与签名检查通过。
- 已接入 API 35 个人主页探针，合成图片与昵称写入、冷启动回读、按真实热区点入两个二级管理窗口并关闭。仅本地状态由测试在内存模拟，不登录或操作解绑。待核对 Actions 与 [底栏探针修订](https://github.com/lishangyin2008/shangyin_music/commit/9558bae64d86be36a0b4b453aba685d6e8efcf13)。

## 2026-12-29 · P1 ① 模拟器复核

- [009e11f 的首轮 Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52576256862) 编译和 Android 15 通过。AGSL 已启用，画面边缘、迷你栏、两栏间隙、导航区的 RGB 差值依次为 393、44、267、30。末行、点击、四组手势及 P0 合成导出通过。
- Android 9 的随机播放与重启通过，模拟器全屏采样四项却全为 0。改为等目标行绘制完成后用 PixelCopy 在应用窗口取样，避免依赖模拟器屏幕缩放与初始帧时序。仅改测试，仍检查相同区域及阈值，不保存画面。测试 APK 本地编译通过，随下一提交复跑。

## 2026-12-29 · P1 ① 迷你播放栏与导航（独立预览，未发布）

- 从 `8c22abb` 接续，保留两个 P0。预览包 `studio.flow.music.preview01431`、`0.14.3-p1-preview1`、code 32，独立于正式版与 P0 预览。未修改正式安装包、版本或 README。
- 页面绘制延伸到悬浮栏背后，列表触控和滚动终点仍在栏上方，弹层和输入法保留自身裁剪。移除采样前的整块黑渐变，仅在两条圆角内压暗。Android 12+ 沿用局部模糊，13+ 用保色亮度压缩配合折射，旧系统或关闭模糊时加强文字衬底。
- 本地通过五尺寸 1186 项断言及播放、缓存、随机、导出等回归。新增三主题、两种底部留白、有无模糊的色块差异、热区、末行和输入法检查。SDK 35 预览和模拟器探针编译、签名与 APK 检查通过。
- 已接入 API 28/35 预览测试，使用内置封面在内存比较边缘、两条栏及间隙，再点“我的”和迷你播放栏。远端结果待回读。未验 API 31、真机两种系统导航及高刷新率。下一步仅做个人主页平台入口。

## 2026-12-29 · 两项 P0 已通过独立预览回归，正式版仍为 0.14.3（32）

基线 main `4f7026e`，开发分支 `feat/android-p0-1229-history-export`。下方各检查点的待测状态以本段为准。[随机历史 0126afd](https://github.com/lishangyin2008/shangyin_music/commit/0126afd) → [常驻添加和选曲 202acc2](https://github.com/lishangyin2008/shangyin_music/commit/202acc2) → [文件写入 ae177bb](https://github.com/lishangyin2008/shangyin_music/commit/ae177bb) → [导出向导 e76fb2d](https://github.com/lishangyin2008/shangyin_music/commit/e76fb2d) → [进度和恢复 4ccea60](https://github.com/lishangyin2008/shangyin_music/commit/4ccea60)。每笔提交已对照本地源码树并回读。

- [Actions 52573641254](https://github.com/lishangyin2008/shangyin_music/actions/runs/52573641254) 编译、Android 9、Android 15 三项成功。主断言 1184 项（五种视口）、原有专项、ShuffleTest、ExportPlanTest、ExportBatchTest 通过。本地另跑合成曲库基准和 6 万次混合随机历史操作。
- [Android 9](https://github.com/lishangyin2008/shangyin_music/actions/runs/52573641254/job/162671956014) 在播放器进入随机，用 MediaSession 验证 B、C、B、A、B、C，强制停止预览进程后恢复 C、回 B、前进 C。保留顺序预载、交叉淡化、快速切歌及旧正式版升级至 0.14.3 检查。
- [Android 15](https://github.com/lishangyin2008/shangyin_music/actions/runs/52573641254/job/162671956459) 仅使用临时模拟器合成 WAV。按实际界面命中入口，向文件选择器注入合成音频选择结果。系统目录授权、首次 1 首、歌单检索与单项切换、后续新增 2 跳过 1、校验目标 MP3、返回继续添加、取消后重试跳过相同 3 首、同名 128 kbps 另存第 4 个文件、撤回持久授权后重新选目录全部通过。USB 拔出只做了模拟错误注入。
- 预览包名 `studio.flow.music.preview01430`，版本 `0.14.3-p0-preview1`。本地单独构建 APK 的 SHA-256 为 `db3904ecef7a49eaa6a4fed1871f20eaebd2d3abefd255f1ef6894b85c68596d`。CI 与本地临时签名不同，预览不继承正式库。正式 APK、README 下载区、版本配置、Ncm 排除规则及 desktop 未改。
- 下一步用授权的测试文件复核真实 OTG 断连及续传、物理锁屏与耳机、不同设备的 AAC/WAV 输出。未使用真实账号，未实测两家平台联网歌单。正式签发环境未配置，未验证从 0.14.3 到新正式版的同签名覆盖与数据保留，也未确认发布独占。保持独立分支，满足原证书、原包名、版本递增、升级和数据验收、无并行发布等条件后方可发布。P1 与后两轮版本工作未开始。

## 2026-12-29 · P0 ②d 转码进度和恢复验证（未发布）

接续 e76fb2d。[Actions 52572751353](https://github.com/lishangyin2008/shangyin_music/actions/runs/52572751353) 三项成功。API 35 的独立预览经设备页添加合成 WAV（模拟系统选择音频返回），系统文件夹选择器实际授权，转出首个 MP3。继续导入后查找本机歌单，验证全选、全不选、单首减加，再跑 3 首，新增 2、跳过 1，读取目标文件的 ID3、MIME 和媒体帧。完成后可继续添加。未使用真实资料。

本阶段新增基于解码时间戳和已知时长的转换进度、取消释放 AAC 资源、优先复用同 ID 已加载的收藏曲目。本地 1184 主断言、各专项、独立预览和双探针构建均通过。追加 API 28 强制停止后实际重启验证、API 35 取消重试、同名不同码率与释放目录授权场景，待远端回读。

## 2026-12-29 · P0 ②c 随身听流程与模拟器探针（独立预览，未发布）

接续 ae177bb。我的 → 工具箱 → 设备与传输 → 继续添加（多选）或下载歌单。下载管理右上角及外部歌单页也可进入。目标目录通过系统授权，有持久读写授权才复用。默认 MP3，另可选 M4A、WAV。已载入的歌单复用本地记录，只有主动点开未载入的外部歌单才复用既有元数据分页，离线不请求。缺少授权普通本地文件的条目不可导出。分组与检索、追加、默认全选、当前搜索结果全选或全不选、逐首增减、开始、进度、取消、未完成重试和继续添加已接通。旧链接入口保留在导入歌单二级菜单。

本地 1184 主断言、原专项和三个新增测试通过，动效编译、独立 Android 包及 ExportProbe 编译和签名检查通过。新增 API 35 仅预览模拟器合成 WAV → 目标目录 → MP3 回读探针，待 Actions 结果。未接真实账号、设备或签发正式包。

## 2026-12-29 · P0 ②b 本地文件写入和进度模型（未发布）

接续 202acc2，其 [Actions 52571225212](https://github.com/lishangyin2008/shangyin_music/actions/runs/52571225212) 编译、Android 9 及 Android 15 均通过。Android 9 预览验证播放器切随机和系统媒体会话 B、C、B、A、B、C，另跑旧正式包至 0.14.3 升级链。不是新正式包升级验证。

设备写入仅接受用户授予的 content 文档。按单曲暂存，MP3 直拷或调用既有转码器，目标文件回读校验。相同内容跳过，同名不同内容加序号。保留支持追加和改名目录的断点校验。ExportBatch 分阶段计字节、取消、失败及未完成重试。本地合成 MP3 先一首再两首、重复、取消、断连、撤权和重试（内存模拟），全套桌面断言与独立 Android 包构建校验通过。下一步接入完整设置与进度界面并在模拟器验证。

## 2026-12-29 · P0 ②a 常驻添加与歌单选择模型（未发布）

接续 0126afd。设备页在 0、1、2、3 首时均有本地多选入口，原批量勾选可用。新增只读 ExportPlan，按本机、网易云、QQ 音乐与喜欢、收藏、创建取已有记录。曲目按本机 UID 去重，平台 ID 或唯一同名同歌手且时长接近的本地文件可预选，缺失或歧义项禁选。下一步接入设置、确认和传输进度页面。

本地原有回归、ShuffleTest、ExportPlanTest（五种视口、151 个歌单、追加去重、搜索、禁选）通过。首轮 Actions 52570632450 在动效编译发现独立文件清单漏列 ShuffleHistory，已补齐动效和性能脚本，动效源码重新编译通过。

## 2026-12-29 · P0 ① 随机历史（开发分支，未发布）

基线 main 4f7026e，分支 feat/android-p0-1229-history-export。仅播放器成功启动后按 UID 记入最近 512 个节点，支持重复曲目、向前及向后。头部上一首重播本曲。点播新曲成功时截断前方，准备失败不入历史。重排保留，删项清理，换队列不含当前曲时重置，退出随机清空。SQLite 会话增加可选轨迹与游标，旧记录兼容，未改备份或引擎。

本地 1181 项主断言、指标、交叉淡化、分段缓存、解析、V120 及新增 ShuffleTest 通过。SDK 35 独立包 studio.flow.music.preview01430 通过包名、权限、签名、对齐和资源检查。已加 API 28 播放按钮与 MediaSession 探针，API 35 试跑独立预览，待 Actions 回读。无真机耳机、物理锁屏或正式覆盖验证。下一步为本地音频导出。

## 2026-12-29 · 0.14.3 真机反馈与下一轮工作

以下是用户在 0.14.3 正式版（versionCode 32）上提出的需求，尚未实施或完整复现。先在独立分支逐项完成和验收，以实际进展决定版本归属。

### P0 · 随机播放历史

- 现象：随机播放中，「上一首」与「下一首」都重新随机，无法回到实际听过的上一首。
- 修复：以稳定曲目 ID 维护随机播放轨迹与游标。上一首沿实际历史回退；回退后下一首先沿已有轨迹前进；到轨迹末端才选新随机项。队列变更、手动点歌、模式切换与异常回调须按明确规则处理，不影响顺序/单曲循环，不大范围重构 Playback。
- 验收：A → 随机 B → 随机 C → 上一首 B → 上一首 A → 下一首 B；覆盖单首队列、删除歌曲、队列更换、重启、锁屏和耳机控制。

### P0 · 随身听导出：修复添加入口并重做便捷流程

- 现象：导完一首后设备页只有一首就绪 MP3、不能方便添加更多。已查明 Studio.java 仅在可传输列表为空时显示添加入口；其他状态问题需实际复现。无论列表已有多少首，都保留「继续添加」、批量选择与导出后刷新。
- **最终交互顺序：**
  1. 设备/下载工具 →「下载歌单」→统一导出设置：目标目录、音质、格式。记忆已授权目录并可更换，默认兼容随身听 MP3。
  2. 选择歌单：二级窗口按网易云、QQ 音乐和本机分组；各平台再分喜欢、收藏、创建。显示封面、名称、曲目数，支持检索，不把百余歌单平铺为长列表。复用已有歌单 ID 和曲目记录，手动粘贴链接只留可选二级入口。
  3. 确认曲目：默认全选可导出曲目；全选/全不选、顶部搜索、单首取消和添加，显示已选数量及不可导出的原因；允许再选其他歌单追加。
  4. 一个「开始」按钮：立即启动已授权的本地转换/复制，不重复询问已经确认的设置。显示总进度、当前歌曲及其进度、实际速度（MB/s）、已完成/跳过/失败/待处理数；有足够数据才估算剩余时间，未知总量不伪造百分比。提供取消、失败重试、断连提示及完成后继续添加。
- 边界：仅处理用户提供或明确授权的普通本地音频，必要时转换格式；不把收藏歌单等同于下载权限，不从外部获取受保护音频、不绕过加密。用户表示旧 NCM 相关行为不是本次问题，保持现有构建排除规则。保留已有文件，同名与不同内容冲突谨慎处理。
- 验收：用合成测试音频依次导出一首、再导两首以上；验证批量、重复、取消、断连、撤回目录权限、失效/空歌单与返回继续添加。

### P1 · 迷你播放栏与底部导航的液态玻璃

- 现象：首页列表末尾封面与爱心在触及迷你播放栏之前就被深黑区域齐整截断；两条悬浮栏像黑色实底上叠高光，没有实际通透感。
- 检查 FlowView、Studio、AndroidBrush 的裁剪、绘制顺序、后景采样与暗色遮罩；让实际后景颜色/轮廓经过柔和模糊与折射可见，不仅降低面板透明度。保留文字对比、圆角、悬浮位置、触控边界及最后一行完整滚动。
- 验收：多主题、内容滚过玻璃边缘、末行、手势/三键、Android 9 降级和 Android 12+，对比高刷表现，不把真实用户截图上传仓库。

### P1 · 我的：平台账号统一入口

把网易云、QQ 音乐绑定状态与管理入口整合进头像、昵称、背景所在的个人主页，用简洁的连接平台区域代替独立显眼入口；保留可达的管理/解绑二级路径。个人本机资料与平台授权独立，不擅自绑定/解绑。验收空账号、双平台与离线。

### P1 · 唱片架：歌单陈列与快捷定位

经典与陈列视图的 CD 盒要有明显的重叠、厚度、侧脊、透视和选中抬升，平面保持网格。加入紧凑的拖动定位条（位置/总数、缩略预览、一键首尾）与名称搜索、分组筛选；用户有百余歌单，不应逐个滑。以至少 150 个合成歌单检验首中尾、长标题、空/单项、模式切换、返回位置、快速定位不误播放与高刷性能。

### P1 · 唱片架：今天听点啥

取消大型磁带，第三分类「每日推荐」改为「今天听点啥」；此为最新决定，覆盖旧设计。首页「为你推荐」仍用于发现新音乐；唱片架从已有收藏/创建歌单中随机挑选旧歌曲记录，跨网易云、QQ 音乐和本机组合当日临时播放列表。保留来源与去重，不修改原歌单、不写回平台、不另取受保护音频，仅使用现有曲库与合法播放路径。推荐版式：标题、日期、四张封面小拼贴、播放全部和换一组、下方曲目列表及原歌单来源；不恢复占半屏的大磁带。当天列表宜稳定，手动换一组再刷新；空态不伪造曲目。

### 续接与发布

先处理影响正常使用的两个 P0 Bug，再推进 P1 交互与视觉细化，并继续既定 0.14.4 搜索与 0.14.5 转场回弹。每个独立改动及时测试、小步提交、推送、回读并记录验收；公开仓库只用合成样例。正式版在通过原证书、包名、递增版本码、上一正式版覆盖升级与数据保留验证后，才合并 main、同步 README 和正式 APK；不能安全签发则保留独立预览，不冒充正式包。

## 0.14.3 正式发布记录（合入 `dev/android-014`）

- 已将 `origin/dev/android-014`（`e2f97d7`）快进合入 `main`，并采纳 `origin/ci/v0143-assemble`（`76ef534`）的 `app/build.gradle`、`AndroidManifest.xml`、`Studio.java` 三处版本号升级（`versionCode 32` / `versionName 0.14.3`），保持正式 `build.yml` 与 `tools/build.sh` 不变。
- 使用云端任务 `52536539575`（`unsigned-143`）的 `unsigned.apk`（SHA-256 `496b24aacbcc1e04a88a67560507324ef9f957860e776429704e9a933aa65457`），经本机原正式证书执行 v3 签名，发布 `downloads/Flow-0.14.3.apk`（`8,848,537` B，`8.4 MiB`，SHA-256 `8dbfafb8e7ce9ad25028103042a6a18a669adfd2b90ef9f820bedf1dc852f0c7`）。
- 后续仍需在真机复核：相册与云文件选图及异形图裁切、双平台大量歌单同步、高刷滚动与 `0.13.1 → 0.14.3` 真机覆盖升级体验；路线后续为 `0.14.4` 搜索改进与 `0.14.5` 转场回弹。

## 0.14.3-preview1 · 个人主页与资料库

从 `dev/android-014` 的最新提交接续。构建源码 `c5d346b`，基于 0.14.2 预览交付 `2e41f9b`。[界面](ui/Profile-0143.jpg) · [测试任务](https://github.com/lishangyin2008/shangyin_music/actions/runs/52525270226)。正式主线仍为 0.13.1，不要用临时签名预览包作覆盖升级。

| 模块 | 行为和边界 |
| --- | --- |
| ProfilePage、ProfileEditor | 从「我的」左上进入。本机昵称最多 20 个 Unicode 码点，清空恢复默认。Android 系统选图，后台缩放并写入应用私有文件，头像最长边 512 像素，背景最长边 1280 像素。独立于平台身份、曲库和 JSON 备份 |
| LibraryMenus | 收纳低频工具，最近播放读取现有历史。导入歌单的链接、网易云 CSV、QQ 音乐 CSV 从二级页进入。设备页按入口返回工具箱或设置 |
| Studio、Main | 歌单按可见平台批量折叠，复用原有平台和折叠状态偏好。全部页隐藏未绑定的空平台，单选对应平台可绑定。保留本地筛选，避免快捷栏再出现相同入口 |

桌面回归运行 `bash tools/render.sh 1`，通过 1,181 项主断言及播放指标、交叉淡化、分段缓存、解析和 V120 测试。Android 15 模拟器使用合成图片测试。写入后删除测试源图，强制停止并重新启动应用，昵称、头像和背景均恢复，缩放尺寸检查通过。测试程序独立于发布 APK，直接测试选图回调，不覆盖厂商相册 UI。Android 9 升级链只验证正式版。

后续重点在真机验证相册和云文件选择、异形图裁切、双平台大量歌单同步及高刷滚动。0.14.4 计划改进搜索，0.14.5 处理转场回弹。保留预览包与正式版的存储边界，正式发布前单独验收签名、版本码和覆盖升级。

## 0.14.2-preview1 · 2026-12-29

接手请从 `dev/android-014` 最新提交开始，预览源码为 `8487e62`。主线继续保留 0.13.1。独立构建取自 [GitHub Actions](https://github.com/lishangyin2008/shangyin_music/actions/runs/52523344957)，调试签名来自临时构建机。不要将此包用作正式覆盖升级。版本与独立包名由 `tools/preview-version.sh` 管理。

| 检查点 | 变更及复核方法 |
| --- | --- |
| 0f81ba8 | 列表绘制与点击边界避开键盘、底栏。切换「我的」各分类再返回，核对原位置。下载完成不自动切页 |
| 1f44682 | [设置目录与分组](ui/Settings-0142.jpg) 由 SettingsPage 绘制，沿用 Prefs、音频和歌词的存储键。依次进入播放体验、播放与歌词，返回两次应回到目录。默认下载音质和格式可离线设置，无需打开歌单。清空历史需确认 |
| 8487e62 | 从设置进入设备后回到文件与设备，直接从「我的」进入设备仍回「我的」。新增五种尺寸回归 |

本地 `bash tools/render.sh 1` 通过 1,118 项主断言、136 项播放指标、交叉淡化、601 项缓存、32 项解析和 61 项 V120 检查。桌面预览使用示例数据。正式版升级链单独测试。

后续验证请优先在真机冷启动后查看下载偏好、双平台账户、第三方输入法和高刷拖动。尚未完成偏好数据层的全面拆分，导入和相关工具归类、个人头像昵称留给 0.14.3，个性化推荐和播放器回弹另行推进。正式签发前按原证书、版本码、旧库升级与恢复流程独立验收。

## 0.14.0-preview1 · 唱片架与导航体验版

从 0.13.1 的 `main@bd675ff` 起步，开发分支 `dev/android-014`，预览源码 `2301050`。[设计约定](DESIGN.md) · [版本计划](ROADMAP.md) · [项目参考](REFERENCES.md) · [九张界面预览](ui/Shelf-014.jpg) · [构建与测试](https://github.com/lishangyin2008/shangyin_music/actions/runs/52517176490)

这次提前试用路线中涉及唱片架的部分交互。0.14 各阶段仍按验收项逐项核对。正式版保留原包名、签名和下载入口。用 `bash tools/build.sh` 默认调试签名生成独立预览包，版本来自 `tools/preview-version.sh`。正式签发前单独处理升版、迁移和覆盖安装验证，不要把预览包当作正式升级包。

| 位置 | 已实现 | 如何复核 |
| --- | --- | --- |
| Navigation、Studio、FlowView | 首页、唱片架、我的。右上角搜索，设备移入我的 | 从平面模式滚动到末行，再搜索并返回，检查分类、位置和底栏 |
| ShelfPage、CollectionView | D 方案，专辑黑胶、歌单 CD、每日磁带。专辑与歌单各自记忆经典、陈列、平面模式 | 先收藏几张专辑。点侧封居中，点中央封面抽出。切换分类再返回，检查选中项及模式 |
| 歌单与推荐 | 自建、收藏、网易云、QQ 音乐筛选。每日从可播放曲库随机选至多 15 首 | 新安装无账号，先建歌单或同步后再看 CD 封面。每日选曲不依赖个性化服务 |
| 搜索与我的 | 最近六条搜索及清空、最近播放，队列、下载、设备、听歌日历入口 | 输入、清空和返回，验证键盘与列表。用本人授权账号复核远程搜索和封面 |

本地运行 `bash tools/render.sh 1`，主测试通过 1,038 项断言，含五种尺寸的唱片架检查。小屏空状态按可用高度缩放。另通过播放指标、交叉淡化、分段缓存、解析和 V120 测试。预览图来自桌面渲染器和示例数据。

云端三项任务通过。[Android 15 模拟器截图](ui/Shelf-014-Android15.jpg) 来自同一提交构建的独立预览版，覆盖首次启动、空架、空歌单、每日磁带、键盘弹出与返回。另验证 AGSL、拖动导航、播放页展开和收起。Android 9 模拟器验证的是原正式版历史升级链与播放，未验证预览包在 Android 9 上的运行。

后续继续拆分 Studio 等类，完成全屏分级设置、头像昵称编辑、工具归类、个性化推荐及播放页收起回弹。保留原播放页和歌词手势。真机仍需验证高刷连续滑动、系统返回手势、输入法及双平台授权数据。

## 0.12.0 正式发布记录（含 0.9.9 / 0.10.0 / 0.10.1 / 0.12.0 与界面精简）

- 基于 `origin/main`（`156b841`，`0.9.8`）在 `feat/v120-unified` 完成全部四阶段开发与视觉精简重构，升版 `versionCode 26` / `versionName 0.12.0`。
- 经 `ci/v120-assemble`（Run `52455103912`）通过 `FlowTest` `1001` 项、`V120Test` `61` 项、`PlaybackMetricsTest` `136` 项、`SegmentCacheTest` `601` 项、`ResolverTest` `32` 项与交叉淡化测试后，本机使用 `apksigner.jar`（v3 签名）与原正式证书签发 `downloads/Flow-0.12.0.apk`（`8,811,673` B，SHA-256 `c6ccdfaa56af7f63653365e3c40183be6fcf47e1c1d6d5ee54f54c375cbedba2`）。
- 主要模块：`TrackMatcher`（词组 + 326 字对港台繁简/新字体归一）、`Library`（`MergeRecord` 撤销合并 + 疑似待确认队列 + `copyForMigration`）、`Backup`（`schema 2` 兼容 `v1`，支持 `UID`、专辑收藏与听歌时长）、`PerceptualPalette`、`AndroidBrush.Lens33`（圆角 SDF 折射 + 微色散 + 双边高光）、`ArtistInfo`（跨平台歌手合并、介绍优先级可调、双平台曲目去重展示）、`Lyrics.parseTtml`、`AudioDsp`（RBJ 双二阶 + AutoEq `.txt` + Headroom + Crossfeed + 旁路）与 `Studio`/`SoundPanel` 布局去重。
- 后续仍需在真机与授权账号中验证：双平台歌手检索/详情/简介接口实盘返回结构（网易云 `/api/v1/artist/{id}` 与 QQ `music.web_singer_info_svr`）、TTML 歌词实网加载、S23 Ultra 高刷下 SDF AGSL 着色器帧耗时与功耗、AutoEq 预设导入与实际听感、以及 `0.9.8` 遗留的冷热启动与蓝牙/USB DAC 对比测试。

## 0.9.8 正式发布记录（合入 G1 下载队列面板）

- 基于 `origin/dev/android-098`（`f4e3b5b`）合并 `feat/gemini-android-098`（`ae64684`），升级 `versionCode 25` / `versionName 0.9.8`（并同步设置页版本文字与 `tools/smoke-api28.sh` 中 `Flow-0.9.7.apk` 升级链）。
- 经 `ci/android-098-assemble`（Run `52447906579`）通过 `FlowTest` `1000` 项断言、`PlaybackMetricsTest` `136` 项、`SegmentCacheTest` `601` 项、`ResolverTest` `32` 项与交叉淡化测试后，本机使用 `apksigner.jar`（v3 签名）与原正式证书签发 `downloads/Flow-0.9.8.apk`（`8,775,008` B，SHA-256 `96bcd60035472a7a050b7342097a7df7b6736d7a695ce92a1d45db0f874c8a43`）。
- 下一阶段按 [ANDROID_STAGE.md](ANDROID_STAGE.md) 推进 `0.9.9`（统一曲库）、`0.10.0`（玻璃与动效）、`0.10.1`（黑胶专辑架与歌词）、`0.12.0`（音频处理），以及真机/真实账号首声与弱网对比数据采集。

## 0.9.8 开发记录

- 从 12b5515 开始。播放测量保留最近 128 次请求，区分解析、数据源就绪、解码准备、发出播放命令与可证实的首声。无音频时间戳时保留 -1。首批验证通过 955 项基线断言、136 项计时检查和 Android 35 编译。
- 分段临时缓存按账号、曲目、档位及资源校验信息隔离，需重新取得授权并验证 206。可随清理临时缓存删除。独立预算 96 MiB，保留至少 32 MiB 空间，未触碰用户离线文件。599 项合成检查通过。
- 同档调度、顺序队列两首预解析、下一首预备、缓存读取与接管已集成。听感面板增加 0–12 秒交叉淡化，默认 0。关闭预载、USB 直通、非顺序队列禁用双解码。新增 WAKE_LOCK 用于系统播放期间保持 CPU，锁屏状态区分缓冲和正在播放。

从 [README](../README.md) 下载当前版本。包名 `studio.flow.music`，入口 `studio.flow.Main`，0.9.7 正式版 versionCode 24，最低 API 28，目标 API 35。保留原正式证书与旧 APK。0.8 系列、0.9.0、0.9.2、0.9.6 与 0.9.6.1 同签名正式版直接升级，勿卸载。Gradle 和脚本继续排除 Ncm.java。

## 0.9.7 · 2026-12-29

- 从正式版 0.9.6.1 的 `fde25dd` 开发，沿用顶部导航坐标、包名和证书。原安装包保留在 downloads，API 28 的升级测试加入 0.9.6.1。
- `Studio.folderBar` 在外部曲目列表和在线搜索结果上方固定显示。目标按歌单 ID 存入 `quickFolder`。首次收藏按需创建「跨平台收藏」，不下载、不写回平台。单曲复用 `Library.addOnline`，批量仍由 `PlaylistMix.Plan` 预览并检查版本后追加。
- `MotionEditor` 保存三个模块的五项配置，选「均衡」可还原。旧系统保留半透明底，Android 12 起调整 Dock 和弹窗模糊，播放器调整柔光扩散。减少动态效果仍优先。横屏辅助栏在无操作 4 秒后淡出，隐藏的控件不响应点击。
- 本地 `bash tools/render.sh 1` 通过 955 项断言。双平台使用合成数据检查，仍请在登录设备验证跨平台切换、收藏后重启及合并预览。Windows 端未变更。

## 0.9.6.1 正式发布记录

- 基于 `feat/v097-playlist-merge`（`800b12d`）与 `feat/v0961-assemble`（Run `52335529078`）组装的 `unsigned.apk`，本机使用 `apksigner.jar`（v3 签名）与原正式证书（`21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`）签发 `downloads/Flow-0.9.6.1.apk`（`8,725,856` B，SHA-256 `efcd7bb905ea23f13aab9628330af3b27d2d138441b981a6d30bc012f5f788ac`）。
- 已同步更新 `app/build.gradle`、`app/src/main/AndroidManifest.xml` 为 `versionCode 23` / `versionName 0.9.6.1`，并在 `tools/smoke-api28.sh` 中将 `Flow-0.9.6.apk` 纳入升级链。

## `feat/v097-playlist-merge` 交接

- 基于 `main`（`b08c47a`，正式版 `0.9.6`）开发，未修改 `downloads/Flow-0.9.6.apk` 与 `README.md` 正式下载入口。
- 核心改动：`PlaylistMix` 整单整合与 CSV 导出、`Netease.addTracksToPlaylist` 自建歌单幂等写回（写前核对 `trackIds`，50 首/批）、`Library.dedupePlaylist`、`Main.saveRemote` 后台化、`Netease` 分页 + `vipOnly` + `gzip` 解压、`CoverLoader` 减少热滚动磁盘元数据写入。
- QQ 音乐写回接口受官方签名/会话限制，当前仅支持网易云自建歌单写回；QQ 曲目保留在本机整合歌单与导出的 UTF-8 CSV 中（绝不伪造成功）。
- 待用户本机授权账号实测：网易云自建歌单写回权限/风控码（如 301/403/502）、千首大歌单 `gzip` 与后台快照耗时、以及后续是否正式签发 `0.9.7`。

## 0.9.6 正式发布记录

- 基于 `origin/feat/android-096`（`02416f6`）与 CI `feat/v096-assemble`（Run `52313646975`）组装的 `unsigned.apk`，本机使用 `apksigner.jar`（v3 签名）与原正式证书（`21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`）签发 `downloads/Flow-0.9.6.apk`（`8,705,376` B，SHA-256 `aed1622bd987c35cbdb6473f66cdae2c6a755dc3cf916b93b6241d4e86ce7aff`）。
- 已同步更新 `app/build.gradle`、`app/src/main/AndroidManifest.xml` 为 `versionCode 22` / `versionName 0.9.6`，并按新唱片架布局更新 `tools/smoke-api28.sh`（补充 `0.9.2` 升级链与 `194,270` / `122,647` 点击坐标）。
- 本机未保存或上传 `.p12` 私钥与恢复口令，所有临时下载的 `JRE 21` 与未签名包产物验证后清理。

## Android 分批开发 · feat/android-096

基线为 main 的 2ff2ab5。保留正式版安装入口和签名，开发包使用独立包名。代码按下列顺序提交，先不做 0.9.5 远端写回。PC 由 Gemini 独立维护。

- [x] 0.9.3 推荐歌单收藏、手动刷新、本机快照。动态推荐无稳定 ID，只存本机曲目快照。Bookmarks 以平台和 ID 判重，BookmarkStore 持久化摘要，切换账号清空详情。本机收藏独立于平台账号，不修改平台订阅。906 项断言通过。
- [x] 0.9.4 跨歌单勾选、去重预览、新建或追加到本机歌单。外部歌单 → 多选 → 继续选歌 → 切平台 → 融合预览。PlaylistMix 在独立的资料库副本中匹配，确认时检查版本。选择仅在本次界面会话保留。916 项断言通过。修正安卓原生预览弹窗换行转义，纯 Java 测试不编译 Main，必须检查 Android 构建。
- [x] 在线播放初版。原问题为 Handoff.advance 串行解析，prepare 在主线程设置网络源，fallbackCacheAndPlay 等完整文件，preload 遇在线曲目直接返回。现在同档备用平台延迟 300 或 900 毫秒开始，网络源设置在后台，直连异常后用 AudioWindow 按 64 KiB 分段，内存上限 16 块。顺序播放末 18 秒内尝试预备下一首，可在听感设置关闭，可能增加流量。保留音质排序、仅本地模式、试听拦截和切歌取消。925 项断言通过，含合成字节随机定位与取消。未用真实账号、未测首声耗时；需验证弱网、蓝牙与 USB。
- [x] 0.9.6 唱片封套透视、滚动、抽碟与选曲。横划架子、点侧面或缩略图居中，点封套抽出唱片，再次点按收起。单专辑支持右拉。Android 画布使用四点透视，桌面图用分条近似，减弱动态时立即吸附。931 项断言通过。预览包 studio.flow.music.preview096，版本号 22，不覆盖正式包。

### 本次验收与续接

- [源码 9abe4dd](https://github.com/lishangyin2008/shangyin_music/commit/9abe4dd62a99a9163d991fbe661baec9e2984706) 的[构建与验证](https://github.com/lishangyin2008/shangyin_music/actions/runs/52307570790)三项通过。API 28 先验收旧正式包升级链，再安装独立预览版，验证播放、收藏专辑、抽碟和第二首媒体会话。API 35 运行预览版，检查底栏、点按及拖动开合。仅以模拟器和合成数据验证。
- [预览 APK](../downloads/ShangyinMusic-0.9.6-preview.apk) SHA-256 为 `30cb2f47186bc5be89517c89c6edc0ba2f3885343a3bca8063e7111c63722f99`。独立临时证书，仅作并行验证。正式版仍为 0.9.2，未合并到 main。开发包不继承正式版账号和数据。
- 下一轮用授权账号测冷启动、热启动、连续切歌、弱网与仅本地切换。分别记录请求到解析完成、准备完成、首声的耗时和发生卡顿次数。确认 CDN 不支持 Range 的完整文件回退，校验长歌单分页期间的快照、勾选与重启后持久化。禁止记录 Cookie 或播放地址。
- 预览打包脚本只为开发分支服务。正式发版时同步检查 tools/smoke-api28.sh 中专辑架第二首的点击位置（新布局 122,647），把预览验收改为正式签名包验收。平台写回仍留给 0.9.5，需单独确认可写范围。

每次续接先读本节与最近一次提交。执行 bash tools/render.sh 1 和 python3 tools/readme_apk.py --staged，另查 GitHub Actions 的 Android 编译与模拟器结果。禁止提交登录信息、临时播放地址及签名材料。

## Windows PC 桌面版交接（0.9.0-pc）

- 位置：`desktop/`（`server.mjs`、`ShangyinMusic.cmd`、`ShangyinMusic.vbs`、`README.md`、`public/{index.html,styles.css,lyrics.js,audio.js,app.js}`），零 npm 依赖，直接复用 `app/src/main/assets/{covers.png,s0.mp3..s3.mp3}` 与 `docs/ui/app-icon.png`。
- 安全约定：仅监听 `127.0.0.1`；所有非 GET 接口校验随机会话 `X-Shangyin-Token`（通过 `<meta name="shangyin-token">` 注入，配合 `script-src 'self'` CSP）；图片代理白名单限制为网易/QQ CDN；音频直链代理严禁透传账号 Cookie；数据写入独立目录 `%LOCALAPPDATA%\ShangyinMusic\`（原子写入 + `.bak`）。
- 延续 `0.9.0` 边界：不包含 `Ncm.java`；`listeningSeconds` 初始为空对象，仅统计真实播放时长；`favoriteAlbums` 默认指向 `Shangyin Studio::Shangyin 原声`。
- 启动与排查：双击 `desktop/ShangyinMusic.vbs` 或在 `desktop/` 下执行 `node server.mjs`。

## 0.9.0 交接

- 在 AndroidBrush 中按 API 隔离 RenderNode 和 RuntimeShader。绘制一次页面指令，复用在底部 158 dp 区域，镜片路径限制在两条圆角栏内。按宽度复用着色器，失败回退为模糊。弹层复用原磨砂途径，面板文字保持清晰。
- Studio 的绘制范围可以延伸到导航下方，命中区域止于小播放器。FlowView 的 TAB_DRAG 仅在松手时切页。上下拖动从当时的展开进度起算。CollectionView 管理抽出与取消，曲目来自资料库。
- Lyrics 二进制缓存以 -2 开头时包含逐字时间和 UTF-16 偏移。原正行数格式保持可读，老缓存已经丢失的标记需重新取词才会恢复。LyricStage 在换行排版时记录已测前缀宽度，逐帧只插值。
- 设计参考 [Apple 的材质演示](https://developer.apple.com/videos/play/wwdc2025/219/) 和 [Kyant0 的导航交互](https://github.com/Kyant0/AndroidLiquidGlass)。实现沿用本项目 Java Canvas，未引入 Compose 或第三方着色器依赖。
- CI 的 API 28 依次覆盖安装 0.8.0、0.8.2、0.8.3 和当前正式包。API 35 独立检查 AGSL 初始化与屏幕内容变化。两者均为一次性模拟器。

## 0.8.3 交接

- 网易云歌单按原始 ID 顺序立即提供已知前缀，最多 64 首。PageWindow 为歌单浏览安排最多 3 批同时在途的详情请求，每批最多 120 首，按顺序交给主线程。下载服务保持串行。最近 4096 条元数据只在当前账号会话的内存中复用，手动刷新时重置。
- NetworkGate.Scope 将取消信号传到分页线程，后台断开对应连接。离线切换仍会让上一代网络任务失效。切换账号以 AuthManager 的内存修订号为准。
- CoverLoader 分配两个 8 MiB 内存池，AndroidBrush 保留最多 4 MiB 可见小图。播放稳定后等待 1.8 秒，按顺序模式预读下一首封面和歌词。只在网络允许时发起，切歌和退出清理旧任务。
- CollectionView 管理唱片抽屉的弹簧、曲目与点击区域，FlowView 和桌面演示共用动画。重新归组时清空展开状态。专辑按歌手与专辑名归组，缺少专辑名的歌曲按单曲处理。
- tools/smoke-api28.sh 在该版本使用 0.8.0、0.8.2、0.8.3 三个正式包。tools/benchmark.sh 最后一项是固定延迟模拟，报告时应标明测试条件。

## 0.8.2 交接

- Main 独立调度推荐、歌单、搜索和分页。切账号、离线或退出时作废旧回调。网易云首批 64 条，其后每批最多 120 条。QQ 另查个人目录，视权限尝试读取我喜欢。
- Playback 独立加载歌词并检查切歌序号。AudioDownloads 按曲目管理任务，StreamCache 维护内存索引，校验音轨和时长后原子替换。任务可暂停并从头重试。第三方歌曲只处理账号允许的普通音频。
- Listening 按当地午夜分日。PlayLog 用单调时钟和媒体进度较小值采样，约每 5 秒持久化。意外终止时末尾少量进度可能丢失。专辑架、听歌记录、歌词偏好和离线文件不在原 JSON 歌单备份内。
- AndroidBrush 在 API 31 以上使用 RenderNode 和 RenderEffect 处理弹层后的画布。UsbOutput 把 API 34 专用调用隔离到内部类，按系统路由和格式申请偏好，暂停与释放时清除。
- Actions 验证仓库内 APK 并在空白 Android 9 模拟器上从 0.8.0 覆盖安装，核验收藏、安装身份与播放会话。另行构建的预览包使用一次性密钥，严禁将其复制到 downloads。

## 先跑起来

在项目根目录设置 ANDROID_HOME，安装 platform 35、Build Tools 35.0.0、JDK 17 或 21、Python 3、zip、unzip、Noto Sans CJK SC。动效录制还需 FFmpeg。以下命令处理本地工程，不需要平台账号。

```bash
bash tools/render.sh 2
bash tools/benchmark.sh
bash tools/motion.sh
bash tools/build.sh
bash tools/check-apk.sh
python3 tools/readme_apk.py --check
```

默认 build.sh 编译开发测试包。最后一条检查仓库内已发布的 APK。请用单独的模拟器测试自签开发包。导入用户资料前，先用应用内的 JSON 导出备份。

## 谁负责什么

所有 Android 源码都在 `app/src/main/java/studio/flow/`。使用 Java 自绘，桌面和 Android 共用几何布局。

| 文件 | 责任和关键约定 |
| --- | --- |
| Main、MusicDialogs | Activity、路由、系统文件选择器，账号、建单和歌单编辑弹窗。系统回调跨旋转保留目标歌曲索引 |
| Studio、FlowView、AndroidBrush | 页面与命中区、手势与 Choreographer、渐变着色器与排版。桌面渲染器在 tools/Preview.java |
| PlayerScene、WidePlayer | 竖屏封面和歌词过渡、横屏双栏。计算 seekStart、seekEnd，手势读取同一组坐标 |
| Lyrics、LyricStage | LRC 解析、偏移和时间定位，换行和翻译测量，跟随、拖动、惯性和回正，点击派发 lyric:毫秒 |
| Playback、Handoff | 前台服务、焦点、通知、锁屏，主播放器和唯一候补。切歌、暂停、拖动、播放错误及预载回调需防串曲 |
| QualityPlan | 共享三档排序与实际返回判定。全局仅本地优先于单曲来源。高档不足逐级往下，低档未找到时可保留原文件 |
| AudioRack、SoundPanel、SoundProfile | 会话内动态处理、参数限制、预设、输出路由。动态均衡采用压缩器，单峰曲线用频带近似，处理失败保留原声 |
| Library、CatalogDb、State、Backup | 按槽位稳定追加曲目，索引按需构建。SQLite 单写线程、事务、WAL。State 解码，Backup 负责可移植 JSON |
| DownloadQueue、Prefs、DownloadService | 可持久化任务和分批恢复。普通授权文件按原任务目录核对，失败重试从单首重新开始 |
| DeviceExport、MediaKind、Files | 用户授权的文档目录、普通音频头识别、本地 MP3 复制。可追加和改名的目录使用临时文件，恢复前比对前缀 |
| ReleaseCheck | 读取手动选择的 APK，对照本机应用包名、证书与版本。不会自动安装 |

## 改动时要保持的约定

- 音源获取由现有平台适配器负责。用户账号仅用于对应服务。没有可播放权限、仅短预览或链接失效时，要保留可用音源或明确失败。请勿提交 Cookie、下载直链、账号截图或受保护文件。
- 热切换给每次准备分配代次。候补准备好后按当前播放点重新校准。用户在准备中暂停时保持暂停。新请求取消旧候补，不替换已工作的主播放器。顺序本地预载与换音质共用候补，只有一条路径可以接管。
- 修改曲目持久字段后调用 `lib.mark(index)`。修改队列使用 `lib.setQueue` 或增加 queueVersion。资料库结构变化时调用 `media.store()`。正在播放时每 5 秒记录断点，暂停、拖动后及退出服务时也记录。
- 歌词展示只使用歌词时间标签。内置器乐使用听音导览测试交互。导入文件使用系统长期读取权限。云盘、被移动的文件或已撤销授权的目录可能需要重新选择。
- 本地模式下测试空账号启动、网络断开和远端未就绪的分支。官方授权变化需重做端到端测试，见 [QA](QA.md)。

## 发布与密钥

正式证书 SHA-256 为 `21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`。仓库只保存公钥指纹。发布者在可信机器从独立备份载入私钥与密码文件，将路径配置到 FLOW_KEYSTORE 和 FLOW_PASSWORD_FILE，口令放在密码文件第一行。避免把口令输入命令行参数、日志、提交或聊天消息。

1. 同步更新 AndroidManifest.xml 和 app/build.gradle 的版本，递增 versionCode。保证新安装包文件名未发布过。
2. 完成测试和预览后执行以下命令。release.sh 核查证书，构建、签名、检查包，更新 README 顶部和 downloads 文件。已发布的同版本文件不可覆盖。
3. 复核暂存文件、校验值、文档和安装入口，随后一并提交到私有仓库。每次推送后读回 README 和 APK 核对文件版本和内容。

```bash
bash tools/release.sh
python3 tools/readme_apk.py --check
git add README.md downloads/ app/ tools/ tests/ docs/ SYNC.md
git diff --cached --check
python3 tools/readme_apk.py --staged
```

GitHub Actions 只使用临时密钥编译预览包。Actions 的测试产物与 README 发布入口独立。不要用临时包替换正式包。本次没有向 GitHub 写入私钥或修改 Secrets。

[历史交接](https://github.com/lishangyin2008/shangyin_music/blob/2e4f9eabc9c1d1cd1c75d4fdb012a3c30dbfbd92/docs/HANDOFF.md)　·　[下一阶段](PLAN.md)
