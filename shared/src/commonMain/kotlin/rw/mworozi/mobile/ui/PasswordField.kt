package rw.mworozi.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/**
 * The eye icon for a password field: an open eye when the password is hidden (tap to show), and the same eye
 * crossed out when it is shown (tap to hide). Drawn here so both platforms show the same icon.
 */
@Composable
fun PasswordVisibilityIcon(shown: Boolean, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Canvas(Modifier.size(24.dp)) {
        val s = size.width / 24f
        val stroke = Stroke(width = 2f * s, cap = StrokeCap.Round)
        val eye = Path().apply {
            moveTo(2f * s, 12f * s)
            quadraticBezierTo(12f * s, 4f * s, 22f * s, 12f * s)
            quadraticBezierTo(12f * s, 20f * s, 2f * s, 12f * s)
            close()
        }
        drawPath(eye, tint, style = stroke)
        drawCircle(tint, radius = 3f * s, center = Offset(12f * s, 12f * s), style = stroke)
        if (shown) {
            drawLine(tint, Offset(3f * s, 3f * s), Offset(21f * s, 21f * s), strokeWidth = 2f * s, cap = StrokeCap.Round)
        }
    }
}

/**
 * A password box with a show/hide icon at the end. The password is hidden until the person taps the icon.
 * [supporting] is a hint or error shown under the box.
 */
@Composable
fun PasswordTextField(
    value: String,
    onValueChange: (String) -> Unit,
    /** Null: no floating label (the page writes the label above the field, as the design does). */
    label: String?,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    isError: Boolean = false,
    supporting: String? = null,
) {
    var shown by remember { mutableStateOf(false) }
    val support: (@Composable () -> Unit)? = supporting?.let { text -> @Composable { Text(text) } }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label?.let { text -> { Text(text) } },
        singleLine = true,
        enabled = enabled,
        isError = isError,
        supportingText = support,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(
                onClick = { shown = !shown },
                modifier = Modifier.semantics {
                    contentDescription = if (shown) "Hide password" else "Show password"
                },
            ) {
                PasswordVisibilityIcon(shown = shown)
            }
        },
        modifier = modifier,
    )
}
