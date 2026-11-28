package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The language switch of the design's sign-in page: a bordered button with the flag, the language's name and a chevron,
 * opening a "Language" menu with Kinyarwanda (Rwanda's flag) and English (the United Kingdom's), the chosen one ticked.
 * [current] is "en" or "rw".
 */
@Composable
fun LanguageMenu(current: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val name = if (current == "rw") "Kinyarwanda" else "English"
    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .border(BorderStroke(1.dp, Color(0xFFE4E4E7)), RoundedCornerShape(6.dp))
                .background(Color.White)
                .clickable { open = true }
                .semantics { contentDescription = "Language: $name" }
                .padding(start = 10.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Flag(current)
            androidx.compose.material3.Text(name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF09090B))
            Chevron()
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(Color.White)) {
            androidx.compose.material3.Text(
                if (current == "rw") "Ururimi" else "Language",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF71717A),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            listOf("rw" to "Kinyarwanda", "en" to "English").forEach { (code, label) ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Flag(code)
                            Spacer(Modifier.width(10.dp))
                            androidx.compose.material3.Text(label, fontSize = 14.sp, color = Color(0xFF09090B), modifier = Modifier.width(110.dp))
                            if (code == current) androidx.compose.material3.Text("✓", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0789CF))
                        }
                    },
                    onClick = {
                        open = false
                        onSelect(code)
                    },
                )
            }
        }
    }
}

/** Rwanda's flag for Kinyarwanda, the United Kingdom's for English, as the design draws them. */
@Composable
fun Flag(code: String, modifier: Modifier = Modifier.size(width = 20.dp, height = 14.dp)) {
    Canvas(modifier.clip(RoundedCornerShape(2.dp))) {
        val w = size.width
        val h = size.height
        if (code == "rw") {
            drawRect(Color(0xFF00A1DE), size = Size(w, h / 2f))
            drawRect(Color(0xFFFAD201), topLeft = Offset(0f, h / 2f), size = Size(w, h / 4f))
            drawRect(Color(0xFF20603D), topLeft = Offset(0f, 3f * h / 4f), size = Size(w, h / 4f))
            drawCircle(Color(0xFFFAD201), radius = h * 0.12f, center = Offset(w * 0.8f, h * 0.25f))
        } else {
            val red = Color(0xFFC8102E)
            drawRect(Color(0xFF012169))
            drawLine(Color.White, Offset(0f, 0f), Offset(w, h), strokeWidth = h * 0.2f)
            drawLine(Color.White, Offset(w, 0f), Offset(0f, h), strokeWidth = h * 0.2f)
            drawLine(red, Offset(0f, 0f), Offset(w, h), strokeWidth = h * 0.07f)
            drawLine(red, Offset(w, 0f), Offset(0f, h), strokeWidth = h * 0.07f)
            drawRect(Color.White, topLeft = Offset(w * 0.4f, 0f), size = Size(w * 0.2f, h))
            drawRect(Color.White, topLeft = Offset(0f, h * 0.35f), size = Size(w, h * 0.3f))
            drawRect(red, topLeft = Offset(w * 0.45f, 0f), size = Size(w * 0.1f, h))
            drawRect(red, topLeft = Offset(0f, h * 0.41f), size = Size(w, h * 0.18f))
        }
    }
}

@Composable
private fun Chevron() {
    Canvas(Modifier.size(14.dp)) {
        val c = Color(0xFFA1A1AA)
        val s = size.width / 24f
        drawLine(c, Offset(6f * s, 9f * s), Offset(12f * s, 15f * s), strokeWidth = 2f * s, cap = StrokeCap.Round)
        drawLine(c, Offset(12f * s, 15f * s), Offset(18f * s, 9f * s), strokeWidth = 2f * s, cap = StrokeCap.Round)
    }
}
