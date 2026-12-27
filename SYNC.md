# 同步与接手记录

更新于 2026-12-27　·　Android 0.1.2　·　主分支 main

**接手入口**　[工程交接](docs/HANDOFF.md)　[验证报告](docs/QA.md)　[策划书](docs/PLAN.md)　[移植研究](docs/PORTING.md)　[清单样例](examples/README.md)　[素材与隐私](NOTICES.md)

## 这一版的状态

| 项目 | 现状 |
| --- | --- |
| 仓库 | lishangyin2008/shangyin_music，私有。主分支保留本代代码、图稿、动效、样例和脚本 |
| 主包 | [从 README 下载](README.md) · Flow-0.1.2.apk，studio.flow.music，versionCode 3，Android 9 起，测试签名。文件摘要见验证报告 |
| 产品形态 | 竖屏原生 Java + Android Canvas，前台媒体服务。离线可用，不用登录，不调用 QQ 音乐或网易云客户端 |
| 音乐 | 四段原创试听、系统文件选择、混合队列、最近播放、收藏、音质偏好、本地文件候选重试 |
| 资料库 | 网易云和 QQ 音乐两份 CSV 的来源筛选与本地搜索，同一录音保留一份收藏。仅清单项目不能播放 |
| 设备 | 选取目录后原样复制已导入的 MP3，跳过目标同名文件，不转码。真实 OTG 设备待测 |
| 尚未交付 | 在线曲库、双账号鉴权、在线自动切源、歌单网址导入、一键下载、真实设备无损输出验证、正式签名 |

## 关键提交

| 提交 | 作用 |
| --- | --- |
| [417a35e](https://github.com/lishangyin2008/shangyin_music/commit/417a35ecca4436ff45e7cb3723791db24062c843) | 封面、试听曲、可复用界面和预览 |
| [a5dab0a](https://github.com/lishangyin2008/shangyin_music/commit/a5dab0aa01be0d35138868d7db88e2cfbdbd5e45) | Android 工程与本地数据 |
| [c4b2307](https://github.com/lishangyin2008/shangyin_music/commit/c4b23079242050a57a0888edee172875e02cf4c0) | 手势、播放与系统接入 |
| [907363d](https://github.com/lishangyin2008/shangyin_music/commit/907363db0b960c02d252ae5148e2939a8532e1e3) | 0.1.1 的卡片添加、搜索与回归用例 |
| [189d3a4](https://github.com/lishangyin2008/shangyin_music/commit/189d3a4dbc79b73ba010f9c7613bbf495014bd1c) | **0.1.2 安装包源码基线**，修正系统安全区并增强测试 |
| [4755e82](https://github.com/lishangyin2008/shangyin_music/commit/4755e82c9cffdd384a8adb90f438b12c2ceb65f2) | 交接、策划、开源调研、来源声明与预览视频 |

## 最近一次回归

通过了 272 项逻辑与版式断言。Android 9 模拟器已完成 0.1.1 到 0.1.2 的覆盖安装、系统避让、滑卡后打开播放、进度推进、媒体暂停键和暂停后切到下一首的验证。Android 11 软件模拟器包管理服务异常，未计入通过项。测试环境没有真机声音、耳机或 OTG 回放结论。

## 当前优先级

1. 在测试手机上先装本次包。复核顶部和底部避让、卡片切换、全屏播放、锁屏控件。使用空测试目录完成 OTG 小批量写入和硬件回放。
2. 先给收藏和资料库加备份恢复，再安排签名托管与数据迁移。当前包的签名私钥不在 Git 内。不要让用户卸载唯一保存收藏的版本。
3. 接入合法的开发者资料后逐家验证。最先测试 A → B → A 跨曲播放，下一步才验证同曲多来源。未开通的能力继续清晰标示，不用试听替代完整播放。
4. 如果平台准备条件尚未具备，继续优化批量进度、撤销导入、关联修正、系统无障碍和本地歌词。保留现有点击和滑动语义。

## 交接时可直接使用的说明

> 从 main 读取 README、SYNC、docs/QA 和 docs/HANDOFF。保持首页叠卡独立于播放队列和固定底栏。复现两份 CSV 导入后 6 条合成 5 条的用例，确认爱心不丢。先保护现有数据，再迭代。每次交付分别记录已实测、仅设计和未验证部分。不要把账号、私钥或个人媒体放进 Git。

## 每轮同步

- 每次提交都要保留 README 顶部的 APK 直链和备用文件页。应用更新时一并提交对应安装包，纯文档修改沿用已验证版本。提交前运行 `python3 tools/readme_apk.py --staged`，推送后从远端核对文件。详见 [交接手册](docs/HANDOFF.md)。
- 记录原始分支、基线 SHA、目的和受影响文件。保留并核对其他人的提交。
- 运行构建、APK 检查和布局测试。改 UI 时更新预览并在模拟器或真机复测，写明设备型号和 Android 版本。
- 更新主包版本、测试包哈希、关键问题和下一步。核对文档中的相对链接和示例。普通提交后从远端读回验证。
- 此文件用于工程进度交接。应用不会把用户收藏或音乐同步到 GitHub。
