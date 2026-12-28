# Digger Classic for Android

An authentic native Android port of **Digger** (Windmill Software, 1983), powered directly by the exact open-source **Digger Remastered** C engine ([`sobomax/digger`](https://github.com/sobomax/digger), originally reverse-engineered by Andrew Jenner at [digger.org](https://www.digger.org)).

This is **not** a remake — it compiles the genuine C game logic, original 16-color VGA sprites (`vgagrafx.c`), bitmap font (`alpha.c`), title screen (`title_gz.c`), all 8 classic levels (`game.c`), Nobbin/Hobbin AI, gold bag physics, bonus mode, and original PC-speaker synthesizer (`newsnd.c`, `soundgen.c` — Popcorn theme, William Tell bonus, Chopin Funeral March, and SFX) natively into `libdigger.so` via Android NDK, adding responsive mobile swipe controls.

## Features

- **100% Authentic Classic Digger Engine**: Exact gameplay, sprites, physics, levels, high-score persistence, and synthesized PC-speaker music & sound effects.
- **Mobile Swipe Controls**:
  - **SWIPE mode (default)**: Swipe up, down, left, or right anywhere on the game screen or the dedicated swipe pad to steer Digger smoothly. Keep your finger down and bend your swipe to turn corners seamlessly without lifting. Tap **STOP** to halt, or tap **FIRE** (or tap the screen) to shoot fireballs.
  - **HOLD mode**: Toggle to `HOLD` if you prefer Digger to move only while dragging and stop immediately on finger lift.
  - **Optional D-PAD mode**: Toggle `D-PAD` on the swipe pad for directional tap control.
  - **Hardware keyboard / gamepad support**: Arrow keys, WASD, D-Pad, Space/Enter, and F1 also work.
- **Retro Display & Audio Controls**:
  - Pixel-perfect nearest-neighbor 640×400 scaling in both Portrait and Landscape.
  - Classic **VGA** 16-color palette (default) and optional **CGA** 4-color retro palette toggle.
  - Music toggle (`MUS`), SFX toggle (`SFX`), game speed (`SPD-` / `SPD+`), Pause, Mode select (1P / 2P / Gauntlet), and automatic on-screen keypad for entering high-score initials.

## Installing the APK

Download the pre-built signed APK directly from [`releases/digger-classic-v1.0.0.apk`](https://github.com/arthurvaverko/digger-classic-android/raw/main/releases/digger-classic-v1.0.0.apk) (or from the [Releases](https://github.com/arthurvaverko/digger-classic-android/releases) page) and install it on any Android 7.0+ (API 24+) device (`arm64-v8a`, `armeabi-v7a`, and `x86_64` ABIs included).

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
- Android native backend (`android_vid.c`, `android_snd.c`, `android_kbd.c`, `android_timer.c`, `android_jni.c`) and Kotlin swipe UI included in this repository.
