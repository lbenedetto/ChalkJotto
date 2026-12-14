package com.benedetto.chalkjotto.database.session

import android.content.Context
import com.benedetto.chalkjotto.database.AppDatabase
import com.benedetto.chalkjotto.game.GameState
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.concurrent.Executors

/**
 * The current [GameSession]. Room holds it across launches; after the first [get] it is served from memory, and
 * [start] and [save] update memory at once and write in the background, one write at a time and in order.
 */
object GameSessions {
    private val lock = Any()
    private var loaded = false
    private var current: GameSession? = null

    private val writer = CoroutineScope(SupervisorJob() + Executors.newSingleThreadExecutor().asCoroutineDispatcher())

    private fun dao(context: Context) = AppDatabase.getInstance(context).gameSessionDao()

    suspend fun get(context: Context): GameSession? {
        synchronized(lock) { if (loaded) return current }
        val stored = dao(context).get()?.let(::decode)
        synchronized(lock) {
            // A game started while the row was loading wins over the stored one
            if (!loaded) {
                current = stored
                loaded = true
            }
            return current
        }
    }

    suspend fun isGameInProgress(context: Context): Boolean = get(context)?.state?.isGameOver == false

    /** Makes [session] the current game, replacing any other. */
    fun start(context: Context, session: GameSession) {
        synchronized(lock) {
            current = session
            loaded = true
        }
        save(context, session)
    }

    /** Stores [session]'s progress. Call on the thread that plays the game: the state is encoded here, not later. */
    fun save(context: Context, session: GameSession) {
        val row = encode(session)
        val dao = dao(context)
        writer.launch {
            try {
                dao.save(row)
            } catch (e: Exception) {
                FirebaseCrashlytics.getInstance().recordException(e)
            }
        }
    }

    private fun encode(session: GameSession) = GameSessionRow(
        state = Json.encodeToString(session.state),
        allowSettingRecords = session.state.allowSettingRecords,
        lessonId = session.lessonId,
        challengeId = session.challengeId,
        friendChallenge = session.friendChallenge,
    )

    private fun decode(row: GameSessionRow): GameSession? = try {
        GameSession(
            state = Json.decodeFromString<GameState>(row.state).apply { allowSettingRecords = row.allowSettingRecords },
            lessonId = row.lessonId,
            challengeId = row.challengeId,
            friendChallenge = row.friendChallenge,
        )
    } catch (e: Exception) {
        FirebaseCrashlytics.getInstance().recordException(e)
        null
    }
}
