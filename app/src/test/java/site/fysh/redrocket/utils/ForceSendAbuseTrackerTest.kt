package site.fysh.redrocket.utils

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForceSendAbuseTrackerTest {

    private class FakePrefs(val map: MutableMap<String, Any?>) : SharedPreferences, SharedPreferences.Editor {
        @Suppress("UNCHECKED_CAST") private fun <T> read(k: String?, d: T): T = map[k] as T? ?: d
        override fun getAll() = map
        override fun getString(k: String?, d: String?) = read(k, d)
        override fun getStringSet(k: String?, d: MutableSet<String>?) = read(k, d)
        override fun getInt(k: String?, d: Int) = read(k, d)
        override fun getLong(k: String?, d: Long) = read(k, d)
        override fun getFloat(k: String?, d: Float) = read(k, d)
        override fun getBoolean(k: String?, d: Boolean) = read(k, d)
        override fun contains(k: String?) = k in map
        override fun edit() = this
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        private fun put(k: String?, v: Any?) = apply { map[k!!] = v }
        override fun putString(k: String?, v: String?) = put(k, v)
        override fun putStringSet(k: String?, v: MutableSet<String>?) = put(k, v)
        override fun putInt(k: String?, v: Int) = put(k, v)
        override fun putLong(k: String?, v: Long) = put(k, v)
        override fun putFloat(k: String?, v: Float) = put(k, v)
        override fun putBoolean(k: String?, v: Boolean) = put(k, v)
        override fun remove(k: String?) = apply { map.remove(k) }
        override fun clear() = apply { map.clear() }
        override fun commit() = true
        override fun apply() = Unit
    }

    private fun tracker(vararg state: Pair<String, Any?>): Pair<ForceSendAbuseTracker, FakePrefs> {
        val prefs = FakePrefs(mutableMapOf(*state))
        val context = object : ContextWrapper(null) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
            override fun getApplicationContext(): Context = this
        }
        return ForceSendAbuseTracker(context) to prefs
    }

    /** Checking the level used to restart the interval, so polling it stopped all decay. */
    @Test
    fun `decay keeps the unfinished part of the interval`() {
        val now = System.currentTimeMillis()
        val (tracker, prefs) = tracker("points" to 10, "last_decay_time" to now - 50_000L)
        assertEquals(9, tracker.pointsValue())
        assertEquals(now - 20_000L, prefs.map["last_decay_time"])
    }

    @Test
    fun `override works on the first lockout only`() {
        val end = System.currentTimeMillis() + 3_600_000L
        val (first, _) = tracker("lockout_end_time" to end, "lockout_count" to 1)
        assertTrue(first.useOverride())
        assertFalse(first.isLocked())
        val (second, _) = tracker("lockout_end_time" to end, "lockout_count" to 2)
        assertFalse(second.useOverride())
        assertTrue(second.isLocked())
    }
}
