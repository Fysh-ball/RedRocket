package site.fysh.redrocket.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import site.fysh.redrocket.BuildConfig
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.R
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.service.EmergencySendingService
import site.fysh.redrocket.ui.MainActivity
import site.fysh.redrocket.util.ReadinessCheck

object NotificationHelper {

    private const val DEBUG_CHANNEL_ID = "debug_mode_channel"
    private const val DEBUG_NOTIFICATION_ID = 200
    private const val TEST_ALERT_NOTIFICATION_ID = 201

    fun builder(context: Context, channelId: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.logo_red))

    /**
     * An official test alert arrived and no one was texted. It proves that this phone receives
     * alerts, so say so, and say whether a real one would have been sent.
     */
    fun showTestAlertHeard(app: EmergencyApp, scenarios: List<Scenario>) {
        try {
            val debug = !BuildConfig.IS_PRODUCTION && app.isDebugModeEnabled
            val items = ReadinessCheck.evaluate(ReadinessReader.read(app), scenarios, debug)
            val text = "${ReadinessCheck.summary(items)}. No texts sent."
            val openApp = PendingIntent.getActivity(
                app, 5, Intent(app, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notif = builder(app, EmergencySendingService.CHANNEL_ID)
                .setContentTitle("Red Rocket heard the test alert")
                .setContentText(text)
                .setOnlyAlertOnce(true)  // the same test can arrive by radio and as a notification
                .setAutoCancel(true)
                .setContentIntent(openApp)
                .build()
            app.getSystemService(NotificationManager::class.java)?.notify(TEST_ALERT_NOTIFICATION_ID, notif)
        } catch (e: Exception) {
            Log.e("NotificationHelper", "Could not show the test alert notification", e)
        }
    }

    fun ensureDebugChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(DEBUG_CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                DEBUG_CHANNEL_ID,
                "Debug Mode Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies when debug mode is toggled on or off."
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun showDebugModeNotification(context: Context, enabled: Boolean) {
        ensureDebugChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        if (!enabled) {
            nm.cancel(DEBUG_NOTIFICATION_ID)
            return
        }

        val title = "Red Rocket: Debug Mode ON"
        val body = "Real SMS is disabled. Messages will NOT be sent to real recipients."

        val notif = builder(context, DEBUG_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .build()

        nm.notify(DEBUG_NOTIFICATION_ID, notif)
    }
}
