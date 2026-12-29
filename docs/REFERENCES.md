# Android 项目地址与选型记录

2026-12-29 · [设计语言](DESIGN.md) · [版本路线](ROADMAP.md)

下列为参考与候选项目清单。本轮未接入新依赖。0.13.1 仍为单一 app 模块，以 Java 和 Canvas 自绘为主。先复用现有实现，按可测量的问题引入工具。

| 方向 | 源码或文档 | 用法与取舍 |
| --- | --- | --- |
| 架构与设计系统 | [Now in Android](https://github.com/android/nowinandroid) · [模块清单](https://github.com/android/nowinandroid/blob/main/settings.gradle.kts) | 研究设计系统、数据与功能边界。先提取共享规则和可测试接口，避免整套搬入构建配置 |
| 性能 | [Android Performance Samples](https://github.com/android/performance-samples) · [JankStats](https://developer.android.com/topic/performance/jankstats) | 优先在测试工程建立 Macrobenchmark 场景，记录慢帧与页面状态。再评估 Baseline Profiles。基准工具不要打进正式包 |
| 弹簧与惯性 | [AndroidX DynamicAnimation](https://github.com/androidx/androidx/tree/androidx-main/dynamicanimation) · [弹簧动画指南](https://developer.android.com/develop/ui/views/animations/spring-animation) | 对照本地 Spring.java 的速度、响应和阻尼。局部测试播放器关闭动画，保留桌面预览能力 |
| 布局与过渡 | [ConstraintLayout / MotionLayout](https://github.com/androidx/constraintlayout) · [使用指南](https://developer.android.com/develop/ui/views/animations/motionlayout) | 研究迷你条和全屏间的关键帧、手势进度。MotionLayout 作用于 View，Canvas 内的封面和文字需要自行插值。参考样例与实际依赖版本分开核验 |
| 设置持久化 | [AndroidX DataStore](https://github.com/androidx/androidx/tree/androidx-main/datastore) · [迁移与用法](https://developer.android.com/topic/libraries/architecture/datastore) | 先把 Prefs.java 封装为统一读写入口。评估 Preferences 与 Proto、Java 互操作和依赖成本。迁移需验证旧键、缺失值、异常中断、重复启动与恢复。界面分级可先独立完成 |
| UI 试验 | [Compose](https://github.com/androidx/androidx/tree/androidx-main/compose) · [互操作](https://developer.android.com/develop/ui/compose/migrate/interoperability-apis) | 只在独立页面做对照样例，保留核心 Canvas 页面。按需选图标，避免完整扩展图标包。正式构建测 R8 和资源压缩，验证反射、导入与播放 |
| 播放引擎 | [AndroidX Media3](https://github.com/androidx/media) · [开发指南](https://developer.android.com/media/media3) | 在播放接口后独立试验 ExoPlayer 与 Session，保留现有解析、缓存与回退路径。避免双播放器、双会话或争抢音频焦点 |
| 播放器体验 | [Retro Music Player](https://github.com/RetroMusicPlayer/RetroMusicPlayer) | 研究专辑、资料库和设置的信息组织。项目为 GPL-3.0，默认仅作交互参考，独立实现，不直接复制代码与资源 |

## 评估与交接模板

1. 描述要解决的具体问题，写明现有代码能否处理。记录上游地址、选定版本、维护状态、许可证与声明义务、最低系统版本和传递依赖。使用官方发布渠道，固定已验证版本。
2. 用相同设备、签名构建类型和相同数据集比较基线与实验。记录 APK 与 DEX 增量、冷启动、帧耗时、内存、功耗及失败场景。0.13.0 正式包约 53.6 MiB，独立调试预览约 68.2 MiB，不能用两者差值推算单个库的成本。
3. 同步检查仓库脚本构建、Gradle、桌面预览、CI、发布签名与历史覆盖升级。新增 Gradle 依赖前检查 [构建脚本](../tools/build.sh) 能否打包，避免只在 IDE 中可运行。
4. 记录结论（采用、继续试验或放弃）、证据链接、移除方式和数据兼容策略。在交接文档更新实际采用情况。不得把候选项目写成已接入功能。
