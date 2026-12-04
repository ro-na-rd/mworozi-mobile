package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import rw.mworozi.mobile.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.platform.decodeImageBitmap
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The registration's look, as the design (mworozi-mobile-registration, Onboarding) and the Android app draw it:
// the flag stripe and logo at the top, white cards with a light border, labels above the boxes, a blue Next.

internal val RegInk = Color(0xFF09090B)
internal val RegMuted = Color(0xFF71717A)
internal val RegLine = Color(0xFFE4E4E7)
internal val RegBlue = Color(0xFF0789CF)
internal val RegBlueText = Color(0xFF05729F)
internal val RegError = Color(0xFFDC2626)
internal val RegOkContainer = Color(0xFFDCF5E6)
internal val RegOkText = Color(0xFF15803D)
private val RegTile = Color(0xFFFAFAFA)
private val RegTrack = Color(0xFFF4F4F5)
private val RegPlaceholder = Color(0xFFA1A1AA)
private val RegFieldShape = RoundedCornerShape(6.dp)
private val RegCardShape = RoundedCornerShape(12.dp)
private val RegButtonShape = RoundedCornerShape(8.dp)

/** The design's tricolour (blue, yellow, green) at the very top. */
@Composable
internal fun RegFlagStripe() {
    Row(Modifier.fillMaxWidth().height(3.dp)) {
        Box(Modifier.weight(2f).fillMaxHeight().background(Color(0xFF02A1E3)))
        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFAD201)))
        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF20603D)))
    }
}

/** The white header under the flag: the logo on the left, "Sign in" (and Exit, when the host offers it) on the right. */
@OptIn(ExperimentalEncodingApi::class)
@Composable
internal fun RegHeader(onSignIn: () -> Unit, onExit: (() -> Unit)?, chip: String? = null) {
    val logo = remember { decodeImageBitmap(Base64.decode(MWOROZI_LOGO_PNG_BASE64)) }
    Column(Modifier.fillMaxWidth().background(Color.White)) {
        RegFlagStripe()
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                bitmap = logo,
                contentDescription = "Republic of Rwanda · Mworozi Farmer Association",
                // Takes the free width and draws the logo at its left, so the buttons stay at the right.
                alignment = Alignment.CenterStart,
                modifier = Modifier.height(28.dp).weight(1f),
            )
            // The chosen category and role, as the design's header chip (issue #74).
            chip?.let {
                Text(
                    it,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = RegBlueText,
                    maxLines = 1,
                    modifier = Modifier.background(RegBlue.copy(alpha = 0.08f), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            onExit?.let { exit -> RegSmallButton("Exit", exit, outlined = false) }
            RegSmallButton("Sign in", onSignIn)
        }
        HorizontalDivider(color = RegLine)
    }
}

/** A small button as the design's header button: white with a thin border (or plain text). */
@Composable
internal fun RegSmallButton(text: String, onClick: () -> Unit, outlined: Boolean = true) {
    val base = Modifier.clip(RegFieldShape)
    Box(
        (if (outlined) base.border(1.dp, RegLine, RegFieldShape).background(Color.White) else base)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = RegInk)
    }
}

/** "Step N of 4" in blue, the step's question, and one muted line under it. */
@Composable
internal fun RegStepHeading(index: Int, total: Int, title: String, lead: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (index == total - 1) "Last step" else "Step ${index + 1} of $total", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = RegBlue)
        Text(title, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = RegInk)
        Text(lead, fontSize = 14.sp, lineHeight = 20.sp, color = RegMuted)
    }
}

/** A white card with a light border that holds one block of a step. */
@Composable
internal fun RegCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White, RegCardShape)
            .border(1.dp, RegLine, RegCardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** A heading inside a card: a bold title and a muted line under it. */
@Composable
internal fun RegCardHeading(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = RegInk)
        subtitle?.let { Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = RegMuted) }
    }
}

/** A label above a group of choices. */
@Composable
internal fun RegLabel(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = RegInk)
}

/** The problems with the current step, in a red-edged box as the design's alert. */
@Composable
internal fun RegProblems(problems: List<String>) {
    if (problems.isEmpty()) return
    Column(
        Modifier
            .fillMaxWidth()
            .background(RegError.copy(alpha = 0.03f), RegButtonShape)
            .border(1.dp, RegError.copy(alpha = 0.3f), RegButtonShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            if (problems.size == 1) "There is 1 thing to fix" else "There are ${problems.size} things to fix",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFFB91C1C),
        )
        problems.forEach { Text("• $it", fontSize = 13.sp, lineHeight = 18.sp, color = Color(0xFFB91C1C)) }
    }
}

/** A short message (offline data, a sync result) in a light bordered box. */
@Composable
internal fun RegNotice(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = Color(0xFF3F3F46),
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White, RegButtonShape)
            .border(1.dp, RegLine, RegButtonShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

/**
 * One choice as the design shows it: an optional icon tile, the name and a line of description, and a radio on the
 * right. The selected row has a thicker blue border.
 */
@Composable
internal fun RegChoiceRow(
    selected: Boolean,
    title: String,
    description: String?,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) RegBlue.copy(alpha = 0.035f) else Color.White, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) RegBlue else RegLine, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon?.let {
            Box(
                Modifier
                    .size(36.dp)
                    .background(if (selected) RegBlue.copy(alpha = 0.1f) else RegTile, RoundedCornerShape(8.dp))
                    .border(1.dp, RegLine, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) { it() }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = RegInk)
            description?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = RegMuted) }
        }
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = RegBlue),
        )
    }
}

/** A plain radio line, for short lists such as gender or the education level. */
@Composable
internal fun RegRadioRow(selected: Boolean, label: String, description: String? = null, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RegFieldShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = RegBlue))
        Column(Modifier.padding(start = 10.dp)) {
            Text(label, fontSize = 14.sp, color = RegInk)
            description?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.sp, color = RegMuted) }
        }
    }
}

/** A tick box line, for questions with several answers. */
@Composable
internal fun RegCheckRow(checked: Boolean, label: String, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RegFieldShape)
            .selectable(selected = checked, role = Role.Checkbox, onClick = onToggle)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = RegBlue))
        Text(label, fontSize = 14.sp, lineHeight = 18.sp, color = RegInk, modifier = Modifier.padding(start = 10.dp))
    }
}

/** A yes/no question: the question, then two segments side by side as the design's toggle. */
@Composable
internal fun RegYesNo(question: String, value: Boolean?, onChange: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RegLabel(question)
        Row(
            Modifier.background(RegTrack, RegButtonShape).padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf(true to "Yes", false to "No").forEach { (answer, text) ->
                val on = value == answer
                Box(
                    Modifier
                        .clip(RegFieldShape)
                        .background(if (on) Color.White else Color.Transparent, RegFieldShape)
                        .then(if (on) Modifier.border(1.dp, RegLine, RegFieldShape) else Modifier)
                        .selectable(selected = on, role = Role.RadioButton) { onChange(answer) }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (on) RegInk else Color(0xFF52525B))
                }
            }
        }
    }
}

/**
 * A labelled text box: the label above, a 44 dp box with a thin border, and an optional line under it. A password box
 * has the show/hide eye at the end.
 */
@Composable
internal fun RegField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    placeholder: String? = null,
    supporting: String? = null,
    isError: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val borderColor = when {
        isError -> RegError
        focused -> RegBlue
        else -> RegLine
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RegLabel(label)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 15.sp, color = RegInk),
            cursorBrush = SolidColor(RegBlue),
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
            visualTransformation = if (password && !shown) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .onFocusChanged { focused = it.isFocused }
                .background(Color.White, RegFieldShape)
                .border(1.dp, borderColor, RegFieldShape)
                .padding(start = 12.dp, end = if (password) 4.dp else 12.dp),
            decorationBox = { inner ->
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty() && placeholder != null) Text(placeholder, fontSize = 15.sp, color = RegPlaceholder)
                        inner()
                    }
                    if (password) {
                        IconButton(
                            onClick = { shown = !shown },
                            modifier = Modifier.size(36.dp).semantics {
                                contentDescription = if (shown) "Hide password" else "Show password"
                            },
                        ) { PasswordVisibilityIcon(shown = shown, tint = RegMuted) }
                    }
                }
            },
        )
        supporting?.let { Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = if (isError) RegError else RegMuted) }
    }
}

/** A read-only box that opens a list (Province, District, ...). Greyed until the level above is chosen. */
@Composable
internal fun RegSelectField(label: String, value: String, placeholder: String, enabled: Boolean, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (enabled) RegInk else RegMuted)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(RegFieldShape)
                .background(if (enabled) Color.White else RegTile, RegFieldShape)
                .border(1.dp, if (enabled) RegLine else RegLine.copy(alpha = 0.6f), RegFieldShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                value.ifEmpty { placeholder },
                fontSize = 15.sp,
                color = if (value.isEmpty()) RegPlaceholder else RegInk,
                modifier = Modifier.weight(1f),
            )
            Text("▾", fontSize = 14.sp, color = RegMuted)
        }
    }
}

/** The list behind an open area select: sorted A to Z, with a search box when it is long. */
@Composable
internal fun RegAreaDialog(
    title: String,
    options: List<AdminAreaDto>,
    loading: Boolean,
    error: String?,
    onPick: (AdminAreaDto) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember(title) { mutableStateOf("") }
    val sorted = remember(options) { options.sortedBy { it.name.lowercase() } }
    val shown = if (query.isBlank()) sorted else sorted.filter { it.name.contains(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = RegBlue) } },
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = RegInk) },
        text = {
            // The dialog is its own layer, so this list is the only scrolling column in it.
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (sorted.size > 6) {
                    RegField("Search", query, { query = it }, placeholder = "Type a name")
                }
                if (loading) {
                    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = RegBlue, strokeWidth = 2.dp)
                        Text("Loading…", fontSize = 13.sp, color = RegMuted, modifier = Modifier.padding(start = 10.dp))
                    }
                }
                error?.let { Text(it, fontSize = 13.sp, color = if (options.isEmpty()) RegError else RegMuted) }
                shown.forEach { area ->
                    Text(
                        area.name,
                        fontSize = 15.sp,
                        color = RegInk,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RegFieldShape)
                            .clickable { onPick(area) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                    )
                }
                if (!loading && error == null && options.isEmpty()) Text("Nothing to choose here.", fontSize = 13.sp, color = RegMuted)
                if (!loading && options.isNotEmpty() && shown.isEmpty()) Text("No results.", fontSize = 13.sp, color = RegMuted)
            }
        },
    )
}

/** The main action: blue, 44 dp, rounded. Shows a spinner while busy. */
@Composable
internal fun RegPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier.height(44.dp),
        shape = RegButtonShape,
        contentPadding = PaddingValues(horizontal = 20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = RegBlue, contentColor = Color.White),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
        else Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A secondary action: white with a thin border. */
@Composable
internal fun RegSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RegButtonShape,
        border = BorderStroke(1.dp, RegLine),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = RegInk),
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** The bar under each step: the hint (first step) or Back, and the blue "Save and continue" or "Submit for approval". */
@Composable
internal fun RegBottomBar(
    first: Boolean,
    last: Boolean,
    busy: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSaveLater: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth().background(Color.White)) {
        onSaveLater?.let { save ->
            RegSecondaryButton(
                "Save and finish later",
                save,
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                enabled = !busy,
            )
        }
        HorizontalDivider(color = RegLine)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.weight(1f)) {
                if (first) {
                    Text("Fields are required unless marked optional.", fontSize = 12.sp, lineHeight = 16.sp, color = RegMuted)
                } else {
                    TextButton(onClick = onBack, enabled = !busy, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("← Back", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF3F3F46))
                    }
                }
            }
            RegPrimaryButton(if (last) "Submit for approval" else "Save and continue →", onNext, busy = busy)
        }
    }
}

/** A round, numbered dot as the design's "What happens next" timeline. */
@Composable
internal fun RegTimelineDot(number: Int, done: Boolean) {
    Box(
        Modifier
            .size(22.dp)
            .background(if (done) RegOkContainer else Color.White, RoundedCornerShape(11.dp))
            .then(if (done) Modifier else Modifier.border(1.dp, Color(0xFFD4D4D8), RoundedCornerShape(11.dp))),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (done) "✓" else "$number", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (done) RegOkText else RegMuted)
    }
}

/**
 * The line icon for a category, as the design draws it: an egg for poultry, a pig's head for piggery, a honeycomb
 * cell for apiculture. Drawn on a 24-unit grid so it keeps its shape at any size.
 */
@Composable
internal fun RegCategoryGlyph(code: String?, color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val s = size.width / 24f
        val stroke = Stroke(width = 1.8f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (code) {
            "poultry" -> drawOval(color, topLeft = Offset(6f * s, 3f * s), size = Size(12f * s, 18f * s), style = stroke)
            "piggery" -> {
                drawCircle(color, radius = 8f * s, center = Offset(12f * s, 13f * s), style = stroke)
                drawPath(Path().apply { moveTo(5f * s, 8f * s); lineTo(6f * s, 2.5f * s); lineTo(10f * s, 6f * s) }, color, style = stroke)
                drawPath(Path().apply { moveTo(19f * s, 8f * s); lineTo(18f * s, 2.5f * s); lineTo(14f * s, 6f * s) }, color, style = stroke)
                drawOval(color, topLeft = Offset(9f * s, 11.5f * s), size = Size(6f * s, 4f * s), style = stroke)
            }
            "apiculture" -> {
                val path = Path()
                for (i in 0 until 6) {
                    val angle = (-90.0 + 60.0 * i) * PI / 180.0
                    val x = (12.0 + 9.0 * cos(angle)).toFloat() * s
                    val y = (12.0 + 9.0 * sin(angle)).toFloat() * s
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, color, style = stroke)
            }
            else -> drawCircle(color, radius = 8f * s, center = Offset(12f * s, 12f * s), style = stroke)
        }
    }
}

// ---- Farm summaries, as the Android app's FarmSummary ----

/**
 * The one-line summary of a farm's answers, e.g. "Broiler: 1,500 birds in 2 houses" (poultry), "Breeding: 24 pigs ·
 * Middle · room for 60 pigs" (piggery), "Modern: 50 hives, 42 in use" (apiary). Null when nothing is answered yet.
 */
internal fun regFarmSummary(category: String?, answers: Map<String, JsonElement>): String? = when (category) {
    "poultry" -> {
        list(answers, "productions").mapNotNull { production ->
            val birds = number(answers, production + "Now")
            val houses = number(answers, production + "Houses")
            if (birds == null && houses == null) null
            else "${poultryLabel(production)}: ${count(birds)} birds in ${count(houses)} ${if (houses == 1L) "house" else "houses"}"
        }.joinToString(" · ").ifBlank { null }
    }
    "piggery" -> {
        val productions = list(answers, "productions").mapNotNull { production ->
            val pigs = number(answers, if (production == "breeder") "breederNow" else "meatNow") ?: return@mapNotNull null
            "${if (production == "breeder") "Breeding" else "Fattening"}: ${count(pigs)} pigs"
        }
        if (productions.isEmpty()) {
            null
        } else {
            val parts = mutableListOf(productions.joinToString(" · "))
            text(answers, "farmerType")?.let { parts += it.replaceFirstChar { c -> c.uppercase() } }
            number(answers, "capacity")?.let { parts += "room for ${count(it)} pigs" }
            list(answers, "housing").takeIf { it.isNotEmpty() }?.let { housing ->
                parts += housing.joinToString(", ") { it.replaceFirstChar { c -> c.uppercase() } }
            }
            parts.joinToString(" · ")
        }
    }
    "apiculture" -> {
        val parts = mutableListOf<String>()
        if ("modern" in list(answers, "hives")) {
            val onSite = number(answers, "modernHives")
            val inUse = number(answers, "now")
            if (onSite != null || inUse != null) parts += "Modern: ${count(onSite)} hives, ${count(inUse)} in use"
        }
        if ("traditional" in list(answers, "hives")) {
            number(answers, "traditionalHives")?.let { parts += "Traditional: ${count(it)} hives" }
        }
        parts.joinToString(" · ").ifBlank { null }
    }
    else -> null
}

/** Piggery occupancy: pigs now as a share of the maximum capacity, in whole percent. Null until both are given. */
internal fun regPigOccupancy(answers: Map<String, JsonElement>): Int? {
    val breeders = number(answers, "breederNow")
    val meat = number(answers, "meatNow")
    val capacity = number(answers, "capacity") ?: return null
    if (capacity <= 0L || (breeders == null && meat == null)) return null
    return (((breeders ?: 0L) + (meat ?: 0L)) * 100 / capacity).toInt()
}

/** A whole number with commas between thousands: 1500 → 1,500. */
internal fun regThousands(value: Long): String {
    val digits = kotlin.math.abs(value).toString()
    val grouped = digits.reversed().chunked(3).joinToString(",").reversed()
    return if (value < 0) "-$grouped" else grouped
}

private fun poultryLabel(production: String): String = when (production) {
    "layer" -> "Layer"
    "broiler" -> "Broiler"
    "dual" -> "Dual-purpose"
    "indigenous" -> "Indigenous"
    "turkey" -> "Turkey"
    "duck" -> "Duck"
    else -> production.replaceFirstChar { it.uppercase() }
}

private fun number(answers: Map<String, JsonElement>, key: String): Long? =
    (answers[key] as? JsonPrimitive)?.content?.replace(Regex("[\\s,]"), "")?.toDoubleOrNull()?.toLong()

private fun count(value: Long?): String = value?.let(::regThousands) ?: "—"

private fun text(answers: Map<String, JsonElement>, key: String): String? =
    (answers[key] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }

private fun list(answers: Map<String, JsonElement>, key: String): List<String> =
    (answers[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()

/** A list to choose one from (the dropdowns of the registration), with search when it is long. */
@Composable
internal fun RegChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember(title) { mutableStateOf("") }
    val shown = if (query.isBlank()) options else options.filter { it.second.contains(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = RegBlue) } },
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = RegInk) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (options.size > 8) RegField("Search", query, { query = it }, placeholder = "Type to search")
                shown.forEach { (code, label) ->
                    val on = code == selected
                    Text(
                        (if (on) "✓  " else "") + label,
                        fontSize = 15.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (on) RegBlue else RegInk,
                        modifier = Modifier.fillMaxWidth().clip(RegFieldShape).clickable { onPick(code) }.padding(horizontal = 8.dp, vertical = 12.dp),
                    )
                }
                if (options.isNotEmpty() && shown.isEmpty()) Text("No results.", fontSize = 13.sp, color = RegMuted)
            }
        },
    )
}

private val MONTH_NAMES = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

/**
 * The date of birth as three dropdowns, day, month and year (from 16 years ago back), instead of typing a date.
 * [value] and the answer are YYYY-MM-DD; the answer is given once all three are chosen.
 */
@Composable
internal fun RegDateOfBirth(value: String, onChange: (String) -> Unit) {
    val parts = value.split('-')
    var year by remember { mutableStateOf(parts.getOrNull(0)?.toIntOrNull()) }
    var month by remember { mutableStateOf(parts.getOrNull(1)?.toIntOrNull()) }
    var day by remember { mutableStateOf(parts.getOrNull(2)?.toIntOrNull()) }
    var open by remember { mutableStateOf<String?>(null) }
    val thisYear = rw.mworozi.mobile.domain.RegistrationValidation.ageYears("2000-01-01", rw.mworozi.mobile.platform.currentTimestampMillis())?.plus(2000) ?: 2026
    fun emit() {
        val y = year
        val m = month
        val d = day
        if (y != null && m != null && d != null) {
            onChange("${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}")
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Date of birth", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = RegInk)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(0.8f)) { RegSelectField("Day", day?.toString().orEmpty(), "Day", true) { open = "day" } }
            Box(Modifier.weight(1.3f)) { RegSelectField("Month", month?.let { MONTH_NAMES[it - 1] }.orEmpty(), "Month", true) { open = "month" } }
            Box(Modifier.weight(1f)) { RegSelectField("Year", year?.toString().orEmpty(), "Year", true) { open = "year" } }
        }
    }
    when (open) {
        "day" -> RegChoiceDialog("Day", (1..31).map { "$it" to "$it" }, day?.toString(), { day = it.toInt(); open = null; emit() }) { open = null }
        "month" -> RegChoiceDialog("Month", MONTH_NAMES.mapIndexed { i, n -> "${i + 1}" to n }, month?.toString(), { month = it.toInt(); open = null; emit() }) { open = null }
        "year" -> RegChoiceDialog("Year", (thisYear - 16 downTo thisYear - 100).map { "$it" to "$it" }, year?.toString(), { year = it.toInt(); open = null; emit() }) { open = null }
    }
}
