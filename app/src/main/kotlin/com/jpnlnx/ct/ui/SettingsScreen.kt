package com.jpnlnx.ct.ui

import androidx.core.content.pm.PackageInfoCompat
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.toggleable
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.font.FontWeight
import com.jpnlnx.ct.DONATE_URL
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.Program
import com.jpnlnx.ct.core.ProgramAdvance
import com.jpnlnx.ct.core.AppLanguage
import com.jpnlnx.ct.data.DuckingMode
import com.jpnlnx.ct.data.ThemeMode
import kotlin.math.roundToInt
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, onTooHard: () -> Unit) {
    val voice by vm.voice.collectAsStateWithLifecycle()
    val app by vm.app.collectAsStateWithLifecycle()
    val tooHard by vm.tooHard.collectAsStateWithLifecycle()
    val program by vm.program.collectAsStateWithLifecycle()
    val programWeek by vm.programWeek.collectAsStateWithLifecycle()
    val weeklyBackup by vm.weeklyBackup.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refreshWeeklyBackup() }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var chooseLanguage by remember { mutableStateOf(false) }
    var chooseInfoLanguage by remember { mutableStateOf(false) }
    var showPrinciples by remember { mutableStateOf(false) }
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
            title = { Text(stringResource(R.string.settings)) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
            },
        )
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            GroupTitle(stringResource(R.string.set_group_general))
            SectionTitle(stringResource(R.string.set_language))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(vm.language.nativeName, Modifier.weight(1f))
                TextButton(onClick = { chooseLanguage = true }) { Text(stringResource(R.string.change)) }
            }
            Text(stringResource(R.string.set_language_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)

            Spacer(Modifier.height(16.dp))
            SectionTitle(stringResource(R.string.set_info_language))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    vm.infoLanguageChoice?.nativeName ?: stringResource(R.string.info_language_app, vm.language.nativeName),
                    Modifier.weight(1f),
                )
                TextButton(onClick = { chooseInfoLanguage = true }) { Text(stringResource(R.string.change)) }
            }
            Text(stringResource(R.string.set_info_language_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)

            Spacer(Modifier.height(16.dp))
            SectionTitle(stringResource(R.string.set_theme))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ThemeMode.LIGHT to R.string.theme_light, ThemeMode.DARK to R.string.theme_dark, ThemeMode.AUTO to R.string.theme_auto)
                    .forEach { (mode, label) ->
                        FilterChip(selected = app.theme == mode, onClick = { vm.setTheme(mode) }, label = { Text(stringResource(label)) })
                    }
            }

            Spacer(Modifier.height(16.dp))
            SectionTitle(stringResource(R.string.tuto_section))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tuto_replay_help), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                TextButton(onClick = vm::replayTutorial) { Text(stringResource(R.string.tuto_replay)) }
            }

            GroupTitle(stringResource(R.string.set_group_guided))
            SectionTitle(stringResource(R.string.set_voice))
            SwitchRow(stringResource(R.string.voice_enabled), null, voice.enabled) { vm.setVoice(voice.copy(enabled = it)) }
            ValueSlider(stringResource(R.string.volume), "${(voice.volume * 100).roundToInt()} %", (voice.volume * 100).roundToInt(), 10, 100, 10) {
                vm.setVoice(voice.copy(volume = it / 100f))
            }
            ValueSlider(stringResource(R.string.speed), "× %.1f".format(voice.rate), (voice.rate * 10).roundToInt(), 5, 20, 1) {
                vm.setVoice(voice.copy(rate = it / 10f))
            }
            VoicePicker(voice, vm.language, onSelect = { vm.setVoice(voice.copy(name = it)) })
            Text(stringResource(R.string.voice_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)

            Spacer(Modifier.height(16.dp))
            SectionTitle(stringResource(R.string.set_sounds))
            SwitchRow(stringResource(R.string.beeps), stringResource(R.string.beeps_help), app.beeps, vm::setBeeps)
            SwitchRow(stringResource(R.string.vibrations), stringResource(R.string.vibrations_help), app.vibrations, vm::setVibrations)
            SwitchRow(stringResource(R.string.force_tempo), stringResource(R.string.force_tempo_help), app.forceTempo, vm::setForceTempo)
            SwitchRow(stringResource(R.string.big_display), stringResource(R.string.big_display_help), app.bigDisplay, vm::setBigDisplay)
            Text(stringResource(R.string.music_during_voice), Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = app.ducking == DuckingMode.DUCK, onClick = { vm.setDucking(DuckingMode.DUCK) }, label = { Text(stringResource(R.string.music_duck)) })
                FilterChip(selected = app.ducking == DuckingMode.PAUSE, onClick = { vm.setDucking(DuckingMode.PAUSE) }, label = { Text(stringResource(R.string.music_pause)) })
            }

            GroupTitle(stringResource(R.string.set_group_training))
            SectionTitle(stringResource(R.string.program_title))
            SwitchRow(stringResource(R.string.program_enabled), stringResource(R.string.program_enabled_help), program.enabled, vm::setProgramEnabled)
            if (program.enabled) {
                SwitchRow(stringResource(R.string.program_progression), stringResource(R.string.program_progression_help), program.progression, vm::setProgramProgression)
                Text(stringResource(R.string.program_weeks), Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (Program.MIN_WEEKS..Program.MAX_WEEKS).forEach { n ->
                        FilterChip(
                            selected = program.cycleWeeks == n,
                            onClick = { vm.setProgramWeeks(n) },
                            label = { Text(stringResource(R.string.program_weeks_n, n)) },
                        )
                    }
                }
                Text(stringResource(R.string.program_advance), Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ProgramAdvance.CALENDAR_REPEAT to R.string.program_advance_repeat,
                        ProgramAdvance.CALENDAR to R.string.program_advance_calendar,
                        ProgramAdvance.MANUAL to R.string.program_advance_manual,
                    ).forEach { (a, label) ->
                        FilterChip(selected = program.advance == a, onClick = { vm.setProgramAdvance(a) }, label = { Text(stringResource(label)) })
                    }
                }
                Text(stringResource(R.string.program_advance_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                programWeek?.let { w ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (w.deload) stringResource(R.string.program_week_deload, w.week, w.weeks)
                            else stringResource(R.string.program_week, w.week, w.weeks),
                            Modifier.weight(1f),
                            fontWeight = FontWeight.Medium,
                        )
                        if (program.advance == ProgramAdvance.MANUAL) {
                            TextButton(onClick = vm::nextProgramWeek) { Text(stringResource(R.string.program_next_week)) }
                        }
                        TextButton(onClick = vm::restartProgram) { Text(stringResource(R.string.program_restart)) }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            SectionTitle(stringResource(R.string.too_hard_title))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.too_hard_count, tooHard.size), Modifier.weight(1f))
                TextButton(onClick = onTooHard) { Text(stringResource(R.string.see_list)) }
            }

            GroupTitle(stringResource(R.string.set_group_data))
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

            GroupTitle(stringResource(R.string.set_group_about))
            SectionTitle(stringResource(R.string.principles_title))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.principles_help), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                TextButton(onClick = { showPrinciples = true }) { Text(stringResource(R.string.principles_read)) }
            }
            if (DONATE_URL.isNotEmpty()) {
                val uriHandler = LocalUriHandler.current
                SectionTitle(stringResource(R.string.donate_title))
                Text(stringResource(R.string.donate_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                OutlinedButton(
                    // Ouvre la page dans le navigateur du téléphone (pas de permission Internet) ; sans navigateur, rien ne se passe.
                    onClick = { runCatching { uriHandler.openUri(DONATE_URL) } },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
                ) { Text(stringResource(R.string.donate_button)) }
            }
            HorizontalDivider()
            Text(
                stringResource(R.string.app_version, appVersion()),
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                textAlign = TextAlign.Center,
            )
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

    if (showPrinciples) {
        AlertDialog(
            onDismissRequest = { showPrinciples = false },
            title = { Text(stringResource(R.string.principles_title)) },
            text = { PrinciplesList() },
            confirmButton = { TextButton(onClick = { showPrinciples = false }) { Text(stringResource(R.string.close)) } },
        )
    }

    if (chooseInfoLanguage) {
        // « app » relu pour que le choix se voie tout de suite dans la ligne des paramètres.
        val current = app.infoLanguage?.let(AppLanguage::fromTag)
        AlertDialog(
            onDismissRequest = { chooseInfoLanguage = false },
            title = { Text(stringResource(R.string.set_info_language)) },
            text = {
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = current == null, role = Role.RadioButton) { chooseInfoLanguage = false; vm.setInfoLanguage(null) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = current == null, onClick = null)
                        Text(stringResource(R.string.info_language_app, vm.language.nativeName), style = MaterialTheme.typography.titleMedium)
                    }
                    AppLanguage.entries.forEach { lang ->
                        LanguageRow(lang, selected = lang == current) {
                            chooseInfoLanguage = false
                            vm.setInfoLanguage(lang)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chooseInfoLanguage = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (chooseLanguage) {
        AlertDialog(
            onDismissRequest = { chooseLanguage = false },
            title = { Text(stringResource(R.string.set_language)) },
            text = {
                Column {
                    AppLanguage.entries.forEach { lang ->
                        LanguageRow(lang, selected = lang == vm.language) {
                            chooseLanguage = false
                            vm.setLanguage(lang)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chooseLanguage = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private val PRINCIPLES = listOf(
    R.string.principle_1_title to R.string.principle_1_body,
    R.string.principle_2_title to R.string.principle_2_body,
    R.string.principle_3_title to R.string.principle_3_body,
    R.string.principle_4_title to R.string.principle_4_body,
    R.string.principle_5_title to R.string.principle_5_body,
    R.string.principle_6_title to R.string.principle_6_body,
    R.string.principle_7_title to R.string.principle_7_body,
    R.string.principle_8_title to R.string.principle_8_body,
    R.string.principle_9_title to R.string.principle_9_body,
    R.string.principle_10_title to R.string.principle_10_body,
)

/** Les 10 principes de l'appli (cahier des charges, section Principes). */
@Composable
private fun PrinciplesList() {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.principles_intro), style = MaterialTheme.typography.bodyMedium)
        PRINCIPLES.forEachIndexed { i, (title, body) ->
            Text(
                "${i + 1}. ${stringResource(title)}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun SwitchRow(label: String, help: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            // Ligne entière basculable : le lecteur d'écran annonce le libellé avec l'interrupteur.
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label)
            if (help != null) Text(help, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${PackageInfoCompat.getLongVersionCode(info)})"
        }.getOrDefault("?")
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
