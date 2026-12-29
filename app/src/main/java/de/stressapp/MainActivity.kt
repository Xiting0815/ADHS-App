package de.stressapp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.stressapp.reminder.Notifications
import de.stressapp.ui.App
import de.stressapp.ui.AppViewModel
import de.stressapp.ui.Screen
import de.stressapp.ui.StressTheme

class MainActivity : ComponentActivity() {
    private val vm by viewModels<AppViewModel> {
        val app = application as StressApp
        viewModelFactory { initializer { AppViewModel(app.db.dao(), app.alarms, app.clock) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // In der Übersicht der offenen Apps ist kein Inhalt zu sehen.
        setRecentsScreenshotEnabled(false)
        setContent { StressTheme { App(vm) } }
        if (savedInstanceState == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.refresh()
        Notifications.cancelAsk(this)
    }

    private fun handle(intent: Intent) {
        val run = intent.getLongExtra(Notifications.EXTRA_RUN, 0)
        // Eine laufende Übung wird nicht unterbrochen.
        if (run != 0L && vm.screen.value !is Screen.Player) vm.openAfter(run)
    }
}
