# 构建与版本交付

## Android

环境：JDK 17 或 21、Android SDK Platform 35、Build Tools 35.0.0、bash、zip/unzip、Python 3（下载入口检查）。桌面逻辑回归需要 CJK 字体，动效预览另需 FFmpeg。

```sh
export ANDROID_SDK_ROOT=/path/to/android-sdk
bash tools/render.sh --test-only
bash tools/build.sh --unsigned       # 正式包名的未签名内容
bash tools/build.sh                  # 独立预览，使用本地临时证书
```

其他构建方式见 [Gradle 配置](../app/build.gradle)；[工作流](../.github/workflows/build.yml)记录 Android SDK 和完整 CI 环境。测试使用原创或获授权的样例，正式签名私钥和密码不属于公开构建输入，用户可使用自行管理的测试证书构建并验证修改版。使用 Android 签名不同的修改版不能直接覆盖安装官方同包名安装包；可采用独立预览包。

MP3 依赖的对应源码和 Maven 构建描述见 [third_party/jump3r](../third_party/jump3r/README.md)，第三方声明见 [NOTICES.md](../NOTICES.md)。Gradle Wrapper 的原许可证保留在 [gradle/WRAPPER-LICENSE.txt](../gradle/WRAPPER-LICENSE.txt)。Android 系统 SDK、设备工具链从官方渠道获取。

## 正式版本记录

- 0.21.0 / versionCode 43，Android 9 及以上，包名 studio.flow.music。
- 对应正式源码提交：[adc2735](https://github.com/lishangyin2008/shangyin_music/commit/adc273560513e6289233f11d6adce989ed57e648)；后续只读验证记录：[e087af5](https://github.com/lishangyin2008/shangyin_music/commit/e087af56fbc5f9c7f359d8313eddcfdc8e6f66bb)。
- 签名 APK：[Flow-0.21.0.apk](../downloads/Flow-0.21.0.apk)；SHA-256：`0a938892ad409b5a5be97ce734ff40ec0a6597707e02e40633e709d7baa768ca`。
- 证书 SHA-256：`21fa87e551fcf500c77ea680f8758d1e108211fdedf8f79a4081b9d0b52466f1`；[构建验证](https://github.com/lishangyin2008/shangyin_music/actions/runs/53288689375)。
- 保留 Git 历史、[原 APK 加入记录](RELEASE_HISTORY.md)及 [CHANGELOG](../CHANGELOG.md)、[SYNC](../SYNC.md)、[HANDOFF](HANDOFF.md)。发布后不改写历史提交或伪造时间、签名、作者；未来发布对应版本标签和 GitHub Release，记录提交、日期、文件哈希和验证结果。签名提交或标签在维护者配置独立签名密钥后启用。
- 发布包与 README 的下载块按既有 `tools/readme_apk.py` 同步核对。纯文档变更不重签发、不修改安装包和版本号。

## 合规与安全

构建和发布时保留 [LICENSE](../LICENSE)、[COPYRIGHT](../COPYRIGHT.md) 与第三方原始许可，提供对应源代码及必要的构建脚本；不将正式签名密钥、口令、个人账号凭据、用户歌单或未取得许可的素材加入仓库。新依赖单独核对来源、版权及分发条件。
