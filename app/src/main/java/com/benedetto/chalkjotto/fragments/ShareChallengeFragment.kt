package com.benedetto.chalkjotto.fragments

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.benedetto.chalkjotto.database.session.GameSessions
import com.benedetto.chalkjotto.game.GameState
import kotlinx.coroutines.launch
import com.benedetto.chalkjotto.MainActivity
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.TitleTag
import com.benedetto.chalkjotto.databinding.FragmentShareChallengeBinding
import com.benedetto.chalkjotto.definitions.*


class ShareChallengeFragment : Fragment() {
    private lateinit var binding: FragmentShareChallengeBinding

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentShareChallengeBinding.inflate(layoutInflater, container, false)

        val activity = requireActivity() as MainActivity
        // Already in memory when arriving from a finished game; read from Room if the app was restored here
        viewLifecycleOwner.lifecycleScope.launch {
            val gameState = GameSessions.get(activity)?.state
            if (gameState?.targetWord == null) activity.goToFragment(TitleTag) else bind(activity, gameState)
        }
        return binding.root
    }

    private fun bind(activity: MainActivity, gameState: GameState) {
        gameState.targetWord!!.forEach { letter ->
            val tile = newBlankTile(activity)
            tile.text = "$letter"
            binding.layoutInputGuessWord.addView(tile)
        }

        if (gameState.didWin) {
            binding.tvExplanation.setText(R.string.share_challenge_explanation_won)
            binding.textViewGuesses.text = "${gameState.numGuesses}"
            binding.textViewTime.text = secondsToTimeDisplay(gameState.numSeconds)
        } else {
            binding.tvExplanation.setText(R.string.share_challenge_explanation_lost)
            binding.textViewGuesses.visibility = View.GONE
            binding.textViewGuessesLabel.visibility = View.GONE
            binding.textViewTime.visibility = View.GONE
            binding.textViewTimeLabel.visibility = View.GONE
            binding.switchAllowNewGuesses.visibility = View.GONE
            binding.tvAllowNewGuessesToggleLabel.visibility = View.GONE
        }

        binding.textViewWordDifficulty.setText(Difficulty.entries[gameState.wordDifficulty].displayName)
        binding.textViewWordLength.text = "${gameState.wordLength}"

        listOf(
            binding.tvShareGuessesToggleLabel to R.string.share_your_guesses_explanation,
            binding.tvShareDeductionsToggleLabel to R.string.share_your_deductions_explanation,
            binding.tvAllowNewGuessesToggleLabel to R.string.allow_new_guesses_explanation,
        ).forEach { [label, explanation] ->
            label.setOnTouchListener(ScaleOnTouch)
            label.setOnClickListener {
                Sound.tapSound()
                toast(explanation)
            }
        }

        binding.switchShareGuesses.setOnTouchListener(ScaleOnTouch)
        binding.switchShareGuesses.setOnClickListener {
            Sound.tapSound()
            if (!binding.switchShareGuesses.isChecked
                && !binding.switchAllowNewGuesses.isChecked
            ) {
                binding.switchAllowNewGuesses.isChecked = true
            }
        }

        binding.switchShareDeductions.setOnTouchListener(ScaleOnTouch)
        binding.switchShareDeductions.setOnClickListener { Sound.tapSound() }

        binding.switchAllowNewGuesses.setOnTouchListener(ScaleOnTouch)
        binding.switchAllowNewGuesses.setOnClickListener {
            Sound.tapSound()
            // If we don't allow new guesses, we must share existing guesses
            if (!binding.switchAllowNewGuesses.isChecked
                && !binding.switchShareGuesses.isChecked
            ) {
                binding.switchShareGuesses.isChecked = true
            }
        }

        binding.buttonShareChallenge.setOnClickListener {
            val shareState = gameState.createShareInstance(
                binding.switchShareGuesses.isChecked,
                binding.switchShareDeductions.isChecked,
                binding.switchAllowNewGuesses.isChecked
            )
            val payload = shareState.toPayload()
            val url = "https://larsbenedetto.work/ChalkJotto/challenge.html?payload=$payload"

            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Can you deduce the secret word?")
                putExtra(Intent.EXTRA_TEXT, url)
            }
            startActivity(Intent.createChooser(share, "Challenge a friend"))
        }
        binding.buttonShareChallenge.setOnTouchListener(ScaleOnTouch + PenClickOnTouch)

        binding.buttonDone.setOnClickListener {
            Sound.tapSound()
            activity.goToFragment(TitleTag)
        }
        binding.buttonDone.setOnTouchListener(ScaleOnTouch)
    }

    private fun toast(str: Int) {
        Toast.makeText(activity, str, Toast.LENGTH_LONG)
            .show()
    }
}
