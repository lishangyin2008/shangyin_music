# ShangyinMusic（商隐音乐 · 原 Flow）

<!-- flow-apk:start -->
## [下载安卓安装包 · Flow-0.8.0.apk](https://github.com/lishangyin2008/shangyin_music/raw/refs/heads/main/downloads/Flow-0.8.0.apk)

Android 9 及以上　·　8.2 MiB　·　正式签名版　·　[打开文件页](downloads/Flow-0.8.0.apk)
<!-- SHA-256 b85c33f022b457f62b414aba05a896907e637fa93daf4887c0c48b09efa1bc77 -->
<!-- flow-apk:end -->

**第一次安装 0.8**　请先卸载旧测试版。应用保留原包名，签名已经更换，旧版应用内数据会清除。从 0.8 开始沿用同一把发布密钥，后续升版可直接覆盖。仓库为私有，请登录有权限的 GitHub 账号下载。

<img src="docs/ui/app-icon.png" width="72" align="left" alt="商隐音乐">

**商隐音乐 0.8.0**　把本机歌曲和可用的平台曲目收进同一份收藏。点一句歌词就能从那里听，横过手机可以同时看封面和歌词。

[查看 14 秒无声动效演示](docs/ui/motion.mp4)　·　[验收与性能](docs/QA.md)　·　[开发交接](docs/HANDOFF.md)　·　[路线图](docs/PLAN.md)　·　[同步记录](SYNC.md)

<p>
<img src="docs/ui/home.png" width="24%" alt="卡片主页">
<img src="docs/ui/playing.png" width="24%" alt="播放">
<img src="docs/ui/lyrics.png" width="24%" alt="听音导览">
<img src="docs/ui/sound.png" width="24%" alt="听感与输出">
</p>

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

## 开发

使用 Android SDK 35、Build Tools 35.0.0、JDK 17 或 21。开发验证可运行 `bash tools/render.sh 2`、`bash tools/build.sh`、`bash tools/check-apk.sh`。仓库发布包只能通过固定证书校验后更新。具体见[发布流程](docs/HANDOFF.md)。

[音源接口边界](docs/PORTING.md)　·　[素材与隐私](NOTICES.md)　·　[清单示例](examples/README.md)
