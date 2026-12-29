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

/** Auf dem Sperrbildschirm steht nur neutraler Text, nie Stress, Stimmung oder ein Skill. */
object Notifications {
    const val EXTRA_RUN = "run"
    private const val CHANNEL_ASK = "abfrage"
    private const val CHANNEL_FOLLOW_UP = "nachfrage"
    private const val ID_ASK = 1
    private const val ID_FOLLOW_UP = 2

    fun createChannels(context: Context) = manager(context).createNotificationChannels(
        listOf(
            NotificationChannel(CHANNEL_ASK, "Fragen über den Tag", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Fragt zu festen Zeiten zwischen 8 und 18 Uhr." },
            NotificationChannel(CHANNEL_FOLLOW_UP, "Nachfrage nach einer Übung", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Fragt zehn Minuten nach einer Übung noch einmal." },
        ),
    )

    fun allowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** @param timeoutMs danach verschwindet die Frage von selbst, damit sich nichts anstaut */
    fun ask(context: Context, timeoutMs: Long, canSnooze: Boolean) {
        val builder = base(context, CHANNEL_ASK, null).setTimeoutAfter(timeoutMs)
        if (canSnooze) builder.addAction(0, "In 30 Minuten", AlarmReceiver.pending(context, AlarmReceiver.SNOOZE))
        builder.addAction(0, "Überspringen", AlarmReceiver.pending(context, AlarmReceiver.SKIP))
        post(context, ID_ASK, builder.build())
    }

    fun followUp(context: Context, runId: Long) =
        post(context, ID_FOLLOW_UP, base(context, CHANNEL_FOLLOW_UP, runId).setTimeoutAfter(3 * 60 * 60_000L).build())

    fun cancelAsk(context: Context) = manager(context).cancel(ID_ASK)
    fun cancelFollowUp(context: Context) = manager(context).cancel(ID_FOLLOW_UP)

    private fun base(context: Context, channel: String, runId: Long?): NotificationCompat.Builder {
        val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (runId != null) open.putExtra(EXTRA_RUN, runId)
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Kurze Frage an dich")
            .setContentText("Tippen zum Antworten")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, if (runId == null) 0 else 1, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }

    private fun post(context: Context, id: Int, notification: Notification) {
        if (allowed(context)) manager(context).notify(id, notification)
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
}
