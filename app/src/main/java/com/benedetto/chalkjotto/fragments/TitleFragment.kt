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
import com.benedetto.chalkjotto.BuildConfig
import com.benedetto.chalkjotto.database.achievement.Achievement
import com.benedetto.chalkjotto.database.achievement.AchievementId
import com.benedetto.chalkjotto.databinding.FragmentTitleBinding
import com.benedetto.chalkjotto.definitions.*
import com.benedetto.chalkjotto.definitions.Sound.tapSound
import com.benedetto.chalkjotto.game.GameActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.benedetto.chalkjotto.database.gamerecord.GameMode
import android.widget.Toast
import com.benedetto.chalkjotto.dialogs.showPuzzleDialog
import java.util.Locale

private const val MIN_WORD_LENGTH = 4

class TitleFragment : Fragment() {
    private lateinit var binding: FragmentTitleBinding
    private lateinit var startGame: ActivityResultLauncher<Void?>
    private var learnNudge: ObjectAnimator? = null
    private var learnPing: ObjectAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        startGame = registerForActivityResult(GameActivity.Contract()) {
            DataManager.activeChallenge = null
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
            DataManager.activeLesson = null
            DataManager.activeChallenge = null
            DataManager.activeFriendChallenge = false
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

        binding.buttonHelp.setOnClickListener {
            tapSound()
            activity.goToFragment(AboutTag)
        }
        binding.buttonHelp.setOnTouchListener(ScaleOnTouch)

        binding.buttonStats.setOnClickListener {
            tapSound()
            activity.goToFragment(StatsTag)
        }
        binding.buttonStats.setOnTouchListener(ScaleOnTouch)

        binding.buttonLearn.setOnClickListener {
            tapSound()
            activity.goToFragment(LearnTag)
        }
        binding.buttonLearn.setOnTouchListener(ScaleOnTouch)

        binding.seekBarWordDifficulty.setOnSeekBarChangeListener(object :
            SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                DataManager.difficulty = progress
                binding.textViewWordDifficulty.text = activity.getString(Difficulty.entries[progress].displayName)
                updateReadouts()
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        })

        binding.seekBarWordLength.setOnSeekBarChangeListener(object :
            SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                val len = progress + MIN_WORD_LENGTH
                DataManager.wordLength = len
                binding.textViewWordLength.text = String.format(Locale.getDefault(), "%d", len)
                updateReadouts()
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        })

        binding.seekBarWordDifficulty.progress = DataManager.difficulty
        binding.seekBarWordLength.progress = DataManager.wordLength - MIN_WORD_LENGTH

        binding.buttonSettings.setOnClickListener {
            tapSound()
            activity.goToFragment(SettingsTag)
        }
        binding.buttonSettings.setOnTouchListener(ScaleOnTouch)

        binding.buttonAchievements.setOnClickListener {
            tapSound()
            activity.goToFragment(AchievementsTag)
        }
        if (BuildConfig.DEBUG) {
            binding.buttonAchievements.setOnLongClickListener {
                debugUnlockRandomAchievements()
                true
            }
            binding.buttonLearn.setOnLongClickListener {
                AchievementPopup.enqueue(listOf(Achievement(AchievementId.WIN, difficulty = 2, length = 7)))
                AchievementPopup.enqueue(listOf(Achievement(AchievementId.LUCKY)))
                true
            }
        }
        binding.buttonAchievements.setOnTouchListener(ScaleOnTouch)


        return binding.root
    }


    override fun onResume() {
        super.onResume()
        updateReadouts()
        updateLearnNudge()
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

    private fun debugUnlockRandomAchievements() {
        val difficulties = listOf(0, 1, 2)
        val lengths = listOf(4, 5, 6, 7)
        val candidates = mutableListOf<Achievement>()
        for (id in listOf(AchievementId.WIN, AchievementId.FAST, AchievementId.EFFICIENT, AchievementId.CHALLENGE)) {
            for (d in difficulties) {
                for (l in lengths) {
                    if (id.isTiered) {
                        AchievementId.TIERS.forEach { candidates.add(Achievement(id, d, l, it)) }
                    } else {
                        candidates.add(Achievement(id, d, l))
                    }
                }
            }
        }
        for (id in AchievementId.entries.filter { it.isUnique }) {
            candidates.add(Achievement(id))
        }
        val toUnlock = candidates.shuffled().take((candidates.size / 2).coerceAtLeast(1))
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(requireContext()).achievementDao()
            toUnlock.forEach { dao.save(it) }
            launch(Dispatchers.Main) {
                (requireActivity() as MainActivity).goToFragment(AchievementsTag)
            }
        }
    }

    /** Picks a random unsolved board for the current length and difficulty, explains it, then starts it. */
    private fun offerChallenge() {
        val activity = requireActivity() as MainActivity
        val wordLength = DataManager.wordLength
        val difficulty = DataManager.difficulty
        viewLifecycleOwner.lifecycleScope.launch {
            val [boards, solved] = withContext(Dispatchers.IO) {
                val boards = Challenges.forLength(activity.resources, wordLength)?.all(difficulty).orEmpty()
                val solved = AppDatabase.getInstance(activity).solvedChallengeDao()
                    .solvedTargets(wordLength, difficulty).toSet()
                boards to solved
            }
            if (boards.isEmpty()) {
                Toast.makeText(activity, R.string.challenge_unavailable, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val unsolved = boards.filter { it.target !in solved }
            val challenge = (unsolved.ifEmpty { boards }).random()
            val difficultyName = getString(Difficulty.entries[difficulty].displayName)
            val text = buildString {
                append(getString(R.string.challenge_explanation))
                append("\n\n")
                append(getString(R.string.challenge_progress, boards.size - unsolved.size, boards.size, difficultyName, wordLength))
                if (unsolved.isEmpty()) append("\n\n").append(getString(R.string.challenge_all_solved))
            }
            showPuzzleDialog(text, activity) {
                DataManager.activeLesson = null
                DataManager.activeFriendChallenge = false
                DataManager.activeChallenge = challenge.key
                DataManager.gameState = challenge.newGameState()
                startGame.launch(null)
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
