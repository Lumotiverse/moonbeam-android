# Moonbeam

A lean Android streaming client for a [Sunshine](https://github.com/LizardByte/Sunshine) PC with more than one monitor.
You watch one beam (monitor) at a time and swipe to the next.

Moonbeam is a fork of [Moonlight for Android](https://github.com/moonlight-stream/moonlight-android). It keeps Moonlight as it is
and adds a few features from [Artemis](https://github.com/ClassicOldSong/moonlight-android), plus a one-swipe monitor switch.
Every important action is one or two taps.

## What's different from Moonlight

* **Floating menu button**: always shown, starts top left. The buttons are locked in place: hold the menu button to unlock
  them and drag to move (they turn see-through), hold again to lock. It remembers where you put them.
  Tapping it opens the menu and shows Android's navigation bar.
* **Monitor switch button**: sits under the menu button. Swipe or flick right on it for the next monitor, or left for the previous one.
  It wraps round (1 → 2 → 3 → 1). It sends Sunshine's Ctrl+Alt+Shift+F1–F12 shortcuts.
  Under Settings > Monitors, set the monitor count (up to 12), which number your main display is, and the swipe order.
  Sunshine numbers monitors the way Windows does, which may not match where they sit, so set the order to match your desk
  (e.g. 1 → 3 → 2). The "Monitor N" note after each swipe shows Sunshine's number for that screen.
  Hold the button for 1.5 seconds to bring the mouse cursor to the middle of the monitor you're viewing.
  You can hide the button under Settings > Monitors; the keyboard button moves up into its place.
* **Keyboard button**: below the monitor button, shows or hides the keyboard picked in Settings.
  Hold it for 1.5 seconds to show or hide the on-screen gamepad.
* **Options menu**: Mouse | Touch buttons, Settings (Monitors: count, main display, swipe order and hiding the monitor button; keyboard, trackpad,
  touch, FPS counter, auto rotate stream), Open Task Manager, Minimize and Disconnect. Back in a submenu goes up a level.
* **Mouse modes, switchable mid-stream**: a natural laptop-style trackpad from Artemis (tap to click, double-tap to drag,
  two-finger tap or hold to right-click), Moonlight's original trackpad, or touchscreen mode (absolute touch, or real
  multi-touch). A four-finger tap middle-clicks in every mode except multi-touch.
* **FPS counter**: optional, fixed at the bottom left, turned on in the in-stream Settings menu.
* **Auto rotate stream**: the stream starts ready for you to turn the top of your phone to the right. Turn it the other way and
  the stream turns 180° to match, even with Android's auto-rotate off. Turn this off in the in-stream Settings menu to keep it on the default side.
* **Battery**: a small icon in the top-right corner showing the phone's battery level, red below 20%, with a lightning bolt while charging.
* **Tap to wake, and a wake relay**: tapping a PC that shows as offline sends a wake packet straight away, then one
  every 10 seconds, 4 in all (the dialog counts the packets and seconds), and connects as soon as the PC is up. If there's
  no answer after 60 seconds it stops and suggests checking Sunshine on the PC. To wake it from outside your home network, long-press the PC, choose **Wake relay…** and enter the
  address of an always-on device at home that passes wake packets on, such as a Raspberry Pi or a Windows PC on
  Tailscale. See **[docs/WAKE_RELAY.md](docs/WAKE_RELAY.md)** for setting one up.
* **Full PC keyboard** from Artemis, or Moonlight's own soft keyboard. A three-finger tap opens whichever one you choose.
* **Back** closes the options menu (or goes up from a submenu) and does nothing during the stream; **long-press back** asks to disconnect. **Home** minimizes: the stream stops and the game keeps running. Minimize and Disconnect (which also closes the game on the PC, after a confirm) are in the options menu.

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
