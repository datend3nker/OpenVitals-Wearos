package tech.mmarca.openvitals.features.planner.reminders

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import tech.mmarca.openvitals.MainActivity
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.reminders.hasNotificationPermission
import tech.mmarca.openvitals.features.planner.FastingEvent
import tech.mmarca.openvitals.features.planner.FastingEventKind
import tech.mmarca.openvitals.navigation.EXTRA_OPENVITALS_ROUTE
import tech.mmarca.openvitals.navigation.Screen

private const val ChannelId = "fasting_reminders"
internal const val FastingNotificationId = 4187
private const val RequestOpenApp = 4188

@Singleton
class FastingReminderNotificationService @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    @SuppressLint("MissingPermission")
    fun show(event: FastingEvent) {
        if (!hasNotificationPermission(context)) return
        createChannel()
        val (title, body) = when (event.kind) {
            FastingEventKind.GOAL_REACHED ->
                R.string.fasting_notification_goal_title to R.string.fasting_notification_goal_body
            FastingEventKind.EATING_OPENS ->
                R.string.fasting_notification_opens_title to R.string.fasting_notification_opens_body
            FastingEventKind.EATING_CLOSES ->
                R.string.fasting_notification_closes_title to R.string.fasting_notification_closes_body
            FastingEventKind.LOW_DAY ->
                R.string.fasting_notification_low_day_title to R.string.fasting_notification_low_day_body
        }
        val notification = NotificationCompat.Builder(context, ChannelId)
            .setSmallIcon(R.drawable.ic_stat_fasting_reminder)
            .setContentTitle(context.getString(title))
            .setContentText(context.getString(body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(body)))
            .setContentIntent(openAppPendingIntent())
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            // What someone eats is theirs: a locked screen shows only that there is a reminder.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        NotificationManagerCompat.from(context).notify(FastingNotificationId, notification)
    }

    fun cancel() = NotificationManagerCompat.from(context).cancel(FastingNotificationId)

    private fun openAppPendingIntent(): PendingIntent =
        PendingIntent.getActivity(
            context,
            RequestOpenApp,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPENVITALS_ROUTE, Screen.Planner.route)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun createChannel() {
        val channel = NotificationChannel(
            ChannelId,
            context.getString(R.string.fasting_notification_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
