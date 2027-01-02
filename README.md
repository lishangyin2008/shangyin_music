# 商隐音乐 · ShangyinMusic

<img src="docs/ui/app-icon.png" width="72" alt="商隐音乐">

一款轻量、无广告的 Android 音乐播放器。把本地音乐和可用的平台曲目，收进同一份音乐收藏。

<!-- flow-apk:start -->
## [下载安卓安装包 · Flow-0.21.0.apk](https://github.com/lishangyin2008/shangyin_music/raw/refs/heads/main/downloads/Flow-0.21.0.apk)

Android 9 及以上　·　8.7 MiB　·　正式签名版　·　[打开文件页](downloads/Flow-0.21.0.apk)
<!-- SHA-256 0a938892ad409b5a5be97ce734ff40ec0a6597707e02e40633e709d7baa768ca -->
<!-- flow-apk:end -->

已安装同签名正式版的用户可直接覆盖安装，无需卸载。

## 功能

- 本地曲库、网易云和 QQ 音乐的歌单管理与跨平台收藏。
- 唱片架、封面柔光、沉浸歌词与可自定义桌面歌词。
- 智能曲库整理、听歌日历与桌面音乐小组件。
- 十段均衡器、声道平衡及调音工具。
- 获授权的歌单批量下载、离线入库与本地音频导出。
- 原生媒体控制、流畅动效与触觉反馈。

<img src="docs/ui/search-playlist-0200.jpg" width="560" alt="搜索与歌单界面预览">

*搜索和歌单界面渲染预览（0.20.0）。*

## 最新版本 · 0.21.0

歌单下载与本地导出分离，新增桌面歌词与样式自定义。实际平台下载以授权为准，酷狗、汽水尚未开放。 [完整版本历史](CHANGELOG.md)

## 开发

JDK 17/21、Android SDK 35、Build Tools 35.0.0。

```sh
bash tools/render.sh --test-only
bash tools/build.sh
```

[构建与发布](docs/BUILD.md) · [使用指南](docs/USER_GUIDE.md) · [Windows 桌面版](desktop/README.md) · [路线图](docs/ROADMAP.md)

## 开源

商隐工作室（Shangyin Studio）。项目自有软件源码采用 [GPL-3.0](LICENSE)。

[版权与许可范围](COPYRIGHT.md) · [贡献者](CONTRIBUTORS.md) · [第三方声明与隐私](NOTICES.md)
