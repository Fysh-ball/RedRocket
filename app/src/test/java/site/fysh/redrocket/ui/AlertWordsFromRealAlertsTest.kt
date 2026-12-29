package site.fysh.redrocket.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import site.fysh.redrocket.util.FalseAlarmDetector

/**
 * The words each kind of emergency starts with come from what alerts say. Sources:
 * NWS = weather.gov/wrn/wea360, the phone texts of the National Weather Service.
 * FEMA = the IPAWS archive (OpenFEMA IpawsArchivedAlerts), alerts that were sent.
 * NAME = the official event name, where no sent text was found.
 */
class AlertWordsFromRealAlertsTest {

    private val realAlerts = mapOf(
        "Tornado" to listOf(
            "TORNADO WARNING in this area", // NWS
            "TORNADO EMERGENCY in this area. Tornado spotted in this area" // NWS
        ),
        "Flood" to listOf(
            "FLASH FLOOD WARNING this area", // NWS
            "FLASH FLOOD EMERGENCY this area", // NWS
            "Flood Warning", "Coastal Flood Warning" // FEMA, event names
        ),
        "Hurricane / Cyclone" to listOf(
            "HURRICANE WARNING this area", "TYPHOON WARNING this area", // NWS
            "STORM SURGE WARNING this area", "EXTREME WIND WARNING this area", // NWS
            "TROPICAL STORM WARNING", // FEMA, Camden County GA
            "Tropical Cyclone Warning" // NAME, Australian Bureau of Meteorology
        ),
        "Severe Thunderstorm" to listOf(
            "SEVERE THUNDERSTORM WARNING in effect for this area for DESTRUCTIVE 80 mph winds", // NWS
            "Environment Canada: DESTRUCTIVE WINDS in this mobile coverage" // Alberta phone history
        ),
        "Winter Storm" to listOf(
            "Winter Storm Warning", "Blizzard Warning", "Ice Storm Warning", // FEMA, event names
            "Snow Squall Warning" // NWS
        ),
        "Tsunami" to listOf(
            "TSUNAMI WARNING! MOVE TO HIGHER GROUND OR INLAND NOW", // NWS
            "Tsunami danger on the coast", // FEMA 2018-01-23
            "Tsunami Advisory" // FEMA 2022-01-15
        ),
        "Earthquake" to listOf(
            "Earthquake Detected! Drop, Cover, Hold On. Protect Yourself. -USGS ShakeAlert" // FEMA 2022-12-20
        ),
        "Nuclear Missile Strike" to listOf(
            "BALLISTIC MISSILE THREAT INBOUND TO HAWAII. SEEK IMMEDIATE SHELTER. THIS IS NOT A DRILL." // FEMA 2018-01-13
        ),
        "Volcano" to listOf(
            "new Lava Eruption", "evacuation ordered due to volcanic eruption", // FEMA 2018-05-04
            "Ashfall Warning" // NAME, National Weather Service
        ),
        "Wildfire" to listOf(
            "Level 1 wildfire threat", // FEMA 2020-09-08, Linn County
            "immediate evacuation order due to fire", // FEMA 2020-09-08, Butte County
            "RED FLAG WARNING", // FEMA, Carter County
            "Fire Warning" // FEMA, event name
        ),
        "General Emergency" to listOf(
            "Mandatory Evacuation Order. Leave now", // FEMA 2020-09-08
            "Evacuation Immediate", "Civil Danger Warning" // FEMA, event names
        ),
        "Chemical / Hazmat" to listOf(
            "Hazardous Materials Warning: HAZARDOUS MATERIALS were released" // FCC alert template
        ),
        "Nuclear / Radiological" to listOf(
            "Nuclear Power Plant Warning", "Radiological Hazard Warning" // NAME, FEMA event codes
        )
    )

    private val presets = localizedTriggerPresets("US")

    private fun fires(kind: String, text: String): Boolean {
        val content = FalseAlarmDetector.normalize(text)
        return presets.first { it.name == kind }.keywords.any { FalseAlarmDetector.keywordMatchesContent(it, content) }
    }

    @Test
    fun `every kind has real texts`() = assertEquals(realAlerts.keys, presets.map { it.name }.toSet())

    @Test
    fun `every starting word stands in a real text of its kind`() = presets.forEach { preset ->
        val texts = realAlerts.getValue(preset.name).map { FalseAlarmDetector.normalize(it) }
        preset.keywords.forEach { word ->
            assertTrue("${preset.name}: $word", texts.any { word in it })
        }
    }

    @Test
    fun `every kind is set off by its own alerts`() = realAlerts.forEach { (kind, texts) ->
        texts.forEach { assertTrue("$kind: $it", fires(kind, it)) }
    }

    @Test
    fun `these kinds stay silent on every other kind's alerts`() {
        val kinds = listOf("Tornado", "Flood", "Tsunami", "Earthquake", "Nuclear Missile Strike", "Volcano",
            "Chemical / Hazmat", "Severe Thunderstorm")
        for (kind in kinds) for ((other, texts) in realAlerts - kind) {
            texts.forEach { assertFalse("$kind on $other: $it", fires(kind, it)) }
        }
    }
}
