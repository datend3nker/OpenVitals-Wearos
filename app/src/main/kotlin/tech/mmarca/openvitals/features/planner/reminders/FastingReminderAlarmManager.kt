package tech.mmarca.openvitals.features.planner.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import tech.mmarca.openvitals.features.planner.FastingEvent

internal const val ExtraEventKind = "kind"
internal const val ExtraEventAt = "at"

@Singleton
class FastingReminderAlarmManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val alarmManager: AlarmManager
        get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun schedule(event: FastingEvent) {
        val intent = reminderIntent()
            .putExtra(ExtraEventKind, event.kind.name)
            .putExtra(ExtraEventAt, event.at.toEpochMilli())
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            RequestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, event.at.toEpochMilli(), pendingIntent)
    }

    fun cancel() {
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            RequestCode,
            reminderIntent(),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun reminderIntent() =
        Intent(context, FastingReminderReceiver::class.java).setAction(Action)

    private companion object {
        const val Action = "tech.mmarca.openvitals.action.FASTING_REMINDER"
        const val RequestCode = 4187
    }
}
