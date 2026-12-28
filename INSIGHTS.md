# App reporting

The signed release shows a notice on first use. General usage and anonymous crash reports start on. Earlier choices are preserved. Open **Diagnostics & privacy** in settings to switch off crash reports. This leaves usage reporting enabled.

Usage reports contain an app-specific random installation ID, a UTC day, version, language, region setting, Android API, brand, model, resolution and session events. Updates keep the ID. A different version starts a new session on first use. Clearing app data or reinstalling can start a new ID. Crash reports contain an exception category and app component without the ID, message or stack. Changing the crash switch sends a separate preference event with the ID. General reports currently have no scheduled expiry.

Precise location and public IP retention are separate, optional choices on fresh installs. Both start off. If requested, the first report may include a GPS fix or save the network address. Those samples expire at the end of the UTC day. No background location tracking, calls, contacts, camera imagery, files or trip data are sent by this library.

## Building

The Android 8+ client source lives under `src/io/github/hamzaetth/insights`. Ordinary developer builds have no reporting credential. The publisher can set only the app-specific write token in `HUI_DASHCAM`, then run `python tools/configure_insights.py unsigned.apk configured.apk` before alignment and signing. The helper refuses to overwrite an output. Never commit tokens, APKs or signing keys. A write token in an APK is recoverable and must never authorize reads. Reports go to the HTTPS event endpoint declared in Init.java.
