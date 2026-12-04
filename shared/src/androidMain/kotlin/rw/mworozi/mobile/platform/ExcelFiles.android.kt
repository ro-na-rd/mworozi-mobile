package rw.mworozi.mobile.platform

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import android.database.Cursor
import android.provider.OpenableColumns
import java.io.IOException

@Composable
actual fun ExcelFilePickerButton(
    label: String,
    enabled: Boolean,
    onPicked: (PickedExcelFile) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    val currentOnError by rememberUpdatedState(onError)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val fileName = context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getStringOrNull(0) else null
                } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "members.xlsx"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null) {
                    currentOnError("The selected workbook could not be read.")
                } else {
                    currentOnPicked(PickedExcelFile(fileName, bytes))
                }
            } catch (e: IOException) {
                currentOnError(e.message ?: "The selected workbook could not be read.")
            } catch (e: SecurityException) {
                currentOnError("The selected workbook is no longer available. Choose it again.")
            }
        }
    }

    OutlinedButton(
        onClick = {
            launcher.launch(
                arrayOf(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-excel",
                ),
            )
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
) {
    val context = LocalContext.current
    val currentBytes by rememberUpdatedState(bytes)
    val currentOnSaved by rememberUpdatedState(onSaved)
    val currentOnError by rememberUpdatedState(onError)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    )) { uri ->
        if (uri != null) {
            try {
                val output = context.contentResolver.openOutputStream(uri)
                if (output == null) {
                    currentOnError("The selected location could not be opened.")
                } else {
                    output.use { it.write(currentBytes) }
                    currentOnSaved()
                }
            } catch (e: IOException) {
                currentOnError(e.message ?: "The template could not be saved.")
            } catch (e: SecurityException) {
                currentOnError("The selected location is no longer available.")
            }
        }
    }

    OutlinedButton(
        onClick = { launcher.launch(fileName) },
        enabled = enabled,
    ) {
        Text(label)
    }
}

private fun Cursor.getStringOrNull(index: Int): String? =
    if (isNull(index)) null else getString(index)
