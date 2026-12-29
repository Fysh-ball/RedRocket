package site.fysh.redrocket.ui

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ActivityScenario
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.TestPhone
import site.fysh.redrocket.TestPhone.await
import site.fysh.redrocket.utils.dataStore

/** The Disclaimer as the app showed it before the agree page existed. */
private const val DISCLAIMER_BEFORE = """IMPORTANT: PLEASE READ

Red Rocket is designed for legitimate emergency communications only. You, the user, take sole responsibility for all messages sent through this app. By using Red Rocket you agree to use the app only for lawful purposes and that you'll only send messages to people that have given you explicit consent in receiving emergency notifications from you.

Misuse through harassment, spam messaging, or other violations is strictly prohibited and may violate applicable laws.

The developers of Red Rocket accept no liability for any misuse of this application or for any failed message deliveries during an actual emergency."""

private const val WELCOME = "Texts your people when an emergency alert arrives."
private const val SLIDER = "Slide to send now"

/**
 * The owner's card of 2026-12-29: "A required 'I agree' page with the Disclaimer text at first start, and the
 * agreement is stored." An updated phone has no stored agreement and gets the page once.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w390dp-h844dp-xxhdpi")
class AgreePageTest(private val phone: Phone) {

    data class Phone(val name: String, val isClassic: Boolean, val isUpdated: Boolean) {
        override fun toString() = name
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun phones() = listOf(
            Phone("new look, new install", isClassic = false, isUpdated = false),
            Phone("new look, updated install", isClassic = false, isUpdated = true),
            Phone("Classic, new install", isClassic = true, isUpdated = false),
            Phone("Classic, updated install", isClassic = true, isUpdated = true)
        )
    }

    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var app: EmergencyApp
    private val stored get() = runBlocking { app.dataStore.data.first() }
    private val agreedVersion get() = stored[intPreferencesKey("agreed_text_version")]
    private val agreedAt get() = stored[longPreferencesKey("agreed_at")]

    @Before
    fun setUp() {
        app = TestPhone.start()
        runBlocking {
            app.dataStore.edit {
                it[booleanPreferencesKey("classic_look")] = phone.isClassic
                if (phone.isUpdated) {
                    it[booleanPreferencesKey("is_first_launch")] = false
                    it[booleanPreferencesKey("force_send_used")] = true
                    it[stringPreferencesKey("last_seen_version")] = "2.4.0"
                }
            }
            if (phone.isUpdated) app.database.scenarioDao().insertScenario(TestPhone.tornado)
        }
    }

    @After
    fun tearDown() = TestPhone.stop(app)

    @Test
    fun `the app starts on the agree page until I agree is tapped`() {
        open { start ->
            awaitAgreePage()
            compose.onNodeWithText(DISCLAIMER_BEFORE).assert(hasAnyAncestor(hasScrollAction()))
            compose.onNodeWithText("I agree").assertIsDisplayed().assertHasClickAction()
            for (wayPast in listOf("Next", "Skip", "Close", "Back")) compose.onNodeWithText(wayPast).assertDoesNotExist()
            assertAppPageHidden()
            start.onActivity { assertFalse("Back must leave the app", it.onBackPressedDispatcher.hasEnabledCallbacks()) }
        }
        assertNull("only the button may store the agreement", agreedVersion)

        open {
            awaitAgreePage()
            val tappedAt = System.currentTimeMillis()
            compose.onNodeWithText("I agree").performClick()
            await("the agreement was not stored") { agreedVersion == 1 }
            assertEquals(tappedAt.toDouble(), agreedAt!!.toDouble(), 10_000.0)
            awaitAppPage()
        }

        open {
            awaitAppPage()
            assertEquals(1, agreedVersion)
        }
    }

    private fun open(then: (ActivityScenario<MainActivity>) -> Unit) = ActivityScenario.launch(MainActivity::class.java).use(then)

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun showsAppPage() =
        if (phone.isUpdated) compose.onAllNodesWithContentDescription(SLIDER).fetchSemanticsNodes().isNotEmpty() else shows(WELCOME)

    private fun awaitAgreePage() = await("the agree page did not show") { shows("I agree") }

    private fun awaitAppPage() {
        await("the app did not go on to ${if (phone.isUpdated) "the main page" else "the welcome page"}") { showsAppPage() }
        assertFalse("the agree page showed again", shows("I agree"))
    }

    private fun assertAppPageHidden() = assertFalse("the app showed behind the agree page", showsAppPage())
}
