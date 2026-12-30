package de.stressapp.reminder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.stressapp.StressApp
import de.stressapp.data.Reminder
import de.stressapp.data.Settings
import de.stressapp.domain.Delivery
import de.stressapp.domain.ReminderPlan
import de.stressapp.domain.justAnswered
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Alles, was der Wecker oder ein Knopf in der Benachrichtigung auslöst. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = background(context) { app ->
        val value = intent.getLongExtra(VALUE, 0)
        val now = ZonedDateTime.now()
        val plan = plan(app)
        when (intent.action) {
            ASK -> {
                // Zuerst die nächste Frage planen, damit ein Fehler danach die Kette nicht abreißt.
                app.alarms.reschedule(plan)
                app.db.dao().upsert(Reminder(value, now.toInstant().toEpochMilli()))
                val outcome = when {
                    answered(app, now) -> Delivery.ANSWERED
                    ask(context, plan, now) -> Notifications.askOutcome(context)
                    else -> Delivery.PAUSED
                }
                app.db.dao().upsert(Reminder(value, now.toInstant().toEpochMilli(), outcome.name))
            }
            SNOOZED -> if (!answered(app, now)) ask(context, plan, now)
            PROBE -> Notifications.probe(context)
            FOLLOW_UP -> if (app.db.dao().run(value)?.askAt != null && !ReminderPlan.isQuiet(now)) Notifications.followUp(context, value)
            SNOOZE -> {
                Notifications.cancelAsk(context)
                plan.snooze(now)?.let(app.alarms::snooze)
            }
            EVENING -> {
                app.alarms.reschedule(plan)
                if (mayAsk(plan, now) && app.db.dao().evening(now.toLocalDate().toEpochDay()) == null) Notifications.evening(context)
            }
            REVIEW -> {
                app.alarms.reschedule(plan)
                if (mayAsk(plan, now) && app.db.dao().lastCheckIn() != null) Notifications.review(context)
            }
            SKIP -> Notifications.cancelAsk(context)
        }
    }

    private suspend fun answered(app: StressApp, now: ZonedDateTime) = justAnswered(app.db.dao().lastCheckIn()?.at, now.toInstant().toEpochMilli())

    private fun mayAsk(plan: ReminderPlan, now: ZonedDateTime) = !ReminderPlan.isQuiet(now) && plan.pausedOn != now.toLocalDate()

    private fun ask(context: Context, plan: ReminderPlan, now: ZonedDateTime): Boolean {
        if (!mayAsk(plan, now)) return false
        val evening = now.toLocalDate().atTime(20, 0).atZone(now.zone)
        val end = minOf(plan.next(now), evening)
        Notifications.ask(context, Duration.between(now, end).toMillis(), plan.snooze(now) != null)
        return true
    }

    companion object {
        const val ASK = "de.stressapp.ASK"
        const val SNOOZED = "de.stressapp.SNOOZED"
        const val FOLLOW_UP = "de.stressapp.FOLLOW_UP"
        const val SNOOZE = "de.stressapp.SNOOZE"
        const val SKIP = "de.stressapp.SKIP"
        const val EVENING = "de.stressapp.EVENING"
        const val REVIEW = "de.stressapp.REVIEW"
        const val PROBE = "de.stressapp.PROBE"
        private const val VALUE = "value"

        /** Gleiche Aktion = gleicher Wecker: ein neuer ersetzt den alten. */
        fun pending(context: Context, action: String, value: Long = 0): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, AlarmReceiver::class.java).setAction(action).putExtra(VALUE, value),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/** Android löscht Wecker beim Neustart. Auch nach Update, Zeitumstellung und Reise neu planen. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = background(context) { app ->
        if (Settings.from(app.db.dao().settings().first()).welcomed) app.alarms.reschedule(plan(app))
    }
}

private suspend fun plan(app: StressApp) = Settings.from(app.db.dao().settings().first()).plan

private fun BroadcastReceiver.background(context: Context, work: suspend (StressApp) -> Unit) {
    val app = context.applicationContext as StressApp
    val result = goAsync()
    app.scope.launch { try { work(app) } finally { result.finish() } }
}
