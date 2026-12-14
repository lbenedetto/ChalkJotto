package com.benedetto.chalkjotto.game

import com.benedetto.chalkjotto.database.session.GameSession
import com.benedetto.chalkjotto.database.word.WordDao
import com.benedetto.chalkjotto.definitions.Key
import com.benedetto.chalkjotto.definitions.KeyState

class GameModel private constructor(
        var keys: HashMap<Char, Key>,
        val session: GameSession,
        private val words: WordDao,
        /** Words of this length in any target tier, the "lucky win" odds. */
        val luckyWinOdds: Int) {
    val gameState get() = session.state
    var enteredWord = StringBuilder()

    var numSeconds by gameState::numSeconds
    var numGuesses by gameState::numGuesses
    var isGameOver by gameState::isGameOver
    var targetWord by gameState::targetWord

    fun updateState(key: Key, newState: KeyState) {
        gameState.lettersFor(key.state)?.remove(key.letter)
        gameState.lettersFor(newState)?.add(key.letter)
        key.updateState(newState)
    }

    suspend fun isValidWord(word: String): Boolean = words.isValid(word.uppercase())

    fun clearEnteredWord() {
        enteredWord = StringBuilder()
    }

    fun getNumberOfMatchingLetters(guess: String): Int = guess.toSet().count { it in targetWord!! }

    fun isAnagram(guess: String): Boolean = gameState.isAnagramOfTarget(guess)

    companion object {
        /** Picks a target word if the game has none yet. */
        suspend fun load(keys: HashMap<Char, Key>, session: GameSession, words: WordDao): GameModel {
            val gameState = session.state
            if (gameState.targetWord == null) {
                gameState.targetWord = words.randomTarget(gameState.wordLength, gameState.wordDifficulty)
                    ?: error("No ${gameState.wordLength}-letter target words for difficulty ${gameState.wordDifficulty}")
            }
            return GameModel(keys, session, words, words.targetCount(gameState.wordLength))
        }
    }
}
