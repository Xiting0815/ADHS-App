package de.stressapp.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import de.stressapp.domain.Place
import de.stressapp.domain.Sense
import de.stressapp.domain.Sleep
import de.stressapp.domain.Strength
import kotlinx.coroutines.flow.Flow

/** Zeiten sind Millisekunden seit 1970. */
@Entity
data class CheckIn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val stress: Int,
    /** 0 = sehr schlecht bis 4 = sehr gut */
    val mood: Int? = null,
    /** Auslöser, durch Komma getrennt */
    val triggers: String = "",
    /** Zu diesem Eintrag hat die App Übungen vorgeschlagen. */
    val suggested: Boolean = false,
    /** Aus den Fragen berechnet, 0 bis 10. Null ohne oder mit zu wenigen Antworten. */
    val level: Int? = null,
    /** Zahl und Level lagen weit auseinander, und die eigene Zahl passte besser. */
    @ColumnInfo(defaultValue = "0") val ownCounts: Boolean = false,
    /** Antworten 0 bis 4 in der Reihenfolge der Bereiche, „-“ für ausgelassen */
    @ColumnInfo(defaultValue = "") val answers: String = "",
    /** Gezeigte Fassung der Fragen */
    val version: Int? = null,
    /** Von der Zahl bis zur letzten Antwort */
    val tookMs: Long? = null,
)

@Entity
data class SkillRun(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val skillId: String,
    val checkInId: Long?,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val before: Int?,
    val after: Int? = null,
    val completed: Boolean = false,
    val chain: Boolean = false,
    /** Gesetzt, solange die Frage nach dem Stress danach noch offen ist. */
    val askAt: Long? = null,
)

@Entity
data class Reminder(
    @PrimaryKey val plannedAt: Long,
    val firedAt: Long? = null,
    /** Name aus [de.stressapp.domain.Delivery] */
    val outcome: String? = null,
)

/** Freier Tagebucheintrag. Kein Feld ist Pflicht. */
@Entity
data class DiaryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val happened: String = "",
    val thought: String = "",
    val helped: String = "",
    /** Der ruhige Hinweis auf Hilfe wurde zu diesem Eintrag schon gezeigt. */
    val hintShown: Boolean = false,
)

/** Vorgeschlagenes Thema zu einem Eintrag. [confirmed] ist null, solange die Antwort fehlt. */
@Entity(
    primaryKeys = ["entryId", "label"],
    foreignKeys = [ForeignKey(DiaryEntry::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE)],
)
data class EntryTheme(val entryId: Long, val label: String, val confirmed: Boolean? = null)

/** Abendkarte, eine je Tag. Kein Feld ist Pflicht. */
@Entity
data class EveningCard(
    /** Tage seit 1970 */
    @PrimaryKey val day: Long,
    /** Stärkster Drang, 0 bis 5 */
    val urge: Int? = null,
    val acted: Boolean? = null,
    /** Name aus [Sleep], Schlaf der vergangenen Nacht */
    val sleep: String? = null,
    val moved: Boolean? = null,
    val good: String = "",
)

/** Verhaltensanalyse nach einer Spitze, höchstens eine je Stresseintrag. */
@Entity
data class ChainAnalysis(
    @PrimaryKey val checkInId: Long,
    val at: Long,
    val trigger: String = "",
    val vulnerability: String = "",
    val course: String = "",
    val consequences: String = "",
    val exit: String = "",
    val prevention: String = "",
)

/** Was an einem Tag anfälliger gemacht hat. Jede Frage kommt höchstens einmal am Tag. */
@Entity
data class DayNote(
    /** Tage seit 1970 */
    @PrimaryKey val day: Long,
    /** Name aus [Sleep] */
    val sleep: String? = null,
    /** Bis zum Nachmittag wenig gegessen */
    val hungry: Boolean? = null,
    val pain: Boolean? = null,
)

/** Ein Gegenstand in der Skill-Box. Name, Sinn und Stärke stehen nur bei eigenen Gegenständen. */
@Entity
data class BoxItem(
    @PrimaryKey val id: String,
    /** Name aus [Place], null, wenn er nicht mehr in der Box ist. Die Zeile bleibt, damit alte Durchgänge ihren Namen behalten. */
    val place: String? = null,
    val tried: Boolean = false,
    val name: String = "",
    /** Name aus [Sense] */
    val sense: String = "",
    /** Name aus [Strength] */
    val strength: String = "",
)

@Entity
data class Setting(@PrimaryKey val name: String, val value: String)

@Dao
interface AppDao {
    @Insert suspend fun insert(checkIn: CheckIn): Long
    @Update suspend fun update(checkIn: CheckIn)
    @Query("SELECT * FROM CheckIn WHERE id = :id") suspend fun checkIn(id: Long): CheckIn?
    @Query("SELECT * FROM CheckIn WHERE at >= :since ORDER BY at") fun checkInsSince(since: Long): Flow<List<CheckIn>>
    @Query("SELECT COUNT(*) FROM CheckIn WHERE at >= :since AND suggested") suspend fun suggestionsSince(since: Long): Int
    @Query("SELECT * FROM CheckIn ORDER BY at DESC LIMIT 1") suspend fun lastCheckIn(): CheckIn?

    @Insert suspend fun insert(run: SkillRun): Long
    @Update suspend fun update(run: SkillRun)
    @Query("SELECT * FROM SkillRun WHERE id = :id") suspend fun run(id: Long): SkillRun?
    @Query("SELECT * FROM SkillRun ORDER BY startedAt") fun runs(): Flow<List<SkillRun>>

    @Upsert suspend fun upsert(reminder: Reminder)
    @Query("DELETE FROM Reminder WHERE plannedAt > :now AND firedAt IS NULL") suspend fun dropFutureReminders(now: Long)
    @Query("SELECT * FROM Reminder WHERE plannedAt >= :since ORDER BY plannedAt") fun remindersSince(since: Long): Flow<List<Reminder>>

    @Insert suspend fun insert(entry: DiaryEntry): Long
    @Update suspend fun update(entry: DiaryEntry)
    @Query("DELETE FROM DiaryEntry WHERE id = :id") suspend fun deleteDiary(id: Long)
    @Query("SELECT * FROM DiaryEntry WHERE id = :id") suspend fun diary(id: Long): DiaryEntry?
    @Query("SELECT * FROM DiaryEntry WHERE at >= :since ORDER BY at") fun diarySince(since: Long): Flow<List<DiaryEntry>>

    @Query("SELECT * FROM EntryTheme") fun themes(): Flow<List<EntryTheme>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addThemes(themes: List<EntryTheme>)
    @Query("SELECT * FROM EntryTheme WHERE entryId = :entryId") suspend fun themesOf(entryId: Long): List<EntryTheme>
    @Upsert suspend fun upsert(theme: EntryTheme)
    @Query("DELETE FROM EntryTheme WHERE entryId = :entryId AND confirmed IS NULL") suspend fun dropOpenThemes(entryId: Long)

    /** Neue Vorschläge ersetzen offene alte. Beantwortete Themen bleiben, wie sie sind. Ist der Eintrag schon gelöscht, passiert nichts. */
    @Transaction suspend fun suggest(entryId: Long, labels: List<String>) {
        if (diary(entryId) == null) return
        dropOpenThemes(entryId)
        addThemes(labels.map { EntryTheme(entryId, it) })
    }

    suspend fun answer(entryId: Long, label: String, confirmed: Boolean) = upsert(EntryTheme(entryId, label, confirmed))

    @Upsert suspend fun upsert(card: EveningCard)
    @Query("SELECT * FROM EveningCard WHERE day = :day") suspend fun evening(day: Long): EveningCard?
    @Query("SELECT * FROM EveningCard ORDER BY day") fun evenings(): Flow<List<EveningCard>>

    @Upsert suspend fun upsert(analysis: ChainAnalysis)
    @Query("DELETE FROM ChainAnalysis WHERE checkInId = :checkInId") suspend fun deleteAnalysis(checkInId: Long)
    @Query("SELECT * FROM ChainAnalysis WHERE checkInId = :checkInId") suspend fun analysis(checkInId: Long): ChainAnalysis?
    @Query("SELECT * FROM ChainAnalysis ORDER BY at") fun analyses(): Flow<List<ChainAnalysis>>

    @Upsert suspend fun upsert(note: DayNote)
    @Query("SELECT * FROM DayNote WHERE day = :day") suspend fun dayNote(day: Long): DayNote?
    @Query("SELECT * FROM DayNote ORDER BY day") fun dayNotes(): Flow<List<DayNote>>

    @Upsert suspend fun upsert(item: BoxItem)
    @Query("SELECT * FROM BoxItem WHERE id = :id") suspend fun boxItem(id: String): BoxItem?
    @Query("SELECT * FROM BoxItem ORDER BY id") fun boxItems(): Flow<List<BoxItem>>

    @Upsert suspend fun upsert(setting: Setting)
    @Query("SELECT value FROM Setting WHERE name = :name") suspend fun setting(name: String): String?
    @Query("SELECT * FROM Setting") fun settings(): Flow<List<Setting>>
}

/**
 * Jede Änderung an den Tabellen braucht eine neue Version samt Migration, sonst startet die App nach
 * einem Update nicht mehr. Nie Tabellen neu anlegen lassen: Dabei gingen alle Einträge verloren.
 */
@Database(
    entities = [
        CheckIn::class, SkillRun::class, Reminder::class, Setting::class,
        DiaryEntry::class, EntryTheme::class, EveningCard::class, ChainAnalysis::class,
        DayNote::class, BoxItem::class,
    ],
    version = 4,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao
}
