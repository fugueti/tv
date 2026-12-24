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
- **With the Downloader app:** on the TV, open Downloader, go to `fugueti.app/tv/apk` (or type the
  Downloader code `7196553`), install,
  then press **HOME** on the remote and choose **Fugueti TV** → *Always*.
- **From Google Play (closed test):** join the
  [fugueti-testers](https://groups.google.com/g/fugueti-testers) group, opt in at
  [play.google.com/apps/testing/app.fugueti.launcher.play](https://play.google.com/apps/testing/app.fugueti.launcher.play)
  and search "Fugueti" in the Play Store on the TV. The Play version updates through Google Play.

If Fugueti is not the default home yet, *Fugueti → Set as default home* opens the system's own
dialog, or shows a QR code to the ADB guide on TVs that have none. To move from the GitHub version
to the Play version, *Backup & restore → Back up now* in the GitHub version: the Play version lists
that backup ("From the GitHub version") and restores it.

To see *Continue watching* and app channels, select the card under the app grid and allow access
to the TV program guide. `SHA256SUMS.txt` in each
[release](https://github.com/fugueti/tv/releases/latest) lets you check the download.

## Features

- **Home screen:** a Google TV-style top bar with profile, Inputs, Timer, Fugueti settings,
  search, clock and weather (on the right, or on the left with *Clock & Weather → Clock side*).
  Optional shortcuts for Screensaver, Wi-Fi, Bluetooth, Sound and
  Picture; long press any top bar item to move or hide it. Wallpaper: solid color (black by default), the Fugueti illustration,
  a Live sky that follows the time of day, or your own image.
- **App grid:** TV apps in install order, as banners, round or square icons in three sizes, with
  labels on focus, always or never. Long press an app to open its menu: move, add to folder, hide,
  change icon, app info, its Play Store page or uninstall. Folders group apps in one tile that
  opens as a row under it. Icons come from any ADW/Nova/Projectivy icon pack or from your own image.
  Regular phone apps stay hidden until you turn them on in *Fugueti → Apps*, where you can also
  hide the "+" tile (or show it only when you press ▶ after the last app) and turn ◀ on the first
  item of a row into a shortcut (screensaver, timer, inputs or settings). Turn on *Apps → Inputs* to
  add HDMI and other TV inputs as tiles that switch to that input.
  *Apps → App transparency* lets the art behind show through the apps (15%, 30% or 50%).

  <img alt="Long-press menu on an app" src="docs/screenshot-menu.webp" width="480px">
- **Clock:** thin, light, regular or bold; small, medium or large; optional date below or beside
  it; 12-hour, 24-hour or the system setting; `:`, space or `·` separator
  (*Fugueti → Clock & Weather → Clock layout*).
- **Spotlight:** up to three movies or series you are already watching, with art and details,
  at the top of the home screen; move onto it to open it. OK resumes, ▶ goes to the next one
  and ◀ brings out Dismiss, which hides that series for 30 days. Its text
  can sit on the left or the right side
  (*Fugueti → Suggestions → Spotlight*).
- **Google TV rows:** *Continue watching* and each app's channels (Stremio, YouTube, Netflix…).
  The focused card's title shows under it. ▶ on a row's last poster goes on to the next row, and ◀ on
  the first one back to the row above. Hold ◀ on the first poster of a row (or long press a
  poster) to move or hide that row, or reorder them all in *Suggestions → Rows → Order*; turn each
  source on or off in *Fugueti → Suggestions → Sources*, hide the rows and keep only the Spotlight,
  or put them above the apps in *Suggestions → Rows*.
- **No ads of its own:** Fugueti adds nothing; every row an app publishes (including Sony Select
  or TCL Selected) can be turned off in *Sources*.
- **Manufacturer menus:** Inputs and Sleep open the TV's own source list and sleep timer on TCL
  and Sony sets, with standard Android fallbacks elsewhere.
- **Weather** from [Open-Meteo](https://open-meteo.com/), in five layouts with a live preview:
  minimal, alternating (temperature and details every 10 s), single line, full block, or beside
  the clock. °C or °F, wind in km/h, m/s or mph, automatic or manual location.
- English, Portuguese (Brazil), Spanish, French, German and Italian.

## Privacy

- No accounts, analytics or crash reporting.
- `READ_TV_LISTINGS` is only used to read channel rows and *Continue watching* on the device, and
  only after you allow it.
- Weather requests go to Open-Meteo with your city (or coordinates). With no city set, an
  approximate location comes from your IP address through [ipwho.is](https://ipwho.is/). Weather
  can be turned off in *Fugueti → Clock & Weather*.
- Row posters are loaded from the image addresses the apps themselves publish (over `http` when that
  is what the app published).
- Spotlight looks up the titles you are watching on Cinemeta (`v3-cinemeta.strem.io`, Stremio's
  public metadata service) to get their art and details. Turn it off in
  *Fugueti → Suggestions → Spotlight*.
- Fugueti TV hides itself from other launchers' app lists while it is the default home screen.
- The GitHub version shares its settings backups, read only, with the Play version of Fugueti TV
  (`app.fugueti.launcher.play`) on the same TV, and with no other app.

## Build

Requirements: JDK 17+ and the Android SDK (platform 37.2).

```bash
./gradlew :app:assembleGithubRelease
./gradlew :app:testGithubDebugUnitTest
```

Release signing reads `keystore.properties` (GitHub APK, the same key used for Fugueti) and
`keystore-play.properties` (Google Play bundle) at the repository root, each with `storeFile`,
`storePassword`, `keyAlias` and `keyPassword`. Without its file a release build stops;
`-PdebugSigning` signs it with the debug key instead. Debug builds use the id
`app.fugueti.launcher.tv.debug`, so they install next to the release.

## License

GPL-3.0-or-later (see [LICENSE](LICENSE)). Interface icons come from
[Material Icons](https://github.com/google/material-design-icons) (Apache 2.0). The font is
[Google Sans Flex](https://github.com/googlefonts/googlesans-flex) (SIL Open Font License 1.1, see
[LICENSE-FONT-OFL.txt](LICENSE-FONT-OFL.txt)). Weather data by
[Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0).
