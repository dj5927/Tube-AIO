# Tube AIO

[한국어](README.md) | [English](README.en.md)

**Video and music, together.** Tube AIO is an independent Android media player. Discover and organize content locally without linking an external service account.

## Features

- Personalized home, short-form and music feeds; unified search, official music prioritization and refreshed recommendations on launch
- Local subscriptions and likes: creator library, liked videos and per-channel opt-in new-upload alerts, independent of external account activity
- Playback: 4K/HDR when supported by the source and device, dedicated short-form quality options, background playback, mini player, picture-in-picture, resume and continuous music playback
- Audio: highest available original stream, stable-volume processing and an in-app equalizer with Original, Clarity, Bass and Warm presets
- Comments and captions: read comments, automatic offline translation into the system language (Gemini Nano on supported devices, ML Kit fallback; initial model setup may require internet access), available caption languages, timestamp and hashtag links, continuous scrolling
- Offline playback: device-local storage for authorized media, progress indicators, usage notice consent and a playback library
- Adaptive interface: foldable and tablet layouts, creator pages, pull-to-refresh, draggable information panels and system-language UI

## Installation and updates

Install the APK from the [latest stable release](https://github.com/dj5927/Tube-AIO/releases/latest). Android 8.0 (API 26) or newer is required. Existing installations with the same signing certificate can update through **Settings → App update → Check latest version**. No account or GitHub access token is required. Android installation confirmation is still required.

## Build

Use JDK 17, Android SDK Platform 36 and Gradle 9.9.2. Open the project in Android Studio and configure the SDK, or run:

```sh
gradle assembleDebug lintDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`. A locally built APK may have a different signing certificate. Signing keys and personal configuration are not included. Dependencies and the HDR source modification are documented in `app/build.gradle` and `third_party`.

## License and notes

Original project source is available under the [GNU GPL v3](LICENSE). Third-party copyright and license information is listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md); separate component terms continue to apply. This software license grants no rights to third-party media. Use offline playback only for content you are authorized to store.

Tube AIO is independent and is not an official application of any media service. Content availability, quality, on-device translation and notification timing depend on the network and device. Recommendations are generated locally and do not synchronize with an external account. See the [privacy notes](docs/privacy.md).
