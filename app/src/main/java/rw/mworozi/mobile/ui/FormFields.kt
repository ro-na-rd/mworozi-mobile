package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.RowScope
import rw.mworozi.mobile.ui.theme.Muted

// The look of the design (Login and Onboarding): 6 dp corners, 40 dp controls, labels above the boxes.

val FieldShape = RoundedCornerShape(6.dp)
private val PlaceholderColor = Color(0xFFA1A1AA)

/**
 * A labelled text box. The label sits above the box, the box is 40 dp tall with a thin border, and a password
 * box has a show/hide icon at the end.
 */
@Composable
fun FormField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    placeholder: String? = null,
    supporting: String? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    /** Shown at the right of the label, e.g. a "Forgot?" link. */
    labelTrailing: (@Composable () -> Unit)? = null,
    /** Whole numbers are shown with thousands separators (1,500); the value itself stays plain digits. */
    thousands: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val borderColor = when {
        isError -> MaterialTheme.colorScheme.error
        focused -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.outline
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onBackground)
            labelTrailing?.invoke()
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(fontSize = 14.sp, color = MaterialTheme.colorScheme.onBackground),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
            visualTransformation = when {
                password && !shown -> PasswordVisualTransformation()
                thousands -> ThousandsSeparator
                else -> VisualTransformation.None
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .onFocusChanged { focused = it.isFocused }
                .background(Color.White, FieldShape)
                .border(1.dp, borderColor, FieldShape)
                .padding(start = 10.dp, end = if (password) 4.dp else 10.dp),
            decorationBox = { inner ->
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(placeholder, fontSize = 14.sp, color = PlaceholderColor)
                        }
                        inner()
                    }
                    if (password) {
                        IconButton(
                            onClick = { shown = !shown },
                            modifier = Modifier.size(32.dp).semantics {
                                contentDescription = if (shown) "Hide password" else "Show password"
                            },
                        ) {
                            PasswordVisibilityIcon(shown = shown)
                        }
                    }
                }
            },
        )
        supporting?.let { Text(it, fontSize = 12.sp, color = Muted) }
    }
}

/**
 * Shows digits in threes with commas (1500 → 1,500). Text that is not all digits is shown as typed.
 * The cursor position is mapped both ways, so typing and deleting keep it in place.
 */
private object ThousandsSeparator : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty() || !raw.all { it.isDigit() }) return TransformedText(text, OffsetMapping.Identity)
        val shown = StringBuilder()
        val toShown = IntArray(raw.length + 1)
        for (i in raw.indices) {
            if (i > 0 && (raw.length - i) % 3 == 0) shown.append(',')
            toShown[i] = shown.length
            shown.append(raw[i])
        }
        toShown[raw.length] = shown.length
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = toShown[offset.coerceIn(0, raw.length)]
            override fun transformedToOriginal(offset: Int): Int {
                val end = offset.coerceIn(0, shown.length)
                return (0 until end).count { shown[it] != ',' }
            }
        }
        return TransformedText(AnnotatedString(shown.toString()), mapping)
    }
}

/** The main action of a screen: brand colour, 40 dp, 6 dp corners. */
@Composable
fun PrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        enabled = enabled,
        shape = FieldShape,
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) {
        content()
    }
}

/** A secondary action: white with a thin border, 40 dp, 6 dp corners. */
@Composable
fun SecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        enabled = enabled,
        shape = FieldShape,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) {
        content()
    }
}

/** A heading for a block of a form: a bold title and a muted line under it. */
@Composable
fun FormHeading(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
        subtitle?.let { Text(it, fontSize = 12.sp, color = Muted) }
    }
}
