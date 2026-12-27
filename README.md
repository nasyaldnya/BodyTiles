<p align="center"><img src="docs/images/icon.png" width="96" alt="GWidgets"></p>
<h1 align="center">GWidgets</h1>
<p align="center">Android widgets you design yourself, for the data from your Garmin watch.</p>

<p align="center">

**English** · [العربية](README.ar.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

</p>

<p align="center">
<picture>
<source media="(prefers-color-scheme: dark)" srcset="docs/images/en/widgets-dark.png">
<img src="docs/images/en/widgets-light.png" width="760" alt="Eight GWidgets widgets">
</picture>
</p>

GWidgets reads your data from Garmin Connect with your own personal API key and draws it on your home screen and on a page you arrange. It runs entirely on your phone. The pictures use demo data.

## What it does

<p align="center"><img src="docs/images/en/today.png" width="19%" alt="Today page">
<img src="docs/images/en/workout.png" width="19%" alt="Workout page">
<img src="docs/images/en/stress.png" width="19%" alt="Stress history">
<img src="docs/images/en/picker.png" width="19%" alt="Choosing what a widget shows">
<img src="docs/images/en/studio.png" width="19%" alt="Widget studio"></p>

- **Widgets that ask.** When you add a widget, you pick what it shows from your actual readings: energy, oxygen, heart rate, sleep and more. Change it any time.
- **Your own page.** Every metric is a card you can drag, resize, remove and bring back. Tap a card for its history.
- **A free editor.** An 8×8 grid, twelve shapes, and separate colours for light and dark.
- **Colours with meaning.** Stress, energy, sleep score and HRV take the colour of their level, always next to its name.
- **Workouts as pictures.** Heart-rate zones, training effect, pace, sections and the planned session.
- **Fully local.** Your phone talks to Garmin directly. No server, account, ads or analytics.
- **Designs you can share.** A design exports as a JSON file with its layout, colours and any text you typed. It never holds readings or keys.
- **Four languages.** English, Arabic, Simplified Chinese and Japanese, with metric or imperial units.

## Get started

1. [Download the APK](https://github.com/nasyaldnya/Gwidgets/releases/latest) from the latest release, install it on Android 12 or later and try it with demo data. You can also [build it yourself](CONTRIBUTING.md).
2. Open [Garmin key settings](https://connect.garmin.com/app/settings/personalApiToken), choose Create Key, and copy the key straight away: it is shown only once. The key is personal, so do not share it.
3. Paste it under "Connect Garmin" and pick how long it lasts. The app reminds you a week before it expires.

## Status

Connecting has been tried with a real Garmin account. The readings added in 0.3.0 were tested with invented replies only, and the app has run on an Android 16 emulator but not on every supported version. Garmin has not confirmed how its personal keys apply to apps made by others, so read the terms shown when you create a key. See the [plan](docs/IMPLEMENTATION_PLAN.ar.md) (Arabic).

[Privacy](PRIVACY.md) · [Building and contributing](CONTRIBUTING.md) · [Third-party notices](THIRD_PARTY_NOTICES.md) · [Apache-2.0 licence](LICENSE)

This is an independent project, not affiliated with or endorsed by Garmin. Garmin is a trademark of its owner. Readings are for information and are not a medical diagnosis.
