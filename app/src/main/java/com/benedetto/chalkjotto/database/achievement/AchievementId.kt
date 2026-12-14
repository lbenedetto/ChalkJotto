package com.benedetto.chalkjotto.database.achievement

import com.benedetto.chalkjotto.R

/**
 * @param shortDescriptions [ difficulty ][ length - 4 ], difficulties: 0=Normal, 1=Hard, 2=Insane, lengths: 4–7
 * @param thresholds [ difficulty ][ length - 4 ][ tier ] threshold value (seconds or guesses); tiers: 0=Bronze, 1=Silver, 2=Gold
 */
enum class AchievementId(
    val isUnique: Boolean = true,
    val shortDescription: Int = 0,
    val shortDescriptions: Array<Array<Int>> = emptyArray(),
    val longDescription: Int = 0,
    val requirement: Int = 0,
    val longDescriptions: Array<Int> = emptyArray(),
    val baseDrawable: Int,
    val sectionTitle: Int = 0,
    val thresholds: Array<Array<Array<Int>>> = emptyArray(),
) {
    READ_TUTORIAL(
        isUnique = true,
        shortDescription = R.string.achievement_tutorial_short,
        longDescription = R.string.achievement_tutorial_long,
        requirement = R.string.achievement_tutorial_requirement,
        baseDrawable = R.drawable.achievement_win
    ),
    COMPLETE_LESSON_1(
        isUnique = true,
        shortDescription = R.string.achievement_lesson_1_short,
        longDescription = R.string.achievement_lesson_1_long,
        requirement = R.string.achievement_lesson_1_requirement,
        baseDrawable = R.drawable.achievement_win
    ),
    COMPLETE_LESSON_2(
        isUnique = true,
        shortDescription = R.string.achievement_lesson_2_short,
        longDescription = R.string.achievement_lesson_2_long,
        requirement = R.string.achievement_lesson_2_requirement,
        baseDrawable = R.drawable.achievement_win
    ),
    COMPLETE_LESSON_3(
        isUnique = true,
        shortDescription = R.string.achievement_lesson_3_short,
        longDescription = R.string.achievement_lesson_3_long,
        requirement = R.string.achievement_lesson_3_requirement,
        baseDrawable = R.drawable.achievement_win
    ),
    COMPLETE_LESSON_4(
        isUnique = true,
        shortDescription = R.string.achievement_lesson_4_short,
        longDescription = R.string.achievement_lesson_4_long,
        requirement = R.string.achievement_lesson_4_requirement,
        baseDrawable = R.drawable.achievement_win
    ),
    COMPLETE_LESSON_5(
        isUnique = true,
        shortDescription = R.string.achievement_lesson_5_short,
        longDescription = R.string.achievement_lesson_5_long,
        requirement = R.string.achievement_lesson_5_requirement,
        baseDrawable = R.drawable.achievement_win
    ),
    COMPLETE_LESSON_6(
        isUnique = true,
        shortDescription = R.string.achievement_lesson_6_short,
        longDescription = R.string.achievement_lesson_6_long,
        requirement = R.string.achievement_lesson_6_requirement,
        baseDrawable = R.drawable.achievement_win
    ),
    COMPLETE_LESSON_7(
        isUnique = true,
        shortDescription = R.string.achievement_lesson_7_short,
        longDescription = R.string.achievement_lesson_7_long,
        requirement = R.string.achievement_lesson_7_requirement,
        baseDrawable = R.drawable.achievement_win
    ),
    LUCKY(
        isUnique = true,
        shortDescription = R.string.achievement_lucky_short,
        longDescription = R.string.achievement_lucky_long,
        requirement = R.string.achievement_lucky_requirement,
        baseDrawable = R.drawable.achievement_lucky
    ),
    GIVE_UP(
        isUnique = true,
        shortDescription = R.string.achievement_give_up_short,
        longDescription = R.string.achievement_give_up_long,
        requirement = R.string.achievement_give_up_requirement,
        baseDrawable = R.drawable.achievement_unknown
    ),
    WIN(
        isUnique = false,
        shortDescriptions = arrayOf(
            arrayOf(
                R.string.achievement_win_normal_4_short,
                R.string.achievement_win_normal_5_short,
                R.string.achievement_win_normal_6_short,
                R.string.achievement_win_normal_7_short
            ),
            arrayOf(
                R.string.achievement_win_hard_4_short,
                R.string.achievement_win_hard_5_short,
                R.string.achievement_win_hard_6_short,
                R.string.achievement_win_hard_7_short
            ),
            arrayOf(
                R.string.achievement_win_insane_4_short,
                R.string.achievement_win_insane_5_short,
                R.string.achievement_win_insane_6_short,
                R.string.achievement_win_insane_7_short
            ),
        ),
        longDescriptions = arrayOf(
            R.string.achievement_win_normal_long,
            R.string.achievement_win_hard_long,
            R.string.achievement_win_insane_long
        ),
        baseDrawable = R.drawable.achievement_win,
        sectionTitle = R.string.achievement_win_title
    ),
    FAST(
        isUnique = false,
        shortDescriptions = arrayOf(
            arrayOf(
                R.string.achievement_fast_normal_4_short,
                R.string.achievement_fast_normal_5_short,
                R.string.achievement_fast_normal_6_short,
                R.string.achievement_fast_normal_7_short
            ),
            arrayOf(
                R.string.achievement_fast_hard_4_short,
                R.string.achievement_fast_hard_5_short,
                R.string.achievement_fast_hard_6_short,
                R.string.achievement_fast_hard_7_short
            ),
            arrayOf(
                R.string.achievement_fast_insane_4_short,
                R.string.achievement_fast_insane_5_short,
                R.string.achievement_fast_insane_6_short,
                R.string.achievement_fast_insane_7_short
            ),
        ),
        longDescriptions = arrayOf(
            R.string.achievement_fast_normal_long,
            R.string.achievement_fast_hard_long,
            R.string.achievement_fast_insane_long
        ),
        baseDrawable = R.drawable.achievement_fast,
        sectionTitle = R.string.achievement_fast_title,
        // seconds to win, keyed by [difficulty][wordLength - 4][tier]
        thresholds = arrayOf(
            /* normal */ arrayOf(arrayOf(120, 60, 45), arrayOf(150, 75, 55), arrayOf(210, 105, 75), arrayOf(270, 135, 100)),
            /* hard */   arrayOf(arrayOf(150, 75, 55), arrayOf(180, 90, 70), arrayOf(270, 135, 95), arrayOf(330, 165, 125)),
            /* insane */ arrayOf(arrayOf(180, 90, 65), arrayOf(240, 105, 85), arrayOf(300, 150, 115), arrayOf(420, 210, 150)),
        ),
    ),
    EFFICIENT(
        isUnique = false,
        shortDescriptions = arrayOf(
            arrayOf(
                R.string.achievement_efficient_normal_4_short,
                R.string.achievement_efficient_normal_5_short,
                R.string.achievement_efficient_normal_6_short,
                R.string.achievement_efficient_normal_7_short
            ),
            arrayOf(
                R.string.achievement_efficient_hard_4_short,
                R.string.achievement_efficient_hard_5_short,
                R.string.achievement_efficient_hard_6_short,
                R.string.achievement_efficient_hard_7_short
            ),
            arrayOf(
                R.string.achievement_efficient_insane_4_short,
                R.string.achievement_efficient_insane_5_short,
                R.string.achievement_efficient_insane_6_short,
                R.string.achievement_efficient_insane_7_short
            ),
        ),
        longDescriptions = arrayOf(
            R.string.achievement_efficient_normal_long,
            R.string.achievement_efficient_hard_long,
            R.string.achievement_efficient_insane_long
        ),
        baseDrawable = R.drawable.achievement_efficient,
        sectionTitle = R.string.achievement_efficient_title,
        // guesses to win, keyed by [difficulty][wordLength - 4][tier]
        thresholds = arrayOf(
            /* normal */ arrayOf(arrayOf(11, 9, 7), arrayOf(10, 8, 6), arrayOf(12, 9, 6), arrayOf(12, 9, 6)),
            /* hard */   arrayOf(arrayOf(11, 9, 7), arrayOf(10, 8, 6), arrayOf(12, 9, 6), arrayOf(12, 9, 6)),
            /* insane */ arrayOf(arrayOf(12, 10, 8), arrayOf(11, 9, 7), arrayOf(13, 10, 7), arrayOf(13, 10, 7)),
        ),
    ),
    CHALLENGE(
        isUnique = false,
        shortDescriptions = arrayOf(
            arrayOf(
                R.string.achievement_challenge_normal_4_short,
                R.string.achievement_challenge_normal_5_short,
                R.string.achievement_challenge_normal_6_short,
                R.string.achievement_challenge_normal_7_short
            ),
            arrayOf(
                R.string.achievement_challenge_hard_4_short,
                R.string.achievement_challenge_hard_5_short,
                R.string.achievement_challenge_hard_6_short,
                R.string.achievement_challenge_hard_7_short
            ),
            arrayOf(
                R.string.achievement_challenge_insane_4_short,
                R.string.achievement_challenge_insane_5_short,
                R.string.achievement_challenge_insane_6_short,
                R.string.achievement_challenge_insane_7_short
            ),
        ),
        baseDrawable = R.drawable.achievement_win,
        sectionTitle = R.string.achievement_challenge_title,
        // challenges solved (more is better), keyed by [difficulty][wordLength - 4][tier]
        thresholds = Array(3) { Array(4) { arrayOf(1, 10, 50) } },
    ),
    ;

    val isTiered: Boolean get() = thresholds.isNotEmpty()

    fun levels(difficulty: Int, length: Int): List<Achievement> =
        if (isTiered) TIERS.map { Achievement(this, difficulty, length, it) }
        else listOf(Achievement(this, difficulty, length))

    fun threshold(difficulty: Int, wordLength: Int, tier: Int): Long =
        thresholds.getOrNull(difficulty)?.getOrNull(wordLength - 4)?.getOrNull(tier)?.toLong() ?: 0L

    companion object {
        /** Bronze, Silver, Gold */
        val TIERS = 0..2
    }
}
