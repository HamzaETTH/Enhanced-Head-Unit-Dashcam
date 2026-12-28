"""Configure a release build before alignment and signing. Local developer builds stay offline."""
from pathlib import Path
import os, re, shutil, sys, zipfile

app = "dashcam"
if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Expected unsigned input APK and a new output APK path")
    token = os.environ.get("HUI_"+app.upper(),"")
    if not re.fullmatch("[0-9a-f]{64}",token):
        raise SystemExit("Missing or malformed app-specific write token")
    source, target = map(Path,sys.argv[1:])
    with zipfile.ZipFile(source) as apk:
        if any(n.startswith("assets/insights-") or n.upper().endswith((".RSA",".DSA",".EC")) for n in apk.namelist()):
            raise SystemExit("Use an unsigned, unconfigured input")
    with source.open("rb") as r, target.open("xb") as w:
        shutil.copyfileobj(r,w)
    with zipfile.ZipFile(target,"a") as apk:
        apk.writestr("assets/insights-"+app+".key",token.encode("ascii"),zipfile.ZIP_DEFLATED)
