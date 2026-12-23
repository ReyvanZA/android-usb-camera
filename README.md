# USB Cam

An Android app (Android 8 and newer) that does two jobs with a camera plugged into the phone's USB port:

1. **USB video cameras** (webcams, capture cards, microscopes, endoscopes and other UVC devices): full-screen preview, full-resolution photos and MP4 video.
2. **Camera remote for stills cameras** (Canon, Nikon, Sony, Fujifilm and other cameras that speak PTP): change settings, fire the shutter, live view, time-lapse, bracketing, bulb and focus stacking, like a hardware remote.

It talks to the camera over the USB host API (video cameras through [UVCAndroid](https://github.com/shiyinghan/UVCAndroid)), so it works even on phones whose maker doesn't support external cameras.

**Current version: 0.9.3.** Download it from the [Releases](../../releases) page.

The app is in English, German, French, Spanish, Dutch and Simplified Chinese, and follows the phone's language. On Android 13 and newer you can also pick a language for this app alone under **Settings → Apps → USB Cam → Language**. The translations are machine-written and haven't been checked by native speakers; corrections are welcome.

See [FEATURES.md](FEATURES.md) for the full feature list and a map of the code.

| USB video camera | Camera remote |
|---|---|
| ![Main screen](docs/screenshots/main-camera.png) | ![Camera remote](docs/screenshots/remote.png) |

*The screenshots are rendered from the app's screen layouts, so the picture area is black where the camera image would be.*

## Contents
- [What you need](#what-you-need)
- [Install](#install)
- [Using a USB video camera](#using-a-usb-video-camera)
- [Using the camera remote (stills cameras)](#using-the-camera-remote-stills-cameras)
- [Sending a log when something goes wrong](#sending-a-log-when-something-goes-wrong)
- [Building from source](#building-from-source)
- [License](#license)

## What you need
- An Android phone or tablet on **Android 8.0 or newer** with USB host (OTG) support. Almost every phone from the last few years has it.
- A USB **OTG adapter or cable** that fits the phone (USB-C to USB-A adapter, or a USB-C to USB-C / micro-USB / mini-USB cable straight to the camera).
- One of:
  - a **USB video camera** (UVC), or
  - a **stills camera** with a USB port whose USB mode can be set to **PTP**, **PC Remote** or **Remote control** (not "Mass storage" / "MSC").

## Install

### On the phone (easiest)
1. On the phone, open the [Releases](../../releases) page and tap the newest `usbcam-<version>.apk` under **Assets** to download it.
2. Open the downloaded file (from the notification or the Files / Downloads app).
3. If Android says it can't install apps from this source, tap **Settings**, turn on **Allow from this source** for your browser or Files app, then go back and tap **Install**.
4. Google Play Protect may warn that the app is from an unknown developer. Tap **More details → Install anyway**.
5. Open **USB Cam**.

### From a computer with adb
1. On the phone: **Settings → About phone**, tap **Build number** seven times, then **Settings → Developer options → USB debugging** on.
2. Install the Android platform tools (`sudo apt install adb` on Linux Mint / Ubuntu, or the [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) download on Windows and macOS).
3. Plug the phone into the computer, accept the "Allow USB debugging?" prompt, then run:

   ```sh
   adb install -r usbcam-0.9.3.apk
   ```

### Updating
Install the new APK over the old one; settings and photos are kept.

If Android says **"App not installed"** or **"package conflicts with an existing package"**, the new APK was signed with a different key from the one on the phone (this happens once, going from 0.7.x to 0.8.x). Uninstall USB Cam first, then install the new version. Photos and videos stay in the gallery; app settings are reset.

### Permissions the app asks for
- **USB device access**, each time a new camera is plugged in. Tick "Open USB Cam when this device is connected" so it opens straight away next time.
- **Camera**: Android requires it for USB video cameras too.
- **Microphone**, only if you turn on video sound.
- **Storage**, only on Android 9 and older, to save photos and videos.
- **Notifications**, so a long camera-remote program can keep running with the screen off.

## Using a USB video camera

1. Plug the camera into the phone (through the OTG adapter if needed).
2. Android asks whether USB Cam may use the device: tap **OK**. USB Cam opens and shows the picture full screen at the camera's highest resolution.
3. The first time a new camera is used, USB Cam reads the modes it supports and reopens it at the best one. This takes a second or two.

![Main screen with a camera connected](docs/screenshots/main-camera.png)

**Screen layout**

| Where | Control | What it does |
|---|---|---|
| Bottom centre | White shutter button | Take a full-resolution photo (saved to *Pictures/USB Cam*) |
| Next to the shutter | Red record button | Start / stop video (saved to *Movies/USB Cam*), with a timer at the top |
| Bottom left | Thumbnail | Opens the gallery of everything USB Cam has saved. Tap to view, long-press to share or delete |
| Right edge | Vertical slider | Zoom 1–4× (pinch works too, double-tap toggles 1×/2×). Drag the picture to pan when zoomed; the small square top-left shows where you are |
| Right edge | Rotate | Turns the picture 90°. Photos and videos are saved the same way round |
| Right edge | Fit / fill | Show the whole picture, or fill the screen |
| Top right | Sliders icon | **Camera adjustments**: exposure, focus, white balance, brightness, contrast, gain, anti-flicker and more (only what the camera supports). Tap one to adjust it full screen by dragging left/right; **Reset** and **Done** at the bottom. Saved per camera |
| Top right | Document icon | The log, see [below](#sending-a-log-when-something-goes-wrong) |
| Top right | Gear | **Settings**: resolution and frame rate, photo quality, anti-blur (best of 1/3/5 shots), sharpening, video bitrate, video sound, mirror, keep screen on |
| Top right | Camera icon | Opens the camera remote |

Tips
- **Blurry photos?** Settings → Anti-blur takes 3 or 5 shots and keeps the sharpest. Sharpening adds extra crispness.
- **Video won't record at full resolution?** Some phones' encoders can't handle a camera's largest size. USB Cam offers the largest size the phone can record and switches to it.
- **Flicker under lights?** Camera adjustments → Anti-flicker → 50 Hz (Europe, Africa, most of Asia) or 60 Hz (Americas).
- If you leave the app while recording, it finishes saving the video before releasing the camera.

## Using the camera remote (stills cameras)

### Connect
1. On the camera, set the USB mode to **PTP** (Nikon, Pentax), **USB tether shooting** (Fujifilm), **PC (Tether)** (Panasonic), the PC control option offered when you plug in (Olympus / OM System), **PC Remote** (Sony), or leave the default (Canon EOS). Older cameras such as the Nikon D70s: **Setup menu → USB → PTP**.
2. Switch the camera on and plug it into the phone.
3. Allow USB access when asked. USB Cam opens on the main screen and switches to the **camera remote** by itself. You can also tap the camera icon on the main screen. The back arrow (top left) returns to the video camera screen.
4. The status line shows the camera's name and **Ready** when connected.

If it says it couldn't talk to the camera: switch the camera **off, wait 5 seconds, switch it on**, check its USB mode is PTP, and plug it in again. Some cameras need this after an interrupted connection.

### Shooting
![Camera remote screen, waiting for a camera](docs/screenshots/remote.png)

| Where | Control | What it does |
|---|---|---|
| Middle | Live view or last shot | Live view (Canon EOS, Nikon, Sony, Fujifilm, Panasonic and Olympus bodies that have it, with fps; untested, see below). On cameras without live view, each new photo is shown full screen as a review |
| Bottom, above the shutter | Settings chips | Mode, shutter speed, aperture, ISO, exposure compensation, white balance, focus mode. Tap one to pick a value; greyed out when the camera's dial controls it |
| Bottom centre | Shutter | Takes a picture with the current program. With the camera on **Bulb** and the *Single* program, tap once to open the shutter and again to close it |
| Right of the shutter | Program | Pick or edit a shooting program (below) |
| Bottom left | Last shot | Thumbnail of the newest photo |
| Top right | Histogram | Brightness or RGB histogram from live view or the last shot, with clipping warnings. Tap to cycle brightness / RGB / hidden |
| Top right | Live view | Turns live view on or off |
| Top right | Lightning | Flash mode (only if the camera reports one) |
| Top right | Document icon | The log |
| Top right | Gear | Menu: **Transfer photos to phone**, **If focus fails**, **About this camera** and more |
| Right edge | AF, near / far | Autofocus, or step the lens focus (long-press for bigger steps, double arrow for the biggest) |
| Right edge | ● REC | Start / stop movie recording on the camera |

### Shooting programs
Like a timer remote. Presets: **Single**, **Self-timer**, **Time-lapse**, **HDR 5**, **Star trails**, **Focus stack**. Or set your own:
- **Delay** before the first shot.
- **Frames** (0 = keep going until you tap Stop) and **interval** between them.
- **Bulb** time for each frame (camera in M or B).
- **Bracketing**: 3–9 shots, ⅓–3 EV apart (by shutter speed, otherwise exposure compensation).
- **Focus stacking**: moves the lens a set number of steps between frames.

Long programs keep running with the screen off. A notification shows progress and has a **Stop** button. Keep the phone charged for long time-lapses.

### Getting the photos onto the phone
Menu → **Transfer photos to phone** (or Settings → Camera remote):
- **Off**: photos stay on the camera's card (the review image is still shown).
- **JPEG only**: JPEGs are copied to *Pictures/USB Cam*.
- **JPEG and RAW**: RAW files go to *Download/USB Cam*.

Older cameras on USB 1.1 (such as the D70s) copy at about 1 MB/s, so a large JPEG takes a few seconds.

### What works on which camera
- **Nikon**: tested on a D70s (connect, settings, shutter, flash mode, review and transfer).
- **Canon EOS, Sony Alpha, Fujifilm, Panasonic, Olympus / OM System, bulb, bracketing, time-lapse, focus stacking, movie**: implemented but not yet tested on real hardware. Please send a log (below) if something misbehaves.
- **Pentax / Ricoh**: standard PTP settings and shutter, with the shutter speed read from Ricoh's own property where the body has it. Untested.
- **Other PTP cameras** (Leica, older bodies without a tether mode): standard PTP settings and shutter.

| Brand | Own protocol | Live view over USB | Tested on a camera |
|---|---|---|---|
| Nikon | Yes | Yes, on bodies that have it | D70s only (that body has no live view) |
| Canon EOS | Yes | Yes | No |
| Sony Alpha | Yes | Yes | No |
| Fujifilm | Yes | Yes, pauses for each shot | No |
| Panasonic Lumix | Yes | Yes | No |
| Olympus OM-D / OM System | Yes | Yes | No |
| Pentax / Ricoh | Partly (shutter speed) | Not available | No |

Live view is untested on every brand. The app says so the first time it starts on a camera, and switches live view off by itself if the camera sends no picture within 5 seconds.

## Sending a log when something goes wrong
USB Cam keeps its own log of what happened with the camera (USB details, every command sent to a stills camera, errors). You don't need a computer or adb, which helps because the camera is using the phone's USB port.

1. Make the problem happen (for example, plug in the camera and wait for the error).
2. Tap the **document icon** at the top right of the main screen or the camera remote screen. The **Log** screen opens.
3. Tap **Refresh** to load the newest lines.
4. Tap **Share** and pick an app (email, a messaging app, Google Drive…), or tap **Copy** and paste it into a message or bug report.
5. Say what you did and what you expected to happen.

To start fresh before trying again, tap **Clear**, reproduce the problem, then **Refresh** and **Share**.

The log starts with the app version, Android version, phone model and the USB devices the phone sees. It contains no photos, accounts or serial numbers. Read it before sharing it publicly if you want to be sure.

## Building from source
Requirements: JDK 17 and the Android SDK (platform 35, build-tools 35). Android Studio has both.

```sh
git clone https://github.com/ReyvanZA/android-usb-camera.git
cd android-usb-camera
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

`./build.sh` is the full release pipeline. It runs `leakcheck.sh` (no keys, passwords, email addresses, machine paths or code comments in the repository), the unit tests, Android lint, builds the debug APK signed with `signing/debug.keystore`, checks the signature, version and minSdk, and copies `usbcam-<version>.apk` to `dist/` (or `$OUT`). Bump `versionCode` / `versionName` in `app/build.gradle.kts` first.

Signing keys are never committed (`signing/`, `*.keystore`, `local.properties` are git-ignored and `leakcheck.sh` fails the build if one is tracked). A release key can be set up outside the repository in `~/.android/usbcam-signing.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.

- `minSdk` 26, `targetSdk` / `compileSdk` 35, Kotlin 2.0, AGP 8.7
- Package: `com.greenlight.usbcam`
- Unit tests: plain JUnit in `app/src/test` (PTP parsing, camera drivers' value decoding, exposure labels, programs and bracketing, preview maths, saved settings, image maths, plus a source scan that guards against resource leaks: receivers, executors, wake locks, USB connections, media objects and cursors are always released).

## License
Copyright © 2026 ReyvanZA.

USB Cam is free software licensed under the **[GNU GPL v3.0 or later](LICENSE)**. Anyone who distributes a modified version must publish its full source code under the same license.

There is one **additional term (GPL section 7(b))**. Every fork or redistribution must keep this credit in its README and the app's About/legal notices:

> Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera

See [NOTICE](NOTICE) for the full terms and third-party licenses.
