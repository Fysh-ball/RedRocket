package site.fysh.redrocket.service

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.TestPhone
import site.fysh.redrocket.TestPhone.await
import site.fysh.redrocket.utils.dataStore

/** A phone that updated and was not opened since has no stored agreement. It must still text on an alert. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS")
class AlertWithoutAgreementTest {
    private lateinit var app: EmergencyApp
    private lateinit var phone: AlertTestPhone
    private val agreedVersion get() = runBlocking { app.dataStore.data.first()[intPreferencesKey("agreed_text_version")] }

    @Before
    fun setUp() {
        app = TestPhone.start()
        runBlocking {
            app.dataStore.edit { it[booleanPreferencesKey("is_first_launch")] = false }
            app.database.scenarioDao().insertScenario(TestPhone.tornado)
        }
        phone = AlertTestPhone(app)
        assertNull(agreedVersion)
    }

    @After
    fun tearDown() {
        assertNull("an alert must not store an agreement", agreedVersion)
        TestPhone.stop(app)
    }

    @Test
    fun `a cell broadcast texts on a phone that never agreed`() {
        phone.cellBroadcast("Tornado warning until 6:30 PM. Take shelter now.")
        await("the alert sent nothing") { phone.queuedTexts().isNotEmpty() }
        assertEquals(listOf("Go to the cellar"), phone.queuedTexts())
    }

    @Test
    fun `an alert notification texts on a phone that never agreed`() {
        phone.alertNotification("Tornado warning until 7:30 PM. Take shelter now.")
        await("the alert sent nothing") { phone.queuedTexts().isNotEmpty() }
        assertEquals(listOf("Go to the cellar"), phone.queuedTexts())
    }
}
