<div align="center">

<img src="docs/images/icon.png" width="104" alt="BodyTiles">

# BodyTiles

**由你亲手设计的健康小组件，展示你的 Garmin 数据。适用于 Android 手机和平板电脑。**

<a href="README.md">English</a> · <a href="README.ar.md">العربية</a> · <b>简体中文</b> · <a href="README.ja.md">日本語</a>

<a href="https://github.com/nasyaldnya/BodyTiles/releases/latest"><img src="https://img.shields.io/badge/%E4%B8%8B%E8%BD%BD_APK-B45309?style=for-the-badge&logo=android&logoColor=white" height="40" alt="下载 APK"></a>

<img src="https://img.shields.io/badge/Android-12%2B-2E7D78?style=flat-square" alt="Android 12+">
<img src="https://img.shields.io/badge/%E8%AF%AD%E8%A8%80-4-6B5BA8?style=flat-square" alt="语言: 4">
<img src="https://img.shields.io/badge/%E6%95%B0%E6%8D%AE-%E5%8F%AA%E7%95%99%E5%9C%A8%E4%BD%A0%E7%9A%84%E8%AE%BE%E5%A4%87%E4%B8%8A-1B3558?style=flat-square" alt="数据: 只留在你的设备上">
<a href="LICENSE"><img src="https://img.shields.io/badge/Apache-2.0-555?style=flat-square" alt="Apache-2.0"></a>

<picture>
<source media="(prefers-color-scheme: dark)" srcset="docs/images/zh/hero-dark.webp">
<img src="docs/images/zh/hero-light.webp" width="920" alt="BodyTiles 小组件铺满平板电脑和手机的主屏幕">
</picture>

</div>

BodyTiles 使用你自己的个人 API 密钥从 Garmin Connect 读取数据，并显示在主屏幕和由你排列的页面上。一切都在你的设备上运行。图片中均为演示数据。

## 把数据放在你看得到的地方

### 主屏幕

三种尺寸，从一个数字到完整报告。自由搭配、调整大小，铺满整页。每个小组件都会跟随浅色或深色主题。

<p align="center"><img src="docs/images/zh/phones.webp" width="860" alt="三个手机主屏幕上的 BodyTiles 小组件，浅色与深色"></p>

<table>
<tr>
<td width="50%" valign="top"><h3>平板电脑</h3>页面展开为四列，小组件利用更大的空间显示更大的图表。<br><br><img src="docs/images/zh/tablet.webp" alt="平板电脑上四列显示的“今天”页面"></td>
<td width="50%" valign="top"><h3>锁定屏幕</h3>如果你的设备提供锁屏小组件，BodyTiles 会出现在列表中。任何拿起设备的人都能看到这些数据。<br><br><img src="docs/images/zh/lock.webp" alt="平板电脑锁屏上 BodyTiles 小组件的示意图"></td>
</tr>
</table>

> [!NOTE]
> 锁屏图片是用真实的 BodyTiles 小组件合成的示意图，并非屏幕截图。哪些设备提供锁屏小组件取决于厂商和 Android 版本，BodyTiles 尚未在这类设备上试用过。

## 应用内

<table>
<tr>
<td width="20%" align="center"><img src="docs/images/zh/today.png" alt="“今天”页面"><br><sub><b>今天</b></sub></td>
<td width="20%" align="center"><img src="docs/images/zh/workout.png" alt="运动页面"><br><sub><b>运动</b></sub></td>
<td width="20%" align="center"><img src="docs/images/zh/stress.png" alt="压力历史"><br><sub><b>历史</b></sub></td>
<td width="20%" align="center"><img src="docs/images/zh/picker.png" alt="选择小组件显示的内容"><br><sub><b>选择数据</b></sub></td>
<td width="20%" align="center"><img src="docs/images/zh/studio.png" alt="小组件工作室"><br><sub><b>小组件工作室</b></sub></td>
</tr>
</table>

## 由你做主

- **小组件会先问你。** 添加时，可从你的实际数据中选择要显示的内容，之后随时可以更改。
- **属于你的页面。** 每项数据都是一张卡片，可以拖动、调整大小、移除和恢复。点按卡片即可查看历史。
- **自由编辑器。** 8×8 网格、十二种形状，浅色和深色模式可分别配色。
- **颜色有含义。** 压力、能量、睡眠得分和 HRV 按水平变色，旁边始终标注水平名称。
- **图形化的运动详情。** 心率区间、训练效果、配速、分段和训练计划。
- **可分享的设计。** 设计导出为 JSON 文件，包含布局、颜色和你输入的文字，绝不包含数据或密钥。
- **四种语言。** 简体中文、英语、阿拉伯语和日语，支持公制和英制单位。

<details>
<summary><b>全部数据</b></summary>

<br>

实际显示的内容取决于你的手表以及你在 Garmin Connect 中的记录。

| | |
| --- | --- |
| **能量与压力** | Body Battery、充电量与消耗量、平均压力与最高压力 |
| **睡眠** | 得分、时长、阶段、小睡、就寝时间、睡眠需求，以及睡眠时的呼吸和血氧 |
| **心脏** | 全天心率、静息心率、最高与最低心率、夜间 HRV |
| **活动** | 步数、距离、楼层、活动与总卡路里、强度分钟数 |
| **运动** | 心率区间、训练效果、配速、分段、组数、训练计划 |
| **身体** | 血氧、呼吸频率、体重与身体成分、最大摄氧量、体能年龄 |
| **日常** | 饮水、饮食与营养，以及默认关闭的月经周期 |

</details>

## 数据如何传输

```mermaid
flowchart LR
  W("你的手表") --> G("Garmin Connect")
  G -- "你自己的密钥" --> B("你设备上的 BodyTiles")
  B --> H("小组件")
  B --> P("你的页面")
  style B fill:#B45309,stroke:#B45309,color:#fff
```

你的手机或平板电脑直接与 Garmin 通信。BodyTiles 没有服务器、账号、广告或统计，密钥加密保存在设备上。在应用中清除数据，绝不会删除 Garmin 账号中的任何内容。

## 开始使用

1. 从最新版本[下载 APK](https://github.com/nasyaldnya/BodyTiles/releases/latest)，在 Android 12 或更高版本上安装，先用演示数据体验。也可以[自行构建](CONTRIBUTING.md)（英文）。
2. 打开 [Garmin 密钥设置](https://connect.garmin.com/app/settings/personalApiToken)，选择 **Create Key**，并立即复制密钥。
3. 在 **连接 Garmin** 中粘贴密钥并选择有效期。到期前一周，应用会提醒你。

> [!IMPORTANT]
> Garmin 只显示一次密钥。它可以访问你的健康数据，请勿分享，也不要贴在 issue 中。

## 当前状态

已用真实的 Garmin 账号测试过连接。0.3.0 新增的数据仅用模拟响应测试过。应用在 Android 15 和 16 模拟器上以手机和平板尺寸运行过，尚未在所有支持的版本上测试。Garmin 尚未确认个人密钥能否用于他人开发的应用，创建密钥时请阅读其显示的条款。详见[计划](docs/IMPLEMENTATION_PLAN.ar.md)（阿拉伯语）。

---

[隐私](PRIVACY.md)（英文） · [构建与贡献](CONTRIBUTING.md)（英文） · [更新日志](CHANGELOG.md)（英文） · [第三方声明](THIRD_PARTY_NOTICES.md)（英文） · [Apache-2.0 许可证](LICENSE)

<sub>本项目为独立项目，与 Garmin 无关联，也未获其认可。Garmin 是其所有者的商标。数据仅供参考，不构成医学诊断。</sub>
