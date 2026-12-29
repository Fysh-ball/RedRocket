package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Test
import site.fysh.redrocket.ui.AppTheme

class ThemeChoiceTest {
    @Test
    fun `both dark themes show as Dark`() {
        assertEquals("Dark", shownTheme(AppTheme.NIGHT).label)
        assertEquals("Dark", shownTheme(AppTheme.GRAY).label)
    }

    @Test
    fun `the other themes show under their own name`() {
        assertEquals("Light", shownTheme(AppTheme.LIGHT).label)
        assertEquals("Same as phone", shownTheme(AppTheme.SYSTEM).label)
    }
}
