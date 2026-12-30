# Digger Classic for Android

An authentic native Android port of **Digger** (Windmill Software, 1983), powered directly by the exact open-source **Digger Remastered** C engine ([`sobomax/digger`](https://github.com/sobomax/digger), originally reverse-engineered by Andrew Jenner at [digger.org](https://www.digger.org)).

This is **not** a remake — it compiles the genuine C game logic, original 16-color VGA sprites (`vgagrafx.c`), bitmap font (`alpha.c`), title screen (`title_gz.c`), all 8 classic levels (`game.c`), Nobbin/Hobbin AI, gold bag physics, bonus mode, and original PC-speaker synthesizer (`newsnd.c`, `soundgen.c` — Popcorn theme, William Tell bonus, Chopin Funeral March, and SFX) natively into `libdigger.so` via Android NDK.

## Controls (Fullscreen Landscape)

- **Fullscreen Landscape Only**: Zero clutter — no on-screen D-pad or bulky button overlays covering the screen.
- **Swipe to Move**: Swipe up, down, left, or right anywhere on the screen to steer Digger. A zero-deadzone peak-tracking anchor lets you reverse or bend corners seamlessly without lifting, with instant on-screen directional arrow + haptic feedback.
- **Press to Fire**: Tap or press anywhere on the screen to shoot a fireball (or press with a second finger while swiping to fire mid-move!), with instant fiery press-ripple feedback and a subtle corner direction + fireball-ready indicator. On the title screen, tap or swipe anywhere to start.
- **Quick Menu (`☰`)**: A tiny translucent button in the top-right corner opens Pause/Resume, Music/SFX toggles, VGA/CGA palette, Speed `-`/`+`, Mode (1P/2P/Gauntlet), and Return to Title.
- **Hardware Keyboard / Gamepad**: Arrow keys, WASD, D-Pad, Space/Enter, and F1 also work.

## Installing the APK

Download the pre-built signed APK directly from [`releases/digger-classic-v1.2.1.apk`](https://github.com/arthurvaverko/digger-classic-android/raw/main/releases/digger-classic-v1.2.1.apk) (or from the [Releases](https://github.com/arthurvaverko/digger-classic-android/releases) page) and install it on any Android 7.0+ (API 24+) device (`arm64-v8a`, `armeabi-v7a`, and `x86_64` ABIs included).

## Building from Source

Requirements:
- JDK 17+
- Android SDK (API 35)
- Android NDK `27.2.12479018`
- CMake `3.22.1`

```bash
./gradlew test assembleRelease
```

The signed APK will be generated at:
`app/build/outputs/apk/release/app-release.apk`

## Credits & Licensing

- Original **Digger** (1983) by Windmill Software Inc.
- **Digger Remastered** reverse-engineered C source code by Andrew Jenner (`digger.org`) and Maksym Sobolyev (`sobomax/digger`), licensed under Public Domain, Beer-Ware, 2-clause BSD, and GNU GPL v2 (see individual source files under `app/src/main/cpp/digger/`).
- Android native backend (`android_vid.c`, `android_snd.c`, `android_kbd.c`, `android_timer.c`, `android_jni.c`) and Kotlin fullscreen swipe UI included in this repository.
