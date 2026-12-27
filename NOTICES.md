# 素材、许可证与隐私

## 项目和素材

- 流音第一代为本私有仓库独立编写。仓库所有者尚未指定对外发行许可证。公开仓库前请确认代码、名称及素材的发行范围。
- covers.png 是为本项目创作的四格封面图。s0.mp3 至 s3.mp3 是原创器乐试听，由 Sound 生成，经过响度整理、淡出和 MP3 编码。四个标题与 Flow Studio 为本地演示命名。音频没有取自任何第三方音乐平台。
- 本仓库没有保存参考截图、用户文件、真实歌单、登录令牌或签名私钥。Android 使用系统字体。桌面预览依赖本机安装的 Noto Sans CJK SC，字体文件不随应用分发。
- Gradle Wrapper 取自 [Gradle v8.9.0](https://github.com/gradle/gradle/tree/v8.9.0/gradle/wrapper)，遵循 [Apache License 2.0](https://github.com/gradle/gradle/blob/v8.9.0/LICENSE)。Wrapper JAR 的 SHA-256 为 498495120a03b9a6ab5d155f5de3c8f0d986a449153702fb80fc80e134484f17。

## 仅供研究的项目

[Listen 1 Mobile](https://github.com/listen1/listen1_mobile/blob/01ddf8ba1f39fda44320e777f39c83861a0a8dd2/LICENSE) 和 [Listen 1 浏览器扩展](https://github.com/listen1/listen1_chrome_extension) 的许可证为 MIT。[LX Music Mobile](https://github.com/lyswhut/lx-music-mobile) 为 Apache-2.0。[网易云清单导出项目](https://github.com/LwhJesse/Netease-Playlist-Exporter) 为 MIT。实际查阅的文件和版本见移植报告。后续如果复制代码，需重新核对相应提交的 LICENSE、NOTICE 以及依赖，保留适用声明。代码授权与平台曲库许可分别处理。

## 数据流

应用没有网络权限，不含广告或分析 SDK。授权读取的文档 URI、曲目数据、队列、音质偏好和收藏保存在应用私有存储。封面缓存位于内存。系统文件选择器可能显示用户自己配置的第三方文档提供方。若只想使用本机，请选择手机内部存储或外接硬盘。卸载会移除应用内数据和授予该包的文档权限，已经复制到其他目录的文件保留。
