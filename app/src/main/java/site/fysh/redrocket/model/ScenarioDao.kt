package site.fysh.redrocket.model

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/** How long a scenario stays locked after an alert or Force Send used it. */
const val AUTO_UNLOCK_MS = 4 * 60 * 60 * 1000L

@Dao
interface ScenarioDao {
    @Query("SELECT * FROM scenarios ORDER BY orderIndex ASC, lastModified DESC")
    fun getAllScenarios(): Flow<List<Scenario>>

    @Query("SELECT * FROM scenarios ORDER BY orderIndex ASC")
    suspend fun getAllScenariosOnce(): List<Scenario>

    @Query("SELECT * FROM scenarios WHERE id = :id")
    suspend fun getScenarioById(id: String): Scenario?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScenario(scenario: Scenario)

    /**
     * Atomically locks a scenario only if it is currently unlocked.
     * Returns the number of rows updated (1 = locked successfully, 0 = already locked).
     * Use this instead of insertScenario(copy(isLocked=true)) whenever two trigger paths
     * (BroadcastReceiver + NotificationListener) could fire concurrently for the same scenario.
     *
     * The lock ends by itself at [unlockAt], see [releaseExpiredLocks].
     */
    @Query("UPDATE scenarios SET isLocked = 1, unlockAt = :unlockAt WHERE id = :id AND isLocked = 0")
    suspend fun lockIfUnlocked(id: String, unlockAt: Long = System.currentTimeMillis() + AUTO_UNLOCK_MS): Int

    /** The user's own lock or unlock. Clears the end time, so a lock set by hand stays. */
    @Query("UPDATE scenarios SET isLocked = :locked, unlockAt = 0 WHERE id = :id")
    suspend fun setLocked(id: String, locked: Boolean)

    /**
     * Unlocks scenarios whose lock has run out. The last condition covers a clock that was moved
     * back: no lock may end later than a full period from now.
     */
    @Query(
        "UPDATE scenarios SET isLocked = 0, unlockAt = 0 " +
            "WHERE isLocked = 1 AND unlockAt > 0 AND (unlockAt <= :now OR unlockAt > :now + $AUTO_UNLOCK_MS)"
    )
    suspend fun releaseExpiredLocks(now: Long): Int

    /**
     * Every path that decides whether to SEND must load scenarios with this, not
     * [getAllScenariosOnce]: nothing else unlocks them while the app is closed.
     */
    @Transaction
    suspend fun getScenariosForSending(): List<Scenario> {
        releaseExpiredLocks(System.currentTimeMillis())
        return getAllScenariosOnce()
    }

    @Query("UPDATE scenarios SET isFavorite = NOT isFavorite WHERE id = :id")
    suspend fun toggleFavorite(id: String)

    @Query("UPDATE scenarios SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("UPDATE scenarios SET orderIndex = :orderIndex WHERE id = :id")
    suspend fun setOrderIndex(id: String, orderIndex: Int)

    @Transaction
    suspend fun saveOrder(ids: List<String>) {
        ids.forEachIndexed { index, id -> setOrderIndex(id, index) }
    }

    /**
     * Saves edited content (keywords, groups, messages) and nothing else. The editor holds a copy
     * that may be older than the row: writing all of it back could undo a lock set by an alert that
     * fired meanwhile, and the same alert would then send again. A deleted scenario stays deleted.
     */
    @Transaction
    suspend fun saveContent(edited: Scenario) {
        val stored = getScenarioById(edited.id) ?: return
        insertScenario(edited.copy(
            name = stored.name,
            isLocked = stored.isLocked,
            unlockAt = stored.unlockAt,
            isFavorite = stored.isFavorite,
            orderIndex = stored.orderIndex
        ))
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScenarios(scenarios: List<Scenario>)

    @Delete
    suspend fun deleteScenario(scenario: Scenario)

    @Query("DELETE FROM scenarios WHERE id IN (:ids)")
    suspend fun deleteScenariosByIds(ids: List<String>)
}
