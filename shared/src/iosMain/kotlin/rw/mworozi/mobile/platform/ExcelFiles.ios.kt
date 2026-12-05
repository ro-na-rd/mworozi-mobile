package rw.mworozi.mobile.platform

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.create
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerMode.UIDocumentPickerModeImport
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.darwin.NSObject
import platform.posix.memcpy

@Composable
actual fun ExcelFilePickerButton(
    label: String,
    enabled: Boolean,
    onPicked: (PickedExcelFile) -> Unit,
    onError: (String) -> Unit,
) {
    val currentOnPicked by rememberUpdatedState(onPicked)
    val currentOnError by rememberUpdatedState(onError)
    var pickerDelegate by remember { mutableStateOf<ExcelDocumentPickerDelegate?>(null) }

    OutlinedButton(
        onClick = {
            val presenter = activeViewController()
            if (presenter == null) {
                currentOnError("The file picker is unavailable. Try again.")
                return@OutlinedButton
            }
            val delegate = ExcelDocumentPickerDelegate(
                onPicked = {
                    pickerDelegate = null
                    currentOnPicked(it)
                },
                onError = {
                    pickerDelegate = null
                    currentOnError(it)
                },
            )
            val picker = UIDocumentPickerViewController(
                documentTypes = listOf("org.openxmlformats.spreadsheetml.sheet"),
                inMode = UIDocumentPickerModeImport,
            )
            picker.delegate = delegate
            picker.allowsMultipleSelection = false
            pickerDelegate = delegate
            presenter.presentViewController(picker, animated = true, completion = null)
        },
        enabled = enabled,
    ) {
        Text(label)
    }
}

@Composable
actual fun SaveExcelFileButton(
    label: String,
    enabled: Boolean,
    fileName: String,
    bytes: ByteArray,
    onSaved: () -> Unit,
    onError: (String) -> Unit,
    mimeType: String,
) {
    val currentBytes by rememberUpdatedState(bytes)
    val currentOnSaved by rememberUpdatedState(onSaved)
    val currentOnError by rememberUpdatedState(onError)

    OutlinedButton(
        onClick = {
            val presenter = activeViewController()
            if (presenter == null) {
                currentOnError("The save sheet is unavailable. Try again.")
                return@OutlinedButton
            }
            val path = NSTemporaryDirectory() + fileName
            val written = NSFileManager.defaultManager.createFileAtPath(
                path,
                contents = currentBytes.toNSData(),
                attributes = null,
            )
            if (!written) {
                currentOnError("The file could not be prepared for saving.")
                return@OutlinedButton
            }
            val share = UIActivityViewController(
                activityItems = listOf(NSURL.fileURLWithPath(path)),
                applicationActivities = null,
            )
            presenter.presentViewController(share, animated = true, completion = null)
            currentOnSaved()
        },
        enabled = enabled,
    ) {
        Text(label)
    }
}

private class ExcelDocumentPickerDelegate(
    private val onPicked: (PickedExcelFile) -> Unit,
    private val onError: (String) -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
        if (url == null) {
            onError("No workbook was selected.")
            return
        }
        val path = url.path
        if (path == null) {
            onError("The selected workbook path is unavailable.")
            return
        }
        val accessed = url.startAccessingSecurityScopedResource()
        try {
            val data = NSData.dataWithContentsOfFile(path)
            if (data == null) {
                onError("The selected workbook could not be read.")
                return
            }
            val fileName = url.lastPathComponent ?: "members.xlsx"
            onPicked(PickedExcelFile(fileName, data.toByteArray()))
        } finally {
            if (accessed) url.stopAccessingSecurityScopedResource()
        }
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = Unit
}

private fun activeViewController(): UIViewController? {
    var controller = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (controller?.presentedViewController != null) {
        controller = controller?.presentedViewController
    }
    return controller
}

@OptIn(ExperimentalForeignApi::class)
private fun ByteArray.toNSData(): NSData =
    usePinned { pinned -> NSData.create(pinned.addressOf(0), size.toULong()) }

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val bytes = ByteArray(length.toInt())
    if (bytes.isNotEmpty()) {
        bytes.usePinned { pinned -> memcpy(pinned.addressOf(0), this.bytes, length) }
    }
    return bytes
}
