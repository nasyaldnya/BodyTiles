# GWidgets

[العربية](README.md)

Android widgets you design yourself, and a page you arrange your way, for the data from your Garmin watch.

<p><img src="docs/images/today.png" width="240" alt="Today page"> <img src="docs/images/workout.png" width="240" alt="Workout page"> <img src="docs/images/studio.png" width="240" alt="Design library"></p>

The screenshots use demo data.

- **Your page:** every metric is a card you can drag, resize, remove and bring back. Tap a card for its history.
- **Widgets that ask:** when you add one, you pick what it shows from your actual readings, and you can change it any time.
- **Colours with meaning:** stress, energy, sleep score and HRV take the colour of their level, always next to its name.
- **Workouts as pictures:** heart-rate zones, training effect, pace, sections and the planned session.
- **Free editor:** an 8×8 grid, twelve shapes, and separate colours for light and dark.
- **Fully local:** your phone talks to Garmin directly. No server, account or analytics.
- **Sharing:** a design exports as a JSON file with its layout only, never readings or keys.

## Use

1. Install the app (Android 12 or later) and try it with demo data.
2. Open [Garmin key settings](https://connect.garmin.com/app/settings/personalApiToken), choose Create Key, and copy the key straight away: it is shown only once. The key is personal, so do not share it.
3. Paste it under "Connect Garmin" and pick how long it lasts. The app reminds you a week before it expires.

## Status

Connecting has been tried with a real Garmin account. The readings added in 0.3.0 were tested with invented replies only. No public build will be released until Garmin clarifies its distribution terms. See the [plan](docs/IMPLEMENTATION_PLAN.ar.md) (Arabic).

[Privacy](PRIVACY.md) · [Building and contributing](CONTRIBUTING.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)

The code is licensed under [Apache-2.0](LICENSE).

This is an independent project, not affiliated with or endorsed by Garmin. Garmin is a trademark of its owner. Readings are for information and are not a medical diagnosis.
