package com.benedetto.chalkjotto.game

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.view.doOnLayout
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.benedetto.chalkjotto.database.AppDatabase
import com.benedetto.chalkjotto.database.session.GameSession
import com.benedetto.chalkjotto.database.session.GameSessions
import com.benedetto.chalkjotto.JottoActivity
import com.benedetto.chalkjotto.PauseActivity
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.TitleTag
import com.benedetto.chalkjotto.databinding.ActivityGameBinding
import com.benedetto.chalkjotto.definitions.*
import com.benedetto.chalkjotto.definitions.AchievementPopup
import kotlinx.coroutines.launch
import java.util.*


class GameActivity : JottoActivity() {
    private lateinit var gamePresenter: GamePresenter
    private lateinit var gameModel: GameModel
    lateinit var binding: ActivityGameBinding

    /** Registered here because the presenter is created after the activity has started. */
    val pauseScreen = registerForActivityResult(PauseActivity.Contract()) { resultCode ->
        if (isLoaded) gamePresenter.onPauseScreenResult(resultCode)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGameBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.layoutKeyboard.doOnLayout { keyboard ->
            DataManager.keySizes = (keyboard as ViewGroup).children
                .filterIsInstance<TextView>()
                .map { it.width to it.height }
                .toSet()
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.layoutTableLabels.updatePadding(top = insets.top)
            view.updatePadding(bottom = insets.bottom)
            WindowInsetsCompat.CONSUMED
        }
        // Setup runs off the main thread; keep the board hidden until it's complete
        val board = listOf(binding.svGuessedWords, binding.layoutInputGuessWord, binding.layoutKeyboard)
        board.forEach { it.alpha = 0f }
        lifecycleScope.launch {
            val context = this@GameActivity
            val saved = GameSessions.get(context)?.takeUnless { it.state.isGameOver }
            val session = saved ?: GameSession(GameState.newGame(DataManager.difficulty, DataManager.wordLength))
            gameModel = GameModel.load(getKeyHashMap(), session, AppDatabase.getInstance(context).wordDao())
            // Started once the target word is picked, so a restored game never lacks one
            if (saved == null) GameSessions.start(context, session)
            gamePresenter = GamePresenter(gameModel, this@GameActivity)
            bindControls()
            board.forEach { it.animate().alpha(1f).setDuration(150).start() }
            gamePresenter.play()
        }

        onBackPressedDispatcher.addCallback(this) {}
    }

    private val isLoaded get() = ::gamePresenter.isInitialized

    private fun bindControls() {
        binding.buttonPause.setOnClickListener { gamePresenter.pauseClicked() }
        binding.keySubmit.setOnClickListener { gamePresenter.submitButtonPressed() }
        binding.keyBackspace.setOnClickListener { gamePresenter.backspaceClicked() }
        binding.keyBackspace.setOnLongClickListener {
            gamePresenter.backspaceLongClicked()
            true
        }

        binding.keyBackspace.setOnTouchListener(ScaleOnTouch)
        binding.keySubmit.setOnTouchListener(ScaleOnTouch + PenClickOnTouch)
        binding.buttonPause.setOnTouchListener(ScaleOnTouch + PenClickOnTouch)
    }

    fun refillUserInputFieldWithTiles() {
        binding.layoutInputGuessWord.removeAllViews()
        for (i in 0 until gameModel.gameState.wordLength) {
            val tile = newBlankTile(this)
            binding.layoutInputGuessWord.addView(tile)
            animatePopIn(tile)
        }
    }

    fun moveWordToView(to: LinearLayout) {
        for (i in binding.layoutInputGuessWord.childCount - 1 downTo 0) {
            val letterView = binding.layoutInputGuessWord.getChildAt(i) as TextView?
            binding.layoutInputGuessWord.removeView(letterView)
            to.addView(letterView, 0)
            animatePopIn(letterView as View)
        }
    }

    fun deleteEnteredCharAtIx(ix: Int, keys: HashMap<Char, Key>) {
        val tile = binding.layoutInputGuessWord.getChildAt(ix) as TextView
        keys[tile.text[0]]!!.removeListener(tile)
        tile.text = ""
        tile.setBackgroundResource(KeyState.BLANK.getBackgroundResource(this))
        tile.setOnLongClickListener(null)
    }

    /** Glides to a new guess; [animate] false jumps, for restoring a saved game's guesses. */
    fun addGuessItem(view: View, animate: Boolean) {
        binding.layoutGuessedWords.addView(view)
        view.doOnLayout {
            if (animate) binding.svGuessedWords.smoothScrollTo(0, it.bottom)
            else binding.svGuessedWords.scrollTo(0, it.bottom)
        }
    }

    fun setNumberOfGuesses(guesses: Long) {
        binding.textViewGuessCount.text = guesses.toString()
    }

    fun setPaused() {
        binding.buttonPause.setImageResource(R.drawable.ic_baseline_play_arrow_24)
    }

    fun setResumed() {
        binding.buttonPause.setImageResource(R.drawable.ic_baseline_pause_24)
    }

    fun setTimer(numSeconds: Long) {
        binding.textViewTimer.text = secondsToTimeDisplay(numSeconds)
    }

    fun setOvertime(state: GameState) {
        binding.textViewOvertimeGuesses.visibility = if (state.isInOvertime()) View.VISIBLE else View.GONE
        binding.textViewOvertimeGuesses.text = getString(R.string.overtime_plus, state.overtimeGuesses.toString())
    }

    override fun onResume() {
        super.onResume()
        AchievementPopup.setTarget(binding.root)
    }

    override fun onPause() {
        super.onPause()
        AchievementPopup.setTarget(null)
        if (!isLoaded) return
        gamePresenter.onPause()
        GameSessions.save(this, gameModel.session)
    }

    override fun onStart() {
        super.onStart()
        if (isLoaded) gamePresenter.onResume()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && isLoaded && !gameModel.isGameOver) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_ENTER -> {
                    gamePresenter.submitButtonPressed()
                    return true
                }
                KeyEvent.KEYCODE_DEL -> {
                    gamePresenter.backspaceClicked()
                    return true
                }
                else -> {
                    val c = event.unicodeChar.toChar()
                    if (c.isLetter()) {
                        val upper = c.uppercaseChar()
                        gameModel.keys[upper]?.view?.performClick()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun getKeyHashMap(): HashMap<Char, Key> {
        val keys = HashMap<Char, Key>()
        keys['A'] = Key("A", binding.keyA)
        keys['B'] = Key("B", binding.keyB)
        keys['C'] = Key("C", binding.keyC)
        keys['D'] = Key("D", binding.keyD)
        keys['E'] = Key("E", binding.keyE)
        keys['F'] = Key("F", binding.keyF)
        keys['G'] = Key("G", binding.keyG)
        keys['H'] = Key("H", binding.keyH)
        keys['I'] = Key("I", binding.keyI)
        keys['J'] = Key("J", binding.keyJ)
        keys['K'] = Key("K", binding.keyK)
        keys['L'] = Key("L", binding.keyL)
        keys['M'] = Key("M", binding.keyM)
        keys['N'] = Key("N", binding.keyN)
        keys['O'] = Key("O", binding.keyO)
        keys['P'] = Key("P", binding.keyP)
        keys['Q'] = Key("Q", binding.keyQ)
        keys['R'] = Key("R", binding.keyR)
        keys['S'] = Key("S", binding.keyS)
        keys['T'] = Key("T", binding.keyT)
        keys['U'] = Key("U", binding.keyU)
        keys['V'] = Key("V", binding.keyV)
        keys['W'] = Key("W", binding.keyW)
        keys['X'] = Key("X", binding.keyX)
        keys['Y'] = Key("Y", binding.keyY)
        keys['Z'] = Key("Z", binding.keyZ)
        return keys
    }

    class Contract : ActivityResultContract<Void?, GameResult>() {
        companion object {
            const val DESTINATION = "destination"
            const val DID_WIN = "didWin"
        }
        override fun createIntent(context: Context, input: Void?): Intent {
            return Intent(context, GameActivity::class.java)
        }

        override fun parseResult(resultCode: Int, intent: Intent?): GameResult {
            return GameResult(
                intent?.getStringExtra(DESTINATION) ?: TitleTag,
                intent?.getBooleanExtra(DID_WIN, false) ?: false
            )
        }
    }

    data class GameResult(
        val destination: String,
        val didWin: Boolean
    )
}
