package site.fysh.redrocket.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import site.fysh.redrocket.util.DeviceReadiness
import site.fysh.redrocket.util.ReadinessCheck
import site.fysh.redrocket.util.SimStatus

/** Reads the phone's current state for [ReadinessCheck]. Needs no permission of its own. */
object ReadinessReader {
    private const val TAG = "ReadinessReader"

    fun read(context: Context): DeviceReadiness {
        fun granted(permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        val simStates = simStates(context)
        return DeviceReadiness(
            alertAccess = PermissionUtils.isNotificationServiceEnabled(context),
            canSendSms = granted(Manifest.permission.SEND_SMS),
            canReceiveSms = granted(Manifest.permission.RECEIVE_SMS),
            sim = if (simStates == null) SimStatus.UNSUPPORTED else ReadinessCheck.simStatus(simStates),
            noDefaultSmsSim = simStates.orEmpty().count { it == TelephonyManager.SIM_STATE_READY } > 1 &&
                SubscriptionManager.getDefaultSmsSubscriptionId() == SubscriptionManager.INVALID_SUBSCRIPTION_ID,
            airplaneMode = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0,
            batteryExempt = context.getSystemService(PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(context.packageName) == true,
            pausedIfUnused = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                !context.packageManager.isAutoRevokeWhitelisted,
            notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            mayHaveRestrictedSettings = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        )
    }

    /** The state of each SIM slot, or null on a device without a phone radio. */
    private fun simStates(context: Context): List<Int>? {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return null
        val telephony = context.getSystemService(TelephonyManager::class.java) ?: return null
        return try {
            val slots = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) telephony.activeModemCount
                else @Suppress("DEPRECATION") telephony.phoneCount
            (0 until slots).map { telephony.getSimState(it) }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read SIM state: ${e.message}")
            emptyList()
        }
    }
}
