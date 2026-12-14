package com.benedetto.chalkjotto.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.concurrent.atomic.AtomicBoolean
import com.benedetto.chalkjotto.database.achievement.Achievement
import com.benedetto.chalkjotto.database.achievement.AchievementDao
import com.benedetto.chalkjotto.database.achievement.AchievementId
import com.benedetto.chalkjotto.database.challenge.ChallengeBoard
import com.benedetto.chalkjotto.database.challenge.ChallengeDao
import com.benedetto.chalkjotto.database.challenge.ChallengeGuess
import com.benedetto.chalkjotto.database.content.ContentImport
import com.benedetto.chalkjotto.database.content.ContentVersion
import com.benedetto.chalkjotto.database.gamerecord.GameRecord
import com.benedetto.chalkjotto.database.gamerecord.GameRecordDao
import com.benedetto.chalkjotto.database.session.GameSessionDao
import com.benedetto.chalkjotto.database.session.GameSessionRow
import com.benedetto.chalkjotto.database.word.Word
import com.benedetto.chalkjotto.database.word.WordDao

class Converters {
    @TypeConverter
    fun fromAchievementId(value: AchievementId): String = value.name

    @TypeConverter
    fun toAchievementId(value: String): AchievementId = AchievementId.valueOf(value)
}

@Database(
    entities = [
        GameRecord::class, Achievement::class,
        Word::class, ChallengeBoard::class, ChallengeGuess::class, ContentVersion::class, GameSessionRow::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameRecordDao(): GameRecordDao
    abstract fun achievementDao(): AchievementDao
    abstract fun challengeDao(): ChallengeDao
    abstract fun wordDao(): WordDao
    abstract fun gameSessionDao(): GameSessionDao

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
                // Content tables, filled by ContentImport when the database opens
                db.execSQL("CREATE TABLE IF NOT EXISTS `words` (`id` INTEGER NOT NULL, `word` TEXT NOT NULL, `length` INTEGER NOT NULL, `tier` INTEGER, `isogram` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_words_word` ON `words` (`word`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_words_length_tier_isogram` ON `words` (`length`, `tier`, `isogram`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `challenges` (`id` INTEGER NOT NULL, `targetWordId` INTEGER NOT NULL, `difficulty` INTEGER NOT NULL, `solvedAt` INTEGER, PRIMARY KEY(`id`), FOREIGN KEY(`targetWordId`) REFERENCES `words`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_challenges_targetWordId_difficulty` ON `challenges` (`targetWordId`, `difficulty`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `challenge_guesses` (`challengeId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `wordId` INTEGER NOT NULL, PRIMARY KEY(`challengeId`, `position`), FOREIGN KEY(`challengeId`) REFERENCES `challenges`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`wordId`) REFERENCES `words`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_challenge_guesses_wordId` ON `challenge_guesses` (`wordId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `content_version` (`id` INTEGER NOT NULL, `version` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                // Saved games in SharedPreferences are not carried over
                db.execSQL("CREATE TABLE IF NOT EXISTS `game_session` (`id` INTEGER NOT NULL, `state` TEXT NOT NULL, `allowSettingRecords` INTEGER NOT NULL, `lessonId` TEXT, `challengeId` INTEGER, `friendChallenge` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            }
        }

        private val warmedUp = AtomicBoolean(false)

        /**
         * Opens the database in the background, once per process. The first open runs [ContentImport], which after
         * an update rewrites every word and board; doing that early keeps it off the path of the first game.
         */
        fun warmUp(context: Context) {
            if (!warmedUp.compareAndSet(false, true)) return
            val app = context.applicationContext
            Thread({ getInstance(app).openHelper.writableDatabase }, "AppDatabase.warmUp").start()
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "chalkjotto_db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .addCallback(ContentImport(context))
                    .build().also { INSTANCE = it }
            }
        }
    }
}
