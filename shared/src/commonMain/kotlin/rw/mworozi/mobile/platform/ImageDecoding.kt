package rw.mworozi.mobile.platform

import androidx.compose.ui.graphics.ImageBitmap

/** A PNG or JPEG as an image Compose can draw, decoded by the platform (BitmapFactory on Android, Skia on iOS). */
expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap
