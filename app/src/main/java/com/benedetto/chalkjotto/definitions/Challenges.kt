package com.benedetto.chalkjotto.definitions

import com.benedetto.chalkjotto.database.challenge.ChallengeDao
import com.benedetto.chalkjotto.game.GameState

/** A pre-generated deduction board: no new guesses, exactly one letter set fits the clues. */
class Challenge(val id: Long, val target: String, val guesses: List<String>, val difficulty: Int) {
    fun newGameState(): GameState = puzzleState(target, guesses, allowNewGuesses = false).apply {
        wordDifficulty = difficulty
    }
}

/** A random board, unsolved if any are left; null if there are none at this length and difficulty. */
suspend fun ChallengeDao.randomChallenge(wordLength: Int, difficulty: Int): Challenge? {
    val summary = random(wordLength, difficulty, unsolvedOnly = true)
        ?: random(wordLength, difficulty, unsolvedOnly = false)
        ?: return null
    return Challenge(summary.id, summary.target, guesses(summary.id), summary.difficulty)
}
