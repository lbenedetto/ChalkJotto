package com.benedetto.chalkjotto.database.content

import android.content.Context
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.io.File
import java.io.IOException

/**
 * Keeps the content tables (`words`, `challenges`, `challenge_guesses`) in step with `assets/content.db`,
 * written by `tools/challenge-gen`. On every open it compares the asset's `user_version` with
 * [ContentVersion]; when they differ it attaches a copy of the asset and replaces the content, carrying each
 * board's `solvedAt` over by (target word, difficulty).
 *
 * Runs in onOpen rather than in a migration because SQLite cannot ATTACH inside a transaction.
 */
class ContentImport(context: Context) : RoomDatabase.Callback() {
    private val context = context.applicationContext

    override fun onOpen(db: SupportSQLiteDatabase) {
        try {
            val bundled = bundledVersion()
            if (storedVersion(db) != bundled) import(db, bundled)
        } catch (e: Exception) {
            // Keep whatever content is there; a broken asset is a build problem, so make it visible.
            FirebaseCrashlytics.getInstance().recordException(e)
        }
    }

    /** `PRAGMA user_version`: four big-endian bytes at offset 60 of the SQLite header. */
    private fun bundledVersion(): Long {
        val header = ByteArray(HEADER_SIZE)
        context.assets.open(ASSET).use { input ->
            var read = 0
            while (read < header.size) {
                val n = input.read(header, read, header.size - read)
                if (n < 0) throw IOException("$ASSET: truncated header")
                read += n
            }
        }
        if (!header.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw IOException("$ASSET: not a SQLite file")
        return (60 until 64).fold(0L) { v, i -> (v shl 8) or (header[i].toLong() and 0xFF) }
    }

    private fun storedVersion(db: SupportSQLiteDatabase): Long? =
        db.query("SELECT version FROM content_version WHERE id = 0").use { if (it.moveToFirst()) it.getLong(0) else null }

    private fun import(db: SupportSQLiteDatabase, version: Long) {
        val copy = File(context.cacheDir, ASSET)
        context.assets.open(ASSET).use { input -> copy.outputStream().use { input.copyTo(it) } }
        try {
            db.execSQL("ATTACH DATABASE ? AS content", arrayOf(copy.path))
            try {
                db.beginTransaction()
                try {
                    REFRESH.forEach { db.execSQL(it) }
                    db.execSQL("INSERT OR REPLACE INTO main.content_version (id, version) VALUES (0, ?)", arrayOf(version))
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            } finally {
                db.execSQL("DETACH DATABASE content")
            }
        } finally {
            copy.delete()
        }
    }

    companion object {
        const val ASSET = "content.db"
        private const val HEADER_SIZE = 100
        /** "SQLite format 3" and its NUL terminator. */
        private val MAGIC = "SQLite format 3".toByteArray() + 0.toByte()

        private val REFRESH = listOf(
            """
            CREATE TEMP TABLE solved AS
            SELECT w.word, c.difficulty, c.solvedAt
            FROM main.challenges c JOIN main.words w ON w.id = c.targetWordId
            WHERE c.solvedAt IS NOT NULL
            """,
            "DELETE FROM main.challenge_guesses",
            "DELETE FROM main.challenges",
            "DELETE FROM main.words",
            """
            INSERT INTO main.words (id, word, length, tier, isogram)
            SELECT id, word, length, tier, isogram FROM content.words
            """,
            """
            INSERT INTO main.challenges (id, targetWordId, difficulty, solvedAt)
            SELECT c.id, c.targetWordId, c.difficulty, s.solvedAt
            FROM content.challenges c
            JOIN content.words w ON w.id = c.targetWordId
            LEFT JOIN temp.solved s ON s.word = w.word AND s.difficulty = c.difficulty
            """,
            """
            INSERT INTO main.challenge_guesses (challengeId, position, wordId)
            SELECT challengeId, position, wordId FROM content.challenge_guesses
            """,
            "DROP TABLE temp.solved",
        )
    }
}
