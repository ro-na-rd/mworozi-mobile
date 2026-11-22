package rw.mworozi.mobile.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import rw.mworozi.mobile.R
import rw.mworozi.mobile.i18n.t
import kotlin.math.abs

private data class Slide(@DrawableRes val image: Int, val caption: String)

/** The web's sign-in hero: seven photos with captions, changing every few seconds. */
private val SLIDES = listOf(
    Slide(R.drawable.hero_farmers, "Farmers across Rwanda · poultry, piggery and apiculture"),
    Slide(R.drawable.hero_hills, "Smallholder farms on the hills"),
    Slide(R.drawable.hero_poultry, "Poultry · flocks, hatcheries and feed"),
    Slide(R.drawable.hero_piggery, "Piggery · breeding, fattening and movements"),
    Slide(R.drawable.hero_apiculture, "Apiculture · apiaries, hives and honey"),
    Slide(R.drawable.hero_farms, "One record for every farm, wherever it is"),
    Slide(R.drawable.hero_traceability, "Traceability from the farm to the market"),
)

private const val INTERVAL_MS = 6500L

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeroSlideshow(modifier: Modifier = Modifier) {
    var index by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }

    // Moves on by itself. Tapping or swiping the photo moves it by hand and restarts the timer.
    LaunchedEffect(index, paused) {
        if (!paused) {
            delay(INTERVAL_MS)
            index = (index + 1) % SLIDES.size
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(340.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF0B1F17))
            .pointerInput(Unit) {
                detectTapGestures(onPress = { paused = true }, onTap = { index = (index + 1) % SLIDES.size })
            }
            .pointerInput(Unit) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { paused = true; drag = 0f },
                    onDragEnd = {
                        if (abs(drag) > 60f) index = (index + if (drag < 0) 1 else SLIDES.size - 1) % SLIDES.size
                        paused = false
                    },
                    onHorizontalDrag = { _, amount -> drag += amount },
                )
            },
    ) {
        SLIDES.forEachIndexed { i, slide ->
            val active = i == index
            val alpha by animateFloatAsState(if (active) 1f else 0f, tween(1400), label = "alpha$i")
            // The active photo drifts slowly; the others wait at a larger zoom, ready to settle.
            val scale by animateFloatAsState(if (active) 1f else 1.06f, tween(if (active) 9000 else 1200), label = "scale$i")
            Image(
                painter = painterResource(slide.image),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(alpha)
                    .graphicsLayer { scaleX = scale; scaleY = scale },
            )
        }

        // A dark fade from the bottom, so the white text stays readable on every photo.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0x3306100C), Color(0x9906100C), Color(0xEB06100C)))),
        )

        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "mworozi",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Text(
                t("Empowering Associations, Connecting Farmers, Strengthening Value Chains."),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
            )
            Text(
                t("Registration, production records and traceability for poultry, piggery and apiculture."),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
            )
            // Wraps onto a second line when the language makes the badges long.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Poultry", "Piggery", "Apiculture").forEach { badge ->
                    Text(
                        t(badge),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.18f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            AnimatedContent(
                targetState = index,
                transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(300)) },
                label = "caption",
            ) { i ->
                Text(
                    "— ${t(SLIDES[i].caption)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
        }

        // Dots: the current photo is a longer bar. Tap one to jump to it.
        Row(
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SLIDES.indices.forEach { i ->
                val width by animateDpAsState(if (i == index) 24.dp else 8.dp, tween(300), label = "dot$i")
                Box(
                    modifier = Modifier
                        .height(4.dp)
                        .width(width)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (i == index) Color.White else Color.White.copy(alpha = 0.4f))
                        .pointerInput(i) { detectTapGestures(onTap = { index = i }) },
                )
            }
        }
    }
}
