# 流音项目的交付约定

**Android 接手先读 · 2026-12-29**　[设计语言与唱片架约定](docs/DESIGN.md) · [0.14 至 1.0 路线](docs/ROADMAP.md) · [参考项目与选型](docs/REFERENCES.md)。本轮只记录规划，未实施。保留 0.13.1 唱片架中间选中、两侧露出和原动画，未来点封面直接抽出，移除重复按钮。执行前核对最新用户指示、远端基线与实际任务范围。

每次提交都在 README 顶部保留当前 Android 安装包的直接下载链接和备用文件页。仓库已公开，维护 GPL-3.0 与第三方许可证声明；不提交个人资料、账号凭据、签名私钥或无授权素材。完整历史说明放在 CHANGELOG.md，保持 README 精简。

- 应用版本更新时，先构建并验证带签名的安装包，运行 `python3 tools/readme_apk.py --update`。把对应的 downloads/Flow-版本号.apk 与 README.md 在同一次提交中同步。
- 纯文档等不影响安装包的改动沿用已验证的包和链接。不要提交签名密钥或带临时令牌的下载地址。
- 暂存后运行 `python3 tools/readme_apk.py --staged`。推送后从 GitHub 读回 README 和 APK，核对链接、版本和文件内容。

## 当前 Android 协作范围

- Windows 暂停开发。原有 Windows 分工保留到恢复时。Gemini Antigravity 本轮从 `feat/gemini-android-098` 向 `dev/android-098` 提交 Android 下载队列界面和测试。具体边界见 [阶段交接](docs/ANDROID_STAGE.md)。
- Codex 负责其余 Android 模块、集成审查和正式签发。协作分支不更新版本、正式安装包或 README 下载区。未经明确安排，不把 `pc/gemini` 合入 Android。

## Windows 恢复后沿用的分工

- Codex 维护 Android、安卓测试和安卓发布，向 PC 端提供交互、设计和数据格式参考。PC 客户端由 Gemini 负责，Codex 不修改 `desktop/`。
- Gemini 的工作分支为 `pc/gemini`，接手前阅读 [GEMINI.md](https://github.com/lishangyin2008/shangyin_music/blob/pc/gemini/GEMINI.md)。PC 开发保持 Android 源码、安装包、签名配置和 README 顶部下载区不变。
- 共享数据格式的变更先用合成样例说明兼容性和测试结果，再分别实现。不得提交真实账号令牌、个人歌单和密钥。
