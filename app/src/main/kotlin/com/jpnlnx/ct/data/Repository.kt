package com.jpnlnx.ct.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.room.Room
import com.jpnlnx.ct.R
import androidx.room.withTransaction
import com.jpnlnx.ct.core.Block
import com.jpnlnx.ct.core.Category
import com.jpnlnx.ct.core.Completion
import com.jpnlnx.ct.core.CsvSession
import com.jpnlnx.ct.core.HistoryCsv
import com.jpnlnx.ct.core.DoneExercise
import com.jpnlnx.ct.core.ForTime
import com.jpnlnx.ct.core.Exercise
import com.jpnlnx.ct.core.ExerciseImporter
import com.jpnlnx.ct.core.ExerciseInfo
import com.jpnlnx.ct.core.LibraryCleanup
import com.jpnlnx.ct.core.Pattern
import com.jpnlnx.ct.core.PatternRules
import com.jpnlnx.ct.core.FormatKey
import com.jpnlnx.ct.core.Rotation
import com.jpnlnx.ct.core.SessionJson
import com.jpnlnx.ct.core.SessionRecord
import com.jpnlnx.ct.core.SessionSettings
import com.jpnlnx.ct.core.SessionSummary
import com.jpnlnx.ct.core.WorkoutPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

val CtJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Plan en JSON : chaque exercice porte son « block » et sa « section » (warmup, force, circuit). */
fun WorkoutPlan.toJson(): String = SessionJson.encodePlan(this)
fun planFromJson(text: String): WorkoutPlan = SessionJson.decodePlan(text)
fun SessionEntity.plan(): WorkoutPlan = planFromJson(planJson)
fun SessionEntity.done(): List<Exercise> = SessionJson.decodeDone(doneJson)

private val completionCache = java.util.concurrent.ConcurrentHashMap<SessionEntity, Int>()

/** Complétude de la séance en pourcentage (voir [Completion]), calculée une fois par séance. */
fun SessionEntity.completion(): Int = completionCache.getOrPut(this) {
    Completion.percent(runCatching { plan() }.getOrNull(), activeSec, completed, runCatching { done() }.getOrDefault(emptyList()))
}

/** Séances affichées dans le calendrier et comptées dans les statistiques : au moins 75 % de la séance faite. */
fun List<SessionEntity>.counted(): List<SessionEntity> = filter { Completion.counts(it.completion()) }

/** 5 : schémas de mouvement « pattern » et « pattern2 » par exercice, option Movement Pattern dans les réglages. */
const val BACKUP_VERSION = 5

/** Valeurs du champ « app » acceptées à l'import : noms successifs de l'appli (CT, BlockT, Vivax, Prepare Yourself). */
val BACKUP_APP_NAMES = setOf("PrepareYourself", "Vivax", "BlockT", "CT")

/** Range dans la catégorie Bar les exercices « Bar … » d'une base ou d'une sauvegarde antérieure. */
fun ExerciseEntity.withBarCategory(): ExerciseEntity {
    val cat = Category.fromCode(category) ?: return this
    val resolved = Category.resolve(cat, name)
    return if (resolved == cat) this else copy(category = resolved.code)
}

/** Schémas d'une sauvegarde antérieure à la version 5 (champs absents) : attribués d'après le nom. */
fun ExerciseEntity.withAutoPatterns(): ExerciseEntity {
    val p = PatternRules.of(name, Category.fromCode(category) ?: Category.BODYWEIGHT)
    return copy(pattern = p.pattern.code, pattern2 = p.pattern2.code)
}

/** Bloc lu dans une sauvegarde : « force » ou « circuit », circuit pour un échauffement ou une valeur inconnue. */
fun ExerciseEntity.withValidBlock(): ExerciseEntity {
    val b = if (Category.fromCode(category)?.isRoutine == true) Block.CIRCUIT else Block.fromCode(block)
    return if (b.code == block) this else copy(block = b.code)
}

/**
 * Exercices d'une sauvegarde tels qu'ils sont importés, tous repris (y compris ceux que le nettoyage de la
 * bibliothèque a supprimés). Sauvegarde 2 : pas de « block », tous en circuit ; un échauffement reste en circuit.
 */
fun Backup.importedExercises(): List<ExerciseEntity> =
    (if (version < 2) exercises.map { it.withBarCategory() } else exercises)
        .map { it.withValidBlock() }
        .map { if (version < 5) it.withAutoPatterns() else it }

@Serializable
data class Backup(
    val app: String = "PrepareYourself",
    /**
     * 5 : champs « pattern » et « pattern2 » (exercices, en minuscules), absents d'une sauvegarde 4 : attribués
     * d'après le nom ; « movementPattern » dans les réglages.
     * 4 : champs « tooHard » (exercices), « rpe » et « rounds » (séances), et « prefs » (paramètres de l'appli),
     * absents d'une sauvegarde 3 : valeurs par défaut.
     * 3 : champ « block » sur chaque exercice (absent d'une sauvegarde 2 : circuit).
     * 2 : catégorie Bar. Une sauvegarde 1 range les exercices « Bar … » en Poids du corps ou en Élastique.
     */
    val version: Int = BACKUP_VERSION,
    val exportedAt: Long,
    val exercises: List<ExerciseEntity>,
    val sessions: List<SessionEntity>,
    val favorites: List<FavoriteEntity>,
    val settings: SessionSettings? = null,
    val prefs: AppPrefs? = null,
)

class Repository(private val context: Context) {
    private companion object {
        /** Identifiants des exercices venus de l'Exercise Board intégré à l'APK. */
        const val KEY_SYNCED = "syncedBoardIds"
        /** Clés de nom de ces exercices, pour reconnaître ceux que la bibliothèque retire. */
        const val KEY_SYNCED_KEYS = "syncedBoardKeys"
        /** Empreinte de la bibliothèque intégrée appliquée en dernier. */
        const val KEY_BOARD_HASH = "boardHash"
        /** Clés de nom des exercices marqués Force dans la bibliothèque appliquée en dernier. */
        const val KEY_BOARD_FORCE = "boardForceKeys"
        /** « clé=schéma,schéma2 » de chaque exercice de la bibliothèque appliquée en dernier. */
        const val KEY_BOARD_PATTERNS = "boardPatterns"
        const val KEY_BOARD_MOB = "boardMob"
        /** Bilan de l'attribution automatique des schémas, à montrer une fois. */
        const val KEY_PATTERN_REPORT = "patternReport"
        /** Nettoyage de la bibliothèque du 20 décembre 2026 déjà appliqué (ou base créée après). */
        const val KEY_CLEANUP_DONE = "libraryCleanup20261220"
        /** Rapport de ce nettoyage, à montrer une fois. */
        const val KEY_CLEANUP_REPORT = "libraryCleanupReport"
    }

    val db: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "ct.db")
        .addMigrations(
            AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4,
            AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8,
            AppDatabase.MIGRATION_8_9,
            AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12,
        )
        .build()

    private val boardPrefs = context.getSharedPreferences("ct-board", Context.MODE_PRIVATE)

    /** Descriptions intégrées du bouton Info, en 6 langues (vide si le fichier manque ou est illisible). */
    val exerciseInfo: ExerciseInfo by lazy {
        try {
            context.assets.open("exercise_info.json").bufferedReader().use { ExerciseInfo.parse(it.readText()) }
        } catch (e: Exception) {
            Log.w("Repository", "exercise_info.json illisible", e)
            ExerciseInfo.EMPTY
        }
    }

    private fun boardText(): String = context.assets.open("exercise_board.json").bufferedReader().use { it.readText() }

    /**
     * Au premier lancement, charge l'Exercise Board intégré à l'APK. Quand une nouvelle version de l'APK
     * apporte une bibliothèque modifiée, l'applique : noms, catégories, zones, niveaux et consignes sont mis
     * à jour, les nouveaux exercices ajoutés et ceux que la bibliothèque retire supprimés. La date de
     * dernière réalisation (rotation), les favoris, l'historique et les exercices ajoutés à la main sont gardés.
     */
    suspend fun seedIfEmpty() = seedLock.withLock { seed() }

    /** Un seul chargement de la bibliothèque à la fois (lancement de l'appli, accueil, génération). */
    private val seedLock = Mutex()

    private suspend fun seed() = withContext(Dispatchers.IO) {
        val text = boardText()
        val hash = text.hashCode().toString()
        val board = ExerciseImporter.parseBoardJson(text)
        val fresh = db.exercises().count() == 0
        if (fresh) {
            db.exercises().insertAll(board.map { ExerciseEntity.from(it) })
            // Bibliothèque intégrée déjà nettoyée : rien à faire.
            boardPrefs.edit().putBoolean(KEY_CLEANUP_DONE, true).apply()
        } else if (!boardPrefs.getBoolean(KEY_CLEANUP_DONE, false) && !cleanLibrary()) {
            // Sans sauvegarde, rien n'est modifié (ni nettoyage, ni mise à jour de la bibliothèque) : nouvel essai au prochain lancement.
            return@withContext
        }
        if (!fresh && boardPrefs.getString(KEY_BOARD_HASH, null) != hash) {
            val prevIds = boardPrefs.getStringSet(KEY_SYNCED, null).orEmpty()
            val prevKeys = boardPrefs.getStringSet(KEY_SYNCED_KEYS, null)
            // Bibliothèque d'avant le bloc force : aucun exercice n'y était marqué Force.
            val prevForce = boardPrefs.getStringSet(KEY_BOARD_FORCE, null).orEmpty()
            // Bibliothèque d'avant les schémas : ceux que la migration a attribués d'après le nom.
            val prevPatterns = boardPrefs.getStringSet(KEY_BOARD_PATTERNS, null)?.associate { it.substringBefore('=') to it.substringAfter('=') }
            // Bibliothèque d'avant le tag « mob » (null) : aucun exercice ne l'avait.
            val prevMob = boardPrefs.getStringSet(KEY_BOARD_MOB, null).orEmpty()
            db.withTransaction {
                val rows = db.exercises().all()
                val byId = rows.associateBy { it.id }
                // Identifiants occupés, tenus à jour à chaque insertion.
                val taken = byId.keys.toMutableSet()
                val matched = mutableSetOf<Long>()
                val found = mutableMapOf<Long, ExerciseEntity>()
                fun claim(b: Exercise, row: ExerciseEntity?) {
                    if (row == null || row.id in matched || b.id in found) return
                    matched += row.id
                    found[b.id] = row
                }
                // 1. Même nom (même identifiant d'abord, puis même catégorie, puis n'importe lequel).
                for (b in board) claim(b, byId[b.id]?.takeIf { Exercise.nameKey(it.name) == b.key })
                for (b in board) claim(b, rows.firstOrNull { it.id !in matched && it.category == b.category.code && Exercise.nameKey(it.name) == b.key })
                for (b in board) claim(b, rows.firstOrNull { it.id !in matched && Exercise.nameKey(it.name) == b.key })
                // 2. Exercice renommé : même identifiant, venu de la bibliothèque.
                for (b in board) claim(b, byId[b.id]?.takeIf { it.id.toString() in prevIds })
                for (b in board) {
                    val row = found[b.id]
                    if (row != null) {
                        // L'annonce de mi-exercice réglée à la main est gardée, sauf si la bibliothèque change le drapeau unilatéral.
                        val halfway = if (row.unilateral == b.unilateral) row.halfway else b.halfway
                        // Le bloc réglé à la main est gardé, sauf si la bibliothèque change le bloc de cet exercice.
                        val boardChanged = (b.block == Block.FORCE) != (b.key in prevForce)
                        val block = if (boardChanged) b.block else Block.fromCode(row.block)
                        // Les schémas réglés à la main sont gardés, sauf si la bibliothèque change ceux de cet exercice.
                        val prevBoard = prevPatterns?.get(b.key) ?: PatternRules.of(b.name, b.category).let { "${it.pattern.code},${it.pattern2.code}" }
                        val patternChanged = prevBoard != patternCodes(b)
                        val pattern = if (patternChanged) b.pattern else Pattern.fromCode(row.pattern) ?: b.pattern
                        val pattern2 = if (patternChanged) b.pattern2 else Pattern.fromCode(row.pattern2) ?: b.pattern2
                        // Le tag « mob » réglé à la main est gardé, sauf si la bibliothèque change celui de cet exercice.
                        val mob = if (b.mob != (b.key in prevMob)) b.mob else row.mob
                        // Hauteur des sangles réglée à la main gardée ; sinon celle de la bibliothèque (ou proposée d'après le nom).
                        val fromBoard = ExerciseEntity.from(b.copy(id = row.id, halfway = halfway, block = block, pattern = pattern, pattern2 = pattern2, mob = mob), row.lastDone)
                        db.exercises().upsert(
                            fromBoard.copy(favorite = row.favorite, tooHard = row.tooHard, info = row.info, height = row.height.ifEmpty { fromBoard.height }, pausedUntil = row.pausedUntil)
                        )
                    } else if (b.id.toString() !in prevIds || b.id in byId) {
                        // Nouveau (un exercice de la bibliothèque que tu as supprimé n'est pas ramené).
                        // Identifiant déjà pris (exercice ajouté à la main, ou attribué par SQLite à un exercice
                        // inséré juste avant dans cette boucle) : Room en attribue un libre.
                        val id = if (b.id in taken) 0L else b.id
                        val newId = db.exercises().insert(ExerciseEntity.from(b.copy(id = id)))
                        matched += newId
                        taken += newId
                    }
                }
                // Retirés de la bibliothèque : venus d'elle (identifiant et nom connus), et non retrouvés.
                rows.filter { it.id !in matched && it.id.toString() in prevIds }
                    .filter { prevKeys == null || Exercise.nameKey(it.name) in prevKeys }
                    .forEach { db.exercises().delete(it) }
            }
        }
        val synced = db.exercises().all().filter { e -> board.any { it.key == Exercise.nameKey(e.name) } }
        boardPrefs.edit()
            .putStringSet(KEY_SYNCED, synced.map { it.id.toString() }.toSet())
            .putStringSet(KEY_SYNCED_KEYS, board.map { it.key }.toSet())
            .putString(KEY_BOARD_HASH, hash)
            .putStringSet(KEY_BOARD_FORCE, board.filter { it.block == Block.FORCE }.map { it.key }.toSet())
            .putStringSet(KEY_BOARD_PATTERNS, board.map { "${it.key}=${patternCodes(it)}" }.toSet())
            .putStringSet(KEY_BOARD_MOB, board.filter { it.mob }.map { it.key }.toSet())
            .apply()
        AppDatabase.lastPatternReport?.let { report ->
            boardPrefs.edit().putString(KEY_PATTERN_REPORT, report).apply()
            AppDatabase.lastPatternReport = null
        }
    }

    private fun patternCodes(e: Exercise) = "${e.pattern.code},${e.pattern2.code}"

    /**
     * Nettoyage de la bibliothèque du 20 décembre 2026 ([LibraryCleanup]), appliqué une fois : sauvegarde complète
     * horodatée d'abord (dossier Téléchargements/PrepareYourself), puis schémas remis à « none » et exercices supprimés
     * (leur étoile de favori disparaît avec eux ; les préférences par jour et le programme ne citent aucun exercice).
     * Séances (planJson, doneJson) et dates lastDone gardées. Renvoie false si la sauvegarde a échoué : rien n'est modifié.
     */
    private suspend fun cleanLibrary(): Boolean {
        val backup = runCatching { autoBackup("avant-nettoyage") }
            .onFailure { Log.e("PrepareYourself", "Sauvegarde automatique impossible, nettoyage reporté", it) }
            .getOrNull() ?: return false
        val rows = db.exercises().all().map { LibraryCleanup.Row(it.id, it.name, it.pattern, it.pattern2) }
        val result = LibraryCleanup.plan(rows)
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            result.statements.forEach { (query, args) -> sql.execSQL(query, args) }
        }
        val report = LibraryCleanup.report(result, backup)
        Log.i("PrepareYourself", report)
        boardPrefs.edit().putBoolean(KEY_CLEANUP_DONE, true).putString(KEY_CLEANUP_REPORT, report).apply()
        return true
    }

    /**
     * Sauvegarde complète automatique (même contenu qu'un export) dans Téléchargements/PrepareYourself, ou à défaut dans
     * le dossier privé de l'appli. Renvoie l'emplacement du fichier.
     */
    private suspend fun autoBackup(tag: String, now: Long = System.currentTimeMillis()): String {
        val prefs = Prefs(context)
        val json = CtJson.encodeToString(backupOf(prefs.settings, prefs.snapshot()))
        val stamp = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), java.time.ZoneId.systemDefault())
        val name = "PrepareYourself-auto-$tag-" + stamp.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".json"
        // Dossier choisi dans les Paramètres (Syncthing, carte SD…) ; s'il n'est plus accessible, Téléchargements.
        prefs.backupFolder?.let { tree ->
            runCatching { writeInFolder(Uri.parse(tree), name, json) }
                .onFailure { Log.w("PrepareYourself", "Sauvegarde dans le dossier choisi impossible", it) }
                .getOrNull()?.let { return it }
        }
        // Téléchargements via MediaStore à partir d'Android 10 ; avant, il faudrait une permission de stockage :
        // la sauvegarde va alors dans le dossier de l'appli (Android/data/com.jpnlnx.ct/files).
        val downloads = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) null else runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + WeeklyBackup.FOLDER)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("MediaStore")
            (resolver.openOutputStream(uri, "wt") ?: error("MediaStore")).use { it.write(json.toByteArray()) }
            "${Environment.DIRECTORY_DOWNLOADS}/${WeeklyBackup.FOLDER}/$name"
        }.onFailure { Log.w("PrepareYourself", "Sauvegarde dans Téléchargements impossible", it) }.getOrNull()
        if (downloads != null) return downloads
        val file = java.io.File(privateBackupDir(), name)
        file.writeText(json)
        return file.absolutePath
    }

    private fun privateBackupDir(): java.io.File = context.getExternalFilesDir(null) ?: context.filesDir

    /** Document racine d'un dossier choisi avec le sélecteur d'Android (OpenDocumentTree). */
    private fun folderRoot(tree: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    /** Écrit [name] dans le dossier choisi ; renvoie le nom affichable de l'emplacement. */
    private fun writeInFolder(tree: Uri, name: String, json: String): String {
        val resolver = context.contentResolver
        val doc = DocumentsContract.createDocument(resolver, folderRoot(tree), "application/json", name) ?: error("createDocument")
        (resolver.openOutputStream(doc, "wt") ?: error("openOutputStream")).use { it.write(json.toByteArray()) }
        return folderLabel(tree) + "/" + name
    }

    /** Nom lisible d'un dossier choisi (« primary:Sync/PrepareYourself » devient « Sync/PrepareYourself »). */
    fun folderLabel(tree: Uri): String = DocumentsContract.getTreeDocumentId(tree).substringAfter(':').ifEmpty { tree.lastPathSegment.orEmpty() }

    /** Fichiers (nom, adresse) d'un dossier choisi. */
    private fun folderFiles(tree: Uri): List<Pair<String, Uri>> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val out = mutableListOf<Pair<String, Uri>>()
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) out += c.getString(1) to DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
        }
        return out
    }

    /** Copies hebdomadaires de Téléchargements/PrepareYourself, et des dossiers des anciens noms (Vivax, BlockT). */
    private val WEEKLY_SELECTION = WeeklyBackup.FOLDERS.indices.joinToString(" OR ", "(", ")") {
        "(${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?)"
    }

    private fun weeklySelectionArgs() = WeeklyBackup.PREFIXES.zip(WeeklyBackup.FOLDERS)
        .flatMap { (prefix, folder) -> listOf("$prefix%", Environment.DIRECTORY_DOWNLOADS + "/" + folder + "%") }
        .toTypedArray()

    /** Fichiers de sauvegarde hebdomadaire de Téléchargements/PrepareYourself (et anciens dossiers) écrits par l'appli (nom, adresse). */
    private fun downloadFiles(): List<Pair<String, Uri>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val out = mutableListOf<Pair<String, Uri>>()
        context.contentResolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
            WEEKLY_SELECTION,
            weeklySelectionArgs(),
            null,
        )?.use { c ->
            while (c.moveToNext()) out += c.getString(1) to android.content.ContentUris.withAppendedId(collection, c.getLong(0))
        }
        return out
    }

    /**
     * Sauvegardes hebdomadaires que l'appli peut relire, les plus récentes d'abord : dossier choisi, Téléchargements
     * et dossier de l'appli (sans doublon de nom).
     */
    suspend fun weeklyBackups(): List<AutoBackupFile> = withContext(Dispatchers.IO) {
        val folder = Prefs(context).backupFolder?.let { t -> runCatching { folderFiles(Uri.parse(t)) }.getOrNull() }.orEmpty()
        val private = privateBackupDir().listFiles()?.map { it.name to Uri.fromFile(it) }.orEmpty()
        val all = folder + runCatching { downloadFiles() }.getOrDefault(emptyList()) + private
        all.filter { (n, _) -> WeeklyBackup.isWeekly(n) }
            .distinctBy { it.first }
            .sortedByDescending { WeeklyBackup.stamp(it.first) }
            .map { (n, u) -> AutoBackupFile(n, u) }
    }

    /** Export de l'historique en CSV (une ligne par séance). Renvoie le nombre de séances. */
    suspend fun exportCsv(uri: Uri, label: (WorkoutPlan) -> String): Int = withContext(Dispatchers.IO) {
        val rows = db.sessions().all().map { s ->
            val plan = runCatching { SessionJson.decodePlan(s.planJson) }.getOrNull()
            val week = plan?.settings?.program?.let { w -> "${w.week}/${w.weeks}" + if (w.deload) " deload" else "" }.orEmpty()
            CsvSession(
                startedAt = s.startedAt,
                activeSec = s.activeSec,
                completed = s.completed,
                format = plan?.let(label).orEmpty(),
                plannedMinutes = plan?.settings?.totalMinutes ?: 0,
                rpe = s.rpe,
                programWeek = week,
                exercises = s.done().map { it.name },
                rounds = s.rounds?.split(',')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty(),
                forTimes = ForTime.decode(s.forTimes),
            )
        }
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error(context.getString(R.string.backup_write_failed))
        out.use { it.write(HistoryCsv.encode(rows).toByteArray()) }
        rows.size
    }

    private val weeklyLock = Mutex()

    /**
     * Sauvegarde automatique hebdomadaire ([WeeklyBackup]) : si elle est activée, s'il y a au moins une séance
     * et si la dernière date de 7 jours ou plus, écrit une copie complète puis ne garde que les plus récentes.
     * Appelée au lancement et après chaque séance enregistrée. Un échec est noté dans le journal : nouvel essai
     * à l'appel suivant. Renvoie l'emplacement du fichier écrit, ou null.
     */
    suspend fun weeklyBackupIfDue(now: Long = System.currentTimeMillis()): String? = weeklyLock.withLock {
        withContext(Dispatchers.IO) {
            val prefs = Prefs(context)
            if (!prefs.weeklyBackup || !WeeklyBackup.isDue(prefs.lastWeeklyBackup, now)) return@withContext null
            if (db.sessions().latest(1).isEmpty()) return@withContext null
            val where = runCatching { autoBackup(WeeklyBackup.TAG, now) }
                .onFailure { Log.w("PrepareYourself", "Sauvegarde hebdomadaire impossible", it) }
                .getOrNull() ?: return@withContext null
            prefs.lastWeeklyBackup = now
            prefs.lastWeeklyBackupPlace = where
            runCatching { pruneWeeklyBackups() }.onFailure { Log.w("PrepareYourself", "Anciennes sauvegardes non supprimées", it) }
            where
        }
    }

    /**
     * Supprime les sauvegardes hebdomadaires au-delà des [WeeklyBackup.KEEP] plus récentes. Dans Téléchargements,
     * MediaStore ne montre à l'appli que les fichiers qu'elle a écrits elle-même (ceux d'une installation
     * précédente restent, à supprimer à la main).
     */
    private fun pruneWeeklyBackups() {
        Prefs(context).backupFolder?.let { t ->
            runCatching {
                val tree = Uri.parse(t)
                val files = folderFiles(tree).toMap()
                WeeklyBackup.toDelete(files.keys.toList()).forEach { DocumentsContract.deleteDocument(context.contentResolver, files.getValue(it)) }
            }.onFailure { Log.w("PrepareYourself", "Anciennes sauvegardes du dossier choisi non supprimées", it) }
        }
        privateBackupDir().let { dir ->
            val names = dir.list()?.toList().orEmpty()
            WeeklyBackup.toDelete(names).forEach { java.io.File(dir, it).delete() }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val found = mutableMapOf<String, Long>()
        resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
            WEEKLY_SELECTION,
            weeklySelectionArgs(),
            null,
        )?.use { c ->
            while (c.moveToNext()) found[c.getString(1)] = c.getLong(0)
        }
        WeeklyBackup.toDelete(found.keys.toList()).forEach { name ->
            resolver.delete(android.content.ContentUris.withAppendedId(collection, found.getValue(name)), null, null)
        }
    }

    /** Rapport du nettoyage de la bibliothèque, s'il n'a pas encore été montré. */
    fun pendingCleanupReport(): String? = boardPrefs.getString(KEY_CLEANUP_REPORT, null)

    fun clearCleanupReport() = boardPrefs.edit().remove(KEY_CLEANUP_REPORT).apply()

    /** Bilan de l'attribution automatique des schémas, s'il n'a pas encore été montré. */
    fun pendingPatternReport(): String? = boardPrefs.getString(KEY_PATTERN_REPORT, null)

    fun clearPatternReport() = boardPrefs.edit().remove(KEY_PATTERN_REPORT).apply()

    suspend fun allExercises(): List<Exercise> = db.exercises().all().map { it.toModel() }

    /**
     * Rotation d'une séance au format [format] : les exercices de la séance précédente sont écartés si elle avait
     * le même format, sauf les favoris.
     */
    suspend fun rotation(format: FormatKey): Rotation {
        val previous = db.sessions().latest(1).firstOrNull()?.let { s ->
            val key = runCatching { s.plan().settings.formatKey }.getOrNull() ?: return@let null
            Rotation.Previous(key, s.done().map { it.id })
        }
        val all = db.exercises().all()
        val lastDone = all.mapNotNull { e -> e.lastDone?.let { e.id to it } }.toMap()
        val favorites = all.filter { it.favorite }.map { it.id }.toSet()
        return Rotation.from(previous, format, lastDone, favorites)
    }

    suspend fun saveSession(
        plan: WorkoutPlan, startedAt: Long, endedAt: Long, activeSec: Int, completed: Boolean, done: List<DoneExercise>,
        rounds: List<Int> = emptyList(),
        forTimes: List<Int> = emptyList(),
    ) {
        db.withTransaction {
            db.sessions().insert(
                SessionEntity(
                    startedAt = startedAt,
                    endedAt = endedAt,
                    activeSec = activeSec,
                    completed = completed,
                    planJson = plan.toJson(),
                    doneJson = SessionJson.encodeDone(done),
                    rounds = rounds.takeIf { it.isNotEmpty() }?.joinToString(","),
                    forTimes = forTimes.takeIf { it.isNotEmpty() }?.let { ForTime.encode(it) },
                )
            )
            if (done.isNotEmpty()) db.exercises().markDone(done.map { it.exercise.id }.distinct(), endedAt)
        }
        // Séance enregistrée : la sauvegarde de la semaine ne doit pas faire échouer l'enregistrement.
        runCatching { weeklyBackupIfDue() }.onFailure { Log.w("PrepareYourself", "Sauvegarde hebdomadaire impossible", it) }
    }

    /** Effort ressenti de la séance commencée à [startedAt] ; attend l'enregistrement de la séance s'il est en cours. */
    suspend fun setRpe(startedAt: Long, rpe: Int?) {
        repeat(20) {
            if (db.sessions().setRpe(startedAt, rpe) > 0) return
            kotlinx.coroutines.delay(250)
        }
    }

    suspend fun setTooHard(id: Long, value: Int) = db.exercises().setTooHard(id, value.coerceIn(Exercise.TOO_EASY_EXCLUDED, Exercise.TOO_HARD_EXCLUDED))

    suspend fun addFavorite(name: String, plan: WorkoutPlan): Long =
        db.favorites().insert(FavoriteEntity(name = name, createdAt = System.currentTimeMillis(), planJson = plan.toJson()))

    fun summaries(sessions: List<SessionEntity>) = sessions.map { s ->
        SessionSummary(s.startedAt, s.activeSec, s.done().filter { !it.category.isRoutine }.map { it.name })
    }

    fun records(sessions: List<SessionEntity>) = sessions.map { s -> SessionRecord(s.startedAt, s.activeSec, s.done(), s.rpe) }

    /** Nom proposé pour le fichier de sauvegarde. */
    fun backupFileName(): String = "PrepareYourself-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".json"

    /** Écrit la sauvegarde (exercices, historique, favoris, réglages et paramètres) dans le fichier choisi. */
    suspend fun exportBackup(uri: Uri, settings: SessionSettings, prefs: AppPrefs): Backup = withContext(Dispatchers.IO) {
        val backup = backupOf(settings, prefs)
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error(context.getString(R.string.backup_write_failed))
        out.use { it.write(CtJson.encodeToString(backup).toByteArray()) }
        backup
    }

    private suspend fun backupOf(settings: SessionSettings, prefs: AppPrefs) = Backup(
        version = BACKUP_VERSION,
        exportedAt = System.currentTimeMillis(),
        exercises = db.exercises().all(),
        sessions = db.sessions().all(),
        favorites = db.favorites().all(),
        settings = settings,
        prefs = prefs,
    )

    /**
     * Remplace toutes les données par celles de la sauvegarde. Les exercices sont repris tels quels, y compris
     * ceux que le nettoyage de la bibliothèque a supprimés (pas de liste noire : le nettoyage ne s'applique qu'une fois).
     */
    suspend fun importBackup(uri: Uri): Backup = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
        val backup = runCatching { CtJson.decodeFromString<Backup>(text) }
            .getOrElse { throw IllegalArgumentException(context.getString(R.string.backup_not_blockt)) }
        // Sauvegardes de l'appli sous ses noms successifs : CT, BlockT, Vivax, puis Prepare Yourself.
        require(backup.app in BACKUP_APP_NAMES) { context.getString(R.string.backup_not_blockt) }
        db.withTransaction {
            db.exercises().deleteAll()
            db.sessions().deleteAll()
            db.favorites().deleteAll()
            db.exercises().insertAll(backup.importedExercises())
            db.sessions().insertAll(backup.sessions)
            db.favorites().insertAll(backup.favorites)
        }
        backup
    }

    suspend fun readText(uri: Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
    }
}

/** Une sauvegarde hebdomadaire trouvée sur le téléphone. */
data class AutoBackupFile(val name: String, val uri: Uri)
