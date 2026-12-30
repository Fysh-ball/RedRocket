package site.fysh.redrocket.service

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Process
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.runBlocking
import org.robolectric.Robolectric
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.TestPhone

private const val CELL_BROADCAST = "android.provider.Telephony.SMS_EMERGENCY_CB_RECEIVED"

/** Real alerts as the phone delivers them, and the texts they queue. */
internal class AlertTestPhone(private val app: EmergencyApp) {
    private val listener by lazy {
        Robolectric.buildService(EmergencyNotificationListener::class.java).create().get().apply { onListenerConnected() }
    }

    init {
        app.registerReceiver(EmergencyBroadcastReceiver(), IntentFilter(CELL_BROADCAST), Context.RECEIVER_NOT_EXPORTED)
    }

    fun cellBroadcast(text: String) {
        app.sendBroadcast(Intent(CELL_BROADCAST).putExtra("message", text))
        TestPhone.settle()
    }

    fun alertNotification(text: String) {
        val notification = Notification().apply { extras.putCharSequence(Notification.EXTRA_TEXT, text) }
        listener.onNotificationPosted(StatusBarNotification(
            "com.android.cellbroadcastreceiver", "com.android.cellbroadcastreceiver",
            1, null, 0, 0, 0, notification, Process.myUserHandle(), 0L
        ))
        TestPhone.settle()
    }

    fun queuedTexts(): List<String> = runBlocking { app.database.pendingMessageDao().getPending().map { it.message.substringBefore("\n") } }

    /** Long enough for an alert to have queued its texts, so an empty queue means nothing was sent. */
    fun waitForNothing(settle: () -> Unit) = repeat(30) { settle() }
}
