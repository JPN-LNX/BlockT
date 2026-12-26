package com.jpnlnx.ct.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpnlnx.ct.core.Block
import com.jpnlnx.ct.core.Category
import com.jpnlnx.ct.core.Pattern
import com.jpnlnx.ct.core.StrapHeight
import com.jpnlnx.ct.core.PatternRules
import com.jpnlnx.ct.core.Patterns
import com.jpnlnx.ct.core.ImportResult
import com.jpnlnx.ct.core.Zone
import com.jpnlnx.ct.data.ExerciseEntity
import androidx.compose.ui.res.stringResource
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.ExerciseSearch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisesScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val noVideo = stringResource(R.string.msg_no_video_app)
    val focusManager = LocalFocusManager.current
    val all by vm.exerciseEntities.collectAsStateWithLifecycle()
    val importPreview by vm.importPreview.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var zoneFilter by rememberSaveable { mutableStateOf(0) }
    var levelFilter by rememberSaveable { mutableStateOf(0) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    /** Filtre par bloc : "" tous, "force", "circuit". */
    var blockFilter by rememberSaveable { mutableStateOf("") }
    /** Filtre par schéma de mouvement : "" tous, sinon le code (« squat », « none »…). */
    var patternFilter by rememberSaveable { mutableStateOf("") }
    /** Recherche par nom : quand elle n'est pas vide, elle porte sur tous les onglets. */
    var query by rememberSaveable { mutableStateOf("") }
    /** Panneau des filtres déplié ou non (replié par défaut, pour laisser la place à la liste). */
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    val searching = query.isNotBlank()
    var editing by remember { mutableStateOf<ExerciseEntity?>(null) }
    /** Exercice dont la description s'affiche (icône ⓘ de la liste), sans ouvrir la fiche. */
    var infoFor by remember { mutableStateOf<ExerciseEntity?>(null) }
    val category = Category.entries[tab]

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.previewImport(uri, displayName(context, uri))
    }

    val list = if (searching) ExerciseSearch.search(all, query) { it.name } else all.filter {
        it.category == category.code &&
            (zoneFilter == 0 || it.zone == zoneFilter) &&
            (levelFilter == 0 || it.level == levelFilter) &&
            (!favoritesOnly || it.favorite) &&
            (blockFilter == "" || it.block == blockFilter) &&
            (patternFilter == "" || it.pattern == patternFilter || (patternFilter != Pattern.NONE.code && it.pattern2 == patternFilter))
    }.sortedWith(compareBy({ it.zone }, { it.level }, { it.name.lowercase() }))

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_exercises)) },
                actions = {
                    TextButton(onClick = { picker.launch(arrayOf("text/plain", "text/html", "*/*")) }) { Text(stringResource(R.string.import_action)) }
                },
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_exercises)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.search_clear))
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (!searching) {
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                    Category.entries.forEachIndexed { i, c ->
                        Tab(
                            selected = tab == i,
                            onClick = { tab = i },
                            text = { Text(c.text() + " (${all.count { it.category == c.code }})") },
                        )
                    }
                }
                val activeFilters = listOf(
                    zoneFilter != 0, levelFilter != 0, favoritesOnly,
                    !category.isRoutine && blockFilter != "", !category.isRoutine && patternFilter != "",
                ).count { it }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    FilterChip(
                        selected = activeFilters > 0,
                        onClick = { filtersOpen = !filtersOpen },
                        label = { Text(stringResource(R.string.filters) + if (activeFilters > 0) " ($activeFilters)" else "") },
                        trailingIcon = { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.rotate(if (filtersOpen) 180f else 0f)) },
                    )
                    if (activeFilters > 0) {
                        TextButton(onClick = {
                            zoneFilter = 0; levelFilter = 0; favoritesOnly = false; blockFilter = ""; patternFilter = ""
                        }) { Text(stringResource(R.string.filters_clear)) }
                    }
                    Spacer(Modifier.weight(1f))
                    Text("${list.size}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                if (filtersOpen) Filters(
                    zoneFilter, levelFilter, favoritesOnly, if (category.isRoutine) null else blockFilter,
                    if (category.isRoutine) null else patternFilter,
                    onZone = { zoneFilter = it }, onLevel = { levelFilter = it }, onFavorites = { favoritesOnly = it },
                    onBlock = { blockFilter = it }, onPattern = { patternFilter = it },
                )
                if (category == Category.BAR) {
                    Text(
                        stringResource(R.string.bar_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (category == Category.COOLDOWN) {
                    Text(
                        stringResource(R.string.cooldown_tab_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            } else if (list.isEmpty()) {
                Text(
                    stringResource(R.string.search_no_result),
                    color = TextMuted,
                    modifier = Modifier.padding(16.dp),
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                items(list, key = { it.id }) { e ->
                    val eCategory = Category.entries.firstOrNull { it.code == e.category } ?: category
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { editing = e }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name, fontWeight = FontWeight.Medium)
                            // Une seule ligne grise : catégorie (en recherche), zone, niveau, schéma, Force.
                            val details = buildList {
                                if (searching) add(eCategory.text())
                                add(Zone.fromNumber(e.zone)?.text() ?: "?")
                                add(levelLabel(e.level))
                                Pattern.fromCode(e.pattern)?.takeIf { it != Pattern.NONE }?.let { p ->
                                    val p2 = Pattern.fromCode(e.pattern2)?.takeIf { it != Pattern.NONE }
                                    add(patternName(p) + (p2?.let { " + " + patternName(it) } ?: ""))
                                }
                                if (!eCategory.isRoutine && Block.fromCode(e.block) == Block.FORCE) add(stringResource(R.string.block_force_short))
                            }.joinToString(" · ")
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                                Text(
                                    details,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (e.unilateral) {
                                    Text(
                                        "  ⇄",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Accent,
                                        modifier = Modifier.semantics { contentDescription = "unilateral" },
                                    )
                                }
                                // « Exclu » ou « Sort moins souvent » : ouvrir l'exercice pour le rétablir.
                                val model = e.toModel()
                                if (model.markedExcluded) {
                                    Text("  " + stringResource(R.string.too_hard_excluded), style = MaterialTheme.typography.bodySmall, color = DangerRed)
                                } else if (model.lessOften) {
                                    Text("  " + stringResource(R.string.too_hard_less), style = MaterialTheme.typography.bodySmall, color = TransitionOrange)
                                }
                                if (model.pausedNow) {
                                    Text("  " + stringResource(R.string.paused_short), style = MaterialTheme.typography.bodySmall, color = TransitionOrange)
                                }
                            }
                        }
                        // Description de l'exercice dans la langue des infos, à gauche de l'étoile.
                        IconButton(onClick = { infoFor = e }) {
                            Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.info_button), tint = Accent)
                        }
                        if (!eCategory.isRoutine) {
                            val favDesc = stringResource(if (e.favorite) R.string.favorite else R.string.add_favorite)
                            IconButton(onClick = { vm.toggleExerciseFavorite(e.id) }, modifier = Modifier.semantics { contentDescription = favDesc }) {
                                Text(if (e.favorite) "★" else "☆", color = Accent, fontSize = 24.sp, modifier = Modifier.clearAndSetSemantics {})
                            }
                        }
                        // Recherche web de l'exercice, à droite de l'étoile.
                        IconButton(onClick = { openVideoSearch(context, e.name) { vm.toast(noVideo) } }) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.watch_video), tint = Accent)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
        FloatingActionButton(
            onClick = { editing = ExerciseEntity(name = "", category = category.code, zone = if (zoneFilter == 0) 1 else zoneFilter, level = 2) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = androidx.compose.ui.graphics.Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add)) }
    }

    val copySuffix = stringResource(R.string.copy_suffix)
    editing?.let { e ->
        // Une copie ouverte depuis « Dupliquer » repart d'un formulaire neuf.
        key(e) {
            val builtin = vm.exerciseInfo.builtin(e.name, vm.infoLanguage)
            ExerciseDialog(
                initial = e,
                builtinInfo = builtin,
                onDismiss = { editing = null },
                onSave = { vm.saveExercise(it); editing = null },
                onDelete = if (e.id != 0L) ({ vm.deleteExercise(e); editing = null }) else null,
                onRestore = { vm.resetTooHard(e.id) },
                onResume = { vm.resumeExercise(e.id) },
                // Dupliquer : nouvel exercice à modifier, avec les mêmes réglages et la même description ;
                // ni favori, ni marque, ni rotation.
                onDuplicate = if (e.id != 0L) ({
                    editing = e.copy(
                        id = 0, name = "${e.name} $copySuffix", favorite = false, tooHard = 0, lastDone = null, pausedUntil = 0,
                        info = e.info.ifBlank { builtin.orEmpty() },
                    )
                }) else null,
            )
        }
    }
    infoFor?.let { e ->
        val model = e.toModel()
        ExerciseInfoSheet(model.name, vm.infoText(model), onDismiss = { infoFor = null })
    }
    importPreview?.let { r -> ImportDialog(r, vm.gaps(r), onConfirm = vm::confirmImport, onCancel = vm::cancelImport) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(
    zone: Int,
    level: Int,
    favoritesOnly: Boolean,
    /** Null : pas de filtre par bloc (échauffements). */
    block: String?,
    /** Null : pas de filtre par schéma (échauffements, étirements). */
    pattern: String?,
    onZone: (Int) -> Unit,
    onLevel: (Int) -> Unit,
    onFavorites: (Boolean) -> Unit,
    onBlock: (String) -> Unit,
    onPattern: (String) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = zone == 0, onClick = { onZone(0) }, label = { Text(stringResource(R.string.all_zones)) })
            Zone.entries.forEach { z ->
                FilterChip(selected = zone == z.number, onClick = { onZone(z.number) }, label = { Text(z.text()) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = level == 0, onClick = { onLevel(0) }, label = { Text(stringResource(R.string.all_levels)) })
            (1..4).forEach { l ->
                FilterChip(selected = level == l, onClick = { onLevel(l) }, label = { Text(stringResource(R.string.level_n, l)) })
            }
            FilterChip(selected = favoritesOnly, onClick = { onFavorites(!favoritesOnly) }, label = { Text("★ " + stringResource(R.string.choice_favorites)) })
        }
        if (block != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = block == "", onClick = { onBlock("") }, label = { Text(stringResource(R.string.all_blocks)) })
                Block.entries.forEach { b ->
                    FilterChip(selected = block == b.code, onClick = { onBlock(b.code) }, label = { Text(stringResource(blockRes(b))) })
                }
            }
        }
        if (pattern != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = pattern == "", onClick = { onPattern("") }, label = { Text(stringResource(R.string.all_patterns)) })
                Pattern.entries.forEach { p ->
                    FilterChip(
                        selected = pattern == p.code,
                        onClick = { onPattern(if (pattern == p.code) "" else p.code) },
                        label = { Text(if (p == Pattern.NONE) stringResource(R.string.pattern_none) else p.badge) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseDialog(
    initial: ExerciseEntity,
    /** Description intégrée à l'APK pour cet exercice, dans la langue des infos (null s'il n'y en a pas). */
    builtinInfo: String?,
    onDismiss: () -> Unit,
    onSave: (ExerciseEntity) -> Unit,
    onDelete: (() -> Unit)?,
    /** Annule « Trop dur » ou « Trop facile » tout de suite (exercice de nouveau tiré normalement). */
    onRestore: () -> Unit,
    /** Annule « Pas en ce moment » tout de suite. */
    onResume: () -> Unit,
    /** Ouvre une copie modifiable de l'exercice (null pour un nouvel exercice). */
    onDuplicate: (() -> Unit)?,
) {
    var pausedUntil by remember { mutableStateOf(initial.pausedUntil) }
    var name by remember { mutableStateOf(initial.name) }
    var tooHard by remember { mutableStateOf(initial.tooHard) }
    var category by remember { mutableStateOf(initial.category) }
    var zone by remember { mutableStateOf(initial.zone) }
    var level by remember { mutableStateOf(initial.level) }
    var unilateral by remember { mutableStateOf(initial.unilateral) }
    var halfway by remember { mutableStateOf(initial.halfway) }
    var mob by remember { mutableStateOf(initial.mob) }
    /** Hauteur des sangles choisie à la main ; null : proposée d'après le nom (enregistrée vide). */
    var height by remember { mutableStateOf(StrapHeight.fromCode(initial.height)) }
    var block by remember { mutableStateOf(Block.fromCode(initial.block)) }
    var pattern by remember { mutableStateOf(Pattern.fromCode(initial.pattern) ?: Pattern.NONE) }
    var pattern2 by remember { mutableStateOf(Pattern.fromCode(initial.pattern2) ?: Pattern.NONE) }
    /** Nouvel exercice dont les schémas n'ont pas été choisis : attribués d'après le nom à l'enregistrement. */
    var patternTouched by remember { mutableStateOf(initial.id != 0L) }
    val cues = remember {
        mutableStateListOf<String>().apply {
            val lines = initial.cues.lines().filter { it.isNotBlank() }
            repeat(3) { add(lines.getOrElse(it) { "" }) }
        }
    }
    // Info du bouton Info : celle écrite par l'utilisateur, sinon la description intégrée, modifiable.
    var info by remember { mutableStateOf(initial.info.ifBlank { builtinInfo.orEmpty() }) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.id == 0L) R.string.new_exercise else R.string.edit_exercise)) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name_english)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.name_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
                SectionTitle(stringResource(R.string.category))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Category.entries.forEach { c ->
                        FilterChip(selected = category == c.code, onClick = { category = c.code }, label = { Text(c.text()) })
                    }
                }
                SectionTitle(stringResource(R.string.zone))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Zone.entries.forEach { z ->
                        FilterChip(selected = zone == z.number, onClick = { zone = z.number }, label = { Text(z.text()) })
                    }
                }
                if (Category.fromCode(category)?.isRoutine != true) {
                    SectionTitle(stringResource(R.string.block))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Block.entries.forEach { b ->
                            FilterChip(selected = block == b, onClick = { block = b }, label = { Text(stringResource(blockRes(b))) })
                        }
                    }
                    if (block == Block.FORCE && level < 3) {
                        Text(
                            stringResource(R.string.force_level_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
                if (category == Category.STRAPS.code) {
                    SectionTitle(stringResource(R.string.strap_height))
                    val shown = height ?: StrapHeight.guess(name, Category.STRAPS)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(StrapHeight.LOW to R.string.strap_low, StrapHeight.MID to R.string.strap_mid, StrapHeight.HIGH to R.string.strap_high)
                            .forEach { (h, label) ->
                                FilterChip(selected = shown == h, onClick = { height = h }, label = { Text(stringResource(label)) })
                            }
                    }
                    Text(stringResource(R.string.strap_height_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                SectionTitle(stringResource(R.string.pattern))
                PatternChips(pattern) { pattern = it; patternTouched = true }
                SectionTitle(stringResource(R.string.pattern2))
                PatternChips(pattern2) { pattern2 = it; patternTouched = true }
                if (!patternTouched) {
                    Text(stringResource(R.string.pattern_auto_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                SectionTitle(stringResource(R.string.level_help))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..4).forEach { l ->
                        FilterChip(selected = level == l, onClick = { level = l }, label = { Text("$l") })
                    }
                }
                SectionTitle(stringResource(R.string.cues_title))
                cues.indices.forEach { i ->
                    OutlinedTextField(
                        value = cues[i],
                        onValueChange = { cues[i] = it },
                        placeholder = { Text(stringResource(R.string.cue_n, i + 1)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                    )
                }
                SectionTitle(stringResource(R.string.info_title))
                OutlinedTextField(
                    value = info,
                    onValueChange = { info = it },
                    placeholder = { Text(stringResource(R.string.info_placeholder)) },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(if (builtinInfo != null) R.string.info_help_builtin else R.string.info_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp).toggleable(value = unilateral, role = Role.Switch) { unilateral = it; halfway = !it }) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.unilateral))
                        Text(stringResource(R.string.unilateral_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    Switch(checked = unilateral, onCheckedChange = null)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp).toggleable(value = halfway, role = Role.Switch) { halfway = it }) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.halfway))
                        Text(stringResource(R.string.halfway_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    Switch(checked = halfway, onCheckedChange = null)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp).toggleable(value = mob, role = Role.Switch) { mob = it }) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.mob_tag))
                        Text(stringResource(R.string.mob_tag_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    Switch(checked = mob, onCheckedChange = null)
                }
                // Marqué « Trop dur » ou « Trop facile » pendant une séance : état et bouton Rétablir.
                if (tooHard != 0) {
                    val marked = initial.copy(tooHard = tooHard).toModel()
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text(
                            stringResource(if (marked.markedTooEasy) R.string.too_easy else R.string.too_hard) + " · " +
                                stringResource(if (marked.markedExcluded) R.string.too_hard_excluded else R.string.too_hard_less),
                            color = if (marked.markedExcluded) DangerRed else TransitionOrange,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { tooHard = 0; onRestore() }) { Text(stringResource(R.string.too_hard_reset)) }
                    }
                }
                // « Pas en ce moment » : écarté jusqu'à une date, bouton Rétablir.
                if (pausedUntil > System.currentTimeMillis()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text(
                            stringResource(R.string.paused_until, java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(pausedUntil))),
                            color = TransitionOrange,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { pausedUntil = 0; onResume() }) { Text(stringResource(R.string.too_hard_reset)) }
                    }
                }
                if (onDuplicate != null) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onDuplicate) { Text(stringResource(R.string.duplicate_exercise)) }
                }
                if (onDelete != null) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.delete_exercise), color = DangerRed)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val cleanName = name.trim().replace(Regex("\\s+"), " ")
                    val patterns = if (patternTouched) Patterns(pattern, if (pattern2 == pattern) Pattern.NONE else pattern2)
                    else PatternRules.of(cleanName, Category.fromCode(category) ?: Category.BODYWEIGHT)
                    onSave(
                        initial.copy(
                            name = name.trim().replace(Regex("\\s+"), " "),
                            category = category,
                            zone = zone,
                            level = level,
                            cues = cues.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n"),
                            unilateral = unilateral,
                            halfway = halfway,
                            mob = mob,
                            block = (if (Category.fromCode(category)?.isRoutine == true) Block.CIRCUIT else block).code,
                            pattern = patterns.pattern.code,
                            pattern2 = patterns.pattern2.code,
                            tooHard = tooHard,
                            pausedUntil = pausedUntil,
                            // Texte intégré laissé tel quel : rien n'est enregistré, la description suit les mises à jour et la langue des infos.
                            info = info.trim().takeIf { it != builtinInfo?.trim() }.orEmpty(),
                            // Hauteur proposée d'après le nom laissée telle quelle : rien n'est enregistré.
                            height = if (category != Category.STRAPS.code) "" else height?.takeIf { it != StrapHeight.guess(cleanName, Category.STRAPS) }?.code.orEmpty(),
                        )
                    )
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title, initial.name)) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ImportDialog(r: ImportResult, gaps: List<String>, onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.import_title)) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.import_recognized, r.exercises.size), fontWeight = FontWeight.SemiBold)
                Category.entries.forEach { c ->
                    val n = r.exercises.count { it.category == c }
                    if (n > 0) Text("• " + c.text() + " : $n", color = TextMuted)
                }
                if (r.duplicates.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.import_duplicates, r.duplicates.size), fontWeight = FontWeight.SemiBold)
                    r.duplicates.take(20).forEach { Text("• $it", color = TextMuted) }
                    if (r.duplicates.size > 20) Text("…", color = TextMuted)
                }
                if (r.errors.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.import_errors, r.errors.size), fontWeight = FontWeight.SemiBold, color = DangerRed)
                    r.errors.take(20).forEach { Text("• $it", color = TextMuted) }
                }
                if (gaps.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.import_gaps), fontWeight = FontWeight.SemiBold)
                    gaps.forEach { Text("• $it", color = TextMuted) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = r.exercises.isNotEmpty()) { Text(stringResource(R.string.import_action)) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun displayName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }

/** Sélecteur de schéma de mouvement : badge et nom de chaque schéma, « Aucun » compris. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PatternChips(selected: Pattern, onSelect: (Pattern) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pattern.entries.forEach { p ->
            FilterChip(
                selected = selected == p,
                onClick = { onSelect(p) },
                label = { Text(if (p == Pattern.NONE) stringResource(R.string.pattern_none) else "${p.badge} · ${p.detailName}") },
            )
        }
    }
}

private fun blockRes(b: Block) = when (b) {
    Block.FORCE -> R.string.block_force
    Block.CIRCUIT -> R.string.block_circuit
}

/** Nom lisible d'un schéma de mouvement, en anglais comme les noms d'exercices : « Pull V », « Squat ». */
private fun patternName(p: Pattern): String =
    if (p == Pattern.ROTATION) "Core" else p.name.split('_').joinToString(" ") { it.lowercase().replaceFirstChar(Char::uppercase) }
