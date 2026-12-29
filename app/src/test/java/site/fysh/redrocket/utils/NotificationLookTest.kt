package site.fysh.redrocket.utils

import android.content.Context
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import site.fysh.redrocket.R

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationLookTest {

    @Test
    fun `a notification has the app's icon on the logo's red`() {
        val context: Context = RuntimeEnvironment.getApplication()

        val notification = NotificationHelper.builder(context, "any_channel").build()

        assertEquals(0xFFF4312F.toInt(), notification.color)
        assertEquals(R.drawable.ic_notification, notification.smallIcon.resId)
    }

    @Test
    fun `every notification is built by the one helper`() {
        val ownBuilders = File("src/main/java").walkTopDown()
            .filter { it.extension == "kt" && it.name != "NotificationHelper.kt" }
            .filter { Regex("""Notification(Compat)?\.Builder\(|setSmallIcon\(""").containsMatchIn(it.readText()) }
            .map { it.name }
            .toList()

        assertEquals(emptyList<String>(), ownBuilders)
    }
}
