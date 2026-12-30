package site.fysh.redrocket.ui

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS")
class DialerTest {
    private lateinit var activity: Activity

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        shadowOf(activity.application).checkActivities(true)
    }

    @Test
    fun workingDialer() {
        val dial = Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:555%200100"))
        shadowOf(activity.packageManager).addResolveInfoForIntent(dial, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "example.phone"
                name = "Dialer"
                applicationInfo = activity.applicationInfo
            }
            filter = IntentFilter(Intent.ACTION_DIAL).apply { addDataScheme("tel") }
        })

        activity.openDialer("555 0100")

        val started = shadowOf(activity).nextStartedActivity
        assertEquals("android.intent.action.DIAL", started.action)
        assertEquals("tel:555%200100", started.dataString)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(0, ShadowToast.shownToastCount())
    }

    @Test
    fun missingDialer() {
        activity.openDialer("555 0100")

        assertEquals("No phone app found. Call 555 0100 another way.", ShadowToast.getTextOfLatestToast())
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    private fun failingDialer(failure: RuntimeException) = object : ContextWrapper(activity) {
        override fun startActivity(intent: Intent) = throw failure
    }

    @Test
    fun blockedDialer() {
        failingDialer(SecurityException()).openDialer("555 0100")

        assertEquals("Couldn't open the phone app. Call 555 0100 another way.", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun otherFailure() {
        val failure = IllegalStateException("boom")
        val context = failingDialer(failure)

        val thrown = assertThrows(IllegalStateException::class.java) { context.openDialer("555 0100") }

        assertSame(failure, thrown)
        assertEquals(0, ShadowToast.shownToastCount())
    }
}
