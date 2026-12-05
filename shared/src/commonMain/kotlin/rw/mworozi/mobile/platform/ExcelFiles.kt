package rw.mworozi.mobile.platform

import androidx.compose.runtime.Composable

const val EXCEL_MIME_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
const val PDF_MIME_TYPE = "application/pdf"

data class PickedExcelFile(
    val fileName: String,
    val bytes: ByteArray,
)

@Composable
expect fun ExcelFilePickerButton(
    label: String,
    enabled: Boolean,
    onPicked: (PickedExcelFile) -> Unit,
    onError: (String) -> Unit,
)

@Composable
expect fun SaveExcelFileButton(
    label: String,
    enabled: Boolean,
    fileName: String,
    bytes: ByteArray,
    onSaved: () -> Unit,
    onError: (String) -> Unit,
    /** The file's type; Android shows it in the save dialog. iOS shares the file whatever its type. */
    mimeType: String = EXCEL_MIME_TYPE,
)
