# 商隐音乐 2.0 远期方向参考（路线 C · 非当前必走）

本文记录 2026-12-29 讨论的 **路线 C（全新 2.0 模块化架构）** 作为未来可选发展方向。当前正式版已选定 **路线 B**（在现有包名、签名、数据层与双平台适配器基础上渐进引入 **Jetpack Compose + Media3**，先交付模糊真实封面背景、独立唱片页、独立专辑架一级页、顶栏搜索与可拆卸模块化首页）。

> 本规划仅作远期参考，**不强制执行**；若路线 B 在 S23 Ultra 真机体验、性能与扩展性上已完全满足日常需求，可长期沿路线 B 演进。

## 若未来决定启动路线 C，可参考的架构方向

1. **参考开源项目**
   - **`ShuiGongYU/Melodia`**（Kotlin Multiplatform / Compose）：跨平台（Android / Windows / macOS / Linux）统一界面、同时兼容网易云 / QQ 音乐 / 酷狗与逐字滚动歌词。
   - **`cosmictaserdev-creator/Convx`**（GPL v3 · Compose / Media3）：Liquid Glass 折射材质、Cupertino 控制手感与动态封面氛围层。
   - **`mardous/BoomingMusic`**（GPL v3 · Compose / Media3）：15 段均衡、AutoEq 耳机校准数据库、ReplayGain 与完整音频处理管线。
   - **`cyberlog69/MoodTunes`**（Compose / Media3）：实时 FFT 频谱可视化与 Hi-Res 音频处理体验。
   - **`Hotsteel2901/qmdl-android`**（Compose / Media3）：QQ 音乐扫码登录与下载任务管理参考。
   - **`AmanRajAryan/Lyricify`**（Android）：TTML / ELRC 逐字歌词与原生模糊渲染层。

2. **关键设计原则**
   - 严格区分许可证边界：`Convx`、`BoomingMusic`、`Rhythm` 为 GPL v3；若未来需闭源或公开分发，只借鉴交互与数学设计，不直接复制源码。
   - 保留现有 `studio.flow.music` 包名与发布证书、`schema 2` JSON 备份格式、`UID` 曲目身份模型，确保所有老用户红心、自建歌单、专辑收藏与听歌记录可无损迁移。
   - 分拆模块：`core-model`（纯 Kotlin 曲目/歌单/备份）、`core-audio`（Media3 + 跨平台音源解析 + 自定义 `AudioProcessor`）、`provider-netease` / `provider-qq` / `provider-subsonic`（可选对接 Navidrome 家庭 NAS）、`ui-design`（统一玻璃与动效令牌）、`app-android` / `app-desktop`。

3. **前置评估条件**
   - 路线 B 的 Compose + Media3 在 S23 Ultra 上已稳定运行且验证了双平台真实接口与音频路由。
   - 明确需要把 Windows / macOS 桌面端和 Android 端合并为同一套 Kotlin Multiplatform UI 代码库时，再考虑投入路线 C。
