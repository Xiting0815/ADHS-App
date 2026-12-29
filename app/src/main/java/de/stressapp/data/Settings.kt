package de.stressapp.data

import de.stressapp.domain.BoxCatalog
import de.stressapp.domain.ReminderPlan
import de.stressapp.domain.SkillCatalog
import java.time.LocalDate

data class Settings(
    val welcomed: Boolean = false,
    val intervalHours: Int = 2,
    val pausedOn: LocalDate? = null,
    val chain: List<String> = SkillCatalog.defaultChain,
    val person: String = "",
    val cautionsSeen: Set<String> = emptySet(),
    /** Stimme und Musik während der Übungen */
    val sound: Boolean = true,
    /** Die Einführung in die vier Bereiche wurde gezeigt. Version 1.0 hatte sie noch nicht. */
    val introduced: Boolean = false,
    /** Namen ausgeblendeter Muster */
    val muted: Set<String> = emptySet(),
    /** An diesem Tag fragt die App nur nach der Zahl. */
    val numberOnlyOn: LocalDate? = null,
    /** Angenommene Anpassung des berechneten Levels */
    val levelShift: Int = 0,
    /** Ab diesem Tag vergleicht die App Level und eigene Zahl, nach jeder Entscheidung von vorn. */
    val levelSince: LocalDate? = null,
) {
    val plan get() = ReminderPlan(intervalHours, pausedOn)

    fun toRows(): List<Setting> = listOf(
        Setting("welcomed", welcomed.toString()),
        Setting("intervalHours", intervalHours.toString()),
        Setting("pausedOn", pausedOn?.toString().orEmpty()),
        Setting("chain", chain.joinToString(",")),
        Setting("person", person),
        Setting("cautionsSeen", cautionsSeen.joinToString(",")),
        Setting("sound", sound.toString()),
        Setting("introduced", introduced.toString()),
        Setting("muted", muted.joinToString("|")),
        Setting("numberOnlyOn", numberOnlyOn?.toString().orEmpty()),
        Setting("levelShift", levelShift.toString()),
        Setting("levelSince", levelSince?.toString().orEmpty()),
    )

    companion object {
        fun from(rows: List<Setting>): Settings {
            val m = rows.associate { it.name to it.value }
            fun day(key: String) = m[key]?.takeIf(String::isNotEmpty)?.let(LocalDate::parse)
            fun list(key: String) = m[key]?.split(",")?.filter(String::isNotEmpty)
            val default = Settings()
            return Settings(
                welcomed = m["welcomed"].toBoolean(),
                intervalHours = m["intervalHours"]?.toIntOrNull() ?: default.intervalHours,
                pausedOn = day("pausedOn"),
                chain = list("chain")?.filter { id -> id == BoxCatalog.CHAIN_ID || SkillCatalog.all.any { it.id == id } }?.takeIf { it.isNotEmpty() } ?: default.chain,
                person = m["person"].orEmpty(),
                cautionsSeen = list("cautionsSeen").orEmpty().toSet(),
                sound = m["sound"]?.toBoolean() ?: default.sound,
                introduced = m["introduced"].toBoolean(),
                muted = m["muted"].orEmpty().split("|").filter(String::isNotEmpty).toSet(),
                numberOnlyOn = day("numberOnlyOn"),
                levelShift = m["levelShift"]?.toIntOrNull() ?: 0,
                levelSince = day("levelSince"),
            )
        }
    }
}
