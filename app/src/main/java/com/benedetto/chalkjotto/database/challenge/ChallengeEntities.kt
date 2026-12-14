package com.benedetto.chalkjotto.database.challenge

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.benedetto.chalkjotto.database.word.Word

/**
 * A pre-generated deduction board, copied from `assets/content.db`. [solvedAt] is the player's: a content
 * refresh carries it over to the board with the same target and difficulty.
 */
@Entity(
    tableName = "challenges",
    foreignKeys = [ForeignKey(entity = Word::class, parentColumns = ["id"], childColumns = ["targetWordId"])],
    indices = [Index(value = ["targetWordId", "difficulty"], unique = true)]
)
data class ChallengeBoard(
    @PrimaryKey val id: Long,
    val targetWordId: Long,
    val difficulty: Int,
    val solvedAt: Long?
)

/** The [position]th pre-filled guess of a challenge. */
@Entity(
    tableName = "challenge_guesses",
    primaryKeys = ["challengeId", "position"],
    foreignKeys = [
        ForeignKey(
            entity = ChallengeBoard::class,
            parentColumns = ["id"],
            childColumns = ["challengeId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(entity = Word::class, parentColumns = ["id"], childColumns = ["wordId"])
    ],
    indices = [Index("wordId")]
)
data class ChallengeGuess(
    val challengeId: Long,
    val position: Int,
    val wordId: Long
)

data class ChallengeSummary(
    val id: Long,
    val wordLength: Int,
    val difficulty: Int,
    val target: String
)

data class ChallengeProgress(
    val total: Int,
    val solved: Int
)
