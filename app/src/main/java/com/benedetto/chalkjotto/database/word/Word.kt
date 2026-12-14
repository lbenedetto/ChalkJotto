package com.benedetto.chalkjotto.database.word

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A valid guess, copied from `assets/content.db` (see [com.benedetto.chalkjotto.database.content.ContentImport]).
 * [tier] is the [com.benedetto.chalkjotto.definitions.Difficulty] ordinal it can be a target for, or null if it is
 * only accepted as a guess. [isogram]: no repeated letters, the rule for targets and challenge guesses.
 */
@Entity(
    tableName = "words",
    indices = [Index(value = ["word"], unique = true), Index(value = ["length", "tier", "isogram"])]
)
data class Word(
    @PrimaryKey val id: Long,
    val word: String,
    val length: Int,
    val tier: Int?,
    val isogram: Boolean
)
