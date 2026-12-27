# البناء والمساهمة · Building and contributing

**العربية:** تحتاج JDK 17 أو أحدث وAndroid SDK 36. لا تستعمل إلا بيانات وهمية: لا تضع مفتاحًا ولا قراءة حقيقية في كود ولا صورة ولا بلاغ. وإن أردت إضافة تصميم فضع ملفه في `designs/` يفحصه الاختبار آليًا.

**English:** You need JDK 17 or later and Android SDK 36. Use made-up data only: never put a real key or reading in code, screenshots or issues.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleDebug
node --test tools/probe_garmin.test.mjs
```

- **Designs:** add the exported file to `designs/`. A test checks it with the same rules as the in-app import. The format is described in `designs/schema.json`.
- **Translations:** app text lives in `app/src/main/res/values*/`: English is the base, with Arabic (`values-ar`), Simplified Chinese (`values-zh`) and Japanese (`values-ja`). Lint fails when a language misses a string. Corrections from native speakers are welcome.
- **Gallery:** the unit tests draw every template into `app/build/gallery/`. Look at it after changing `render/Renderer.kt`.
- **Checking your own account:** put your key alone in a file outside this folder and run `node tools/probe_garmin.mjs <path-to-key-file>`. It prints field names and types, never values.
- **Signed build:** create `keystore.properties` in the project root with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Git ignores it. Without it the release build is unsigned.

| Folder | Holds |
| --- | --- |
| `metrics/` | The list of metrics, with units and which shapes suit them |
| `design/` | The design format, its checks, templates and palettes |
| `render/` | The one renderer used by the editor, dashboard and widgets |
| `data/` | Garmin client, sync rules, encrypted credentials, local database |
| `widget/`, `work/` | Home screen widgets and background updates |
| `ui/` | App screens |
