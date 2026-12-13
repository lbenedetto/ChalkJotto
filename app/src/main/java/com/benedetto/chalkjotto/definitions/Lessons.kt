package com.benedetto.chalkjotto.definitions

import android.content.Context
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.database.achievement.AchievementId
import com.benedetto.chalkjotto.game.GameState

class Lesson(
    val id: String,
    val description: Int,
    val fullText: Int,
    val achievement: AchievementId?,
    private val state: () -> GameState
) {
    fun newGameState(): GameState = state()

    val allowsNewGuesses: Boolean get() = state().allowNewGuesses

    fun explanation(context: Context): String {
        val text = context.getString(fullText)
        return if (allowsNewGuesses) text
        else text + "\n\n" + context.getString(R.string.lesson_no_new_guesses_explanation)
    }
}

object Lessons {
    val all: List<Lesson> = listOf(
        Lesson(
            "READ_CLUE",
            R.string.lesson_read_clue,
            R.string.lesson_read_clue_explanation,
            AchievementId.COMPLETE_LESSON_1
        ) {
            puzzleState(target = "WORK", guesses = listOf("KNOW", "KEPT", "PARK", "MANY"), allowNewGuesses = false)
        },
        Lesson(
            "ONE_LETTER_SWAP",
            R.string.lesson_one_letter_swap,
            R.string.lesson_one_letter_swap_explanation,
            AchievementId.COMPLETE_LESSON_2
        ) {
            puzzleState(target = "COME", guesses = listOf("ROCK", "RACK", "CAME"), allowNewGuesses = false)
        },
        Lesson(
            "COUNT_LETTERS",
            R.string.lesson_count_letters,
            R.string.lesson_count_letters_explanation,
            AchievementId.COMPLETE_LESSON_3
        ) {
            puzzleState(
                target = "FARM",
                guesses = listOf("FROM", "INTO", "PAGE", "CHAR"),
                green = "FRM",
                allowNewGuesses = false
            )
        },
        Lesson(
            "OVERLAP",
            R.string.lesson_overlap,
            R.string.lesson_overlap_explanation,
            AchievementId.COMPLETE_LESSON_4
        ) {
            puzzleState(target = "DEAN", guesses = listOf("DENY", "HAND", "BETA"), allowNewGuesses = false)
        },
        Lesson(
            "CHAIN",
            R.string.lesson_chain,
            R.string.lesson_chain_explanation,
            AchievementId.COMPLETE_LESSON_5
        ) {
            puzzleState(
                target = "MARK",
                guesses = listOf("DUTY", "USER", "MASK", "MAKE"),
                allowNewGuesses = false
            )
        },
        Lesson(
            "STRONG_START",
            R.string.lesson_strong_start,
            R.string.lesson_strong_start_explanation,
            AchievementId.COMPLETE_LESSON_6
        ) {
            puzzleState(
                target = "RACED",
                guesses = listOf("VIXEN", "FJORD", "GLYPH", "TOMBS", "QUACK")
            )
        },
        Lesson(
            "MAXIMAL_INFO",
            R.string.lesson_maximize_information,
            R.string.lesson_maximize_information_explanation,
            AchievementId.COMPLETE_LESSON_7
        ) {
            puzzleState(
                target = "DOMES",
                guesses = listOf("GRAFT", "REAMS", "DINGO", "DRIFT"),
                yellow = "DINO"
            )
        },
    )

    fun byId(id: String?): Lesson? = all.firstOrNull { it.id == id }
}
