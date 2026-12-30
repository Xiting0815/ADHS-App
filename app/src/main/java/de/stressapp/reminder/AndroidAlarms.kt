package de.stressapp.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import de.stressapp.data.AppDao
import de.stressapp.data.Reminder
import de.stressapp.domain.ReminderPlan
import de.stressapp.ui.Alarms
import java.time.ZonedDateTime

/** Von jeder Art ist immer nur die nächste Erinnerung gestellt. Klingelt sie, wird die übernächste geplant. */
class AndroidAlarms(private val context: Context, private val dao: AppDao) : Alarms {
    private val manager = context.getSystemService(AlarmManager::class.java)

    override suspend fun reschedule(plan: ReminderPlan) {
        val now = ZonedDateTime.now()
        val next = plan.next(now).toInstant().toEpochMilli()
        set(next, AlarmReceiver.pending(context, AlarmReceiver.ASK, next))
        set(plan.nextEvening(now).toInstant().toEpochMilli(), AlarmReceiver.pending(context, AlarmReceiver.EVENING))
        set(plan.nextReview(now).toInstant().toEpochMilli(), AlarmReceiver.pending(context, AlarmReceiver.REVIEW))
        dao.dropFutureReminders(now.toInstant().toEpochMilli())
        dao.upsert(Reminder(next))
    }

    override fun followUp(runId: Long, at: ZonedDateTime) =
        set(at.toInstant().toEpochMilli(), AlarmReceiver.pending(context, AlarmReceiver.FOLLOW_UP, runId))

    override fun cancelFollowUp(runId: Long) {
        manager.cancel(AlarmReceiver.pending(context, AlarmReceiver.FOLLOW_UP, runId))
        Notifications.cancelFollowUp(context)
    }

    fun snooze(at: ZonedDateTime) = set(at.toInstant().toEpochMilli(), AlarmReceiver.pending(context, AlarmReceiver.SNOOZED))

    override fun probe(at: ZonedDateTime) = set(at.toInstant().toEpochMilli(), AlarmReceiver.pending(context, AlarmReceiver.PROBE))

    private fun set(atMs: Long, operation: PendingIntent) =
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, operation)
}
