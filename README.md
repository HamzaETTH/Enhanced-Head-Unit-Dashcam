<p align="center">
  <img src="screenshots/dashcam.svg" alt="" width="80">
</p>
<h1 align="center">Enhanced Head Unit Dashcam</h1>
<p align="center">Keep the live dashcam over your map with <strong>picture-in-picture (PiP)</strong> or beside it in <strong>split screen</strong>.<br>
Save clips from Traffic Safety Guard to your head unit, copy them to USB or watch them in MX Player.</p>
<p align="center">
  <a href="https://github.com/HamzaETTH/Enhanced-Head-Unit-Dashcam/releases/latest"><img src="https://img.shields.io/github/v/release/HamzaETTH/Enhanced-Head-Unit-Dashcam?label=Download%20APK&amp;color=197556&amp;style=for-the-badge" alt="Download the latest APK"></a>
  <img src="https://img.shields.io/badge/Android-13-143e56?style=for-the-badge&amp;logo=android&amp;logoColor=white" alt="Android 13">
  <img src="https://img.shields.io/badge/Qualcomm-QCM6125-143e56?style=for-the-badge" alt="Qualcomm QCM6125">
</p>
<p align="center">
  <a href="#save-a-recording">Download &amp; playback</a> &nbsp;·&nbsp;
  <a href="#pip-and-split-screen">PiP &amp; split screen</a> &nbsp;·&nbsp;
  <a href="#compatibility">Compatibility</a> &nbsp;·&nbsp;
  <a href="#screenshots">Screenshots</a> &nbsp;·&nbsp;
  <a href="#installation">Installation</a> &nbsp;·&nbsp;
  <a href="BUILDING.md">Build from source</a>
</p>

## Save a recording

| 1. Download a video | 2. Choose what to do with the copy |
| --- | --- |
| ![File options with Download highlighted](screenshots/video.png) | ![Saved AVI with Open with and Done buttons](screenshots/saved.png) |

While parked, open **Playback → Videos** or **Locked**. Hold a recording and tap **Download**. The original stays on the dashcam card.

- **Done** saves the AVI in `/sdcard/uvccameramjpeg/VIDEO/`. From there you can copy it to a USB drive. If you download the clip again, the app adds a number to the filename.
- **Open with…** saves the same file and lets you pick a player.

> **Playback can pause recording.** Leave the screen open until the download finishes. Copying a 30-second clip from playback takes about 30 seconds. The app returns to live view before opening the player so recording can resume. Check the recording indicator when you return.

<details>
<summary>When do I need the original file?</summary>

![Real-time playback copy at 64 percent](screenshots/progress.png)

If you need an exact copy, keep the file on the card. When the camera sends an invalid AVI, the app saves the playback stream as an indexed MJPEG/PCM AVI instead. Timing, resolution, individual frames or audio can differ from the original.

If you tap **Cancel**, the app finishes the current camera request before it stops.

</details>

## PiP and split screen

| Where you want the live video | How to set it up while parked |
| --- | --- |
| **Picture-in-picture (PiP)** over your map | Tap the live video, then **PiP** on the right. If prompted, allow Traffic Safety Guard to **Display over other apps**. Open your navigation app. |
| **Split screen** beside your map | Open **Recent apps**, choose **Split screen** for Traffic Safety Guard, then select your navigation app. This option depends on your head unit’s launcher and firmware. |

This version replaces the unlabeled floating-window icon with a **PiP** button and explains which permission to allow. For side-by-side viewing, use the head unit’s split-screen controls.

## Live view

A failed USB read could crash Traffic Safety Guard at startup. This version fixes that crash. The picture can take about 20 seconds to appear. While you wait, you can see whether the app is looking for the USB camera or waiting for video.

- Tap the video to show the recording, microphone, lock and photo controls.
- Open **Playback** to browse videos, locked clips and photos by date.
- Choose **Auto**, **km/h** or **mph** in **Settings**.

## Compatibility

| Component | Details |
| --- | --- |
| Head unit | Eonon / JHead QCM6125, S10A, Android 13 |
| USB camera | `1902:3241` · firmware `0413_v4.7i` |
| Factory app | Traffic Safety Guard · `com.fvision.camera` · 32-bit ARM USB library |

## Screenshots

| Live controls | Muted and recording off |
| --- | --- |
| ![Live controls with PiP below Update on the right, recording in red and microphone enabled in teal](screenshots/controls.png) | ![Slashed mute icon and recording off](screenshots/controls-off.png) |
| **Camera startup** | **Settings** |
| ![Waiting for the first video frame with an elapsed timer](screenshots/connecting.png) | ![Recording duration and automatic or manual speed units](screenshots/units.png) |

![Playback with larger timestamps, an hourly group and controls for protecting individual recordings](screenshots/playback.png)

Open **Update → Get the latest APK on GitHub** to check for app updates. Camera firmware has its own update button.

![App and firmware updates](screenshots/update.png)

## Installation

Back up the current APK and your recordings. [Download the APK and checksum](https://github.com/HamzaETTH/Enhanced-Head-Unit-Dashcam/releases/latest) and follow the [installation and rollback guide](INSTALL.md).

The app uses a shared Android test certificate. Verify the APK against `SHA256SUMS.txt` before installing. [Report an issue](https://github.com/HamzaETTH/Enhanced-Head-Unit-Dashcam/issues)

## Privacy

By default, the app sends general usage data and anonymous crash reports. [Reporting settings](PRIVACY.md)

## Car head unit projects

| App | Features | Download |
| --- | --- | --- |
| [Phone](https://github.com/HamzaETTH/Enhanced-Head-Unit-Phone) | Call a contact by name and keep the call timer over your map. | [APK](https://github.com/HamzaETTH/Enhanced-Head-Unit-Phone/releases/latest) |
| [Backup Camera](https://github.com/HamzaETTH/Enhanced-Head-Unit-Backup-Camera) | Open on the rear camera and keep the video over your map. | [APK](https://github.com/HamzaETTH/Enhanced-Head-Unit-Backup-Camera/releases/download/fcam-1.1.2/FCam-1.1.2.apk) |

---

[Made by HamzaETTH](https://github.com/HamzaETTH)
