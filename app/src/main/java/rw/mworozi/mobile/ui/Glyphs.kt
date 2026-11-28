package rw.mworozi.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * The line icon for a category, as the design draws it: an egg for poultry, a pig's head for piggery,
 * a honeycomb cell for apiculture. Drawn on a 24-unit grid so it keeps its shape at any size.
 */
@Composable
fun CategoryGlyph(code: String?, color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val s = size.width / 24f
        val stroke = Stroke(width = 1.8f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (code) {
            "poultry" -> drawOval(color, topLeft = Offset(6f * s, 3f * s), size = Size(12f * s, 18f * s), style = stroke)
            "piggery" -> {
                drawCircle(color, radius = 8f * s, center = Offset(12f * s, 13f * s), style = stroke)
                drawPath(
                    Path().apply { moveTo(5f * s, 8f * s); lineTo(6f * s, 2.5f * s); lineTo(10f * s, 6f * s) },
                    color,
                    style = stroke,
                )
                drawPath(
                    Path().apply { moveTo(19f * s, 8f * s); lineTo(18f * s, 2.5f * s); lineTo(14f * s, 6f * s) },
                    color,
                    style = stroke,
                )
                drawOval(color, topLeft = Offset(9f * s, 11.5f * s), size = Size(6f * s, 4f * s), style = stroke)
            }
            "apiculture" -> {
                val path = Path()
                for (i in 0 until 6) {
                    val angle = Math.toRadians(-90.0 + 60.0 * i)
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

/** A small flag for the language: the United Kingdom's for English, Rwanda's for Kinyarwanda. */
@Composable
fun LanguageFlag(code: String, modifier: Modifier = Modifier.size(width = 22.dp, height = 15.dp)) {
    Canvas(modifier.clip(RoundedCornerShape(2.dp))) {
        val w = size.width
        val h = size.height
        if (code == "rw") {
            drawRect(Color(0xFF00A1DE), size = Size(w, h / 3f))
            drawRect(Color(0xFFFAD201), topLeft = Offset(0f, h / 3f), size = Size(w, h / 3f))
            drawRect(Color(0xFF20603D), topLeft = Offset(0f, 2f * h / 3f), size = Size(w, h / 3f))
            drawCircle(Color(0xFFFAD201), radius = h * 0.12f, center = Offset(w * 0.8f, h * 0.2f))
        } else {
            val red = Color(0xFFC8102E)
            drawRect(Color(0xFF012169))
            drawLine(Color.White, Offset(0f, 0f), Offset(w, h), strokeWidth = h * 0.3f)
            drawLine(Color.White, Offset(w, 0f), Offset(0f, h), strokeWidth = h * 0.3f)
            drawLine(red, Offset(0f, 0f), Offset(w, h), strokeWidth = h * 0.1f)
            drawLine(red, Offset(w, 0f), Offset(0f, h), strokeWidth = h * 0.1f)
            drawRect(Color.White, topLeft = Offset(w * 0.4f, 0f), size = Size(w * 0.2f, h))
            drawRect(Color.White, topLeft = Offset(0f, h * 0.4f), size = Size(w, h * 0.2f))
            drawRect(red, topLeft = Offset(w * 0.45f, 0f), size = Size(w * 0.1f, h))
            drawRect(red, topLeft = Offset(0f, h * 0.45f), size = Size(w, h * 0.1f))
        }
    }
}
