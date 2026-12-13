package com.benedetto.chalkjotto.database.analytics

import android.util.Log
import com.benedetto.chalkjotto.database.achievement.Achievement
import com.benedetto.chalkjotto.database.gamerecord.GameRecord
import com.benedetto.chalkjotto.definitions.DataManager
import com.google.firebase.firestore.FirebaseFirestore

/** Anonymous, opt-in gameplay analytics. Nothing here identifies the player or the device, and no timestamps are sent. */
object AnalyticsManager {
    private const val TAG = "AnalyticsManager"

    /** A classic game. */
    fun upload(record: GameRecord) {
        send(
            "game_records", mapOf(
                "difficulty" to record.difficulty,
                "wordLength" to record.wordLength,
                "numGuesses" to record.numGuesses,
                "numSeconds" to record.numSeconds,
                "didWin" to record.didWin,
                "foundAnagram" to record.foundAnagram
            )
        )
    }

    /** A challenge-mode board. [wrongGuesses] counts wrong attempts, since challenge boards block new guesses. */
    fun uploadChallenge(difficulty: Int, wordLength: Int, wrongGuesses: Long, numSeconds: Long, didWin: Boolean) {
        send(
            "challenge_records", mapOf(
                "difficulty" to difficulty,
                "wordLength" to wordLength,
                "wrongGuesses" to wrongGuesses,
                "numSeconds" to numSeconds,
                "didWin" to didWin
            )
        )
    }

    /** A lesson attempt. On lessons that block new guesses, [numGuesses] counts wrong attempts. */
    fun uploadLesson(lessonId: String, numGuesses: Long, numSeconds: Long, didWin: Boolean) {
        send(
            "lesson_records", mapOf(
                "lessonId" to lessonId,
                "numGuesses" to numGuesses,
                "numSeconds" to numSeconds,
                "didWin" to didWin
            )
        )
    }

    /** A newly unlocked achievement. Difficulty, length and tier are -1 where they don't apply. */
    fun uploadAchievement(achievement: Achievement) {
        send(
            "achievement_unlocks", mapOf(
                "achievementId" to achievement.id.name,
                "difficulty" to achievement.difficulty,
                "length" to achievement.length,
                "tier" to achievement.tier
            )
        )
    }

    private fun send(collection: String, data: Map<String, Any>) {
        if (!DataManager.analyticsEnabled) return
        FirebaseFirestore.getInstance()
            .collection(collection)
            .add(data)
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to upload to $collection", e)
            }
    }
}
