@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rw.mworozi.mobile.platform

import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.Foundation.NSUUID
import platform.posix.gettimeofday
import platform.posix.timeval

actual fun currentTimestampMillis(): Long = memScoped {
    val time = alloc<timeval>()
    gettimeofday(time.ptr, null)
    time.tv_sec * 1000L + time.tv_usec / 1000L
}

actual fun newIdentifier(): String = NSUUID().UUIDString
