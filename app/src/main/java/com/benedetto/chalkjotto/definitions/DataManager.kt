package com.benedetto.chalkjotto.definitions

import android.content.Context
import android.content.SharedPreferences
import com.benedetto.chalkjotto.game.GameState
import com.google.firebase.crashlytics.FirebaseCrashlytics
import androidx.core.content.edit
import kotlinx.serialization.json.Json

object DataManager {
    private lateinit var prefs: SharedPreferences
    private const val PREFERRED_WORD_LENGTH = "wordLength"
    private const val PREFERRED_DIFFICULTY = "difficulty"
    private const val ACTIVE_LESSON = "activeLesson"
    private const val ACTIVE_CHALLENGE = "activeChallengeId"
    private const val ACTIVE_FRIEND_CHALLENGE = "activeFriendChallenge"
    private const val HAS_SEEN_TUTORIAL = "hasSeenTutorial"
    private const val HAS_SEEN_RATING_PROMPT = "hasSeenRatingPrompt"
    private const val HAS_SEEN_CHALLENGE_EXPLANATION = "hasSeenChallengeExplanation"
    private const val VIBRATION_ENABLED = "vibrationEnabled"
    private const val SOUND_ENABLED = "soundEnabled"
    private const val HIGH_CONTRAST_MODE_ENABLED = "highContrastModeEnabled"
    private const val ASSISTANCE_ENABLED = "assistanceEnabled"
    private const val GAME_STATE = "gameState"
    private const val GAME_STATE_ALLOW_SETTING_RECORDS = "gameState_allowSettingRecords"
    private const val GAME_IN_PROGRESS = "gameInProgress"
    private const val ANALYTICS_ENABLED = "analyticsEnabled"
    private const val ANALYTICS_CONSENT_SHOWN = "analyticsConsentShown"

    var initialized = false

    fun init(context: Context) {
        if (initialized) {
            return
        }
        prefs = context.getSharedPreferences("UserData", Context.MODE_PRIVATE)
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

    var activeLesson: String?
        get() = prefs.getString(ACTIVE_LESSON, null)
        set(value) = put(ACTIVE_LESSON, value)

    /** [Challenge.id] of the challenge being played, if any. */
    var activeChallenge: Long?
        get() = if (prefs.contains(ACTIVE_CHALLENGE)) prefs.getLong(ACTIVE_CHALLENGE, 0) else null
        set(value) = put(ACTIVE_CHALLENGE, value)

    /** A board shared by a friend; the link can be opened again. */
    var activeFriendChallenge: Boolean
        get() = prefs.getBoolean(ACTIVE_FRIEND_CHALLENGE, false)
        set(value) = put(ACTIVE_FRIEND_CHALLENGE, if (value) true else null)

    /** A lesson, challenge or friend challenge: replayable, so the answer is never revealed. */
    val isPlayingPuzzle: Boolean
        get() = activeLesson != null || activeChallenge != null || activeFriendChallenge

    fun hasCompletedLesson(lesson: String): Boolean {
        return prefs.getBoolean("LESSON_$lesson", false)
    }

    fun setCompletedLesson(lesson: String) {
        put("LESSON_$lesson", true)
    }

    /** Kept beside the saved game so launching the app doesn't decode it just to read one flag. */
    val isGameInProgress: Boolean
        get() = if (prefs.contains(GAME_IN_PROGRESS)) {
            prefs.getBoolean(GAME_IN_PROGRESS, false)
        } else {
            gameState?.isGameOver == false // saved before the flag existed
        }

    var gameState: GameState?
        get() {
            val json = prefs.getString(GAME_STATE, null) ?: return null
            return try {
                Json.decodeFromString<GameState>(json).apply {
                    allowSettingRecords = prefs.getBoolean(GAME_STATE_ALLOW_SETTING_RECORDS, true)
                }
            } catch (e: Exception) {
                FirebaseCrashlytics.getInstance().recordException(e)
                null
            }
        }
        set(value) = prefs.edit {
            if (value == null) {
                remove(GAME_STATE)
                remove(GAME_STATE_ALLOW_SETTING_RECORDS)
                putBoolean(GAME_IN_PROGRESS, false)
            } else {
                putString(GAME_STATE, Json.encodeToString(value))
                putBoolean(GAME_STATE_ALLOW_SETTING_RECORDS, value.allowSettingRecords)
                putBoolean(GAME_IN_PROGRESS, !value.isGameOver)
            }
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