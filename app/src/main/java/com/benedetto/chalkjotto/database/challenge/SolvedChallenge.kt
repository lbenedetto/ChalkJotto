package com.benedetto.chalkjotto.database.challenge

import androidx.room.Entity

/** A challenge board the player has solved. Keyed by word, not file position, so regenerating boards keeps progress. */
@Entity(tableName = "solved_challenges", primaryKeys = ["wordLength", "difficulty", "target"])
data class SolvedChallenge(
    val wordLength: Int,
    val difficulty: Int,
    val target: String,
    val solvedAt: Long
)
