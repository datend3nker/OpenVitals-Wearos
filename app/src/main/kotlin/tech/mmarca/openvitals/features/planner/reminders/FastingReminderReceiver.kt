package tech.mmarca.openvitals.features.planner.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import java.time.Instant
import javax.inject.Inject
import tech.mmarca.openvitals.features.planner.FastingEventKind

@AndroidEntryPoint
class FastingReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var controller: FastingReminderController

    override fun onReceive(context: Context, intent: Intent) {
        val kind = FastingEventKind.entries
            .firstOrNull { it.name == intent.getStringExtra(ExtraEventKind) } ?: return
        controller.handleReminderAlarm(kind, Instant.ofEpochMilli(intent.getLongExtra(ExtraEventAt, 0L)))
    }
}
