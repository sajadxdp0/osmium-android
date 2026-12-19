<p align="center">
  <img src="osmium-mark.svg" alt="Osmium red O-ring mark" width="88">
</p>

<h1 align="center">Osmium Android</h1>

<p align="center">
  A privacy-minded Android browser with a Material 3 Expressive Jetpack Compose UI,
  a Rust-owned browser core, and Mozilla GeckoView.
</p>

<p align="center">
  <a href="https://github.com/sajadxdp0/osmium-android/releases/latest">Download the latest release</a>
  ·
  <a href="https://github.com/sajadxdp0/osmium-android">Source repository</a>
</p>

## Overview

Osmium Android is a lightweight browser built with a Material 3 Expressive Jetpack Compose interface. Rust owns browser state and browser logic, including navigation, address handling, persistence, and action handling. A small Kotlin layer connects Android lifecycle and platform APIs to Mozilla GeckoView, the web engine.

Osmium keeps the established Android application ID so existing installs can update in place and retain their local browser data; the visible app, namespace, Rust library, and repository are Osmium.

## Features

- Native Compose browser chrome with a consistent, hand-built Osmium icon system.
- Tabs with search, active-state treatment, close-all, per-tab desktop mode, and persistent named tab groups with filtering.
- Address/search bar with local bookmark and history suggestions, direct-search shortcuts (`!w`, `!yt`, `!gh`, `!r`, `!mdn`, `!so`), and clear connection status.
- GeckoView rendering with dedicated sessions, loading progress, first-content detection, crash/error recovery, fullscreen video, and reader mode for pages GeckoView identifies as readable.
- Find in page with match counts and previous/next navigation.
- Back, forward, reload/stop, home, bookmarks, recent history, sharing, and copy-link actions.
- DuckDuckGo, Kagi, Brave Search, and Startpage search providers.
- Android App Links for HTTP/HTTPS and safe handoff of external schemes to installed apps.
- Downloads preserve Gecko-authorized authenticated and POST responses. Images, audio, and video are saved into a private on-device Media library with category filters, offline open, sharing, and confirmed deletion; other downloads remain in Android Downloads.
- Light, dark, and system appearance; page text scaling from 85% to 150%.
- Optional full webpage accessibility tree for screen-reader navigation of complex controls; may use more memory on long pages.
- Local bookmarks/history, selective history removal, and separate history-only versus all-data clearing.
- Configurable tracking protection alongside restricted tracking cookies and Global Privacy Control.
- Android and site permission requests denied by default.
- GitHub release checks with pending/disabled state and repository/release links.

## Product principles

- **Quiet by default:** no feed, account, onboarding funnel, or engagement prompts.
- **Recover, don’t strand:** failed and crashed pages get a readable reason and direct retry/home actions.
- **Truthful privacy:** local storage is described as local; Osmium does not claim to be incognito, a VPN, or a tracker-free internet.
- **Native accessibility:** 48 dp minimum primary touch targets, selected/switch/button semantics, scalable text, and scrollable menus/settings. The optional full webpage accessibility tree exposes complex web controls to Android screen readers; site challenges remain user-completed.
- **Stable identity:** the README O-ring, launcher, in-app mark, icons, light theme, and dark theme share one brand system. Wallpaper colors do not override Osmium’s identity.

The new-tab page uses the address bar as the single search entry point, then surfaces saved sites and recent history. The tab switcher uses a responsive grid rather than fake page thumbnails. Privacy details distinguish implemented protections from unavailable features such as private tabs, extensions, and per-site permission controls.

Primary references: [Chrome Android New Tab page](https://support.google.com/chrome/answer/1103281?hl=en&co=GENIE.Platform%3DAndroid), [Material 3 icon buttons](https://m3.material.io/components/icon-buttons/guidelines), [Firefox mobile tab management](https://support.mozilla.org/en-US/kb/use-tabs-firefox-android), and [Brave Shields](https://support.brave.app/hc/en-us/articles/360017925372-What-is-Shields).

## Browser engine and privacy

Osmium embeds **Mozilla GeckoView** as its web engine. GeckoView's built-in tracking protection is not equivalent to filter lists or protections in other browsers. Reader mode uses GeckoView's page-extraction metadata and is offered only for pages GeckoView marks readable. Media downloads consume Gecko's authorized response stream and remain in Osmium's app-specific storage on this device; other downloads save through MediaStore on Android 10+ or app-specific external storage on Android 9. Osmium does not yet save full web pages for offline reading. Osmium does not include extensions, private tabs, or per-site permission controls.

Search queries are sent to the selected provider; recognized local `!bang` shortcuts route the query directly to the named destination instead. Tab groups and saved browser data stay on this device and are not synced. Downloaded media is stored under Osmium's app-specific files, is available offline in the Media library, and can be opened or shared without requesting broad storage permissions. Websites receive the requests needed to load pages. Bare localhost and private IP addresses default to HTTP for local and intranet pages; explicit URL schemes are preserved. HTTP pages are explicitly marked insecure. Location, camera, microphone, and other content permission requests are denied by default. Global Privacy Control asks sites not to sell or share browsing data, but sites choose whether to honor it.

## Architecture

- **Rust (`native/`):** browser state and logic, address resolution, bookmarks/history, preferences, persistence, action handling, and app behavior.
- **Kotlin (`app/src/main/java/`):** Android Activity lifecycle and JNI adapters for platform intents, update HTTP requests, GeckoView sessions/views, downloads, and browser tools.
- **Jetpack Compose:** Material 3 Expressive UI split into browser chrome, library, settings, menu, shared components, theme, brand, and custom-icon files.
- **GeckoView:** third-party browser engine and Android view/session implementation.

GeckoView is Android's `View`-based API, so Kotlin remains at the platform and engine boundary while Rust owns browser state and logic.

## Build requirements

- Android SDK Platform 37.2, Android NDK 29, and Android Build Tools compatible with AGP 9.4.
- JDK 17 or newer.
- Rust toolchain with `aarch64-linux-android`, `armv7-linux-androideabi`, and `x86_64-linux-android` targets, plus `cargo-ndk` (`cargo install cargo-ndk`).
- Network access to Google's Maven repositories, Mozilla's GeckoView Maven repository, and crates.io on first build.
- The Gradle wrapper downloads Gradle 9.9.2 the first time it runs if that version is not cached.

Gradle builds the Rust `cdylib` for arm64-v8a, armeabi-v7a, and x86_64 and packages it into the APK. The project uses Android Gradle Plugin 9.4.1, built-in Kotlin 2.4.10, GeckoView `160.0.20261116130455`, and the Rust crate in `native/`.

## Build and install

```sh
ANDROID_HOME="$HOME/Android/Sdk" ./gradlew :app:assembleDebug
```

The debug build emits one APK per supported ABI:

| Target device | APK |
| --- | --- |
| 64-bit ARM Android device | `app-arm64-v8a-debug.apk` |
| 32-bit ARM Android device | `app-armeabi-v7a-debug.apk` |
| x86_64 emulator | `app-x86_64-debug.apk` |

Install the x86_64 emulator build with:

```sh
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk
```

Run the Rust state tests and checks with `cargo fmt --all -- --check`, `cargo clippy --all-targets -- -D warnings`, and `cargo test --all-targets` from `native/`. Run Android unit tests, lint, and all debug/release APK builds with `ANDROID_HOME="$HOME/Android/Sdk" ./gradlew :app:test :app:lint :app:assemble`.

## References

- [Mozilla GeckoView consumer guide](https://firefox-source-docs.mozilla.org/mobile/android/geckoview/consumer/geckoview-quick-start.html)
- [Android NDK concepts](https://developer.android.com/ndk/guides/concepts)
- [Android adaptive icon guidance](https://developer.android.com/develop/ui/views/launch/icon_design_adaptive)

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for notices about embedded libraries. See [LICENSE](LICENSE) for the project license.
