package rw.mworozi.mobile.ui
import rw.mworozi.mobile.i18n.t

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.RadioButton
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import rw.mworozi.mobile.R
import rw.mworozi.mobile.ui.theme.Muted
import rw.mworozi.mobile.ui.theme.SuccessContainer
import rw.mworozi.mobile.ui.theme.SuccessText
import rw.mworozi.mobile.ui.theme.WarningContainer
import rw.mworozi.mobile.ui.theme.WarningText

private val CardShape = RoundedCornerShape(16.dp)

/** A photo with a dark fade and a title, as the web's hero images. */
@Composable
fun HeroBanner(
    @DrawableRes image: Int,
    title: String,
    subtitle: String? = null,
    height: androidx.compose.ui.unit.Dp = 180.dp,
    modifier: Modifier = Modifier,
) {
    // A slow zoom in and out, so the photo feels alive without distracting from the text.
    val zoom by rememberInfiniteTransition(label = "hero").animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse),
        label = "zoom",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CardShape),
    ) {
        Image(
            painter = painterResource(image),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(height).graphicsLayer { scaleX = zoom; scaleY = zoom },
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC09090B)))),
        )
        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f)) }
        }
    }
}

/** A white card with a thin border and rounded corners: the standard container for a section. */
@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, CardShape),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

/** A number with a label, e.g. "Mortality 2.1%". */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

/** A coloured label, for statuses such as approved, waiting or sent. */
@Composable
fun StatusChip(text: String, tone: ChipTone) {
    val (background, foreground) = when (tone) {
        ChipTone.OK -> SuccessContainer to SuccessText
        ChipTone.WAIT -> WarningContainer to WarningText
        ChipTone.BAD -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
        ChipTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant to Muted
    }
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = foreground,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

enum class ChipTone { OK, WAIT, BAD, NEUTRAL }

/** Where the person is in a multi-step form, e.g. "Step 2 of 4 · About you". */
@Composable
fun StepProgress(index: Int, total: Int, title: String) {
    val progress by animateFloatAsState(targetValue = (index + 1f) / total, animationSpec = tween(400), label = "progress")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(String.format(t("Step %1\$d of %2\$d"), index + 1, total), style = MaterialTheme.typography.bodySmall)
            Text(title, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

/** The photo for a category, as on the web's home page. */
@DrawableRes
fun categoryImage(code: String?): Int = when (code) {
    "poultry" -> R.drawable.hero_poultry
    "piggery" -> R.drawable.hero_piggery
    "apiculture" -> R.drawable.hero_apiculture
    else -> R.drawable.hero_farms
}

/**
 * Fades and rises a list item in, a little after the one before it, so a screen builds up in sequence
 * instead of appearing all at once. Only plays the first time the item is shown.
 */
@Composable
fun Appear(index: Int, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(40L * index.coerceAtMost(12))
        shown = true
    }
    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 6 },
    ) {
        content()
    }
}

/**
 * A selectable card, as the web's choices: an optional photo, a title, a description, and a clear
 * selected state (a thicker brand border and a tick). Used for categories and roles.
 */
@Composable
fun ChoiceCard(
    selected: Boolean,
    title: String,
    description: String?,
    @DrawableRes image: Int? = null,
    onClick: () -> Unit,
) {
    val borderColor by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        tween(200),
        label = "border",
    )
    val borderWidth by animateDpAsState(if (selected) 2.dp else 1.dp, tween(200), label = "width")
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(borderWidth, borderColor, CardShape)
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column {
            image?.let {
                Image(
                    painter = painterResource(it),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(112.dp),
                )
            }
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                RadioButton(selected = selected, onClick = null)
            }
        }
    }
}
