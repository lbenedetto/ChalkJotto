package com.benedetto.chalkjotto.database.word

import androidx.room.Dao
import androidx.room.Query

@Dao
interface WordDao {
    @Query("SELECT EXISTS(SELECT 1 FROM words WHERE word = :word)")
    suspend fun isValid(word: String): Boolean

    @Query("SELECT word FROM words WHERE length = :length AND tier = :tier AND isogram = 1 ORDER BY RANDOM() LIMIT 1")
    suspend fun randomTarget(length: Int, tier: Int): String?

    /** Words of this length in any target tier. */
    @Query("SELECT COUNT(*) FROM words WHERE length = :length AND tier IS NOT NULL")
    suspend fun targetCount(length: Int): Int
}
