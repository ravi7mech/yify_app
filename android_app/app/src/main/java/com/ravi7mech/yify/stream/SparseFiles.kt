package com.ravi7mech.yify.stream

import android.os.ParcelFileDescriptor
import android.system.OsConstants
import android.util.Log
import java.io.File

/** Releases the disk space used by byte ranges of a file while keeping its size (see `cpp/sparse.c`). */
object SparseFiles {

    private val loaded = runCatching { System.loadLibrary("yifysparse") }
        .onFailure { Log.w("SparseFiles", "Native library unavailable", it) }
        .isSuccess

    /** Whether the last call could free space; false on filesystems without hole punching. */
    @Volatile var supported = loaded
        private set

    /** Frees each `(offset, length)` range of [file]. Returns false if the filesystem can't do it. */
    fun punchHoles(file: File, ranges: List<LongRange>): Boolean {
        if (!supported || ranges.isEmpty()) return supported
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE).use { pfd ->
            for (range in ranges) {
                val err = nativePunchHole(pfd.fd, range.first, range.last - range.first + 1)
                if (err == OsConstants.EOPNOTSUPP || err == OsConstants.ENOSYS) {
                    supported = false
                    return false
                }
                if (err != 0) Log.w("SparseFiles", "fallocate failed for ${file.name}: errno $err")
            }
        }
        return true
    }

    @JvmStatic private external fun nativePunchHole(fd: Int, offset: Long, length: Long): Int
}
