package com.benedetto.chalkjotto.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.benedetto.chalkjotto.MainActivity
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.TitleTag
import com.benedetto.chalkjotto.database.AppDatabase
import com.benedetto.chalkjotto.database.achievement.AchievementManager
import com.benedetto.chalkjotto.database.session.GameSession
import com.benedetto.chalkjotto.database.session.GameSessions
import com.benedetto.chalkjotto.databinding.FragmentAcceptChallengeBinding
import com.benedetto.chalkjotto.definitions.*
import com.benedetto.chalkjotto.game.GameActivity
import com.benedetto.chalkjotto.game.GameState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch


class AcceptChallengeFragment : Fragment() {
    private lateinit var binding: FragmentAcceptChallengeBinding
    private lateinit var startGame: ActivityResultLauncher<Void?>

    override fun onCreate(savedInstanceState: Bundle?) {
        startGame = registerForActivityResult(GameActivity.Contract()) { result ->
            (requireActivity() as MainActivity).goToFragment(result.destination)
        }

        super.onCreate(savedInstanceState)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentAcceptChallengeBinding.inflate(layoutInflater, container, false)

        val activity = requireActivity() as MainActivity


        val payload = activity.intent.getStringExtra("payload")
            ?: activity.intent.data?.getQueryParameter("payload")!!
        val gameState = GameState.fromPayload(payload)

        if (gameState == null) {
            Toast.makeText(
                activity,
                "Failed to load challenge. Try updating your app, or submitting the challenge URL to me in a bug report",
                Toast.LENGTH_LONG
            ).show()
            viewLifecycleOwner.lifecycleScope.launch {
                if (GameSessions.isGameInProgress(activity)) startGame.launch(null) else activity.goToFragment(TitleTag)
            }
            return binding.root
        }

        binding.textViewWordDifficulty.setText(Difficulty.entries[gameState.wordDifficulty].displayName)
        binding.textViewWordLength.text = "${gameState.wordLength}"

        if (gameState.didWin) {
            binding.textViewGuesses.text = "${gameState.numGuesses}"
            binding.textViewTime.text = secondsToTimeDisplay(gameState.numSeconds)
        } else {
            binding.constraintLayoutSolvedIn.visibility = View.GONE
        }

        val sharingDeductions = gameState.hasDeductions()

        val sharingGuesses = gameState.guessedWords.isNotEmpty()

        if (sharingDeductions && sharingGuesses) {
            binding.tvExplanationShared.setText(R.string.accept_challenge_explanation_shared_guesses_and_deductions)
        } else if (sharingDeductions) {
            binding.tvExplanationShared.setText(R.string.accept_challenge_explanation_shared_deductions)
        } else if (sharingGuesses) {
            binding.tvExplanationShared.setText(R.string.accept_challenge_explanation_shared_guesses)
        } else {
            binding.tvExplanationShared.visibility = View.GONE
        }

        if (gameState.allowNewGuesses) {
            binding.tvExplanationGuessesNotAllowed.visibility = View.GONE
        }

        binding.tvOverwriteExistingGame.visibility = View.GONE
        viewLifecycleOwner.lifecycleScope.launch {
            if (GameSessions.isGameInProgress(activity)) {
                binding.tvOverwriteExistingGame.setText(R.string.accept_challenge_explanation_overwrite)
                binding.tvOverwriteExistingGame.visibility = View.VISIBLE
            }
        }

        binding.buttonCancel.setOnClickListener {
            Sound.tapSound()
            activity.goToFragment(TitleTag)
        }
        binding.buttonCancel.setOnTouchListener(ScaleOnTouch)

        binding.buttonAcceptChallenge.setOnClickListener {
            gameState.sanitize()
            if (sharingDeductions || sharingGuesses) {
                gameState.allowSettingRecords = false
            }
            GameSessions.start(activity, GameSession(gameState, friendChallenge = true))
            startGame.launch(null)
        }
        binding.buttonAcceptChallenge.setOnTouchListener(ScaleOnTouch + PenClickOnTouch)

        return binding.root
    }
}
