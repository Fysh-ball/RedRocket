package site.fysh.redrocket.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.launch
import site.fysh.redrocket.EmergencyApp

/**
 * Restores Red Rocket's runtime state after a device reboot or an app update.
 *
 * EmergencyBroadcastReceiver and EmergencyNotificationListener are manifest-registered
 * and resume automatically when their respective system events arrive. This receiver's
 * job is to start the app process early so EmergencyApp.onCreate() runs (if it has not
 * already), which:
 *   - Restores SmsResponseReceiver's active listen window from SharedPreferences
 *   - Reinitializes ForceSendAbuseTracker state
 *   - Detects installed emergency alert packages
 *   - Resumes messages that were still unsent (EmergencyApp.resumeUnsent)
 *
 * The resume is repeated here because Android allows a service start from the background only
 * once this broadcast has been delivered, which can be after onCreate(). On Android 15+ a dataSync
 * service may start from BOOT_COMPLETED only if the app is exempt from battery optimization;
 * otherwise the user gets a notification that sends when tapped.
 *
 * Note: EmergencyApp.onCreate() runs only if the process was not already alive when
 * the receiver fires. On a soft reboot or process resurrection where the process
 * survived, onCreate() is not called again — but in that case, state is already loaded.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "com.htc.intent.action.QUICKBOOT_POWERON" &&
            action != "com.huawei.intent.action.QUICKBOOT_POWERON" &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Log.i("BootReceiver", "Started by $action - Red Rocket initialized and ready.")

        val app = context.applicationContext as? EmergencyApp ?: return
        val pendingResult = goAsync()
        app.appScope.launch {
            try {
                app.resumeUnsent()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
