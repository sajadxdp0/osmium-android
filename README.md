<p align="center">
  <img src="osmium-mark.svg" alt="Osmium logo" width="72">
</p>

<h1 align="center">Osmium Android</h1>

<p align="center">
  An Android web browser built with GeckoView, Jetpack Compose, and a Rust browser core.
</p>

<p align="center">
  <a href="https://github.com/sajadxdp0/osmium-android/releases/latest">
    <img src="https://img.shields.io/github/v/release/sajadxdp0/osmium-android?label=latest%20release" alt="Latest release">
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/license-GPL--3.0-blue.svg" alt="GPL-3.0 license">
  </a>
</p>

<p align="center">
  <strong><a href="https://sajadxdp0.github.io/osmium-android/">Install with F-Droid</a></strong> ·
  <a href="https://github.com/sajadxdp0/osmium-android/releases/latest">Download APKs</a>
</p>

## Screenshots and walkthrough

<p align="center">
  Osmium 0.10.3 · Android 16 · <a href="screenshots/walkthrough.gif">Watch&nbsp;GIF&nbsp;(15&nbsp;s)</a>
</p>

<p align="center">
  <picture>
    <source media="(prefers-reduced-motion: reduce)" srcset="screenshots/tabs.png">
    <img src="screenshots/walkthrough.gif" alt="Filter tabs by the Dev group, open the Git website, bookmark it, and find it in Library" width="240">
  </picture>
  <img src="screenshots/home.png" alt="Light start page with saved sites, recent visits, and the address bar at the bottom" width="240">
  <img src="screenshots/settings-dark.png" alt="Dark theme selected in Settings, with page text size, accessibility, and search engine controls" width="240">
</p>

<details>
<summary>More screenshots: tabs, browsing, page tools, and Library</summary>

<p align="center">
  <img src="screenshots/tabs.png" alt="Four open tabs with a Dev group filter and a split New tab button" width="240">
  <img src="screenshots/browsing.png" alt="Rust website with the address bar and navigation at the bottom" width="240">
  <img src="screenshots/page-tools-dark.png" alt="Page tools in dark mode with Find on page, Open in reader, and Desktop site" width="240">
</p>

<p align="center">
  <img src="screenshots/bookmarks.png" alt="Searchable bookmarks in Library alongside History and Media" width="240">
  <img src="screenshots/verification-help.png" alt="Verification help showing the connection status and how to handle repeated checks" width="240">
  <img src="screenshots/home-dark.png" alt="Dark start page with saved sites and recent visits" width="240">
</p>

</details>

## Features

- **Browse:** reach the address bar from the bottom of your phone. Open More for page tools, including Find, Reader, desktop mode, and sharing.
- **Tabs:** search open pages, organize them into named groups, or use the arrow beside New tab to open a tab directly in a group.
- **Verification help:** open **More → Verification help** to switch between linked tabs or copy browser details for support without sharing URLs, cookies, or page content.
- **Search:** DuckDuckGo, Kagi, Brave Search, and Startpage, with local bookmark/history suggestions and shortcuts such as `!w`, `!yt`, and `!gh`.
- **Library:** search bookmarks, history, and downloaded media in one place. On larger screens, inspect an item alongside the list.
- **Privacy controls:** configurable GeckoView tracking protection, restricted tracking cookies, and Global Privacy Control.
- **Accessibility and display:** light, dark, and system themes; adjustable page text size; an optional full webpage accessibility tree for screen readers; and layouts that adapt to tablets and folding screens.
- **Android integration:** HTTP/HTTPS links open in Osmium; other schemes can be handed to installed apps. Content permission requests are denied by default.

## Privacy and limitations

Bookmarks, history, tab groups, settings, and saved media stay on the device. Osmium has no account or browser-data sync. Media downloads are kept in app-specific storage. Other downloads use MediaStore on Android 10+ and app-specific external storage on Android 9.

Search queries go to the selected search provider, and websites receive the requests needed to load pages. Global Privacy Control asks participating sites not to sell or share browsing data; sites decide whether to honor it. GeckoView's built-in tracking protection is not equivalent to a full filter-list blocker.

Osmium does not currently include extensions, private tabs, per-site permission controls, or full-page offline saving. Site security challenges, including CAPTCHAs, are completed by the user.

## Download

### Install with F-Droid

1. [Open the Osmium installation page](https://sajadxdp0.github.io/osmium-android/) and tap **Open in F-Droid**, or scan the QR code with F-Droid.
2. Tap **Add repository**, then search for **Osmium Browser** and tap **Install**.

If the link doesn’t open F-Droid, copy the [signed repository URL](https://sajadxdp0.github.io/osmium-android/fdroid/repo?fingerprint=4206A35559936502113D25F4148F5BB704F94FE3592480BDE67BF49FE3F57928) into **Repositories → Add repository**.

Osmium’s developer maintains this repository separately from the official F-Droid catalog. It provides the same signed APKs as GitHub, so existing users can switch without uninstalling.

### Download an APK

| Device architecture | APK |
| --- | --- |
| 64-bit ARM | [arm64-v8a](https://github.com/sajadxdp0/osmium-android/releases/latest/download/app-arm64-v8a-release.apk) |
| 32-bit ARM | [armeabi-v7a](https://github.com/sajadxdp0/osmium-android/releases/latest/download/app-armeabi-v7a-release.apk) |
| x86_64 emulator | [x86_64](https://github.com/sajadxdp0/osmium-android/releases/latest/download/app-x86_64-release.apk) |

See the [latest release](https://github.com/sajadxdp0/osmium-android/releases/latest) for release notes and assets. Osmium supports Android 9 (API 28) and later.

## Build from source

### Requirements

- JDK 17 or newer
- Android SDK Platform 37.2 and Android NDK `29.0.14206865`
- [rustup](https://rustup.rs/) (the toolchain and three Android targets are pinned in `rust-toolchain.toml`)
- [`cargo-ndk`](https://github.com/bbqsrc/cargo-ndk): `cargo install cargo-ndk --version 4.1.2 --locked`
- Network access for the initial Gradle, Maven, and Cargo dependency downloads

### Build and install a debug APK

```sh
ANDROID_HOME="$HOME/Android/Sdk" ./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk
```

Gradle builds the Rust native library and packages one APK per ABI under `app/build/outputs/apk/debug/`. To build just one architecture, pass `-PosmiumAbi=arm64-v8a`, `-PosmiumAbi=armeabi-v7a`, or `-PosmiumAbi=x86_64`.

### Run checks

```sh
(cd native && cargo fmt --all -- --check)
(cd native && cargo clippy --all-targets -- -D warnings)
(cd native && cargo test --all-targets)
ANDROID_HOME="$HOME/Android/Sdk" ./gradlew :app:test :app:lint :app:assembleDebug :app:assembleRelease
```

Release builds are signed only when signing credentials are supplied through the `OSMIUM_KEYSTORE`, `OSMIUM_STORE_PASSWORD`, `OSMIUM_KEY_ALIAS`, and `OSMIUM_KEY_PASSWORD` environment variables. The legacy `HELIUM_*` variable names are also supported. Keep signing credentials outside the repository.

### Publish a developer repository update

On the signing machine, build all three signed APKs. With `apksigner` and `fdroidserver` 2.4.6 on `PATH`, run `python tools/fdroid-repo.py` in the same Python environment as `fdroidserver` (with `qrcode` and Pillow installed). It uses the original `fdroid init` configuration and index keystore in `~/.local/share/osmium-fdroid/`. Keep both files private and backed up separately from the app signing key.

Attach `fdroid-repo.zip` and the three APKs from `app/build/outputs/apk/release/` to the same stable GitHub release. GitHub Pages checks the repository signature, index and APK hashes before publishing. The workflow never needs either signing key.

## Architecture

- **Rust (`native/`):** browser state, navigation and address resolution, local data, preferences, and action handling.
- **Kotlin (`app/src/main/java/`):** Android lifecycle, JNI, GeckoView sessions, downloads, intents, and platform integration.
- **Jetpack Compose:** browser UI, settings, libraries, and shared components.
- **GeckoView:** web rendering and browser-engine APIs.

## License

Osmium is licensed under [GPL-3.0](LICENSE). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for notices covering bundled dependencies.
