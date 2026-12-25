"""Cross-compile the playback reader using Clang and the existing vendor library."""
import subprocess,sys,tempfile
from pathlib import Path
source=Path(__file__).resolve().parent
lib=Path(sys.argv[3])/'lib/armeabi-v7a'
clang=Path(sys.argv[1])
jdk=Path(sys.argv[2])
with tempfile.TemporaryDirectory() as tmp:
    include=Path(tmp)
    (include/'stdio.h').write_text("/* Not used by the JNI C interface. */\n")
    (include/'jni_md.h').write_text('''
#define JNIEXPORT __attribute__((visibility("default")))
#define JNIIMPORT
#define JNICALL
typedef int jint;
typedef long long jlong;
typedef signed char jbyte;
''')
    subprocess.run([str(clang),'--target=armv7a-linux-androideabi21','-Oz','-ffreestanding',
        '-fPIC','-fvisibility=hidden','-nostdlib','-fuse-ld=lld','-shared','-Wl,-z,defs,-z,relro,-z,now,-soname,libdashread.so',
        '-I'+str(include),'-I'+str(jdk/'include'),str(source/'playback.c'),str(lib/'libuvccamera-lib.so'),
        '-o',str(lib/'libdashread.so')],check=True)
