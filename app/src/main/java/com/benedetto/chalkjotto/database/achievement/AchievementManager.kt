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
        unlockTiers(FAST, game.numSeconds, game, dao)?.let { unlocked.add(it) }
        if (!game.isInOvertime()) unlocked += checkLettersFound(game, dao)
        return unlocked
    }

    suspend fun checkLettersFound(game: GameState, dao: AchievementDao): List<Achievement> {
        if (!game.allowSettingRecords) return emptyList()
        val unlocked = mutableListOf<Achievement>()
        unlockTiers(EFFICIENT, game.numGuesses, game, dao)?.let { unlocked.add(it) }
        if (game.numGuesses == 1L) {
            unlock(dao, Achievement(AchievementId.LUCKY))?.let { unlocked.add(it) }
        }
        return unlocked
    }

    private suspend fun unlockTiers(id: AchievementId, value: Long, game: GameState, dao: AchievementDao): Achievement? {
        return AchievementId.TIERS
            .filter { tier -> value <= id.threshold(game.wordDifficulty, game.wordLength, tier) }
            .mapNotNull { tier -> unlock(dao, Achievement.create(id, game, tier)) }
            .lastOrNull()
    }

    /** Unlocks every CHALLENGE tier reached by having solved [solvedCount] boards of this length and difficulty. */
    suspend fun checkChallenges(wordLength: Int, difficulty: Int, solvedCount: Int, dao: AchievementDao): List<Achievement> {
        val id = AchievementId.CHALLENGE
        return listOfNotNull(
            AchievementId.TIERS
                .filter { tier -> solvedCount >= id.threshold(difficulty, wordLength, tier) }
                .mapNotNull { tier -> unlock(dao, Achievement(id, difficulty, wordLength, tier)) }
                .lastOrNull()
        )
    }

    suspend fun awardSimple(id: AchievementId, dao: AchievementDao): Achievement? {
        return unlock(dao, Achievement(id))
    }

    /** Unlocks [achievement] if it is new, and reports it to analytics. Returns it only when newly unlocked. */
    private suspend fun unlock(dao: AchievementDao, achievement: Achievement): Achievement? {
        return dao.unlock(achievement)?.also { AnalyticsManager.uploadAchievement(it) }
    }
}
