package site.fysh.redrocket.ui.look3

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.model.BlockPhrase
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.PastAlert
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.ResponseRecord
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.queue.QueuedText
import site.fysh.redrocket.queue.TextState
import site.fysh.redrocket.service.BatteryAdvice
import site.fysh.redrocket.service.EmergencySendingService
import site.fysh.redrocket.service.SmsResponseReceiver
import site.fysh.redrocket.ui.MainActivity
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.SendReach
import site.fysh.redrocket.ui.StatusIndicators
import site.fysh.redrocket.ui.openSendingIntent
import site.fysh.redrocket.ui.startingStopPhrases
import site.fysh.redrocket.utils.AppSettings
import site.fysh.redrocket.utils.PermissionUtils
import site.fysh.redrocket.utils.dataStore

private const val WAIT_MS = 15_000L
private const val DRAW_MS = 900L
private const val MINUTE = 60_000L
private const val DAY = 24 * 60 * MINUTE
private const val ALERT = "Tornado warning until 5:30 PM. Take shelter now."
private const val MESSAGE = "Tornado warning here. We’re going to the basement. Stay inside and text me back."

private val MOM = Recipient("Mom", "+1 555 010 0101")
private val DAD = Recipient("Dad", "+1 555 010 0102")
private val SISTER = Recipient("Sister", "+1 555 010 0103")
private val GRANDPA = Recipient("Grandpa", "+1 555 010 0104")
private val NEIGHBOR = Recipient("Neighbor", "+1 555 010 0105")
private val FAMILY = listOf(MOM, DAD, SISTER, GRANDPA, NEIGHBOR)

/** Walks the new look like a person and saves a picture of every page. It never touches the slider, so nothing is sent. */
@RunWith(AndroidJUnit4::class)
class Look3PicturesTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as EmergencyApp
    private val pictures = File(app.getExternalFilesDir(null), "pictures").apply { mkdirs() }
    private val listener = "${app.packageName}/site.fysh.redrocket.service.EmergencyNotificationListener"
    private lateinit var mode: String

    @Before
    fun allowEverythingButBattery() {
        listOf(
            Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS,
            Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CONTACTS
        ).forEach { instrumentation.uiAutomation.grantRuntimePermission(app.packageName, it) }
        setAlertAccess(true)
        shell("cmd deviceidle whitelist -${app.packageName}")
        shell("appops set ${app.packageName} AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore")
    }

    @Test
    fun lightPages() = walk("light", "LIGHT")

    @Test
    fun darkPages() = walk("dark", "NIGHT")

    private fun walk(name: String, theme: String) {
        mode = name
        startFresh(theme)
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            firstStart()
            questions()
            finish()
            tip()
            home()
            problem(activity)
            setup()
            sending()
            history()
            sent()
            settings()
            classicAndBack()
            samples(activity)
        }
    }

    private fun firstStart() {
        see("IMPORTANT: PLEASE READ", "accept no liability", "I agree")
        picture("agree")
        tap("I agree")
        see("Red Rocket", "Texts your people when an emergency alert arrives.", "About", "FAQ", "Disclaimer")
        picture("welcome")
        tap("Next")
        see("Allow access", "Read alerts", "Send and receive texts", "Run in the background", "Show notifications", "Contacts")
        picture("access")
        shell("cmd deviceidle whitelist +${app.packageName}")
        tap("Next")
        see("Make your plan", "If an alert says these words", "With this message", "Skip")
        picture("ready")
        tap("Make a plan")
    }

    private fun questions() {
        see("Step 1 of 4", "If an alert says", "More kinds")
        tap("Tornado")
        see("tornado warning", "tornado emergency", "tornado spotted")
        picture("if")
        tap("Next")
        see("Step 2 of 4", "Unless it also says", "this is a test", "What is always ignored?")
        picture("unless")
        tap("Next")
        see("Step 3 of 4", "Then text these people", "Add someone else")
        FAMILY.forEach { tap(it.name) }
        picture("then")
        tap("Next")
        see("Step 4 of 4", "They all get this same text.")
        find(hasContentDescription("Your message")).performTextInput(MESSAGE)
        Espresso.closeSoftKeyboard()
        picture("message")
        tap("Next")
        see("Check your plan", "Tornado", MESSAGE, "Nothing is sent.")
        picture("review")
        tap("Finish setup")
    }

    private fun finish() {
        see(
            "You’re set", "Setup is finished.", "your phone texts Mom, Dad and 3 more:", MESSAGE,
            "You can close the app. Your phone keeps watching."
        )
        picture("finish")
        tap("Done")
    }

    private fun tip() {
        see("See replies", "After a text goes out, tap Messages to see who is safe.", "Got it")
        runBlocking { app.database.scenarioDao().run { deleteScenario(named("Family list")) } }
        picture("tip")
        tap("Got it")
    }

    private fun home() {
        runBlocking {
            app.database.scenarioDao().run {
                val tornado = named("Tornado")
                insertScenario(tornado.copy(groups = tornado.groups.map { it.copy(name = "Family") }))
                insertScenario(plan("Flood", 2, listOf(MOM, DAD, GRANDPA)))
                insertScenario(plan("Work crew", 3, listOf(
                    Recipient("Foreman", "+1 555 010 0106"), Recipient("Night shift", "+1 555 010 0107")
                )))
            }
        }
        see("7 people get your text", "You’re set", "Watching for alerts", "All checks passed", "Tornado", "Flood", "Work crew", "Texts 7 people in 3 plans")
        picture("home")
    }

    private fun problem(activity: ActivityScenario<MainActivity>) {
        setAlertAccess(false)
        reopen(activity)
        see("Not watching", "Notification access is off. An alert would send nothing.", "Turn on access", "See all checks")
        picture("problem")
        setAlertAccess(true)
        reopen(activity)
        see("Watching for alerts")
    }

    private fun setup() {
        tap("5 people")
        see("When this alert comes in", "tornado warning", "Your phone sends this", MESSAGE, "To Family", "Neighbor", "Done")
        picture("setup")
        tapDescription("Back")
        see("7 people get your text")
    }

    /** Fills the queue without the service that empties it, so no text leaves the phone. */
    private fun sending() {
        val queue = app.queueManager
        val grandpa = runBlocking {
            queue.enqueueScenario(FAMILY, MESSAGE, named("Tornado").id)
            repeat(3) { queue.markSuccess(queue.nextTask()) }
            queue.nextTask()
        }
        see("Sending Tornado", "3 of 5 sent", "Open dashboard")
        picture("busy")
        tap("Open dashboard")
        see("Dashboard, Tornado", "Sending", "Grandpa", "Sending…", "Waiting", "Keep trying", "Stop")
        picture("sending")
        tapDescription("Back")
        tapTab("Settings")
        tap("Open dashboard")
        runBlocking {
            queue.markSuccess(grandpa)
            queue.handleFailure(checkNotNull(queue.nextTask()))
        }
        see("Trying again", "4 of 5 sent", "1 text failed", "Retrying…")
        tap("Hide")
        see("Watching for alerts", "Texts 7 people in 3 plans", "Still trying. Show")
        tap("Still trying. Show")
        runBlocking { queue.moveRetriesToFailed() }
        see("4 sent, 1 failed", "Check your signal and send again, or call.", "Failed")
        picture("failed")
        closeDashboard()
    }

    private fun sent() {
        runBlocking {
            app.queueManager.enqueueScenario(FAMILY, MESSAGE, named("Tornado").id)
            repeat(FAMILY.size) { app.queueManager.markSuccess(app.queueManager.nextTask()) }
        }
        SmsResponseReceiver.startListening()
        openFromNotification()
        see("All 5 sent", "Listening for replies", "Want updates", "4 of 5 replied", "No reply yet", "Clear replies")
        picture("sent")
        SmsResponseReceiver.stopListening()
        closeDashboard()
        tapTab("Messages")
        tap("Tornado plan, sent to 5 people")
        see("All 5 sent", "4 of 5 replied")
        tapDescription("Back")
        see("Past alerts")
    }

    private fun openFromNotification() {
        instrumentation.targetContext.startActivity(openSendingIntent(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun closeDashboard() {
        tap("Close")
        see("7 people get your text")
        assertFalse("no text may be sent", EmergencySendingService.isRunning)
    }

    /** The two states that only a real send reaches, drawn from sample data. */
    private fun samples(activity: ActivityScenario<MainActivity>) {
        show(activity) { CountdownPage(5, SendReach(7, 3), onCancel = {}) }
        see("Sending in", "Texts 7 people in 3 plans", "Cancel")
        picture("countdown")
        val plan = runBlocking { named("Tornado") }
        val texts = FAMILY.map { QueuedText(it, plan.id, if (it == NEIGHBOR) TextState.RETRYING else TextState.SENT) }
        val state = MainUiState(
            scenarios = listOf(plan), isSending = true, texts = texts, totalCount = 5, processedCount = 4, elapsedTimeSeconds = 130,
            statusIndicators = StatusIndicators(retrying = true), batteryAdvice = BatteryAdvice.forRetrying(true, 2 * MINUTE)
        )
        val view = checkNotNull(sendingView(state, null, "US", 0L))
        show(activity) { Dashboard(view, isKeepTrying = true, listening = null, hasReplies = false, DashboardActions()) }
        see("Trying again", "2 min 10 s", "Save your battery. Some texts are still not sent.", "Hide")
        picture("retrying")
    }

    private fun show(activity: ActivityScenario<MainActivity>, page: @Composable () -> Unit) {
        activity.onActivity { it.setContent { Look3Theme(dark = mode == "dark", page) } }
    }

    private fun history() {
        val now = System.currentTimeMillis()
        runBlocking {
            val plan = named("Tornado").id
            app.database.pastAlertDao().run {
                insertAlert(PastAlert(
                    messageContent = ALERT, triggeredAt = now - 7 * MINUTE, source = "cell_broadcast", scenariosTriggered = "Tornado"
                ))
                insertAlert(PastAlert(
                    messageContent = "Flash flood watch until 6 AM Tuesday.", triggeredAt = now - 17 * DAY, source = "cell_broadcast"
                ))
            }
            app.database.responseRecordDao().run {
                insertResponse(reply(plan, GRANDPA, 3, now - 3 * MINUTE))
                insertResponse(reply(plan, SISTER, 2, now - 5 * MINUTE))
                insertResponse(reply(plan, MOM, 1, now - 5 * MINUTE))
                insertResponse(reply(plan, DAD, 1, now - 6 * MINUTE))
            }
        }
        SmsResponseReceiver.startListening()
        tapTab("Messages")
        see(
            "4 of 5 replied", "Stop listening", ALERT, MESSAGE, "Tornado plan, sent to 5 people",
            "Urgent", "Wants updates", "Safe", "No reply yet"
        )
        picture("history")
        scrollTo("Flash flood watch until 6 AM Tuesday.")
        see("Past alerts", "Nothing sent")
        SmsResponseReceiver.stopListening()
    }

    private fun settings() {
        tapTab("Settings")
        see("Watch for", "Send on test alerts", "Watch all apps", "After sending", "Listen for replies", "Try it")
        picture("settings")
    }

    private fun classicAndBack() {
        chooseTheme("Classic")
        see("When an alert mentions")
        picture("classic")
        tapDescription("Settings")
        chooseTheme("New look")
        see("7 people get your text", "Watching for alerts")
        picture("new-look-again")
    }

    private fun chooseTheme(name: String) {
        find(hasText("Theme")).performScrollTo().performClick()
        tap(name)
    }

    private fun startFresh(theme: String) = runBlocking {
        app.settings.stopPhrasesFilled.first { it }
        SmsResponseReceiver.stopListening()
        app.queueManager.hardReset()
        app.database.clearAllTables()
        startingStopPhrases("US").forEach { app.database.blockPhraseDao().insert(BlockPhrase(phrase = it)) }
        // The page "then" offers the people of other plans; this one is deleted again before the tip's picture
        app.database.scenarioDao().insertScenario(plan("Family list", 0, FAMILY))
        app.dataStore.edit {
            it.clear()
            it[AppSettings.STOP_PHRASES_FILLED] = true
            it[AppSettings.TUTORIAL_SHOWN] = true
        }
        app.settings.setTheme(theme)
    }

    private suspend fun named(name: String): Scenario =
        app.database.scenarioDao().getAllScenariosOnce().single { it.name == name }

    private fun plan(name: String, order: Int, people: List<Recipient>) = Scenario(
        name = name, description = name.lowercase(), orderIndex = order,
        groups = listOf(Group(name = "Default", recipients = people, message = MESSAGE))
    )

    private fun reply(plan: String, person: Recipient, code: Int, at: Long) = ResponseRecord(
        scenarioId = plan, phoneNumber = person.phoneNumber, recipientName = person.name,
        responseCode = code, responseText = "$code", receivedAt = at
    )

    /** The command returns before the setting the app reads has changed. */
    private fun setAlertAccess(isOn: Boolean) {
        shell("cmd notification ${if (isOn) "allow" else "disallow"}_listener $listener")
        compose.waitUntil("notification access is $isOn", WAIT_MS) { PermissionUtils.isNotificationServiceEnabled(app) == isOn }
    }

    private fun reopen(activity: ActivityScenario<MainActivity>) {
        activity.moveToState(Lifecycle.State.STARTED)
        activity.moveToState(Lifecycle.State.RESUMED)
    }

    private fun find(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        compose.waitUntil("shows ${matcher.description}", WAIT_MS) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return compose.onAllNodes(matcher).onFirst()
    }

    private fun see(vararg texts: String) = texts.forEach { find(hasText(it, substring = true)).assertExists() }

    private fun tap(text: String) {
        find(hasText(text)).performClick()
    }

    private fun tapDescription(text: String) {
        find(hasContentDescription(text)).performClick()
    }

    private fun tapTab(name: String) {
        find(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
    }

    private fun scrollTo(text: String) {
        find(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        find(hasText(text)).assertIsDisplayed()
    }

    private fun picture(screen: String) {
        // Database changes arrive on another thread; the page draws them only while the test rule runs it
        repeat(2) {
            compose.waitForIdle()
            SystemClock.sleep(DRAW_MS)
        }
        val shot = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "no picture of $screen" }
        File(pictures, "$mode-$screen.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        shot.recycle()
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }
}
