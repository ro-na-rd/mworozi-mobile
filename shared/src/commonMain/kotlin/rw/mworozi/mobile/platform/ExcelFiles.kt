package rw.mworozi.mobile.platform

import androidx.compose.runtime.Composable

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
)
