package de.stressapp

import android.app.Application
import de.stressapp.data.AppDatabase
import de.stressapp.data.EncryptedDb
import de.stressapp.llm.EntryReader
import de.stressapp.llm.GeminiNano
import de.stressapp.llm.OnDeviceDictation
import de.stressapp.reminder.AndroidAlarms
import de.stressapp.reminder.Notifications
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class StressApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val clock: Clock get() = Clock.systemDefaultZone()
    val db: AppDatabase by lazy { EncryptedDb.open(this) }
    val alarms by lazy { AndroidAlarms(this, db.dao()) }
    val reader by lazy { EntryReader(GeminiNano()) }
    val dictation by lazy { OnDeviceDictation() }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
    }
}
