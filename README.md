<p align="center"><b>English</b> · <a href="docs/README.de.md">Deutsch</a> · <a href="docs/README.fr.md">Français</a> · <a href="docs/README.es.md">Español</a> · <a href="docs/README.nl.md">Nederlands</a> · <a href="docs/README.zh.md">简体中文</a></p>

<p align="center"><img src="docs/icon.svg" width="96" alt=""></p>

<h1 align="center">USB Cam: USB camera app for Android</h1>

<p align="center">Connect a USB webcam, microscope, endoscope or HDMI capture card to your Android phone to view it, take photos and record video, or control a stills camera over USB. Free, open source, no root needed.</p>

<p align="center">
<a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><img src="https://img.shields.io/github/v/release/ReyvanZA/android-usb-camera?color=1B5E20" alt="Download the newest version"></a>
<img src="https://img.shields.io/badge/Android-8.0%2B-1B5E20" alt="Android 8.0+">
<a href="LICENSE"><img src="https://img.shields.io/badge/GPL-3.0--or--later-1B5E20" alt="GPL-3.0-or-later"></a>
</p>

<p align="center"><a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><b>Download the newest version</b></a></p>

![USB video cameras](docs/screenshots/main.webp)

| Adjusting contrast on a USB video camera | Time-lapse on a Nikon D70s |
|---|---|
| ![Adjusting contrast on a USB video camera](docs/screenshots/adjust-en.webp) | ![Time-lapse on a Nikon D70s](docs/screenshots/remote-en.webp) |
| **Capture tools** | **Time-lapse with grid, level and focus peaking** |
| ![Capture tools](docs/screenshots/tools-en.webp) | ![Time-lapse with grid, level and focus peaking](docs/screenshots/aids-en.webp) |

<sub>The screens are drawn from the app's own layouts. The flower and the lake are illustrations, not photos taken with the app.</sub>

## What it does

### USB video cameras
Webcams, HDMI capture cards, USB microscopes, endoscopes (inspection cameras) and other UVC devices, connected through USB OTG.

- Full-screen preview with zoom, pan, rotation and mirroring
- Photos at the camera's full resolution; the app can take 3 or 5 shots and keep the sharpest
- MP4 video, with sound if you want it
- Exposure, focus, white balance, brightness, contrast, anti-flicker and more, remembered for each camera
- Self-timer, time-lapse and photos or video when something moves
- Shutter on the volume keys or a Bluetooth clicker
- Grid, level, focus peaking and overexposure stripes
- Watch the picture live in a browser on another device on the same Wi-Fi, or in a small window over other apps
- Location and date in photos, if you switch it on

### Remote control for stills cameras
Tethered control from the phone for Nikon, Canon, Sony, Fujifilm and other DSLR and mirrorless cameras that speak PTP over USB. Only a Nikon D70s has been tested so far.

- Change shutter speed, aperture, ISO, exposure compensation and white balance from the phone
- Self-timer, time-lapse, HDR bracketing, star trails, bulb and focus stacking
- Long programs keep running with the screen off
- Each new photo is shown on the phone with a histogram, and can be copied to it as JPEG or JPEG and RAW
- Live view on cameras that offer it over USB

USB Cam talks to the camera directly over USB, so it also works on phones whose maker left out support for external cameras. The app itself is in English, German, French, Spanish, Dutch and Simplified Chinese.

## Which stills cameras work
So far only a Nikon D70s has been tested. Support for the other brands is written but untested, and waits for someone with such a camera to try it. Reports are very welcome.

| Brand | USB mode to choose on the camera | Live view | Tested |
|---|---|---|---|
| Nikon | PTP | Yes, untested | D70s |
| Canon EOS | Leave the default | Yes, untested | No |
| Sony Alpha | PC Remote | Yes, untested | No |
| Fujifilm | USB tether shooting | Yes, untested | No |
| Panasonic Lumix | PC (Tether) | Yes, untested | No |
| Olympus / OM System | The PC control option shown when you plug in | Yes, untested | No |
| Pentax / Ricoh | PTP | No | No |
| Other PTP cameras | PTP | No | No |

## What you need
- A phone or tablet with Android 8.0 or newer and USB host (OTG) support
- A USB OTG adapter or a cable that fits both the phone and the camera
- A USB video camera (UVC), or a stills camera that supports PTP

## Install
1. On the phone, open the [newest release](https://github.com/ReyvanZA/android-usb-camera/releases/latest) and download the `.apk` file under **Assets**.
2. Open the file. If Android asks, allow your browser or file manager to install apps.
3. Google Play Protect may warn that it does not know the developer. You can choose to install anyway.

To update, install the new file over the old version. Your settings and photos are kept. If Android reports a package conflict, uninstall the old version first: your photos and videos stay, but the app's settings are reset.

## Quick start
- **USB video camera:** plug it in, tap **OK** when Android asks for USB access, and the picture appears. The white button takes a photo, the red button records video.
- **Capture tools:** tap the stopwatch icon at the top right for the timer, time-lapse, motion capture, live sharing, the small window and the picture aids.
- **Stills camera:** set its USB mode as shown in the table above, switch it on and plug it in. The app opens the **Camera remote** screen by itself. Tap a setting to change it, tap the program button to set up a time-lapse or another series.

If the camera does not answer, switch it off, wait 5 seconds, switch it on and plug it in again.

## Something not working?
Open **Settings** (the gear at the top right) and tap **Show the log** near the bottom. Tap **Refresh**, then **Share** or **Copy**, and add it to a [new issue](https://github.com/ReyvanZA/android-usb-camera/issues/new) with what you did and what you expected. The log is in English and holds no photos, accounts or serial numbers. No computer is needed.

## More
- [User guide](docs/GUIDE.md): every button and setting explained
- [Feature list and code map](docs/FEATURES.md)
- [Building from source](docs/BUILDING.md)

## License
Copyright © 2026 ReyvanZA. USB Cam is free software under the [GNU GPL v3.0 or later](LICENSE). Anyone who distributes a modified version must publish its source code under the same license and keep this credit in the README and in the app:

> Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera

See [NOTICE](NOTICE) for the full terms and third-party licenses.
