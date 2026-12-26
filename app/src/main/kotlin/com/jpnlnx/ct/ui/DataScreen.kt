package com.jpnlnx.ct.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpnlnx.ct.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Paramètres > Données : sauvegarde et restauration, copies hebdomadaires et leur dossier, export CSV. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataScreen(vm: MainViewModel, onBack: () -> Unit) {
    val weeklyBackup by vm.weeklyBackup.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refreshWeeklyBackup() }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRestore = uri
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val csvExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri)
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.setBackupFolder(uri)
    }
    val autoBackups by vm.autoBackups.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.set_group_data)) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
            },
        )
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            SectionTitle(stringResource(R.string.backup))
            Text(stringResource(R.string.backup_help), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                onClick = { exporter.launch(vm.backupFileName()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) { Text(stringResource(R.string.backup_export)) }
            OutlinedButton(
                onClick = { picker.launch(arrayOf("application/json", "*/*")) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.backup_import)) }
            OutlinedButton(
                onClick = { csvExporter.launch(vm.csvFileName()) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.csv_export)) }
            Text(stringResource(R.string.csv_export_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
            SwitchRow(stringResource(R.string.weekly_backup), stringResource(R.string.weekly_backup_help), weeklyBackup.enabled, vm::setWeeklyBackup)
            if (weeklyBackup.enabled) {
                val last = weeklyBackup.last
                val locale = LocalConfiguration.current.locales[0]
                Text(
                    if (last == null) stringResource(R.string.weekly_backup_none)
                    else stringResource(
                        R.string.weekly_backup_last,
                        Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate()
                            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
                // Emplacement de la copie hebdomadaire : Téléchargements/BlockT ou un dossier choisi.
                Text(
                    stringResource(R.string.backup_folder, weeklyBackup.folder ?: stringResource(R.string.backup_folder_downloads)),
                    Modifier.padding(top = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { folderPicker.launch(null) }) { Text(stringResource(R.string.backup_folder_choose)) }
                    if (weeklyBackup.folder != null) {
                        TextButton(onClick = { vm.setBackupFolder(null) }) { Text(stringResource(R.string.backup_folder_reset)) }
                    }
                }
                Text(stringResource(R.string.backup_folder_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            // Restauration en un appui depuis une copie hebdomadaire.
            if (autoBackups.isNotEmpty()) {
                Text(stringResource(R.string.auto_backups_title), Modifier.padding(top = 12.dp), fontWeight = FontWeight.Medium)
                autoBackups.take(6).forEach { f ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(autoBackupLabel(f.name), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { pendingRestore = f.uri }) { Text(stringResource(R.string.restore)) }
                    }
                }
            }
            Text(
                stringResource(R.string.backup_signature_help),
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.restore_title)) },
            text = { Text(stringResource(R.string.restore_text)) },
            confirmButton = {
                TextButton(onClick = { vm.importBackup(uri); pendingRestore = null }) { Text(stringResource(R.string.restore)) }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** « BlockT-auto-hebdo-20261220-073000.json » → « 20/12/2026 07:30 » (format court de la langue). */
@Composable
private fun autoBackupLabel(name: String): String {
    val locale = LocalConfiguration.current.locales[0]
    val stamp = name.removePrefix(com.jpnlnx.ct.data.WeeklyBackup.PREFIX).removeSuffix(".json")
    return runCatching {
        java.time.LocalDateTime.parse(stamp, DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
            .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale))
    }.getOrDefault(name)
}
