## Overview

Satfix is an app for Android that keeps the GPS fix at all times when activated. This allows the GPS to be usable at key moments instead of potentially waiting minutes for a GPS fix. The original app was tested with Android 4.4, 9, and 13. This fork targets Android 17 (API 37) and supports Android 5.0 and newer. The app is light weight and its only library is Material Components.

## Changes in this fork

- Notification offering to turn GPS off after the GPS fix stops (optional, in Settings)
- Optional auto off when the battery drops to a chosen level (5-40% or custom, default 15%)
- GPS and Keep GPS Fix toggles stacked on the main page; Keep GPS Fix asks you to turn GPS on first; the "turn off fix after" timer lives in Settings
- "Lock GPS" is now called "Keep GPS Fix" everywhere (the app is now called Satfix)
- Power mode setting: GPS update every 1 (default), 5, 10 or 15 seconds, with a warning
- Low battery auto off is a dropdown; settings gear on the right; notification uses the tile icon
- Material 3 design and a new satellite app icon (adaptive, with themed monochrome version)
- Mode dropdown in Settings (gear icon, top left): System default, Light, Dark and High contrast dark (pure black)
- Color palettes in Settings with round previews: Dynamic (wallpaper, Android 12+) and 11 fixed Material 3 palettes
- Optionally turns Keep GPS Fix off automatically when GPS is turned off (in Settings)
- Pressing Keep GPS Fix (app, tile or widget) while GPS is off starts it automatically once GPS is on
- GPS on/off switch that matches the system location setting
- Satellite icon for the tile and widget, with a slash through it when the GPS fix is off
- "Add Quick Settings tile" and "Add home screen widget" buttons on the main page (system prompt on Android 13+ for the tile and Android 8+ for the widget, instructions on older versions)
- Quick Settings tile that changes when the GPS fix is on or off, to see and toggle the GPS fix (turning it on briefly opens the app, because Android only lets a location service start while the app is visible)
- Home screen widget (1x1, resizable) with a one-tap GPS fix toggle
- Stop and +10 min buttons in the notification, which also shows the time left
- Extra status info: accuracy, time of last fix and time to first fix
- Auto-off timer for the GPS fix (5, 10, 15, 30, 45 minutes, 1, 3, 6 hours or custom)
- Updated build tooling (Android Gradle Plugin 9, Gradle 9) and targets Android 17
- Updated permission and foreground service handling for current Android versions

## Download
to be

## License

[Licensed under GPL v2](LICENSE.md)

This is a fork of [MrRar/gps_locker](https://github.com/MrRar/gps_locker), which is licensed under GPL v2. This fork keeps the same license.

Some code is from [GPS Logger](https://github.com/mendhak/gpslogger)