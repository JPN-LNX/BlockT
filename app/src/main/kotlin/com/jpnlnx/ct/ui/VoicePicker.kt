package com.jpnlnx.ct.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.AppLanguage
import com.jpnlnx.ct.core.Phrases
import com.jpnlnx.ct.workout.WorkoutService
import java.util.Locale

private fun sample(language: AppLanguage): String {
    val p = Phrases.of(language)
    return listOf(p.next("Kettlebell Swing"), "3, 2, 1", p.go("Kettlebell Swing"), p.halfway, p.rest).joinToString(" ")
}

/** Liste des voix installées hors ligne pour la langue de l'appli, avec un bouton pour les écouter. */
@Composable
fun VoicePicker(voice: MainViewModel.VoiceSettings, language: AppLanguage, onSelect: (String?) -> Unit) {
    val locale = WorkoutService.localeOf(language)
    val context = LocalContext.current
    var voices by remember { mutableStateOf<List<Voice>>(emptyList()) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(language) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            val t = engine ?: return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) {
                voices = t.voices.orEmpty()
                    .filter { v ->
                        v.locale.language == locale.language && !v.isNetworkConnectionRequired &&
                            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()
                    }
                    .sortedWith(compareBy<Voice>({ it.locale.country }, { -it.quality }, { it.name }))
                tts = t
            }
        }
        onDispose {
            engine?.stop()
            engine?.shutdown()
        }
    }

    fun play(name: String?) {
        val t = tts ?: return
        t.stop()
        val v = voices.firstOrNull { it.name == name }
        if (v != null) t.voice = v else t.language = locale
        t.setSpeechRate(voice.rate)
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, voice.volume) }
        t.speak(sample(language), TextToSpeech.QUEUE_FLUSH, params, "ct-sample")
    }

    Column(Modifier.padding(vertical = 8.dp)) {
        Text(stringResource(R.string.voice), style = MaterialTheme.typography.bodyLarge)
        if (tts == null) {
            Text(stringResource(R.string.voice_loading), color = TextMuted, style = MaterialTheme.typography.bodySmall)
        } else if (voices.isEmpty()) {
            Text(stringResource(R.string.voice_none), color = TextMuted, style = MaterialTheme.typography.bodySmall)
        }
        // Une voix choisie qui n'existe plus (ou l'ancienne voix intégrée) retombe sur la voix par défaut.
        val selected = voice.name?.takeIf { name -> voices.any { it.name == name } }
        VoiceRow(stringResource(R.string.voice_default), null, selected = selected == null) { onSelect(null) }
        voices.forEachIndexed { i, v ->
            VoiceRow(voiceLabel(v, i), v.name, selected = selected == v.name) { onSelect(v.name) }
        }
        OutlinedButton(
            onClick = { play(selected) },
            enabled = tts != null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        ) { Text(stringResource(R.string.voice_listen)) }
    }
}

@Composable
private fun VoiceRow(label: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column {
            Text(label)
            if (detail != null) Text(detail, color = TextMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun voiceLabel(v: Voice, index: Int): String {
    val name = v.locale.getDisplayName(Locale.getDefault()).replaceFirstChar { it.uppercase() }
    val quality = when {
        v.quality >= Voice.QUALITY_VERY_HIGH -> " · " + stringResource(R.string.voice_very_high)
        v.quality >= Voice.QUALITY_HIGH -> " · " + stringResource(R.string.voice_high)
        else -> ""
    }
    return name + " · " + stringResource(R.string.voice_n, index + 1) + quality
}
