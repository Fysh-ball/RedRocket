package site.fysh.redrocket.service

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.os.Process
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.model.AppDatabase
import site.fysh.redrocket.model.LogEntry

/** Makes real alerts fail and reads the log through the query the Dashboard uses. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FailedAlertLogTest {

    private lateinit var app: EmergencyApp

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication() as EmergencyApp
    }

    @After
    fun tearDown() {
        app.database.close()
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
    }

    @Test
    fun `failed cell broadcast is in the app log`() {
        breakAlertHistory()

        val action = "android.provider.Telephony.SMS_EMERGENCY_CB_RECEIVED"
        app.registerReceiver(EmergencyBroadcastReceiver(), IntentFilter(action), Context.RECEIVER_NOT_EXPORTED)
        app.sendBroadcast(Intent(action).putExtra("message", "Tornado warning. Take shelter now."))
        shadowOf(Looper.getMainLooper()).idle()

        assertFailureLogged("Cell broadcast", "past_alerts")
    }

    @Test
    fun `failed alert notification is in the app log`() {
        breakAlertHistory()

        connectedListener().onNotificationPosted(alertNotification(Notification().apply {
            extras.putCharSequence(Notification.EXTRA_TEXT, "Tornado warning. Take shelter now.")
        }))

        assertFailureLogged("Notification", "past_alerts")
    }

    @Test
    fun `unreadable alert notification is in the app log`() {
        connectedListener().onNotificationPosted(alertNotification(Notification().apply { extras = null }))

        assertFailureLogged("Notification", "NullPointerException")
    }

    private fun breakAlertHistory() =
        app.database.openHelper.writableDatabase.execSQL("DROP TABLE past_alerts")

    private fun connectedListener() =
        Robolectric.buildService(EmergencyNotificationListener::class.java).create().get()
            .also { it.onListenerConnected() }

    private fun alertNotification(notification: Notification) = StatusBarNotification(
        "com.android.cellbroadcastreceiver", "com.android.cellbroadcastreceiver",
        1, null, 0, 0, 0, notification, Process.myUserHandle(), 0L
    )

    private fun assertFailureLogged(source: String, cause: String) {
        val entry: LogEntry? = runBlocking {
            withTimeoutOrNull(10_000L) {
                app.database.logEntryDao().getRecentLogs()
                    .first { logs -> logs.any { it.eventType == "alert_failed" } }
                    .first { it.eventType == "alert_failed" }
            }
        }
        assertNotNull("no alert_failed entry in the app log", entry)
        assertTrue(entry!!.description, entry.description.startsWith(source))
        assertTrue(entry.description, entry.description.contains(cause))
    }
}
