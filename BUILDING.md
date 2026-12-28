# Building Enhanced Head Unit Dashcam

Start with a clean copy of the supported factory APK. The build checks the input and both JARs before decoding. It writes into a new output directory and produces an **unsigned**, aligned APK. The signing key is excluded.

## Inputs

| File | SHA-256 |
| --- | --- |
| `com.fvision.camera.apk` | `a2996f306ce232d45b9f1c68ce1f94e9344e722e73424476ed4ced6067c87b1c` |
| `apktool_2.6.1.jar` | `bc2b9a87ac5a86905b6ca343c21a0db3bc37bdd51154bc9cdf65523d95895d34` |
| `baksmali.jar` (2.5.2) | `d3116248cce4f82ec5a31eb7f95ee75daff42ddf6eed0ab573973dc53fbad2e5` |

Tested on Windows with Git, Python 3, JDK 17, Android SDK platform 34 and build tools 34.0.0, LLVM Clang 22.1.8 with LLD and the ARM target. Keep the source path short on Windows. Set `JAVA_HOME` and `ANDROID_HOME`, then supply the paths to the local files.

```powershell
python tools/build.py --apk C:/inputs/com.fvision.camera.apk --apktool C:/inputs/apktool_2.6.1.jar --baksmali C:/inputs/baksmali.jar --jdk "$env:JAVA_HOME" --sdk "$env:ANDROID_HOME" --clang C:/LLVM/bin/clang.exe --out build/run1
```

The output is `build/run1/dashcam-unsigned.apk`. Choose a fresh `--out` directory for another build. Use `apksigner` with your own key for a separate test device. Android will refuse to update an existing installation signed with a different key.

```sh
apksigner sign --ks your-test.keystore --out dashcam-signed.apk build/run1/dashcam-unsigned.apk
apksigner verify --verbose --print-certs dashcam-signed.apk
```

The optional [reporting configuration](INSIGHTS.md) runs before the final alignment and signing. The diagnostics client requires Android 8 or later. The older Android path leaves reporting disabled.

## What the build changes

- `patches/camera.patch` changes existing resources and Smali. `overlay/` supplies new resources and the file dialog callback. The vendor manifest and package name stay intact.
- `src/` contains the Android UI, speed preferences, transfer validation, playback writer and external player integration. `stubs/` supplies signatures for compilation only. D8 and baksmali add the compiled helpers to the decoded tree.
- `native/usb_guard.py` checks the exact OEM ARMv7 library and changes one conditional branch. A failed command read returns through the normal unlock path. The original error path could call DetachCurrentThread while Java was still executing.
- `native/playback.c` reads the open camera’s MJPEG and PCM streams. The endpoint check tests the camera data layout before enabling commands. These routines depend on this particular vendor library.

The camera’s direct file protocol opens by filename (`0x27`) and reads 8192-byte chunks (`0x28`). The tested firmware returned the same unusable 102-byte response for different clips. `0x2D` extracts a single frame. The fallback selects the clip (`0x0C`) and starts playback (`0x03`). It writes a bounded, indexed AVI and validates the staged file before exposing it to other apps.

## Tests

The build runs the mock transfer tests. Add `--fixture fixture.avi` for a real AVI round trip. Create a small synthetic input with FFmpeg. No camera footage is needed.

```sh
ffmpeg -f lavfi -i testsrc2=size=320x192:rate=15 -f lavfi -i sine=frequency=440:sample_rate=16000 -t 2 -c:v mjpeg -q:v 5 -c:a pcm_s16le -ac 1 fixture.avi
```

### Time a local save

Run from the repository root with JDK 17 and FFmpeg. Use the same synthetic clip for both revisions. The benchmark reads it into memory, simulates camera reads and checks the saved bytes after each timed run.

```sh
ffmpeg -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=frequency=440:sample_rate=16000 -t 30 -c:v mjpeg -q:v 5 -c:a pcm_s16le -ac 1 clip.avi
javac --release 8 -d build/bench src/RecordingTransfer.java tests/TransferBenchmark.java
java -Xms512m -Xmx512m -cp build/bench com.fvision.camera.export.TransferBenchmark clip.avi
```

Iterations −2 through 0 warm up the JVM. Compare the medians for 1 through 9. `verify_ms` measures the AVI check after 100% progress. `save_ms` includes that check, the mock transfer, disk writes and final rename. Neither column measures USB or real-time playback.

### Native and UI tests

For the optional native error-path test, install Unicorn 2.x in a separate Python environment and run `python native/test_usb_guard.py build/run1/tree`. This exercises seven return paths of the actual Thumb routine under emulation, including failures and success.

The UI suite uses Gradle 8.9 with JDK 17 to resolve Robolectric 4.14.1 and Android test dependencies. It uses the rebuilt resource APK and simulated camera responses. Run from the repository root.

```powershell
gradle -p tests classpathList sdkJarsCopy
python tools/test-ui.py --jdk "$env:JAVA_HOME" --sdk "$env:ANDROID_HOME" --build build/run1 --cp tests/cp.txt --jars tests/build/sdk --fixture fixture.avi
```

The PNGs are in `build/run1/ui/`. The tests cover labels, startup stages, settings, clip protection, cancellation, invalid data and the player chooser. They cannot prove USB reliability. On a parked unit, check a short recording in a player, verify audio and duration and confirm live recording resumes. The lock and delete confirmations can be tested without changing recordings by choosing Cancel.
