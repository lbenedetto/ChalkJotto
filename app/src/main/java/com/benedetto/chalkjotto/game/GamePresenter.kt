package com.benedetto.chalkjotto.game

import android.annotation.SuppressLint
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
import com.benedetto.chalkjotto.database.session.GameSessions
import com.benedetto.chalkjotto.database.achievement.AchievementManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.benedetto.chalkjotto.dialogs.showColorPickerDialog

@SuppressLint("InflateParams", "ClickableViewAccessibility")
class GamePresenter(private val model: GameModel, val view: GameActivity) {
    private var timer: Job? = null
    private val isRunning get() = timer != null
    private var showPauseScreenOnResume = false

    init {
        //TODO: Maybe switch to countdown/guess limit when completing a challenge
        view.refillUserInputFieldWithTiles()

        model.gameState.guessedWords.forEach { word ->
            displayGuessedWord(word, false)
        }

        model.keys.forEach { [character, key] ->
            listOf(KeyState.NO, KeyState.YES, KeyState.MAYBE, KeyState.MAYBE_BLUE, KeyState.MAYBE_PINK)
                .firstOrNull { model.gameState.lettersFor(it)?.contains("$character") == true }
                ?.let(key::updateState)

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
                    if (model.session.isPlayingPuzzle) {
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

        view.addGuessItem(guessHolder.root, animate = byPlayer)

        return guessHolder
    }

    private fun deduceRedTiles(matchingTiles: Int) {
        val greenTiles = model.enteredWord.toSet().count { model.keys[it]?.state == KeyState.YES }
        if (greenTiles == matchingTiles) {
            model.enteredWord
                .mapNotNull { model.keys[it] }
                .filter { it.state == KeyState.BLANK }
                .forEach { model.updateState(it, KeyState.NO) }
        }
    }

    private fun deduceGreenTiles(matchingTiles: Int) {
        val nonRedTiles = model.enteredWord.toSet().count { model.keys[it]?.state != KeyState.NO }
        if (nonRedTiles == matchingTiles) {
            model.enteredWord
                .mapNotNull { model.keys[it] }
                .filter { it.state != KeyState.NO }
                .forEach { model.updateState(it, KeyState.YES) }
        }
    }

    fun exitToTitle(didWin: Boolean) {
        model.gameState.didWin = didWin
        model.isGameOver = true
        GameOverDialog(
            activity = view,
            session = model.session,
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
        if (isRunning) pause() else play()
    }


    private fun pause(showPauseScreen: Boolean = true) {
        if (isRunning) {
            view.setPaused()
            timer?.cancel()
            timer = null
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
                model.keys.forEach { [_, key] -> model.updateState(key, KeyState.BLANK) }
                play()
            }
            PauseActivity.GIVE_UP -> exitToTitle(false)
        }
    }

    fun play() {
        if (!isRunning && !model.isGameOver) {
            view.setResumed()
            timer = view.lifecycleScope.launch {
                while (true) {
                    delay(1000)
                    model.numSeconds++
                    view.setTimer(model.numSeconds)
                    // Save game every 10 seconds to recover from crash
                    if (model.numSeconds % 10 == 0L) {
                        GameSessions.save(view, model.session)
                    }
                }
            }
        }
    }
}