<div align="center">

<img src="docs/images/icon.png" width="104" alt="BodyTiles">

# BodyTiles

**Health widgets for your Garmin data, designed by you. For Android phones and tablets.**

<b>English</b> · <a href="README.ar.md">العربية</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ja.md">日本語</a>

<a href="https://github.com/nasyaldnya/BodyTiles/releases/latest"><img src="https://img.shields.io/badge/Download_APK-B45309?style=for-the-badge&logo=android&logoColor=white" height="40" alt="Download APK"></a>

<img src="https://img.shields.io/badge/Android-12%2B-2E7D78?style=flat-square" alt="Android 12+">
<img src="https://img.shields.io/badge/Languages-4-6B5BA8?style=flat-square" alt="Languages: 4">
<img src="https://img.shields.io/badge/Data-stays_on_your_phone-1B3558?style=flat-square" alt="Data: stays on your phone">
<a href="LICENSE"><img src="https://img.shields.io/badge/Apache-2.0-555?style=flat-square" alt="Apache-2.0"></a>

<picture>
<source media="(prefers-color-scheme: dark)" srcset="docs/images/en/hero-dark.webp">
<img src="docs/images/en/hero-light.webp" width="920" alt="BodyTiles widgets filling the home screen of a tablet and a phone">
</picture>

</div>

BodyTiles reads your data from Garmin Connect with your own personal API key and draws it on your home screen and on a page you arrange. It runs entirely on your device. All pictures use demo data.

## Put your data where you look

### Home screen

Three sizes, from one number to a full report. Mix them, resize them and fill a whole page. Each widget follows your light or dark theme.

<p align="center"><img src="docs/images/en/phones.webp" width="860" alt="Three phone home screens with BodyTiles widgets, light and dark"></p>

<table>
<tr>
<td width="50%" valign="top"><h3>Tablet</h3>The page spreads to four columns, and widgets use the extra room for larger charts.<br><br><img src="docs/images/en/tablet.webp" alt="The Today page on a tablet in four columns"></td>
<td width="50%" valign="top"><h3>Lock screen</h3>If your device offers lock screen widgets, BodyTiles is in its list. Anyone who picks up the device can see those readings.<br><br><img src="docs/images/en/lock.webp" alt="Illustration of BodyTiles widgets on a tablet lock screen"></td>
</tr>
</table>

> [!NOTE]
> The lock screen picture is an illustration made from real BodyTiles widgets, not a screenshot. Which devices offer lock screen widgets depends on the maker and the Android version, and BodyTiles has not been tried on one yet.

## Inside the app

<table>
<tr>
<td width="20%" align="center"><img src="docs/images/en/today.png" alt="Today page"><br><sub><b>Today</b></sub></td>
<td width="20%" align="center"><img src="docs/images/en/workout.png" alt="Workout page"><br><sub><b>Workout</b></sub></td>
<td width="20%" align="center"><img src="docs/images/en/stress.png" alt="Stress history"><br><sub><b>History</b></sub></td>
<td width="20%" align="center"><img src="docs/images/en/picker.png" alt="Choosing what a widget shows"><br><sub><b>Choose a reading</b></sub></td>
<td width="20%" align="center"><img src="docs/images/en/studio.png" alt="Widget studio"><br><sub><b>Widget studio</b></sub></td>
</tr>
</table>

## What makes it yours

- **Widgets that ask.** When you add one, you pick what it shows from your actual readings. Change it any time.
- **Your own page.** Every metric is a card you can drag, resize, remove and bring back. Tap a card for its history.
- **A free editor.** An 8×8 grid, twelve shapes, and separate colours for light and dark.
- **Colours with meaning.** Stress, energy, sleep score and HRV take the colour of their level, always next to its name.
- **Workouts as pictures.** Heart-rate zones, training effect, pace, sections and the planned session.
- **Designs you can share.** A design exports as a JSON file with its layout, colours and any text you typed. It never holds readings or keys.
- **Four languages.** English, Arabic, Simplified Chinese and Japanese, with metric or imperial units.

<details>
<summary><b>All the readings</b></summary>

<br>

What appears depends on your watch and on what you record in Garmin Connect.

| | |
| --- | --- |
| **Energy and stress** | Body Battery, charged and drained, stress average and peak |
| **Sleep** | score, duration, stages, naps, bedtime, sleep need, breathing and oxygen during sleep |
| **Heart** | heart rate through the day, resting, highest and lowest, overnight HRV |
| **Movement** | steps, distance, floors, active and total calories, intensity minutes |
| **Workouts** | zones, training effect, pace, sections, sets, planned session |
| **Body** | oxygen, breathing rate, weight and body composition, VO₂ max, fitness age |
| **Day to day** | water, food and nutrients, and menstrual cycle, which is off until you turn it on |

</details>

## How your data travels

```mermaid
flowchart LR
  W("Your watch") --> G("Garmin Connect")
  G -- "your own key" --> B("BodyTiles on your device")
  B --> H("Widgets")
  B --> P("Your page")
  style B fill:#B45309,stroke:#B45309,color:#fff
```

Your phone or tablet talks to Garmin directly. There is no BodyTiles server, account, advertising or analytics, and your key is stored encrypted on the device. Erasing data in the app never deletes anything from your Garmin account.

## Get started

1. [Download the APK](https://github.com/nasyaldnya/BodyTiles/releases/latest) from the latest release, install it on Android 12 or later and try it with demo data. You can also [build it yourself](CONTRIBUTING.md).
2. Open [Garmin key settings](https://connect.garmin.com/app/settings/personalApiToken), choose **Create Key**, and copy the key straight away.
3. Paste it under **Connect Garmin** and pick how long it lasts. The app reminds you a week before it expires.

> [!IMPORTANT]
> Garmin shows the key only once. It opens your health data, so do not share it or post it in an issue.

## Status

Connecting has been tried with a real Garmin account. The readings added in 0.3.0 were tested with invented replies only. The app has run on Android 15 and 16 emulators, at phone and tablet size, but not on every supported version. Garmin has not confirmed how its personal keys apply to apps made by others, so read the terms shown when you create a key. See the [plan](docs/IMPLEMENTATION_PLAN.ar.md) (Arabic).

---

[Privacy](PRIVACY.md) · [Building and contributing](CONTRIBUTING.md) · [Changelog](CHANGELOG.md) · [Third-party notices](THIRD_PARTY_NOTICES.md) · [Apache-2.0 licence](LICENSE)

<sub>This is an independent project, not affiliated with or endorsed by Garmin. Garmin is a trademark of its owner. Readings are for information and are not a medical diagnosis.</sub>
