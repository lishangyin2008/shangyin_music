# 素材、许可证与隐私

## 项目开源许可证（GPL-3.0）

- 经仓库所有者明确同意，**ShangyinMusic（商隐音乐 · 原 Flow）** 自本分支起采用 **GNU General Public License v3.0 (GPL-3.0)** 开源许可证，完整条款见仓库根目录 [LICENSE](LICENSE)。
- 历史说明：早期 `0.8`–`0.20.1` 阶段为私有仓库，尚未指定对外发行许可证；自合入本轮 GPL-3.0 合规文档与参考复用代码起，项目整体分发遵守 GPL-3.0 条款（包括提供完整可构建源码与保留原作者版权声明）。
- 公开仓库或对外发布前，项目所有者仍应复核名称、图标及既有内置素材的对外发行范围。

## 参考项目与复用声明

- 主要技术参考及合规复用来源：[raclen/AnhePlayer-Mobile](https://github.com/raclen/AnhePlayer-Mobile)（版本 `v2.1.35`，提交 `df8d0b7f08ca7a48d51bd33a956d45fcf5094831`，许可证 **GPL-3.0**）。逐文件复用记录、上游第三方声明（含 `kugou-api-MIT.txt`）及刻意排除的非官方凭据/协议说明见 [docs/THIRD_PARTY_ANHE.md](docs/THIRD_PARTY_ANHE.md)。
- 保留原第三方版权声明（酷狗协议字段约定参考来源，见 `AnhePlayer-Mobile` 的 `app/src/main/assets/licenses/kugou-api-MIT.txt`）：

~~~
MIT License

Copyright (c) 2023 MakcRe

The Kugou request signing and encryption protocol adapter in this application references the MIT-licensed KuGouMusicApi modules distributed with MoeKoeMusic-Mobile.

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
~~~

## 依赖兼容性审查清单

| 组件 / 文件 | 上游来源与版本 | 许可证 | 与 GPL-3.0 兼容性 | 说明 |
| --- | --- | --- | --- | --- |
| 本项目主体代码（Android） | `lishangyin2008/shangyin_music` | GPL-3.0 | — | 纯 Java 8，零 AndroidX / Kotlin / OkHttp / Compose 运行时依赖 |
| `AnhePlayer-Mobile` 合规复用设计/解析逻辑 | `raclen/AnhePlayer-Mobile@df8d0b7f`（`v2.1.35`） | GPL-3.0 | 兼容（同为 GPL-3.0） | 仅移植纯 Java 响应解析、分页校验、排序与错误分类，未移植播放器或原生库 |
| `app/libs/jump3r-1.0.5.jar` | Maven Central `de.sciss:jump3r:1.0.5`（[Sciss/jump3r](https://github.com/Sciss/jump3r)） | LGPL | 兼容（LGPL 可并入 GPL-3.0） | SHA-256 `89a5894eee514f9e86a61f01d59b2665af6eddcc25b01accc86514bae16f0054`；打包 `d8` 时排除 `de/sciss/jump3r/lowlevel/*` |
| Gradle Wrapper | [Gradle v8.9.0](https://github.com/gradle/gradle/tree/v8.9.0/gradle/wrapper) | Apache-2.0 | 兼容（Apache-2.0 与 GPL-3.0 兼容） | JAR SHA-256 `498495120a03b9a6ab5d155f5de3c8f0d986a449153702fb80fc80e134484f17` |
| 历史文件 `Ncm.java`（构建已排除） | `taurusxin/ncmdump` / `qaralotte` | MIT | 兼容（MIT 可并入 GPL-3.0） | `app/build.gradle` 与 `tools/build.sh` 均已排除，不进入安装包 |
| Android 系统 SDK / 字体 | Android SDK 35 / 系统字体 | Android SDK 条款 / 系统组件 | 系统环境提供，不随应用分发 | 桌面预览使用本机 `Noto Sans CJK SC`，不随 APK 分发 |

## 项目素材与安全声明

- `covers.png` 是为本项目创作的四格封面图。`s0.mp3` 至 `s3.mp3` 是原创器乐试听，由 Sound 生成，经过响度整理、淡出和 MP3 编码。四个标题与 Shangyin Studio 为本地演示命名。音频没有取自任何第三方音乐平台。
- 本仓库没有保存参考截图、用户文件、真实歌单、登录令牌、第三方应用私有 `client_key` / 签名密钥或正式签名私钥。

## 历史源码声明

0.8 起的发布包不包含受保护缓存解密模块。仓库中旧版独立文件保留原 MIT 声明。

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

## 可构建源码说明（GPL-3.0 对应源码）

本仓库包含构建独立预览 APK 与运行全部纯 Java 回归测试所需的完整源码，不依赖任何私有服务端或签名私钥：

- 环境要求：JDK 17 或 21、Android SDK Platform 35、Build Tools 35.0.0（云编译由 `.github/workflows/build.yml` 自动安装）。
- 平台模块独立验证：`bash tools/test-modules.sh`（纯 Java 8，`javac --release 8` 或 `ECJ`）。
- 全量桌面逻辑回归与预览：`bash tools/render.sh --test-only`（或 `bash tools/render.sh 2`）。
- 构建未签名 / 临时预览 APK：`bash tools/build.sh --unsigned` 或 `bash tools/build.sh`（使用本机临时调试证书生成隔离预览包，不接触正式发布证书）。
- 正式签名由仓库所有者在受保护环境中执行，详见 `docs/HANDOFF.md`。

## 数据流

普通本地音频、LRC、导出与备份由 Android 系统文件选择器授权。曲目、收藏及会话状态写入本机 SQLite，下载队列与偏好另存。新平台模块会话存储接口（`AndroidPlatformSessionStore`）使用 Android Keystore `AES/GCM/NoPadding`（独立密钥别名 `shangyin_platform_session_v1`）加密保存于私有 `SharedPreferences`，永不写日志、不传给第三方服务器；切换账号或退出登录立即递增 `accountScope` / `epoch` 并清除旧缓存与持久化凭据。导出的 JSON 不含账号令牌或音频本体。设备复制只向用户选定的目录写入文件。失败重试可能需要重新授权，未完成的临时文件可能留在目标目录。

搜索、账号操作、外部歌单、网络封面或歌词、播放和获准的下载可能向来源平台及内容分发服务发出请求。请仅使用有相应权限的账号和普通音频文件。开启「仅本地离线」会停止发起新的自动检索和播放请求，已发送的请求无法撤回。离线模式不打开登录页，用户单独在浏览器打开 GitHub 更新页仍会联网。推荐和个人歌单使用已绑定账号。听歌时长按本地日期保存，专辑架偏好、歌词与离线音频留在应用私有目录。USB 输出请求使用修改音频设置权限。

安装包使用项目发布者自行管理的应用签名。证书指纹仅用于核对版本来源。仓库、示例和发布包中不含正式签名私钥及其口令。

### 0.8.3 预读与临时数据

允许联网且顺序播放时，播放器会按当前队列预读下一首的封面和歌词。切到「仅本地离线」会停止在线请求。歌单详情复用限于当前账号会话的内存，账号变化或手动刷新后不再沿用。已保存的本地曲库、收藏、听歌时长和主动缓存的音频继续保留。
