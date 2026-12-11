package com.benedetto.chalkjotto.database.analytics

import android.util.Log
import com.benedetto.chalkjotto.database.gamerecord.GameRecord
import com.benedetto.chalkjotto.definitions.DataManager
import com.google.firebase.firestore.FirebaseFirestore
object AnalyticsManager {
    private const val TAG = "AnalyticsManager"

    fun upload(record: GameRecord) {
        if (!DataManager.analyticsEnabled) return
        FirebaseFirestore.getInstance()
            .collection("game_records")
            .add(
                mapOf(
                    "difficulty" to record.difficulty,
                    "wordLength" to record.wordLength,
                    "numGuesses" to record.numGuesses,
                    "numSeconds" to record.numSeconds,
                    "didWin" to record.didWin,
                    "foundAnagram" to record.foundAnagram
                )
            )
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to upload game record", e)
            }
    }
}
