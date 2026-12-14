package com.benedetto.chalkjotto.database.session

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.benedetto.chalkjotto.game.GameState

/** The game being played, or the last one finished, and what kind of game it is. */
class GameSession(
    val state: GameState,
    /** [com.benedetto.chalkjotto.definitions.Lesson.id] when playing a lesson. */
    val lessonId: String? = null,
    /** [com.benedetto.chalkjotto.definitions.Challenge.id] when playing a challenge board. */
    val challengeId: Long? = null,
    /** A board shared by a friend; the link can be opened again. */
    val friendChallenge: Boolean = false,
) {
    /** A lesson, challenge or friend challenge: replayable, so the answer is never revealed. */
    val isPlayingPuzzle: Boolean
        get() = lessonId != null || challengeId != null || friendChallenge
}

/** [GameSession] as stored: a single row, with the state as JSON. */
@Entity(tableName = "game_session")
data class GameSessionRow(
    @PrimaryKey val id: Int = 0,
    val state: String,
    /** Kept apart because it is not part of the JSON, which is also what challenge links carry. */
    val allowSettingRecords: Boolean,
    val lessonId: String?,
    val challengeId: Long?,
    val friendChallenge: Boolean,
)

@Dao
interface GameSessionDao {
    @Query("SELECT * FROM game_session WHERE id = 0")
    suspend fun get(): GameSessionRow?

    @Upsert
    suspend fun save(row: GameSessionRow)
}
