package com.benedetto.chalkjotto.database.challenge

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface SolvedChallengeDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(solved: SolvedChallenge)

    @Query("SELECT target FROM solved_challenges WHERE wordLength = :wordLength AND difficulty = :difficulty")
    suspend fun solvedTargets(wordLength: Int, difficulty: Int): List<String>
}
