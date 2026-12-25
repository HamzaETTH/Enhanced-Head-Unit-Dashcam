/* Optional read-only bridge to the bundled ARMv7 vendor playback API. */
#include <jni.h>
extern int libUsbRead(void *, unsigned, void *, int);
extern unsigned vsInfoStartSectorIndex, asDataStartSectorIndex, vsDataStartSectorIndex;
extern unsigned cmdWriteSectorIndex, cmdReadSectorIndex;
extern void setBoardVer(int);

/* getVerApi selects one of two layouts from the partition start. A timeout
 * can select the directory sector instead. Publish the header address last,
 * before Java enables the command channel. No USB writes in this bridge. */
JNIEXPORT jboolean JNICALL
Java_com_fvision_camera_export_PlaybackCopy_selectCameraLayout(JNIEnv *env, jclass cls, jint base) {
    (void) env; (void) cls;
    if ((base != 0x300 && base != 0x380) ||
        (vsInfoStartSectorIndex != 0x300 && vsInfoStartSectorIndex != 0x380)) return JNI_FALSE;
    asDataStartSectorIndex = base + 1;
    vsDataStartSectorIndex = base + 17;
    cmdWriteSectorIndex = base - 64;
    cmdReadSectorIndex = base - 63;
    setBoardVer(1);
    __atomic_store_n(&vsInfoStartSectorIndex, (unsigned)base, __ATOMIC_RELEASE);
    return JNI_TRUE;
}

JNIEXPORT jint JNICALL
Java_com_fvision_camera_export_PlaybackCopy_receive(JNIEnv *env, jclass cls, jlong handle,
        jint stream, jobject buffer, jint bytes) {
    (void) cls;
    if (!handle || !buffer || bytes <= 0 || (bytes & 511)
            || (*env)->GetDirectBufferCapacity(env, buffer) < bytes) return -1;
    void *data = (*env)->GetDirectBufferAddress(env, buffer);
    if (!data) return -1;
    unsigned sector;
    if (stream == 0 && bytes == 512) sector = vsInfoStartSectorIndex;
    else if (stream == 3 && bytes == 512) sector = 0x300;
    else if (stream == 4 && bytes == 512) sector = 0x380;
    else if (stream == 1 && bytes == 8192) sector = asDataStartSectorIndex;
    else if (stream == 2 && bytes <= 0x4b200) sector = vsDataStartSectorIndex;
    else return -1;
    return libUsbRead((void *)(unsigned) handle, sector, data, bytes);
}
