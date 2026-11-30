# Fugueti TV

[![Release](https://github.com/fugueti/tv/actions/workflows/release.yml/badge.svg)](https://github.com/fugueti/tv/actions/workflows/release.yml)
[![License](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/fugueti/tv?include_prereleases&label=release&logo=github)](https://github.com/fugueti/tv/releases/latest)
[![GitHub Downloads](https://img.shields.io/github/downloads/fugueti/tv/total.svg?label=GitHub%20Downloads&logo=github)](https://github.com/fugueti/tv/releases)

<img alt="Fugueti TV home screen" src="docs/screenshot-home.webp" width="640px">

Fugueti TV is a home screen (launcher) for Android TV and Google TV, the TV sibling of
[Fugueti](https://github.com/fugueti/launcher). It is written from scratch in Kotlin with
Jetpack Compose for TV: a clean grid of your TV apps, the Google TV rows you actually want,
and no ads.

## Install and use

The full guide, with screenshots and copyable commands, is at
**[fugueti.app/tv](https://fugueti.app/tv/)**. Android 7 or later.

- **With ADB (recommended):** from a computer on the same network, install the APK and make it
  the default home screen, even on TVs that never ask:

  ```bash
  adb connect <tv-ip>:5555
  adb install -r FuguetiTV-<version>.release.apk
  adb shell cmd package set-home-activity app.fugueti.launcher.tv/app.fugueti.launcher.tv.MainActivity
  ```
- **With the Downloader app:** on the TV, open Downloader, go to `fugueti.app/tv/apk`, install,
  then press **HOME** on the remote and choose **Fugueti TV** → *Always*.

To see *Continue watching* and app channels, select the card under the app grid and allow access
to the TV program guide. `SHA256SUMS.txt` in each
[release](https://github.com/fugueti/tv/releases/latest) lets you check the download.

## Features

- **Home screen:** the Fugueti illustration (or a solid color, your own image, or a tint that
  follows the focused app), voice search, Inputs, Sleep timer, clock and weather.
- **App grid:** TV apps in install order; long press to open, move, hide, see app info or
  uninstall. Regular phone apps stay hidden until you turn them on in *Fugueti → Apps*.
- **Google TV rows:** *Continue watching* and each app's channels (Stremio, YouTube, Netflix…).
  Long press a poster to move or remove its row; bring rows back in *Fugueti → Rows*.
- **No ads by default:** promotional channels (Sony Select, Google Apps Spotlight, TCL Selected,
  Google Play Movies storefronts) stay hidden unless you turn them on.
- **Manufacturer menus:** Inputs and Sleep open the TV's own source list and sleep timer on TCL
  and Sony sets, with standard Android fallbacks elsewhere.
- **Weather** from [Open-Meteo](https://open-meteo.com/): °C or °F, wind in km/h, m/s or mph.
- English and Portuguese (Brazil).

## Privacy

- No accounts, analytics or crash reporting.
- `READ_TV_LISTINGS` is only used to read channel rows and *Continue watching* on the device, and
  only after you allow it.
- Weather requests go to Open-Meteo with your city (or coordinates). With no city set, an
  approximate location comes from your IP address through [ipwho.is](https://ipwho.is/). Weather
  can be turned off in *Fugueti → Weather*.
- Row posters are loaded from the image addresses the apps themselves publish.
- Fugueti TV hides itself from other launchers' app lists while it is the default home screen.

## Build

Requirements: JDK 17+ and the Android SDK (platform 37.2).

```bash
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest
```

Release signing reads `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`,
`keyPassword`) at the repository root; it is the same key used for Fugueti. Without it the APK is
signed with the debug key. Debug builds use the id `app.fugueti.launcher.tv.debug`, so they install
next to the release.

## License

GPL-3.0-or-later (see [LICENSE](LICENSE)). Interface icons come from
[Material Icons](https://github.com/google/material-design-icons) (Apache 2.0). Weather data by
[Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0).
