package com.jpnlnx.ct.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jpnlnx.ct.core.AppLanguage

/** Premier lancement : choix de la langue de l'interface et de la voix (modifiable ensuite dans les paramètres). */
@Composable
fun LanguageScreen(vm: MainViewModel) {
    val current = vm.language
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("PushOn", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = Accent)
            // Nom complet : « PushOn – Functional Training » (sous-titre en anglais, comme les noms d'exercices).
            Text("Functional Training", style = MaterialTheme.typography.titleMedium, color = TextMuted)
            Spacer(Modifier.height(8.dp))
            // Titre dans les 6 langues : l'interface n'a pas encore de langue choisie.
            Text("Language · Langue · Idioma · 语言 · भाषा · اللغة", style = MaterialTheme.typography.titleMedium, color = TextMuted)
            Spacer(Modifier.height(24.dp))
            AppLanguage.entries.forEach { lang ->
                LanguageRow(lang, selected = lang == current) { vm.setLanguage(lang) }
            }
        }
    }
}

@Composable
fun LanguageRow(lang: AppLanguage, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(lang.nativeName, style = MaterialTheme.typography.titleMedium)
    }
}
