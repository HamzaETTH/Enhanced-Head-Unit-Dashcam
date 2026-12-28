"""Render the patched resources with Robolectric. Uses local artifacts only."""
import argparse
import os
import shutil
import subprocess
from pathlib import Path
from zipfile import ZipFile

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
for name in ("jdk", "sdk", "build", "cp", "jars", "fixture"):
    parser.add_argument("--"+name, type=lambda p: Path(p).resolve(), required=True)
a = parser.parse_args()
work = a.build/"ui"
work.mkdir(exist_ok=True)
shutil.copyfile(a.fixture, a.build/"fixture.avi")
classes = work/"classes"
config = classes/"com/android/tools/test_config.properties"
config.parent.mkdir(parents=True, exist_ok=True)
config.write_text(
    "android_resource_apk="+(a.build/"dashcam-unsigned.apk").as_posix()+"\n"+
    "android_merged_manifest="+(a.build/"tree/AndroidManifest.xml").as_posix()+"\n"+
    "android_custom_package=com.fvision.camera\n", encoding="utf-8")
cp = [classes]
for line in a.cp.read_text(encoding="utf-8").splitlines():
    path = Path(line)
    if path.suffix == ".aar":
        with ZipFile(path) as archive:
            jar = work/(path.stem+".jar")
            jar.write_bytes(archive.read("classes.jar"))
            path = jar
    cp.append(path)
cp.append(next(a.jars.glob("android-all-instrumented-14-*.jar")))
libs = os.pathsep.join(map(str, cp))
args = ["-cp", str(a.sdk/"platforms/android-34/android.jar")+os.pathsep+libs,
        "-encoding", "UTF-8", "-d", classes, *(root/"tests/ui").rglob("*.java"), *(root/"src").rglob("*.java")]
(work/"args.txt").write_text("\n".join('"'+str(v).replace("\\","/")+'"' for v in args), encoding="utf-8")
subprocess.run([a.jdk/"bin/javac", "@args.txt"], cwd=work, check=True)
subprocess.run([a.jdk/"bin/java", "-Xmx1500m", "-Drobolectric.dependency.dir="+str(a.jars),
                "-Drobolectric.offline=true", "-cp", libs, "org.junit.runner.JUnitCore", "ExportTest"],
               cwd=work, check=True)
