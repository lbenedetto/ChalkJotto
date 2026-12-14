package com.benedetto.chalkjotto.game

import com.benedetto.chalkjotto.database.word.WordDao
import com.benedetto.chalkjotto.definitions.Key
import com.benedetto.chalkjotto.definitions.KeyState

class GameModel private constructor(
        var keys: HashMap<Char, Key>,
        var gameState: GameState,
        private val words: WordDao,
        /** Words of this length in any target tier, the "lucky win" odds. */
        val luckyWinOdds: Int) {
    var enteredWord = StringBuilder()

    var numSeconds: Long
        get() = gameState.numSeconds
        set(value) {
            gameState.numSeconds = value
        }

    var numGuesses: Long
        get() = gameState.numGuesses
        set(value) {
            gameState.numGuesses = value
        }

    var isGameOver: Boolean
        get() = gameState.isGameOver
        set(value) {
            gameState.isGameOver = value
        }

    var targetWord: String?
        get() = gameState.targetWord
        set(value) {
            gameState.targetWord = value
        }

    fun updateState(key: Key, newState: KeyState) {
        when(key.state) {
            KeyState.MAYBE -> gameState.yellowLetters.remove(key.letter)
            KeyState.MAYBE_BLUE -> gameState.blueLetters.remove(key.letter)
            KeyState.MAYBE_PINK -> gameState.pinkLetters.remove(key.letter)
            KeyState.YES -> gameState.greenLetters.remove(key.letter)
            KeyState.NO -> gameState.redLetters.remove(key.letter)
            KeyState.BLANK -> {} // Do nothing
        }

        when(newState) {
            KeyState.MAYBE -> gameState.yellowLetters.add(key.letter)
            KeyState.MAYBE_BLUE -> gameState.blueLetters.add(key.letter)
            KeyState.MAYBE_PINK -> gameState.pinkLetters.add(key.letter)
            KeyState.YES -> gameState.greenLetters.add(key.letter)
            KeyState.NO -> gameState.redLetters.add(key.letter)
            KeyState.BLANK -> {} // Do nothing
        }

        key.updateState(newState)
    }

    suspend fun isValidWord(word: String): Boolean = words.isValid(word.uppercase())

    fun clearEnteredWord() {
        enteredWord = StringBuilder()
    }

    fun getNumberOfMatchingLetters(guess: String): Int {
        var matchCount = 0
        guess.toCharArray()
                .distinct()
                .forEach { letter ->
                    if (targetWord!!.contains(letter)) {
                        matchCount++
                    }
                }
        return matchCount
    }

    fun isAnagram(guess: String): Boolean = gameState.isAnagramOfTarget(guess)

    companion object {
        /** Picks a target word if the game has none yet. */
        suspend fun load(keys: HashMap<Char, Key>, gameState: GameState, words: WordDao): GameModel {
            if (gameState.targetWord == null) {
                gameState.targetWord = words.randomTarget(gameState.wordLength, gameState.wordDifficulty)
                    ?: error("No ${gameState.wordLength}-letter target words for difficulty ${gameState.wordDifficulty}")
            }
            return GameModel(keys, gameState, words, words.targetCount(gameState.wordLength))
        }
    }
}
