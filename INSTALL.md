# Installation and rollback

Use a parked head unit with the compatible camera connected. Leave the factory firmware and SD card intact. The release uses the original package name, so it replaces a compatible existing installation.

## Before installing

1. Get the APK and `SHA256SUMS.txt` from the [release](https://github.com/HamzaETTH/Enhanced-Head-Unit-Dashcam/releases/latest). Compare the download with the digest in the release notes.
2. Back up important video files separately. Keep a copy of the exact APK that is currently installed. An APK backup does not include settings or recordings.
3. Check the signing certificate. The release uses a shared Android test key. The certificate fingerprint alone cannot establish who made the file.

With Android platform tools and build tools available, replace `SERIAL` with the specific head unit from `adb devices -l`. Use the path after `package:` from the third command for `APK_PATH`.

```sh
adb devices -l
adb -s SERIAL shell getprop ro.product.model
adb -s SERIAL shell pm path com.fvision.camera
adb -s SERIAL pull APK_PATH before-dashcam.apk
apksigner verify --print-certs before-dashcam.apk
apksigner verify --print-certs Enhanced-Head-Unit-Dashcam-v1.0.1.apk
```

The release certificate SHA-256 is `a40da80a59d170caa950cf15c18c454d47a39b26989d8b640ecd745ba71bf5dc`. If your installed package has a different signer, stop. Do not uninstall a factory or system app to force the update.

## Install

```sh
adb -s SERIAL install -r Enhanced-Head-Unit-Dashcam-v1.0.1.apk
```

Open **Traffic Safety Guard** from the launcher. Allow USB access when prompted. Wait for the preview and check **Recording** and the microphone state. If your model shows a different camera or firmware, compatibility is unverified. A signature mismatch or downgrade error means Android declined the update. Keep the installed app in place.

## If the feed takes a while

The counter tracks time in the current stage. A short wait is normal on the tested unit. After 25 seconds, the message distinguishes a missing USB device from a connected camera that has yet to deliver frames. If USB access is pending, check Android’s permission dialog.

When parked, closing and reopening just the app can restore a stalled preview. A persistent disconnect also warrants checking the USB connection. Check the recording indicator again afterward. Formatting the card deletes recordings and is unrelated to USB detection.

## Roll back

Use the compatible backup from the same head unit. Only run this command if its signing identity and version allow an in-place replacement.

```sh
adb -s SERIAL install -r before-dashcam.apk
```

Reopen the app and verify preview, recording and audio state. If Android refuses the backup, leave the current app installed and consult the unit’s recovery instructions.
