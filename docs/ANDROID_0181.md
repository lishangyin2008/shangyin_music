# 0.18.1 / 40 · 音乐日历与原生媒体面板

正式下载现为 0.18.1 / 40；正式包与预览包的沙箱独立。以下保留候选验收历史。

## 如何试用

- 在桌面长按空白区域，打开小组件选择器，添加「音乐日历」。长按拖动边缘调整尺寸。系统按可用空间选布局，2×2、4×2、4×4 是参考格数，实际由启动器网格和内边距决定。
- 紧凑卡显示本月累计和已听天数。至少 236×110 dp 时展示周一起始的月历，颜色深浅沿用应用内每日汇总分档，今天有描边。至少 252×248 dp 时另显示今日时长与最近七天相对趋势，右端为今天。没有数据时为零，不推算缺失记录。
- 任意一处轻触进入原有听歌日历。桌面会展示这些聚合数据，移除小组件即可停止展示。没有播放控制、歌曲名、账号信息或壁纸读取，也不会启用逐曲日志。预览不会读取正式版的收听数据。
- 进入首页播放内置试听，下拉系统媒体面板，依次试暂停、拖动、继续、前后切歌，再熄屏试媒体键。核对声音、封面和进度。厂商决定面板样式、可见位置和动作布局。

## 系统约束

- [自适应布局](https://developer.android.com/develop/ui/views/appwidgets/layouts)和[更新策略](https://developer.android.com/develop/ui/views/appwidgets/advanced)使用原生 RemoteViews。API 31 起提供三个尺寸选项，旧系统按横竖屏选项响应调整。按实例去重，播放中最多每五分钟检查一次，暂停或停止补查。换日、调时和宿主定期更新重算。省电或系统广播延迟时，午夜更新可能延后。
- [AppWidgetManager](https://developer.android.com/reference/android/appwidget/AppWidgetManager) 的位图预算按屏幕宽 × 高 × 4 × 1.5 字节核对。卡片使用原生文字、矢量和 XML，不通过 RemoteViews 传 bitmap 或 Icon。玻璃是透明高光和局部文字阴影，无法保证真实折射或各种壁纸的对比度。
- [系统媒体控制](https://developer.android.com/media/implement/surfaces/mobile)使用 MediaSession 和 MediaStyle，Android 13 起重视 PlaybackState。按[通知授权说明](https://developer.android.com/develop/ui/views/notifications/notification-permission)处理媒体会话豁免。遵守 [Android 12 后台启动限制](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)和 [Android 15 音频焦点要求](https://developer.android.com/media/optimize/audio-focus)，前台提升失败时不获取焦点。不增加悬浮窗、无障碍或其他系统权限。

## 构建和签发交接

使用 JDK 21、Android SDK 35、Build Tools 35.0.0。在干净检出中执行以下命令。后两项分别需要独立空白 API 28、35 模拟器。测试宿主仅在模拟器中临时绑定预览包的小组件。

```sh
bash tools/render.sh --test-only
bash tools/build.sh
bash tools/check-apk.sh out/android/Flow.apk
bash tools/rebuild-0160.sh --rc-0181
bash tools/test-0181-gate.sh
GITHUB_REF_NAME=feat/android-0181-system-media bash tools/smoke-api28.sh
GITHUB_REF_NAME=feat/android-0181-system-media bash tools/smoke-glass.sh
```

- out/android/Flow.apk 使用独立预览包名 studio.flow.music.preview01811 和临时调试签名。不同运行的预览签名可能不一致。
- out/Flow-0.18.1-unsigned.apk 为 studio.flow.music / 40，须与独立 git archive 重建逐字节一致。等待用户发布授权，再由原证书持有人在安全环境签发。
- 签发后在空白 API 28 模拟器执行 `bash tools/smoke-api28.sh --upgrade-0181 /absolute/path/Flow-0.18.1.apk`。脚本核对 39 原包摘要、40 的包名版本、证书、非签名载荷，覆盖安装后核对安装字节、身份、重启收藏及第二首播放。候选 CI 的历史升级只到 39。
- 放行后在独立发布工作树执行 `python3 tools/prepare-0147.py --rc-0181 --stage-release`，放入已验证签名 APK，执行 `python3 tools/readme_apk.py --update`，将 README 与安装包一同暂存后执行 `python3 tools/readme_apk.py --staged`，复核签发分支 CI、main 基线与无并发发布后再合并。未授权前保持正式下载不变。

## 2027-01-01 候选验收

源码 [a2b15c8](https://github.com/lishangyin2008/shangyin_music/commit/a2b15c873c7dcd92fd5c60e846803530c9ad0b86) 的 [GitHub Actions 53101959099](https://github.com/lishangyin2008/shangyin_music/actions/runs/53101959099) 三项通过。

| 任务 | 实际证据 |
| --- | --- |
| [build](https://github.com/lishangyin2008/shangyin_music/actions/runs/53101959099/job/164436748340) | 1,524 项基础断言，另含进度、480 个月、闰日午夜跨月和周趋势边界测试。独立开发包 0.18.1-dev1 / 40 |
| [Android 9](https://github.com/lishangyin2008/shangyin_music/actions/runs/53101959099/job/164436748602) | 三实例、空态、宿主缩放、重启后原 ID 恢复、统计页点按。通过通知动作暂停。历史正式包覆盖链到 39，安装身份、收藏重启和第二首通过 |
| [Android 15](https://github.com/lishangyin2008/shangyin_music/actions/runs/53101959099/job/164436748764) | 同一组小组件回归。未授予通知运行时权限，实际点击系统面板暂停。验证拒绝旧包、独立预览、未签名及缺失文件 |

两套模拟器均从首页点按播放，核对前台服务、通知和会话关联、标题歌手、专辑、换封面、暂停后定位 11 秒、旧按钮幂等、熄屏下一首和耳机按键事件、停止后会话停用及通知移除。原有回归仍运行。模拟器未设置安全锁屏。

小组件在 Android AppWidgetHost 中真实绑定，按 156×134、348×150、348×316 dp 检查，标准卡通过宿主改至 126×104 再恢复。用两套合成背景及 11 月六行样例检查可见文本无截断。统计页是实际系统日期下另写入的 90 分钟合成数据。截图见 api28-check 与 glass-check 里的 calendar-*.png、system-*.png。仍待实机确认启动器选择器与手动拖拽、极亮壁纸对比度、待机跨日刷新、三星 Android 17 / One UI、Now Bar、AOD、旧 Xperia、带安全锁屏及实体蓝牙耳机。无 39→40 签发结论。

| 文件 | 字节 | SHA-256 |
| --- | ---: | --- |
| [flow-build](https://github.com/lishangyin2008/shangyin_music/actions/runs/53101959099/artifacts/18385874018) 中 out/android/Flow.apk | 9005565 | `b4e4b65af0de4d2d457a91f496f5e4be6e0c1d1b8c4d1efb0afc7c979f7b9d07` |
| [api28-check](https://github.com/lishangyin2008/shangyin_music/actions/runs/53101959099/artifacts/18386933144) 中 Flow-0.18.1-unsigned.apk | 8993914 | `5bd97ab9ef945621255292c79f9420de8800f98ce0e5d2736c1025dfbef2bcea` |

两个模拟器任务中分别与独立 git archive 重建逐字节一致，候选摘要相同。三任务的预览签名前摘要均为 `35a16207069e173feddd16754935a0c93b33493c52a6407e1da0cf6a84b47e6e`。预览和正式候选的包名与版本印记不同，不能互作同签名升级依据。

## 2027-01-01 · 0.18.1 / 40 正式发布

已按用户 15:13 明确指示「别测了，直接推main」将原签名发布提交 c6ff276 快进至 main。签名覆盖升级 [53103765830 / API 28](https://github.com/lishangyin2008/shangyin_music/actions/runs/53103765830/job/164442291453) 验证 39→40 同包名、同证书、安装字节、收藏重启及第二首播放全部通过；build 成功。此前候选三项 CI 通过；签发 CI 的 Android 15 一起听历史对齐偶发超时（300 ms），单项已重跑，用户要求不等待结果，因此未宣称签发 CI 三项全绿。实际 One UI 玻璃、实体耳机、安全锁屏与 AOD 待真机验证。正式下载 Flow-0.18.1.apk；原包名 studio.flow.music / 40；SHA-256 `79f61185eb819b45f3c27b0ef6c452144d6254788e09b7e0c301de172daebda4`。本轮到此停止，不继续开发。

