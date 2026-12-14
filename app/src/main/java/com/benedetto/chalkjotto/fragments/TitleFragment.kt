package com.benedetto.chalkjotto.fragments

import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.content.res.AppCompatResources
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.benedetto.chalkjotto.AboutTag
import com.benedetto.chalkjotto.AchievementsTag
import com.benedetto.chalkjotto.LearnTag
import com.benedetto.chalkjotto.MainActivity
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.SettingsTag
import com.benedetto.chalkjotto.StatsTag
import com.benedetto.chalkjotto.TutorialTag
import com.benedetto.chalkjotto.database.AppDatabase
import com.benedetto.chalkjotto.database.session.GameSession
import com.benedetto.chalkjotto.database.session.GameSessions
import com.benedetto.chalkjotto.databinding.FragmentTitleBinding
import com.benedetto.chalkjotto.definitions.*
import com.benedetto.chalkjotto.definitions.Sound.tapSound
import com.benedetto.chalkjotto.game.GameActivity
import com.benedetto.chalkjotto.views.ScribbleDrawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.benedetto.chalkjotto.database.gamerecord.GameMode
import android.widget.Toast
import com.benedetto.chalkjotto.dialogs.showPuzzleDialog

private const val MIN_WORD_LENGTH = 4

/**
 * [preview] follows the thumb; [commit], which saves the setting and queries records, runs once the user lets go,
 * or straight away for changes that aren't a drag (keyboard, accessibility).
 */
private fun SeekBar.onProgressChanged(preview: (Int) -> Unit, commit: (Int) -> Unit) =
    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        private var tracking = false
        override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
            preview(progress)
            if (!tracking) commit(progress)
        }
        override fun onStartTrackingTouch(seekBar: SeekBar) {
            tracking = true
        }
        override fun onStopTrackingTouch(seekBar: SeekBar) {
            tracking = false
            commit(seekBar.progress)
        }
    })

class TitleFragment : Fragment() {
    private lateinit var binding: FragmentTitleBinding
    private lateinit var startGame: ActivityResultLauncher<Void?>
    private var learnNudge: ObjectAnimator? = null
    private var learnPing: ObjectAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        startGame = registerForActivityResult(GameActivity.Contract()) {
            (requireActivity() as MainActivity).goToFragment(it.destination)
        }

        super.onCreate(savedInstanceState)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentTitleBinding.inflate(layoutInflater, container, false)

        val activity = requireActivity() as MainActivity

        // TODO: Add a way to create challenge with a custom word
        binding.buttonNewGame.setOnClickListener {
            if (DataManager.hasSeenTutorial) {
                startGame.launch(null)
            } else {
                activity.goToFragment(TutorialTag)
            }
        }
        binding.buttonNewGame.setOnTouchListener(ScaleOnTouch + PenClickOnTouch)

        binding.buttonChallenge.setOnClickListener {
            tapSound()
            offerChallenge()
        }
        binding.buttonChallenge.setOnTouchListener(ScaleOnTouch)

        listOf(
            binding.buttonHelp to AboutTag,
            binding.buttonStats to StatsTag,
            binding.buttonLearn to LearnTag,
            binding.buttonSettings to SettingsTag,
            binding.buttonAchievements to AchievementsTag,
        ).forEach { (button, tag) ->
            button.setOnClickListener {
                tapSound()
                activity.goToFragment(tag)
            }
            button.setOnTouchListener(ScaleOnTouch)
        }

        val showDifficulty = { progress: Int ->
            binding.textViewWordDifficulty.text = activity.getString(Difficulty.entries[progress].displayName)
        }
        val showLength = { progress: Int -> binding.textViewWordLength.text = (progress + MIN_WORD_LENGTH).toString() }

        // Set the saved values before listening, so opening the screen doesn't write them back; onResume reads records
        binding.seekBarWordDifficulty.progress = DataManager.difficulty
        binding.seekBarWordLength.progress = DataManager.wordLength - MIN_WORD_LENGTH
        showDifficulty(binding.seekBarWordDifficulty.progress)
        showLength(binding.seekBarWordLength.progress)

        binding.seekBarWordDifficulty.onProgressChanged(showDifficulty) { progress ->
            DataManager.difficulty = progress
            updateReadouts()
        }
        binding.seekBarWordLength.onProgressChanged(showLength) { progress ->
            DataManager.wordLength = progress + MIN_WORD_LENGTH
            updateReadouts()
        }

        return binding.root
    }


    override fun onResume() {
        super.onResume()
        updateReadouts()
        updateLearnNudge()
        prewarmKeys()
    }

    private fun prewarmKeys() {
        val context = requireContext()
        val tile = dpToPx(TILE_SIZE_DP)
        ScribbleDrawable.prewarm(
            AppCompatResources.getDrawable(context, KeyState.BLANK.getBackgroundResource(context)),
            DataManager.keySizes + (tile to tile),
        )
    }

    override fun onPause() {
        super.onPause()
        stopLearnNudge()
    }

    private fun updateLearnNudge() {
        val hasCompletedAny = Lessons.all.any { DataManager.hasCompletedLesson(it.id) }
        if (hasCompletedAny) {
            stopLearnNudge()
            return
        }
        if (learnNudge?.isStarted == true) return

        val rotation = PropertyValuesHolder.ofKeyframe(
            View.ROTATION,
            Keyframe.ofFloat(0f, 0f),
            Keyframe.ofFloat(0.025f, 0f),
            Keyframe.ofFloat(0.065f, -10f),
            Keyframe.ofFloat(0.105f, 8f),
            Keyframe.ofFloat(0.145f, -4f),
            Keyframe.ofFloat(0.185f, 0f),
            Keyframe.ofFloat(1f, 0f),
        )
        learnNudge = ObjectAnimator.ofPropertyValuesHolder(binding.buttonLearn, rotation).apply {
            duration = 5000
            startDelay = 1500
            repeatCount = ValueAnimator.INFINITE
            start()
        }

        val pingScale = arrayOf(
            Keyframe.ofFloat(0f, 0.5f),
            Keyframe.ofFloat(0.03f, 1.7f),
            Keyframe.ofFloat(1f, 1.7f),
        )
        val ping = binding.ivLearnPing
        ping.visibility = View.VISIBLE
        learnPing = ObjectAnimator.ofPropertyValuesHolder(
            ping,
            PropertyValuesHolder.ofKeyframe(View.SCALE_X, *pingScale),
            PropertyValuesHolder.ofKeyframe(View.SCALE_Y, *pingScale),
            PropertyValuesHolder.ofKeyframe(
                View.ALPHA,
                Keyframe.ofFloat(0f, 0f),
                Keyframe.ofFloat(0.012f, 0.9f),
                Keyframe.ofFloat(0.03f, 0f),
                Keyframe.ofFloat(1f, 0f),
            ),
        ).apply {
            duration = 5000
            startDelay = 1500
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    private fun stopLearnNudge() {
        learnNudge?.cancel()
        learnNudge = null
        learnPing?.cancel()
        learnPing = null
        if (::binding.isInitialized) {
            binding.buttonLearn.rotation = 0f
            binding.ivLearnPing.visibility = View.GONE
        }
    }

    /** Picks a random unsolved board for the current length and difficulty and starts it, explaining challenges the first time. */
    private fun offerChallenge() {
        val activity = requireActivity() as MainActivity
        val wordLength = DataManager.wordLength
        val difficulty = DataManager.difficulty
        viewLifecycleOwner.lifecycleScope.launch {
            val dao = AppDatabase.getInstance(activity).challengeDao()
            val challenge = withContext(Dispatchers.IO) { dao.randomChallenge(wordLength, difficulty) }
            if (challenge == null) {
                Toast.makeText(activity, R.string.challenge_unavailable, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val start = {
                DataManager.hasSeenChallengeExplanation = true
                GameSessions.start(activity, GameSession(challenge.newGameState(), challengeId = challenge.id))
                startGame.launch(null)
            }
            if (DataManager.hasSeenChallengeExplanation) {
                start()
            } else {
                showPuzzleDialog(getString(R.string.challenge_explanation), activity, start)
            }
        }
    }

    private fun updateReadouts() {
        val difficulty = DataManager.difficulty
        val wordLength = DataManager.wordLength
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(requireContext()).gameRecordDao()
            val fewest = dao.getFewestGuesses(difficulty, wordLength, GameMode.CLASSIC)
            val fastest = dao.getFastestTime(difficulty, wordLength, GameMode.CLASSIC)
            launch(Dispatchers.Main) {
                binding.textViewFewestGuesses.text = fewest?.toString() ?: "?"
                binding.textViewFastestTime.text =
                    fastest?.let { secondsToTimeDisplay(it) } ?: "?"
            }
        }
    }
}
