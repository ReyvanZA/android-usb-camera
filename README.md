# USB Cam

An Android app (Android 8+) for UVC USB cameras. It uses [UVCAndroid](https://github.com/shiyinghan/UVCAndroid) over the USB host API, so it works even when the phone maker doesn't support external cameras.

**Current version: 0.7.0.** Download the APK from [Releases](../../releases).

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
