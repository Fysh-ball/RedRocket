package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Test

/** Expected positions are the circles drawn in the approved sample (look-3.html, class "trail"). */
class RocketSceneTest {
    private fun check(scene: RocketScene, vararg drawn: Triple<Double, Double, Double>) {
        assertEquals(drawn.size, scene.trail.size)
        scene.trail.zip(drawn).forEach { (puff, sample) ->
            assertEquals(sample.first, puff.x.toDouble(), .1)
            assertEquals(sample.second, puff.y.toDouble(), .1)
            assertEquals(sample.third, puff.r.toDouble(), .1)
        }
    }

    @Test
    fun `home smoke follows the rocket`() = check(
        RocketScene.WATCHING,
        Triple(303.6, 91.8, 8.0), Triple(296.8, 100.5, 11.0), Triple(288.8, 110.7, 14.0),
        Triple(279.6, 122.5, 18.0), Triple(269.1, 135.9, 23.0)
    )

    @Test
    fun `the first question has no trail`() = check(RocketScene.STEP_1)

    @Test
    fun `question two has two puffs`() = check(
        RocketScene.STEP_2, Triple(329.4, 122.1, 7.0), Triple(328.3, 133.0, 9.2)
    )

    @Test
    fun `the plan read back has eight`() = check(
        RocketScene.REVIEW,
        Triple(328.1, 83.3, 7.0), Triple(323.6, 93.3, 9.2), Triple(319.1, 103.4, 11.4), Triple(314.7, 113.4, 13.6),
        Triple(310.2, 123.5, 15.8), Triple(305.7, 133.5, 18.0), Triple(301.2, 143.6, 20.2), Triple(296.8, 153.6, 22.4)
    )
}
