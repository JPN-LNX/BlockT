package com.jpnlnx.ct.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jpnlnx.ct.R
import kotlinx.coroutines.launch

private class TutoPage(val icon: ImageVector, val title: Int, val body: Int, val phases: Boolean = false, val after: Int? = null)

private val pages = listOf(
    TutoPage(Icons.Filled.Favorite, R.string.tuto_0_title, R.string.tuto_0_body),
    TutoPage(Icons.Filled.ThumbUp, R.string.tuto_1_title, R.string.tuto_1_body),
    TutoPage(Icons.Filled.Edit, R.string.tuto_2_title, R.string.tuto_2_body),
    TutoPage(Icons.Filled.PlayArrow, R.string.tuto_3_title, R.string.tuto_3_body),
    TutoPage(Icons.Filled.Notifications, R.string.tuto_4_title, R.string.tuto_4_body, phases = true, after = R.string.tuto_4_after),
    TutoPage(Icons.Filled.DateRange, R.string.tuto_5_title, R.string.tuto_5_body),
    TutoPage(Icons.Filled.Settings, R.string.tuto_6_title, R.string.tuto_6_body),
)

/**
 * Tuto de premier lancement, après le choix de la langue : un écran sur le but de l'appli puis 6 écrans à faire défiler, « Passer » en haut à droite
 * pour les plus pressés. Terminé ou passé, il ne revient plus ; « Revoir le tuto » dans les paramètres le relance.
 */
@Composable
fun TutorialScreen(onDone: () -> Unit) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == pages.lastIndex
    BackHandler(enabled = pager.currentPage > 0) {
        scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Prepare Yourself",
                    Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Accent,
                )
                if (!last) TextButton(onClick = onDone) { Text(stringResource(R.string.skip)) }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { i -> Page(pages[i]) }
            Dots(pager.currentPage)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pager.currentPage > 0) {
                    TextButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) {
                        Text(stringResource(R.string.tuto_prev))
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = {
                    if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                }) {
                    Text(stringResource(if (last) R.string.tuto_go else R.string.tuto_next))
                }
            }
        }
    }
}

@Composable
private fun Page(page: TutoPage) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(page.icon, contentDescription = null, tint = Accent, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(page.title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(page.body), style = MaterialTheme.typography.bodyLarge)
        if (page.phases) {
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PhaseBand(stringResource(R.string.phase_effort), EffortGreen)
                PhaseBand(stringResource(R.string.phase_transition), TransitionOrange)
                PhaseBand(stringResource(R.string.phase_pause), PauseSlate)
            }
        }
        page.after?.let {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(it), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Bandeau de phase en miniature, aux couleurs de l'écran de séance. */
@Composable
private fun PhaseBand(label: String, color: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(color)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Dots(current: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        pages.indices.forEach { i ->
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .size(height = 8.dp, width = if (i == current) 20.dp else 8.dp)
                    .clip(CircleShape)
                    .background(if (i == current) Accent else MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}
