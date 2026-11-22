package rw.mworozi.mobile.platform

import java.util.UUID

actual fun currentTimestampMillis(): Long = System.currentTimeMillis()

actual fun newIdentifier(): String = UUID.randomUUID().toString()
