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
    val fix: ReadinessFix = ReadinessFix.NONE,
    /** Texts go out, but someone in a plan gets none. */
    val isUnfinished: Boolean = false
)

/** What the new look says in its big words. ALMOST: texts go out, but a plan is unfinished. */
enum class ReadyState { NOT_READY, ALMOST, SET }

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
        " Blocked? Open App info, tap the three dots, then \"Allow restricted settings\"."

    /** [isNewLook]: says plan, and calls a battery limit a reminder, since an alert can still send with it on. */
    fun evaluate(device: DeviceReadiness, scenarios: List<Scenario>, debugMode: Boolean, isNewLook: Boolean = false): List<ReadinessItem> {
        val hint = if (device.mayHaveRestrictedSettings) RESTRICTED_HINT else ""
        return buildList {
            if (debugMode) add(
                ReadinessItem("Debug mode", ReadinessLevel.NOT_READY,
                    "No real texts are sent.", ReadinessFix.APP_SETTINGS)
            )
            add(
                if (device.alertAccess) ReadinessItem("Alert detection", ReadinessLevel.OK, "")
                else ReadinessItem("Alert detection", ReadinessLevel.NOT_READY,
                    "Notification access is off.$hint", ReadinessFix.ALERT_ACCESS)
            )
            // The hint is long, so it is shown once
            add(smsItem(device, if (device.alertAccess) hint else ""))
            add(simItem(device, isNewLook))
            add(if (isNewLook) planItem(scenarios) else scenarioItem(scenarios))
            add(
                if (device.batteryExempt) ReadinessItem("Battery", ReadinessLevel.OK, "")
                else ReadinessItem("Battery", if (isNewLook) ReadinessLevel.CHECK else ReadinessLevel.NOT_READY,
                    if (isNewLook) heldBack(device.notificationsOn) else "Android may stop texts while the phone is locked.", ReadinessFix.BATTERY)
            )
            add(
                if (!device.pausedIfUnused) ReadinessItem("Unused app limits", ReadinessLevel.OK, "")
                else ReadinessItem("Unused app limits", ReadinessLevel.CHECK,
                    "Android may remove permissions. In App info, turn off the setting for unused apps.", ReadinessFix.APP_INFO)
            )
            add(
                if (device.notificationsOn) ReadinessItem("Notifications", ReadinessLevel.OK, "")
                else ReadinessItem("Notifications", ReadinessLevel.CHECK,
                    "You won't hear about failed texts or urgent replies.", ReadinessFix.NOTIFICATIONS)
            )
        }
    }

    private fun smsItem(device: DeviceReadiness, hint: String) = when {
        !device.canSendSms -> ReadinessItem("Text messages", ReadinessLevel.NOT_READY,
            "Not allowed to send texts.$hint", ReadinessFix.SMS_PERMISSION)
        !device.canReceiveSms -> ReadinessItem("Text messages", ReadinessLevel.CHECK,
            "Replies won't show up.$hint", ReadinessFix.SMS_PERMISSION)
        else -> ReadinessItem("Text messages", ReadinessLevel.OK, "")
    }

    /** A refused start leaves the texts in the queue, with a notification that sends them on a tap. */
    private fun heldBack(notificationsOn: Boolean) =
        "To save battery, Android can hold a text back${if (notificationsOn) " until you tap a notification" else ""}. " +
            "Allow background use to prevent this."

    private fun simItem(device: DeviceReadiness, isNewLook: Boolean): ReadinessItem {
        val simFix = if (isNewLook) ReadinessFix.SIM_SETTINGS else ReadinessFix.NONE
        fun notReady(detail: String, fix: ReadinessFix = simFix) =
            ReadinessItem("SIM card", ReadinessLevel.NOT_READY, detail, fix)
        return when {
            device.sim == SimStatus.UNSUPPORTED -> notReady("This device can't send texts.", ReadinessFix.NONE)
            // Before the SIM state: some phones switch the SIM off in airplane mode
            device.airplaneMode -> notReady("Airplane mode is on.", ReadinessFix.AIRPLANE_MODE)
            device.sim == SimStatus.MISSING -> notReady(if (isNewLook) "No SIM card found. Put one in, or turn on an eSIM." else "No SIM card found.")
            device.sim == SimStatus.LOCKED -> notReady("Locked. Enter its PIN.")
            device.sim == SimStatus.NOT_READY -> notReady("Not working yet. Wait, then check again.")
            device.noDefaultSmsSim -> ReadinessItem("SIM card", ReadinessLevel.CHECK,
                "Two SIMs, none chosen for texts.", ReadinessFix.SIM_SETTINGS)
            else -> ReadinessItem("SIM card", ReadinessLevel.OK, "")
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
            "Add a contact with a valid number, and a message.")
        if (sendable.isEmpty()) return ReadinessItem("Locked scenarios", ReadinessLevel.NOT_READY,
            "Locked, so won't send: ${quoted(complete.map { it.name })}.", ReadinessFix.SCENARIOS)

        val problems = buildList {
            val locked = complete - sendable.toSet()
            if (locked.isNotEmpty()) add("Locked, so won't send: ${quoted(locked.map { it.name })}.")
            val noMessage = scenarios.flatMap { s ->
                s.groups.filter { it.recipients.isNotEmpty() && it.message.isBlank() }.map { "${s.name} - ${it.name}" }
            }
            if (noMessage.isNotEmpty()) add("Contacts but no message: ${quoted(noMessage)}.")
            val badNumbers = scenarios.flatMap { it.allRecipients() }.filter { !it.isValid() }.map { it.name }.distinct()
            if (badNumbers.isNotEmpty()) add("Bad phone number: ${quoted(badNumbers)}.")
        }
        if (problems.isNotEmpty()) return item(ReadinessLevel.CHECK, problems.joinToString(" "))

        val contacts = sendable.flatMap { it.reachable() }.distinctBy { it.getNormalizedNumber() }.size
        return ReadinessItem("Contacts and messages", ReadinessLevel.OK,
            "${count(contacts, "contact")} in ${count(sendable.size, "scenario")}")
    }

    private fun planItem(plans: List<Scenario>): ReadinessItem {
        val sending = plans.count { it.canText() }
        val first = planToFix(plans)
        if (first == null && sending > 0) return ReadinessItem("Your plans", ReadinessLevel.OK, "${count(sending, "plan")} ready")
        val problems = (listOfNotNull(first) + plans.filter { it != first }).mapNotNull(::planProblem)
        return ReadinessItem(
            "Your plans", if (sending > 0) ReadinessLevel.CHECK else ReadinessLevel.NOT_READY,
            if (first == null) "Make a plan first." else problems.joinToString(" "), ReadinessFix.SCENARIOS,
            isUnfinished = sending > 0 && plans.any { !isFinished(it) }
        )
    }

    /** The headline for the whole check. */
    fun summary(items: List<ReadinessItem>): String {
        val notReady = items.count { it.level == ReadinessLevel.NOT_READY }
        val check = items.count { it.level == ReadinessLevel.CHECK }
        return when {
            notReady > 0 -> "Not ready: $notReady to fix"
            state(items) == ReadyState.ALMOST -> "Almost set, $check to check"
            check > 0 -> "Ready, $check to check"
            else -> "Ready"
        }
    }

    fun state(items: List<ReadinessItem>): ReadyState = when {
        worst(items) == ReadinessLevel.NOT_READY -> ReadyState.NOT_READY
        items.any { it.isUnfinished } -> ReadyState.ALMOST
        else -> ReadyState.SET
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
