# 素材、许可证与隐私

## 项目和素材

- 商隐音乐（原 Flow）的项目自有软件源码采用 [GPL-3.0](LICENSE)，以本次许可文档提交为起点。原创项目署名为商隐工作室（Shangyin Studio），许可范围见 [COPYRIGHT.md](COPYRIGHT.md)，贡献见 [CONTRIBUTORS.md](CONTRIBUTORS.md)。第三方许可原样保留。
- covers.png 是为本项目创作的四格封面图。s0.mp3 至 s3.mp3 是原创器乐试听，由 Sound 生成，经过响度整理、淡出和 MP3 编码。四个标题与 Shangyin Studio 为本地演示命名。音频没有取自任何第三方音乐平台。
- 仓库不得提交私人参考截图、用户文件、真实歌单、登录令牌或签名私钥；现有公开演示与渲染预览应保持样例数据。Android 使用系统字体。桌面预览依赖本机安装的 Noto Sans CJK SC，字体文件不随应用分发。
- Gradle Wrapper 取自 [Gradle v8.9.0](https://github.com/gradle/gradle/tree/v8.9.0/gradle/wrapper)，遵循 [Apache License 2.0](https://github.com/gradle/gradle/blob/v8.9.0/LICENSE)。Wrapper JAR 的 SHA-256 为 498495120a03b9a6ab5d155f5de3c8f0d986a449153702fb80fc80e134484f17。

## 历史源码声明

0.8 的发布包不包含受保护缓存解密模块。仓库中旧版独立文件保留原 MIT 声明。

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

- `app/libs/jump3r-1.0.5.jar` 取自 Maven Central 官方构件 `de.sciss:jump3r:1.0.5`（原始 JAR 未做任何修改，SHA-256 `89a5894eee514f9e86a61f01d59b2665af6eddcc25b01accc86514bae16f0054`），上游项目为 [Sciss/jump3r](https://github.com/Sciss/jump3r)（LAME 的纯 Java 移植），Maven 构件声明 **LGPL-2.1 或更新版本**，对应的源文件和版权头均保留。见 [对应源码、构建描述和许可证](third_party/jump3r/README.md)。
- 命令行构建脚本 `tools/build.sh` 在打包 `d8` 时仅纳入纯 Java 核心 `de.sciss.jump3r.mp3.*` 与 `de.sciss.jump3r.mpg.*` 类，排除依赖桌面 `javax.sound.sampled` 的 `de/sciss/jump3r/lowlevel/*` 包装类，以兼容 Android 9 及以上环境。`Mp3Encoder.java` 为本工程新增的轻量封装并负责写入 UTF-16LE ID3v2.3 标签头。

## 数据流

普通本地音频、LRC、导出与备份由 Android 系统文件选择器授权。曲目、收藏及会话状态写入本机 SQLite，下载队列与偏好另存。导出的 JSON 不含账号令牌或音频本体。设备复制只向用户选定的目录写入文件。失败重试可能需要重新授权，未完成的临时文件可能留在目标目录。

搜索、账号操作、外部歌单、网络封面或歌词、播放和获准的下载可能向来源平台及内容分发服务发出请求。请仅使用有相应权限的账号和普通音频文件。开启「仅本地离线」会停止发起新的自动检索和播放请求，已发送的请求无法撤回。离线模式不打开登录页，用户单独在浏览器打开 GitHub 更新页仍会联网。推荐和个人歌单使用已绑定账号。听歌时长按本地日期保存，专辑架偏好、歌词与离线音频留在应用私有目录。USB 输出请求使用修改音频设置权限。

安装包使用项目发布者自行管理的应用签名。证书指纹仅用于核对版本来源。正式签名私钥及口令不得提交到仓库、示例或发布包。

### 0.8.3 预读与临时数据

允许联网且顺序播放时，播放器会按当前队列预读下一首的封面和歌词。切到「仅本地离线」会停止在线请求。歌单详情复用限于当前账号会话的内存，账号变化或手动刷新后不再沿用。已保存的本地曲库、收藏、听歌时长和主动缓存的音频继续保留。

## 参考与后续接入

[参考项目清单](docs/REFERENCES.md)区分设计参考和实际依赖。AnhePlayer-Mobile v2.1.35（GPL-3.0）的解析能力在独立实验分支研究，尚未合入 0.21.0 主分支，不将其写为当前正式版组成。若合入，必须将实际复用范围、上游版权与许可清单同步至正式主分支。

[构建及源码对应关系](docs/BUILD.md)记录当前正式 APK 与源码。
