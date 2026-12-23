package site.fysh.redrocket.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps the CPU awake while messages are being sent, and lets the phone sleep during the long
 * waits between retry passes. A foreground service alone does neither: with the screen off, a plain
 * delay() can stand still until something else wakes the phone.
 */
class SendWakeLock(private val context: Context) {
    companion object {
        private const val TAG = "SendWakeLock"
        private const val ACTION_WAKE = "site.fysh.redrocket.RETRY_WAKE"
        private const val REQUEST_WAKE = 4
        /** Safety net only: the lock is released when sending ends or a long wait starts. */
        private const val MAX_HOLD_MS = 60 * 60_000L
        /** Shorter waits stay awake: going to sleep and waking again would cost more than it saves. */
        private const val MIN_SLEEP_MS = 60_000L
    }

    private val lock: PowerManager.WakeLock? =
        context.getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RedRocket:Sending")
            ?.apply { setReferenceCounted(false) }

    fun acquire() {
        try {
            lock?.acquire(MAX_HOLD_MS)
        } catch (e: Exception) {
            Log.e(TAG, "Could not acquire wake lock - sending continues without it", e)
        }
    }

    fun release() {
        try {
            if (lock?.isHeld == true) lock.release()
        } catch (e: Exception) {
            Log.w(TAG, "Could not release wake lock", e)
        }
    }

    /**
     * Waits about [ms]. Long waits release the lock and set an alarm that wakes the phone. In deep
     * sleep Android may deliver that alarm several minutes late.
     */
    suspend fun sleep(ms: Long) {
        if (ms < MIN_SLEEP_MS) {
            delay(ms)
            return
        }
        val woken = CompletableDeferred<Unit>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                acquire()  // the alarm only keeps the phone awake until onReceive returns
                woken.complete(Unit)
            }
        }
        val alarms = context.getSystemService(AlarmManager::class.java)
        val wake = PendingIntent.getBroadcast(
            context, REQUEST_WAKE,
            Intent(ACTION_WAKE).setPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        var registered = false
        try {
            ContextCompat.registerReceiver(
                context, receiver, IntentFilter(ACTION_WAKE), ContextCompat.RECEIVER_NOT_EXPORTED
            )
            registered = true
            if (alarms != null) {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + ms, wake)
                release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not set the wake-up alarm - staying awake instead", e)
        }
        try {
            withTimeoutOrNull(ms) { woken.await() }
        } finally {
            acquire()
            alarms?.cancel(wake)
            if (registered) context.unregisterReceiver(receiver)
        }
    }
}
