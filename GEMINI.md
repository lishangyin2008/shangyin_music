# 商隐音乐 Windows 工作组

Gemini 负责 Windows PC 客户端的开发、测试和交付。Codex 负责 Android 和跨端参考资料。仓库所有者决定正式发布。先阅读本文件和 [Windows 说明](desktop/README.md)，再核对分支与已有提交。

## 开始工作

从 [pc/gemini](https://github.com/lishangyin2008/shangyin_music/tree/pc/gemini) 接手，首轮基线为 [0.9.2 预览源码 de67cda](https://github.com/lishangyin2008/shangyin_music/tree/de67cdae0e26dd7d28b9760a8b43b2d9376ee808)。主分支的 PC 目录是早期版本。已打开工作副本时先检查未提交修改，保留现有工作。

```bash
git clone --single-branch --branch pc/gemini https://github.com/lishangyin2008/shangyin_music.git
cd shangyin_music
node --check desktop/server.mjs
node --check desktop/public/app.js
node desktop/qq-playlists.test.mjs
node desktop/server.mjs
```

使用离线交接包时从解压后的根目录运行以上 Node 命令即可。包内包括完整 PC 源码、运行素材、精选 Android 参考源码和界面示例。Windows 10/11，Node.js 20+，不依赖 Android SDK。也可以双击 `desktop/ShangyinMusic.cmd`，默认地址为 http://127.0.0.1:45722/ 。预览版数据位于 `%LOCALAPPDATA%\ShangyinMusic-Preview`。开发测试请用独立的 `SHANGYIN_DATA_DIR`。

## 约定和参考

改动范围为 `desktop/`、PC 测试和交接记录。Android 源码、APK、签名和正式下载入口由 Android 维护者处理。跨端字段变化先提交去标识的输入输出样例，说明旧版本如何读取。PC 分支继承了 Android 的开发历史，交付时仅选取 PC 提交，避免整体合入影响正式版。

| 入口 | 内容 |
| --- | --- |
| [主界面](desktop/public/app.js) · [样式](desktop/public/styles.css) | renderLibrary、openRemotePlaylist、syncRemotePlaylists、键鼠手势与动效 |
| [音频](desktop/public/audio.js) · [歌词](desktop/public/lyrics.js) | 播放链、均衡器、逐字歌词与时间定位 |
| [本地服务](desktop/server.mjs) · [QQ 数据解析](desktop/qq-playlists.mjs) | 平台请求、图片、离线缓存、账号和歌单 |
| [新版歌单](docs/ui/playlists-0.9.2.png) · [7 秒动效](docs/ui/preview-0.9.2.mp4) | 分组顺序、卡片收速、开合节奏。演示为 60 fps 桌面渲染 |
| [首页](docs/ui/home.png) · [播放](docs/ui/playing.png) · [横屏](docs/ui/landscape.png) · [黑胶](docs/ui/sleeve.png) | 色彩、材质与控件关系。PC 保留宽屏布局和键鼠交互 |
| [Android 备份](app/src/main/java/studio/flow/Backup.java) · [曲目匹配](app/src/main/java/studio/flow/match/TrackMatcher.java) | schema 1 的歌曲 key、歌单 refs、平台 ID、录音版本 |
| [Android 手势](app/src/main/java/studio/flow/FlowView.java) · [弹簧参数](app/src/main/java/studio/flow/Spring.java) | 卡片松手速度、播放页开合进度和中途反向拖动 |

## 第一轮先验收现有预览版

- [ ] 在 Windows 和 Edge 实测启动、退出、再次启动及端口占用，检查 1366×768、1920×1080 和系统缩放后的布局。
- [ ] 鼠标拖卡松手不误播，快速展开、收起和中途反向无黑帧。核实播放进度和歌词跟随。
- [ ] 在长列表中直接切到 QQ，分别折叠创建、收藏分组，重启后恢复。验证空账号、离线、断网和切换账号。
- [ ] 使用经授权的账号验证 QQ 收藏列表是否实际返回。检查平台封面、曲目图片补缺、无图和加载失败。只记录数量与耗时。
- [ ] 检查 PC 与 Android 的 JSON 导入导出，验证收藏状态、歌单顺序和重复导入。保留原本的本机数据。

已有测试包括 Node 语法、QQ 字段样例、2,200 个模拟歌单的筛选折叠、本地服务与资源加载。Windows 实机、Edge 动效和真实平台账号仍待验证。

## 后续产品任务

1. **推荐歌单收藏**。按平台和歌单 ID 保存收藏入口，显示来源、同步状态及取消收藏。单独提供另存本机快照。
2. **歌单融合**。从网易云与 QQ 分别勾选曲目，跨平台切换保留已选项。预览顺序、重复项及不可用歌曲，保留现场版、录音室版和翻唱差别。支持加入新建或已有的商隐音乐歌单。
3. **可选写回**。选择网易云或 QQ 作为合并目标时，先核实平台接口和写权限，再展示变更并由用户确认。保留源歌单，重试时不重复添加。无权限则提供本地结果。
4. **专辑架后置**。本轮保留现有黑胶架。以后参考 [静读书架](https://github.com/lishangyin2008/android-minimal-reader) 的透视、遮挡和滑动，以唱片封套为主体并保留抽出黑胶的交互。

## 每轮交接

在 PC 分支更新勾选状态，附上提交号、启动方式、测试系统、通过项、未验证项、已知问题和需要 Android 侧配合的具体事项。请勿提交登录令牌、账号截图、私人歌单、签名材料或临时播放直链。
