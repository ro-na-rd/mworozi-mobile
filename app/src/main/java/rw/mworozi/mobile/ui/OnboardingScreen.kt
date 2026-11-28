package rw.mworozi.mobile.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import rw.mworozi.mobile.R
import rw.mworozi.mobile.i18n.t

private data class OnboardingPage(@DrawableRes val image: Int, val title: String, val body: String)

private val ONBOARDING_PAGES = listOf(
    OnboardingPage(
        R.drawable.hero_farms,
        "Welcome to Mworozi",
        "The Mworozi Farmer Association keeps one record for every farm in Rwanda: poultry, piggery and apiculture.",
    ),
    OnboardingPage(
        R.drawable.hero_farmers,
        "Keep your farm records",
        "Register your farm, its animals and hives. What you record without a connection is sent when the phone is back online.",
    ),
    OnboardingPage(
        R.drawable.hero_traceability,
        "Traced from farm to market",
        "Movements and records follow your produce from the farm to the market, so buyers and the association can trust them.",
    ),
)

/** A short walkthrough shown once, after the splash. Finishing (or skipping) calls [onDone]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGES.size })
    val scope = rememberCoroutineScope()
    val isLast = pagerState.currentPage == ONBOARDING_PAGES.lastIndex

    // Kept clear of the status and navigation bars: under the status bar, Skip could not be tapped.
    Column(modifier = Modifier.fillMaxSize().background(Color.White).systemBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (!isLast) {
                TextButton(onClick = onDone) { Text(t("Skip")) }
            } else {
                Spacer(Modifier.height(48.dp))
            }
        }

        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { index ->
            val page = ONBOARDING_PAGES[index]
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painter = painterResource(page.image),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)),
                )
                Spacer(Modifier.height(28.dp))
                Text(
                    text = t(page.title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MworoziDarkGreen,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = t(page.body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            ONBOARDING_PAGES.indices.forEach { index ->
                val active = index == pagerState.currentPage
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(if (active) 10.dp else 8.dp)
                        .clip(CircleShape)
                        .background(if (active) MworoziDarkGreen else MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }

        PrimaryButton(
            onClick = {
                if (isLast) {
                    onDone()
                } else {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                }
            },
        ) {
            Text(t(if (isLast) "Get started" else "Next"), fontWeight = FontWeight.SemiBold)
        }
    }
}
