package com.benedetto.chalkjotto.definitions

import com.benedetto.chalkjotto.game.GameState

/** Letters the in-game assistance would mark from these guesses alone, as (green, red). */
private fun autoMarks(target: String, guesses: List<String>): Pair<Set<Char>, Set<Char>> {
    val green = HashSet<Char>()
    val red = HashSet<Char>()
    guesses.forEach { guess ->
        val distinct = guess.toSet()
        val score = distinct.count { it in target }
        if (distinct.count { it in green } == score) {
            distinct.filter { it !in green }.forEach { red += it }
        }
        if (distinct.count { it !in red } == score) {
            distinct.filter { it !in red }.forEach { green += it }
        }
    }
    return green to red
}

private fun letters(s: String) = s.map { it.toString() }.toHashSet()

/** A pre-filled board (lesson or challenge): the given guesses, explicit marks, plus whatever assistance would mark. */
fun puzzleState(
    target: String,
    guesses: List<String>,
    green: String = "",
    yellow: String = "",
    red: String = "",
    allowNewGuesses: Boolean = true
): GameState {
    val [autoGreen, autoRed] = autoMarks(target, guesses)
    val explicit = (green + yellow + red).toSet()
    fun auto(set: Set<Char>) = set.filter { it !in explicit }.joinToString("")
    return GameState(
        greenLetters = letters(green + auto(autoGreen)),
        yellowLetters = letters(yellow),
        blueLetters = HashSet(),
        pinkLetters = HashSet(),
        redLetters = letters(red + auto(autoRed)),
        guessedWords = guesses.toMutableList(),
        targetWord = target,
        wordDifficulty = 0,
        wordLength = target.length,
        numSeconds = 0,
        numGuesses = 0,
        isGameOver = false,
        didWin = false,
        allowNewGuesses = allowNewGuesses,
    ).apply { allowSettingRecords = false }
}
