package tech.mmarca.openvitals.features.planner.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import tech.mmarca.openvitals.core.reminders.RestorableScheduleActions

@AndroidEntryPoint
class FastingReminderBootReceiver : BroadcastReceiver() {
    @Inject lateinit var controller: FastingReminderController

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in RestorableScheduleActions) return
        controller.applyStoredConfig()
    }
}
