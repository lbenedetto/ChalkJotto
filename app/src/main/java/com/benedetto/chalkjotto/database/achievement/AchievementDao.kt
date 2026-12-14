package com.benedetto.chalkjotto.database.achievement

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface AchievementDao {
    /** Returns the new row id, or -1 if it was already unlocked. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun save(achievement: Achievement): Long

    suspend fun unlock(achievement: Achievement): Achievement? =
        achievement.takeIf { save(it) != -1L }

    @Query("SELECT * FROM achievements")
    suspend fun getAll(): List<Achievement>
}
