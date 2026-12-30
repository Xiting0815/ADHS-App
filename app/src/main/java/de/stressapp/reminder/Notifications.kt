package de.stressapp.reminder

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import de.stressapp.MainActivity
import de.stressapp.R
import de.stressapp.domain.Delivery
import kotlinx.coroutines.delay

/** Auf dem Sperrbildschirm steht nur neutraler Text, nie Stress, Stimmung oder ein Skill. */
object Notifications {
    const val EXTRA_ASK = "frage"
    const val EXTRA_RUN = "run"
    const val EXTRA_EVENING = "abend"
    const val EXTRA_WEEK = "woche"
    private const val CHANNEL_ASK = "abfrage"
    private const val CHANNEL_FOLLOW_UP = "nachfrage"
    private const val CHANNEL_REVIEW = "rueckblick"
    private const val ID_ASK = 1
    private const val ID_FOLLOW_UP = 2
    private const val ID_EVENING = 3
    private const val ID_REVIEW = 4
    private const val ID_PROBE = 5
    private const val HOUR_MS = 60 * 60_000L

    fun createChannels(context: Context) = manager(context).createNotificationChannels(
        listOf(
            NotificationChannel(CHANNEL_ASK, "Fragen über den Tag", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Fragt zu festen Zeiten zwischen 8 und 18 Uhr." },
            NotificationChannel(CHANNEL_FOLLOW_UP, "Nachfrage nach einer Übung", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Fragt zehn Minuten nach einer Übung noch einmal." },
            NotificationChannel(CHANNEL_REVIEW, "Abendkarte und Wochenrückblick", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Meldet sich abends um 19:30 Uhr und sonntags um 18 Uhr." },
        ),
    )

    fun allowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** @param timeoutMs danach verschwindet die Frage von selbst, damit sich nichts anstaut */
    fun ask(context: Context, timeoutMs: Long, canSnooze: Boolean) {
        val builder = base(context, CHANNEL_ASK, open(context, 0) { putExtra(EXTRA_ASK, true) }).setTimeoutAfter(timeoutMs)
        if (canSnooze) builder.addAction(0, "In 30 Minuten", AlarmReceiver.pending(context, AlarmReceiver.SNOOZE))
        builder.addAction(0, "Überspringen", AlarmReceiver.pending(context, AlarmReceiver.SKIP))
        post(context, ID_ASK, builder.build())
    }

    /** Fragt das Handy, ob die Frage wirklich in der Benachrichtigungsleiste steht. */
    suspend fun askOutcome(context: Context): Delivery {
        val manager = manager(context)
        repeat(10) {
            if (manager.activeNotifications.any { it.id == ID_ASK }) return when {
                manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL -> Delivery.DND
                manager.getNotificationChannel(CHANNEL_ASK).importance < NotificationManager.IMPORTANCE_DEFAULT -> Delivery.SILENT
                else -> Delivery.SHOWN
            }
            delay(200)
        }
        return Delivery.BLOCKED
    }

    /** Seit wann eine Frage in der Leiste wartet, oder null. */
    fun askedAt(context: Context): Long? = manager(context).activeNotifications.firstOrNull { it.id == ID_ASK }?.postTime

    /** Gleicher Kanal wie eine echte Frage, also auch gleicher Ton. */
    fun probe(context: Context) = post(
        context, ID_PROBE,
        base(context, CHANNEL_ASK, open(context, 4)).setContentTitle("Probe angekommen").setContentText("So meldet sich die App bei dir.").setTimeoutAfter(HOUR_MS).build(),
    )

    fun followUp(context: Context, runId: Long) =
        post(context, ID_FOLLOW_UP, base(context, CHANNEL_FOLLOW_UP, open(context, 1) { putExtra(EXTRA_RUN, runId) }).setTimeoutAfter(3 * HOUR_MS).build())

    fun evening(context: Context) =
        post(context, ID_EVENING, base(context, CHANNEL_REVIEW, open(context, 2) { putExtra(EXTRA_EVENING, true) }).setTimeoutAfter(3 * HOUR_MS).build())

    fun review(context: Context) = post(
        context, ID_REVIEW,
        base(context, CHANNEL_REVIEW, open(context, 3) { putExtra(EXTRA_WEEK, true) }).setContentTitle("Dein Rückblick ist da").setContentText("Tippen zum Ansehen").setTimeoutAfter(24 * HOUR_MS).build(),
    )

    /** Ist die App offen, steht dort alles, was gerade ansteht. */
    fun cancelQuestions(context: Context) = listOf(ID_ASK, ID_EVENING, ID_REVIEW, ID_PROBE).forEach(manager(context)::cancel)

    fun cancelAsk(context: Context) = manager(context).cancel(ID_ASK)
    fun cancelFollowUp(context: Context) = manager(context).cancel(ID_FOLLOW_UP)

    /** @param code je Ziel eine eigene Zahl, sonst überschreibt Android die Ziele gegenseitig */
    private fun open(context: Context, code: Int, extra: Intent.() -> Unit = {}): PendingIntent = PendingIntent.getActivity(
        context, code, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).apply(extra), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun base(context: Context, channel: String, open: PendingIntent) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Kurze Frage an dich")
            .setContentText("Tippen zum Antworten")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(open)

    private fun post(context: Context, id: Int, notification: Notification) {
        if (allowed(context)) manager(context).notify(id, notification)
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
}
