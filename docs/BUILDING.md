# Building from source
The Android project is in the `android` folder. Open that folder in Android Studio, or build it from a terminal.

Requirements: JDK 17 and the Android SDK (platform 35, build-tools 35). Android Studio has both.

```sh
git clone https://github.com/ReyvanZA/android-usb-camera.git
cd android-usb-camera/android
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest assembleDebug
```

The APK is at `android/app/build/outputs/apk/debug/app-debug.apk`.

`android/build.sh` is the full checked build. It runs `leakcheck.sh` (no keys, passwords, email addresses, machine paths or code comments in the repository), the unit tests, Android lint, builds the debug APK signed with `android/signing/debug.keystore`, checks the signature, version and minSdk, and copies `usbcam-<version>.apk` to `dist/` in the top folder (or `$OUT`). Bump `versionCode` / `versionName` in `android/app/build.gradle.kts` first.

In a clone from before the project moved into `android/`, move your own `local.properties` and `signing/` into that folder. `build.sh` copies an old `signing/debug.keystore` over by itself.

Signing keys are never committed (`signing/`, `*.keystore`, `local.properties` are git-ignored and `leakcheck.sh` fails the build if one is tracked). A release key can be set up outside the repository in `~/.android/usbcam-signing.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.

The APKs on the Releases page are release builds signed with the author's own key. `build.sh` makes debug builds only. To make a release build with your own key:

```sh
cd android
./gradlew testDebugUnitTest lintDebug lintVitalRelease assembleRelease
```

The APK is at `android/app/build/outputs/apk/release/`. An app signed with another key does not install over the published one: uninstall that first.

- `minSdk` 26, `targetSdk` / `compileSdk` 35, Kotlin 2.0, AGP 8.7
- Package: `com.greenlight.usbcam`
- Unit tests: plain JUnit in `android/app/src/test` (PTP parsing, camera drivers' value decoding, exposure labels, programs and bracketing, capture tools, the sharing server, preview maths, saved settings, image maths, translations, plus a source scan that guards against resource leaks: receivers, executors, wake locks, USB connections, media objects and cursors are always released).
