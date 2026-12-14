package com.benedetto.chalkjotto.definitions

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

object DataManager {
    private lateinit var prefs: SharedPreferences
    private const val PREFERRED_WORD_LENGTH = "wordLength"
    private const val PREFERRED_DIFFICULTY = "difficulty"
    private const val HAS_SEEN_TUTORIAL = "hasSeenTutorial"
    private const val HAS_SEEN_RATING_PROMPT = "hasSeenRatingPrompt"
    private const val HAS_SEEN_CHALLENGE_EXPLANATION = "hasSeenChallengeExplanation"
    private const val VIBRATION_ENABLED = "vibrationEnabled"
    private const val SOUND_ENABLED = "soundEnabled"
    private const val HIGH_CONTRAST_MODE_ENABLED = "highContrastModeEnabled"
    private const val ASSISTANCE_ENABLED = "assistanceEnabled"
    /** Legacy game session keys, now in [com.benedetto.chalkjotto.database.session.GameSessions]. */
    private val SESSION_KEYS = listOf(
        "activeLesson", "activeChallengeId", "activeFriendChallenge", "gameState", "gameState_allowSettingRecords",
    )
    private const val ANALYTICS_ENABLED = "analyticsEnabled"
    private const val KEY_SIZES = "keySizes"
    private const val ANALYTICS_CONSENT_SHOWN = "analyticsConsentShown"

    var initialized = false

    fun init(context: Context) {
        if (initialized) {
            return
        }
        prefs = context.getSharedPreferences("UserData", Context.MODE_PRIVATE)
        if (SESSION_KEYS.any(prefs::contains)) prefs.edit { SESSION_KEYS.forEach(::remove) }
        initialized = true
    }

    var hasSeenTutorial: Boolean
        get() = prefs.getBoolean(HAS_SEEN_TUTORIAL, false)
        set(value) = put(HAS_SEEN_TUTORIAL, value)

    var wordLength: Int
        get() = prefs.getInt(PREFERRED_WORD_LENGTH, 5)
        set(value) = put(PREFERRED_WORD_LENGTH, value)

    var difficulty: Int
        get() = prefs.getInt(PREFERRED_DIFFICULTY, 0)
        set(value) = put(PREFERRED_DIFFICULTY, value)

    var vibrationEnabled: Boolean
        get() = prefs.getBoolean(VIBRATION_ENABLED, true)
        set(value) = put(VIBRATION_ENABLED, value)

    var soundEnabled: Boolean
        get() = prefs.getBoolean(SOUND_ENABLED, true)
        set(value) = put(SOUND_ENABLED, value)

    var highContrastModeEnabled: Boolean
        get() = prefs.getBoolean(HIGH_CONTRAST_MODE_ENABLED, false)
        set(value) = put(HIGH_CONTRAST_MODE_ENABLED, value)

    var assistance: Boolean
        get() = prefs.getBoolean(ASSISTANCE_ENABLED, true)
        set(value) = put(ASSISTANCE_ENABLED, value)

    var hasSeenRatingPrompt: Boolean
        get() = prefs.getBoolean(HAS_SEEN_RATING_PROMPT, false)
        set(value) = put(HAS_SEEN_RATING_PROMPT, value)

    var hasSeenChallengeExplanation: Boolean
        get() = prefs.getBoolean(HAS_SEEN_CHALLENGE_EXPLANATION, false)
        set(value) = put(HAS_SEEN_CHALLENGE_EXPLANATION, value)

    var analyticsEnabled: Boolean
        get() = prefs.getBoolean(ANALYTICS_ENABLED, false)
        set(value) = put(ANALYTICS_ENABLED, value)

    var analyticsConsentShown: Boolean
        get() = prefs.getBoolean(ANALYTICS_CONSENT_SHOWN, false)
        set(value) = put(ANALYTICS_CONSENT_SHOWN, value)

    fun hasCompletedLesson(lesson: String): Boolean {
        return prefs.getBoolean("LESSON_$lesson", false)
    }

    /** Pixel sizes of the keyboard keys from the last game, for prewarming their backgrounds. */
    var keySizes: Set<Pair<Int, Int>>
        get() = prefs.getStringSet(KEY_SIZES, emptySet())!!.mapNotNull { size ->
            val (w, h) = size.split('x').map { it.toIntOrNull() ?: return@mapNotNull null }.takeIf { it.size == 2 }
                ?: return@mapNotNull null
            w to h
        }.toSet()
        set(value) {
            if (value == keySizes) return
            prefs.edit { putStringSet(KEY_SIZES, value.mapTo(HashSet()) { (w, h) -> "${w}x${h}" }) }
        }

    fun setCompletedLesson(lesson: String) {
        put("LESSON_$lesson", true)
    }

    private fun put(key: String, value: Any?) = prefs.edit {
        when (value) {
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is String -> putString(key, value)
            null -> remove(key)
        }
    }
}