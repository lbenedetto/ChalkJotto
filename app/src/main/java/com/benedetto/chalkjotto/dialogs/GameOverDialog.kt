package com.benedetto.chalkjotto.dialogs

import android.app.Activity
import android.content.Intent
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.definitions.AchievementPopup
import com.benedetto.chalkjotto.ShareChallengeTag
import com.benedetto.chalkjotto.TitleTag
import com.benedetto.chalkjotto.databinding.DialogGameOverBinding
import com.benedetto.chalkjotto.database.achievement.AchievementManager
import com.benedetto.chalkjotto.database.analytics.AnalyticsManager
import com.benedetto.chalkjotto.database.AppDatabase
import com.benedetto.chalkjotto.database.gamerecord.GameMode
import com.benedetto.chalkjotto.database.gamerecord.GameRecord
import com.benedetto.chalkjotto.database.session.GameSession
import com.benedetto.chalkjotto.definitions.DataManager
import com.benedetto.chalkjotto.definitions.ScaleOnTouch
import com.benedetto.chalkjotto.definitions.Sound.tapSound
import com.benedetto.chalkjotto.definitions.newBlankTile
import com.benedetto.chalkjotto.definitions.secondsToTimeDisplay
import com.benedetto.chalkjotto.game.GameActivity.Contract.Companion.DESTINATION
import com.benedetto.chalkjotto.game.GameActivity.Contract.Companion.DID_WIN
import com.benedetto.chalkjotto.game.GameState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GameOverDialog(
    var activity: Activity,
    var session: GameSession,
    var oddsOfLuckyWin: Int,
    var scope: CoroutineScope,
    var onCloseAction: () -> Unit
) {

    private val gameState: GameState get() = session.state

    fun show() {
        val binding = DialogGameOverBinding.inflate(activity.layoutInflater)
        val popupWindow = PopupDialog(activity, binding.root)

        val hideAnswer = !gameState.didWin && session.isPlayingPuzzle
        val inputGuessWordLayout = binding.layoutInputGuessWord
        gameState.targetWord!!.toCharArray().forEach { character ->
            val tile = newBlankTile(activity)
            tile.text = if (hideAnswer) "?" else character.toString()
            inputGuessWordLayout.addView(tile)
        }
        val activeChallenge = session.challengeId

        scope.launch(Dispatchers.IO) {
            val db = AppDatabase.getInstance(activity)
            val dao = db.gameRecordDao()
            // The id outlives a content refresh that dropped or renumbered the board, so check it is still this one
            val challenge = activeChallenge?.let { db.challengeDao().get(it) }
                ?.takeIf { it.target == gameState.targetWord && it.difficulty == gameState.wordDifficulty }
            val foundAnagram = gameState.didWin || gameState.isInOvertime()
            if (foundAnagram && gameState.allowSettingRecords) {
                val previousFewestGuesses = dao.getFewestGuesses(gameState.wordDifficulty, gameState.wordLength, GameMode.CLASSIC)
                val previousFastestTime = dao.getFastestTime(gameState.wordDifficulty, gameState.wordLength, GameMode.CLASSIC)

                if (previousFewestGuesses != null && previousFewestGuesses > gameState.numGuesses) {
                    withContext(Dispatchers.Main) {
                        binding.textViewInfo2.text = activity.getString(
                            R.string.fewest_guesses_improved,
                            previousFewestGuesses
                        )
                    }
                }
                if (gameState.didWin && previousFastestTime != null && previousFastestTime > gameState.numSeconds) {
                    withContext(Dispatchers.Main) {
                        binding.textViewInfo3.text = activity.getString(
                            R.string.fastest_time_improved,
                            secondsToTimeDisplay(previousFastestTime)
                        )
                    }
                }
            }
            if (gameState.allowSettingRecords && gameState.numGuesses > 0) {
                val record = GameRecord(
                    timestamp = System.currentTimeMillis(),
                    difficulty = gameState.wordDifficulty,
                    wordLength = gameState.wordLength,
                    numGuesses = gameState.numGuesses,
                    numSeconds = gameState.numSeconds,
                    didWin = gameState.didWin,
                    foundAnagram = foundAnagram
                )
                dao.insert(record)
                if (!DataManager.analyticsConsentShown) {
                    withContext(Dispatchers.Main) { showConsentPanel(binding, record) }
                } else {
                    AnalyticsManager.upload(record)
                }
            }
            val newlyUnlocked = AchievementManager.checkAndUnlock(gameState, db.achievementDao()).toMutableList()
            if (challenge != null) {
                if (gameState.didWin || gameState.numGuesses > 0) {
                    AnalyticsManager.uploadChallenge(
                        difficulty = challenge.difficulty,
                        wordLength = challenge.wordLength,
                        wrongGuesses = gameState.numGuesses,
                        numSeconds = gameState.numSeconds,
                        didWin = gameState.didWin
                    )
                    dao.insert(
                        GameRecord(
                            timestamp = System.currentTimeMillis(),
                            difficulty = challenge.difficulty,
                            wordLength = challenge.wordLength,
                            numGuesses = gameState.numGuesses,
                            numSeconds = gameState.numSeconds,
                            didWin = gameState.didWin,
                            foundAnagram = gameState.didWin,
                            mode = GameMode.CHALLENGE
                        )
                    )
                }
                if (gameState.didWin) {
                    val challengeDao = db.challengeDao()
                    challengeDao.markSolved(challenge.id, System.currentTimeMillis())
                    val solvedCount = challengeDao.progress(challenge.wordLength, challenge.difficulty).solved
                    newlyUnlocked += AchievementManager.checkChallenges(
                        challenge.wordLength, challenge.difficulty, solvedCount, db.achievementDao()
                    )
                }
            }
            session.lessonId?.takeIf { gameState.didWin || gameState.numGuesses > 0 }?.let { lessonId ->
                AnalyticsManager.uploadLesson(lessonId, gameState.numGuesses, gameState.numSeconds, gameState.didWin)
            }
            if (newlyUnlocked.isNotEmpty()) {
                AchievementPopup.enqueue(newlyUnlocked)
            }
        }

        val luckyWin = gameState.didWin && gameState.numGuesses == 1L &&
                !gameState.isInOvertime() && gameState.guessedWords.isEmpty()
        binding.textViewTitle.text = activity.getString(
            if (luckyWin) {
                R.string.lucky
            } else {
                when {
                    gameState.didWin -> R.string.win
                    hideAnswer -> R.string.puzzle_lose
                    else -> R.string.lose
                }
            }
        )
        val time = secondsToTimeDisplay(gameState.numSeconds)
        binding.textViewInfo.text =
            if (hideAnswer) {
                // On boards that block new guesses, numGuesses counts wrong attempts
                val attempts = when {
                    gameState.numGuesses == 0L -> activity.getString(R.string.puzzle_gave_up_without_trying)
                    gameState.allowNewGuesses -> activity.getString(R.string.gave_up, gameState.numGuesses, time)
                    else -> activity.getString(R.string.puzzle_gave_up, gameState.numGuesses, time)
                }
                attempts + "\n" + activity.getString(R.string.puzzle_gave_up_hidden)
            } else if (gameState.didWin && !gameState.allowNewGuesses) {
                activity.getString(R.string.puzzle_win_info, gameState.numGuesses, time)
            } else if (gameState.didWin) {
                if (luckyWin)
                    activity.getString(R.string.lucky_message, oddsOfLuckyWin)
                else
                    activity.getString(
                        R.string.info,
                        gameState.numGuesses,
                        secondsToTimeDisplay(gameState.numSeconds)
                    )
            } else {
                if (gameState.numGuesses == 0L)
                    activity.getString(R.string.gave_up_without_trying)
                else
                    activity.getString(
                        R.string.gave_up,
                        gameState.numGuesses,
                        secondsToTimeDisplay(gameState.numSeconds)
                    )
            }

        if (gameState.isInOvertime()) {
            val overtimeGuesses = gameState.overtimeGuesses + if (gameState.didWin) 1 else 0
            binding.textViewInfo.append("\n" + activity.getString(R.string.overtime_info, overtimeGuesses))
        }

        var clicked = false
        fun close(destination: String) {
            clicked = true
            tapSound()
            popupWindow.dismiss()
            val intent = Intent()
            intent.putExtra(DESTINATION, destination)
            intent.putExtra(DID_WIN, gameState.didWin)
            activity.setResult(Activity.RESULT_OK, intent)
            onCloseAction()
        }
        binding.buttonContinue.setOnTouchListener(ScaleOnTouch)
        binding.buttonContinue.setOnClickListener { close(TitleTag) }
        binding.buttonChallengeAFriend.setOnTouchListener(ScaleOnTouch)
        binding.buttonChallengeAFriend.setOnClickListener { close(ShareChallengeTag) }

        popupWindow.setOnDismissListener {
            if (!clicked) close(TitleTag)
        }
        popupWindow.show()
    }

    private fun showConsentPanel(binding: DialogGameOverBinding, record: GameRecord) {
        binding.gameOverCard.visibility = android.view.View.GONE
        binding.analyticsConsentCard.visibility = android.view.View.VISIBLE
        binding.buttonConsentAccept.setOnTouchListener(ScaleOnTouch)
        binding.buttonConsentAccept.setOnClickListener {
            tapSound()
            DataManager.analyticsEnabled = true
            DataManager.analyticsConsentShown = true
            AnalyticsManager.upload(record)
            binding.analyticsConsentCard.visibility = android.view.View.GONE
            binding.gameOverCard.visibility = android.view.View.VISIBLE
        }
        binding.buttonConsentDecline.setOnTouchListener(ScaleOnTouch)
        binding.buttonConsentDecline.setOnClickListener {
            tapSound()
            DataManager.analyticsConsentShown = true
            binding.analyticsConsentCard.visibility = android.view.View.GONE
            binding.gameOverCard.visibility = android.view.View.VISIBLE
        }
    }
}

