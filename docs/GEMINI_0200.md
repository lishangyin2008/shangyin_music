# 商隐音乐 0.20.0 · 并行开发交接

基线 main 564a5d2，集成分支 dev/android-0200。先读 AGENTS.md 和本文。0.18.1 仍为正式版。仅提交自己的 feat 分支，小步推送并核对 SHA。不要签发或改 README 下载区。两个分支互相独立。入口均位于 app/src/main/java/studio/flow/。

## 平台任务 · feat/gemini-platforms-0200

先做酷狗，再做汽水。只改 provider/kugou/、provider/qishui/、provider/InstalledModules.java、tests 下各自命名的测试及对应模块文档。公共接口有缺口先记录，不在旧 QQ 或网易云路径添加特殊判断。

1. 实现 provider/PlatformModule，使用 Id.KUGOU 或 Id.QISHUI，字符串 ID 保留前导零。用接口声明真实可用能力。先验证 Search、Library，再做 Account 下的 Qr 或 Sms、Favorites、Lyrics。只接入获授权的 SDK/API。未获权限的能力不注册。不要把模拟响应编入正式包。
2. 在 InstalledModules.create() 的 new PlatformRegistry(...) 中传入实例。构造时不发网络请求。阻塞调用只在工作线程执行，设置超时、取消和过期处理。仅返回不透明挑战标识。禁止提交或记录手机号、验证码、二维码内容、令牌、真实歌单。持久化由宿主提供安全存储后再接通。账号切换时丢弃旧请求结果。
3. 用 tests/PlatformModuleTest.java 的 Fake 作为最小示例。bash tools/test-modules.sh 在 JDK 17 下独立验证 Java 8 接口。新增模块测试请从 PlatformModuleTest 调用或提供独立执行命令。覆盖未登录、取消、过期、空结果、重复 ID、断网。列明模拟与真机测试范围。
4. 交付能力清单和验证记录。当前注册表未连接正式页面。宿主负责账号入口、线程调度、旧模型迁移及播放授权检查。登录不代表有播放或下载权限。

## 界面任务 · feat/gemini-ui-0200

只改 SettingsPage.java、SoundPanel.java、DownloadsPage.java 和对应新增测试。按设置、音效、下载的顺序分别提交。保留 draw 参数、原 action key、命中区域与滚动裁剪约定。需要新动作时列清单交给宿主。不要改 Studio、FlowView、Main、DSP 或下载队列。

- 设置沿用分组列表，音效使用控制台，下载采用动态任务列表。深蓝黑底，银白字，20dp 页边距，分组圆角 20dp。避免整屏玻璃。D 方案平台轮播由宿主完成。
- 复用 Studio.glass、button、toggleRow、settingsRow、quickTile 及 InteractionKit.highlight、slider。可点击区域尽量至少 48dp。震动由 FlowView 统一派发，页面不直接调用振动器。减少动态效果时保留静态高光。避免绘制循环做 I/O。
- bash tools/render.sh --test-only。验证窄屏、长文本、空状态、错误重试、最后一行可见、音效旁路、减少动态效果。提交前后截图与测试记录，视觉基线变化请解释，不能简单改断言。
