package site.fysh.redrocket.ui.look3

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val NOZZLE = 54f

private val ROCKET = listOf(
    "M-17 4C-34 12-40 30-37 50L-17 36z",
    "M17 4C34 12 40 30 37 50L17 36z",
    "M0-64C19-42 24-10 17 36H-17C-24-10-19-42 0-64z",
    "M-5 22-6 54H6L5 22z"
)

data class Puff(val x: Float, val y: Float, val r: Float)

/** Where the art sits in a drawing area 390 wide and [height] high, in the units of the approved sample. */
enum class RocketScene(
    val height: Float, val x: Float, val y: Float, val turn: Float, val scale: Float,
    val cloudAt: Float?, private val trailLength: Int, private val home: Boolean = false
) {
    WATCHING(172f, 330f, 58f, 38f, .72f, 100f, 5, home = true),
    GROUNDED(172f, 336f, 112f, 0f, .72f, null, 0),
    WELCOME(560f, 195f, 388f, 0f, 2.1f, 470f, 0),
    STEP_1(150f, 330f, 104f, 0f, .56f, 92f, 0),
    STEP_2(150f, 333f, 88f, 6f, .56f, 84f, 2),
    STEP_3(150f, 336f, 74f, 12f, .56f, 84f, 4),
    STEP_4(150f, 339f, 62f, 18f, .56f, 84f, 6),
    REVIEW(150f, 342f, 52f, 24f, .56f, 84f, 8);

    /** Every puff lies on the line the nozzle points along. */
    val trail: List<Puff>
        get() {
            val a = Math.toRadians(turn.toDouble())
            val dx = -sin(a).toFloat()
            val dy = cos(a).toFloat()
            return List(trailLength) { i ->
                val far = NOZZLE * scale + if (home) HOME_FAR[i] else 4f + 11f * i
                Puff(x + dx * far, y + dy * far, if (home) HOME_R[i] else 7f + 2.2f * i)
            }
        }
}

private const val WIDTH = 390f
private val HOME_FAR = floatArrayOf(4f, 15f, 28f, 43f, 60f)
private val HOME_R = floatArrayOf(8f, 11f, 14f, 18f, 23f)

private val CLOUD = listOf(
    Puff(-6f, 58f, 26f), Puff(24f, 66f, 24f), Puff(52f, 54f, 22f), Puff(82f, 64f, 24f), Puff(112f, 52f, 24f),
    Puff(144f, 62f, 24f), Puff(176f, 50f, 24f), Puff(206f, 58f, 26f), Puff(238f, 47f, 26f), Puff(270f, 62f, 28f),
    Puff(302f, 58f, 24f), Puff(334f, 66f, 22f), Puff(364f, 60f, 24f), Puff(392f, 60f, 22f)
)

@Composable
fun RocketArt(scene: RocketScene, modifier: Modifier = Modifier) {
    val c = look3
    val parts = rocketParts()
    Canvas(modifier.clipToBounds()) {
        // Fills the area and stays at the bottom; at the right edge, except on the welcome page
        val s = max(size.width / WIDTH, size.height / scene.height)
        val left = (size.width - WIDTH * s) * if (scene == RocketScene.WELCOME) .5f else 1f
        withTransform({
            translate(left, size.height - scene.height * s)
            scale(s, s, Offset.Zero)
        }) {
            if (scene.cloudAt == null) {
                drawRect(c.page, Offset(0f, 152f), Size(WIDTH, 20f))
            } else {
                CLOUD.forEach { drawCircle(c.page, it.r, Offset(it.x, it.y + scene.cloudAt)) }
                val floor = scene.cloudAt + 62f
                drawRect(c.page, Offset(0f, floor), Size(WIDTH, scene.height - floor))
            }
            scene.trail.forEach { drawCircle(c.page, it.r, Offset(it.x, it.y)) }
            withTransform({
                translate(scene.x, scene.y)
                rotate(scene.turn, Offset.Zero)
                scale(scene.scale, scene.scale, Offset.Zero)
            }) {
                if (scene == RocketScene.GROUNDED) rocket(parts, c.down, c.downLine) else rocket(parts, c.rocket, c.rocketLine)
            }
        }
    }
}

/** The white rocket on the send slider, pointing the way it slides. */
@Composable
fun SliderRocket(modifier: Modifier = Modifier) {
    val parts = rocketParts()
    Canvas(modifier) {
        withTransform({
            translate(size.width / 2, size.height / 2)
            scale(size.width / 120f, size.width / 120f, Offset.Zero)
            rotate(90f, Offset.Zero)
            scale(.62f, .62f, Offset.Zero)
            translate(0f, 6f)
        }) { rocket(parts, Color.White, Color.White) }
    }
}

@Composable
private fun rocketParts(): List<Path> = remember { ROCKET.map { PathParser().parsePathString(it).toPath() } }

private fun DrawScope.rocket(parts: List<Path>, fill: Color, line: Color) = parts.forEach {
    drawPath(it, fill)
    drawPath(it, line, style = Stroke(1.5f, join = StrokeJoin.Round))
}
