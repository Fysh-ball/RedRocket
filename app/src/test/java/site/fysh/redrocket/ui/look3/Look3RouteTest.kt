package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Look3RouteTest {
    private val home = Look3Route(Page.TABS)
    private fun question(q: Question?) = Look3Route(Page.QUESTION, question = q)

    @Test
    fun `the first start goes back page by page and then leaves the app`() {
        val ready = question(Question.IF).back(isFirstStart = true)
        assertEquals(Page.READY, ready?.page)
        val access = ready?.back(isFirstStart = true)
        assertEquals(Page.ACCESS, access?.page)
        val welcome = access?.back(isFirstStart = true)
        assertEquals(Page.WELCOME, welcome?.page)
        assertNull(welcome?.back(isFirstStart = true))
    }

    @Test
    fun `questions go back one at a time, the first one to home`() {
        assertEquals(question(Question.MESSAGE), question(null).back(false))
        assertEquals(question(Question.THEN), question(Question.MESSAGE).back(false))
        assertEquals(question(Question.UNLESS), question(Question.THEN).back(false))
        assertEquals(question(Question.IF), question(Question.UNLESS).back(false))
        val end = Look3Route(Page.TABS, tab = Tab.SETTINGS).ask().back(false)
        assertEquals(Page.TABS, end?.page)
        assertEquals(Tab.PEOPLE, end?.tab)
    }

    @Test
    fun `tabs go back to People, and People leaves the app`() {
        assertEquals(home, home.choose(Tab.MESSAGES).back(false))
        assertEquals(home, home.choose(Tab.SETTINGS).back(false))
        assertNull(home.back(false))
    }

    @Test
    fun `replies go back to the tab they were opened from`() {
        val messages = home.choose(Tab.MESSAGES)
        assertEquals(messages, messages.copy(page = Page.SENDING).back(false))
        assertEquals(Page.TABS, home.copy(page = Page.PLAN, planId = "a").back(false)?.page)
    }

    @Test
    fun `the tip shows after the first plan and after a replay only`() {
        assertTrue(question(null).saved(isFirstStart = true, id = "p").home().showsTip)
        assertFalse(home.ask().saved(isFirstStart = false, id = "p").home().showsTip)
        assertFalse(Look3Route(Page.READY).home().showsTip)

        val replay = home.choose(Tab.SETTINGS).replay()
        assertEquals(Question.IF, replay.question)
        assertFalse(replay.showsTip)
        assertTrue(replay.saved(isFirstStart = false, id = "p").home().showsTip)
        assertEquals(true, replay.back(false)?.showsTip)
    }

    @Test
    fun `the end of setup shows the saved plan, and back goes to People`() {
        val end = question(null).saved(isFirstStart = false, id = "p")
        assertEquals(Page.FINISH, end.page)
        assertEquals("p", end.planId)
        assertFalse(question(null).saved(isFirstStart = true, id = "p").showsTip)
        assertEquals(Page.TABS, end.back(false)?.page)
        assertEquals(Tab.PEOPLE, end.back(false)?.tab)
    }

    @Test
    fun `choosing a tab ends the tip`() {
        val tip = home.copy(hasTip = true)
        assertFalse(tip.choose(Tab.MESSAGES).choose(Tab.PEOPLE).showsTip)
    }
}
