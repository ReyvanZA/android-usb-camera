# USB Cam

An Android app (Android 8+) for UVC USB cameras. It uses [UVCAndroid](https://github.com/shiyinghan/UVCAndroid) over the USB host API, so it works even when the phone maker doesn't support external cameras.

**Current version: 0.7.1.** [Download the latest APK](../../releases/latest). Older versions are on the [Releases](../../releases) page.

## Highlights
- Detects the camera on plug-in and opens it at its native resolution and highest frame rate
- Full-resolution JPEG photos with anti-blur (best-of-N by sharpness) and optional sharpening
- H.264 MP4 video with optional mic audio and auto/fixed bitrate
- Zoom (1–4×), pan, rotate, fit/fill, all applied in the renderer so captures match the preview
- Per-camera adjustments (exposure, focus, white balance, gain…) that are remembered
- In-app gallery of photos and videos

See [FEATURES.md](FEATURES.md) for the full feature list and code map.

## Building
Open the project in Android Studio (AGP 8.7.3, Kotlin 2.0.21, JDK 17) and run the `app` module.

- `minSdk` 26, `targetSdk` / `compileSdk` 35
- Package: `com.greenlight.usbcam`

## License
Copyright © 2026 ReyvanZA.

USB Cam is free software licensed under the **[GNU GPL v3.0 or later](LICENSE)**. Anyone who distributes a modified version must publish its full source code under the same license.

There is one **additional term (GPL section 7(b))**. Every fork or redistribution must keep this credit in its README, its source file headers and the app's About/legal notices:

> Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera

See [NOTICE](NOTICE) for the full terms and third-party licenses.
