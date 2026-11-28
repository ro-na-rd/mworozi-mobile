package rw.mworozi.mobile.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import rw.mworozi.mobile.R
import rw.mworozi.mobile.i18n.t

/** Dark green for headings and the association name. */
internal val MworoziDarkGreen = Color(0xFF1B5E20)

/** The splash page stays up for this long (4.5 seconds), even when the local checks finish at once. */
private const val SPLASH_MIN_MILLIS = 4500L

/**
 * The first screen after the icon is tapped: white, the coat of arms and the association name. [destination] reads the saved state (no network); the app then moves on to the answer.
 */
@Composable
fun LaunchSplashScreen(destination: () -> String, onNext: (String) -> Unit) {
    LaunchedEffect(Unit) {
        val started = System.nanoTime()
        val next = destination()
        val elapsed = (System.nanoTime() - started) / 1_000_000L
        if (elapsed < SPLASH_MIN_MILLIS) delay(SPLASH_MIN_MILLIS - elapsed)
        onNext(next)
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.White)) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.splash_emblem),
                contentDescription = t("Coat of arms of the Republic of Rwanda"),
                // The emblem is shown at 120 dp, about half the width of the screen.
                modifier = Modifier.size(120.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "MWOROZI ASSOCIATION",
                color = MworoziDarkGreen,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                letterSpacing = 1.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
