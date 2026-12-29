package site.fysh.redrocket

import android.Manifest
import android.os.Looper
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.fail
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import site.fysh.redrocket.model.AppDatabase
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.utils.dataStore
import java.time.Duration

/** The phone a Robolectric test runs on: empty settings, an empty database, and no way out to the internet. */
internal object TestPhone {
    val tornado = Scenario(
        id = "Tornado", name = "Tornado", description = "tornado warning",
        groups = listOf(Group(name = "Default", recipients = listOf(Recipient("Mom", "+1 555 010 0101")), message = "Go to the cellar"))
    )

    fun start(): EmergencyApp {
        System.setProperty("https.proxyHost", "127.0.0.1")
        System.setProperty("https.proxyPort", "9")
        val app = RuntimeEnvironment.getApplication() as EmergencyApp
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS)
        runBlocking { app.dataStore.edit { it.clear() } }
        return app
    }

    fun stop(app: EmergencyApp) {
        runBlocking { app.dataStore.edit { it.clear() } }
        app.database.close()
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
    }

    /** Runs what is due on the main thread and gives the background threads a moment. */
    fun settle() {
        repeat(5) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    fun await(what: String, done: () -> Boolean) {
        repeat(400) {
            if (done()) return
            settle()
        }
        if (!done()) fail(what)
    }

    fun pass(seconds: Long) = repeat(seconds.toInt()) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        settle()
    }
}
