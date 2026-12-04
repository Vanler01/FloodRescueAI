# FloodRescue AI

A flood-rescue request app with two modes in one app: **user** (red) asks for help, **rescuer** (blue) sees and answers requests.
Student project, built as a group.

> **Not an official emergency service.** In Thailand, call **1669** (medical emergency) or **1784** (disaster prevention).
> See `NOTICE`.

## What is in this repository

| Path | What |
|---|---|
| `app/` | Android app — Kotlin + Jetpack Compose (minSdk 26, version 0.3.2) |
| `web/` | Web version (`web/public/`) + tests (`web/test/`, Node test runner) |
| `webapp/` | Policy page and shared core logic for the web |
| `ios/` | iOS app (Swift) |
| `firebase/` | Realtime Database security rules + test data |
| `i18n/` | Translations (13 languages) and build script |
| `tools/` | Retention job, docs builder, i18n tools |
| `design/` | Icon and background generator |

Requests are end-to-end encrypted (Tink HPKE / AEAD). Offline paths: SMS, direct 1669 call, queued send.

## Run

Android: open the folder in Android Studio and run the `app` configuration.
The Firebase project in `.firebaserc` is `demo-floodrescue` — a demo project for the **Firebase Emulator Suite**,
so you can run everything locally:

```bash
npm i -g firebase-tools
firebase emulators:start --only auth,database
cd web && npm ci && npm test
```

To use a real Firebase project, add your own `google-services.json` (Android) and `web/public/config.js`
(copy `web/public/config.example.js`). Neither file is in this repository.

## License

MIT — see `LICENSE`. Third-party software is listed in `NOTICE`.
