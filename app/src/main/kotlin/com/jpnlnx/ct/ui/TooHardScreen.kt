package com.jpnlnx.ct.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpnlnx.ct.R
import java.text.DateFormat
import java.util.Date

/**
 * « Mes exclusions » : exercices marqués « Trop dur » ou « Trop facile » (moins souvent tirés ou exclus) et exercices
 * écartés « Pas en ce moment », chacun avec Rétablir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TooHardScreen(vm: MainViewModel, onBack: () -> Unit) {
    val list by vm.tooHard.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.too_hard_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
            },
        )
        LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            item {
                Text(stringResource(R.string.too_hard_help), style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            }
            if (list.isEmpty()) {
                item { Text(stringResource(R.string.too_hard_empty), color = TextMuted, modifier = androidx.compose.ui.Modifier.fillMaxWidth()) }
            }
            items(list, key = { it.id }) { e ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.name)
                        val ex = e.toModel()
                        if (e.tooHard != 0) {
                            Text(
                                stringResource(if (ex.markedTooEasy) R.string.too_easy else R.string.too_hard) + " · " +
                                    stringResource(if (ex.markedExcluded) R.string.too_hard_excluded else R.string.too_hard_less),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ex.markedExcluded) DangerRed else TransitionOrange,
                            )
                        }
                        if (ex.pausedNow) {
                            Text(
                                stringResource(R.string.paused_until, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(e.pausedUntil))),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                            )
                        }
                    }
                    TextButton(onClick = { vm.resetTooHard(e.id) }) { Text(stringResource(R.string.too_hard_reset)) }
                }
                HorizontalDivider()
            }
        }
    }
}
