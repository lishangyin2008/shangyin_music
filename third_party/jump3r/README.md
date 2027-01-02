# jump3r 1.0.5 对应源码

项目使用 Maven Central 发布的 `de.sciss:jump3r:1.0.5` 原始 JAR（位于 `app/libs/jump3r-1.0.5.jar`，SHA-256 `89a5894eee514f9e86a61f01d59b2665af6eddcc25b01accc86514bae16f0054`）。Maven POM 声明 LGPL v2.1+，源码内各原作者版权及许可声明保持不变。

- [上游项目](https://git.iem.at/sciss/jump3r) · [Maven Central 发布](https://central.sonatype.com/artifact/de.sciss/jump3r/1.0.5)
- [1.0.5 对应源码 JAR](jump3r-1.0.5-sources.jar)（从 Maven Central 原样获得，SHA-256 `bbd353fcb01d6192b7faf00939cbb4f65e31c6911de4972007af0dd9775614e9`）
- [1.0.5 原 POM](jump3r-1.0.5.pom) · [LGPL-2.1 文本](LICENSE-LGPL-2.1.txt)

本项目未修改原始 jump3r JAR；Android 构建只使用其纯 Java MP3/MPG 核心，去掉不适合 Android 的桌面 lowlevel 包装类，详见 [tools/build.sh](../../tools/build.sh)。源文件可从 sources.jar 解压；按上游版本和 Maven POM 重建，替换 `app/libs/jump3r-1.0.5.jar` 后可使用本项目的公开 Android 构建流程重新生成修改版。正式私钥不用于社区构建。
