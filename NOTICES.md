# 素材、许可证与隐私

## 项目和素材

- 流音第一代为本私有仓库独立编写。仓库所有者尚未指定对外发行许可证。公开仓库前请确认代码、名称及素材的发行范围。
- covers.png 是为本项目创作的四格封面图。s0.mp3 至 s3.mp3 是原创器乐试听，由 Sound 生成，经过响度整理、淡出和 MP3 编码。四个标题与 Flow Studio 为本地演示命名。音频没有取自任何第三方音乐平台。
- 本仓库没有保存参考截图、用户文件、真实歌单、登录令牌或签名私钥。Android 使用系统字体。桌面预览依赖本机安装的 Noto Sans CJK SC，字体文件不随应用分发。
- Gradle Wrapper 取自 [Gradle v8.9.0](https://github.com/gradle/gradle/tree/v8.9.0/gradle/wrapper)，遵循 [Apache License 2.0](https://github.com/gradle/gradle/blob/v8.9.0/LICENSE)。Wrapper JAR 的 SHA-256 为 498495120a03b9a6ab5d155f5de3c8f0d986a449153702fb80fc80e134484f17。

## NCM 解密算法来源

- `app/src/main/java/studio/flow/Ncm.java` 的 NCM 容器读取与音频解密移植自 [taurusxin/ncmdump](https://github.com/taurusxin/ncmdump)（MIT，v2.0.1 的 `src/core/reader.cpp`、`src/crypto/cipher.cpp`）并参考 [qaralotte/ncmdump](https://github.com/qaralotte/ncmdump)（MIT，Copyright (c) 2023 qaralotte）。本应用只保留容器解析、AES-128-ECB 密钥/元数据解密和 256 字节循环掩码；不包含 TagLib 标签写入、封面重写、CLI 或测试音频。
- 两个上游项目的许可证均为 MIT。以下保留适用声明：

~~~
MIT License

Copyright (c) taurusxin/ncmdump contributors
Copyright (c) 2023 qaralotte

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
~~~

## 纯 Java MP3 编码依赖（LGPL）

- `app/libs/jump3r-1.0.5.jar` 取自 Maven Central 官方构件 `de.sciss:jump3r:1.0.5`（原始 JAR 未做任何修改，SHA-256 `89a5894eee514f9e86a61f01d59b2665af6eddcc25b01accc86514bae16f0054`），上游项目为 [Sciss/jump3r](https://github.com/Sciss/jump3r)（LAME 的纯 Java 移植），遵循 **GNU Lesser General Public License (LGPL)**。
- 命令行构建脚本 `tools/build.sh` 在打包 `d8` 时仅纳入纯 Java 核心 `de.sciss.jump3r.mp3.*` 与 `de.sciss.jump3r.mpg.*` 类，排除依赖桌面 `javax.sound.sampled` 的 `de/sciss/jump3r/lowlevel/*` 包装类，以兼容 Android 9 及以上环境。`Mp3Encoder.java` 为本工程新增的轻量封装并负责写入 UTF-16LE ID3v2.3 标签头。

## 仅供研究的项目

[Listen 1 Mobile](https://github.com/listen1/listen1_mobile/blob/01ddf8ba1f39fda44320e777f39c83861a0a8dd2/LICENSE) 和 [Listen 1 浏览器扩展](https://github.com/listen1/listen1_chrome_extension) 的许可证为 MIT。[LX Music Mobile](https://github.com/lyswhut/lx-music-mobile) 为 Apache-2.0。[网易云清单导出项目](https://github.com/LwhJesse/Netease-Playlist-Exporter) 为 MIT。实际查阅的文件和版本见移植报告。后续如果复制代码，需重新核对相应提交的 LICENSE、NOTICE 以及依赖，保留适用声明。代码授权与平台曲库许可分别处理。

## 数据流

0.2.0 起应用申请 INTERNET、前台服务与通知权限，仍然没有广告或分析 SDK。用户主动发起歌单下载时，歌单链接与可选的 `MUSIC_U` Cookie 只发送给 `music.163.com` 接口；音频从网易云 CDN（`*.music.126.net`）下载，不向 CDN 发送 Cookie。Cookie 只保存在当前进程内存和 Intent 中，不写入 SharedPreferences。NCM 解密完全在本机进行，不上传文件。授权读取的文档 URI、曲目数据、队列、音质偏好、收藏与下载结果保存在应用私有存储，下载文件写入用户选择的 SAF 文件夹。封面缓存位于内存。系统文件选择器可能显示用户自己配置的第三方文档提供方。若只想使用本机，请选择手机内部存储或外接硬盘。卸载会移除应用内数据和授予该包的文档权限，已经复制到其他目录的文件保留。
