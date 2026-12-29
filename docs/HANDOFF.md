# 商隐音乐 Android 开发交接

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
