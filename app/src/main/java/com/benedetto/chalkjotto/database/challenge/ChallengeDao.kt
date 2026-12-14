package com.benedetto.chalkjotto.database.challenge

import androidx.room.Dao
import androidx.room.Query

@Dao
interface ChallengeDao {
    @Query(
        """
        SELECT c.id, w.length AS wordLength, c.difficulty, w.word AS target
        FROM challenges c JOIN words w ON w.id = c.targetWordId
        WHERE w.length = :wordLength AND c.difficulty = :difficulty AND (:unsolvedOnly = 0 OR c.solvedAt IS NULL)
        ORDER BY RANDOM()
        LIMIT 1
    """
    )
    suspend fun random(wordLength: Int, difficulty: Int, unsolvedOnly: Boolean): ChallengeSummary?

    @Query(
        """
        SELECT c.id, w.length AS wordLength, c.difficulty, w.word AS target
        FROM challenges c JOIN words w ON w.id = c.targetWordId
        WHERE c.id = :id
    """
    )
    suspend fun get(id: Long): ChallengeSummary?

    @Query(
        """
        SELECT w.word FROM challenge_guesses g JOIN words w ON w.id = g.wordId
        WHERE g.challengeId = :challengeId
        ORDER BY g.position
    """
    )
    suspend fun guesses(challengeId: Long): List<String>

    @Query(
        """
        SELECT COUNT(*) AS total, COUNT(c.solvedAt) AS solved
        FROM challenges c JOIN words w ON w.id = c.targetWordId
        WHERE w.length = :wordLength AND c.difficulty = :difficulty
    """
    )
    suspend fun progress(wordLength: Int, difficulty: Int): ChallengeProgress

    @Query("UPDATE challenges SET solvedAt = :solvedAt WHERE id = :id AND solvedAt IS NULL")
    suspend fun markSolved(id: Long, solvedAt: Long)
}
