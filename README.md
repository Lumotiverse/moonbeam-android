# Moonbeam

A lean Android streaming client for a [Sunshine](https://github.com/LizardByte/Sunshine) PC with more than one monitor.
You watch one beam (monitor) at a time and swipe to the next.

Moonbeam is a fork of [Moonlight for Android](https://github.com/moonlight-stream/moonlight-android). It keeps Moonlight as it is
and adds a few features from [Artemis](https://github.com/ClassicOldSong/moonlight-android), plus a one-swipe monitor switch.
Every important action is one or two taps.

## What's different from Moonlight

* **Floating menu button**: always shown, starts top left, and you can drag it anywhere. It remembers where you put it.
  Tapping it opens the menu and shows Android's navigation bar.
* **Monitor switch button**: sits under the menu button. Press it and swipe right for the next monitor, or left for the previous one.
  It wraps round (1 → 2 → 3 → 1). It sends Sunshine's Ctrl+Alt+Shift+F1–F12 shortcuts.
  Set the monitor count (up to 12) and which number your main display is in Settings.
* **Menu**: Keyboard, Mouse/Touch, Settings (Task Manager, keyboard type, trackpad, monitor count, touchscreen mode,
  main monitor), Minimize and Disconnect.
* **Mouse modes, switchable mid-stream**: a natural laptop-style trackpad from Artemis (tap to click, double-tap to drag,
  two-finger tap or hold to right-click), Moonlight's original trackpad, or touchscreen mode. Touchscreen mode is absolute
  touch (two-finger tap right-clicks, four-finger tap middle-clicks) or real multi-touch.
* **Full PC keyboard** from Artemis, or Moonlight's own soft keyboard. A three-finger tap opens whichever one you choose.
* **Back button** disconnects and closes the game on the PC, after a confirm. Minimize in the menu pauses instead.

Features that need [Apollo](https://github.com/ClassicOldSong/Apollo) (clipboard sync, server commands) are left out. Moonbeam works with standard Sunshine.

## Install

Download `Moonbeam<version>.apk` from [Releases](https://github.com/Lumotiverse/moonbeam-android/releases) and open it on your phone.

Moonbeam uses its own app ID (`io.github.lumotiverse.moonbeam`), so it installs **beside** the Play Store Moonlight, not over it.
It pairs with your PC separately and keeps its own settings.

## Building

Releases are built by GitHub Actions (`.github/workflows/release.yml`). Pushing a tag such as `v0.1.0` builds a signed APK
and attaches it to a release. The version in the tag must match `versionName` in `app/build.gradle`.

To build it yourself:

* Install Android Studio and the Android NDK
* Run `git submodule update --init --recursive`
* Create `local.properties` with an `ndk.dir=` line pointing to your NDK
* Run `./gradlew assembleNonRootDebug` (prebuilt native dependencies download automatically)

## Credits

Moonbeam is built on the work of others:

* **[Moonlight for Android](https://github.com/moonlight-stream/moonlight-android)** by Cameron Gutman, Diego Waxemberg,
  Aaron Neyer, Andrew Hennessy and contributors. Almost all of this app is theirs.
* **[Artemis](https://github.com/ClassicOldSong/moonlight-android)** by ClassicOldSong and contributors. The floating button, game menu,
  full keyboard, natural trackpad, mouse mode switching, multi-touch and multi-finger gestures are adapted from Artemis.
* **[Sunshine](https://github.com/LizardByte/Sunshine)** by LizardByte, the host this app streams from.

Moonbeam is not affiliated with or endorsed by the Moonlight or Artemis projects. Please report Moonbeam problems here, not to them.

## Licence

GNU General Public License v3.0, the same as Moonlight and Artemis. See [LICENSE.txt](LICENSE.txt).
