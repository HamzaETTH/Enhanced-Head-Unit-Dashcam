<p align="center">
  <img src="screenshots/dashcam.svg" alt="" width="80">
</p>
<h1 align="center">Enhanced Head Unit Dashcam</h1>
<p align="center">Fixes a USB startup crash in Traffic Safety Guard. <strong>Download videos to your head unit, copy them elsewhere or open them in MX Player.</strong></p>
<p align="center">
  <a href="https://github.com/HamzaETTH/Enhanced-Head-Unit-Dashcam/releases/latest"><img src="https://img.shields.io/github/v/release/HamzaETTH/Enhanced-Head-Unit-Dashcam?label=Download%20APK&amp;color=197556&amp;style=for-the-badge" alt="Download the latest APK"></a>
  <img src="https://img.shields.io/badge/Android-13-143e56?style=for-the-badge&amp;logo=android&amp;logoColor=white" alt="Android 13">
  <img src="https://img.shields.io/badge/Qualcomm-QCM6125-143e56?style=for-the-badge" alt="Qualcomm QCM6125">
</p>
<p align="center">
  <a href="#save-a-recording">Download &amp; playback</a> &nbsp;·&nbsp;
  <a href="#compatibility">Compatibility</a> &nbsp;·&nbsp;
  <a href="#screenshots">Screenshots</a> &nbsp;·&nbsp;
  <a href="#installation">Installation</a> &nbsp;·&nbsp;
  <a href="BUILDING.md">Build from source</a>
</p>

**App reporting.** The signed build reports usage, device specifications, app versions and anonymous crashes. Settings → **Diagnostics & privacy** lets you turn off crash reports. First-use GPS and IP sharing are optional and off by default. [What gets sent](INSIGHTS.md)

## Save a recording

**Keep a copy on the head unit or watch it in another player.** The original stays on the dashcam card.

| 1. Download a video | 2. Choose what to do with the copy |
| --- | --- |
| ![File options with Download highlighted](screenshots/video.png) | ![Saved AVI with Open with and Done buttons](screenshots/saved.png) |

While parked, go to **Playback** → **Videos** or **Locked**. Touch and hold a recording, then tap **Download**. When it finishes, choose either option.

- **Done** keeps the AVI in `/sdcard/uvccameramjpeg/VIDEO/`. Use a file manager to copy it to a USB drive or another device. Repeat downloads get a numbered filename.
- **Open with…** keeps the same file and opens Android’s player chooser. Select **MX Player** or another compatible video player. We tested MX Player Pro on the head unit.

> **Playback can pause recording.** Keep the screen open until the download finishes. On the tested camera, a 30-second clip takes about 30 seconds to save. The app returns to live view before opening the player so recording can resume. Check the recording indicator when you return.

<details>
<summary>How the download works and when to keep the card original</summary>

![Real-time playback copy at 64 percent](screenshots/progress.png)

The app checks for a usable AVI. If the direct download returns invalid data, it saves the camera’s playback stream as an indexed MJPEG/PCM AVI. A playback copy can differ in timing, resolution, frames or sound. Keep the card original if you need an exact copy. **Cancel** stops after the current camera request.

</details>

## What changed

I traced a startup crash to a failed read in the vendor USB library. The error handler tried to detach a thread while it was still running Java code. This build returns the error to the caller and releases the USB lock. It also checks the camera’s data layout before sending commands.

The preview can take about **20 seconds** to appear. The startup screen shows what the app is waiting for and how long that step has taken. If Android loses the camera entirely, the screen tells you that separately. Physical USB disconnects can still interrupt the feed.

- **One live menu.** Tap the preview once for Mic, Record, Lock, Photo, Playback, Settings, Update, PiP and Back. PiP opens the original floating preview.
- **Recording and mic status.** The camera reports both states. Recording turns red, Mic on turns teal, and a slash marks a muted microphone.
- **Playback.** Videos, Locked and Photos have larger timestamps and Today or Yesterday headings. On compatible cameras, the open padlock lets you confirm protection for one recording.
- **Speed units.** Choose Auto, km/h or mph in Settings. Auto checks the serving network country, time zone and locale, in that order. It uses mph for the US and UK. Manual selection takes precedence.
- **Clearer dialogs.** File actions, progress, update results and memory card warnings have separate prompts. Open **Update** for the latest GitHub APK or the author’s profile. Vendor app and firmware checks are separate.

## Compatibility

| Component | Tested configuration |
| --- | --- |
| Head unit | EONON / JHead, QCM6125, S10A, Android 13, 1280 × 720 |
| Camera | USB `1902:3241`, firmware `0413_v4.7i` |
| Android package | `com.fvision.camera`, original label Traffic Safety Guard |
| Playback | MX Player Pro and desktop FFmpeg decoding |

The patch targets a specific factory APK and its 32-bit ARM USB library. Other cameras, Android versions and head units are unverified. The [build guide](BUILDING.md) lists the supported input hash.

## Screenshots

These are Android renders of the patched layouts using sample data. The solid background replaces the live view for privacy.

| Live controls | Muted and recording off |
| --- | --- |
| ![Recording in red and microphone enabled in teal](screenshots/controls.png) | ![Slashed mute icon and recording off](screenshots/controls-off.png) |
| **Camera startup** | **Settings** |
| ![Waiting for the first video frame with an elapsed timer](screenshots/connecting.png) | ![Recording duration and automatic or manual speed units](screenshots/units.png) |

![Playback with larger timestamps, an hourly group and controls for protecting individual recordings](screenshots/playback.png)

### Update

**Made by HamzaETTH** opens the [GitHub profile](https://github.com/HamzaETTH). **Get the latest APK on GitHub** opens the [current release](https://github.com/HamzaETTH/Enhanced-Head-Unit-Dashcam/releases/latest). You choose whether to download and install it.

![Patch version and GitHub links above the vendor app and firmware updates](screenshots/update.png)

## Installation

[Download the signed APK](https://github.com/HamzaETTH/Enhanced-Head-Unit-Dashcam/releases/latest) and read [Installation and rollback](INSTALL.md) first. Back up your current APK and recordings. Android requires matching signing certificates for an in-place update.

This independent modification contains vendor software and retains the existing **shared Android test certificate** for compatibility with earlier patched builds. Anyone with the test key can sign an update. Get the APK from this repository and compare its SHA-256 with the release. The source tree contains the patch and build tools. Supply your own supported factory APK to rebuild it.

## Car head unit projects

Custom apps and tools for Microntek Android head units.

| Project | What it does | Availability |
| --- | --- | --- |
| [Enhanced Head Unit Phone](https://github.com/HamzaETTH/Enhanced-Head-Unit-Phone) | Make Bluetooth calls, search contacts and minimize calls to a floating timer. | [APK](https://github.com/HamzaETTH/Enhanced-Head-Unit-Phone/releases/latest) |
| [Enhanced Head Unit Backup Camera](https://github.com/HamzaETTH/Enhanced-Head-Unit-Backup-Camera) | Custom F-Cam with rear selection, movable controls and picture-in-picture. | [APK](https://github.com/HamzaETTH/Enhanced-Head-Unit-Backup-Camera/releases/download/fcam-1.1.2/FCam-1.1.2.apk) |
| [Enhanced Head Unit Dashcam](https://github.com/HamzaETTH/Enhanced-Head-Unit-Dashcam) | Fix a Traffic Safety Guard USB crash and save recordings for external players. | [APK](https://github.com/HamzaETTH/Enhanced-Head-Unit-Dashcam/releases/latest) |

---

Made by [HamzaETTH](https://github.com/HamzaETTH) · Independent modification of Traffic Safety Guard · [Report an issue](https://github.com/HamzaETTH/Enhanced-Head-Unit-Dashcam/issues)
