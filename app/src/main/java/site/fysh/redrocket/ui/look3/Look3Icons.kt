package site.fysh.redrocket.ui.look3

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The icons of the approved sample. The caller tints them. */
object Look3Icons {
    val Chevron by lazy { icon("M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z", mirrored = true) }
    val Plus by lazy { icon("M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6z") }
    val People by lazy {
        icon(
            "M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5s-3 1.34-3 3 1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5 5 " +
            "6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16." +
            "84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z"
        )
    }
    val Message by lazy { icon("M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z") }
    val Tune by lazy { icon("M3 17v2h6v-2zM3 5v2h10V5zm10 16v-2h8v-2h-8v-2h-2v6zM7 9v2H3v2h4v2h2V9zm14 4v-2H11v2zm-6-4h2V7h4V5h-4V3h-2z") }
    val Back by lazy { icon("M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20z", mirrored = true) }
    val Pencil by lazy {
        icon(
            "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.7" +
            "5 3.75z"
        )
    }
    val Close by lazy { icon("M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z") }
    val Expand by lazy { icon("M16.59 8.59 12 13.17 7.41 8.59 6 10l6 6 6-6z") }
    val Phone by lazy {
        icon(
            "M20.01 15.38c-1.23 0-2.42-.2-3.53-.56a.98.98 0 0 0-1.01.24l-1.57 1.97c-2.83-1.35-5.48-3.9-6.89-6.83l1.95-1.66c" +
            ".27-.28.35-.67.24-1.02-.37-1.11-.56-2.3-.56-3.53 0-.54-.45-.99-.99-.99H4.19C3.65 3 3 3.24 3 3.99 3 13.28 10.73" +
            " 21 20.01 21c.71 0 .99-.63.99-1.18v-3.45c0-.54-.45-.99-.99-.99z"
        )
    }
    val Minus by lazy { icon("M5 11h14v2H5z") }
    val Check by lazy { icon("M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z") }

    private fun icon(path: String, mirrored: Boolean = false): ImageVector =
        ImageVector.Builder(
            defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f, autoMirror = mirrored
        ).addPath(addPathNodes(path), fill = SolidColor(Color.Black)).build()
}
