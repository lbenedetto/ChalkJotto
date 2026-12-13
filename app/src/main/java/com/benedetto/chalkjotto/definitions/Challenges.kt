package com.benedetto.chalkjotto.definitions

import android.content.res.Resources
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.game.GameState
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

/** A pre-generated deduction board: no new guesses, exactly one letter set fits the clues. */
class Challenge(val target: String, val guesses: List<String>, val difficulty: Int) {
    val wordLength: Int get() = target.length
    val key: String get() = "$wordLength:$difficulty:$target"

    fun newGameState(): GameState = puzzleState(target, guesses, allowNewGuesses = false).apply {
        wordDifficulty = difficulty
    }
}

class ChallengeSet(private val targets: List<String>, private val boards: List<Array<List<String>>>) {
    /** Every board at this difficulty (Normal, Hard or Insane; see [Difficulty]). */
    fun all(difficulty: Int): List<Challenge> = targets.indices
        .filter { boards[it][difficulty].isNotEmpty() }
        .map { Challenge(targets[it], boards[it][difficulty], difficulty) }
}

/**
 * Loads `res/raw/challenges_{len}.bin`, written by `tools/challenge-gen` (see its README for the format).
 * Boards reference words by line index in `top_{len}.txt`, so the file stores a CRC of that list and is
 * rejected if the list has changed since the boards were generated.
 */
object Challenges {
    private const val TIERS = 3
    private const val VERSION: Byte = 1
    private val MAGIC = "CJCH".toByteArray()
    private val cache = HashMap<Int, ChallengeSet?>()

    /** Null if the challenge data is missing or stale; the failure is reported to Crashlytics. */
    @Synchronized
    fun forLength(resources: Resources, wordLength: Int): ChallengeSet? {
        if (!cache.containsKey(wordLength)) cache[wordLength] = load(resources, wordLength)
        return cache[wordLength]
    }

    data class Key(val wordLength: Int, val difficulty: Int, val target: String)

    fun parseKey(key: String): Key? {
        val parts = key.split(":")
        if (parts.size != 3) return null
        return Key(parts[0].toIntOrNull() ?: return null, parts[1].toIntOrNull() ?: return null, parts[2])
    }

    private fun load(resources: Resources, wordLength: Int): ChallengeSet? = try {
        val (wordsId, boardsId) = when (wordLength) {
            4 -> R.raw.top_four to R.raw.challenges_four
            6 -> R.raw.top_six to R.raw.challenges_six
            7 -> R.raw.top_seven to R.raw.challenges_seven
            else -> R.raw.top_five to R.raw.challenges_five
        }
        val wordBytes = resources.openRawResource(wordsId).use { it.readBytes() }
        val words = wordBytes.decodeToString().lines().map { it.split("\t")[0].trim().uppercase() }
        val isograms = words.indices.filter { i ->
            val w = words[i]
            w.length == wordLength && w.all { it in 'A'..'Z' } && w.toSet().size == wordLength
        }
        val crc = CRC32().apply { update(wordBytes) }.value
        val buf = ByteBuffer.wrap(resources.openRawResource(boardsId).use { it.readBytes() })
            .order(ByteOrder.LITTLE_ENDIAN)
        val magic = ByteArray(4).also { buf.get(it) }
        check(magic.contentEquals(MAGIC)) { "challenges_$wordLength: bad magic" }
        check(buf.get() == VERSION) { "challenges_$wordLength: unsupported version" }
        check(buf.get().toInt() == wordLength) { "challenges_$wordLength: wrong word length" }
        check(buf.getShort().toInt() and 0xFFFF == isograms.size) { "challenges_$wordLength: target count mismatch" }
        check(buf.getInt().toLong() and 0xFFFFFFFFL == crc) { "challenges_$wordLength: word list changed, regenerate" }
        val boards = isograms.map {
            Array(TIERS) {
                val k = buf.get().toInt() and 0xFF
                List(k) { words[buf.getShort().toInt() and 0xFFFF] }
            }
        }
        check(!buf.hasRemaining()) { "challenges_$wordLength: trailing bytes" }
        ChallengeSet(isograms.map { words[it] }, boards)
    } catch (e: Exception) {
        FirebaseCrashlytics.getInstance().recordException(e)
        null
    }
}
