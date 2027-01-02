# USB Cam: feature summary

Android 8+ app (minSdk 26, targetSdk 35) for UVC USB cameras, using UVCAndroid 1.0.13 over the
USB host API (works without the phone maker's external-camera support).

## Camera
- Detects the camera on plug-in (also launches the app via USB attach), asks for USB + camera permission.
- Opens at the camera's native (largest) resolution and highest frame rate by default.
- First use of a camera: reads its modes, remembers them, reopens at the chosen mode.
- Resolution and frame rate are chosen per camera (Settings or Camera adjustments) and remembered.
- With two USB video cameras on a hub, the one in use keeps the screen. The other one takes over when the first is unplugged.
- Connecting a Bluetooth shutter or keyboard, docking the phone or switching dark mode doesn't interrupt a recording or a series.
- If a mode fails to open, falls back to the camera's default and says so.

## Photos
- Full-resolution JPEG to Pictures/USB Cam (also on Android 8 and 9, where the app sets the file path itself). Quality setting.
- Anti-blur: best of 1/3/5 shots by sharpness (default 3). Optional sharpening (unsharp mask), done in
  bands of rows so high-resolution cameras don't run the phone out of memory.

## Video
- MP4 (H.264) to Movies/USB Cam, with timer. Bitrate auto or fixed. Optional mic audio (off by default).
- If the encoder can't handle the current resolution, offers the largest one it can and records.
- Leaving the app mid-recording finishes saving the file before the camera is released, also when the
  screen is closed with Back; the rotation step for a rotated video still runs.

## Viewing
- Full-screen preview behind system bars and notch; bars hidden (swipe to show).
- Right column: vertical zoom (1–4×, also pinch), rotate (90° steps), fit/fill.
- Pan by dragging when zoomed; position square under the camera info; double-tap 1×/2×.
- Zoom, pan and mirror are applied in the renderer, so photos/videos match the preview.
- Rotation is stored as metadata (EXIF / MP4 orientation), so files are true portrait at full resolution.
- Keep screen awake (default on), show/hide camera info.

## Capture tools (0.10.0, stopwatch icon)
- Timer and time-lapse: presets Single, Self-timer 10 s and Time-lapse; delay, number of photos (0 = until stopped), interval start to start (ShotSeries). The shutter button starts and stops it. Three failed photos in a row end it. Optionally saved as one 30 fps H.264 MP4 instead of photos (TimeLapseVideo); the video is written to the gallery when the series ends. Runs only while the screen or the small window shows; the screen is kept on.
- Motion capture: photo, or video until nothing moved for N seconds (MotionDetector compares 160-pixel greyscale frames four times a second and subtracts the overall brightness change; MotionRule decides). It never stops a video started by hand.
- Show on another device: MJPEG over HTTP (StreamServer), up to 1280 pixels wide and about 12 frames a second, no sound, port 8080 or a free one. Listens only on the Wi-Fi, hotspot, Ethernet or USB tethering address, never on mobile data or a VPN. The address contains a random 10-character key that changes each start; anything else gets 404. At most 8 connections. Stops with a message when that network address is gone. Not encrypted. No internet streaming (YouTube, Twitch).
- Cast: opens Android's cast settings.
- Picture-in-picture: from the tools, or on leaving the app (setting, default off). In the small window the shared picture has the window's lower resolution.
- Grid (thirds, centre cross), level (phone gravity sensor), focus peaking (3 strengths), zebra (from 70-100% brightness), drawn by AssistView over the preview only.
- Volume up/down, camera key and Bluetooth clickers (volume or Enter key): photo (default), video, or normal volume. Also in the camera remote.
- Photo files carry the capture time (EXIF). Optional printed date. Optional location (LocationTagger, no Google services): photos, videos (rewritten after recording to add it) and JPEGs copied from a stills camera that have no location yet. A position older than 30 minutes is not used, except during a camera-remote program.
- All of this was built without a camera at hand: only the logic is tested automatically.

## Camera adjustments (per camera, remembered)
- Auto exposure / focus / white balance switches, anti-flicker (Off/50/60 Hz).
- Sliders (exposure, focus, white balance, brightness, contrast, saturation, sharpness, gamma, hue,
  gain, backlight, camera zoom): tap one to adjust full-screen; drag anywhere left/right; Reset; Done.
- Only controls the camera reports are shown.

## Gallery
- The thumbnail of the latest capture opens an in-app grid of all photos and videos, grouped by day
  (tap to open, long-press to share or delete).

## Look and layout (0.11.0)
- One theme for every screen, sheet and dialog: near-black with a green accent; colours, sizes and styles live in values/colors.xml, dimens.xml and themes.xml.
- Held sideways, the shutter, record and gallery buttons sit in a column on the right; held upright they are at the bottom.
- With no camera, the screen says what to do and offers the next step as a button; buttons that cannot work are dimmed.
- Adaptive launcher icon with a single-colour version for themed icons, and a matching start screen.

## About
- Settings → About shows the version, the author credit and the license (tap to open the repository or the license text).

## Camera remote (PTP stills cameras)
- The app always starts on the main screen. When a stills camera is plugged in (USB mode PTP / PC Remote) the main screen opens the remote; it can also be opened from the camera icon on the main screen. Back (top left) returns to the main screen.
- Log screen (Settings → About → Show the log, or ⋮ → Show the log in the camera remote): app log with USB device and endpoint details and every PTP command, with Refresh / Copy / Share / Clear.
- Canon EOS, Nikon, Sony Alpha, Fujifilm (X and GFX bodies with USB tether shooting), Panasonic Lumix (PC Tether bodies) and Olympus OM-D / OM System get their own protocols; any other PTP camera (Leica, older bodies of the brands above) gets standard PTP (settings + shutter).
- Pentax / Ricoh: standard PTP settings and shutter, plus the shutter speed from Ricoh's own property where the body has it. No live view, bulb or focus drive over USB is known for these bodies.
- Fujifilm: PC priority is switched on while connected and handed back on disconnect; focus then shoot through the camera's action property, bulb, new files found by event or by comparing the card before and after the shot.
- Panasonic: shutter, aperture, ISO and exposure compensation through the camera's own property lists, manual focus drive, movie start/stop.
- Olympus: shutter, aperture, ISO, exposure compensation, bulb (press and release held apart), focus drive, movie button.
- Live view on the phone (Canon, Nikon, Sony, Fujifilm, Panasonic, Olympus), with fps shown. All live view is untested on real cameras: the first time it starts on a camera model the app says so, "About this camera" marks it "(untested)", and if no picture arrives within 5 s live view switches itself off with a message. Fujifilm live view pauses for each shot. Pentax has no known live view over USB.
- Sony settings: bodies from 2020 on (protocol 3.00) are set directly. Older bodies only accept "step up/down", so the app walks to the value: one jump of the estimated number of steps, then single steps, waiting up to 3 s for the camera to apply each one, stopping at the nearest value the camera offers. Shutter is set directly on older bodies that have the direct shutter property.
- Older stills-only cameras (e.g. Nikon D70s) work without live view: settings and shutter as normal, and each new shot is fetched and shown full screen as a review. Bulb and focus options are hidden when the camera can't do them.
- Settings row: mode, shutter, aperture, ISO, exposure compensation, white balance, focus mode
  (tap to pick; greyed out when the camera's dial or mode controls it).
- Histogram (top left): brightness or red/green/blue, from live view or from the last shot; red/blue bar at the bottom edge warns of clipped highlights/shadows. Tap it to cycle brightness, RGB, hidden, or choose under ⋮.
- Flash button (lightning icon, top right): shows only if the camera reports a flash mode; tap to pick Auto / Off / Fill / Red-eye / slow or rear sync as the camera offers them.
- Focus: AF button, near/far lens steps (fine; long-press = medium; outer buttons = coarse).
- Movie record start/stop.
- Leaving or losing the camera: an open bulb exposure and a running movie are ended before the session is closed.
- Shooting program (button next to the shutter), like a timer remote:
  delay, number of frames (0 = until stopped), interval, timed bulb exposure, exposure bracketing
  (3–9 shots, ⅓–3 EV; by shutter speed in M with a fixed ISO, by exposure compensation in the other modes), focus stacking (lens steps
  between frames). Presets: Single, Self-timer, Time-lapse, HDR 5, Star trails, Focus stack.
- Nikon Auto ISO: the camera's separate Auto ISO switch is read and shown as its own setting (On/Off, changeable where the camera allows), and the ISO button shows "(Auto)" while it is on. Bracketing in M then uses exposure compensation, because the camera would cancel a shutter change.
- With the camera on Bulb and a single-shot program, the shutter button opens and closes the shutter (lock).
- Programs keep running with the screen off (foreground service + wake lock, notification with Stop). The wake lock is held for 2 h and renewed every hour while a program runs, so time-lapses longer than a day keep going.
- Since 0.9.2 the same service also covers a hand-held bulb exposure and a movie recording, and its Stop button ends whichever is running. The notification is updated at most once a second.
- Since 0.9.2 the camera session is closed as soon as nothing is running and the remote screen is not showing, so a program that finishes in the background does not leave the USB link, the polling or the camera awake.
- Focus failures (Nikon "out of focus"): retried once, then by choice under ⋮: shoot anyway with the camera switched to manual focus for that frame (then restored), skip the frame, or stop.
- Last shot thumbnail; "Transfer photos to phone" setting (⋮ on the remote screen, or Settings > Camera remote): Off / JPEG only (Pictures/USB Cam) / JPEG and RAW (RAW to Download/USB Cam; movie clips and files too large for the phone's memory stay on the card). Sony PC Remote files are
  always downloaded (JPEG to Pictures/USB Cam, RAW to Download/USB Cam).
- "About this camera" under ⋮ lists model, protocol and what it supports.

## Languages (0.9.3)
- English, German, French, Spanish, Dutch and Simplified Chinese (values, values-de, -fr, -es, -nl, -zh). The app follows the phone's language; Android 13+ also offers a per-app language (locales_config.xml).
- The translations are machine-written and not checked by native speakers.
- Drivers keep their setting labels in English ("Bulb", "MF", "Off") because the code compares them; CameraTexts translates them only when they are shown. Camera notation (Tv, AF-C, 1/250, f/5.6) is never translated.
- Errors the user can see are thrown as ExplainedException: a text resource for the screen and an English message for the log. The log stays in English.
- The number fields of the shooting program accept a decimal comma.
- TranslationsTest fails when a language misses a text, a placeholder differs, or a screen, layout or camera label has hard-coded English.

## Code map
The Android project is in `android/`; the classes below are in `android/app/src/main/java/com/greenlight/usbcam`.
- Texts: text lookup and ExplainedException.  ptp/CameraTexts: camera labels and error reasons in the current language.
- MainActivity: camera life cycle, capture, recording, adjust mode, gestures.
- PreviewGeometry: rotation / fit / pan / position-square maths.  ViewTransform: renderer zoom/pan/mirror.
- CameraControls (+Sheet): camera adjustments and their per-camera storage.  Prefs: all saved settings.
- PhotoProcessor: sharpness score, sharpening and printed date.  MediaTags: EXIF / MP4 rotation, time and location.
- CaptureTools: timer, motion, sharing and picture aids.  ShotSeries: timer and time-lapse steps.  Motion: movement detection and its rules.  FrameTap: small preview frames for them.  FocusAid: peaking and zebra.  AssistView: draws grid, level, peaking and zebra.  LevelSensor: phone tilt.
- StreamServer: the MJPEG server for other devices.  ShutterKeys: volume keys and Bluetooth clickers.  LocationTagger: position for photos and videos.
- VideoEncoder: encoder limits and bitrate.  Gallery / GalleryActivity: media queries and grid.
- SettingsActivity: settings screen.  LogActivity / AppLog: log screen and its contents.  MiniMapView: position square.
- OptionsSheet: the bottom sheets with grouped rows.  StatusView: icon, title, explanation and button when there is no picture.  Screens: capture buttons at the bottom or in a side column, and short notices.
- Util: shared helpers (error messages, insets, file naming).
- ptp/: PtpConnection (USB transport), Ptp (codes, data parsing), Labels (exposure labels),
  CameraDriver + StandardDriver / NikonDriver / CanonDriver (+CanonEvents) / SonyDriver (+SonyStepper) /
  FujiDriver / PanasonicDriver / OlympusDriver / PentaxDriver.
- remote/: Remote (session, camera thread, live view, programs), Program, Bracket, Transfer (copying photos), Histogram (+View),
  KeepAwake (wake lock), LinkHealth (lost connection), RemoteActivity, RemoteService.

## Build and tests
- `android/build.sh` is the checked debug build: JVM unit tests, Android lint (errors fail the build),
  debug build signed with android/signing/debug.keystore, then checks the APK signature matches that key,
  the version name and minSdk 26, and copies usbcam-<version>.apk and the source tarball to the
  output folder (dist/ or $OUT). It refuses to overwrite an existing version (bump versionName/versionCode first).
- Unit tests (android/app/src/test, plain JUnit, no device): PTP data parsing, value decoding for every camera brand,
  Canon event parsing, Sony stepping, exposure labels, timer programs and bracketing, capture tools (series, motion, shutter keys,
  level, peaking and zebra), the sharing server over real local connections, preview pan maths, saved camera modes and mode picking,
  sharpening/sharpness maths, histogram, photo transfer, translations, error messages.
- Leak checks: `android/leakcheck.sh` (run first by build.sh) fails if a key, keystore, signing file, local.properties, APK,
  password, token, email address, machine path or code comment is in the repository. LeakGuardTest scans the
  sources so every receiver, executor, wake lock, logcat process, Remote listener, USB connection, media object
  and cursor has a matching release.
- Not covered automatically: anything that needs USB hardware or the UI (no emulator or Robolectric
  in the build environment). Those are checked on the phone.
- Code style: no comments in the source.
