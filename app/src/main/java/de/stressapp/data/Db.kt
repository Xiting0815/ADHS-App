package de.stressapp.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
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
data class Reminder(@PrimaryKey val plannedAt: Long, val firedAt: Long? = null)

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

    @Upsert suspend fun upsert(setting: Setting)
    @Query("SELECT * FROM Setting") fun settings(): Flow<List<Setting>>
}

@Database(entities = [CheckIn::class, SkillRun::class, Reminder::class, Setting::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao
}
