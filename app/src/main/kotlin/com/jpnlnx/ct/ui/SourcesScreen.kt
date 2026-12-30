package com.jpnlnx.ct.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.BookRef
import com.jpnlnx.ct.core.Evidence
import com.jpnlnx.ct.core.FormatKey
import com.jpnlnx.ct.core.SourceSheet
import com.jpnlnx.ct.core.SourceTopic
import com.jpnlnx.ct.core.Sources

/** Onglet Sources : les livres derrière chaque format de séance et le bloc force. Tout est dans l'APK. */
@Composable
fun SourcesScreen(vm: MainViewModel) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(stringResource(R.string.sources_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.sources_intro), style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        }
        items(Sources.sheets, key = { it.topic.name }) { sheet -> SourceCard(sheet, vm) }
    }
}

/** Bouton ⓘ à poser à côté d'un format : ouvre sa fiche dans une feuille. */
@Composable
fun FormatInfoButton(key: FormatKey, vm: MainViewModel) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(Icons.Filled.Info, contentDescription = stringResource(R.string.sources_info), tint = MaterialTheme.colorScheme.primary)
    }
    if (open) FormatInfoSheet(Sources.of(key), vm, onDismiss = { open = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatInfoSheet(sheet: SourceSheet, vm: MainViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
        ) {
            SourceContent(sheet, vm)
        }
    }
}

@Composable
private fun SourceCard(sheet: SourceSheet, vm: MainViewModel) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) { SourceContent(sheet, vm) }
    }
}

@Composable
private fun SourceContent(sheet: SourceSheet, vm: MainViewModel) {
    Text(stringResource(topicTitleRes(sheet.topic)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    // Avantages et inconvénients du format tel que l'appli le propose, avant les références.
    Spacer(Modifier.height(8.dp))
    SmallLabel(stringResource(R.string.sources_pros))
    Text(stringResource(topicProsRes(sheet.topic)), style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(8.dp))
    SmallLabel(stringResource(R.string.sources_cons))
    Text(stringResource(topicConsRes(sheet.topic)), style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(12.dp))
    SmallLabel(stringResource(R.string.sources_books))
    EvidenceBadge(sheet.evidence)
    Spacer(Modifier.height(8.dp))
    Text(stringResource(topicNoteRes(sheet.topic)), style = MaterialTheme.typography.bodyMedium)
    sheet.books.forEach { book ->
        Spacer(Modifier.height(10.dp))
        BookLine(book, vm)
    }
}

@Composable
private fun EvidenceBadge(e: Evidence) {
    val (color, label) = when (e) {
        Evidence.DIRECT -> EffortGreen to R.string.evidence_direct
        Evidence.RELATED -> TransitionOrange to R.string.evidence_related
        Evidence.NONE -> PauseSlate to R.string.evidence_none
    }
    Text(
        stringResource(label),
        color = Color.White,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.background(color, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun BookLine(book: BookRef, vm: MainViewModel) {
    val context = LocalContext.current
    val copied = stringResource(R.string.sources_copied)
    Row(verticalAlignment = Alignment.CenterVertically) {
        SelectionContainer(Modifier.weight(1f)) {
            Column {
                Text(book.title, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium)
                Text(
                    listOfNotNull(book.authors, book.publisher + ", " + book.year, book.note, book.isbn?.let { "ISBN $it" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }
        TextButton(onClick = {
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Prepare Yourself", book.citation()))
            vm.toast(copied)
        }) { Text(stringResource(R.string.sources_copy)) }
    }
}

fun topicTitleRes(t: SourceTopic) = when (t) {
    SourceTopic.CIRCUIT -> R.string.format_circuit
    SourceTopic.TABATA -> R.string.format_tabata
    SourceTopic.EMOM -> R.string.format_emom
    SourceTopic.AMRAP -> R.string.format_amrap
    SourceTopic.PYRAMID -> R.string.format_pyramid
    SourceTopic.HIIT -> R.string.format_hiit
    SourceTopic.MOVEMENT_PATTERN -> R.string.format_movement_pattern
    SourceTopic.MOBILITY -> R.string.format_mobility
    SourceTopic.FOR_TIME -> R.string.format_for_time
    SourceTopic.ENDURANCE -> R.string.format_endurance
    SourceTopic.FORCE_BLOCK -> R.string.sources_force_block
}

private fun topicNoteRes(t: SourceTopic) = when (t) {
    SourceTopic.CIRCUIT -> R.string.source_note_circuit
    SourceTopic.TABATA -> R.string.source_note_tabata
    SourceTopic.EMOM -> R.string.source_note_emom
    SourceTopic.AMRAP -> R.string.source_note_amrap
    SourceTopic.PYRAMID -> R.string.source_note_pyramid
    SourceTopic.HIIT -> R.string.source_note_hiit
    SourceTopic.MOVEMENT_PATTERN -> R.string.source_note_movement_pattern
    SourceTopic.MOBILITY -> R.string.source_note_mobility
    SourceTopic.FOR_TIME -> R.string.source_note_for_time
    SourceTopic.ENDURANCE -> R.string.source_note_endurance
    SourceTopic.FORCE_BLOCK -> R.string.source_note_force_block
}

@Composable
private fun SmallLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextMuted, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(2.dp))
}

private fun topicProsRes(t: SourceTopic) = when (t) {
    SourceTopic.CIRCUIT -> R.string.pros_circuit
    SourceTopic.TABATA -> R.string.pros_tabata
    SourceTopic.EMOM -> R.string.pros_emom
    SourceTopic.AMRAP -> R.string.pros_amrap
    SourceTopic.PYRAMID -> R.string.pros_pyramid
    SourceTopic.HIIT -> R.string.pros_hiit
    SourceTopic.MOVEMENT_PATTERN -> R.string.pros_movement_pattern
    SourceTopic.MOBILITY -> R.string.pros_mobility
    SourceTopic.FOR_TIME -> R.string.pros_for_time
    SourceTopic.ENDURANCE -> R.string.pros_endurance
    SourceTopic.FORCE_BLOCK -> R.string.pros_force_block
}

private fun topicConsRes(t: SourceTopic) = when (t) {
    SourceTopic.CIRCUIT -> R.string.cons_circuit
    SourceTopic.TABATA -> R.string.cons_tabata
    SourceTopic.EMOM -> R.string.cons_emom
    SourceTopic.AMRAP -> R.string.cons_amrap
    SourceTopic.PYRAMID -> R.string.cons_pyramid
    SourceTopic.HIIT -> R.string.cons_hiit
    SourceTopic.MOVEMENT_PATTERN -> R.string.cons_movement_pattern
    SourceTopic.MOBILITY -> R.string.cons_mobility
    SourceTopic.FOR_TIME -> R.string.cons_for_time
    SourceTopic.ENDURANCE -> R.string.cons_endurance
    SourceTopic.FORCE_BLOCK -> R.string.cons_force_block
}
