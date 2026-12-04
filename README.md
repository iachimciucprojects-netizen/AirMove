<p align="center"><strong>English</strong> · <a href="README.ru.md">Русский</a></p>

<p align="center">
  <img src="docs/air-move-banner.svg" width="960" alt="Air Move: Your wrist is the mouse. Point. Click. Present.">
</p>

# Air Move

**Turn your Wear OS watch into a Bluetooth air mouse, media remote and button deck.** Point your wrist to move the cursor, tap the watch to click, or turn your palm to drag. Play music, change the volume, flip slides and switch apps from round buttons on the watch. Your computer sees a standard Bluetooth mouse and keyboard, so there’s no companion app to install.

[**⬇ Download APK**](https://github.com/iachimciucprojects-netizen/AirMove/releases/latest/download/AirMove-1.1.0.apk) · [**Quick start**](#quick-start) · [**Report your setup**](https://github.com/iachimciucprojects-netizen/AirMove/issues/new) · [**Star on GitHub**](https://github.com/iachimciucprojects-netizen/AirMove)

**Tested setup:** TicWatch Pro 5 (Wear OS 4) + MacBook Pro. Other watch and computer combinations welcome.

## Quick start

**Easiest:** [download AirMove-1.1.0.apk](https://github.com/iachimciucprojects-netizen/AirMove/releases/latest/download/AirMove-1.1.0.apk) (0.5 MB), turn on Wi-Fi debugging on the watch (Settings → Developer options) and run `adb install -r AirMove-1.1.0.apk`. No computer? Install it from your phone with an app such as Wear Installer or Bugjaeger. Then go to step 3.

**From source:**

1. Clone the repository and open it in Android Studio. Install the Android SDK 34, NDK, and CMake components the project requests. The Gradle daemon is configured for JetBrains JDK 21; the app is written in Kotlin (plus C++ for sensor fusion), targets JVM 17 and uses no libraries beyond the Kotlin standard library.
2. Build and run the app on a paired Wear OS watch from Android Studio. If ADB is already connected to the watch, you can also install a debug build from the terminal:

```sh
git clone https://github.com/iachimciucprojects-netizen/AirMove.git
cd AirMove
sh ./gradlew :app:installDebug
```

3. Open **Air Move** on the watch. Tap the devices icon, leave Bluetooth settings open on your computer, and pair from the watch.
4. Point your wrist to move the cursor and tap the watch face to click.

The watch needs Wear OS 3+ (Android 11+) and Bluetooth HID Device support. The current build targets `armeabi-v7a`; watches that cannot run 32-bit ARM apps are not supported by this build.

## Controls

| Gesture | Action |
| --- | --- |
| Point your wrist | Move the cursor; adjust sensitivity and smoothing in settings |
| Tap / double-tap the watch | Left-click / double-click by default |
| Turn your palm up and back | Grab; repeat to drop |
| Hold your palm up briefly | Previous slide |
| Pinch with your palm up | Next slide |
| Rotate the crown | Scroll |
| Hold the mouse icon | Pause or resume Air Move so you can switch back to your computer’s mouse |

Gestures can be remapped. Air Move remembers the last computer and can reconnect when you reopen it. **Pinch-to-click is experimental**; tap to click is the default. Pinches are recognised on the watch by a small gradient-boosted model over accelerometer and gyroscope data (no internet needed); it currently catches about half of deliberate pinches. A built-in recorder and pinch test collect local samples to retrain it with [tools/train_pinch3.py](tools/train_pinch3.py).

## Button deck

<p align="center">
  <img src="docs/deck.webp" width="840" alt="Three deck pages on the watch: music, slides and windows">
</p>

Tap the grid icon on the left of the main screen. Swipe sideways between three pages; the crown does the most useful thing on each:

| Page | Buttons | Crown |
| --- | --- | --- |
| **Music** | Play / pause, previous and next track, volume up and down, mute | Volume |
| **Slides** | ← → ↑ ↓, Space, start the show (⌘ Enter / F5), Esc | Previous / next slide |
| **Windows** | ⌘ Tab (tap again to walk through apps), all windows, desktop, the desktop on the left or right, screenshot, lock, search, close tab | Walk through apps |

The buttons are plain Bluetooth keyboard and media keys, so nothing is installed on the computer. Pick **Mac** or **Windows** in settings: on Windows the same buttons send Alt Tab, Win Tab, Win D, Win L and so on. **Updating from 1.0.x:** the computer remembers the old key layout, so forget the watch in the computer's Bluetooth settings and pair again once, or the media keys won't work.

On macOS, if Bluetooth pairing switches the microphone or speakers to the watch, run `swift mac-audio-back.swift` to switch back to your built-in devices.

## Help test Air Move

If it works on your setup, a star helps other Wear OS users find it. To report what works or what doesn’t, [open an issue](https://github.com/iachimciucprojects-netizen/AirMove/issues/new) with your watch model, Wear OS version, computer OS, and the gestures you tested.

## Source, privacy, and credits

- Watch code (Kotlin, C++): [app/](app/) · Gesture training tools: [tools/](tools/)
- Sensor recordings stay on the watch until you copy them. See [PRIVACY.md](PRIVACY.md).
- [Apache License 2.0](LICENSE). Built on [WearMouse](https://github.com/ginkage/wearmouse) by Ivan Podogov.
