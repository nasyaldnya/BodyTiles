<p align="center"><img src="docs/images/icon.png" width="96" alt="GWidgets"></p>
<h1 align="center">GWidgets</h1>
<p align="center">由你亲手设计的 Android 小组件，展示 Garmin 手表的数据。</p>

<p align="center">

[English](README.md) · [العربية](README.ar.md) · **简体中文** · [日本語](README.ja.md)

</p>

<p align="center">
<picture>
<source media="(prefers-color-scheme: dark)" srcset="docs/images/zh/widgets-dark.png">
<img src="docs/images/zh/widgets-light.png" width="760" alt="八个 GWidgets 小组件">
</picture>
</p>

GWidgets 使用你自己的个人 API 密钥从 Garmin Connect 读取数据，并显示在主屏幕和由你排列的页面上。一切都在你的手机上运行。图片中均为演示数据。

## 功能

<p align="center"><img src="docs/images/zh/today.png" width="19%" alt="“今天”页面">
<img src="docs/images/zh/workout.png" width="19%" alt="运动页面">
<img src="docs/images/zh/stress.png" width="19%" alt="压力历史">
<img src="docs/images/zh/picker.png" width="19%" alt="选择小组件显示的内容">
<img src="docs/images/zh/studio.png" width="19%" alt="小组件工作室"></p>

- **小组件会先问你。** 添加时，可从你的实际数据中选择要显示的内容：能量、血氧、心率、睡眠等，之后随时可以更改。
- **属于你的页面。** 每项数据都是一张卡片，可以拖动、调整大小、移除和恢复。点按卡片即可查看历史。
- **自由编辑器。** 8×8 网格、十二种形状，浅色和深色模式可分别配色。
- **颜色有含义。** 压力、能量、睡眠得分和 HRV 按水平变色，旁边始终标注水平名称。
- **图形化的运动详情。** 心率区间、训练效果、配速、分段和训练计划。
- **完全本地。** 手机直接与 Garmin 通信，没有服务器、账号、广告或统计。
- **可分享的设计。** 设计导出为 JSON 文件，包含布局、颜色和你输入的文字，绝不包含数据或密钥。
- **四种语言。** 简体中文、英语、阿拉伯语和日语，支持公制和英制单位。

## 开始使用

1. 从最新版本[下载 APK](https://github.com/nasyaldnya/Gwidgets/releases/latest)，在 Android 12 或更高版本上安装，先用演示数据体验。也可以[自行构建](CONTRIBUTING.md)（英文）。
2. 打开 [Garmin 密钥设置](https://connect.garmin.com/app/settings/personalApiToken)，选择 Create Key，并立即复制密钥：它只显示一次。密钥仅供个人使用，请勿分享。
3. 在“连接 Garmin”中粘贴密钥并选择有效期。到期前一周，应用会提醒你。

## 当前状态

已用真实的 Garmin 账号测试过连接。0.3.0 新增的数据仅用模拟响应测试过；应用在 Android 16 模拟器上运行过，尚未在所有支持的版本上测试。Garmin 尚未确认个人密钥能否用于他人开发的应用，创建密钥时请阅读其显示的条款。详见[计划](docs/IMPLEMENTATION_PLAN.ar.md)（阿拉伯语）。

[隐私](PRIVACY.md)（英文） · [构建与贡献](CONTRIBUTING.md)（英文） · [第三方声明](THIRD_PARTY_NOTICES.md)（英文） · [Apache-2.0 许可证](LICENSE)

本项目为独立项目，与 Garmin 无关联，也未获其认可。Garmin 是其所有者的商标。数据仅供参考，不构成医学诊断。
