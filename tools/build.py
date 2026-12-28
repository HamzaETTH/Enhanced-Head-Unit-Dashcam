"""Apply the dashcam patch to the supported factory APK. Produce an unsigned APK."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
EXE = ".exe" if os.name == "nt" else ""

def run(*args, **kwargs):
    subprocess.run(list(map(str, args)), check=True, **kwargs)

def verify(path, expected):
    if hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        raise SystemExit(f"Unexpected SHA-256 for {path}")

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("apk", "apktool", "baksmali", "jdk", "sdk", "clang"):
        parser.add_argument("--"+name, type=Path, required=True)
    parser.add_argument("--out", type=Path, default=ROOT/"build")
    parser.add_argument("--fixture", type=Path, help="Optional valid MJPEG AVI for transfer tests")
    args = parser.parse_args()
    verify(args.apk, "a2996f306ce232d45b9f1c68ce1f94e9344e722e73424476ed4ced6067c87b1c")
    verify(args.apktool, "bc2b9a87ac5a86905b6ca343c21a0db3bc37bdd51154bc9cdf65523d95895d34")
    verify(args.baksmali, "d3116248cce4f82ec5a31eb7f95ee75daff42ddf6eed0ab573973dc53fbad2e5")
    out = args.out.resolve()
    if out.exists():
        raise SystemExit("Choose a new, empty output path with --out")
    out.mkdir(parents=True)
    tree = out/"tree"
    framework = out/"framework"
    tools = args.sdk/"build-tools/34.0.0"
    android = args.sdk/"platforms/android-34/android.jar"
    java = args.jdk/"bin"/("java"+EXE)
    javac = args.jdk/"bin"/("javac"+EXE)

    def compile_to(folder, *files):
        (out/folder).mkdir()
        run(javac, "-encoding", "UTF-8", "--release", "8", "-d", out/folder, *files)

    compile_to("tests", ROOT/"src/RecordingTransfer.java", ROOT/"tests/RecordingTransferTest.java")
    run(java, "-cp", out/"tests", "com.fvision.camera.export.RecordingTransferTest",
        out/"test-output", *([args.fixture] if args.fixture else []))
    run(java, "-jar", args.apktool, "d", "-p", framework, "-o", tree, args.apk)
    patch = ROOT/"patches/camera.patch"
    for relative in re.findall(r"^--- a/(.+)$", patch.read_text("utf-8"), re.M):
        path = (tree/relative).resolve()
        path.relative_to(tree)
        data = path.read_text("utf-8")
        path.write_bytes((data if data.endswith("\n") else data+"\n").encode("utf-8"))
    env = {**os.environ, "GIT_CEILING_DIRECTORIES": str(tree.parent)}
    run("git", "apply", "--whitespace=nowarn", patch, cwd=tree, env=env)
    shutil.copytree(ROOT/"overlay", tree, dirs_exist_ok=True)
    manifest = tree/"AndroidManifest.xml"
    xml = manifest.read_text("utf-8")
    if xml.count("</application>") != 1 or "android.permission.INTERNET" not in xml:
        raise SystemExit("Unexpected factory manifest")
    manifest.write_text(xml.replace("</application>", '''
        <provider android:name="io.github.hamzaetth.insights.Init" android:authorities="com.fvision.camera.insights.init" android:exported="false"/>
        <activity android:name="io.github.hamzaetth.insights.InsightsActivity" android:exported="false" android:theme="@android:style/Theme.Material.Dialog.NoActionBar"/>
    </application>'''), encoding="utf-8")
    meta = tree/"apktool.yml"
    info = meta.read_text("utf-8")
    if "versionCode: '32'" not in info or "versionName: 0224_v3.0.3_feites" not in info:
        raise SystemExit("Unexpected factory version")
    meta.write_text(info.replace("versionCode: '32'", "versionCode: '33'").replace(
        "versionName: 0224_v3.0.3_feites", "versionName: 1.0.2"),encoding="utf-8")
    run(sys.executable, "-B", ROOT/"native/usb_guard.py", tree)
    run(sys.executable, "-B", ROOT/"native/build-reader.py", args.clang, args.jdk, tree)

    compile_to("stubs", "-cp", android, *sorted((ROOT/"stubs").rglob("*.java")))
    compile_to("classes", "-cp", os.pathsep.join(map(str, [android, out/"stubs"])),
               *sorted((ROOT/"src").rglob("*.java")))
    (out/"dex").mkdir()
    run(java, "-Xmx512m", "-cp", tools/"lib/d8.jar", "com.android.tools.r8.D8",
        "--release", "--min-api", "16", "--lib", android, "--classpath", out/"stubs",
        "--output", out/"dex", *sorted((out/"classes").rglob("*.class")))
    run(java, "-jar", args.baksmali, "disassemble", "--api", "16", "--debug-info", "false",
        "--output", tree/"smali", out/"dex/classes.dex")
    run(java, "-jar", args.apktool, "b", "-f", "-p", framework, "-o", out/"raw.apk", tree)
    aligned = out/"dashcam-unsigned.apk"
    run(tools/("zipalign"+EXE), "-p", "4", out/"raw.apk", aligned)
    run(tools/("zipalign"+EXE), "-c", "-p", "4", aligned)
    print("Unsigned APK", aligned)

if __name__ == "__main__":
    main()
