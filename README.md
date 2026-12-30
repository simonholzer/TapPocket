# TapPocket

Control your music by tapping the back of your phone, even while it is in your pocket with the screen off.

**[⬇ Download the APK](../../releases/latest/download/TapPocket.apk)** (Android 12 or newer)

<img src="docs/screenshot-1.png" width="260" alt="Main screen with tap test and patterns"> <img src="docs/screenshot-2.png" width="260" alt="History and settings">

## What it does

- Tap twice for the next song, three times to hear the time. You can change both.
- 8 tap patterns, such as 2×, 3× or 2× · pause · 2×
- Actions: next or previous song, pause/play, announce time, date or battery level, volume, flashlight
- Adjustable sensitivity, with a live meter and a history of what was triggered
- English and German
- No ads and no internet access

## Setup

1. Open the APK on your phone and allow the installation. On Samsung phones you may have to turn off *Auto Blocker* for a moment.
2. Turn TapPocket on and allow it to run in the background.
3. Tap your phone through your pocket and pull the handle so that your taps just pass it.

By default it only reacts while music is playing and the screen is off. Strong movement can trigger it by accident; if that happens, pull the handle further right.

## Build

`./build.sh` needs a JDK, `tools/r8.jar`, the Android 17 `android.jar` in `tools/sdk37` and `ANDROID_TOOLS` pointing to the Android tools. The script is written for ARM Linux.

## License

[MIT](LICENSE)
