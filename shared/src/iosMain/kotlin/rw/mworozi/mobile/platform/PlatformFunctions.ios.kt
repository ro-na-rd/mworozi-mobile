package rw.mworozi.mobile.platform

import platform.Foundation.NSDate
import platform.Foundation.NSUUID

actual fun currentTimestampMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()

actual fun newIdentifier(): String = NSUUID().UUIDString
