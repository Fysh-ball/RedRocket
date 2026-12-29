package site.fysh.redrocket.ui.look3

import androidx.compose.runtime.saveable.listSaver

enum class Page { WELCOME, ACCESS, READY, QUESTION, TABS, PLAN, FINISH, SENDING }

/** Where the user is. A null [question] is the review. [hasTip]: "See replies" is due the next time People shows. */
data class Look3Route(
    val page: Page, val question: Question? = Question.IF, val planId: String = "",
    val tab: Tab = Tab.PEOPLE, val hasTip: Boolean = false
) {
    val showsTip: Boolean get() = hasTip && page == Page.TABS && tab == Tab.PEOPLE

    fun home() = copy(page = Page.TABS, tab = Tab.PEOPLE)
    fun choose(next: Tab) = copy(page = Page.TABS, tab = next, hasTip = false)
    fun ask(next: Question? = Question.IF) = copy(page = Page.QUESTION, question = next)
    fun replay() = ask().copy(hasTip = true)
    fun finish(id: String) = copy(page = Page.FINISH, planId = id)
    fun saved(isFirstStart: Boolean, id: String) = finish(id).copy(hasTip = hasTip || isFirstStart)

    /** The page behind this one, null to leave the app. */
    fun back(isFirstStart: Boolean): Look3Route? = when (page) {
        Page.WELCOME -> null
        Page.ACCESS -> copy(page = Page.WELCOME)
        Page.READY -> copy(page = Page.ACCESS)
        Page.QUESTION -> when (question) {
            null -> ask(Question.MESSAGE)
            Question.IF -> if (isFirstStart) copy(page = Page.READY) else home()
            else -> ask(Question.entries[question.ordinal - 1])
        }
        Page.TABS -> if (tab == Tab.PEOPLE) null else home()
        Page.PLAN, Page.FINISH -> home()
        Page.SENDING -> copy(page = Page.TABS)
    }

    companion object {
        val Saver = listSaver<Look3Route, Any>(
            save = { listOf(it.page.name, it.question?.name.orEmpty(), it.planId, it.tab.name, it.hasTip) },
            restore = { saved ->
                Look3Route(
                    Page.valueOf(saved[0] as String), Question.entries.find { it.name == saved[1] },
                    saved[2] as String, Tab.valueOf(saved[3] as String), saved[4] as Boolean
                )
            }
        )
    }
}
