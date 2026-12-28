# App reporting

[Privacy and reporting settings](PRIVACY.md)

## Building

The Android 8+ client source lives under `src/io/github/hamzaetth/insights`. Ordinary developer builds have no reporting credential. The publisher can set only the app-specific write token in `HUI_DASHCAM`, then run `python tools/configure_insights.py unsigned.apk configured.apk` before alignment and signing. The helper refuses to overwrite an output. Never commit tokens, APKs or signing keys. A write token in an APK is recoverable and must never authorize reads. Reports go to the HTTPS event endpoint declared in Init.java.
