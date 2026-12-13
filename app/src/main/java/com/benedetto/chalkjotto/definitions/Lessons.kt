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
    fun newGameState(): GameState = state().apply { allowSettingRecords = false }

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
            lessonState(target = "WORK", guesses = listOf("KNOW", "KEPT", "PARK", "MANY"), allowNewGuesses = false)
        },
        Lesson(
            "ONE_LETTER_SWAP",
            R.string.lesson_one_letter_swap,
            R.string.lesson_one_letter_swap_explanation,
            AchievementId.COMPLETE_LESSON_2
        ) {
            lessonState(target = "COME", guesses = listOf("ROCK", "RACK", "CAME"), allowNewGuesses = false)
        },
        Lesson(
            "COUNT_LETTERS",
            R.string.lesson_count_letters,
            R.string.lesson_count_letters_explanation,
            AchievementId.COMPLETE_LESSON_3
        ) {
            lessonState(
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
            lessonState(target = "DEAN", guesses = listOf("DENY", "HAND", "BETA"), allowNewGuesses = false)
        },
        Lesson(
            "CHAIN",
            R.string.lesson_chain,
            R.string.lesson_chain_explanation,
            AchievementId.COMPLETE_LESSON_5
        ) {
            lessonState(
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
            lessonState(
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
            lessonState(
                target = "DOMES",
                guesses = listOf("GRAFT", "REAMS", "DINGO", "DRIFT"),
                yellow = "DINO"
            )
        },
        Lesson(
            "MASTERY_1",
            R.string.lesson_mastery_1,
            R.string.lesson_mastery_explanation,
            AchievementId.COMPLETE_LESSON_8
        ) {
            lessonState(
                target = "FUNK",
                guesses = listOf("GLUE", "LOAN", "OVEN", "SOFA", "FAKE", "FOUR"),
                allowNewGuesses = false
            )
        },
        Lesson(
            "MASTERY_2",
            R.string.lesson_mastery_2,
            R.string.lesson_mastery_explanation,
            AchievementId.COMPLETE_LESSON_9
        ) {
            lessonState(
                target = "PRIME",
                guesses = listOf("PRINT", "CORPS", "TIGER", "VIDEO", "TIMES", "CLEAN"),
                allowNewGuesses = false
            )
        },
        Lesson(
            "MASTERY_3",
            R.string.lesson_mastery_3,
            R.string.lesson_mastery_explanation,
            AchievementId.COMPLETE_LESSON_10
        ) {
            lessonState(
                target = "DRAWN",
                guesses = listOf("THIRD", "WHALE", "BLINK", "WORSE", "LARGE", "SANDY", "RIDGE"),
                allowNewGuesses = false
            )
        },
    )

    fun byId(id: String?): Lesson? = all.firstOrNull { it.id == id }

    private fun letters(s: String) = s.map { it.toString() }.toHashSet()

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

    private fun lessonState(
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
        )
    }
}
