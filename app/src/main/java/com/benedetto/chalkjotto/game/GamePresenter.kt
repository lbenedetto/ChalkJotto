package com.benedetto.chalkjotto.game

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.animation.AnimationUtils
import android.widget.TextView
import android.widget.Toast
import com.benedetto.chalkjotto.PauseActivity
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.databinding.GuessItemBinding
import com.benedetto.chalkjotto.definitions.*
import com.benedetto.chalkjotto.definitions.Sound.penClickSound
import com.benedetto.chalkjotto.definitions.Sound.tapSound
import androidx.lifecycle.lifecycleScope
import com.benedetto.chalkjotto.dialogs.GameOverDialog
import com.benedetto.chalkjotto.database.AppDatabase
import com.benedetto.chalkjotto.database.achievement.AchievementManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.benedetto.chalkjotto.dialogs.showColorPickerDialog

@SuppressLint("InflateParams", "ClickableViewAccessibility")
class GamePresenter(private val model: GameModel, val view: GameActivity) {
    private var mTimer: Runnable
    private var mHandler = Handler(Looper.getMainLooper())
    private var mIsRunning = false
    private var showPauseScreenOnResume = false

    init {
        //TODO: Maybe switch to countdown/guess limit when completing a challenge
        mTimer = object : Runnable {
            override fun run() {
                model.numSeconds++
                view.setTimer(model.numSeconds)
                // Save game every 10 seconds to recover from crash
                if (model.numSeconds % 10 == 0L) {
                    DataManager.gameState = model.gameState
                }
                if (mIsRunning) mHandler.postDelayed(this, 1000)
            }
        }
        view.refillUserInputFieldWithTiles()

        model.gameState.guessedWords.forEach { word ->
            displayGuessedWord(word, false)
        }

        model.keys.forEach { (character, key) ->
            when {
                model.gameState.redLetters.contains("$character") -> {
                    key.updateState(KeyState.NO)
                }
                model.gameState.greenLetters.contains("$character") -> {
                    key.updateState(KeyState.YES)
                }
                model.gameState.yellowLetters.contains("$character") -> {
                    key.updateState(KeyState.MAYBE)
                }
                model.gameState.blueLetters.contains("$character") -> {
                    key.updateState(KeyState.MAYBE_BLUE)
                }
                model.gameState.pinkLetters.contains("$character") -> {
                    key.updateState(KeyState.MAYBE_PINK)
                }
            }

            key.view.setOnTouchListener(ScaleOnTouch)
            key.view.setOnClickListener {
                tapSound()
                Sound.vibrate()
                if (model.enteredWord.length < model.gameState.wordLength) {
                    val letter = view.binding.layoutInputGuessWord.getChildAt(model.enteredWord.length) as TextView
                    letter.setOnTouchListener(ScaleOnTouch)
                    letter.setOnClickListener {
                        showColorPickerDialog(view, key, model, it)
                    }
                    letter.text = key.letter
                    letter.setBackgroundResource(key.state.getBackgroundResource(view))
                    model.enteredWord.append(letter.text.toString())
                    key.addListener(letter)
                }
            }

            key.view.setOnLongClickListener {
                showColorPickerDialog(view, key, model)
                true
            }
        }

        view.setNumberOfGuesses(model.numGuesses)
        view.setTimer(model.numSeconds)
        view.setOvertime(model.gameState)
    }

    private var checkingGuess = false

    fun submitButtonPressed() {
        if (model.isGameOver || checkingGuess) return
        if (model.enteredWord.length == model.gameState.wordLength) {
            val guess = model.enteredWord.toString()
            checkingGuess = true
            view.lifecycleScope.launch {
                val isValid = try {
                    model.isValidWord(guess)
                } finally {
                    checkingGuess = false
                }
                // The player may have edited the word or given up while the lookup ran
                if (!model.isGameOver && model.enteredWord.toString() == guess) submitGuess(guess, isValid)
            }
        }
    }

    private fun submitGuess(guess: String, isValid: Boolean) {
        if (isValid) {
            val anagramFoundEarlier = model.gameState.isInOvertime()
            val allowNewGuesses = model.gameState.allowNewGuesses
            // A board that blocks new guesses can only prove the letters, not which anagram is meant
            val solves = guess == model.targetWord || (!allowNewGuesses && model.isAnagram(guess))
            // Without new guesses, the counter tracks wrong attempts instead
            if (!anagramFoundEarlier && (allowNewGuesses || !solves)) model.numGuesses++
            when {
                solves -> {
                    view.refillUserInputFieldWithTiles()
                    model.isGameOver = true
                    pause()
                    exitToTitle(didWin = true)
                }
                allowNewGuesses -> {
                    model.gameState.guessedWords.add(guess)
                    if (!anagramFoundEarlier && model.gameState.isInOvertime()) {
                        val dao = AppDatabase.getInstance(view).achievementDao()
                        view.lifecycleScope.launch(Dispatchers.IO) {
                            AchievementPopup.enqueue(AchievementManager.checkLettersFound(model.gameState, dao))
                        }
                    }

                    val guessHolder = displayGuessedWord(guess, true)

                    view.moveWordToView(guessHolder.layoutGuessedWord)
                    view.refillUserInputFieldWithTiles()
                    view.setNumberOfGuesses(model.numGuesses)
                    view.setOvertime(model.gameState)
                    model.clearEnteredWord()
                }
                else -> {
                    if (DataManager.isPlayingPuzzle) {
                        Toast.makeText(view, R.string.lesson_no_new_guesses, Toast.LENGTH_SHORT).show()
                    }
                    view.setNumberOfGuesses(model.numGuesses)
                    view.binding.layoutInputGuessWord.clearAnimation()
                    view.binding.layoutInputGuessWord.startAnimation(AnimationUtils.loadAnimation(view, R.anim.shake))
                }
            }
        } else {
            view.binding.layoutInputGuessWord.clearAnimation()
            view.binding.layoutInputGuessWord.startAnimation(AnimationUtils.loadAnimation(view, R.anim.shake))
        }
    }

    private fun displayGuessedWord(guess: String, byPlayer: Boolean) : GuessItemBinding {
        val guessHolder = GuessItemBinding.inflate(view.layoutInflater)
        val matching = model.getNumberOfMatchingLetters(guess)
        val isAnagram = matching == model.gameState.wordLength || model.isAnagram(guess)

        guessHolder.textViewMatchCount.text = when (isAnagram) {
            true -> "A"
            false -> matching.toString()
        }

        if (isAnagram) {
            guessHolder.textViewMatchCount.setOnTouchListener(ScaleOnTouch)
            guessHolder.textViewMatchCount.setOnClickListener {
                Toast.makeText(view.baseContext, "You have guessed an anagram of the secret word", Toast.LENGTH_SHORT).show()
            }
        }

        if (byPlayer && DataManager.assistance) {
            deduceRedTiles(matching)
            deduceGreenTiles(matching)
        }

        if (!byPlayer) {
            guess.forEach { character ->
                val tile = newBlankTile(view)
                tile.text = "$character"
                val key = model.keys[character]!!
                tile.setOnTouchListener(ScaleOnTouch)
                tile.setOnClickListener {
                    showColorPickerDialog(view, key, model, it)
                }
                key.addListener(tile)
                guessHolder.layoutGuessedWord.addView(tile)
            }
        }

        view.addGuessItem(guessHolder.root)

        return guessHolder
    }

    private fun deduceRedTiles(matchingTiles: Int) {
        var greenTiles = 0
        model.enteredWord.toString().toCharArray()
            .distinct()
            .forEach {
                if (model.keys[it]?.state == KeyState.YES) {
                    greenTiles++
                }
            }
        if (greenTiles == matchingTiles) {
            model.enteredWord
                .map { model.keys[it] }
                .filterNotNull()
                .filter { it.state == KeyState.BLANK }
                .forEach { model.updateState(it, KeyState.NO) }
        }
    }

    private fun deduceGreenTiles(matchingTiles: Int) {
        var nonRedTiles = 0
        model.enteredWord.toString().toCharArray()
            .distinct()
            .forEach {
                if (model.keys[it]?.state != KeyState.NO) {
                    nonRedTiles++
                }
            }
        if (nonRedTiles == matchingTiles) {
            model.enteredWord
                .map { model.keys[it] }
                .filterNotNull()
                .filter { it.state != KeyState.NO }
                .forEach { model.updateState(it, KeyState.YES) }
        }
    }

    fun exitToTitle(didWin: Boolean) {
        model.gameState.didWin = didWin
        model.isGameOver = true
        GameOverDialog(
            activity = view,
            gameState = model.gameState,
            oddsOfLuckyWin = model.luckyWinOdds,
            scope = view.lifecycleScope,
            onCloseAction = {
                view.finish()
            }
        ).show()
    }


    fun backspaceClicked() {
        tapSound()
        Sound.vibrate()
        if (model.enteredWord.isNotEmpty()) {
            val ix = model.enteredWord.length - 1
            view.deleteEnteredCharAtIx(ix, model.keys)
            model.enteredWord.deleteCharAt(ix)
        }
    }

    fun backspaceLongClicked() {
        penClickSound()
        for (ix in model.enteredWord.indices) {
            view.deleteEnteredCharAtIx(ix, model.keys)
        }
        model.enteredWord = StringBuilder()
    }

    fun pauseClicked() {
        if (mIsRunning) pause() else play()
    }


    private fun pause(showPauseScreen: Boolean = true) {
        if (mIsRunning) {
            view.setPaused()
            mIsRunning = false
            mHandler.removeCallbacks(mTimer)
            if (!model.isGameOver) {
                if (showPauseScreen) {
                    pauseScreen.launch(null)
                } else {
                    showPauseScreenOnResume = true
                }
            }
        }
    }

    fun onPause() {
        pause(showPauseScreen = false)
    }

    fun onResume() {
        if (showPauseScreenOnResume) {
            pauseScreen.launch(null)
            showPauseScreenOnResume = false
        }
    }

    private val pauseScreen get() = view.pauseScreen

    fun onPauseScreenResult(resultCode: Int) {
        when (resultCode) {
            PauseActivity.RESUME -> play()
            PauseActivity.RESET -> {
                model.keys.forEach { (_, key) -> model.updateState(key, KeyState.BLANK) }
                play()
            }
            PauseActivity.GIVE_UP -> exitToTitle(false)
        }
    }

    fun play() {
        if (!mIsRunning && !model.isGameOver) {
            view.setResumed()
            mIsRunning = true
            mHandler.postDelayed(mTimer, 1000)
        }
    }
}