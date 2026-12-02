# Air Move

Turn a Wear OS watch into a Bluetooth air mouse and presentation remote for your computer.
Point with your wrist to move the cursor, tap the watch to click, and turn your palm to drag
or switch slides. No software is needed on the computer: the watch pairs as a regular
Bluetooth mouse and keyboard (Mac, Windows, Linux, Chrome OS, Android TV).

Tested on a TicWatch Pro 5 (Wear OS 4) with a MacBook Pro.

## Features

- **Air mouse**: the cursor follows your wrist, with adjustable sensitivity and smoothing.
- **Round main screen**: the ring lights up when a computer is connected; the mouse in the
  middle is the click pad. It turns dark while pressed, while off, or while dragging.
- **On / off**: press and hold the mouse to switch the watch off and use your computer's own
  mouse; hold again to switch it back on.
- **Clicks**: tap = left click, double tap = double click. Every gesture can be remapped
  (left/right/middle click, double click, drag, arrow keys, space, enter, escape, pause).
- **Drag with the wrist only**: turn your palm up and back to grab (left button held), move
  your hand, turn the palm again to drop.
- **Slides**: hold the palm up for about a second = previous slide; pinch with the palm up =
  next slide.
- **Rotating crown** scrolls.
- **Auto-reconnect** to the last computer; the connection stays alive with the screen off.
- **Pinch to click (experimental)**, plus a data recording screen (guided pinch scenarios,
  no-pinch scenarios and an error test) to collect data for training a pinch detector.
- **First-run intro** explaining how to connect, click and switch slides.

## Getting started

1. Build and install the app on the watch (Android Studio, or `./gradlew assembleDebug` and
   `adb install`).
2. Open the app, tap the devices icon at the top, and pair your computer from the watch
   (keep the computer's Bluetooth settings open).
3. Next time, just open the app: it reconnects to the last computer on its own.
4. Use the gear at the bottom for settings and gesture actions.

macOS tip: when the watch connects, macOS may switch its microphone and speakers to the
watch. Run `swift mac-audio-back.swift` to switch back to the built-in devices.

## Source code

- `bluetooth/`: HID device emulation (report descriptor, Bluetooth HID Device API).
- `input/`: mouse and keyboard input, gesture detectors (palm flip, pinch), settings.
- `sensors/`: orientation tracking used for the cursor.
- `ui/round/`: round main screen, settings, intro and data recording screens.
- `tools/`: Python scripts to load recordings and train a pinch detector.

## Requirements

Wear OS 3 or newer (Android 11+, minSdk 30) with Bluetooth HID Device support.

## Privacy

Air Move sends nothing anywhere. Sensor recordings stay on the watch until you copy them off.

## License and credits

Apache License 2.0, see [LICENSE](LICENSE). Built on the original WearMouse by Ivan Podogov.
