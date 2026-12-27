# 流音项目的交付约定

每次提交都在 README 顶部保留当前 Android 安装包的直接下载链接和备用文件页。保持仓库私有。

- 应用版本更新时，先构建并验证带签名的安装包，运行 `python3 tools/readme_apk.py --update`。把对应的 downloads/Flow-版本号.apk 与 README.md 在同一次提交中同步。
- 纯文档等不影响安装包的改动沿用已验证的包和链接。不要提交签名密钥或带临时令牌的下载地址。
- 暂存后运行 `python3 tools/readme_apk.py --staged`。推送后从 GitHub 读回 README 和 APK，核对链接、版本和文件内容。
