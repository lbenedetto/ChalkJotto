package com.benedetto.chalkjotto.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.benedetto.chalkjotto.database.achievement.Achievement
import com.benedetto.chalkjotto.database.achievement.AchievementDao
import com.benedetto.chalkjotto.database.achievement.AchievementId
import com.benedetto.chalkjotto.database.challenge.SolvedChallenge
import com.benedetto.chalkjotto.database.challenge.SolvedChallengeDao
import com.benedetto.chalkjotto.database.gamerecord.GameRecord
import com.benedetto.chalkjotto.database.gamerecord.GameRecordDao

class Converters {
    @TypeConverter
    fun fromAchievementId(value: AchievementId): String = value.name

    @TypeConverter
    fun toAchievementId(value: String): AchievementId = AchievementId.valueOf(value)
}

@Database(entities = [GameRecord::class, Achievement::class, SolvedChallenge::class], version = 3, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameRecordDao(): GameRecordDao
    abstract fun achievementDao(): AchievementDao
    abstract fun solvedChallengeDao(): SolvedChallengeDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `achievements` (`id` TEXT NOT NULL, `unlockedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Achievements were never awarded in release builds, so the table is recreated rather than copied.
                // And we're changing the primary key, so can't alter table.
                db.execSQL("DROP TABLE IF EXISTS `achievements`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `achievements` (`id` TEXT NOT NULL, `difficulty` INTEGER NOT NULL, `length` INTEGER NOT NULL, `tier` INTEGER NOT NULL, `unlockedAt` INTEGER NOT NULL, PRIMARY KEY(`id`, `difficulty`, `length`, `tier`))"
                )
                db.execSQL("ALTER TABLE `game_records` ADD COLUMN `foundAnagram` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `game_records` SET `foundAnagram` = `didWin`")
                db.execSQL("ALTER TABLE `game_records` ADD COLUMN `mode` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `solved_challenges` (`wordLength` INTEGER NOT NULL, `difficulty` INTEGER NOT NULL, `target` TEXT NOT NULL, `solvedAt` INTEGER NOT NULL, PRIMARY KEY(`wordLength`, `difficulty`, `target`))"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "chalkjotto_db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { INSTANCE = it }
            }
        }
    }
}
