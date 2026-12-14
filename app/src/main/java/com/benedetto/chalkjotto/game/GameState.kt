package com.benedetto.chalkjotto.game

import com.benedetto.chalkjotto.definitions.KeyState
import com.benedetto.chalkjotto.definitions.decrypt
import com.benedetto.chalkjotto.definitions.encrypt
import com.google.android.gms.common.util.Base64Utils
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.serialization.*
import kotlinx.serialization.json.Json

@Serializable
data class GameState(
    @SerialName("y")
    var greenLetters: HashSet<String>,
    @SerialName("m")
    var yellowLetters: HashSet<String>,
    @SerialName("b")
    var blueLetters: HashSet<String>,
    @SerialName("p")
    var pinkLetters: HashSet<String>,
    @SerialName("n")
    var redLetters: HashSet<String>,
    @SerialName("w")
    var guessedWords: MutableList<String>,
    @SerialName("t")
    var targetWord: String?,
    @SerialName("d")
    var wordDifficulty: Int,
    @SerialName("l")
    val wordLength: Int,
    @SerialName("s")
    var numSeconds: Long,
    @SerialName("ng")
    var numGuesses: Long,
    @SerialName("o")
    var isGameOver: Boolean,
    @SerialName("dw")
    var didWin: Boolean,
    @SerialName("a")
    var allowNewGuesses: Boolean,
    @Transient
    var allowSettingRecords: Boolean = true
) {

    fun lettersFor(state: KeyState): MutableSet<String>? = when (state) {
        KeyState.YES -> greenLetters
        KeyState.MAYBE -> yellowLetters
        KeyState.MAYBE_BLUE -> blueLetters
        KeyState.MAYBE_PINK -> pinkLetters
        KeyState.NO -> redLetters
        KeyState.BLANK -> null
    }

    fun hasDeductions(): Boolean = KeyState.entries.any { lettersFor(it)?.isNotEmpty() == true }

    /**
     * Sanitize a saved game state for use as challenge
     */
    fun sanitize() {
        didWin = false
        isGameOver = false
        numSeconds = 0
        numGuesses = 0
    }

    fun isAnagramOfTarget(word: String): Boolean {
        val target = targetWord ?: return false
        return target.toCharArray().sorted() == word.toCharArray().sorted()
    }

    private fun firstAnagramIndex(): Int = guessedWords.indexOfFirst(::isAnagramOfTarget)

    fun isInOvertime(): Boolean = allowSettingRecords && firstAnagramIndex() >= 0

    val overtimeGuesses: Long
        get() = if (isInOvertime()) (guessedWords.size - firstAnagramIndex() - 1).toLong() else 0L

    companion object {
        fun newGame(wordDifficulty: Int, wordLength: Int): GameState {
            return GameState(
                greenLetters = HashSet(),
                yellowLetters = HashSet(),
                blueLetters = HashSet(),
                pinkLetters = HashSet(),
                redLetters = HashSet(),
                guessedWords = ArrayList(),
                targetWord = null,
                wordDifficulty = wordDifficulty,
                wordLength = wordLength,
                numSeconds = 0,
                numGuesses = 0,
                isGameOver = false,
                didWin = false,
                allowNewGuesses = true
            )
        }

        fun fromPayload(payload: String): GameState? {
            return try {
                val json = Base64Utils.decodeUrlSafe(payload).decodeToString()
                val state: GameState = Json.decodeFromString(json)
                state.targetWord = decrypt(state.targetWord!!)
                return state
            } catch (e: Exception) {
                FirebaseCrashlytics.getInstance().recordException(e)
                null
            }
        }
    }

    fun toPayload() : String {
        targetWord = encrypt(targetWord!!)
        val jsonShareState = Json.encodeToString(this)
        return Base64Utils.encodeUrlSafe(jsonShareState.toByteArray())
    }

    fun createShareInstance(
        shareGuesses: Boolean,
        shareDeductions: Boolean,
        allowNewGuesses: Boolean
    ) : GameState {
        if (!allowNewGuesses && !shareGuesses && !shareDeductions) {
            throw IllegalStateException("Cannot discard guesses and block new guesses")
        }
        return GameState(
            greenLetters = if (shareDeductions) greenLetters else HashSet(),
            yellowLetters = if (shareDeductions) yellowLetters else HashSet(),
            blueLetters = if (shareDeductions) blueLetters else HashSet(),
            pinkLetters = if (shareDeductions) pinkLetters else HashSet(),
            redLetters = if (shareDeductions) redLetters else HashSet(),
            guessedWords = if (shareGuesses) guessedWords else ArrayList(),
            targetWord = targetWord,
            wordDifficulty = wordDifficulty,
            wordLength = wordLength,
            numSeconds = numSeconds,
            numGuesses = numGuesses,
            isGameOver = isGameOver,
            didWin = didWin,
            allowNewGuesses = allowNewGuesses
        )
    }
}