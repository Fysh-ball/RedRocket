package site.fysh.redrocket.util

import android.telephony.TelephonyManager
import site.fysh.redrocket.model.Scenario

/** NOT_READY: an alert would send nothing, or might not. CHECK: it would send, but something is worth fixing. */
enum class ReadinessLevel { OK, CHECK, NOT_READY }

/** What the button on an item does. NONE = nothing the app can open for the user. */
enum class ReadinessFix {
    NONE, ALERT_ACCESS, SMS_PERMISSION, AIRPLANE_MODE, SIM_SETTINGS, BATTERY, APP_INFO, NOTIFICATIONS, SCENARIOS, APP_SETTINGS
}

data class ReadinessItem(
    val title: String,
    val level: ReadinessLevel,
    val detail: String,
    val fix: ReadinessFix = ReadinessFix.NONE
)

enum class SimStatus { READY, LOCKED, MISSING, NOT_READY, UNSUPPORTED }

/** Everything the check needs to know about the phone. Read by `ReadinessReader`. */
data class DeviceReadiness(
    val alertAccess: Boolean,
    val canSendSms: Boolean,
    val canReceiveSms: Boolean,
    val sim: SimStatus,
    /** More than one working SIM and none chosen for texts. */
    val noDefaultSmsSim: Boolean,
    val airplaneMode: Boolean,
    val batteryExempt: Boolean,
    /** Android 11+: permissions are removed when the app is not opened for months. */
    val pausedIfUnused: Boolean,
    val notificationsOn: Boolean,
    /** Android 13+ blocks some settings for apps installed from a downloaded file. */
    val mayHaveRestrictedSettings: Boolean
)

/** Decides what the readiness screen shows. No Android calls, so it can be unit tested. */
object ReadinessCheck {

    private const val RESTRICTED_HINT =
        " If Android calls this a restricted setting: open App info, tap the three dots, then \"Allow restricted settings\"."

    fun evaluate(device: DeviceReadiness, scenarios: List<Scenario>, debugMode: Boolean): List<ReadinessItem> {
        val hint = if (device.mayHaveRestrictedSettings) RESTRICTED_HINT else ""
        return buildList {
            if (debugMode) add(
                ReadinessItem("Debug mode", ReadinessLevel.NOT_READY,
                    "Debug mode is on, so no real texts are sent. Turn it off in Settings.", ReadinessFix.APP_SETTINGS)
            )
            add(
                if (device.alertAccess) ReadinessItem("Alert detection", ReadinessLevel.OK, "Red Rocket can see emergency alerts.")
                else ReadinessItem("Alert detection", ReadinessLevel.NOT_READY,
                    "Red Rocket can't see emergency alerts. Turn on Notification Access.$hint", ReadinessFix.ALERT_ACCESS)
            )
            add(smsItem(device, hint))
            add(simItem(device))
            add(scenarioItem(scenarios))
            add(
                if (device.batteryExempt) ReadinessItem("Battery", ReadinessLevel.OK, "Red Rocket may send while the phone is locked or idle.")
                else ReadinessItem("Battery", ReadinessLevel.NOT_READY,
                    "Battery optimization can stop texts while the phone is locked, and after a restart.", ReadinessFix.BATTERY)
            )
            add(
                if (!device.pausedIfUnused) ReadinessItem("Unused app limits", ReadinessLevel.OK, "Android keeps Red Rocket's permissions.")
                else ReadinessItem("Unused app limits", ReadinessLevel.CHECK,
                    "Android can remove Red Rocket's permissions if you don't open it for a few months. " +
                        "In App info, turn off the setting for unused apps.", ReadinessFix.APP_INFO)
            )
            add(
                if (device.notificationsOn) ReadinessItem("Notifications", ReadinessLevel.OK, "Red Rocket can tell you when texts fail or replies arrive.")
                else ReadinessItem("Notifications", ReadinessLevel.CHECK,
                    "You won't be told if texts fail to send or an urgent reply arrives.", ReadinessFix.NOTIFICATIONS)
            )
        }
    }

    private fun smsItem(device: DeviceReadiness, hint: String) = when {
        !device.canSendSms -> ReadinessItem("Text messages", ReadinessLevel.NOT_READY,
            "Red Rocket isn't allowed to send texts.$hint", ReadinessFix.SMS_PERMISSION)
        !device.canReceiveSms -> ReadinessItem("Text messages", ReadinessLevel.CHECK,
            "Texts can be sent, but replies from your contacts won't show up.$hint", ReadinessFix.SMS_PERMISSION)
        else -> ReadinessItem("Text messages", ReadinessLevel.OK, "Red Rocket can send texts and read replies.")
    }

    private fun simItem(device: DeviceReadiness): ReadinessItem {
        fun notReady(detail: String, fix: ReadinessFix = ReadinessFix.NONE) =
            ReadinessItem("SIM card", ReadinessLevel.NOT_READY, detail, fix)
        return when {
            device.sim == SimStatus.UNSUPPORTED -> notReady("This device can't send texts.")
            // Before the SIM state: some phones switch the SIM off in airplane mode
            device.airplaneMode -> notReady("Airplane mode is on, so texts may not go out.", ReadinessFix.AIRPLANE_MODE)
            device.sim == SimStatus.MISSING -> notReady("No SIM card found. Texts need one.")
            device.sim == SimStatus.LOCKED -> notReady("The SIM card is locked. Unlock it with its PIN.")
            device.sim == SimStatus.NOT_READY -> notReady("The SIM card isn't working yet. Wait a moment, then tap Check again.")
            device.noDefaultSmsSim -> ReadinessItem("SIM card", ReadinessLevel.CHECK,
                "You have two SIMs and haven't chosen one for texts. Red Rocket will pick one. " +
                    "Choose a SIM for texts in your phone's SIM settings to decide yourself.", ReadinessFix.SIM_SETTINGS)
            else -> ReadinessItem("SIM card", ReadinessLevel.OK, "The SIM card is working.")
        }
    }

    private fun scenarioItem(scenarios: List<Scenario>): ReadinessItem {
        fun item(level: ReadinessLevel, detail: String) =
            ReadinessItem("Contacts and messages", level, detail, ReadinessFix.SCENARIOS)

        // The queue drops numbers that fail Recipient.isValid(), so such a contact is never texted
        fun Scenario.reachable() = groups.filter { it.message.isNotBlank() }.flatMap { it.recipients }.filter { it.isValid() }
        val complete = scenarios.filter { it.isValid() && it.reachable().isNotEmpty() }
        val sendable = complete.filter { !it.isLocked }

        if (complete.isEmpty()) return item(ReadinessLevel.NOT_READY,
            "No scenario is finished. Add at least one contact with a valid number, and a message.")
        if (sendable.isEmpty()) return item(ReadinessLevel.NOT_READY,
            "${quoted(complete.map { it.name })} can't send because ${if (complete.size == 1) "it is" else "they are"} locked. " +
                "Reset the lock to be ready for the next alert.")

        val problems = buildList {
            val locked = complete - sendable.toSet()
            if (locked.isNotEmpty()) add("Locked, so won't send: ${quoted(locked.map { it.name })}.")
            val noMessage = scenarios.flatMap { s ->
                s.groups.filter { it.recipients.isNotEmpty() && it.message.isBlank() }.map { "${s.name} - ${it.name}" }
            }
            if (noMessage.isNotEmpty()) add("Contacts but no message: ${quoted(noMessage)}.")
            val badNumbers = scenarios.flatMap { it.allRecipients() }.filter { !it.isValid() }.map { it.name }.distinct()
            if (badNumbers.isNotEmpty()) add("Phone number can't be used: ${quoted(badNumbers)}.")
        }
        if (problems.isNotEmpty()) return item(ReadinessLevel.CHECK, problems.joinToString(" "))

        val contacts = sendable.flatMap { it.reachable() }.distinctBy { it.getNormalizedNumber() }.size
        return ReadinessItem("Contacts and messages", ReadinessLevel.OK,
            "${count(contacts, "contact")} in ${count(sendable.size, "scenario")} ready to text.")
    }

    /** [summary] in a few characters, for the button next to the Alert System title. */
    fun shortSummary(items: List<ReadinessItem>): String = when (val worst = worst(items)) {
        ReadinessLevel.OK -> "Ready"
        else -> "${items.count { it.level == worst }} to ${if (worst == ReadinessLevel.NOT_READY) "fix" else "check"}"
    }

    /** The headline for the whole check. */
    fun summary(items: List<ReadinessItem>): String {
        val notReady = items.count { it.level == ReadinessLevel.NOT_READY }
        val check = items.count { it.level == ReadinessLevel.CHECK }
        return when {
            notReady > 0 -> "Not ready: $notReady to fix"
            check > 0 -> "Ready, $check to check"
            else -> "Ready"
        }
    }

    fun worst(items: List<ReadinessItem>): ReadinessLevel = items.maxOfOrNull { it.level } ?: ReadinessLevel.OK

    /** One working SIM is enough. [states] holds TelephonyManager.SIM_STATE_* for each slot. */
    fun simStatus(states: List<Int>): SimStatus = when {
        states.any { it == TelephonyManager.SIM_STATE_READY } -> SimStatus.READY
        states.any {
            it == TelephonyManager.SIM_STATE_PIN_REQUIRED || it == TelephonyManager.SIM_STATE_PUK_REQUIRED
        } -> SimStatus.LOCKED
        states.isNotEmpty() && states.all { it == TelephonyManager.SIM_STATE_ABSENT } -> SimStatus.MISSING
        else -> SimStatus.NOT_READY
    }

    private fun quoted(names: List<String>): String {
        val shown = names.take(3).joinToString(", ") { "\"$it\"" }
        return if (names.size > 3) "$shown and ${names.size - 3} more" else shown
    }

    private fun count(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"
}
