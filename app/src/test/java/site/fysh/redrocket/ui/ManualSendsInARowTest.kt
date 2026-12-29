package site.fysh.redrocket.ui

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.TestPhone
import site.fysh.redrocket.TestPhone.await
import site.fysh.redrocket.utils.dataStore

private const val HOUR = 60 * 60_000L

/**
 * The owner's card of 2026-12-29: "Nobody is locked out of sending by hand any more." The 1 h / 3 h / 24 h
 * lockouts and the 60 second cooldown are gone; the countdown, the code and the 4 hour plan lock stay.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS")
class ManualSendsInARowTest(private val row: Row) {

    data class Row(val name: String, val sends: Int, val secondsApart: Long, val lockedFor24HoursByOldVersion: Boolean = false) {
        override fun toString() = name
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun rows() = listOf(
            Row("a second send right after the first", sends = 2, secondsApart = 0),
            Row("2 sends", sends = 2, secondsApart = 2),
            Row("5 sends", sends = 5, secondsApart = 3),
            Row("30 sends", sends = 30, secondsApart = 1),
            Row("locked for 24 h by the old version", sends = 2, secondsApart = 2, lockedFor24HoursByOldVersion = true)
        )
    }

    private lateinit var app: EmergencyApp
    private val models = ViewModelStore()
    private lateinit var viewModel: MainViewModel
    private val state get() = viewModel.uiState.value
    private val plan get() = runBlocking { app.database.scenarioDao().getScenarioById(TestPhone.tornado.id)!! }
    private val queued get() = runBlocking { app.database.pendingMessageDao().getPending().size }

    @Before
    fun setUp() {
        app = TestPhone.start()
        runBlocking { app.database.scenarioDao().insertScenario(TestPhone.tornado) }
        if (row.lockedFor24HoursByOldVersion) {
            app.getSharedPreferences("abuse_tracker_state", Context.MODE_PRIVATE).edit()
                .putInt("points", 100).putInt("lockout_count", 3)
                .putLong("lockout_end_time", System.currentTimeMillis() + 24 * HOUR).commit()
            runBlocking { app.dataStore.edit { it[booleanPreferencesKey("force_send_used")] = true } }
            // The app starts again and reads what the old version stored
            app.onCreate()
        }
        viewModel = ViewModelProvider(models, MainViewModelFactory(app))[MainViewModel::class.java]
        await("the plan did not load") { state.scenarios.any { it.id == TestPhone.tornado.id } && !state.isInitializing }
    }

    @After
    fun tearDown() {
        models.clear()
        TestPhone.stop(app)
    }

    @Test
    fun `every send by hand starts and only the first ever skips the code`() {
        for (n in 1..row.sends) {
            val isFirstEver = n == 1 && !row.lockedFor24HoursByOldVersion
            viewModel.initiateManualSend()
            if (isFirstEver) {
                TestPhone.settle()
                assertFalse("send $n is the first ever and must ask no code", state.showManualSendDialog)
            } else {
                await("send $n was not allowed to start: the code was not asked") { state.showManualSendDialog }
                viewModel.onManualSendConfirmed(state.currentCaptcha)
            }
            await("send $n was not allowed to start: no countdown") { state.isManualCountdownActive }
            awaitCountdownEnd("send $n queued no text") { state.isSending && queued == 1 }

            val sentAt = System.currentTimeMillis()
            await("send $n did not lock the plan") { state.scenarios.single { it.id == plan.id }.isLocked }
            assertEquals("the plan lock lasts 4 hours", (sentAt + 4 * HOUR).toDouble(), plan.unlockAt.toDouble(), 10_000.0)
            closeTheSend()

            viewModel.initiateManualSend()
            TestPhone.settle()
            assertFalse("a locked plan must not send by hand", state.showManualSendDialog || state.isManualCountdownActive)
            viewModel.onToggleLock(plan.id)
            await("Unlock did not open the plan") { state.scenarios.single { it.id == plan.id }.let { !it.isLocked } && !plan.isLocked }
            TestPhone.pass(row.secondsApart)
        }
    }

    /** The countdown starts a moment after the slide, so its 5 seconds are counted from an unknown point. */
    private fun awaitCountdownEnd(what: String, sent: () -> Boolean) {
        repeat(10) { if (!sent()) TestPhone.pass(seconds = 1) }
        await(what, sent)
    }

    private fun closeTheSend() {
        viewModel.onStopSending()
        viewModel.dismissSuccessPopup()
        await("the send did not close") { !state.isSending && queued == 0 }
        assertTrue(plan.isLocked)
    }
}
