package com.benedetto.chalkjotto.database.gamerecord

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

data class StatsSummary(
    val totalGames: Int,
    val wins: Int,
    val avgGuesses: Float?,
    val avgSeconds: Float?
)

data class GuessHistogramEntry(
    val numGuesses: Long,
    val count: Int
)

@Dao
interface GameRecordDao {
    @Insert
    suspend fun insert(record: GameRecord)

    @Query(
        """
        SELECT
            COUNT(*) AS totalGames,
            SUM(CASE WHEN didWin = 1 THEN 1 ELSE 0 END) AS wins,
            AVG(CASE WHEN didWin = 1 THEN numGuesses ELSE NULL END) AS avgGuesses,
            AVG(CASE WHEN didWin = 1 THEN numSeconds ELSE NULL END) AS avgSeconds
        FROM game_records
        WHERE (:difficulty IS NULL OR difficulty = :difficulty)
          AND (:wordLength IS NULL OR wordLength = :wordLength)
          AND mode = :mode
    """
    )
    suspend fun getSummary(difficulty: Int?, wordLength: Int?, mode: Int): StatsSummary

    @Query(
        """
        SELECT numGuesses, COUNT(*) AS count
        FROM game_records
        WHERE didWin = 1
          AND (:difficulty IS NULL OR difficulty = :difficulty)
          AND (:wordLength IS NULL OR wordLength = :wordLength)
          AND mode = :mode
        GROUP BY numGuesses
        ORDER BY numGuesses ASC
    """
    )
    suspend fun getGuessHistogram(difficulty: Int?, wordLength: Int?, mode: Int): List<GuessHistogramEntry>

    @Query(
        """
        SELECT * FROM game_records
        WHERE (:difficulty IS NULL OR difficulty = :difficulty)
          AND (:wordLength IS NULL OR wordLength = :wordLength)
          AND mode = :mode
          AND (:winsOnly = 0 OR didWin = 1)
        ORDER BY timestamp DESC
        LIMIT 50
    """
    )
    suspend fun getRecentRecords(difficulty: Int?, wordLength: Int?, mode: Int, winsOnly: Boolean): List<GameRecord>

    @Query(
        """
        SELECT MIN(numGuesses)
        FROM game_records
        WHERE foundAnagram = 1
          AND (:difficulty IS NULL OR difficulty = :difficulty)
          AND (:wordLength IS NULL OR wordLength = :wordLength)
          AND mode = :mode
    """
    )
    suspend fun getFewestGuesses(difficulty: Int?, wordLength: Int?, mode: Int): Long?

    @Query(
        """
        SELECT MIN(numSeconds)
        FROM game_records
        WHERE didWin = 1
          AND (:difficulty IS NULL OR difficulty = :difficulty)
          AND (:wordLength IS NULL OR wordLength = :wordLength)
          AND mode = :mode
    """
    )
    suspend fun getFastestTime(difficulty: Int?, wordLength: Int?, mode: Int): Long?

    @Query("SELECT COUNT(*) FROM game_records WHERE didWin = 1")
    suspend fun getWinCount(): Int
}
