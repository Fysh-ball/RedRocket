package site.fysh.redrocket.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import site.fysh.redrocket.ui.startingStopPhrases

/** Expected phrases: the nine in the approved sample, "Unless it also says". */
class StartingStopPhrasesTest {

    private val sample = listOf(
        "this is a test", "this is only a test", "this is a required monthly test",
        "this is a required weekly test", "this is a drill", "nationwide test",
        "test of the emergency alert system", "test of the emergency broadcasting system", "ipaws"
    )

    private class Phrases : BlockPhraseDao {
        val saved = mutableListOf<String>()
        override fun getAll(): Flow<List<BlockPhrase>> = flowOf(saved.map { BlockPhrase(phrase = it) })
        override suspend fun getAllOnce() = saved.map { BlockPhrase(phrase = it) }
        override suspend fun insert(phrase: BlockPhrase) { if (phrase.phrase !in saved) saved += phrase.phrase }
        override suspend fun delete(phrase: BlockPhrase) { saved -= phrase.phrase }
        override suspend fun deleteAll() = saved.clear()
    }

    private class Flag(var done: Boolean = false)

    private fun start(dao: BlockPhraseDao, flag: Flag, newInstall: Boolean) = runBlocking {
        fillStopPhrasesOnce(dao, "US", alreadyDecided = flag.done, isNewInstall = newInstall) { flag.done = true }
    }

    @Test
    fun `a new install starts with the nine phrases`() {
        val dao = Phrases()
        start(dao, Flag(), newInstall = true)
        assertEquals(sample, dao.saved)
    }

    @Test
    fun `a phrase that was turned off does not come back`() {
        val dao = Phrases()
        val flag = Flag()
        start(dao, flag, newInstall = true)
        runBlocking { dao.delete(BlockPhrase(phrase = "ipaws")) }
        start(dao, flag, newInstall = true)
        start(dao, flag, newInstall = false)
        assertEquals(sample - "ipaws", dao.saved)
    }

    @Test
    fun `an app that was already in use gets nothing, now or later`() {
        val dao = Phrases()
        val flag = Flag()
        start(dao, flag, newInstall = false)
        assertTrue(flag.done)
        start(dao, flag, newInstall = true)
        assertTrue(dao.saved.isEmpty())
    }

    @Test
    fun `names that open real alerts are not filled in`() {
        assertFalse("standard emergency warning signal" in startingStopPhrases("AU"))
        assertFalse("alertready" in startingStopPhrases("CA"))
    }
}
