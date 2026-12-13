package com.benedetto.chalkjotto.database.achievement

import android.content.Context
import androidx.room.Entity
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.definitions.Difficulty
import com.benedetto.chalkjotto.definitions.secondsToTimeDisplay
import com.benedetto.chalkjotto.game.GameState

@Entity(tableName = "achievements", primaryKeys = ["id", "difficulty", "length", "tier"])
data class Achievement(
    val id: AchievementId,
    val difficulty: Int = -1,
    val length: Int = -1,
    val tier: Int = -1, // -1 = untiered, 0 = Bronze, 1 = Silver, 2 = Gold
    val unlockedAt: Long = System.currentTimeMillis()
) {
    fun shortDescription(context: Context): String = if (id.isUnique) {
        context.getString(id.shortDescription)
    } else {
        val name = context.getString(id.shortDescriptions[difficulty][length - 4])
        if (tier >= 0) "$name " + "★".repeat(tier + 1) else name
    }

    fun longDescription(context: Context): String = if (id.isUnique) {
        context.getString(id.longDescription)
    } else if (id == AchievementId.CHALLENGE) {
        val count = id.threshold(difficulty, length, tier).toInt()
        val difficultyName = context.getString(Difficulty.entries[difficulty].displayName)
        context.resources.getQuantityString(R.plurals.achievement_challenge_long, count, count, difficultyName, length)
    } else {
        context.getString(id.longDescriptions[difficulty], length, thresholdTime ?: id.threshold(difficulty, length, tier))
    }

    val thresholdTime: String?
        get() = if (id == AchievementId.FAST) secondsToTimeDisplay(id.threshold(difficulty, length, tier)) else null

    companion object {
        fun create(id: AchievementId, gameState: GameState, tier: Int = -1): Achievement {
            return Achievement(
                id = id,
                difficulty = gameState.wordDifficulty,
                length = gameState.wordLength,
                tier = tier
            )
        }
    }

    override fun equals(other: Any?): Boolean {
        return other is Achievement && other.id == id && other.difficulty == difficulty && other.length == length && other.tier == tier
    }

    override fun hashCode(): Int {
        return id.hashCode() + difficulty.hashCode() + length.hashCode() + tier.hashCode()
    }
}
