// Frees disk blocks inside a file without changing its size ("punching a hole"), so a stream can
// keep only a sliding window of the movie on devices with very little storage.
#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <linux/falloc.h>

JNIEXPORT jint JNICALL
Java_com_ravi7mech_yify_stream_SparseFiles_nativePunchHole(JNIEnv *env, jclass clazz, jint fd, jlong offset, jlong length) {
    (void) env;
    (void) clazz;
    if (fallocate64(fd, FALLOC_FL_PUNCH_HOLE | FALLOC_FL_KEEP_SIZE, (off64_t) offset, (off64_t) length) == 0) return 0;
    return errno;
}
