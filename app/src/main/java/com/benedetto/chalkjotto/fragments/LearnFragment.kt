package com.benedetto.chalkjotto.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.ActivityResultLauncher
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.benedetto.chalkjotto.MainActivity
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.database.AppDatabase
import com.benedetto.chalkjotto.database.achievement.AchievementManager
import com.benedetto.chalkjotto.database.session.GameSession
import com.benedetto.chalkjotto.database.session.GameSessions
import com.benedetto.chalkjotto.databinding.FragmentLearnBinding
import com.benedetto.chalkjotto.databinding.LessonBinding
import com.benedetto.chalkjotto.definitions.AchievementPopup
import com.benedetto.chalkjotto.definitions.DataManager
import com.benedetto.chalkjotto.definitions.Lesson
import com.benedetto.chalkjotto.definitions.Lessons
import com.benedetto.chalkjotto.definitions.ScaleOnTouch
import com.benedetto.chalkjotto.definitions.Sound
import com.benedetto.chalkjotto.dialogs.showLessonDialog
import com.benedetto.chalkjotto.dialogs.showTutorialDialog
import com.benedetto.chalkjotto.game.GameActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class LearnFragment : Fragment() {
    private lateinit var binding: FragmentLearnBinding
    private lateinit var startGame: ActivityResultLauncher<Void?>

    override fun onCreate(savedInstanceState: Bundle?) {
        startGame = registerForActivityResult(GameActivity.Contract()) { result ->
            if (result.didWin) {
                val context = requireContext()
                lifecycleScope.launch {
                    GameSessions.get(context)?.lessonId?.let { onLessonCompleted(it) }
                }
            }
            (requireActivity() as MainActivity).goToFragment(result.destination)
        }
        super.onCreate(savedInstanceState)
    }

    private fun startLesson(lesson: Lesson) {
        GameSessions.start(requireContext(), GameSession(lesson.newGameState(), lessonId = lesson.id))
        startGame.launch(null)
    }

    private fun onLessonCompleted(lessonId: String) {
        DataManager.setCompletedLesson(lessonId)
        val achievementId = Lessons.byId(lessonId)?.achievement ?: return
        val dao = AppDatabase.getInstance(requireContext()).achievementDao()
        lifecycleScope.launch(Dispatchers.IO) {
            val achievement = AchievementManager.awardSimple(achievementId, dao) ?: return@launch
            AchievementPopup.enqueue(listOf(achievement))
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentLearnBinding.inflate(layoutInflater, container, false)

        val activity = requireActivity() as MainActivity

        binding.rvLessons.layoutManager = LinearLayoutManager(requireContext())
        binding.rvLessons.adapter = LessonAdapter(Lessons.all, activity, ::startLesson)

        binding.buttonShowTutorial.setOnTouchListener(ScaleOnTouch)
        binding.buttonShowTutorial.setOnClickListener {
            Sound.tapSound()
            showTutorialDialog(activity)
        }

        return binding.root
    }
}

class LessonAdapter(
    private val lessons: List<Lesson>,
    private val activity: MainActivity,
    private val onStart: (Lesson) -> Unit
) : RecyclerView.Adapter<LessonViewHolder>() {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LessonViewHolder {
        val view = LessonBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return LessonViewHolder(view)
    }

    override fun onBindViewHolder(holder: LessonViewHolder, position: Int) {
        val lesson = lessons[position]
        holder.binding.tvLessonDescription.text =
            activity.getString(R.string.lesson_numbered, position + 1, activity.getString(lesson.description))
        if (DataManager.hasCompletedLesson(lesson.id)) {
            holder.binding.icLessonCompleted.setImageResource(R.drawable.ic_baseline_check_box_24)
        } else {
            holder.binding.icLessonCompleted.setImageResource(R.drawable.ic_baseline_check_box_outline_blank_24)
        }
        holder.binding.buttonPlay.setOnClickListener {
            Sound.tapSound()
            showLessonDialog(lesson, activity) { onStart(lesson) }
        }
        holder.binding.buttonPlay.setOnTouchListener(ScaleOnTouch)
    }

    override fun getItemCount() = lessons.size
}

class LessonViewHolder(val binding: LessonBinding) : RecyclerView.ViewHolder(binding.root)
