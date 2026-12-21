package com.jpnlnx.ct.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.jpnlnx.ct.DONATE_URL
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material3.Button
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.font.FontWeight
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.Program
import com.jpnlnx.ct.core.ProgramAdvance
import com.jpnlnx.ct.core.AppLanguage
import com.jpnlnx.ct.core.CooldownMode
import com.jpnlnx.ct.data.DuckingMode
import com.jpnlnx.ct.data.ThemeMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, onTooHard: () -> Unit) {
    val voice by vm.voice.collectAsStateWithLifecycle()
    val app by vm.app.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tooHard by vm.tooHard.collectAsStateWithLifecycle()
    val program by vm.program.collectAsStateWithLifecycle()
    val programWeek by vm.programWeek.collectAsStateWithLifecycle()
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var chooseLanguage by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRestore = uri
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }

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
            SectionTitle(stringResource(R.string.set_language))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(vm.language.nativeName, Modifier.weight(1f))
                TextButton(onClick = { chooseLanguage = true }) { Text(stringResource(R.string.change)) }
            }
            Text(stringResource(R.string.set_language_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionTitle(stringResource(R.string.set_theme))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ThemeMode.LIGHT to R.string.theme_light, ThemeMode.DARK to R.string.theme_dark, ThemeMode.AUTO to R.string.theme_auto)
                    .forEach { (mode, label) ->
                        FilterChip(selected = app.theme == mode, onClick = { vm.setTheme(mode) }, label = { Text(stringResource(label)) })
                    }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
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

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionTitle(stringResource(R.string.set_sounds))
            SwitchRow(stringResource(R.string.beeps), stringResource(R.string.beeps_help), app.beeps, vm::setBeeps)
            SwitchRow(stringResource(R.string.vibrations), stringResource(R.string.vibrations_help), app.vibrations, vm::setVibrations)
            Text(stringResource(R.string.music_during_voice), Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = app.ducking == DuckingMode.DUCK, onClick = { vm.setDucking(DuckingMode.DUCK) }, label = { Text(stringResource(R.string.music_duck)) })
                FilterChip(selected = app.ducking == DuckingMode.PAUSE, onClick = { vm.setDucking(DuckingMode.PAUSE) }, label = { Text(stringResource(R.string.music_pause)) })
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionTitle(stringResource(R.string.cooldown))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(CooldownMode.ON to R.string.cooldown_on, CooldownMode.OFFER to R.string.cooldown_offer, CooldownMode.OFF to R.string.cooldown_off)
                    .forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.cooldown == mode,
                            onClick = { vm.updateSettings(settings.copy(cooldown = mode)) },
                            label = { Text(stringResource(label)) },
                        )
                    }
            }
            Text(stringResource(R.string.cooldown_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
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

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionTitle(stringResource(R.string.too_hard_title))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.too_hard_count, tooHard.size), Modifier.weight(1f))
                TextButton(onClick = onTooHard) { Text(stringResource(R.string.see_list)) }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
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
            Text(
                stringResource(R.string.backup_signature_help),
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.padding(top = 4.dp, bottom = 24.dp),
            )
            if (DONATE_URL.isNotEmpty()) {
                val uriHandler = LocalUriHandler.current
                HorizontalDivider(Modifier.padding(bottom = 16.dp))
                SectionTitle(stringResource(R.string.donate_title))
                Text(stringResource(R.string.donate_help), style = MaterialTheme.typography.bodyMedium)
                Button(
                    // Ouvre la page dans le navigateur du téléphone ; sans navigateur, rien ne se passe.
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

@Composable
fun SwitchRow(label: String, help: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label)
            if (help != null) Text(help, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("?")
    }
}
