# USB Cam: feature summary (v0.7.1)

Android 8+ app (minSdk 26, targetSdk 35) for UVC USB cameras, using UVCAndroid 1.0.13 over the
USB host API (works without the phone maker's external-camera support).

## Camera
- Detects the camera on plug-in (also launches the app via USB attach), asks for USB + camera permission.
- Opens at the camera's native (largest) resolution and highest frame rate by default.
- First use of a camera: reads its modes, remembers them, reopens at the chosen mode.
- Resolution and frame rate are chosen per camera (Settings or Camera adjustments) and remembered.
- If a mode fails to open, falls back to the camera's default and says so.

## Photos
- Full-resolution JPEG to Pictures/USB Cam. Quality setting.
- Anti-blur: best of 1/3/5 shots by sharpness (default 3). Optional sharpening (unsharp mask).

## Video
- MP4 (H.264) to Movies/USB Cam, with timer. Bitrate auto or fixed. Optional mic audio (off by default).
- If the encoder can't handle the current resolution, offers the largest one it can and records.
- Leaving the app mid-recording finishes saving the file before the camera is released.

## Viewing
- Full-screen preview behind system bars and notch; bars hidden (swipe to show).
- Right column: vertical zoom (1–4×, also pinch), rotate (90° steps), fit/fill.
- Pan by dragging when zoomed; position square under the camera info; double-tap 1×/2×.
- Zoom, pan and mirror are applied in the renderer, so photos/videos match the preview.
- Rotation is stored as metadata (EXIF / MP4 orientation), so files are true portrait at full resolution.
- Keep screen awake (default on), show/hide camera info.

## Camera adjustments (per camera, remembered)
- Auto exposure / focus / white balance switches, anti-flicker (Off/50/60 Hz).
- Sliders (exposure, focus, white balance, brightness, contrast, saturation, sharpness, gamma, hue,
  gain, backlight, camera zoom): tap one to adjust full-screen; drag anywhere left/right; Reset; Done.
- Only controls the camera reports are shown.

## Gallery
- Bottom-left thumbnail of the latest capture opens an in-app grid of all photos and videos
  (tap to open, long-press to share or delete).

## About
- Settings → About shows the version, the author credit and the license (tap to open the repository or the license text).

## Code map
- MainActivity: camera life cycle, capture, recording, adjust mode, gestures.
- PreviewGeometry: rotation / fit / pan / position-square maths.  ViewTransform: renderer zoom/pan/mirror.
- CameraControls (+Sheet): camera adjustments and their per-camera storage.  Prefs: all saved settings.
- PhotoProcessor: sharpness score and sharpening.  Rotation: EXIF / MP4 rotation tags.
- VideoEncoder: encoder limits and bitrate.  Gallery / GalleryActivity: media queries and grid.
- Util: shared helpers (error messages, insets, file naming).
