package site.fysh.redrocket.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import android.telephony.ServiceState
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** Whether the phone can send a text right now, and when its signal returns. */
class PhoneSignal(private val context: Context) {

    private val telephony: TelephonyManager? = context.getSystemService(TelephonyManager::class.java)

    fun hasSignal(): Boolean = !airplaneMode() && simsUsedForTexts().any { !it.networkOperator.isNullOrEmpty() }

    /** Wi-Fi counts as ready: with Wi-Fi calling, texts go out without any signal. */
    fun radio(): OutageHold.Radio = when {
        hasSignal() || onWifi() -> OutageHold.Radio.READY
        airplaneMode() -> OutageHold.Radio.OFF
        else -> OutageHold.Radio.NO_SIGNAL
    }

    /** Emits each time the phone finds a network after having none. */
    val returns: Flow<Unit> = inService().distinctUntilChanged().drop(1).filter { it }.map { }

    private fun airplaneMode() =
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0

    private fun onWifi(): Boolean {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    private fun simsUsedForTexts(): List<TelephonyManager> {
        val sim = SubscriptionManager.getDefaultSmsSubscriptionId()
            .takeIf { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID }
            ?: SubscriptionManager.getDefaultDataSubscriptionId()
        val forTexts = if (sim == SubscriptionManager.INVALID_SUBSCRIPTION_ID) null
            else telephony?.createForSubscriptionId(sim)
        return listOfNotNull(telephony, forTexts)
    }

    private fun inService(): Flow<Boolean> {
        val phone = simsUsedForTexts().lastOrNull() ?: return emptyFlow()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) reportedService(phone) else polledSignal()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun reportedService(phone: TelephonyManager): Flow<Boolean> = callbackFlow<Boolean> {
        val callback = object : TelephonyCallback(), TelephonyCallback.ServiceStateListener {
            override fun onServiceStateChanged(serviceState: ServiceState) {
                trySend(serviceState.state == ServiceState.STATE_IN_SERVICE)
            }
        }
        phone.registerTelephonyCallback(context.mainExecutor, callback)
        awaitClose { phone.unregisterTelephonyCallback(callback) }
    }.catch { Log.e(TAG, "Could not listen for signal - retries keep their normal pace", it) }

    /** Older Android: stands still while the phone sleeps, so the retry alarm may come first. */
    private fun polledSignal(): Flow<Boolean> = flow {
        while (true) {
            emit(hasSignal())
            delay(POLL_MS)
        }
    }

    private companion object {
        const val TAG = "PhoneSignal"
        const val POLL_MS = 5_000L
    }
}
