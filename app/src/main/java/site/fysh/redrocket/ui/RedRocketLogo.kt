package site.fysh.redrocket.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.R

private val VISIBLE_SIZE = 80.dp

/** The drawing has the app icon's margin around it: 72 of its 108 units are meant to be seen. */
private val DRAWING_SIZE = VISIBLE_SIZE * 108 / 72

@Composable
fun RedRocketLogo(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(VISIBLE_SIZE)
            .clipToBounds()
            .background(colorResource(R.color.logo_red)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = "Red Rocket logo",
            modifier = Modifier.requiredSize(DRAWING_SIZE)
        )
        Image(
            painter = painterResource(R.drawable.logo_name),
            contentDescription = null,
            modifier = Modifier.requiredSize(DRAWING_SIZE)
        )
    }
}
