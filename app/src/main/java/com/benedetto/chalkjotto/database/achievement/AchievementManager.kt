package com.benedetto.chalkjotto.database.achievement

import com.benedetto.chalkjotto.database.achievement.AchievementId.EFFICIENT
import com.benedetto.chalkjotto.database.achievement.AchievementId.FAST
import com.benedetto.chalkjotto.database.analytics.AnalyticsManager
import com.benedetto.chalkjotto.game.GameState

object AchievementManager {

    suspend fun checkAndUnlock(game: GameState, dao: AchievementDao): List<Achievement> {
        if (!game.allowSettingRecords) return emptyList()

        if (!game.didWin && game.numGuesses >= 1 && game.hasDeductions()) {
            return listOfNotNull(awardSimple(AchievementId.GIVE_UP, dao))
        }

        if (!game.didWin) return emptyList()

        val unlocked = mutableListOf<Achievement>()
        unlock(dao, Achievement.create(AchievementId.WIN, game))?.let { unlocked.add(it) }
        unlockTiers(FAST, game.wordDifficulty, game.wordLength, dao) { game.numSeconds <= it }?.let { unlocked.add(it) }
        if (!game.isInOvertime()) unlocked += checkLettersFound(game, dao)
        return unlocked
    }

    suspend fun checkLettersFound(game: GameState, dao: AchievementDao): List<Achievement> {
        if (!game.allowSettingRecords) return emptyList()
        val unlocked = mutableListOf<Achievement>()
        unlockTiers(EFFICIENT, game.wordDifficulty, game.wordLength, dao) { game.numGuesses <= it }?.let { unlocked.add(it) }
        if (game.numGuesses == 1L) {
            unlock(dao, Achievement(AchievementId.LUCKY))?.let { unlocked.add(it) }
        }
        return unlocked
    }

    /** Unlocks every tier of [id] whose threshold is [reached], returning the highest newly unlocked one. */
    private suspend fun unlockTiers(
        id: AchievementId,
        difficulty: Int,
        wordLength: Int,
        dao: AchievementDao,
        reached: (threshold: Long) -> Boolean
    ): Achievement? {
        return AchievementId.TIERS
            .filter { tier -> reached(id.threshold(difficulty, wordLength, tier)) }
            .mapNotNull { tier -> unlock(dao, Achievement(id, difficulty, wordLength, tier)) }
            .lastOrNull()
    }

    /** Unlocks every CHALLENGE tier reached by having solved [solvedCount] boards of this length and difficulty. */
    suspend fun checkChallenges(wordLength: Int, difficulty: Int, solvedCount: Int, dao: AchievementDao): List<Achievement> =
        listOfNotNull(unlockTiers(AchievementId.CHALLENGE, difficulty, wordLength, dao) { solvedCount >= it })

    suspend fun awardSimple(id: AchievementId, dao: AchievementDao): Achievement? {
        return unlock(dao, Achievement(id))
    }

    /** Unlocks [achievement] if it is new, and reports it to analytics. Returns it only when newly unlocked. */
    private suspend fun unlock(dao: AchievementDao, achievement: Achievement): Achievement? {
        return dao.unlock(achievement)?.also { AnalyticsManager.uploadAchievement(it) }
    }
}
