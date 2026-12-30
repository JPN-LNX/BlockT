package com.jpnlnx.ct.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.jpnlnx.ct.core.Block
import com.jpnlnx.ct.core.Category
import com.jpnlnx.ct.core.Exercise
import com.jpnlnx.ct.core.Migrations
import com.jpnlnx.ct.core.Pattern
import com.jpnlnx.ct.core.StrapHeight
import android.util.Log
import com.jpnlnx.ct.core.Zone
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Code de l'Exercise Board : pdc, poids, sangles, elastique, echauffement. */
    val category: String,
    val zone: Int,
    val level: Int,
    /** Consignes vocales, une par ligne (0 à 3). */
    val cues: String = "",
    val unilateral: Boolean = false,
    /** Annonce « Halfway! » à la mi-exercice. */
    @ColumnInfo(defaultValue = "1") val halfway: Boolean = !unilateral,
    /** Date de dernière réalisation (ms), pour la rotation. */
    val lastDone: Long? = null,
    /** Favori : proposé à chaque séance dont le matériel est coché. */
    @ColumnInfo(defaultValue = "0") val favorite: Boolean = false,
    /** Bloc : « force » ou « circuit » (valeur par défaut, et toujours pour un échauffement). */
    @ColumnInfo(defaultValue = "'circuit'") val block: String = Block.CIRCUIT.code,
    /** Boutons « Trop dur » (1 tiré moins souvent, 2 exclu) et « Trop facile » (-1, -2) ; 0 normal. */
    @ColumnInfo(defaultValue = "0") val tooHard: Int = 0,
    /** Schéma de mouvement principal, en minuscules (« squat », « push_h »…, « none » par défaut). */
    @ColumnInfo(defaultValue = "'none'") val pattern: String = Pattern.NONE.code,
    /** Schéma secondaire d'un exercice combiné (« none » sinon). */
    @ColumnInfo(defaultValue = "'none'") val pattern2: String = Pattern.NONE.code,
    /** Tag « mob » : proposé par le format Mobilité. */
    @ColumnInfo(defaultValue = "0") val mob: Boolean = false,
    /** Info du bouton Info écrite par l'utilisateur ; vide : description intégrée à l'APK (assets/exercise_info.json). */
    @ColumnInfo(defaultValue = "''") val info: String = "",
    /** Hauteur des sangles réglée à la main (« low », « mid », « high ») ; vide : proposée d'après le nom. */
    @ColumnInfo(defaultValue = "''") val height: String = "",
    /** « Pas en ce moment » : écarté du tirage jusqu'à cette date (ms) ; 0 sinon. */
    @ColumnInfo(defaultValue = "0") val pausedUntil: Long = 0,
) {
    fun toModel() = Exercise(
        id = id,
        name = name,
        category = Category.fromCode(category) ?: Category.BODYWEIGHT,
        zone = Zone.fromNumber(zone) ?: Zone.FULL,
        level = level,
        cues = cues.lines().map { it.trim() }.filter { it.isNotEmpty() },
        unilateral = unilateral,
        halfway = halfway,
        favorite = favorite,
        block = if (Category.fromCode(category)?.isRoutine == true) Block.CIRCUIT else Block.fromCode(block),
        tooHard = tooHard,
        pattern = Pattern.fromCode(pattern) ?: Pattern.NONE,
        pattern2 = Pattern.fromCode(pattern2) ?: Pattern.NONE,
        mob = mob,
        info = info,
        height = StrapHeight.resolve(height, name, Category.fromCode(category) ?: Category.BODYWEIGHT),
        pausedUntil = pausedUntil,
    )

    companion object {
        fun from(e: Exercise, lastDone: Long? = null) = ExerciseEntity(
            id = e.id,
            name = e.name,
            category = e.category.code,
            zone = e.zone.number,
            level = e.level,
            cues = e.cues.joinToString("\n"),
            unilateral = e.unilateral,
            halfway = e.halfway,
            lastDone = lastDone,
            favorite = e.favorite,
            block = (if (e.category.isRoutine) Block.CIRCUIT else e.block).code,
            tooHard = e.tooHard,
            pattern = e.pattern.code,
            pattern2 = e.pattern2.code,
            mob = e.mob,
            info = e.info,
            height = if (e.height == StrapHeight.guess(e.name, e.category)) "" else e.height.code,
            pausedUntil = e.pausedUntil,
        )
    }
}

@Serializable
@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long,
    /** Temps réel d'entraînement, pauses manuelles exclues. */
    val activeSec: Int,
    val completed: Boolean,
    /** WorkoutPlan en JSON (réglages compris), pour relancer la séance à l'identique. */
    val planJson: String,
    /** Exercices réalisés (List<Exercise> en JSON). */
    val doneJson: String,
    /** Effort ressenti de 1 à 10, null si passé ou séance antérieure. */
    val rpe: Int? = null,
    /** AMRAP : tours réalisés par bloc, séparés par des virgules (« 5,6 »). */
    val rounds: String? = null,
    /** For Time : résultat par bloc (« 312,-9 » : 5 min 12 s, puis plafond après 9 étapes), voir ForTime.encode. */
    val forTimes: String? = null,
)

@Serializable
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val planJson: String,
)

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises ORDER BY name COLLATE NOCASE")
    fun observe(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises")
    suspend fun all(): List<ExerciseEntity>

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<ExerciseEntity>)

    @Insert
    suspend fun insert(e: ExerciseEntity): Long

    @Upsert
    suspend fun upsert(e: ExerciseEntity)

    @Delete
    suspend fun delete(e: ExerciseEntity)

    @Query("UPDATE exercises SET favorite = NOT favorite WHERE id = :id")
    suspend fun toggleFavorite(id: Long)

    @Query("UPDATE exercises SET tooHard = :value WHERE id = :id")
    suspend fun setTooHard(id: Long, value: Int)

    @Query("UPDATE exercises SET pausedUntil = :until WHERE id = :id")
    suspend fun setPausedUntil(id: Long, until: Long)

    /** « Mes exclusions » : Trop dur, Trop facile et Pas en ce moment (les pauses finies sont filtrées par l'appelant). */
    @Query("SELECT * FROM exercises WHERE tooHard != 0 OR pausedUntil > 0 ORDER BY name COLLATE NOCASE")
    fun observeTooHard(): Flow<List<ExerciseEntity>>

    @Query("UPDATE exercises SET lastDone = :time WHERE id IN (:ids)")
    suspend fun markDone(ids: List<Long>, time: Long)

    @Query("DELETE FROM exercises")
    suspend fun deleteAll()
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    fun observe(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<SessionEntity>

    @Query("SELECT * FROM sessions")
    suspend fun all(): List<SessionEntity>

    @Insert
    suspend fun insert(s: SessionEntity): Long

    @Query("UPDATE sessions SET rpe = :rpe WHERE startedAt = :startedAt")
    suspend fun setRpe(startedAt: Long, rpe: Int?): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<SessionEntity>)

    @Query("DELETE FROM sessions")
    suspend fun deleteAll()
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY createdAt DESC")
    fun observe(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites")
    suspend fun all(): List<FavoriteEntity>

    @Insert
    suspend fun insert(f: FavoriteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<FavoriteEntity>)

    @Query("UPDATE favorites SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM favorites WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM favorites")
    suspend fun deleteAll()
}

@Database(
    entities = [ExerciseEntity::class, SessionEntity::class, FavoriteEntity::class],
    version = 12,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao
    abstract fun sessions(): SessionDao
    abstract fun favorites(): FavoriteDao

    companion object {
        /** v2 : exercices favoris. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v3 : catégorie Bar, qui reprend les exercices « Bar … » rangés jusque-là en Poids du corps ou en Élastique. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE exercises SET category = 'bar' WHERE category IN ('pdc', 'elastique') " +
                        "AND (TRIM(name) LIKE 'Bar %' OR TRIM(name) LIKE 'Bar-%' OR TRIM(name) LIKE 'Bar')"
                )
            }
        }

        /** v4 : annonce de mi-exercice réglable par exercice, désactivée pour les exercices unilatéraux. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN halfway INTEGER NOT NULL DEFAULT 1")
                db.execSQL("UPDATE exercises SET halfway = 0 WHERE unilateral = 1")
            }
        }

        /** v5 : bloc force ou circuit de chaque exercice ; tout passe en circuit, rien d'autre ne change. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Migrations.SQL_4_5.forEach(db::execSQL)
            }
        }

        /** v6 : « Trop dur » par exercice, effort ressenti et tours d'AMRAP par séance. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Migrations.SQL_5_6.forEach(db::execSQL)
            }
        }

        /** Bilan de la dernière attribution automatique des schémas, affiché une fois à l'utilisateur. */
        @Volatile var lastPatternReport: String? = null

        /**
         * v7 : schéma de mouvement principal et secondaire, attribués d'après le nom (modifiables ensuite à la main).
         * Historique, favoris et lastDone gardés.
         */
        /** v8 : tag « mob » (format Mobilité), posé ensuite par la bibliothèque réappliquée. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Migrations.SQL_7_8.forEach(db::execSQL)
            }
        }

        /** v10 : info textuelle de l'exercice (bouton Info de la séance), ajoutée seulement si elle manque. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if ("info" !in columns(db, "exercises")) Migrations.SQL_9_10.forEach(db::execSQL)
            }
        }

        /** v11 : hauteur des sangles (vide : proposée d'après le nom). */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if ("height" !in columns(db, "exercises")) Migrations.SQL_10_11.forEach(db::execSQL)
            }
        }

        /** v12 : « Pas en ce moment » (exercice écarté deux semaines). */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if ("pausedUntil" !in columns(db, "exercises")) Migrations.SQL_11_12.forEach(db::execSQL)
            }
        }

        /** v9 : ajoute « forTimes » (et « mob ») s'ils manquent à une base v8 du build 95, voir Migrations.sql8To9. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Migrations.sql8To9(columns(db, "exercises"), columns(db, "sessions")).forEach(db::execSQL)
            }
        }

        private fun columns(db: SupportSQLiteDatabase, table: String): Set<String> = buildSet {
            db.query("PRAGMA table_info(`$table`)").use { c ->
                val i = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) add(c.getString(i))
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Migrations.SQL_6_7.forEach(db::execSQL)
                val rows = mutableListOf<Migrations.Row>()
                db.query("SELECT id, name, category FROM exercises").use { c ->
                    while (c.moveToNext()) rows += Migrations.Row(c.getLong(0), c.getString(1), c.getString(2))
                }
                Migrations.patternUpdates(rows).forEach { (sql, args) -> db.execSQL(sql, args) }
                val report = Migrations.patternReport(rows)
                Log.i("PrepareYourself", report)
                lastPatternReport = report
            }
        }
    }
}
