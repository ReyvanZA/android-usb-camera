# USB Cam user guide

Every button and setting in the app. For a short introduction, see the [README](../README.md).

## Contents
- [What you need](#what-you-need)
- [Install](#install)
- [Language](#language)
- [Using a USB video camera](#using-a-usb-video-camera)
- [Using the camera remote (stills cameras)](#using-the-camera-remote-stills-cameras)
- [Sending a log when something goes wrong](#sending-a-log-when-something-goes-wrong)

## What you need
- An Android phone or tablet on **Android 8.0 or newer** with USB host (OTG) support. Almost every phone from the last few years has it.
- A USB **OTG adapter or cable** that fits the phone (USB-C to USB-A adapter, or a USB-C to USB-C / micro-USB / mini-USB cable straight to the camera).
- One of:
  - a **USB video camera** (UVC), or
  - a **stills camera** with a USB port whose USB mode can be set to **PTP**, **PC Remote** or **Remote control** (not "Mass storage" / "MSC").

## Install

### On the phone (easiest)
1. On the phone, open the [Releases](https://github.com/ReyvanZA/android-usb-camera/releases) page and tap the newest `usbcam-<version>.apk` under **Assets** to download it.
2. Open the downloaded file (from the notification or the Files / Downloads app).
3. If Android says it can't install apps from this source, tap **Settings**, turn on **Allow from this source** for your browser or Files app, then go back and tap **Install**.
4. Google Play Protect may warn that the app is from an unknown developer. Tap **More details → Install anyway**.
5. Open **USB Cam**.

### From a computer with adb
1. On the phone: **Settings → About phone**, tap **Build number** seven times, then **Settings → Developer options → USB debugging** on.
2. Install the Android platform tools (`sudo apt install adb` on Linux Mint / Ubuntu, or the [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) download on Windows and macOS).
3. Plug the phone into the computer, accept the "Allow USB debugging?" prompt, then run:

   ```sh
   adb install -r usbcam-<version>.apk
   ```

### Updating
Install the new APK over the old one; settings and photos are kept.

If Android says **"App not installed"** or **"package conflicts with an existing package"**, the APK was signed with a different key from the one on the phone. This happens once if you have version 0.8.17 or an app you built yourself: uninstall USB Cam first, then install the new version. Photos and videos stay in the gallery; app settings are reset. Version 0.7.1 and all releases from 0.9.2 on share the same key and update in place.

### Permissions the app asks for
- **USB device access**, each time a new camera is plugged in. Tick "Open USB Cam when this device is connected" so it opens straight away next time.
- **Camera**: Android requires it for USB video cameras too.
- **Microphone**, only if you turn on video sound.
- **Storage**, only on Android 9 and older, to save photos and videos.
- **Location**, only if you turn on saving the location in photos and videos.
- **Notifications**, so a long camera-remote program can keep running with the screen off.

## Language
The app is in English, German, French, Spanish, Dutch and Simplified Chinese, and follows the phone's language. On Android 13 and newer you can also pick a language for this app alone under **Settings → Apps → USB Cam → Language**. The translations are machine-written and haven't been checked by native speakers; corrections are welcome.

## Using a USB video camera

1. Plug the camera into the phone (through the OTG adapter if needed).
2. Android asks whether USB Cam may use the device: tap **OK**. USB Cam opens and shows the picture full screen at the camera's highest resolution.
3. The first time a new camera is used, USB Cam reads the modes it supports and reopens it at the best one. This takes a second or two.

With two video cameras on a USB hub, the one in use keeps the screen. The other takes over when you unplug the first.

![Main screen with a camera connected](screenshots/main.webp)

**Screen layout**

The shutter, record and gallery buttons are at the bottom when you hold the phone upright, and in a column on the right when you hold it sideways.

| Where | Control | What it does |
|---|---|---|
| Capture buttons | White shutter button | Take a full-resolution photo (saved to *Pictures/USB Cam*). The gallery thumbnail changes to the new photo when it is saved |
| Next to the shutter | Red record button | Start / stop video (saved to *Movies/USB Cam*), with a timer at the top |
| Next to the shutter | Thumbnail | Opens the gallery of everything USB Cam has saved, grouped by day. Tap to view, long-press to share or delete |
| Right edge | Vertical slider | Zoom 1–4× (pinch works too, double-tap toggles 1×/2×). Drag the picture to pan when zoomed; the small square top-left shows where you are |
| Right edge | Rotate | Turns the picture 90°. Photos and videos are saved the same way round |
| Right edge | Fit / fill | Show the whole picture, or fill the screen |
| Top right | Camera icon | Opens the camera remote |
| Top right | Stopwatch icon | **Capture tools**: timer, motion capture, showing the picture on another device, small window, grid, level, focus peaking and zebra. See [below](#capture-tools) |
| Top right | Sliders icon | **Camera adjustments**: exposure, focus, white balance, brightness, contrast, gain, anti-flicker and more (only what the camera supports). Tap one to adjust it full screen by dragging left/right; **Reset** and **Done** at the bottom. Saved per camera |
| Top right | Gear | **Settings**: resolution and frame rate, mirror, photo quality, anti-blur (best of 1/3/5 shots), sharpening, date and location, video bitrate and sound, copying photos from a stills camera, volume keys, small window, keep screen awake, show camera info, and the log (see [below](#sending-a-log-when-something-goes-wrong)) |

Tips
- **Blurry photos?** Settings → Anti-blur takes 3 or 5 shots and keeps the sharpest. Sharpening adds extra crispness.
- **Video won't record at full resolution?** Some phones' encoders can't handle a camera's largest size. USB Cam offers the largest size the phone can record and switches to it.
- **Flicker under lights?** Camera adjustments → Anti-flicker → 50 Hz (Europe, Africa, most of Asia) or 60 Hz (Americas).
- If you leave the app while recording, it finishes saving the video before releasing the camera.

### Capture tools
Tap the stopwatch icon at the top right. Scroll the list for zebra and the level.

![The capture tools list](screenshots/tools-en.webp)

- **Timer and time-lapse**: pick **Single**, **Self-timer 10 s** or **Time-lapse**, or set your own delay, number of photos (0 = until you stop) and seconds between them, then press the shutter button. The button shows **STOP** while it runs, and the progress is at the top left. Three failed photos in a row end the series. Tick **Save time-lapse as a video** to get one 30 fps MP4 in *Movies/USB Cam* instead of single photos; the file is written when the series ends. The screen stays on; if you leave the app or lock the phone, the series ends, except in the small window.
- **Motion capture**: takes a photo, or records a video, when something in the picture moves. Changes in light alone are ignored. A video stops after the number of seconds without movement that you choose.
- **Show on another device**: gives a web address to open in a browser on a computer, tablet or TV on the same Wi-Fi network, or on a device connected to your hotspot. Programs that accept an MJPEG address, such as OBS or VLC, can use the same address with `stream` added at the end. There is no sound. The connection isn't encrypted, so use it on networks you trust. The address is new each time. Sharing stops when you leave the app or when the phone loses that network.
- **Cast the whole screen**: opens the phone's own casting settings (Smart View on Samsung).
- **Small window**: keeps the picture over other apps. To get it each time you press Home, switch on Settings → **Small window when you leave the app**.
- **Grid lines**, **Focus peaking** (red edges where the picture is sharp) and **Zebra** (stripes on parts that are too bright). These show on screen only and are never in the photo.
- **Level**: shows how straight the phone is, so it helps only when the camera is fixed to the phone. The line turns green when it is straight.

![A time-lapse running with grid lines, level and focus peaking](screenshots/aids-en.webp)

**Volume keys and Bluetooth clickers** press the shutter button, also in the camera remote. Connecting a clicker doesn't interrupt a recording or a time-lapse. Settings → **Volume keys and Bluetooth shutter** changes this to video, or back to normal volume.

**Location and date**: every photo stores the time it was taken. Under Settings → Photos you can also print the date on the picture, and save the phone's location in photos and videos. JPEG photos copied from a stills camera get the location too, unless the camera already added its own.

## Using the camera remote (stills cameras)

### Connect
1. On the camera, set the USB mode to **PTP** (Nikon, Pentax), **USB tether shooting** (Fujifilm), **PC (Tether)** (Panasonic), the PC control option offered when you plug in (Olympus / OM System), **PC Remote** (Sony), or leave the default (Canon EOS). Older cameras such as the Nikon D70s: **Setup menu → USB → PTP**.
2. Switch the camera on and plug it into the phone.
3. Allow USB access when asked. USB Cam opens on the main screen and switches to the **camera remote** by itself. You can also tap the camera icon on the main screen. The back arrow (top left) returns to the video camera screen.
4. The status line shows the camera's name and **Ready** when connected.

If it says it couldn't talk to the camera: switch the camera **off, wait 5 seconds, switch it on**, check its USB mode is PTP, and plug it in again. Some cameras need this after an interrupted connection.

### Shooting
![Camera remote during a time-lapse](screenshots/remote-en.webp)

| Where | Control | What it does |
|---|---|---|
| Middle | Live view or last shot | Live view (Canon EOS, Nikon, Sony, Fujifilm, Panasonic and Olympus bodies that have it, with fps; untested, see below). On cameras without live view, each new photo is shown full screen as a review |
| Above the shutter, or along the bottom when held sideways | Settings chips | Mode, shutter speed, aperture, ISO, exposure compensation, white balance, focus mode. Tap one to pick a value; greyed out when the camera's dial controls it |
| Capture buttons | Shutter | Takes a picture with the current program. With the camera on **Bulb** and the *Single* program, tap once to open the shutter and again to close it. Shows **STOP** while a program runs |
| Next to the shutter | Program | Pick or edit a shooting program (below) |
| Next to the shutter | Last shot | Thumbnail of the newest photo |
| Top left | Histogram | Brightness or RGB histogram from live view or the last shot, with clipping warnings. Tap it to change between brightness, RGB and hidden, or choose under ⋮ |
| Top right | Eye icon | Turns live view on or off |
| Top right | Lightning | Flash mode (only if the camera reports one) |
| Top right | ⋮ | Options: **Transfer photos to phone**, **If focus fails**, **Histogram**, the gallery, **About this camera**, the video camera screen, the log and the settings |
| Above the settings chips | AF, near (flower) / far (mountain) | Autofocus, or step the lens focus (long-press for bigger steps, the outer buttons for the biggest) |
| Next to the focus buttons | ● REC | Start / stop movie recording on the camera |

### Shooting programs
Like a timer remote. Presets: **Single**, **Self-timer**, **Time-lapse**, **HDR 5**, **Star trails**, **Focus stack**. Or set your own:
- **Delay** before the first shot.
- **Frames** (0 = keep going until you tap Stop) and **interval** between them.
- **Bulb** time for each frame (camera in M or B).
- **Bracketing**: 3–9 shots, ⅓–3 EV apart (by shutter speed, otherwise exposure compensation).
- **Focus stacking**: moves the lens a set number of steps between frames.

Long programs keep running with the screen off. A notification shows progress and has a **Stop** button. Keep the phone charged for long time-lapses.

### Getting the photos onto the phone
⋮ → **Transfer photos to phone** (or Settings → Camera remote):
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
2. Open **Settings** (the gear on the main screen) and tap **Show the log** under **About**. In the camera remote, tap **⋮** and then **Show the log**.
3. Tap **Refresh** to load the newest lines.
4. Tap **Share** and pick an app (email, a messaging app, Google Drive…), or tap **Copy** and paste it into a message or bug report.
5. Say what you did and what you expected to happen.

To start fresh before trying again, tap **Clear**, reproduce the problem, then **Refresh** and **Share**.

The log starts with the app version, Android version, phone model and the USB devices the phone sees. It contains no photos, accounts or serial numbers. Read it before sharing it publicly if you want to be sure.
